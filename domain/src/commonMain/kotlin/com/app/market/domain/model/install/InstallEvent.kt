package com.app.market.domain.model.install

import com.app.market.domain.model.download.DownloadPartState

sealed interface InstallEvent {
    data object Preparing : InstallEvent
    data class Progress(
        val completed: Long,
        val total: Long,
        /** 分片分布快照；非分片下载时为空表。 */
        val parts: List<DownloadPartState> = emptyList(),
    ) : InstallEvent
    data class Downloaded(val savedPackageId: String) : InstallEvent
    data class SessionReady(val sessionId: Int, val savedPackageId: String?) : InstallEvent
    data class Committed(val sessionId: Int, val savedPackageId: String?) : InstallEvent
    data class ExternalInstallerPrepared(
        val installerPackageName: String,
        val savedPackageId: String,
    ) : InstallEvent

    data class ExternalInstallerLaunched(
        val installerPackageName: String,
        val savedPackageId: String,
    ) : InstallEvent

    data class Failed(
        val code: InstallFailureCode,
        val message: String,
        val stage: InstallFailureStage = InstallFailureStage.DOWNLOAD,
    ) : InstallEvent
}

enum class InstallFailureStage {
    DOWNLOAD,
    INSTALL,
}

enum class InstallFailureCode {
    UNKNOWN_SOURCES_PERMISSION,
    SHIZUKU_UNAVAILABLE,
    SHIZUKU_PERMISSION_DENIED,
    DHIZUKU_UNAVAILABLE,
    DHIZUKU_PERMISSION_DENIED,
    ROOT_UNAVAILABLE,
    THIRD_PARTY_UNAVAILABLE,
    NETWORK,
    STORAGE,
    INTEGRITY,
    SESSION,
    CANCELLED,
    UNKNOWN,
}