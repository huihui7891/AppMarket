package com.app.market.data.install

import android.content.Context
import com.app.market.data.install.network.ArtifactSourceReader
import com.app.market.data.install.platform.ExternalInstallerLauncher
import com.app.market.data.install.storage.ApkCopySaver
import com.app.market.data.install.storage.MediaStorePackageStore
import com.app.market.domain.model.install.InstallEvent
import com.app.market.domain.model.install.InstallFailureCode
import com.app.market.domain.model.install.InstallFailureStage
import com.app.market.domain.model.install.InstallRequest
import com.app.market.domain.model.install.InstallSource
import com.app.market.domain.model.installer.InstallerMode
import com.app.market.domain.repository.InstallerPreferencesRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn

internal class ThirdPartyInstallEngine(
    private val context: Context,
    private val sourceReader: ArtifactSourceReader,
    private val stagingDownloader: PackageStagingDownloader,
    private val packageStore: MediaStorePackageStore,
    private val launcher: ExternalInstallerLauncher,
    private val preferences: InstallerPreferencesRepository,
) {
    fun install(request: InstallRequest, installerPackageName: String): Flow<InstallEvent> = channelFlow {
        var failureStage = if (request.artifacts.all { it.source is InstallSource.Local }) {
            InstallFailureStage.INSTALL
        } else {
            InstallFailureStage.DOWNLOAD
        }
        try {
            send(InstallEvent.Preparing)
            val existingPackage = request.sourceSavedPackageId?.let { packageStore.get(it) }
            if (request.sourceSavedPackageId != null && existingPackage == null) {
                throw InstallPipelineException(
                    InstallFailureCode.STORAGE,
                    "Saved package is unavailable",
                )
            }
            val savedPackage = existingPackage ?: run {
                val staged = stagingDownloader.stage(request) { completed, total, parts ->
                    send(InstallEvent.Progress(completed, total, parts))
                }
                // 「另存应用安装包」：用户另选位置时额外写一份
                ApkCopySaver.save(context, request, staged, preferences)
                packageStore.registerDownloaded(request, staged)
                    ?: throw InstallPipelineException(InstallFailureCode.STORAGE, "Downloaded package is missing")
            }
            failureStage = InstallFailureStage.INSTALL
            send(InstallEvent.Downloaded(savedPackage.id))
            send(
                InstallEvent.ExternalInstallerPrepared(
                    installerPackageName = installerPackageName,
                    savedPackageId = savedPackage.id,
                )
            )
            try {
                launcher.launch(
                    packageName = installerPackageName,
                    artifactUris = savedPackage.artifacts.map { it.uri },
                )
            } catch (error: Throwable) {
                if (error is CancellationException) throw error
                preferences.setMode(InstallerMode.STANDARD)
                throw InstallPipelineException(
                    InstallFailureCode.THIRD_PARTY_UNAVAILABLE,
                    error.message ?: "Selected package installer is unavailable",
                    error,
                )
            }
            send(
                InstallEvent.ExternalInstallerLaunched(
                    installerPackageName = installerPackageName,
                    savedPackageId = savedPackage.id,
                )
            )
        } catch (error: Throwable) {
            if (error is CancellationException) throw error
            val failure = error.toInstallFailure()
            send(InstallEvent.Failed(failure.code, failure.message ?: "Installation failed", failureStage))
        }
    }.flowOn(Dispatchers.IO)
}
