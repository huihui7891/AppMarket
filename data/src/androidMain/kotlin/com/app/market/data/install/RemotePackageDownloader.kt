package com.app.market.data.install

import android.content.Context
import com.app.market.data.install.storage.ApkCopySaver
import com.app.market.data.install.storage.MediaStorePackageStore
import com.app.market.domain.model.install.InstallEvent
import com.app.market.domain.model.install.InstallRequest
import com.app.market.domain.repository.InstallerPreferencesRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn

internal class RemotePackageDownloader(
    private val context: Context,
    private val stagingDownloader: PackageStagingDownloader,
    private val packageStore: MediaStorePackageStore,
    private val preferences: InstallerPreferencesRepository,
) {
    fun download(request: InstallRequest): Flow<InstallEvent> = channelFlow {
        send(InstallEvent.Preparing)
        // 下载：断点续传，数据直接写进安装包保存路径；取消保留已下载数据，恢复后继续传
        val staged = stagingDownloader.stage(request) { completed, total, parts ->
            send(InstallEvent.Progress(completed, total, parts))
        }
        // 「另存应用安装包」：用户另选位置时额外写一份，不另选就不复制
        ApkCopySaver.save(context, request, staged, preferences)
        // 登记到「已下载」列表；文件已在保存路径里，不再拷贝
        val saved = packageStore.registerDownloaded(request, staged)
            ?: throw InstallPipelineException(
                com.app.market.domain.model.install.InstallFailureCode.STORAGE,
                "Downloaded package is missing",
            )
        send(InstallEvent.Downloaded(saved.id))
    }.catch { error ->
        if (error is CancellationException) throw error
        val failure = error.toInstallFailure()
        emit(InstallEvent.Failed(failure.code, failure.message ?: "Download failed"))
    }.flowOn(Dispatchers.IO)
}