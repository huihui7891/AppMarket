package com.app.market.data.install

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import com.app.market.data.install.network.ArtifactSourceReader
import com.app.market.data.install.storage.ArtifactStagingStore
import com.app.market.data.install.storage.MediaStorePackageStore
import com.app.market.domain.model.install.InstallFailureCode
import com.app.market.domain.model.install.InstallRequest
import com.app.market.domain.model.install.InstallSource
import java.io.File

/** 把请求的全部远端 artifact 断点续传到安装包保存路径，返回与 artifacts 对齐的成品文件（本地源为 null）。 */
internal class PackageStagingDownloader(
    private val context: Context,
    private val sourceReader: ArtifactSourceReader,
    private val staging: ArtifactStagingStore,
    private val packageStore: MediaStorePackageStore,
) {
    suspend fun stage(
        request: InstallRequest,
        onProgress: suspend (completed: Long, total: Long) -> Unit,
    ): List<File?> {
        val remoteBytes = request.artifacts.filter { it.source !is InstallSource.Local }.sumOf { it.size }
        val directory = staging.directory(request)
        staging.ensureSpaceFor(directory, remoteBytes)
        // 分母按 artifact 维护而非一次算死：增量降级为全量时对应项会从补丁大小切到整包大小
        val totals = LongArray(request.artifacts.size) { request.artifacts[it].transferSize }
        val transferred = LongArray(request.artifacts.size)
        var lastProgressAt = 0L
        val staged = request.artifacts.mapIndexed { index, artifact ->
            if (artifact.source is InstallSource.Local) return@mapIndexed null
            val part = staging.partFile(directory, request.id, index, artifact.name)
            val patch = staging.patchFile(directory, request.id, index)
            sourceReader.stage(artifact, part, patch) { bytes, artifactTotal ->
                transferred[index] = bytes
                totals[index] = artifactTotal
                val completed = transferred.sum()
                // 有 artifact 大小未定时先用已知项之和当分母（宁可跑得快也不冻结），全部确定后自然修正
                val total = totals.filter { it > 0L }.sum().takeIf { it > 0L } ?: -1L
                // 时间节流：固定频率上报，任何大小的包都实时显示进度
                val now = System.currentTimeMillis()
                if (now - lastProgressAt >= 150L) {
                    lastProgressAt = now
                    onProgress(completed, total)
                }
            }
            // 下载完成：半成品原地改名成成品，文件名由保存路径规则决定
            staging.finalize(part, packageStore.displayName(request, index, artifact.name))
        }
        // 节流会丢掉满额那一帧：必须补发一次最终进度，否则界面停在 99%
        val finalCompleted = transferred.sum()
        val finalTotal = totals.filter { it > 0L }.sum().takeIf { it > 0L } ?: -1L
        if (finalCompleted > 0L && finalCompleted == finalTotal) {
            onProgress(finalCompleted, finalTotal)
        }
        verifyBaseApk(request, staged)
        return staged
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