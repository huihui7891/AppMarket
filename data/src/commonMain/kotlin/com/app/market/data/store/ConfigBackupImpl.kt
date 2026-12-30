package com.app.market.data.store

import com.app.market.data.local.BooleanPreferenceKey
import com.app.market.data.local.PreferencesDataSource
import com.app.market.data.local.StringPreferenceKey
import com.app.market.data.local.preferences.InstallerPreferenceKeys
import com.app.market.data.local.preferences.ProxyPreferenceKeys
import com.app.market.data.local.preferences.ThemePreferenceKeys
import com.app.market.data.local.preferences.TranslationPreferenceKeys
import com.app.market.data.local.preferences.UpdatePreferenceKeys
import com.app.market.domain.repository.ConfigBackup
import com.app.market.data.local.PreferenceChanges
import com.app.market.domain.repository.ConfigRestore
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.JsonPrimitive

internal class ConfigBackupImpl(private val prefs: PreferencesDataSource) : ConfigBackup {
    // 只导出明确允许的设置，不遍历凭据、订阅、历史和缓存。
    private val keys = with(ThemePreferenceKeys) {
        listOf(EnableBlur, CardGlass, AppLanguage, LiquidBottomBarStyle, TopRightFunctions, EnableNavigationBadge,
            NavRailExpanded, EnablePredictiveBack, PageScale, ColorMode, ColorSource, SeedColor,
            PaletteStyle, ColorSpec, AmoledDark, HiddenTabs, BottomBarTabOrder, DownloadSourceBadge,
            BottomBarScaleOs4, BottomBarHeightOs4, BottomBarMarginOs4, BottomBarMarginClassic,
            BottomBarScaleClassic, BottomBarHeightClassic)
    } + with(UpdatePreferenceKeys) {
        listOf(ShowSystemUpdates, RemoveSearchAds, FilterQuickGames, FilterReservationApps,
            StripAppNameSubtitle, GooglePlayEngine, ExactSearch, SearchPreferHigherVersion,
            SearchShowMultipleSources, IncludePrereleaseUpdates, LogEnabled, PerformanceStats, LogMaxSize,
            AutoDeletePackage, GoogleRegion, HomePage, SearchSources, TodaySource, CommentSource,
            AppCategorySource, GameCategorySource, UpdateSource, ShowUpdateSource, PermanentIgnores,
            PageCacheEnabled, CheckTimeoutSeconds, ReceivePrerelease, UpdateSourcePriority, SearchSourcePriority)
    } + with(InstallerPreferenceKeys) {
        listOf(Mode, ThirdPartyInstallerPackage, DeletePackageAfterInstall, SaveToDownloads, ApkCopyEnabled,
            UserActionNotRequired, DeltaUpdate, DeltaFallbackNotice, MultiThreadDownload, DownloadEngine,
            DownloadConnections, DynamicPartCreation, ShowPartProgress, MinPartSize, PartMaxRetries,
            ConcurrentDownloads, XiaomiIslandOptimization, DownloadNotificationStyle, AutoCheckUpdates,
            InstallerSourceMode, CustomInstallerSource, ManualDexopt, DexoptMode, DexoptForce)
    } + with(ProxyPreferenceKeys) {
        listOf(Enabled, RandomPort, Type, Port, Mode, MixedPort, GithubMirrorEnabled, Backend)
    } + listOf(TranslationPreferenceKeys.Provider, TranslationPreferenceKeys.AiModel)

    @Serializable
    private data class Backup(
        val app: String,
        val formatVersion: Int,
        val createdAt: Long,
        val settings: Map<String, Map<String, JsonPrimitive?>>,
    )

    private val groups = keys.groupBy { it.namespace }
    private val json = Json { prettyPrint = true }

    override suspend fun exportJson(): String {
        val settings = groups.mapValues { (_, group) ->
            group.associate { key ->
                val value = when (key) {
                    is BooleanPreferenceKey -> prefs.readNullable(key)?.let { JsonPrimitive(it) }
                    is StringPreferenceKey -> prefs.read(key)?.let { JsonPrimitive(it) }
                }
                key.name to value
            }
        }
        return json.encodeToString(Backup("AppMarket", 1, kotlin.time.Clock.System.now().toEpochMilliseconds(), settings))
    }

    override fun prepareRestore(json: String): ConfigRestore {
        val backup = this.json.decodeFromString<Backup>(json)
        require(backup.app == "AppMarket" && backup.formatVersion == 1)
        val changes = backup.settings.mapValues { (namespace, values) ->
            val allowed = groups.getValue(namespace).associateBy { it.name }
            val strings = mutableMapOf<StringPreferenceKey, String?>()
            val booleans = mutableMapOf<BooleanPreferenceKey, Boolean?>()
            for ((name, value) in values) {
                when (val key = allowed.getValue(name)) {
                    is BooleanPreferenceKey -> {
                        require(value?.isString != true)
                        booleans[key] = value?.boolean
                    }
                    is StringPreferenceKey -> {
                        require(value == null || value.isString)
                        if (value != null && (key == ThemePreferenceKeys.PageScale || name.startsWith("bottom_bar_scale_") ||
                            name.startsWith("bottom_bar_height_") || name.startsWith("bottom_bar_margin_")
                        )) require(value.content.toFloat().isFinite())
                        strings[key] = value?.content
                    }
                }
            }
            PreferenceChanges(strings, booleans)
        }
        val count = backup.settings.values.sumOf { it.size }
        require(count > 0)
        return ConfigRestore(count) {
            changes.forEach { (namespace, values) -> prefs.update(namespace, values) }
        }
    }
}
