package com.app.market.data.install.network

import com.app.market.data.platform.DownloadCpu
import com.app.market.data.download.splitToRanges
import com.app.market.data.install.InstallPipelineException
import com.app.market.domain.diagnostic.AppLog
import com.app.market.domain.model.download.DownloadPartState
import com.app.market.domain.model.install.InstallFailureCode
import com.app.market.domain.repository.InstallerPreferencesRepository
import io.ktor.client.plugins.retry
import io.ktor.client.plugins.timeout
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.request
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.URLProtocol
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.coroutineContext

/**
 * 按字节范围并发下载到同一个目标文件，并保存分片续传位置。
 *
 * 调度语义对齐 AB Download Manager（DLManagerEnhance），消除"卡 99%"：
 * 1. 每个分片由认领它的 worker 独立重试，有任何进展就清零重试计数；
 *    重试用尽标记 [Part.injured]，分片退出认领，不再复活。
 * 2. 剩余分片全部 injured 时不做进程内死等：保存断点后整任务从断点重启
 *    （AB 的 downloadFailedRetryOrPause/retry），只有连续重启都无进展才失败。
 * 3. 动态劈分只切"已写位置之后"的未写尾部，不需要安全区，也不自旋读。
 */
internal class SegmentedDownloader(
    private val http: InstallHttpClient,
    private val preferences: InstallerPreferencesRepository,
    private val stateDirectory: File,
) {
    // 所有内置分片任务共享连接预算，避免批量下载时连接数按任务数量相乘。
    private val transferSlots = Semaphore(MAX_ACTIVE_TRANSFERS)
    private val transfers = AtomicInteger()

    private class Part(val from: Long, to: Long, current: Long) {
        @Volatile
        var to: Long = to

        @Volatile
        var current: Long = current

        /** 是否已被某个 worker 认领。 */
        @Volatile
        var claimed: Boolean = false

        /** 仅获得连接名额后标记活动，排队和重试等待不算传输。 */
        @Volatile
        var active: Boolean = false

        /** 重试已用尽；本任务内不再认领，任务级重启后从断点恢复并清零。 */
        @Volatile
        var injured: Boolean = false

        val length: Long get() = to - from + 1
        val remainingLength: Long get() = to - current + 1
        val isCompleted: Boolean get() = current > to

        /** 本段已下载字节数；按 [to] 钳制，劈分出去的部分不重复计入。 */
        val done: Long get() = (minOf(current, to + 1) - from).coerceAtLeast(0L)
    }

    private class ContentRange(val from: Long, val to: Long, val total: Long)

    /** 一次读到的多线程设置快照，用于下载期间同步参数。 */
    private class SettingsSnapshot(
        val enabled: Boolean,
        val configured: Int,
        val dynamicParts: Boolean,
        val minPartSize: Long,
        val maxRetries: Int,
    )

    /** 一个下载 worker；exiting 由设置缩减连接数时置位，当前分片下完就退出。 */
    private class Worker(var job: Job? = null, var exiting: Boolean = false)

    /** 剩余分片重试全部用尽，交给任务级重启从断点再来一轮。 */
    private class TaskExhaustedException : Exception()

    /** 分片下载 [url] 到 [target]，返回文件总大小；返回 null 表示不分片，由调用方走单连接下载。 */
    suspend fun download(
        url: String,
        headers: Map<String, String>,
        target: File,
        expectedSize: Long,
        onBytes: suspend (Long) -> Unit,
        onParts: suspend (List<DownloadPartState>) -> Unit = {},
    ): Long? {
        val statePath = stateFile(target)
        val hasResumeState = statePath.isFile
        val configured = preferences.downloadConnections()
        // 开关关闭或只配 1 个连接：分片模式不生效。
        // 分片目标文件是预创建成整包长度的稀疏文件，不能留给单连接当续传数据，先清掉。
        if (!preferences.multiThreadDownloadEnabled() || configured <= 1) {
            if (hasResumeState) {
                target.delete()
                clearState(target)
            }
            return null
        }
        val total = probe(url, headers) ?: return null
        if (total < MIN_SEGMENTED_SIZE) {
            // 文件太小不值得分片
            if (hasResumeState) {
                target.delete()
                clearState(target)
            }
            return null
        }
        if (expectedSize > 0L && expectedSize != total) throw StaleStagingException()
        val connections = configured.coerceIn(2, MAX_ACTIVE_TRANSFERS)
        // 读取分片参数：动态分段开关、最小分片大小、单分片重试上限
        val dynamicParts = preferences.dynamicPartCreationEnabled()
        val minPartSize = preferences.minPartSizeBytes()
        val maxRetries = preferences.partMaxRetries().coerceAtLeast(1)
        val result = if (hasResumeState) loadParts(statePath, target, total) else null
        if (hasResumeState && result == null) throw StaleStagingException()
        // 没有分片记录但已有整包文件：说明是整包下完的，交给调用方校验
        if (result == null && target.isFile && target.length() >= total) return null
        // 分片模式打开时，单连接留下的连续前缀直接当已下载的第一段，接着并发
        val seed = if (result == null && target.isFile) target.length().coerceIn(0L, total) else 0L
        val initial = result ?: buildList {
            if (seed > 0L) add(Part(0, seed - 1, seed))
            splitToRanges(total - seed, minPartSize, connections).forEach { range ->
                add(Part(range.first + seed, range.last + seed, range.first + seed))
            }
        }
        // 任务级重启（对齐 AB 的 retry）：从断点整任务重来；有进展清零重启计数，无进展才计败。
        var job = PartJob(
            url = url,
            headers = headers,
            target = target,
            total = total,
            initialConnections = connections,
            initialDynamicParts = dynamicParts,
            initialMinPartSize = minPartSize,
            initialMaxRetries = maxRetries,
            onBytes = onBytes,
            onParts = onParts,
            initial = initial,
        )
        var restarts = 0
        var lastProgress = 0L
        try {
            while (true) {
                try {
                    job.run()
                    return total
                } catch (_: TaskExhaustedException) {
                    val done = job.doneBytes()
                    if (done > lastProgress) {
                        lastProgress = done
                        restarts = 0
                    } else {
                        restarts++
                    }
                    if (restarts >= maxRetries) {
                        throw InstallPipelineException(
                            InstallFailureCode.NETWORK,
                            "分片下载连续失败：重启 $restarts 次仍无进展",
                        )
                    }
                    AppLog.log("SegmentedDownload: parts exhausted, restart #$restarts from $done bytes")
                    delay(RETRY_DELAY_MS)
                    // 状态失效（文件被外部改动等）按过期暂存处理，走调用方既有的清空重下恢复链
                    val initial = loadParts(statePath, target, total)
                        ?: throw StaleStagingException()
                    job = PartJob(
                        url = url,
                        headers = headers,
                        target = target,
                        total = total,
                        initialConnections = connections,
                        initialDynamicParts = dynamicParts,
                        initialMinPartSize = minPartSize,
                        initialMaxRetries = maxRetries,
                        onBytes = onBytes,
                        onParts = onParts,
                        initial = initial,
                    )
                }
            }
        } catch (error: Throwable) {
            if (target.isFile && statePath.isFile && target.length() == total) {
                withContext(NonCancellable) { runCatching { job.saveState(force = true) } }
            }
            throw error
        }
    }

    /** 丢弃 [target] 的分片状态与分片文件。 */
    fun clearState(target: File) {
        stateFile(target).delete()
    }

    /** 目标文件是否还有未完成的分片记录。 */
    fun hasState(target: File): Boolean = stateFile(target).isFile

    private inner class PartJob(
        private val url: String,
        private val headers: Map<String, String>,
        private val target: File,
        private val total: Long,
        initialConnections: Int,
        initialDynamicParts: Boolean,
        initialMinPartSize: Long,
        initialMaxRetries: Int,
        private val onBytes: suspend (Long) -> Unit,
        private val onParts: suspend (List<DownloadPartState>) -> Unit,
        initial: List<Part>,
    ) {
        private val statePath = stateFile(target)
        private val partsLock = Any()
        private val saveLock = Any()
        private val progressLock = Mutex()
        private val parts = ArrayList<Part>(initial.size)
        private var lastSavedAt = 0L
        private var lastSettingsAt = 0L

        /** 下载期间实时跟随设置：连接数、动态分段、最小分片大小、单片重试上限。 */
        @Volatile
        private var connections = initialConnections

        @Volatile
        private var dynamicParts = initialDynamicParts

        @Volatile
        private var minPartSize = initialMinPartSize

        @Volatile
        private var maxRetries = initialMaxRetries

        private var jobScope: CoroutineScope? = null
        private val workers = ArrayList<Worker>()

        @Volatile
        private var fatal: Throwable? = null

        /** 全部完成或无法继续时置位，用于结束调度循环。 */
        private val finished = CompletableDeferred<Unit>()

        init {
            parts += initial
            parts.sortBy { it.from }
        }

        fun snapshot(): List<DownloadPartState> = synchronized(partsLock) {
            parts.map { part ->
                DownloadPartState(
                    from = part.from,
                    to = part.to,
                    current = part.current,
                    active = part.active,
                    injured = part.injured,
                )
            }
        }

        fun doneBytes(): Long = synchronized(partsLock) { parts.sumOf { it.done } }

        /** 串行发布同一份快照及其累计字节，避免并发分片回调交错。 */
        private suspend fun emitProgress() = progressLock.withLock {
            val currentParts = DownloadCpu.PART_SNAPSHOT.measure { snapshot() }
            onParts(currentParts)
            onBytes(currentParts.sumOf { it.downloaded })
        }

        fun allCompleted(): Boolean = synchronized(partsLock) { parts.all { it.isCompleted } }

        /** 所有未完成的分片都已重试失败，调度没必要再等。 */
        private fun allInjuredOrCompleted(): Boolean =
            synchronized(partsLock) { parts.none { it.claimed } && parts.none { !it.isCompleted && !it.injured } }

        fun saveState(force: Boolean) {
            synchronized(saveLock) {
                val now = System.currentTimeMillis()
                if (!force && now - lastSavedAt < STATE_SAVE_INTERVAL_MS) return
                lastSavedAt = now
                runCatching {
                    val snapshot = synchronized(partsLock) {
                        parts.map { Triple(it.from, it.to, it.current) }
                    }
                    val text = buildString {
                        append(STATE_MAGIC).append('\n')
                        append("total=").append(total).append('\n')
                        snapshot.forEach { (from, to, current) ->
                            // 劈分竞态下 current 可能短暂越过 to；落盘前钳回格式允许的范围
                            append(from).append('-').append(to).append(':')
                                .append(minOf(current, to + 1)).append('\n')
                        }
                    }
                    val tmp = File(statePath.parentFile, "${statePath.name}.tmp")
                    DownloadCpu.RESUME_SAVE.measure { tmp.writeText(text) }
                    if (!tmp.renameTo(statePath)) {
                        throw IOException("Unable to save download state: ${statePath.name}")
                    }
                }.getOrThrow()
            }
        }

        suspend fun run() {
            ensureSpace()
            target.parentFile?.mkdirs()
            saveState(force = true)
            RandomAccessFile(target, "rw").use { it.setLength(total) }
            emitProgress()
            try {
                coroutineScope {
                    jobScope = this
                    repeat(connections) { spawnWorker() }
                    val heartbeat = launch { heartbeatLoop() }
                    try {
                        finished.await()
                    } finally {
                        jobScope = null
                        // 取消仍阻塞在 socket 上的 worker
                        synchronized(workers) { workers.toList() }.forEach { it.job?.cancel() }
                        heartbeat.cancel()
                    }
                }
            } catch (error: Throwable) {
                withContext(NonCancellable) { runCatching { saveState(force = true) } }
                throw error
            }
            fatal?.let { error ->
                withContext(NonCancellable) { runCatching { saveState(force = true) } }
                throw error
            }
            if (!allCompleted()) {
                throw InstallPipelineException(InstallFailureCode.NETWORK, "分片下载未完成")
            }
            saveState(force = true)
            emitProgress()
            if (!statePath.delete() && statePath.exists()) {
                throw InstallPipelineException(InstallFailureCode.STORAGE, "无法清理下载状态文件")
            }
        }

        private fun spawnWorker() = synchronized(workers) { spawnWorkerLocked() }

        /**
         * 下载期间重新读取设置：连接数、动态分段、最小分片大小、单片重试上限。
         * 关闭多线程或连接数设为 1 时缩到单个 worker 并停止劈分，已下载的分片接着下。
         */
        private suspend fun applyPreferences() {
            val current = try {
                withTimeoutOrNull(SETTINGS_READ_TIMEOUT_MS) {
                    SettingsSnapshot(
                        enabled = preferences.multiThreadDownloadEnabled(),
                        configured = preferences.downloadConnections(),
                        dynamicParts = preferences.dynamicPartCreationEnabled(),
                        minPartSize = preferences.minPartSizeBytes(),
                        maxRetries = preferences.partMaxRetries(),
                    )
                }
            } catch (error: CancellationException) {
                throw error
            }
            if (current == null) return
            connections = if (!current.enabled || current.configured <= 1) {
                1
            } else {
                current.configured.coerceIn(2, MAX_ACTIVE_TRANSFERS)
            }
            dynamicParts = current.enabled && current.dynamicParts
            minPartSize = current.minPartSize
            maxRetries = current.maxRetries.coerceAtLeast(1)
            var active = 0
            synchronized(workers) {
                workers.removeAll { it.job?.isCompleted == true }
                active = workers.count { !it.exiting && it.job?.isActive == true }
                while (active < connections) {
                    spawnWorkerLocked()
                    active++
                }
                for (index in workers.lastIndex downTo 0) {
                    if (active <= connections) break
                    val worker = workers[index]
                    if (worker.exiting || worker.job?.isActive != true) continue
                    worker.exiting = true
                    active--
                }
            }
        }

        private fun spawnWorkerLocked() {
            val scope = jobScope ?: return
            val worker = Worker()
            worker.job = scope.launch { workerLoop(worker) }
            workers += worker
        }

        /** 认领未完成分片；都下完或都重试失败时结束调度。 */
        private suspend fun workerLoop(worker: Worker) {
            while (true) {
                if (allCompleted() && synchronized(partsLock) { parts.none { it.claimed } }) {
                    finished.complete(Unit)
                    return
                }
                if (worker.exiting) return
                val part = claimPart()
                if (part == null) {
                    if (allInjuredOrCompleted()) {
                        if (!allCompleted()) {
                            // 剩余分片重试全部用尽：交给任务级重启，而不是进程内死等或静默复活
                            fatal = TaskExhaustedException()
                        }
                        finished.complete(Unit)
                        return
                    }
                    // 分片都被占着，等待后再试
                    delay(PART_WAIT_MS)
                    continue
                }
                downloadPart(part)
            }
        }

        /** 定期上报总进度与分片快照，把续传状态落盘，并重新读取多线程设置。 */
        private suspend fun heartbeatLoop() {
            while (!finished.isCompleted) {
                delay(HEARTBEAT_MS)
                if (finished.isCompleted) return
                val now = System.currentTimeMillis()
                if (now - lastSettingsAt >= SETTINGS_POLL_MS) {
                    lastSettingsAt = now
                    try {
                        applyPreferences()
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                    }
                }
                emitProgress()
                saveState(force = false)
            }
        }

        private fun claimPart(): Part? = synchronized(partsLock) {
            parts.firstOrNull { !it.isCompleted && !it.claimed && !it.injured }?.let {
                it.claimed = true
                return@synchronized it
            }
            if (!dynamicParts) return@synchronized null
            val victim = parts.filter { !it.isCompleted && !it.injured && canSplitLocked(it) }
                .maxByOrNull { it.remainingLength } ?: return@synchronized null
            val stolen = splitPart(victim) ?: return@synchronized null
            stolen.claimed = true
            parts += stolen
            parts.sortBy { it.from }
            stolen
        }

        /** 与 AB 的 canSplit 一致：切出来的新分片至少要够 [minPartSize]。 */
        private fun canSplitLocked(part: Part): Boolean {
            if (part.isCompleted) return false
            val delta = part.remainingLength
            if (delta <= 0L) return false
            return delta / 2 >= minPartSize
        }

        /** 从已写位置之后对半分，奇数时前半段多一个字节；只切未写尾部，不碰已落盘数据。 */
        private fun splitPart(victim: Part): Part? = synchronized(victim) {
            if (!canSplitLocked(victim)) return null
            val end = victim.to
            val splitEnd = victim.current - 1 + divideDelta(victim.remainingLength)
            if (splitEnd + 1 > end) return null
            victim.to = splitEnd
            Part(splitEnd + 1, end, splitEnd + 1)
        }

        private suspend fun downloadPart(part: Part) {
            var attempts = 0
            var lastError: Exception? = null
            try {
                while (!part.isCompleted) {
                    if (attempts >= maxRetries) {
                        part.injured = true
                        AppLog.log(
                            "Part ${part.from}-${part.to} injured after $attempts attempts: ${lastError?.message}",
                        )
                        return
                    }
                    val before = part.current
                    if (attempts > 0) delay(RETRY_DELAY_MS)
                    attempts++
                    transfers.incrementAndGet()
                    try {
                        transferSlots.withPermit {
                            part.active = true
                            try {
                                fetchRange(part)
                            } finally {
                                part.active = false
                            }
                        }
                    } catch (error: CancellationException) {
                        // 响应流自身被取消也会抛此异常；只有任务取消才应退出 worker。
                        coroutineContext.ensureActive()
                        lastError = error
                    } catch (error: StaleStagingException) {
                        throw error
                    } catch (error: InstallPipelineException) {
                        if (error.code != InstallFailureCode.NETWORK) throw error
                        lastError = error
                    } catch (error: Exception) {
                        lastError = error
                    } finally {
                        transfers.decrementAndGet()
                    }
                    // 本轮有进展则清零重试计数（AB：有进展的下载不算失败）
                    if (part.current > before) attempts = 0
                }
            } finally {
                synchronized(partsLock) { part.claimed = false }
                runCatching { saveState(force = false) }
            }
        }

        private suspend fun fetchRange(part: Part) {
            val sourceHeaders = headers
            // 连接有排队时按小段轮转，避免一个大文件长时间占满全局名额。
            val end = if (transfers.get() > MAX_ACTIVE_TRANSFERS) {
                minOf(part.to, part.current + FAIR_RANGE_BYTES - 1)
            } else part.to
            http.client.prepareGet(url) {
                applySourceHeaders(sourceHeaders)
                header(HttpHeaders.Range, "bytes=${part.current}-$end")
                retry { noRetry() }
                timeout { socketTimeoutMillis = PART_READ_IDLE_TIMEOUT_MS }
            }.execute { response ->
                if (response.status == HttpStatusCode.RequestedRangeNotSatisfiable) throw StaleStagingException()
                if (!response.status.isSuccess()) {
                    throw InstallPipelineException(
                        InstallFailureCode.NETWORK,
                        "Segment download failed: HTTP ${response.status.value}",
                    )
                }
                if (response.request.url.protocol != URLProtocol.HTTPS) {
                    throw InstallPipelineException(InstallFailureCode.NETWORK, "Package redirect left HTTPS")
                }
                // 非分片响应：已下载数据不可信，由调用方清空重下
                if (response.status != HttpStatusCode.PartialContent) throw StaleStagingException()
                val range = parseContentRange(response.headers[HttpHeaders.ContentRange])
                if (range != null && range.total != total) throw StaleStagingException()
                if (range == null || range.from != part.current || range.to < range.from || range.to >= total) {
                    throw InstallPipelineException(
                        InstallFailureCode.NETWORK,
                        "Server range mismatch: expected ${part.current}-, " +
                            "got ${response.headers[HttpHeaders.ContentRange]}",
                    )
                }
                val channel = response.bodyAsChannel()
                val buffer = ByteArray(IO_BUFFER_SIZE)
                val started = System.nanoTime()
                RandomAccessFile(target, "rw").use { file ->
                    file.seek(part.current)
                    while (part.current <= part.to) {
                        coroutineContext.ensureActive()
                        val allowed = (minOf(part.to, range.to, end) - part.current + 1)
                            .coerceAtMost(buffer.size.toLong()).toInt()
                        if (allowed <= 0) break
                        // 合并网络小块写入；慢连接定时交付进度，断流时先提交已读字节。
                        val batchStart = System.nanoTime()
                        var read = 0
                        try {
                            withTimeoutOrNull(PART_READ_IDLE_TIMEOUT_MS) {
                                do {
                                    val n = channel.readAvailable(buffer, read, allowed - read)
                                    if (n < 0) throw IOException("分片响应提前结束：${part.current}-${part.to}")
                                    if (n == 0) delay(READ_WAIT_MS)
                                    read += n
                                } while (read < allowed && System.nanoTime() - batchStart < WRITE_BATCH_NANOS)
                            } ?: throw IOException("分片读取超时：${part.current}-${part.to}")
                        } finally {
                            if (read > 0) writePart(part, file, buffer, read)
                        }
                        // 其他任务可能在本请求开始后才入队；慢连接不能无限占用名额。
                        if (transfers.get() > MAX_ACTIVE_TRANSFERS && System.nanoTime() - started >= FAIR_SLICE_NANOS) break
                    }
                }
            }
        }

        // 只与同一分片的动态劈分互斥，不让一次慢写阻塞该文件其他分片。
        private fun writePart(part: Part, file: RandomAccessFile, buffer: ByteArray, read: Int) {
            synchronized(part) {
                val writable = minOf(read.toLong(), part.remainingLength).toInt()
                if (writable <= 0) return
                try {
                    DownloadCpu.RANGE_WRITE.measure { file.write(buffer, 0, writable) }
                } catch (error: IOException) {
                    throw InstallPipelineException(InstallFailureCode.STORAGE, "写入下载文件失败", error)
                }
                part.current += writable
            }
        }

        private fun ensureSpace() {
            val existing = if (target.isFile) target.length() else 0L
            val required = (total - existing).coerceAtLeast(0L)
            if (required <= 0L) return
            val usable = runCatching { target.parentFile?.usableSpace ?: Long.MAX_VALUE }
                .getOrDefault(Long.MAX_VALUE)
            if (usable < required) {
                throw InstallPipelineException(
                    InstallFailureCode.STORAGE,
                    "存储空间不足：还需 ${required / 1024 / 1024} MB，可用 ${usable / 1024 / 1024} MB",
                )
            }
        }

        private fun divideDelta(delta: Long): Long = delta / 2 + delta % 2
    }

    private suspend fun probe(url: String, sourceHeaders: Map<String, String>): Long? =
        http.client.prepareGet(url) {
            applySourceHeaders(sourceHeaders)
            header(HttpHeaders.Range, "bytes=0-0")
        }.execute { response ->
            if (response.status == HttpStatusCode.RequestedRangeNotSatisfiable) return@execute null
            if (!response.status.isSuccess()) {
                throw InstallPipelineException(
                    InstallFailureCode.NETWORK,
                    "Package download failed: HTTP ${response.status.value}",
                )
            }
            if (response.request.url.protocol != URLProtocol.HTTPS) {
                throw InstallPipelineException(InstallFailureCode.NETWORK, "Package redirect left HTTPS")
            }
            if (response.status != HttpStatusCode.PartialContent) return@execute null
            parseContentRange(response.headers[HttpHeaders.ContentRange])
                ?.takeIf { it.total > 0L && it.from <= it.to }?.total
        }

    private fun HttpRequestBuilder.applySourceHeaders(source: Map<String, String>) {
        source.forEach { (name, value) ->
            if (!name.equals(HttpHeaders.Host, ignoreCase = true) &&
                !name.equals(HttpHeaders.ContentLength, ignoreCase = true) &&
                !name.equals(HttpHeaders.Range, ignoreCase = true)
            ) {
                header(name, value)
            }
        }
        header(HttpHeaders.AcceptEncoding, "identity")
    }

    private fun parseContentRange(value: String?): ContentRange? {
        val match = value?.let { CONTENT_RANGE_REGEX.matchEntire(it.trim()) } ?: return null
        return ContentRange(
            from = match.groupValues[1].toLongOrNull() ?: return null,
            to = match.groupValues[2].toLongOrNull() ?: return null,
            total = match.groupValues[3].toLongOrNull() ?: return null,
        )
    }

    /** 分片续传状态放到应用私有目录，保存目录里只留正在写的那个文件；文件名沿用目标名（含任务标记），清理链仍可识别。 */
    private fun stateFile(target: File): File =
        File(stateDirectory, "${target.name}.segments").also { it.parentFile?.mkdirs() }

    private fun loadParts(statePath: File, target: File, total: Long): List<Part>? {
        if (!statePath.isFile || !target.isFile || target.length() != total) return null
        val lines = runCatching { statePath.readLines() }.getOrNull() ?: return null
        if (lines.size < 2 || (lines[0] != STATE_MAGIC && lines[0] != "appmarket-segments-v1")) return null
        if (lines[1].removePrefix("total=").toLongOrNull() != total) return null
        val parts = ArrayList<Part>(lines.size)
        for (line in lines.drop(2)) {
            if (line.isBlank()) continue
            val match = SEGMENT_REGEX.matchEntire(line) ?: return null
            val from = match.groupValues[1].toLongOrNull() ?: return null
            val to = match.groupValues[2].toLongOrNull() ?: return null
            val current = match.groupValues[3].toLongOrNull() ?: return null
            if (from < 0L || to < from || to >= total || current < from || current > to + 1) return null
            parts += Part(from, to, current)
        }
        if (parts.isEmpty()) return null
        parts.sortBy { it.from }
        if (parts.first().from != 0L || parts.last().to != total - 1) return null
        if (!parts.zipWithNext().all { (a, b) -> a.to + 1 == b.from }) return null
        return parts
    }

    private companion object {
        const val STATE_MAGIC = "appmarket-single-file-v3"
        const val MIN_SEGMENTED_SIZE = 4L * 1024 * 1024
        const val RETRY_DELAY_MS = 1_000L

        /** worker 认领不到分片、或分片都被占着时的等待间隔。 */
        const val PART_WAIT_MS = 500L

        const val FAIR_RANGE_BYTES = 4L * 1024 * 1024
        const val FAIR_SLICE_NANOS = 3_000_000_000L
        const val WRITE_BATCH_NANOS = 100_000_000L
        const val PART_READ_IDLE_TIMEOUT_MS = 8_000L
        /** 通道暂时无可读字节时的等待间隔，避免自旋。 */
        const val READ_WAIT_MS = 100L

        /** 周期性发布进度/分片状态，并落盘续传状态；避免每个 128 KiB 写入都触发状态流更新。 */
        const val HEARTBEAT_MS = 350L

        /** 下载期间重新读取多线程设置的间隔。 */
        const val SETTINGS_POLL_MS = 2_000L

        /** 单次读取设置的最长等待，超时本轮沿用旧参数。 */
        const val SETTINGS_READ_TIMEOUT_MS = 2_000L

        /** 续传状态文件最小落盘间隔。 */
        const val STATE_SAVE_INTERVAL_MS = 3_000L
        const val IO_BUFFER_SIZE = 128 * 1024
        const val MAX_ACTIVE_TRANSFERS = 8
        val CONTENT_RANGE_REGEX = Regex("""bytes\s+(\d+)-(\d+)/(\d+|\*)""")
        val SEGMENT_REGEX = Regex("""(\d+)-(\d+):(\d+)""")
    }
}
