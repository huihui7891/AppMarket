package com.app.market.ui.screen

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.market.domain.model.market.AppSource
import com.app.market.domain.model.preference.HomePage
import com.app.market.platform.UiPlatform
import com.app.market.resources.Res
import com.app.market.resources.about
import com.app.market.resources.about_summary
import com.app.market.resources.app_detail
import com.app.market.resources.clipboard_link_detect
import com.app.market.resources.clipboard_link_detect_summary
import com.app.market.resources.device_profile
import com.app.market.resources.device_profile_summary
import com.app.market.resources.download_connections
import com.app.market.resources.download_connections_summary
import com.app.market.resources.concurrent_downloads
import com.app.market.resources.concurrent_downloads_summary
import com.app.market.resources.download_multi_thread
import com.app.market.resources.download_multi_thread_summary
import com.app.market.resources.downloading_apps
import com.app.market.resources.downloading_apps_summary
import com.app.market.resources.filter_quick_games
import com.app.market.resources.filter_quick_games_summary
import com.app.market.resources.filter_reservation_apps
import com.app.market.resources.filter_reservation_apps_summary
import com.app.market.resources.focus_notification_optimization
import com.app.market.resources.general
import com.app.market.resources.home_page
import com.app.market.resources.home_page_summary
import com.app.market.resources.ignored_apps
import com.app.market.resources.ignored_apps_summary
import com.app.market.resources.installer_delta_fallback_notice
import com.app.market.resources.installer_delta_fallback_notice_summary
import com.app.market.resources.installer_delta_update
import com.app.market.resources.installer_delta_update_summary
import com.app.market.resources.installer_section
import com.app.market.resources.installer_section_summary
import com.app.market.resources.manual_update
import com.app.market.resources.manual_update_summary
import com.app.market.resources.nav_search
import com.app.market.resources.nav_today
import com.app.market.resources.nav_updates
import com.app.market.resources.remove_search_ads
import com.app.market.resources.remove_search_ads_summary
import com.app.market.resources.saved_packages
import com.app.market.resources.saved_packages_summary
import com.app.market.resources.search_source
import com.app.market.resources.search_source_summary
import com.app.market.resources.app_category_source
import com.app.market.resources.app_category_source_summary
import com.app.market.resources.game_category_source
import com.app.market.resources.game_category_source_summary
import com.app.market.resources.show_update_source
import com.app.market.resources.show_update_source_summary
import com.app.market.resources.category_source
import com.app.market.resources.category_source_summary
import com.app.market.resources.settings_section_download_install
import com.app.market.resources.settings_section_sources
import com.app.market.resources.show_app_comments
import com.app.market.resources.show_app_comments_summary
import com.app.market.resources.show_promotions
import com.app.market.resources.show_promotions_summary
import com.app.market.resources.show_same_developer
import com.app.market.resources.show_same_developer_summary
import com.app.market.resources.show_system_apps
import com.app.market.resources.show_system_apps_summary
import com.app.market.resources.strip_name_subtitle
import com.app.market.resources.strip_name_subtitle_summary
import com.app.market.resources.theme
import com.app.market.resources.theme_summary
import com.app.market.resources.today_source
import com.app.market.resources.today_source_summary
import com.app.market.resources.update_history
import com.app.market.resources.update_history_summary
import com.app.market.resources.update_source
import com.app.market.resources.update_source_all
import com.app.market.resources.update_source_summary
import com.app.market.resources.xiaomi_island_optimization
import com.app.market.resources.xiaomi_island_optimization_summary
import com.app.market.ui.component.MarketScaffold
import com.app.market.ui.component.PageVerticalPadding
import com.app.market.ui.util.appSourceLabel
import com.app.market.viewmodel.InstallerSettingsViewModel
import com.app.market.viewmodel.UpdatesViewModel
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.preference.ArrowPreference
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.preference.WindowDropdownPreference
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

/** 设置二级分类页的 key，与 [Route.SettingsCategory.category] 对应。 */
object SettingsCategories {
    const val SOURCES = "sources"
    const val UPDATES = "updates"
    const val SEARCH = "search"
    const val APP_DETAIL = "detail"
    const val DOWNLOAD_INSTALL = "download_install"
    const val GENERAL = "general"
}

@Composable
fun SettingsCategoryScreen(
    category: String,
    updatesViewModel: UpdatesViewModel,
    installerSettingsViewModel: InstallerSettingsViewModel,
    onBack: () -> Unit,
    onNavigateIgnored: () -> Unit,
    onNavigateManualUpdate: () -> Unit,
    onNavigateUpdateHistory: () -> Unit,
    onNavigateSavedPackages: () -> Unit,
    onNavigateDownloadingApps: () -> Unit,
    onNavigateInstaller: () -> Unit,
    onNavigateDeviceProfile: () -> Unit,
    onNavigateTheme: () -> Unit,
    onNavigateAbout: () -> Unit,
) {
    val uiPlatform = koinInject<UiPlatform>()
    val appManagementSupported = uiPlatform.packageInstallationSupported
    val updatesState by updatesViewModel.uiState.collectAsStateWithLifecycle()
    val installerState by installerSettingsViewModel.uiState.collectAsStateWithLifecycle()
    val homePage by updatesViewModel.homePage.collectAsStateWithLifecycle()
    val searchSources by updatesViewModel.searchSources.collectAsStateWithLifecycle()
    val categorySource by updatesViewModel.categorySource.collectAsStateWithLifecycle()
    val appCategorySource by updatesViewModel.appCategorySource.collectAsStateWithLifecycle()
    val gameCategorySource by updatesViewModel.gameCategorySource.collectAsStateWithLifecycle()
    val todaySource by updatesViewModel.todaySource.collectAsStateWithLifecycle()
    val showAppComments by updatesViewModel.showAppComments.collectAsStateWithLifecycle()
    val showSameDeveloper by updatesViewModel.showSameDeveloper.collectAsStateWithLifecycle()
    val showPromotions by updatesViewModel.showPromotions.collectAsStateWithLifecycle()
    val stripAppNameSubtitle by updatesViewModel.stripAppNameSubtitle.collectAsStateWithLifecycle()
    val detectClipboardLinks by updatesViewModel.detectClipboardLinks.collectAsStateWithLifecycle()
    val selectedSource = AppSource.entries.firstOrNull { it in searchSources } ?: AppSource.Default.first()
    val selectedUpdateSource by updatesViewModel.updateSource.collectAsStateWithLifecycle()
    val showUpdateSource by updatesViewModel.showUpdateSource.collectAsStateWithLifecycle()
    // 「全部」= 任一支持更新的来源命中增量能力即展示对应开关
    val updateSourceSupportsDelta = selectedUpdateSource?.capabilities?.supportsDeltaUpdates
        ?: AppSource.entries.any { it.capabilities.supportsUpdates && it.capabilities.supportsDeltaUpdates }
    val searchCapabilities = selectedSource.capabilities

    val title = when (category) {
        SettingsCategories.SOURCES -> stringResource(Res.string.settings_section_sources)
        SettingsCategories.UPDATES -> stringResource(Res.string.nav_updates)
        SettingsCategories.SEARCH -> stringResource(Res.string.nav_search)
        SettingsCategories.APP_DETAIL -> stringResource(Res.string.app_detail)
        SettingsCategories.DOWNLOAD_INSTALL -> stringResource(Res.string.settings_section_download_install)
        else -> stringResource(Res.string.general)
    }
    MarketScaffold(title = title, onBack = onBack) { innerPadding, backdropModifier, scrollBehavior ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .then(backdropModifier)
                .scrollEndHaptic()
                .overScrollVertical()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + PageVerticalPadding,
                bottom = innerPadding.calculateBottomPadding() + PageVerticalPadding,
            ),
        ) {
            item {
                Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    when (category) {
                        SettingsCategories.SOURCES -> {
                            val updateSourceOptions = AppSource.entries.filter { it.capabilities.supportsUpdates }
                            val todaySourceOptions = AppSource.entries.filter { it.capabilities.supportsTodayFeed }
                            val categorySourceOptions = AppSource.CategorySourceOptions
                            val searchSourceOptions = AppSource.SearchSourceOptions
                            WindowDropdownPreference(
                                title = stringResource(Res.string.today_source),
                                summary = stringResource(Res.string.today_source_summary),
                                items = todaySourceOptions.map { appSourceLabel(it) },
                                selectedIndex = todaySourceOptions.indexOf(todaySource).coerceAtLeast(0),
                                onSelectedIndexChange = { updatesViewModel.setTodaySource(todaySourceOptions[it]) },
                            )
                            if (appManagementSupported) {
                                val updateSourceItems = listOf(stringResource(Res.string.update_source_all)) +
                                    updateSourceOptions.map { appSourceLabel(it) }
                                WindowDropdownPreference(
                                    title = stringResource(Res.string.update_source),
                                    summary = stringResource(Res.string.update_source_summary),
                                    items = updateSourceItems,
                                    selectedIndex = if (selectedUpdateSource == null) {
                                        0
                                    } else {
                                        updateSourceOptions.indexOf(selectedUpdateSource).coerceAtLeast(0) + 1
                                    },
                                    onSelectedIndexChange = { index ->
                                        updatesViewModel.setUpdateSource(
                                            if (index == 0) null else updateSourceOptions[index - 1]
                                        )
                                    },
                                )

                            }
                            WindowDropdownPreference(
                                title = stringResource(Res.string.search_source),
                                summary = stringResource(Res.string.search_source_summary),
                                items = searchSourceOptions.map { appSourceLabel(it) },
                                selectedIndex = searchSourceOptions.indexOf(selectedSource).coerceAtLeast(0),
                                onSelectedIndexChange = {
                                    updatesViewModel.setSearchSource(searchSourceOptions[it])
                                },
                            )
                            WindowDropdownPreference(
                                title = stringResource(Res.string.app_category_source),
                                summary = stringResource(Res.string.app_category_source_summary),
                                items = categorySourceOptions.map { appSourceLabel(it) },
                                selectedIndex = categorySourceOptions.indexOf(appCategorySource).coerceAtLeast(0),
                                onSelectedIndexChange = {
                                    updatesViewModel.setAppCategorySource(categorySourceOptions[it])
                                },
                            )
                            WindowDropdownPreference(
                                title = stringResource(Res.string.game_category_source),
                                summary = stringResource(Res.string.game_category_source_summary),
                                items = categorySourceOptions.map { appSourceLabel(it) },
                                selectedIndex = categorySourceOptions.indexOf(gameCategorySource).coerceAtLeast(0),
                                onSelectedIndexChange = {
                                    updatesViewModel.setGameCategorySource(categorySourceOptions[it])
                                },
                            )
                        }
                        SettingsCategories.UPDATES -> {
                            SwitchPreference(
                                title = stringResource(Res.string.show_system_apps),
                                summary = stringResource(Res.string.show_system_apps_summary),
                                checked = updatesState.showSystemUpdates,
                                onCheckedChange = updatesViewModel::setShowSystemUpdates,
                            )
                            if (installerState.deltaUpdateSupported && updateSourceSupportsDelta) {
                                SwitchPreference(
                                    title = stringResource(Res.string.installer_delta_update),
                                    summary = stringResource(Res.string.installer_delta_update_summary),
                                    checked = installerState.deltaUpdateEnabled,
                                    onCheckedChange = installerSettingsViewModel::setDeltaUpdateEnabled,
                                )
                                if (installerState.deltaUpdateEnabled) {
                                    SwitchPreference(
                                        title = stringResource(Res.string.installer_delta_fallback_notice),
                                        summary = stringResource(Res.string.installer_delta_fallback_notice_summary),
                                        checked = installerState.deltaFallbackNoticeEnabled,
                                        onCheckedChange = installerSettingsViewModel::setDeltaFallbackNoticeEnabled,
                                    )
                                }
                            }
                            ArrowPreference(
                                title = stringResource(Res.string.ignored_apps),
                                summary = stringResource(Res.string.ignored_apps_summary),
                                onClick = onNavigateIgnored,
                            )
                            ArrowPreference(
                                title = stringResource(Res.string.manual_update),
                                summary = stringResource(Res.string.manual_update_summary),
                                onClick = onNavigateManualUpdate,
                            )
                            ArrowPreference(
                                title = stringResource(Res.string.update_history),
                                summary = stringResource(Res.string.update_history_summary),
                                onClick = onNavigateUpdateHistory,
                            )
                        }
                        SettingsCategories.SEARCH -> {
                            if (searchCapabilities.supportsSearchAdsFilter) {
                                SwitchPreference(
                                    title = stringResource(Res.string.remove_search_ads),
                                    summary = stringResource(Res.string.remove_search_ads_summary),
                                    checked = updatesState.removeSearchAds,
                                    onCheckedChange = updatesViewModel::setRemoveSearchAds,
                                )
                            }
                            if (searchCapabilities.supportsQuickAppFilter) {
                                SwitchPreference(
                                    title = stringResource(Res.string.filter_quick_games),
                                    summary = stringResource(Res.string.filter_quick_games_summary),
                                    checked = updatesState.filterQuickGames,
                                    onCheckedChange = updatesViewModel::setFilterQuickGames,
                                )
                            }
                            if (searchCapabilities.supportsReservationFilter) {
                                SwitchPreference(
                                    title = stringResource(Res.string.filter_reservation_apps),
                                    summary = stringResource(Res.string.filter_reservation_apps_summary),
                                    checked = updatesState.filterReservationApps,
                                    onCheckedChange = updatesViewModel::setFilterReservationApps,
                                )
                            }
                        }
                        SettingsCategories.APP_DETAIL -> {
                            if (searchCapabilities.supportsPromotions) {
                                SwitchPreference(
                                    title = stringResource(Res.string.show_promotions),
                                    summary = stringResource(Res.string.show_promotions_summary),
                                    checked = showPromotions,
                                    onCheckedChange = updatesViewModel::setShowPromotions,
                                )
                            }
                            if (searchCapabilities.supportsComments) {
                                SwitchPreference(
                                    title = stringResource(Res.string.show_app_comments),
                                    summary = stringResource(Res.string.show_app_comments_summary),
                                    checked = showAppComments,
                                    onCheckedChange = updatesViewModel::setShowAppComments,
                                )
                            }
                            if (searchCapabilities.supportsSameDeveloperApps) {
                                SwitchPreference(
                                    title = stringResource(Res.string.show_same_developer),
                                    summary = stringResource(Res.string.show_same_developer_summary),
                                    checked = showSameDeveloper,
                                    onCheckedChange = updatesViewModel::setShowSameDeveloper,
                                )
                            }
                        }
                        SettingsCategories.DOWNLOAD_INSTALL -> {
                            val concurrentDownloadOptions = listOf(1, 2, 3, 4, 6, 8)
                            WindowDropdownPreference(
                                title = stringResource(Res.string.concurrent_downloads),
                                summary = stringResource(Res.string.concurrent_downloads_summary),
                                items = concurrentDownloadOptions.map { it.toString() },
                                selectedIndex = concurrentDownloadOptions
                                    .indexOf(installerState.concurrentDownloads)
                                    .coerceAtLeast(0),
                                onSelectedIndexChange = {
                                    installerSettingsViewModel.setConcurrentDownloads(
                                        concurrentDownloadOptions[it]
                                    )
                                },
                            )
                            if (installerState.multiThreadDownloadSupported) {
                                val downloadConnectionOptions = listOf(2, 4, 8, 16)
                                SwitchPreference(
                                    title = stringResource(Res.string.download_multi_thread),
                                    summary = stringResource(Res.string.download_multi_thread_summary),
                                    checked = installerState.multiThreadDownloadEnabled,
                                    onCheckedChange = installerSettingsViewModel::setMultiThreadDownloadEnabled,
                                )
                                if (installerState.multiThreadDownloadEnabled) {
                                    WindowDropdownPreference(
                                        title = stringResource(Res.string.download_connections),
                                        summary = stringResource(Res.string.download_connections_summary),
                                        items = downloadConnectionOptions.map { it.toString() },
                                        selectedIndex = downloadConnectionOptions
                                            .indexOf(installerState.downloadConnections)
                                            .coerceAtLeast(0),
                                        onSelectedIndexChange = {
                                            installerSettingsViewModel.setDownloadConnections(downloadConnectionOptions[it])
                                        },
                                    )
                                }
                            }
                            ArrowPreference(
                                title = stringResource(Res.string.downloading_apps),
                                summary = stringResource(Res.string.downloading_apps_summary),
                                onClick = onNavigateDownloadingApps,
                            )
                            if (installerState.installationSupported) {
                                ArrowPreference(
                                    title = stringResource(Res.string.saved_packages),
                                    summary = stringResource(Res.string.saved_packages_summary),
                                    onClick = onNavigateSavedPackages,
                                )
                                ArrowPreference(
                                    title = stringResource(Res.string.installer_section),
                                    summary = stringResource(Res.string.installer_section_summary),
                                    onClick = onNavigateInstaller,
                                )
                                if (installerState.focusNotificationSupported) {
                                    SwitchPreference(
                                        // OS3 带岛胶囊称「超级岛」，OS2 仅焦点通知
                                        title = stringResource(
                                            if (installerState.xiaomiIslandSupported) {
                                                Res.string.xiaomi_island_optimization
                                            } else {
                                                Res.string.focus_notification_optimization
                                            }
                                        ),
                                        summary = stringResource(Res.string.xiaomi_island_optimization_summary),
                                        checked = installerState.xiaomiIslandOptimizationEnabled,
                                        onCheckedChange = installerSettingsViewModel::setXiaomiIslandOptimizationEnabled,
                                    )
                                }
                            }
                        }
                        else -> {
                            // 通用：首页/名称精简/剪贴板识别/设备信息/主题/关于
                            val homePageOptions = if (appManagementSupported) {
                                listOf(HomePage.TODAY, HomePage.UPDATES, HomePage.SEARCH)
                            } else {
                                listOf(HomePage.TODAY, HomePage.SEARCH)
                            }
                            WindowDropdownPreference(
                                title = stringResource(Res.string.home_page),
                                summary = stringResource(Res.string.home_page_summary),
                                items = homePageOptions.map { stringResource(it.labelRes) },
                                selectedIndex = homePageOptions.indexOf(homePage).coerceAtLeast(0),
                                onSelectedIndexChange = { updatesViewModel.setHomePage(homePageOptions[it]) },
                            )
                            SwitchPreference(
                                title = stringResource(Res.string.strip_name_subtitle),
                                summary = stringResource(Res.string.strip_name_subtitle_summary),
                                checked = stripAppNameSubtitle,
                                onCheckedChange = updatesViewModel::setStripAppNameSubtitle,
                            )
                            SwitchPreference(
                                title = stringResource(Res.string.clipboard_link_detect),
                                summary = stringResource(Res.string.clipboard_link_detect_summary),
                                checked = detectClipboardLinks,
                                onCheckedChange = updatesViewModel::setDetectClipboardLinks,
                            )
                            ArrowPreference(
                                title = stringResource(Res.string.device_profile),
                                summary = stringResource(Res.string.device_profile_summary),
                                onClick = onNavigateDeviceProfile,
                            )
                            ArrowPreference(
                                title = stringResource(Res.string.theme),
                                summary = stringResource(Res.string.theme_summary),
                                onClick = onNavigateTheme,
                            )
                            ArrowPreference(
                                title = stringResource(Res.string.about),
                                summary = stringResource(Res.string.about_summary),
                                onClick = onNavigateAbout,
                            )
                        }
                    }
                }
            }
        }
    }
}

private val HomePage.labelRes
    get() = when (this) {
        HomePage.TODAY -> Res.string.nav_today
        HomePage.UPDATES -> Res.string.nav_updates
        HomePage.SEARCH -> Res.string.nav_search
    }