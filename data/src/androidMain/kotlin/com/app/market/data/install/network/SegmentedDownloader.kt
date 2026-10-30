package com.app.market.data.install.network

import com.app.market.data.download.splitToRanges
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
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import kotlin.coroutines.coroutineContext

/**
 * 字节范围分片并发下载：把文件切成若干范围分片，每分片独立连接、独立重试，
 * 写入共享目标文件的对应偏移；分片进度持久化在同目录状态文件中，进程被杀后可继续。
 * 设计参考 AB Download Manager 的 downloader/core（RangedPart / splitToRange / PartDownloader）。
 *
 * 返回 null 表示不满足分片条件（未启用、服务器不支持 Range、文件过小），
 * 调用方应回退单连接下载；暂存与远端不一致时抛 [StaleStagingException] 由调用方清空重下。
 */
internal class SegmentedDownloader(
    private val http: InstallHttpClient,
    private val preferences: InstallerPreferencesRepository,
) {
    private class Segment(val from: Long, val to: Long, @Volatile var current: Long) {
        val isCompleted: Boolean get() = current > to
        val done: Long get() = current - from
    }

    private class ContentRange(val from: Long, val total: Long)

    /** 分片状态落盘器：并发进度回调下串行写入，[saveIfDue] 按字节步长节流。 */
    private class StateFile(private val file: File, private val total: Long, private val segments: List<Segment>) {
        private val lock = Any()
        private var lastSavedBytes: Long? = null

        fun saveIfDue(done: Long) {
            synchronized(lock) {
                val last = lastSavedBytes
                if (last != null && done - last < PROGRESS_SAVE_STEP) return
                save()
            }
        }

        fun save() {
            synchronized(lock) {
                runCatching {
                    val tmp = File(file.parentFile, "${file.name}.tmp")
                    tmp.writeText(
                        buildString {
                            appendLine(STATE_MAGIC)
                            appendLine("total=$total")
                            segments.forEach { appendLine("${it.from}-${it.to}:${it.current}") }
                        },
                    )
                    if (!tmp.renameTo(file)) {
                        file.delete()
                        tmp.renameTo(file)
                    }
                    lastSavedBytes = segments.sumOf { it.done }
                }
            }
        }

        fun delete() {
            synchronized(lock) { file.delete() }
        }
    }

    suspend fun download(
        url: String,
        headers: Map<String, String>,
        target: File,
        expectedSize: Long,
        onBytes: suspend (Long) -> Unit,
    ): Long? {
        val stateFile = stateFile(target)
        val hasState = stateFile.isFile
        val enabled = preferences.multiThreadDownloadEnabled() && preferences.downloadConnections() >= 2
        if (!enabled && !hasState) return null
        val connections = preferences.downloadConnections().coerceIn(2, MAX_PART_COUNT)
        val total = probe(url, headers)
        if (total == null || total < MIN_SEGMENTED_SIZE) {
            // 服务器不支持 Range 或文件过小：丢弃分片残留，避免把稀疏文件当整包续传
            if (hasState) {
                target.delete()
                stateFile.delete()
            }
            return null
        }
        if (expectedSize > 0L && expectedSize != total) throw StaleStagingException()
        val segments = loadSegments(stateFile, total, target)
            ?: splitToRanges(total, MIN_PART_SIZE, connections).map { range ->
                Segment(range.first, range.last, range.first)
            }.also {
                target.delete()
                stateFile.delete()
            }
        val state = StateFile(stateFile, total, segments)
        onBytes(segments.sumOf { it.done })
        try {
            downloadSegments(url, headers, target, segments, state, onBytes)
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

    private suspend fun downloadSegments(
        url: String,
        headers: Map<String, String>,
        target: File,
        segments: List<Segment>,
        state: StateFile,
        onBytes: suspend (Long) -> Unit,
    ) {
        val writeLock = Any()
        RandomAccessFile(target, "rw").use { file ->
            coroutineScope {
                segments.filterNot { it.isCompleted }.map { segment ->
                    async {
                        downloadSegment(url, headers, file, writeLock, segment, segments, state, onBytes)
                    }
                }.forEach { it.await() }
            }
        }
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
    ) {
        var attempts = 0
        var lastError: Exception? = null
        while (!segment.isCompleted) {
            if (attempts > 0) delay(RETRY_DELAY_MS)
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
            if (!segment.isCompleted && attempts >= PART_MAX_ATTEMPTS) {
                throw InstallPipelineException(
                    InstallFailureCode.NETWORK,
                    "Segment ${segment.from}-${segment.to} incomplete after $attempts attempts",
                    lastError,
                )
            }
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
            // 服务器忽略 Range 返回全量：暂存已不可信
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
                // 半死连接不再数据但套接字存活：限时等待超时即判停，交由外层重试换新连接
                val read = withTimeoutOrNull(STALL_TIMEOUT_MS) {
                    channel.readAvailable(buffer, 0, buffer.size)
                } ?: throw IOException("Segment stalled: no data for ${STALL_TIMEOUT_MS}ms")
                if (read < 0) break
                if (read == 0) continue
                // 服务器超发时只写到分片边界，余下丢弃
                val writable = minOf(read.toLong(), segment.to - segment.current + 1).toInt()
                synchronized(writeLock) {
                    file.seek(segment.current)
                    file.write(buffer, 0, writable)
                    segment.current += writable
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
        return segments.takeIf { list -> list.isNotEmpty() && list.first().from == 0L && list.last().to == total - 1 }
    }

    private companion object {
        const val STATE_MAGIC = "appmarket-segments-v1"
        const val MIN_SEGMENTED_SIZE = 4L * 1024 * 1024
        const val MIN_PART_SIZE = 512L * 1024
        const val PART_MAX_ATTEMPTS = 8
        const val RETRY_DELAY_MS = 1_000L
        const val STALL_TIMEOUT_MS = 12_000L
        const val PROGRESS_SAVE_STEP = 8L * 1024 * 1024
        const val IO_BUFFER_SIZE = 128 * 1024
        const val MAX_PART_COUNT = 16
        val CONTENT_RANGE_REGEX = Regex("""bytes\s+(\d+)-(\d+)/(\d+|\*)""")
        val SEGMENT_REGEX = Regex("""(\d+)-(\d+):(\d+)""")
    }
}