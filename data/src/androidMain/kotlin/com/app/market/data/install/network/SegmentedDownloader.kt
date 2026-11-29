package com.app.market.data.install.network

import com.app.market.data.download.splitToRanges
import com.app.market.domain.diagnostic.AppLog
import com.app.market.data.install.InstallPipelineException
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
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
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
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedDeque
import kotlin.coroutines.coroutineContext

/**
 * 分片并发下载：把文件按字节范围切成多片，每片独立连接、独立重试，写入目标文件的对应偏移；
 * 分片进度存到同目录的状态文件中，进程被杀后可续传。
 */
internal class SegmentedDownloader(
    private val http: InstallHttpClient,
    private val preferences: InstallerPreferencesRepository,
) {
    /** 一段待下载的字节范围；[to] 会在拆分时缩短，[current] 是已写入位置。 */
    private class Segment(val from: Long, @Volatile var to: Long, @Volatile var current: Long) {
        /** 是否已被某个 worker 认领。 */
        @Volatile var claimed: Boolean = false
        /** 已预留读取的安全区终点，拆分时不会动这一段。 */
        @Volatile var safeZone: Long = current - 1
        val isCompleted: Boolean get() = current > to
        /** 本段已下载字节数；按 [to] 钳制，拆给别人的部分不重复计入。 */
        val done: Long get() = (minOf(current, to + 1) - from).coerceAtLeast(0L)
    }

    private class ContentRange(val from: Long, val total: Long)

    /** 把分片进度写入状态文件；写入按字节步长与时间间隔节流。 */
    private class StateFile(private val file: File, private val total: Long, private val segments: List<Segment>) {
        private val lock = Any()
        private var lastSavedBytes: Long? = null
        private var lastSavedAt = 0L

        fun saveIfDue(done: Long) {
            synchronized(lock) {
                val last = lastSavedBytes
                val now = System.currentTimeMillis()
                // 字节步长 + 最小时间间隔双节流：分片多时状态文件很大，写得太勤会把下载 IO 抢光
                if (last != null && done - last < PROGRESS_SAVE_STEP) return
                if (now - lastSavedAt < PROGRESS_SAVE_MIN_INTERVAL_MS) return
                lastSavedAt = now
                save()
            }
        }

        fun save() {
            synchronized(lock) {
                runCatching {
                    val snapshot = synchronized(segments) { segments.toList() }
                    val tmp = File(file.parentFile, "${file.name}.tmp")
                    tmp.writeText(
                        buildString {
                            appendLine(STATE_MAGIC)
                            appendLine("total=$total")
                            snapshot.forEach { appendLine("${it.from}-${it.to}:${it.current}") }
                        },
                    )
                    if (!tmp.renameTo(file)) {
                        file.delete()
                        tmp.renameTo(file)
                    }
                    lastSavedBytes = snapshot.sumOf { it.done }
                }
            }
        }

        fun delete() {
            synchronized(lock) { file.delete() }
        }
    }

    /** 分片下载 [url] 到 [target]，返回文件总大小；返回 null 表示不分片，由调用方走单连接下载。 */
    suspend fun download(
        url: String,
        headers: Map<String, String>,
        target: File,
        expectedSize: Long,
        onBytes: suspend (Long) -> Unit,
    ): Long? {
        val statePath = stateFile(target)
        val hasResumeState = statePath.isFile
        val configured = preferences.downloadConnections()
        val enabled = preferences.multiThreadDownloadEnabled() && configured != 1
        if (!enabled && !hasResumeState) return null
        val total = probe(url, headers)
        if (total == null || total < MIN_SEGMENTED_SIZE) {
            // 服务器不支持 Range 或文件过小：丢弃分片残留，避免把稀疏文件当整包续传
            if (hasResumeState) {
                target.delete()
                statePath.delete()
            }
            return null
        }
        if (expectedSize > 0L && expectedSize != total) throw StaleStagingException()
        val connections = configured.coerceIn(2, MAX_PART_COUNT)
        // 读取分片参数：动态分段开关、最小分片大小、单分片重试上限
        val dynamicParts = preferences.dynamicPartCreationEnabled()
        val minPartSize = preferences.minPartSizeBytes()
        val maxRetries = preferences.partMaxRetries()
        val segments = (loadSegments(statePath, total, target)
            ?: splitToRanges(total, minPartSize, connections).map { range ->
                Segment(range.first, range.last, range.first)
            }.also {
                target.delete()
                statePath.delete()
            }).toMutableList()
        // 先落分片记录再预创建：避免崩溃后留下「满尺寸但无记录」的文件被当成已下载完成
        val state = StateFile(statePath, total, segments)
        state.save()
        prepareTargetFile(target, total)
        onBytes(segments.sumOf { it.done })
        try {
            downloadSegments(
                url = url,
                headers = headers,
                target = target,
                segments = segments,
                connections = connections,
                state = state,
                onBytes = onBytes,
                dynamicParts = dynamicParts,
                minPartSize = minPartSize,
                maxRetries = maxRetries,
            )
        } catch (error: Throwable) {
            withContext(NonCancellable) { state.save() }
            throw error
        }
        state.delete()
        return total
    }

    fun clearState(target: File) {
        stateFile(target).delete()
    }

    /** 目标文件是否还有未完成的分片记录。 */
    fun hasState(target: File): Boolean = stateFile(target).isFile

    /**
     * 按连接数并发下载各分片：worker 先认领未完成的分片，没有空闲分片时把最大的在跑分片对半劈开再认领。
     * 分片可动态拆分，因此写入按 [Segment.to] 钳制边界，[Segment.safeZone] 之前已读取的部分不会被拆走。
     */
    private suspend fun downloadSegments(
        url: String,
        headers: Map<String, String>,
        target: File,
        segments: MutableList<Segment>,
        connections: Int,
        state: StateFile,
        onBytes: suspend (Long) -> Unit,
        dynamicParts: Boolean,
        minPartSize: Long,
        maxRetries: Int,
    ) {
        val writeLock = Any()
        val workers = connections.coerceAtLeast(1)
        val startedAt = System.currentTimeMillis()
        AppLog.log("SegmentedDownload: start parts=${segments.size} connections=$workers")

        fun doneBytes(): Long = synchronized(segments) { segments.sumOf { it.done } }

        fun allCompleted(): Boolean = synchronized(segments) { segments.all { it.isCompleted } }

        /** 认领一个未完成的分片；没有可认领的就把最大的在跑分片对半劈开，取后半段。 */
        fun claimPart(): Segment? = synchronized(writeLock) {
            synchronized(segments) {
                segments.firstOrNull { !it.isCompleted && !it.claimed }?.also { it.claimed = true }
            } ?: run {
                // 关闭「动态分段」后，分片下完就不再补位（等剩余分片自然跑完）
                if (!dynamicParts) return@synchronized null
                // 只有 safeZone 之后的那半段可拆；剩余不够 minPartSize 就不拆
                val victim = synchronized(segments) {
                    segments.filter {
                        val delta = it.to - it.safeZone
                        !it.isCompleted && delta / 2 + delta % 2 >= minPartSize
                    }.maxByOrNull { it.to - it.current }
                } ?: return@synchronized null
                // 从 safeZone 之后对半分，奇数时前半段多一个字节
                val delta = victim.to - victim.safeZone
                val splitEnd = victim.safeZone + delta / 2 + delta % 2
                if (splitEnd >= victim.to) return@synchronized null
                val stolen = Segment(splitEnd + 1, victim.to, splitEnd + 1).also { it.claimed = true }
                victim.to = splitEnd
                synchronized(segments) { segments.add(stolen) }
                AppLog.log("SegmentedDownload: split ${victim.from}-${victim.to} | ${stolen.from}-${stolen.to}")
                stolen
            }
        }

        RandomAccessFile(target, "rw").use { file ->
            coroutineScope {
                // 全部字节到位即结束，不等仍卡在 socket 上的 worker 自行返回
                val finished = kotlinx.coroutines.CompletableDeferred<Unit>()
                val workerJobs = ArrayList<kotlinx.coroutines.Job>(workers)

                fun markFinished() {
                    if (!finished.isCompleted) finished.complete(Unit)
                }

                repeat(workers) {
                    workerJobs += launch {
                        while (true) {
                            val part = claimPart()
                            if (part == null) {
                                if (allCompleted()) {
                                    markFinished()
                                    break
                                }
                                // 分片都被占着，等待后再试
                                delay(PART_WAIT_MS)
                                continue
                            }
                            downloadSegment(url, headers, file, writeLock, part, segments, state, onBytes, maxRetries)
                        }
                    }
                }
                // 看门狗：无进展超时判定 + 字节已齐时兜底收尾
                val watchdog = launch {
                    var lastSeen = doneBytes()
                    var lastAt = System.currentTimeMillis()
                    var lastHeartbeatAt = lastAt
                    while (true) {
                        delay(PART_WAIT_MS)
                        val now = System.currentTimeMillis()
                        val done = doneBytes()
                        if (allCompleted()) {
                            markFinished()
                            break
                        }
                        if (done > lastSeen) {
                            lastSeen = done
                            lastAt = now
                        } else {
                            if (now - lastHeartbeatAt >= 1_000L) {
                                lastHeartbeatAt = now
                                onBytes(done)
                            }
                            if (now - lastAt > STALL_TOTAL_MS) {
                                throw IOException("Download stalled: no progress for ${now - lastAt}ms")
                            }
                        }
                    }
                }
                try {
                    finished.await()
                } finally {
                    // 取消仍阻塞在 socket 上的 worker
                    workerJobs.forEach { it.cancel() }
                    watchdog.cancel()
                }
            }
        }

        val elapsed = (System.currentTimeMillis() - startedAt).coerceAtLeast(1L)
        val done = doneBytes()
        // 校验总字节数，防止分片边界丢失后误判为完成
        val expected = synchronized(segments) { segments.sumOf { it.to - it.from + 1 } }
        if (done != expected) {
            throw InstallPipelineException(
                InstallFailureCode.NETWORK,
                "Segmented download incomplete: $done / $expected",
            )
        }
        AppLog.log("SegmentedDownload: done bytes=$done elapsedMs=$elapsed avgKB/s=${done / elapsed}")
    }

    private suspend fun downloadSegment(
        url: String,
        headers: Map<String, String>,
        file: RandomAccessFile,
        writeLock: Any,
        segment: Segment,
        segments: List<Segment>,
        state: StateFile,
        onBytes: suspend (Long) -> Unit,
        maxRetries: Int,
    ) {
        var attempts = 0
        var lastError: Exception? = null
        val partStartedAt = System.currentTimeMillis()
        while (!segment.isCompleted) {
            val before = segment.current
            if (attempts > 0) {
                AppLog.log("Part ${segment.from}-${segment.to} retry=$attempts fail: ${lastError?.message}")
                delay(RETRY_DELAY_MS)
            }
            attempts++
            try {
                fetchRange(url, headers, file, writeLock, segment) {
                    val done = segments.sumOf { it.done }
                    onBytes(done)
                    state.saveIfDue(done)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: StaleStagingException) {
                throw error
            } catch (error: Exception) {
                lastError = error
            }
            // 本轮有进展则清零重试计数
            if (segment.current > before) attempts = 0
            if (!segment.isCompleted) {
                // 重连前补发一次当前进度，供上层刷新速度
                runCatching { onBytes(segments.sumOf { it.done }) }
            }
            if (!segment.isCompleted && attempts >= maxRetries) {
                throw InstallPipelineException(
                    InstallFailureCode.NETWORK,
                    "Segment ${segment.from}-${segment.to} incomplete after $attempts attempts",
                    lastError,
                )
            }
        }
        val tookMs = (System.currentTimeMillis() - partStartedAt).coerceAtLeast(1L)
        if (tookMs > 30_000L) {
            // 只记录慢分片，避免正常分片刷屏
            AppLog.log("Part ${segment.from}-${segment.to} done ${segment.done}B in ${tookMs}ms avg=${segment.done / tookMs}KB/s")
        }
    }

    private suspend fun fetchRange(
        url: String,
        headers: Map<String, String>,
        file: RandomAccessFile,
        writeLock: Any,
        segment: Segment,
        onProgress: suspend () -> Unit,
    ) {
        http.client.prepareGet(url) {
            applySourceHeaders(headers)
            header(HttpHeaders.Range, "bytes=${segment.current}-${segment.to}")
        }.execute { response ->
            if (!response.status.isSuccess()) {
                throw InstallPipelineException(
                    InstallFailureCode.NETWORK,
                    "Segment download failed: HTTP ${response.status.value}",
                )
            }
            if (response.request.url.protocol != URLProtocol.HTTPS) {
                throw InstallPipelineException(InstallFailureCode.NETWORK, "Package redirect left HTTPS")
            }
            // 非分块响应：已下载数据不可信，需清空重下
            if (response.status != HttpStatusCode.PartialContent) throw StaleStagingException()
            val range = parseContentRange(response.headers[HttpHeaders.ContentRange])
            if (range == null || range.from != segment.current) {
                throw InstallPipelineException(
                    InstallFailureCode.NETWORK,
                    "Server range mismatch: expected ${segment.current}-, got ${response.headers[HttpHeaders.ContentRange]}",
                )
            }
            val channel = response.bodyAsChannel()
            val buffer = ByteArray(IO_BUFFER_SIZE)
            while (!segment.isCompleted) {
                coroutineContext.ensureActive()
                // 按安全区计算本次可读取字节数，不足一个缓冲区时先向前扩展安全区
                val allowed = synchronized(writeLock) {
                    var remainingSafe = (segment.safeZone + 1 - segment.current).coerceAtLeast(0L)
                    if (remainingSafe < buffer.size && segment.current <= segment.to) {
                        val remaining = segment.to - segment.current + 1
                        segment.safeZone = (segment.safeZone + minOf(remaining, SAFE_ZONE_SIZE)).coerceAtMost(segment.to)
                        remainingSafe = (segment.safeZone + 1 - segment.current).coerceAtLeast(0L)
                    }
                    minOf(buffer.size.toLong(), remainingSafe).toInt()
                }
                if (allowed <= 0) break
                val read = withTimeoutOrNull(STALL_TIMEOUT_MS) {
                    channel.readAvailable(buffer, 0, allowed)
                } ?: throw IOException("Segment stalled: no data for ${STALL_TIMEOUT_MS}ms")
                if (read < 0) break
                if (read == 0) {
                    // 返回 0：当前没有可读字节，让出调度后重试。
                    yield()
                    continue
                }
                synchronized(writeLock) {
                    file.seek(segment.current)
                    file.write(buffer, 0, read)
                    segment.current += read
                }
                onProgress()
            }
        }
    }

    private suspend fun probe(url: String, headers: Map<String, String>): Long? =
        http.client.prepareGet(url) {
            applySourceHeaders(headers)
            header(HttpHeaders.Range, "bytes=0-0")
        }.execute { response ->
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
            parseContentRange(response.headers[HttpHeaders.ContentRange])?.takeIf { it.total > 0L }?.total
        }

    private fun HttpRequestBuilder.applySourceHeaders(headers: Map<String, String>) {
        headers.forEach { (name, value) ->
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
            total = match.groupValues[3].toLongOrNull() ?: -1L,
        )
    }

    private fun stateFile(target: File): File = File(target.parentFile, "${target.name}.segments")

    /** 把 [target] 预创建为 [total] 字节，空间不足时按存储错误失败；长度已一致则直接复用。 */
    private fun prepareTargetFile(target: File, total: Long) {
        target.parentFile?.mkdirs()
        val existing = if (target.isFile) target.length() else 0L
        if (existing == total) return
        if (total > existing) {
            val required = total - existing
            val usable = runCatching { target.parentFile?.usableSpace ?: Long.MAX_VALUE }
                .getOrDefault(Long.MAX_VALUE)
            if (usable < required) {
                throw InstallPipelineException(
                    InstallFailureCode.STORAGE,
                    "存储空间不足：还需 ${required / 1024 / 1024} MB，可用 ${usable / 1024 / 1024} MB",
                )
            }
        }
        RandomAccessFile(target, "rw").use { it.setLength(total) }
    }

    private fun loadSegments(stateFile: File, total: Long, target: File): List<Segment>? {
        if (!stateFile.isFile || !target.isFile) return null
        if (target.length() > total) return null
        val lines = runCatching { stateFile.readLines() }.getOrNull() ?: return null
        if (lines.size < 3 || lines[0] != STATE_MAGIC) return null
        if (lines[1].removePrefix("total=").toLongOrNull() != total) return null
        val segments = lines.drop(2).map { line ->
            val match = SEGMENT_REGEX.matchEntire(line) ?: return null
            val from = match.groupValues[1].toLongOrNull() ?: return null
            val to = match.groupValues[2].toLongOrNull() ?: return null
            val current = match.groupValues[3].toLongOrNull() ?: return null
            if (from < 0 || to < from || to >= total || current < from || current > to + 1) return null
            Segment(from, to, current)
        }
        return segments
            .sortedBy { it.from }
            .takeIf { list ->
                list.isNotEmpty() && list.first().from == 0L && list.last().to == total - 1 &&
                    list.zipWithNext().all { (a, b) -> a.to + 1 == b.from }
            }
    }

    private companion object {
        const val STATE_MAGIC = "appmarket-segments-v1"
        const val MIN_SEGMENTED_SIZE = 4L * 1024 * 1024
        const val RETRY_DELAY_MS = 1_000L
        /** 单次读取等待上限：超时判定该连接失效并重连。须小于 [STALL_TOTAL_MS]。 */
        const val STALL_TIMEOUT_MS = 6_000L
        /** 整体停滞阈值：所有连接合计这么久没有新字节就判失败重来。 */
        const val STALL_TOTAL_MS = 30_000L

        /** worker 认领不到分片时的等待间隔。 */
        const val PART_WAIT_MS = 200L
        const val PROGRESS_SAVE_STEP = 8L * 1024 * 1024
        /** 状态文件最小落盘间隔。 */
        const val PROGRESS_SAVE_MIN_INTERVAL_MS = 1_000L
        const val IO_BUFFER_SIZE = 128 * 1024
        const val SAFE_ZONE_SIZE = 128L * 8192
        const val MAX_PART_COUNT = 16
        val CONTENT_RANGE_REGEX = Regex("""bytes\s+(\d+)-(\d+)/(\d+|\*)""")
        val SEGMENT_REGEX = Regex("""(\d+)-(\d+):(\d+)""")
    }
}