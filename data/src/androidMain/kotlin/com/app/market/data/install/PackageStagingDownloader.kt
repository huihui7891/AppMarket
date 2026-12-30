package com.app.market.data.install

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.app.market.data.platform.DownloadCpu
import com.app.market.data.install.network.ArtifactSourceReader
import com.app.market.data.install.storage.ApkCopySaver
import com.app.market.data.install.storage.ArtifactStagingStore
import com.app.market.data.install.storage.MediaStorePackageStore
import com.app.market.domain.model.install.InstallFailureCode
import com.app.market.domain.model.download.DownloadPartState
import com.app.market.domain.model.install.InstallRequest
import com.app.market.domain.model.install.InstallSource
import com.app.market.domain.repository.InstallerPreferencesRepository
import java.io.File

/** 把请求的全部远端 artifact 断点续传到安装包保存路径，返回与 artifacts 对齐的成品文件（本地源为 null）。 */
internal class PackageStagingDownloader(
    private val context: Context,
    private val sourceReader: ArtifactSourceReader,
    private val staging: ArtifactStagingStore,
    private val packageStore: MediaStorePackageStore,
    private val systemDownloader: SystemDownloadManager,
    private val preferences: InstallerPreferencesRepository,
) {
    suspend fun stage(
        request: InstallRequest,
        onProgress: suspend (completed: Long, total: Long, parts: List<DownloadPartState>) -> Unit,
    ): List<File?> {
        val remoteBytes = request.artifacts.filter { it.source !is InstallSource.Local }.sumOf { it.size }
        val directory = staging.directory(request)
        staging.ensureSpaceFor(directory, remoteBytes)
        // 分母按 artifact 维护而非一次算死：增量降级为全量时对应项会从补丁大小切到整包大小
        val totals = LongArray(request.artifacts.size) { request.artifacts[it].transferSize }
        val transferred = LongArray(request.artifacts.size)
        // 单连接的每次读块仍累计真实字节，但不逐块唤醒状态流、通知和列表。
        var latestParts: List<DownloadPartState> = emptyList()
        var lastProgressAtNanos: Long? = null
        var lastProgressTotal = -1L
        suspend fun emitProgress(force: Boolean = false) {
            val completed = transferred.sum()
            // 有 artifact 大小未定时先用已知项之和当分母，全部确定后自然修正
            val total = totals.sumOf { it.coerceAtLeast(0L) }.takeIf { it > 0L } ?: -1L
            val now = System.nanoTime()
            val previousAt = lastProgressAtNanos
            if (!force && previousAt != null && total == lastProgressTotal &&
                now - previousAt < PROGRESS_INTERVAL_NANOS
            ) return
            lastProgressAtNanos = now
            lastProgressTotal = total
            onProgress(completed, total, latestParts)
        }
        // 下载器选择：系统下载器单连接交给 android.app.DownloadManager，无分片/断点/增量
        val useSystemDownloader = systemDownloader.hasTransfers(request.id) ||
            preferences.downloadEngine() == com.app.market.domain.model.download.DownloadEngine.SYSTEM
        // 另存：选的是文件夹，文件由 App 自己建。单包时下载直接写进目标文件，
        // 不再先写 part、完成再复制，全程只有一个文件。父目录不存在则创建。
        val saveTarget = if (request.artifacts.size == 1) {
            request.saveUri?.let { ApkCopySaver.saveTargetFile(context, it) }?.let { target ->
                val parent = target.parentFile
                if (parent != null && (parent.isDirectory || parent.mkdirs()) && parent.canWrite()) target else null
            }
        } else null
        val staged = request.artifacts.mapIndexed { index, artifact ->
            if (artifact.source is InstallSource.Local) return@mapIndexed null
            latestParts = emptyList()
            val direct = saveTarget?.takeIf { index == 0 }
            val part = direct ?: staging.partFile(directory, request.id, index, artifact.name)
            val patch = staging.patchFile(directory, request.id, index)
            if (useSystemDownloader) {
                systemDownloader.finalizedFile(request.id, index)?.let { file ->
                    transferred[index] = file.length()
                    totals[index] = transferred[index]
                    emitProgress()
                    return@mapIndexed file
                }
                // 系统下载器：增量源降级为整包 URL，完成后同样走改名/登记链路
                val remote = when (val source = artifact.source) {
                    is InstallSource.Delta -> source.full
                    is InstallSource.Remote -> source
                    is InstallSource.Local -> error("unreachable")
                }
                systemDownloader.fetch(
                    request = request,
                    index = index,
                    url = remote.url,
                    headers = remote.headers,
                    target = part,
                ) { completed, artifactTotal ->
                    transferred[index] = completed
                    if (artifactTotal > 0L) totals[index] = artifactTotal
                    emitProgress()
                }
            } else {
                sourceReader.stage(
                    artifact = artifact,
                    target = part,
                    patchTarget = patch,
                    onParts = { parts -> latestParts = parts },
                ) { bytes, artifactTotal ->
                    transferred[index] = bytes
                    totals[index] = artifactTotal
                    emitProgress()
                }
            }
            // 下载完成：直接写进另存占位的不再改名/复制，uri 仍指向它；其余半成品原地改名成成品
            val file = if (direct != null) part else staging.finalize(part, packageStore.displayName(request, index, artifact.name))
            if (useSystemDownloader) systemDownloader.recordFinalized(request.id, index, file)
            file
        }
        // 下载结束时确认一次最终进度，覆盖复用已完成暂存文件的情况。
        val finalCompleted = transferred.sum()
        if (finalCompleted > 0L) {
            emitProgress(force = true)
        }
        DownloadCpu.APK_PARSE.measure { verifyBaseApk(request, staged) }
        return staged
    }

    private companion object {
        const val PROGRESS_INTERVAL_NANOS = 350_000_000L
    }

    private fun verifyBaseApk(request: InstallRequest, staged: List<File?>) {
        val baseIndex = request.artifacts.indexOfFirst { it.name.equals("base.apk", ignoreCase = true) }
        if (baseIndex < 0) return
        val file = staged.getOrNull(baseIndex)?.takeIf(File::isFile) ?: return
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.getPackageArchiveInfo(file.path, PackageManager.PackageInfoFlags.of(0L))
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.getPackageArchiveInfo(file.path, 0)
        } ?: throw InstallPipelineException(
            InstallFailureCode.INTEGRITY,
            "Downloaded base APK cannot be parsed",
        )
        val actualVersion = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            info.longVersionCode
        } else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
        if (info.packageName != request.packageName) {
            throw InstallPipelineException(
                InstallFailureCode.INTEGRITY,
                "Downloaded package mismatch: expected ${request.packageName}, got ${info.packageName}",
            )
        }
        if (request.versionCode > 0L && actualVersion != request.versionCode) {
            // 版本号不一致不拦：更新条目里的 versionCode 可能是推断值（LSPosed 等来源
            // 不下载 APK 读真实值），与 APK 实际值不同属正常；包名校验已通过，
            // 以 APK 实际版本为准继续安装。
            com.app.market.domain.diagnostic.AppLog.log(
                "InstallVerify: version differs (expected ${request.versionCode}, got $actualVersion), continue",
            )
        }
    }
}