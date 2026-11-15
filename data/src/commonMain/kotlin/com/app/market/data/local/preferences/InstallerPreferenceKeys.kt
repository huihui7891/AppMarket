package com.app.market.data.local.preferences

import com.app.market.data.local.BooleanPreferenceKey
import com.app.market.data.local.StringPreferenceKey

private const val Namespace = "installer_prefs"

internal object InstallerPreferenceKeys {
    val Mode = StringPreferenceKey(Namespace, "mode")
    val ThirdPartyInstallerPackage = StringPreferenceKey(Namespace, "custom_pkg")
    val SaveToDownloads = BooleanPreferenceKey(Namespace, "save_to_downloads", default = false)
    val SaveToDownloadsMigrated = BooleanPreferenceKey(Namespace, "save_to_downloads_migrated")
    val LegacyDeleteAfterInstall = BooleanPreferenceKey(Namespace, "delete_after_install")
    val UserActionNotRequired = BooleanPreferenceKey(Namespace, "user_action_not_required", default = false)
    val DeltaUpdate = BooleanPreferenceKey(Namespace, "delta_update", default = true)
    val DeltaFallbackNotice = BooleanPreferenceKey(Namespace, "delta_fallback_notice", default = true)
    val MultiThreadDownload = BooleanPreferenceKey(Namespace, "multi_thread_download", default = true)
    val DownloadConnections = StringPreferenceKey(Namespace, "download_connections")
    /** ab-dm 的动态分段：某片下完后把剩余最大片劈开给空闲连接。 */
    val DynamicPartCreation = BooleanPreferenceKey(Namespace, "dynamic_part_creation", default = true)
    /** 最小分片大小（字节），低于它不再劈分。 */
    val MinPartSize = StringPreferenceKey(Namespace, "min_part_size")
    /** 单个分片的最大重试次数。 */
    val PartMaxRetries = StringPreferenceKey(Namespace, "part_max_retries")
    val ConcurrentDownloads = StringPreferenceKey(Namespace, "concurrent_downloads")
    val XiaomiIslandOptimization = BooleanPreferenceKey(Namespace, "xiaomi_island_optimization")
    val AutoCheckUpdates = BooleanPreferenceKey(Namespace, "auto_check_updates", default = true)
}
