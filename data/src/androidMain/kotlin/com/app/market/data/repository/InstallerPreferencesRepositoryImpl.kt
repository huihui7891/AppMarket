package com.app.market.data.repository

import android.content.Context
import android.content.pm.ApplicationInfo
import android.os.Build
import com.app.market.data.install.HyperOsFocusCapability
import com.app.market.data.local.PreferenceChanges
import com.app.market.data.local.PreferencesDataSource
import com.app.market.data.local.preferences.InstallerPreferenceKeys
import com.app.market.domain.model.installer.InstallerMode
import com.app.market.domain.repository.InstallerPreferencesRepository
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

internal class InstallerPreferencesRepositoryImpl(
    private val context: Context,
    private val preferences: PreferencesDataSource,
) : InstallerPreferencesRepository {
    private val migrationMutex = Mutex()

    override suspend fun mode(): InstallerMode =
        InstallerMode.fromKey(preferences.read(InstallerPreferenceKeys.Mode))

    override suspend fun setMode(mode: InstallerMode) {
        preferences.put(InstallerPreferenceKeys.Mode, mode.key)
    }

    override suspend fun thirdPartyInstallerPackage(): String =
        preferences.read(InstallerPreferenceKeys.ThirdPartyInstallerPackage).orEmpty()

    override suspend fun setThirdPartyInstallerPackage(packageName: String) {
        preferences.put(InstallerPreferenceKeys.ThirdPartyInstallerPackage, packageName)
    }

    override suspend fun saveToDownloads(): Boolean {
        migrateSavePreference()
        return preferences.read(InstallerPreferenceKeys.SaveToDownloads)
    }

    override suspend fun setSaveToDownloads(enabled: Boolean) {
        migrateSavePreference()
        preferences.put(InstallerPreferenceKeys.SaveToDownloads, enabled)
    }

    override fun userActionNotRequiredConfigurable(): Boolean =
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                context.applicationInfo.flags and SYSTEM_APP_FLAGS == 0

    override suspend fun userActionNotRequiredEnabled(): Boolean =
        preferences.read(InstallerPreferenceKeys.UserActionNotRequired)

    override suspend fun setUserActionNotRequiredEnabled(enabled: Boolean) {
        preferences.put(InstallerPreferenceKeys.UserActionNotRequired, enabled)
    }

    override fun deltaUpdateSupported(): Boolean = true

    override suspend fun deltaUpdateEnabled(): Boolean =
        deltaUpdateSupported() && preferences.read(InstallerPreferenceKeys.DeltaUpdate)

    override suspend fun setDeltaUpdateEnabled(enabled: Boolean) {
        preferences.put(InstallerPreferenceKeys.DeltaUpdate, enabled && deltaUpdateSupported())
    }
    override fun multiThreadDownloadSupported(): Boolean = true
    override suspend fun multiThreadDownloadEnabled(): Boolean =
        multiThreadDownloadSupported() && preferences.read(InstallerPreferenceKeys.MultiThreadDownload)

    override suspend fun setMultiThreadDownloadEnabled(enabled: Boolean) {
        preferences.put(InstallerPreferenceKeys.MultiThreadDownload, enabled && multiThreadDownloadSupported())
    }
    override suspend fun autoCheckUpdatesEnabled(): Boolean =
        preferences.read(InstallerPreferenceKeys.AutoCheckUpdates)
    override suspend fun setAutoCheckUpdatesEnabled(enabled: Boolean) {
        preferences.put(InstallerPreferenceKeys.AutoCheckUpdates, enabled)
    }
    override suspend fun downloadConnections(): Int =
        preferences.read(InstallerPreferenceKeys.DownloadConnections)
            ?.toIntOrNull()?.coerceIn(DOWNLOAD_CONNECTIONS_RANGE)
            ?: DEFAULT_DOWNLOAD_CONNECTIONS

    override suspend fun setDownloadConnections(connections: Int) {
        preferences.put(
            InstallerPreferenceKeys.DownloadConnections,
            connections.coerceIn(DOWNLOAD_CONNECTIONS_RANGE).toString(),
        )
    }

    override suspend fun dynamicPartCreationEnabled(): Boolean =
        preferences.read(InstallerPreferenceKeys.DynamicPartCreation)

    override suspend fun setDynamicPartCreationEnabled(enabled: Boolean) {
        preferences.put(InstallerPreferenceKeys.DynamicPartCreation, enabled)
    }

    override suspend fun minPartSizeBytes(): Long =
        preferences.read(InstallerPreferenceKeys.MinPartSize)
            ?.toLongOrNull()?.coerceIn(MIN_PART_SIZE_RANGE)
            ?: DEFAULT_MIN_PART_SIZE

    override suspend fun setMinPartSizeBytes(size: Long) {
        preferences.put(
            InstallerPreferenceKeys.MinPartSize,
            size.coerceIn(MIN_PART_SIZE_RANGE).toString(),
        )
    }

    override suspend fun partMaxRetries(): Int =
        preferences.read(InstallerPreferenceKeys.PartMaxRetries)
            ?.toIntOrNull()?.coerceIn(PART_RETRIES_RANGE)
            ?: DEFAULT_PART_MAX_RETRIES

    override suspend fun setPartMaxRetries(count: Int) {
        preferences.put(
            InstallerPreferenceKeys.PartMaxRetries,
            count.coerceIn(PART_RETRIES_RANGE).toString(),
        )
    }

    override suspend fun concurrentDownloads(): Int =
        preferences.read(InstallerPreferenceKeys.ConcurrentDownloads)
            ?.toIntOrNull()?.coerceIn(CONCURRENT_DOWNLOADS_RANGE)
            ?: DEFAULT_CONCURRENT_DOWNLOADS

    override suspend fun setConcurrentDownloads(count: Int) {
        preferences.put(
            InstallerPreferenceKeys.ConcurrentDownloads,
            count.coerceIn(CONCURRENT_DOWNLOADS_RANGE).toString(),
        )
    }

    override suspend fun deltaFallbackNoticeEnabled(): Boolean =
        preferences.read(InstallerPreferenceKeys.DeltaFallbackNotice)

    override suspend fun setDeltaFallbackNoticeEnabled(enabled: Boolean) {
        preferences.put(InstallerPreferenceKeys.DeltaFallbackNotice, enabled)
    }

    override fun focusNotificationSupported(): Boolean =
        HyperOsFocusCapability.supportsFocus(context)

    override fun xiaomiIslandSupported(): Boolean =
        HyperOsFocusCapability.isIslandMode(context)

    override suspend fun xiaomiIslandOptimizationEnabled(): Boolean =
        preferences.read(InstallerPreferenceKeys.XiaomiIslandOptimization)

    override suspend fun setXiaomiIslandOptimizationEnabled(enabled: Boolean) {
        preferences.put(InstallerPreferenceKeys.XiaomiIslandOptimization, enabled)
    }

    private suspend fun migrateSavePreference() = migrationMutex.withLock {
        if (preferences.read(InstallerPreferenceKeys.SaveToDownloadsMigrated)) return@withLock
        val legacyDeleteAfterInstall = preferences.read(InstallerPreferenceKeys.LegacyDeleteAfterInstall)
        preferences.update(
            InstallerPreferenceKeys.SaveToDownloads.namespace,
            PreferenceChanges(
                booleans = mapOf(
                    InstallerPreferenceKeys.SaveToDownloads to !legacyDeleteAfterInstall,
                    InstallerPreferenceKeys.SaveToDownloadsMigrated to true,
                    InstallerPreferenceKeys.LegacyDeleteAfterInstall to null,
                )
            ),
        )
    }

    private companion object {
        const val SYSTEM_APP_FLAGS = ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP
        val DOWNLOAD_CONNECTIONS_RANGE = 1..32
        const val DEFAULT_DOWNLOAD_CONNECTIONS = 8

        /** 最小分片大小范围（256KB ~ 8MB），默认与 ab-dm 一致为 512KB。 */
        val MIN_PART_SIZE_RANGE = (256L * 1024)..(8L * 1024 * 1024)
        const val DEFAULT_MIN_PART_SIZE = 512L * 1024

        /** 分片重试次数范围，默认与 ab-dm 的 PART_MAX_TRIES 一致为 10。 */
        val PART_RETRIES_RANGE = 1..20
        const val DEFAULT_PART_MAX_RETRIES = 10
        val CONCURRENT_DOWNLOADS_RANGE = 1..8
        const val DEFAULT_CONCURRENT_DOWNLOADS = 3
}
}
