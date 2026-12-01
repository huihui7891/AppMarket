package com.app.market.data.install.network

import com.app.market.data.download.splitToRanges
import com.app.market.data.install.InstallPipelineException
import com.app.market.domain.diagnostic.AppLog
import com.app.market.domain.model.download.DownloadPartState
import com.app.market.domain.model.install.InstallFailureCode
import com.app.market.domain.repository.InstallerPreferencesRepository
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
import kotlinx.coroutines.yield
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import kotlin.coroutines.coroutineContext

/** 按字节范围并发下载到同一个目标文件，并保存分片续传位置。 */
internal class SegmentedDownloader(
    private val http: InstallHttpClient,
    private val preferences: InstallerPreferencesRepository,
    private val stateDirectory: File,
) {
    private class Part(val from: Long, to: Long, current: Long) {
        @Volatile
        var to: Long = to

        @Volatile
        var current: Long = current

        /** 已预留读取的安全区终点，拆分时不会动这一段。 */
        @Volatile
        var safeZone: Long = current - 1

        /** 是否已被某个 worker 认领。 */
        @Volatile
        var claimed: Boolean = false

        /** 当前是否在处理中，只用于进度展示。 */
        @Volatile
        var active: Boolean = false

        /** 是否已判定失败，失败的分片不再被认领。 */
        @Volatile
        var injured: Boolean = false

        val length: Long get() = to - from + 1
        val remainingLength: Long get() = to - current + 1
        val isCompleted: Boolean get() = current > to

        /** 本段已下载字节数；按 [to] 钳制，拆给别人的部分不重复计入。 */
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
        val connections = configured.coerceIn(2, MAX_PART_COUNT)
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
        val job = PartJob(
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
        try {
            job.run()
        } catch (error: Throwable) {
            if (target.isFile && statePath.isFile && target.length() == total) {
                withContext(NonCancellable) { runCatching { job.saveState(force = true) } }
            }
            throw error
        }
        return total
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
        private val splitLock = Any()
        private val saveLock = Any()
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
            parts.sortedBy { it.from }.map { part ->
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

        fun allCompleted(): Boolean = synchronized(partsLock) { parts.all { it.isCompleted } }

        /** 所有未完成的分片都已判定失败，调度没必要再等。 */
        private fun allInjuredOrCompleted(): Boolean =
            synchronized(partsLock) { parts.none { it.claimed } && parts.none { !it.isCompleted && !it.injured } }

        fun saveState(force: Boolean) {
            synchronized(saveLock) {
                val now = System.currentTimeMillis()
                if (!force && now - lastSavedAt < STATE_SAVE_INTERVAL_MS) return
                lastSavedAt = now
                runCatching {
                    val snapshot = synchronized(partsLock) {
                        synchronized(splitLock) {
                            parts.sortedBy { it.from }.map { Triple(it.from, it.to, it.current) }
                        }
                    }
                    val text = buildString {
                        append(STATE_MAGIC).append('\n')
                        append("total=").append(total).append('\n')
                        snapshot.forEach { (from, to, current) ->
                            append(from).append('-').append(to).append(':').append(current).append('\n')
                        }
                    }
                    val tmp = File(statePath.parentFile, "${statePath.name}.tmp")
                    tmp.writeText(text)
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
            onParts(snapshot())
            onBytes(doneBytes())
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
            fatal?.let { throw it }
            if (!allCompleted()) {
                throw InstallPipelineException(InstallFailureCode.NETWORK, "分片下载未完成")
            }
            saveState(force = true)
            onParts(snapshot())
            onBytes(doneBytes())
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
                current.configured.coerceIn(2, MAX_PART_COUNT)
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

        /** 认领未完成分片；都下完或都失败时结束调度。 */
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
                            fatal = InstallPipelineException(
                                InstallFailureCode.NETWORK,
                                "分片下载连续失败，${parts.size} 个分片均无进展",
                            )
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
                onParts(snapshot())
                onBytes(doneBytes())
                saveState(force = false)
            }
        }
        private fun claimPart(): Part? = synchronized(partsLock) {
            parts.firstOrNull { !it.isCompleted && !it.claimed && !it.injured }?.let {
                it.claimed = true
                return@synchronized it
            }
            if (!dynamicParts) return@synchronized null
            val victim = parts.filter { !it.isCompleted && !it.injured && canSplit(it) }
                .maxByOrNull { it.remainingLength } ?: return@synchronized null
            val stolen = splitPart(victim) ?: return@synchronized null
            stolen.claimed = true
            parts += stolen
            parts.sortBy { it.from }
            stolen
        }

        private fun canSplit(part: Part): Boolean = synchronized(splitLock) { canSplitLocked(part) }

        /** 与 AB 的 canSplit 一致：切出来的新分片至少要够 [minPartSize]。 */
        private fun canSplitLocked(part: Part): Boolean {
            if (part.isCompleted) return false
            val safeZone = minOf(part.safeZone, part.to)
            val delta = part.to - safeZone
            if (delta <= 0L) return false
            return divideDelta(delta) >= minPartSize
        }

        /** 从安全区之后对半分，奇数时前半段多一个字节。 */
        private fun splitPart(victim: Part): Part? = synchronized(splitLock) {
            if (!canSplitLocked(victim)) return null
            val end = victim.to
            val safeZone = minOf(victim.safeZone, end)
            val splitEnd = safeZone + divideDelta(end - safeZone)
            if (splitEnd + 1 > end) return null
            victim.to = splitEnd
            if (victim.safeZone > splitEnd) victim.safeZone = splitEnd
            Part(splitEnd + 1, end, splitEnd + 1)
        }
        private suspend fun downloadPart(part: Part) {
            part.active = true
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
                    try {
                        fetchRange(part)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: StaleStagingException) {
                        throw error
                    } catch (error: InstallPipelineException) {
                        if (error.code != InstallFailureCode.NETWORK) throw error
                        lastError = error
                    } catch (error: Exception) {
                        lastError = error
                    }
                    // 本轮有进展则清零重试计数
                    if (part.current > before) attempts = 0
                }
                synchronized(partsLock) {
                    parts.filter { it.injured && !it.isCompleted }.forEach { it.injured = false }
                }
            } finally {
                part.active = false
                synchronized(partsLock) { part.claimed = false }
                runCatching { saveState(force = false) }
            }
        }

        private suspend fun fetchRange(part: Part) {
            val sourceHeaders = headers
            http.client.prepareGet(url) {
                applySourceHeaders(sourceHeaders)
                header(HttpHeaders.Range, "bytes=${part.current}-${part.to}")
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
                RandomAccessFile(target, "rw").use { file ->
                    file.seek(part.current)
                    while (true) {
                        coroutineContext.ensureActive()
                        // 按安全区计算本次可读字节数，不足一个缓冲区时先向前扩展安全区
                        val allowed = allowedRead(part, buffer.size)
                        if (allowed <= 0) break
                        val read = channel.readAvailable(buffer, 0, allowed)
                        if (read < 0) break
                        if (read == 0) {
                            // 当前没有可读字节，让出调度后重试
                            yield()
                            continue
                        }
                        try {
                            file.write(buffer, 0, read)
                        } catch (error: IOException) {
                            throw InstallPipelineException(InstallFailureCode.STORAGE, "写入下载文件失败", error)
                        }
                        synchronized(splitLock) { part.current += read }
                    }
                }
            }
        }

        /** 计算本次可读字节数，并把安全区按 [SAFE_ZONE_SIZE] 向前推进。 */
        private fun allowedRead(part: Part, max: Int): Int = synchronized(splitLock) {
            if (part.isCompleted) return 0
            var remainingSafe = (part.safeZone + 1 - part.current).coerceAtLeast(0L)
            if (remainingSafe < max && part.current <= part.to) {
                val remaining = part.to - part.current + 1
                part.safeZone = (part.safeZone + minOf(remaining, SAFE_ZONE_SIZE)).coerceAtMost(part.to)
                remainingSafe = (part.safeZone + 1 - part.current).coerceAtLeast(0L)
            }
            minOf(max.toLong(), remainingSafe).toInt()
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
        const val PART_WAIT_MS = 200L

        /** 进度与分片快照的上报间隔。 */
        const val HEARTBEAT_MS = 250L

        /** 下载期间重新读取多线程设置的间隔。 */
        const val SETTINGS_POLL_MS = 2_000L

        /** 单次读取设置的最长等待，超时本轮沿用旧参数。 */
        const val SETTINGS_READ_TIMEOUT_MS = 2_000L

        /** 续传状态文件最小落盘间隔。 */
        const val STATE_SAVE_INTERVAL_MS = 3_000L
        const val IO_BUFFER_SIZE = 128 * 1024
        const val SAFE_ZONE_SIZE = 128L * 8192
        /** 与 AB 的 MAX_ALLOWED_THREAD_COUNT 一致，连接数上限 256。 */
        const val MAX_PART_COUNT = 256
        val CONTENT_RANGE_REGEX = Regex("""bytes\s+(\d+)-(\d+)/(\d+|\*)""")
        val SEGMENT_REGEX = Regex("""(\d+)-(\d+):(\d+)""")
    }
}