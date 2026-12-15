package com.app.market.data.install

import android.app.DownloadManager
import android.content.Context
import android.content.ContentUris
import android.content.ContentValues
import android.database.ContentObserver
import android.net.Uri
import com.app.market.data.platform.githubMirrorUrl
import com.app.market.data.platform.isGithubMirrorHeader
import com.app.market.domain.diagnostic.AppLog
import com.app.market.domain.model.install.InstallFailureCode
import com.app.market.domain.model.install.InstallRequest
import com.app.market.domain.repository.ProxySettingsRepository
import io.ktor.http.Url
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 系统下载器（android.app.DownloadManager）分支：单连接交给系统下载一个 artifact 到 [目标文件]，
 * 完成后由 [com.app.market.data.install.PackageStagingDownloader] 走与内置引擎相同的
 * 改名/登记/安装链路。保留系统任务 ID；增量源由调用方改用全量 URL。
 */
internal class SystemDownloadManager(
    private val context: Context,
    private val proxy: ProxySettingsRepository,
) {
    private val transfers by lazy { context.getSharedPreferences("system_download_tasks", Context.MODE_PRIVATE) }
    private val manager get() = context.getSystemService(Context.DOWNLOAD_SERVICE) as DownloadManager
    private val enqueueLock = Mutex()

    private fun taskUri(id: Long): Uri = ContentUris.withAppendedId(DOWNLOADS_URI, id)

    private fun setPaused(id: Long, paused: Boolean) {
        runCatching {
            val updated = context.contentResolver.update(taskUri(id), ContentValues().apply {
                put("control", if (paused) 1 else 0)
            }, null, null)
            if (updated == 0) AppLog.log("SystemDownloader: pause control ignored for #$id")
        }.onFailure { AppLog.log("SystemDownloader: pause control unavailable for #$id (${it.javaClass.simpleName})") }
    }

    suspend fun pause(taskId: String) = withContext(Dispatchers.IO) {
        enqueueLock.withLock {
            transfers.all.forEach { (key, value) ->
                if (key.startsWith("$taskId:") && value is Long) {
                    val status = runCatching { queryStatus(manager, value) }.getOrNull()
                    if (status == DownloadManager.STATUS_RUNNING || status == DownloadManager.STATUS_PENDING ||
                        status == DownloadManager.STATUS_PAUSED) setPaused(value, true)
                }
            }
        }
    }

    fun hasTransfers(taskId: String): Boolean = transfers.all.keys.any { it.startsWith("$taskId:") }

    suspend fun canResume(taskId: String): Boolean = withContext(Dispatchers.IO) {
        transfers.all.keys.any { key ->
            if (!key.startsWith("$taskId:")) return@any false
            if (key.endsWith(":final")) {
                transfers.getString(key, null)?.let(::File)?.isFile == true
            } else {
                val id = transfers.getLong(key, -1L)
                id >= 0 && queryStatus(manager, id)?.let { it != DownloadManager.STATUS_FAILED } == true
            }
        }
    }

    fun finalizedFile(taskId: String, index: Int): File? =
        transfers.getString("$taskId:$index:final", null)?.let(::File)?.takeIf { it.isFile }

    fun recordFinalized(taskId: String, index: Int, file: File) {
        transfers.edit().putString("$taskId:$index:final", file.absolutePath).apply()
    }

    suspend fun cancelTransfer(taskId: String) = withContext(Dispatchers.IO) {
        enqueueLock.withLock { clear(taskId) }
    }

    /** 删除任务时才取消系统下载；暂停只停止等待。 */
    fun clear(taskId: String) {
        transfers.all.keys.filter { it.startsWith("$taskId:") && !it.endsWith(":final") }.forEach { key ->
            val id = transfers.getLong(key, -1L)
            // 已交给安装管线的成品由保存包索引管理，不能让系统移除文件。
            if (!transfers.contains("$key:final") && id >= 0 && runCatching { manager.remove(id) }.isFailure) return@forEach
            transfers.edit().remove(key).remove("$key:final").apply()
        }
    }

    fun retainOnly(taskIds: Collection<String>) {
        val retained = taskIds.toSet()
        transfers.all.keys.map { it.substringBefore(':') }.toSet().forEach { taskId ->
            if (taskId !in retained) clear(taskId)
        }
    }

    /** 用系统 DownloadManager 下载一个分包，恢复时复用系统任务及其文件。 */
    suspend fun fetch(
        request: InstallRequest,
        index: Int,
        url: String,
        headers: Map<String, String>,
        target: File,
        onProgress: suspend (completed: Long, total: Long) -> Unit,
    ): Unit = withContext(Dispatchers.IO) {
        val dm = manager
        val key = "${request.id}:$index"
        val previousId = transfers.getLong(key, -1L)
        if (previousId >= 0) {
            val status = queryStatus(dm, previousId)
            if (status != null && status != DownloadManager.STATUS_FAILED) {
                enqueueLock.withLock {
                    coroutineContext.ensureActive()
                    if (status != DownloadManager.STATUS_SUCCESSFUL) setPaused(previousId, false)
                }
                waitForDownload(dm, previousId, target, onProgress)
                return@withContext
            }
            dm.remove(previousId)
            transfers.edit().remove(key).apply()
        }
        // 系统下载不经过 Ktor，只有新入队时才套用当前镜像，续传仍复用原系统任务。
        val mirrored = proxy.githubMirrorUrl(Url(url))
        if (target.exists()) target.delete()
        val systemRequest = DownloadManager.Request(Uri.parse(mirrored?.toString() ?: url)).apply {
            // 系统通知与「下载」应用里显示的标题：用应用名，落点文件名仍由 target 决定
            setTitle(request.displayName)
            setDescription(request.versionName)
            setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED)
            setDestinationUri(Uri.fromFile(target))
            headers.forEach { (name, value) ->
                if (mirrored != null && !isGithubMirrorHeader(name)) return@forEach
                // Range/Host/Content-Length 由系统自行管理，不透传；空值头系统会抛异常，跳过
                if (!name.equals("Range", true) &&
                    !name.equals("Host", true) &&
                    !name.equals("Content-Length", true) &&
                    value.isNotBlank()
                ) {
                    addRequestHeader(name, value)
                }
            }
        }
        val downloadId = enqueueLock.withLock {
            coroutineContext.ensureActive()
            val id = runCatching { dm.enqueue(systemRequest) }.getOrElse { error ->
                throw InstallPipelineException(
                    InstallFailureCode.NETWORK,
                    "系统下载器启动失败：${error.message ?: error.javaClass.simpleName}",
                    error,
                )
            }
            transfers.edit().putLong(key, id).apply()
            id
        }
        AppLog.log("SystemDownloader: enqueue #$downloadId for ${request.packageName}")
        waitForDownload(dm, downloadId, target, onProgress)
    }

    private fun queryStatus(dm: DownloadManager, id: Long): Int? =
        dm.query(DownloadManager.Query().setFilterById(id))?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getInt(cursor.getColumnIndexOrThrow(DownloadManager.COLUMN_STATUS))
            else null
        }

    /** 系统变更即时触发查询；每秒兜底查询用于漏发通知的 ROM。 */
    private suspend fun waitForDownload(
        dm: DownloadManager,
        downloadId: Long,
        target: File,
        onProgress: suspend (completed: Long, total: Long) -> Unit,
    ) {
        val changes = Channel<Unit>(Channel.CONFLATED)
        val observer = object : ContentObserver(null) {
            override fun onChange(selfChange: Boolean) { changes.trySend(Unit) }
        }
        val resolver = context.contentResolver
        val observing = runCatching { resolver.registerContentObserver(DOWNLOADS_URI, true, observer) }.isSuccess
        try {
            var lastLogged = 0L
            while (true) {
                var status: Int? = null
                var reason = 0
                var downloaded = 0L
                var total = -1L
                dm.query(DownloadManager.Query().setFilterById(downloadId))?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        fun col(name: String): Int = cursor.getColumnIndexOrThrow(name)
                        status = cursor.getInt(col(DownloadManager.COLUMN_STATUS))
                        reason = cursor.getInt(col(DownloadManager.COLUMN_REASON))
                        downloaded = cursor.getLong(col(DownloadManager.COLUMN_BYTES_DOWNLOADED_SO_FAR))
                        total = cursor.getLong(col(DownloadManager.COLUMN_TOTAL_SIZE_BYTES))
                    }
                }
                when (status) {
                    null -> throw InstallPipelineException(InstallFailureCode.NETWORK, "系统下载任务已移除")
                    DownloadManager.STATUS_SUCCESSFUL -> {
                        val size = target.takeIf { it.isFile }?.length()?.takeIf { it > 0L }
                            ?: throw InstallPipelineException(InstallFailureCode.STORAGE, "系统下载完成，但安装包文件缺失或为空")
                        onProgress(size, size)
                        return
                    }
                    DownloadManager.STATUS_FAILED -> throw InstallPipelineException(
                        InstallFailureCode.NETWORK,
                        "系统下载器失败：${failedReasonText(reason)}",
                    )
                    DownloadManager.STATUS_PAUSED -> AppLog.log(
                        "SystemDownloader: #$downloadId paused reason=$reason",
                    )
                    else -> {
                        if (total > 0L) onProgress(downloaded, total)
                        if (downloaded - lastLogged >= 16L * 1024 * 1024) {
                            lastLogged = downloaded
                            AppLog.log("SystemDownloader: #$downloadId $downloaded/$total")
                        }
                    }
                }
                withTimeoutOrNull(QUERY_FALLBACK_MS) { changes.receive() }
            }
        } finally {
            if (observing) runCatching { resolver.unregisterContentObserver(observer) }
            changes.close()
        }
    }

    private fun failedReasonText(reason: Int): String = when (reason) {
        DownloadManager.ERROR_INSUFFICIENT_SPACE -> "存储空间不足"
        DownloadManager.ERROR_HTTP_DATA_ERROR -> "HTTP 数据错误"
        DownloadManager.ERROR_UNHANDLED_HTTP_CODE -> "服务器返回不支持的 HTTP 状态"
        DownloadManager.ERROR_FILE_ALREADY_EXISTS -> "目标文件已存在"
        DownloadManager.ERROR_DEVICE_NOT_FOUND -> "存储设备不可用"
        DownloadManager.ERROR_FILE_ERROR -> "文件读写错误"
        else -> "错误码 $reason"
    }

    private companion object {
        val DOWNLOADS_URI = Uri.parse("content://downloads/my_downloads")
        const val QUERY_FALLBACK_MS = 1_000L
    }
}