package com.app.market.ui.navigation
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.market.domain.model.market.AppSource
import com.app.market.domain.model.market.MarketLink
import com.app.market.domain.model.update.IgnoredUpdate
import com.app.market.resources.Res
import com.app.market.resources.later
import com.app.market.resources.no_change_log
import com.app.market.resources.update_available_title
import com.app.market.resources.update_downloading
import com.app.market.resources.update_now
import com.app.market.ui.component.AppTextButton
import com.app.market.ui.screen.AboutScreen
import com.app.market.ui.screen.AppDetailScreen
import com.app.market.ui.screen.DeviceProfileScreen
import com.app.market.ui.screen.DownloadingAppsScreen
import com.app.market.ui.screen.HistoricalVersionsScreen
import com.app.market.ui.screen.IgnoredAppsScreen
import com.app.market.ui.screen.InstallerSettingsScreen
import com.app.market.ui.screen.ManualUpdateScreen
import com.app.market.ui.screen.SavedPackagesScreen
import com.app.market.ui.screen.ThemeSettingsScreen
import com.app.market.ui.screen.TodayArticleScreen
import com.app.market.ui.screen.UpdateHistoryScreen
import com.app.market.viewmodel.AppDetailViewModel
import com.app.market.viewmodel.CategoryViewModel
import com.app.market.viewmodel.DeviceProfileViewModel
import com.app.market.viewmodel.DownloadingAppsViewModel
import com.app.market.viewmodel.HistoricalVersionsViewModel
import com.app.market.viewmodel.IgnoredAppsViewModel
import com.app.market.viewmodel.InstallerSettingsViewModel
import com.app.market.viewmodel.ManualUpdateViewModel
import com.app.market.viewmodel.SavedPackagesViewModel
import com.app.market.viewmodel.SearchViewModel
import com.app.market.viewmodel.SelfUpdateViewModel
import com.app.market.viewmodel.ThemeSettingsViewModel
import com.app.market.viewmodel.TodayViewModel
import com.app.market.viewmodel.UpdateHistoryViewModel
import com.app.market.viewmodel.UpdatesViewModel
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.viewmodel.koinViewModel
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.nav.core.NavDisplay
import top.yukonga.miuix.kmp.nav.core.NavDisplayEffects
import top.yukonga.miuix.kmp.nav.core.rememberNavBackStack
import top.yukonga.miuix.kmp.nav.core.rememberNavSystemCornerRadius
import top.yukonga.miuix.kmp.nav.transition.NavSwipeDirection
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowDialog

@Composable
fun AppNavigation(
    externalDetailLink: MarketLink? = null,
    externalDetailQuery: String? = null,
    onExternalDetailConsumed: (MarketLink) -> Unit = {},
    externalSearchKeyword: String? = null,
    onExternalSearchConsumed: (String) -> Unit = {},
    externalOpenDownloads: Boolean = false,
    onExternalDownloadsConsumed: () -> Unit = {},
) {
    val backStack = rememberNavBackStack<Route>(Route.Main)
    val navigator = remember { Navigator(backStack) }
    var pendingSearchKeyword by remember { mutableStateOf<String?>(null) }

    val updatesViewModel = koinViewModel<UpdatesViewModel>()
    val searchViewModel = koinViewModel<SearchViewModel>()
    val installerSettingsViewModel = koinViewModel<InstallerSettingsViewModel>()
    val todayViewModel = koinViewModel<TodayViewModel>()
    val categoryViewModel = koinViewModel<CategoryViewModel>()
    val selfUpdateViewModel = koinViewModel<SelfUpdateViewModel>()
    val swipeBackDirection = if (LocalLayoutDirection.current == LayoutDirection.Rtl) {
        NavSwipeDirection.RightToLeft
    } else {
        NavSwipeDirection.LeftToRight
    }

    // 每次进入应用自动检查新版本，有新版时弹出更新提示
    LaunchedEffect(Unit) { selfUpdateViewModel.check(userInitiated = false) }
    LaunchedEffect(externalDetailLink, externalDetailQuery) {
        val link = externalDetailLink ?: return@LaunchedEffect
        navigator.openMarketLink(link, externalDetailQuery)
        onExternalDetailConsumed(link)
    }

    // 外部搜索链接：先回主页面，再交由主页面切页执行
    LaunchedEffect(externalSearchKeyword) {
        val keyword = externalSearchKeyword ?: return@LaunchedEffect
        navigator.popUntil { it is Route.Main }
        pendingSearchKeyword = keyword
        onExternalSearchConsumed(keyword)
    }

    LaunchedEffect(externalOpenDownloads) {
        if (!externalOpenDownloads) return@LaunchedEffect
        if (navigator.current() != Route.DownloadingApps) {
            navigator.push(Route.DownloadingApps)
        }
        onExternalDownloadsConsumed()
    }

    CompositionLocalProvider(LocalNavigator provides navigator) {
        ClipboardLinkPrompt(onOpen = { navigator.openMarketLink(it) })
        SelfUpdateDialog(viewModel = selfUpdateViewModel)
        NavDisplay(
            backStack = backStack,
            onBack = { navigator.pop() },
            effects = NavDisplayEffects(
                enableCornerClip = true,
                cornerClipRadius = rememberNavSystemCornerRadius(),
                dimAmount = 0.5f,
            ),
        ) {
            entry<Route.Main> {
                MainPage(
                    navigator = navigator,
                    updatesViewModel = updatesViewModel,
                    searchViewModel = searchViewModel,
                    installerSettingsViewModel = installerSettingsViewModel,
                    todayViewModel = todayViewModel,
                    categoryViewModel = categoryViewModel,
                    pendingSearchKeyword = pendingSearchKeyword,
                    onPendingSearchConsumed = { pendingSearchKeyword = null },
                )
            }
            entry<Route.AppDetail>(swipeDismiss = swipeBackDirection) { route ->
                val vm = koinViewModel<AppDetailViewModel>()
                AppDetailScreen(
                    viewModel = vm,
                    appId = route.appId,
                    packageName = route.packageName,
                    externalQuery = route.externalQuery,
                    source = route.source,
                    onOpenDetail = {
                        navigator.push(
                            Route.AppDetail(
                                it.appId,
                                it.packageName,
                                it.displayName,
                                source = it.source,
                            )
                        )
                    },
                    onOpenHistory = { app ->
                        navigator.push(
                            Route.HistoricalVersions(
                                appId = app.appId,
                                packageName = app.packageName,
                                displayName = app.displayName,
                            )
                        )
                    },
                    onBack = { navigator.pop() },
                )
            }
            entry<Route.HistoricalVersions>(swipeDismiss = swipeBackDirection) { route ->
                val vm = koinViewModel<HistoricalVersionsViewModel>()
                HistoricalVersionsScreen(
                    viewModel = vm,
                    appId = route.appId,
                    packageName = route.packageName,
                    displayName = route.displayName,
                    onBack = { navigator.pop() },
                )
            }
            entry<Route.TodayArticle>(swipeDismiss = swipeBackDirection) { route ->
                TodayArticleScreen(
                    rId = route.rId,
                    viewModel = todayViewModel,
                    onOpenApp = {
                        navigator.push(
                            Route.AppDetail(
                                it.appId,
                                it.packageName,
                                it.displayName,
                                source = it.source,
                            )
                        )
                    },
                    onBack = { navigator.pop() },
                )
            }
            entry<Route.DeviceProfile>(swipeDismiss = swipeBackDirection) {
                val vm = koinViewModel<DeviceProfileViewModel>()
                DeviceProfileScreen(vm, onBack = { navigator.pop() })
            }
            entry<Route.IgnoredApps>(swipeDismiss = swipeBackDirection) {
                val vm = koinViewModel<IgnoredAppsViewModel>()
                IgnoredAppsScreen(
                    viewModel = vm,
                    onOpenDetail = {
                        val activeSource = updatesViewModel.updateSource.value
                        navigator.push(ignoredDetailRoute(it, activeSource))
                    },
                    onBack = { navigator.pop() },
                )
            }
            entry<Route.ManualUpdate>(swipeDismiss = swipeBackDirection) {
                val vm = koinViewModel<ManualUpdateViewModel>()
                ManualUpdateScreen(
                    viewModel = vm,
                    onOpenDetail = {
                        navigator.push(
                            Route.AppDetail(
                                it.appId,
                                it.packageName,
                                it.displayName,
                                source = it.source,
                            )
                        )
                    },
                    onBack = { navigator.pop() },
                )
            }
            entry<Route.UpdateHistory>(swipeDismiss = swipeBackDirection) {
                val vm = koinViewModel<UpdateHistoryViewModel>()
                UpdateHistoryScreen(
                    viewModel = vm,
                    onOpenDetail = {
                        navigator.push(
                            Route.AppDetail(
                                it.appId,
                                it.packageName,
                                it.displayName,
                                source = it.source
                                    ?: updatesViewModel.updateSource.value,
                            )
                        )
                    },
                    onBack = { navigator.pop() },
                )
            }
            entry<Route.SavedPackages>(swipeDismiss = swipeBackDirection) {
                val vm = koinViewModel<SavedPackagesViewModel>()
                SavedPackagesScreen(
                    viewModel = vm,
                    onBack = { navigator.pop() },
                )
            }
            entry<Route.DownloadingApps>(swipeDismiss = swipeBackDirection) {
                val vm = koinViewModel<DownloadingAppsViewModel>()
                DownloadingAppsScreen(
                    viewModel = vm,
                    onOpenDetail = {
                        val source = it.source
                            ?: updatesViewModel.searchSources.value.firstOrNull()
                            ?: AppSource.Default.first()
                        navigator.push(
                            Route.AppDetail(
                                it.appId,
                                it.packageName,
                                it.displayName,
                                source = source,
                            )
                        )
                    },
                    onBack = { navigator.pop() },
                )
            }
            entry<Route.InstallerSettings>(swipeDismiss = swipeBackDirection) {
                InstallerSettingsScreen(installerSettingsViewModel, onBack = { navigator.pop() })
            }
            entry<Route.About>(swipeDismiss = swipeBackDirection) {
                val uriHandler = LocalUriHandler.current
                val aboutState by selfUpdateViewModel.uiState.collectAsStateWithLifecycle()
                AboutScreen(
                    onBack = { navigator.pop() },
                    onOpenUrl = { uriHandler.openUri(it) },
                    onCheckUpdate = { selfUpdateViewModel.check(userInitiated = true) },
                    autoCheckUpdates = aboutState.autoCheck,
                    onAutoCheckUpdatesChange = selfUpdateViewModel::setAutoCheckUpdates,
                )
            }
            entry<Route.ThemeSettings>(swipeDismiss = swipeBackDirection) {
                val vm = koinViewModel<ThemeSettingsViewModel>()
                ThemeSettingsScreen(vm, onBack = { navigator.pop() })
            }
        }
    }
}

/** 检查到新版本时的更新弹窗；下载与安装由 [SelfUpdateViewModel] 驱动。 */
@Composable
private fun SelfUpdateDialog(viewModel: SelfUpdateViewModel) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val update = state.update
    WindowDialog(
        show = state.dialogVisible && update != null,
        title = update?.let { "${stringResource(Res.string.update_available_title)} ${it.tag}" }.orEmpty(),
        onDismissRequest = viewModel::consumeDialog,
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (state.downloading) {
                // 下载中：转圈 + 实时百分比
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    InfiniteProgressIndicator(size = 24.dp)
                    Text(
                        text = stringResource(Res.string.update_downloading, state.progressPercent ?: 0),
                        modifier = Modifier.weight(1f),
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                }
            } else {
                // 更新日志：纯文本可滚动，超长不截断
                Text(
                    text = update?.notes?.takeIf { it.isNotBlank() }
                        ?: stringResource(Res.string.no_change_log),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 280.dp)
                        .verticalScroll(rememberScrollState()),
                    color = MiuixTheme.colorScheme.onSurface,
                )
            }
            Row(modifier = Modifier.fillMaxWidth()) {
                AppTextButton(
                    modifier = Modifier.weight(1f),
                    text = stringResource(Res.string.later),
                    onClick = viewModel::consumeDialog,
                )
                Spacer(Modifier.width(16.dp))
                AppTextButton(
                    modifier = Modifier.weight(1f),
                    text = stringResource(Res.string.update_now),
                    enabled = !state.downloading,
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = viewModel::downloadAndInstall,
                )
            }
        }
    }
}
internal fun ignoredDetailRoute(entry: IgnoredUpdate, activeSource: AppSource): Route.AppDetail {
    val sameSource = entry.source == activeSource
    return Route.AppDetail(
        appId = if (sameSource) entry.appId else 0L,
        packageName = entry.packageName,
        displayName = entry.displayName,
        externalQuery = if (sameSource) null else "id=${entry.packageName}",
        source = activeSource,
    )
}

/**
 * 打开商店链接对应的详情页：链接指明的来源优先，未指明（通用 market://、Google Play 等）时用小米。
 * 小米详情沿用链接原有查询参数（含 ref 等），其余来源按包名 / 站内 id 加载。
 * vivo / OPPO / 三星 / 豌豆荚的详情需要站内 id，只带包名时按包名查不到，改由小米打开。
 */
internal fun Navigator.openMarketLink(link: MarketLink, xiaomiQuery: String? = null) {
    if (link.packageName.isBlank() && link.storeAppId <= 0L) return
    val source = link.source
        ?.takeIf { link.storeAppId > 0L || it in PackageResolvableSources }
        ?: AppSource.XIAOMI
    val target = Route.AppDetail(
        appId = link.storeAppId,
        packageName = link.packageName,
        displayName = link.packageName,
        externalQuery = if (source == AppSource.XIAOMI) xiaomiQuery ?: "id=${link.packageName}" else null,
        source = source,
    )
    if (current() != target) push(target)
}

/** 仅凭包名即可加载详情的来源（已用真实请求验证）。 */
private val PackageResolvableSources = setOf(AppSource.XIAOMI, AppSource.HUAWEI, AppSource.HONOR, AppSource.TAPTAP)

