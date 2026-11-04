package com.app.market.domain.repository

import com.app.market.domain.model.installer.InstallerMode

/** Persisted installer settings and availability of platform-dependent installer options. */
interface InstallerPreferencesRepository {
    suspend fun mode(): InstallerMode
    suspend fun setMode(mode: InstallerMode)
    suspend fun thirdPartyInstallerPackage(): String
    suspend fun setThirdPartyInstallerPackage(packageName: String)
    suspend fun saveToDownloads(): Boolean
    suspend fun setSaveToDownloads(enabled: Boolean)
    fun userActionNotRequiredConfigurable(): Boolean
    suspend fun userActionNotRequiredEnabled(): Boolean
    suspend fun setUserActionNotRequiredEnabled(enabled: Boolean)
    fun deltaUpdateSupported(): Boolean
    suspend fun deltaUpdateEnabled(): Boolean
    suspend fun setDeltaUpdateEnabled(enabled: Boolean)
    /** 大体积安装包按字节范围分片并发下载；关闭或单连接时按单连接下载。 */
    fun multiThreadDownloadSupported(): Boolean
    suspend fun multiThreadDownloadEnabled(): Boolean
    suspend fun setMultiThreadDownloadEnabled(enabled: Boolean)
    /** 分片并发连接数，取值 [1, 32]，1 表示单连接下载。 */
    suspend fun downloadConnections(): Int
    suspend fun setDownloadConnections(connections: Int)

    /** 同时下载的任务数量上限；超出的任务排队等待。 */
    suspend fun concurrentDownloads(): Int
    suspend fun setConcurrentDownloads(count: Int)

    /** 增量回退全量时弹提示，用于暴露尚未实现的补丁格式分支。 */
    suspend fun deltaFallbackNoticeEnabled(): Boolean
    suspend fun setDeltaFallbackNoticeEnabled(enabled: Boolean)

    /** 设备支持焦点通知（OS2）或超级岛（OS3），控制开关显隐。 */
    fun focusNotificationSupported(): Boolean

    /** 设备为超级岛（OS3 带岛胶囊）模式，控制开关的标题措辞。 */
    fun xiaomiIslandSupported(): Boolean
    suspend fun xiaomiIslandOptimizationEnabled(): Boolean
    suspend fun setXiaomiIslandOptimizationEnabled(enabled: Boolean)

    /** 每次启动时自动检查新版本（关于页「检查更新」下方开关）。 */
    suspend fun autoCheckUpdatesEnabled(): Boolean
    suspend fun setAutoCheckUpdatesEnabled(enabled: Boolean)
}
