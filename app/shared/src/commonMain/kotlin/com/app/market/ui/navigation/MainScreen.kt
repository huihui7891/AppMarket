package com.app.market.ui.navigation

import com.app.market.domain.diagnostic.AppLog
import androidx.compose.animation.core.Animatable
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.TileMode
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.anim.folmeSpring
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import com.app.market.ui.component.LocalMainTabActions
import com.app.market.ui.component.LocalMainTabDownloadStatusVisible
import androidx.compose.foundation.layout.size
import com.app.market.ui.component.backgroundAwarePage
import com.app.market.ui.component.backgroundAwareContainerColor
import com.app.market.ui.component.DownloadStatusButton
import com.app.market.ui.component.FloatingBottomBar
import com.app.market.ui.component.FloatingBottomBarItem
import com.app.market.ui.component.TopRightSearchButton
import com.app.market.ui.component.TopRightSelectAllButton
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.background
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import com.app.market.ui.theme.LocalAppBackgroundImage
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.roundToInt
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.RowScope
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.app.market.domain.model.market.MarketAppInfo
import com.app.market.domain.model.market.AppSource
import com.app.market.domain.model.download.DownloadPhase
import com.app.market.domain.model.preference.HomePage
import com.app.market.domain.model.theme.BottomBarTab
import com.app.market.domain.repository.ThemePreferencesRepository
import com.app.market.platform.UiPlatform
import com.app.market.resources.Res
import com.app.market.resources.downloading_apps
import com.app.market.resources.nav_search
import com.app.market.resources.nav_settings
import com.app.market.resources.nav_downloads
import com.app.market.resources.nav_today
import com.app.market.resources.nav_updates
import com.app.market.resources.nav_apps
import com.app.market.resources.nav_ranking
import com.app.market.resources.nav_games
import com.app.market.ui.component.blur.BlurredBar
import com.app.market.ui.component.blur.rememberBlurBackdrop
import com.app.market.ui.screen.CategoryTab
import com.app.market.ui.screen.RankingTab
import com.app.market.ui.screen.DownloadingAppsScreen
import com.app.market.ui.screen.SearchTab
import com.app.market.ui.screen.SettingsTab
import com.app.market.ui.screen.TodayTab
import com.app.market.ui.screen.UpdatesTab
import com.app.market.domain.model.market.AppCategory
import com.app.market.ui.theme.LocalOpaqueSurface
import com.app.market.ui.theme.LocalLiquidBottomBarStyle
import com.app.market.ui.theme.LocalEnableNavigationBadge
import com.app.market.ui.util.rememberIsWideScreen
import com.app.market.viewmodel.CategoryViewModel
import com.app.market.viewmodel.DownloadingAppsViewModel
import com.app.market.viewmodel.InstallerSettingsViewModel
import com.app.market.viewmodel.SearchViewModel
import com.app.market.viewmodel.TodayViewModel
import com.app.market.viewmodel.UpdatesViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import com.app.market.i18n.appStringResource as stringResource
import org.koin.compose.koinInject
import top.yukonga.miuix.kmp.basic.Badge
import top.yukonga.miuix.kmp.basic.BadgedBox
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.NavigationBar
import top.yukonga.miuix.kmp.basic.NavigationBarItem
import top.yukonga.miuix.kmp.basic.NavigationRail
import top.yukonga.miuix.kmp.basic.NavigationRailItem
import top.yukonga.miuix.kmp.basic.NavigationRailValue
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.glass.GlassNavigationBar
import top.yukonga.miuix.kmp.glass.GlassNavigationRail
import top.yukonga.miuix.kmp.glass.GlassNavigationRailDefaults
import top.yukonga.miuix.kmp.glass.rememberGlassNavigationRailState
import top.yukonga.miuix.kmp.glass.GlassNavigationItem
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.rememberNavigationRailState
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.PagerNavigationSpringSpec
import top.yukonga.miuix.kmp.utils.springAnimateToPage
import top.yukonga.miuix.kmp.material.GlassStyles
import com.app.market.resources.ignore_once
import com.app.market.resources.ignore_permanent
import com.app.market.ui.component.AppButtonText
import com.app.market.ui.component.imageBackgroundCapsule
import com.app.market.ui.component.rememberOverlayBackdrop
import com.app.market.ui.theme.glassAccentFill
import com.app.market.ui.theme.glassNeutralSolid
import com.app.market.ui.theme.isGlassMode
import top.yukonga.miuix.kmp.glass.GlassDialogButtonDefaults
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassSearchOverlayDefaults
import top.yukonga.miuix.kmp.glass.glassPanel
import top.yukonga.miuix.kmp.material.GlassShape
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import com.app.market.ui.component.AppIcons

private val IgnoreButtonHeight = 50.dp

// 主页签集合按平台能力裁剪：桌面端（无法扫描已装应用 / 安装）不含「更新」。
private enum class MainTab { Today, Ranking, Updates, Search, Downloads, Settings }
private fun MainTab.barTabKey(): String? = when (this) {
    MainTab.Today -> BottomBarTab.TODAY.key
    MainTab.Ranking -> BottomBarTab.RANKING.key
    MainTab.Updates -> BottomBarTab.UPDATES.key
    MainTab.Search -> BottomBarTab.SEARCH.key
    MainTab.Downloads -> BottomBarTab.DOWNLOADS.key
    MainTab.Settings -> null
}

/** 右上角功能配置用的页面 key（与主题设置弹框里的行一一对应）。 */
private fun MainTab.topRightKey(): String = when (this) {
    MainTab.Today -> "today"
    MainTab.Ranking -> "ranking"
    MainTab.Updates -> "updates"
    MainTab.Search -> "search"
    MainTab.Downloads -> "downloads"
    MainTab.Settings -> "settings"
}

@Composable
fun MainPage(
    navigator: Navigator,
    updatesViewModel: UpdatesViewModel,
    searchViewModel: SearchViewModel,
    installerSettingsViewModel: InstallerSettingsViewModel,
    todayViewModel: TodayViewModel,
    categoryViewModel: CategoryViewModel,
    downloadViewModel: DownloadingAppsViewModel,
    pendingSearchKeyword: String? = null,
    onPendingSearchConsumed: () -> Unit = {},
) {
    val rootThemePreferences = koinInject<ThemePreferencesRepository>()
    val rootHiddenTabs by rootThemePreferences.hiddenTabs.collectAsStateWithLifecycle()
    val rootTopRightFunctions by rootThemePreferences.topRightFunctions.collectAsStateWithLifecycle()
    val rootBottomBarTabOrder by rootThemePreferences.bottomBarTabOrder.collectAsStateWithLifecycle()
    // 记录最近所在页（跨热重载存活），底栏重建后停回原页
    var retainedPage by remember { mutableIntStateOf(-1) }
    // 底栏标签集合/顺序变化（手动隐藏、右上角功能接管、拖动排序）→ 整体重建主界面（等效退出重启），
    // 规避标签变化后导航点击状态残留卡死、点击无动画（历史修复的同一思路，覆盖到全部变化源）
    key(
        rootHiddenTabs.sorted().joinToString(",") + "|" +
            rootTopRightFunctions.values.sorted().joinToString(",") + "|" +
            rootBottomBarTabOrder.joinToString(","),
    ) {
    val uiPlatform = koinInject<UiPlatform>()
    val themePreferences = koinInject<ThemePreferencesRepository>()
    val preferencesInitialized by themePreferences.initialized.collectAsStateWithLifecycle()
    val liquidBottomBarStyle = LocalLiquidBottomBarStyle.current
    // 底栏外观：OS4 与 iOS 各存一份（设置 → 主题 → 底栏自定义）
    val bottomBarScaleOs4 by themePreferences.bottomBarScaleOs4.collectAsStateWithLifecycle()
    val bottomBarHeightOs4 by themePreferences.bottomBarHeightOs4.collectAsStateWithLifecycle()
    val bottomBarMarginOs4 by themePreferences.bottomBarMarginOs4.collectAsStateWithLifecycle()
    val bottomBarScaleClassic by themePreferences.bottomBarScaleClassic.collectAsStateWithLifecycle()
    val bottomBarHeightClassic by themePreferences.bottomBarHeightClassic.collectAsStateWithLifecycle()
    val bottomBarMarginClassic by themePreferences.bottomBarMarginClassic.collectAsStateWithLifecycle()
    val isClassicBar = liquidBottomBarStyle == "classic"
    val bottomBarScale = if (isClassicBar) bottomBarScaleClassic else bottomBarScaleOs4
    val bottomBarHeight = if (isClassicBar) bottomBarHeightClassic else bottomBarHeightOs4
    val bottomBarMargin = if (isClassicBar) bottomBarMarginClassic else bottomBarMarginOs4
    // 底栏放大用「密度放大」而不是缩放图层：矢量重新栅格，放大后不模糊
    val baseDensity = LocalDensity.current
    val barDensity = remember(baseDensity, bottomBarScale) {
        Density(baseDensity.density * bottomBarScale, baseDensity.fontScale * bottomBarScale)
    }
    val topRightFunctions by themePreferences.topRightFunctions.collectAsStateWithLifecycle()
    // 右上角功能开启的入口自动隐藏对应底栏标签
    val functionHiddenTabs = remember(topRightFunctions) {
        buildSet {
            if (topRightFunctions.values.any { it == "search" }) add(BottomBarTab.SEARCH.key)
            if (topRightFunctions.values.any { it == "download" }) add(BottomBarTab.DOWNLOADS.key)
        }
    }
    // 前后台：进前台强制拉一次更新；退后台取消本轮，避免回来就报“某某来源超时”。
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> {
                    updatesViewModel.onEnterForeground()
                    categoryViewModel.refreshRepositoryInstalledState()
                }
                Lifecycle.Event.ON_STOP -> updatesViewModel.suspendCheck()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        // 首次注册时若已经在前台（冷启动即 STARTED），不会收到 ON_START，这里补一次
        if (lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            updatesViewModel.onEnterForeground()
        }
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val updatesState by updatesViewModel.uiState.collectAsStateWithLifecycle()
    val hasDownloadSpeed by remember(downloadViewModel) {
        downloadViewModel.downloadStates
            .map { states -> states.values.any { it.phase == DownloadPhase.DOWNLOADING && it.speedBps > 0L } }
            .distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = false)
    val multiSelectMode by updatesViewModel.multiSelect.collectAsStateWithLifecycle()
    val multiSelected by updatesViewModel.multiSelected.collectAsStateWithLifecycle()
    val appManagementSupported = uiPlatform.packageInstallationSupported
    val hiddenTabs by themePreferences.hiddenTabs.collectAsStateWithLifecycle()
    val bottomBarTabOrder by themePreferences.bottomBarTabOrder.collectAsStateWithLifecycle()
    val tabs = remember(appManagementSupported, hiddenTabs, bottomBarTabOrder, functionHiddenTabs) {
        val orderIndex = bottomBarTabOrder.withIndex().associate { (i, key) -> key to i }
        buildList {
            add(MainTab.Today)
            add(MainTab.Ranking)
            if (appManagementSupported) add(MainTab.Updates)
            add(MainTab.Search)
            add(MainTab.Downloads)
            add(MainTab.Settings)
        }
            .filterNot { it.barTabKey() in hiddenTabs }
            .filterNot { it.barTabKey() in functionHiddenTabs }
            // 按设置页拖动后保存的顺序排序；无记录的标签保持默认相对顺序垫底
            .sortedBy { tab -> tab.barTabKey()?.let { orderIndex[it] } ?: Int.MAX_VALUE }
    }
    val searchPage = tabs.indexOf(MainTab.Search)
    fun homeIndexOf(page: HomePage): Int =
        tabs.indexOf(page.toTab()).takeIf { it >= 0 } ?: 0

    // Initial page reads the seeded value once (no launch jump); reactive for the Back target.
    val homePage by updatesViewModel.homePage.collectAsStateWithLifecycle()
    // tab 集合变化（含隐藏底栏标签）时用 key() 重建 PagerState，页面 clamp 回新范围；
    // retainedPage 声明在 key 之外，热重载后据此恢复到切换前所在页。
    val tabsSignature = tabs.joinToString(separator = ",") { it.name }
    val pagerState = key(tabsSignature) {
        rememberPagerState(
            initialPage = if (retainedPage >= 0) {
                retainedPage.coerceIn(0, (tabs.size - 1).coerceAtLeast(0))
            } else {
                homeIndexOf(updatesViewModel.homePage.value)
            },
            pageCount = { tabs.size },
        )
    }
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }.collect { retainedPage = it }
    }
    val mainPagerState = rememberMainPagerState(pagerState)
    val selectedPage = mainPagerState.selectedPage
    val isWideScreen = rememberIsWideScreen()
    var notificationPermissionRequested by remember { mutableStateOf(false) }
    var searchFocusRequestId by remember { mutableIntStateOf(0) }
    val onSearchTabClick = {
        if (searchPage < 0) {
            // 搜索标签已被隐藏：外部搜索入口退化为提示，由调用方保持当前页
        } else if (selectedPage == searchPage && !mainPagerState.isNavigating) {
            searchFocusRequestId += 1
        } else {
            mainPagerState.animateToPage(searchPage)
        }
    }
    val onTabClick: (Int, MainTab) -> Unit = { index, tab ->
        if (tab == MainTab.Search) onSearchTabClick() else mainPagerState.animateToPage(index)
    }
    val startInitialCheckAfterAppListPermission = {
        val launched = uiPlatform.requestInstalledAppsPermission {
            updatesViewModel.startInitialCheck()
        }
        if (!launched) updatesViewModel.startInitialCheck()
    }

    LaunchedEffect(pendingSearchKeyword) {
        val keyword = pendingSearchKeyword ?: return@LaunchedEffect
        if (searchPage >= 0) mainPagerState.animateToPage(searchPage)
        if (keyword.isNotEmpty()) searchViewModel.searchWith(keyword) else searchFocusRequestId += 1
        onPendingSearchConsumed()
    }

    // Keep selectedPage (nav-bar highlight + per-tab gating) in sync when the user swipes the pager,
    // not just when a tab is tapped (animateToPage).
    LaunchedEffect(mainPagerState.pagerState.currentPage) {
        mainPagerState.syncPage()
    }

    val onMain = navigator.current() is Route.Main
    LaunchedEffect(onMain, selectedPage, tabs) {
        if (onMain) AppLog.screen = tabs.getOrNull(selectedPage)?.name ?: "Main"
    }
    LaunchedEffect(selectedPage, tabs) {
        todayViewModel.setPageVisible(tabs.getOrNull(selectedPage) == MainTab.Today)
    }

    // Update checking (and its permission dance) only applies where app management is supported.
    LaunchedEffect(Unit) {
        if (appManagementSupported && !notificationPermissionRequested) {
            notificationPermissionRequested = true
            val launched = uiPlatform.requestPostNotificationsPermission {
                startInitialCheckAfterAppListPermission()
            }
            if (!launched) startInitialCheckAfterAppListPermission()
        }
    }

    MainScreenBackHandler(
        mainPagerState,
        navigator,
        homeIndexOf(homePage),
        multiSelectMode = multiSelectMode,
        onExitMultiSelect = { updatesViewModel.exitMultiSelect() },
    )

    val openDetail: (MarketAppInfo) -> Unit = { app ->
        // 搜索页可能给出 vivo 条目，详情要打对应源的接口
        navigator.push(Route.AppDetail(app.appId, app.packageName, app.displayName, source = app.source))
    }

    val pagerContent: @Composable (Modifier, Dp) -> Unit = { pagerModifier, bottomPadding ->
        HorizontalPager(
            modifier = pagerModifier,
            state = mainPagerState.pagerState,
            flingBehavior = PagerDefaults.flingBehavior(
                state = mainPagerState.pagerState,
                snapAnimationSpec = PagerNavigationSpringSpec,
            ),
            overscrollEffect = null,
            verticalAlignment = Alignment.Top,
        ) { page ->
            val tab = tabs[page]
            val topRight = topRightFunctions[tab.topRightKey()] ?: "off"
            val selectUpdates = tab == MainTab.Updates && multiSelectMode
            val actions: @Composable RowScope.() -> Unit = {
                when {
                    selectUpdates -> TopRightSelectAllButton(
                        onClick = { updatesViewModel.toggleMultiSelectAll() },
                        active = updatesState.updates.isNotEmpty() && multiSelected.size >= updatesState.updates.size,
                    )
                    topRight == "search" -> TopRightSearchButton(onClick = { navigator.push(Route.Search) })
                    topRight == "download" -> {
                        val states by downloadViewModel.downloadStates.collectAsStateWithLifecycle()
                        val icons by downloadViewModel.iconOverrides.collectAsStateWithLifecycle()
                        DownloadStatusButton(
                            states = states.values,
                            iconOverrides = icons,
                            onClick = { navigator.push(Route.DownloadingApps) },
                        )
                    }
                }
            }
            val showAction = tab != MainTab.Downloads && (selectUpdates || topRight == "search" || topRight == "download")
            val showDownloadStatus = showAction && !selectUpdates && topRight == "download" && hasDownloadSpeed
            CompositionLocalProvider(
                LocalMainTabActions provides if (showAction) actions else null,
                LocalMainTabDownloadStatusVisible provides showDownloadStatus,
            ) {
                when (tab) {
                    MainTab.Today -> TodayTab(
                        viewModel = todayViewModel,
                        updatesViewModel = updatesViewModel.takeIf { appManagementSupported },
                        bottomPadding = bottomPadding,
                        onClickViewUpdates = { tabs.indexOf(MainTab.Updates).takeIf { it >= 0 }?.let(mainPagerState::animateToPage) },
                        onClickArticle = { article ->
                            // 今日页条目一律先进卡片页（小米/ TapTap 的图文推荐、好游快爆的应用推荐都一样），
                            // 卡片里再点应用才进详情，行为统一。
                            if (article.rId.isNotBlank()) {
                                navigator.push(Route.TodayArticle(article.rId))
                            }
                        },
                    )

                    // 游戏与应用合并成一个「榜单」页：页内切换游戏榜 / 软件榜
                    MainTab.Ranking -> RankingTab(
                        viewModel = categoryViewModel,
                        bottomPadding = bottomPadding,
                        onOpenDetail = openDetail,
                        isCurrentPage = selectedPage == tabs.indexOf(MainTab.Ranking),
                    )

                    MainTab.Updates -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) {
                        val backdrop = if (multiSelectMode) rememberLayerBackdrop() else null
                        val navInset = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
                        UpdatesTab(
                            viewModel = updatesViewModel,
                            bottomPadding = if (multiSelectMode) navInset + IgnoreButtonHeight + 20.dp else bottomPadding,
                            onOpenDetail = openDetail,
                            modifier = if (backdrop != null) Modifier.layerBackdrop(backdrop) else Modifier,
                        )
                        if (backdrop != null) {
                            Row(
                                modifier = Modifier.navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 20.dp)
                                    .widthIn(max = 380.dp).fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                val shape = GlassShape(IgnoreButtonHeight / 2)
                                val glass = isGlassMode()
                                val button = if (glass) Modifier.weight(1f).imageBackgroundCapsule(
                                    backdrop = rememberOverlayBackdrop(backdrop),
                                    cornerRadius = IgnoreButtonHeight / 2,
                                    showShadow = true,
                                    blurRadius = 14.dp,
                                ) else Modifier.weight(1f).glassPanel(
                                    backdrop = backdrop,
                                    shape = shape,
                                    style = GlassStyles.BionicMediumRegular,
                                    material = GlassSearchOverlayDefaults.material(),
                                    stroke = GlassSearchOverlayDefaults.stroke(),
                                    shadow = GlassSearchOverlayDefaults.shadow(),
                                    shading = false,
                                    fallback = Modifier.clip(shape).background(MiuixTheme.colorScheme.surfaceContainerHigh),
                                )
                                GlassDialogButton(
                                    onClick = updatesViewModel::ignoreSelectedOnce,
                                    modifier = button,
                                    cornerRadius = IgnoreButtonHeight / 2,
                                    minHeight = IgnoreButtonHeight,
                                    colors = ButtonDefaults.buttonColorsPrimary().copy(color = if (glass) glassAccentFill() else MiuixTheme.colorScheme.primary.copy(alpha = 0.78f)),
                                ) {
                                    AppButtonText(stringResource(Res.string.ignore_once), textStyle = MiuixTheme.textStyles.button)
                                }
                                GlassDialogButton(
                                    onClick = updatesViewModel::ignoreSelectedPermanent,
                                    modifier = button,
                                    cornerRadius = IgnoreButtonHeight / 2,
                                    minHeight = IgnoreButtonHeight,
                                    colors = if (glass) ButtonDefaults.buttonColors(color = glassNeutralSolid())
                                        else GlassDialogButtonDefaults.buttonColors(),
                                ) {
                                    AppButtonText(stringResource(Res.string.ignore_permanent), textStyle = MiuixTheme.textStyles.button)
                                }
                            }
                        }
                    }

                    MainTab.Search -> SearchTab(
                        viewModel = searchViewModel,
                        updatesViewModel = updatesViewModel,
                        bottomPadding = bottomPadding,
                        onOpenDetail = openDetail,
                        isCurrentPage = selectedPage == searchPage,
                        focusRequestId = searchFocusRequestId,
                        isMainTab = true,
                    )
                    MainTab.Downloads -> DownloadingAppsScreen(
                        viewModel = downloadViewModel,
                        onOpenDetail = { state ->
                            val source = state.source
                                ?: updatesViewModel.searchSources.value.firstOrNull()
                                ?: AppSource.Default.first()
                            navigator.push(
                                Route.AppDetail(
                                    state.appId,
                                    state.packageName,
                                    state.displayName,
                                    source = source,
                                ),
                            )
                        },
                        bottomPadding = bottomPadding,
                    )

                    MainTab.Settings -> SettingsTab(
                        bottomPadding = bottomPadding,
                        appManagementSupported = appManagementSupported,
                        onNavigateCategory = { navigator.push(Route.SettingsCategory(it)) },
                        onNavigateTheme = { navigator.push(Route.ThemeSettings) },
                    )
                }
            }
        }
    }

    if (isWideScreen && LocalAppBackgroundImage.current == null && isRuntimeShaderSupported()) {
        val rail = key(preferencesInitialized) {
            rememberGlassNavigationRailState(initialExpanded = themePreferences.navRailExpanded.value)
        }
        LaunchedEffect(rail.expanded, preferencesInitialized) {
            if (preferencesInitialized) themePreferences.setNavRailExpanded(rail.expanded)
        }
        val railWidth = GlassNavigationRailDefaults.ExpandedWidth + GlassNavigationRailDefaults.Margin * 2
        val barHeight = GlassNavigationRailDefaults.CollapsedTop + GlassNavigationRailDefaults.CollapsedHeight
        val backdrop = rememberLayerBackdrop(backgroundColor = LocalOpaqueSurface.current)
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))) {
            Box(Modifier.fillMaxSize().layerBackdrop(backdrop)) {
                pagerContent(
                    Modifier.fillMaxSize().padding(start = railWidth * rail.progress, top = barHeight * (1f - rail.progress)),
                    0.dp,
                )
            }
            if (preferencesInitialized) {
                GlassNavigationRail(
                    items = tabs.map { tab ->
                        val label = stringResource(tab.labelRes)
                        GlassNavigationItem(icon = tab.icon, label = label, contentDescription = label)
                    },
                    selectedIndex = selectedPage,
                    onSelect = { index -> onTabClick(index, tabs[index]) },
                    state = rail,
                    backdrop = backdrop,
                    defaultWindowInsetsPadding = false,
                )
            }
        }
    } else if (isWideScreen) {
        Scaffold(modifier = Modifier.fillMaxSize().backgroundAwarePage(), containerColor = backgroundAwareContainerColor()) { _ ->
            Row(Modifier.fillMaxSize()) {
                if (preferencesInitialized) {
                    val railState = rememberNavigationRailState(
                        initialValue = if (themePreferences.navRailExpanded.value) {
                            NavigationRailValue.Expanded
                        } else {
                            NavigationRailValue.Collapsed
                        },
                    )
                    LaunchedEffect(railState.currentValue) {
                        themePreferences.setNavRailExpanded(railState.isExpanded)
                    }
                    NavigationRail(state = railState) {
                        tabs.forEachIndexed { index, tab ->
                            NavigationRailItem(
                                selected = selectedPage == index,
                                onClick = { onTabClick(index, tab) },
                                icon = tab.icon,
                                label = stringResource(tab.labelRes),
                            )
                        }
                    }
                }
                pagerContent(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        // The rail already absorbed the start-side cutout/nav-bar insets; the end
                        // side has no rail, so pad it here (and mark it consumed for descendants).
                        .consumeWindowInsets(
                            WindowInsets.displayCutout.union(WindowInsets.navigationBars)
                                .only(WindowInsetsSides.Start),
                        )
                        .windowInsetsPadding(
                            WindowInsets.systemBars.union(WindowInsets.displayCutout)
                                .only(WindowInsetsSides.End),
                        ),
                    WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
                )
            }
        }
    } else {
        val blurBackdrop = rememberBlurBackdrop()
        val blurActive = blurBackdrop != null
        val barColor = if (blurActive) Color.Transparent else backgroundAwareContainerColor()
        val surfaceColor = LocalOpaqueSurface.current
        val backgroundImage = LocalAppBackgroundImage.current
        // rc06 自动录制页面内容，底栏只需在内容下方补上底色或壁纸。
        val glassBackdrop = rememberLayerBackdrop(
            onDrawUnderlay = {
                if (backgroundImage == null) {
                    drawRect(surfaceColor)
                } else if (size.width > 0f && size.height > 0f) {
                    val scale = maxOf(size.width / backgroundImage.width, size.height / backgroundImage.height)
                    val width = (backgroundImage.width * scale).roundToInt()
                    val height = (backgroundImage.height * scale).roundToInt()
                    drawImage(
                        image = backgroundImage,
                        dstOffset = IntOffset(((size.width - width) / 2f).roundToInt(), ((size.height - height) / 2f).roundToInt()),
                        dstSize = IntSize(width, height),
                    )
                }
            },
        )
        Scaffold(
            modifier = Modifier.fillMaxSize().backgroundAwarePage(),
            containerColor = backgroundAwareContainerColor(),
            bottomBar = bar@{
                if (multiSelectMode && tabs.getOrNull(selectedPage) == MainTab.Updates) return@bar
                val barVisible = navigator.current() is Route.Main
                Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                    val classicBar: @Composable () -> Unit = {
                        BlurredBar(backdrop = blurBackdrop, blurActive = blurActive) {
                            NavigationBar(color = barColor) {
                                tabs.forEachIndexed { index, tab ->
                                    NavigationBarItem(
                                        modifier = Modifier.weight(1f),
                                        selected = selectedPage == index,
                                        onClick = { onTabClick(index, tab) },
                                        icon = tab.icon,
                                        label = stringResource(tab.labelRes),
                                        badge = navigationBadge(tab, updatesState.updates.size),
                                    )
                                }
                            }
                        }
                    }
                    if (!isRuntimeShaderSupported()) {
                        classicBar()
                    } else if (liquidBottomBarStyle == "classic") {
                        // iOS = 液态玻璃底栏（自绘玻璃条：折射高光 + 液滴形变）
                        // 每项宽度由「图标间距」滑条决定
                        BoxWithConstraints(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.BottomCenter) {
                        // 每项宽度 = 「图标间距」滑条值；整条超出屏宽时钳到屏宽
                        // 布局宽度按缩放反算：放大时布局变小、视觉不变，绝不溢屏
                        val baseWidth = linearBottomBarWidth(maxWidth, tabs.size, bottomBarMargin, 8.dp)
                        val classicLayoutWidth = baseWidth / bottomBarScale
                        // 每项宽度取「间距」滑条值：行内左右各 4dp 留白已在 baseWidth 里预留
                        // 同样按缩放反算，否则放大后 minWidth 会把行撑出 barWidth
                        val classicItemWidth = (baseWidth - 8.dp) / tabs.size / bottomBarScale
                        Box(
                            modifier = Modifier.padding(
                                // 底栏高度 = 距屏幕底部的距离
                                bottom = bottomBarHeight.dp + WindowInsets.navigationBars.asPaddingValues()
                                    .calculateBottomPadding(),
                            ).bottomBarVisibility(barVisible),
                        ) {
                        CompositionLocalProvider(LocalDensity provides barDensity) {
                        FloatingBottomBar(
                            modifier = Modifier,
                            barWidth = classicLayoutWidth,
                            selectedIndex = mainPagerState.selectedPage,
                            onSelected = { index -> onTabClick(index, tabs[index]) },
                            backdrop = glassBackdrop,
                            tabsCount = tabs.size,
                            isBlurEnabled = true,
                            barHeight = 64.dp,
                        ) {
                            tabs.forEachIndexed { index, tab ->
                                val label = stringResource(tab.labelRes)
                                FloatingBottomBarItem(
                                    modifier = Modifier.defaultMinSize(
                                        minWidth = classicItemWidth,
                                    ),
                                    selected = mainPagerState.selectedPage == index,
                                    onClick = { onTabClick(index, tab) },
                                ) {
                                    val badge = navigationBadge(tab, updatesState.updates.size)
                                    val itemIcon: @Composable () -> Unit = {
                                        Icon(
                                            modifier = Modifier.size(22.dp),
                                            imageVector = tab.icon,
                                            contentDescription = null,
                                        )
                                    }
                                    if (badge != null) {
                                        // 用 BadgedBox 让库自己算角标位置：手工 Box(align = TopEnd) 会把角标
                                        // 压在图标右上角内侧，看起来像整体左上偏移。
                                        BadgedBox(badge = { badge() }) { itemIcon() }
                                    } else {
                                        itemIcon()
                                    }
                                    Text(
                                        text = label,
                                        fontSize = 11.sp,
                                        lineHeight = 14.sp,
                                        fontWeight = FontWeight.Normal,
                                        maxLines = 1,
                                        softWrap = false,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                        }
                        }
                        }
                    } else {
                        // 底栏宽度按内容给足，只有整条要碰到屏幕边缘时才压缩；大小/高度来自「底栏自定义」
                        BoxWithConstraints(
                            modifier = Modifier.fillMaxWidth(),
                            // 限制了布局宽度后必须显式居中，否则 GlassNavigationBar 会贴左边
                            contentAlignment = Alignment.BottomCenter,
                        ) {
                        val os4BaseWidth = linearBottomBarWidth(maxWidth, tabs.size, bottomBarMargin)
                        val os4LayoutWidth = os4BaseWidth / bottomBarScale
                        Box(
                            modifier = Modifier
                                // 底栏高度 = 距屏幕底部的距离（基准 24dp）
                                // 基准以下的部分在这里没有可减的余量，最小就是贴住窗口底部（0dp）。
                                // 负数会被 Compose 的 PaddingElement 判为非法并抛异常（滑条往左拉即闪退）。
                                .padding(bottom = (bottomBarHeight - 24f).coerceAtLeast(0f).dp),
                        ) {
                        CompositionLocalProvider(LocalDensity provides barDensity) {
                        val showBadge = LocalEnableNavigationBadge.current && MainTab.Updates in tabs && updatesState.updates.isNotEmpty()
                        var overlay by remember { mutableStateOf<LayoutCoordinates?>(null) }
                        var badgeOffset by remember(showBadge) { mutableStateOf<Offset?>(null) }
                        // 底栏和置顶角标共用动画层，锚点在层内定位，避免重复缩放。
                        Box(
                            modifier = Modifier.width(os4LayoutWidth).bottomBarVisibility(barVisible)
                                .onGloballyPositioned { overlay = it },
                        ) {
                            GlassNavigationBar(
                            items = tabs.map { tab ->
                                GlassNavigationItem(
                                    icon = tab.icon,
                                    label = stringResource(tab.labelRes),
                                    contentDescription = stringResource(tab.labelRes),
                                    badge = navigationBadge(tab, updatesState.updates.size) { anchor ->
                                        badgeOffset = overlay?.localPositionOf(anchor, Offset.Zero)
                                    },
                                )
                            },
                            selectedIndex = mainPagerState.selectedPage,
                            onSelect = { index -> onTabClick(index, tabs[index]) },
                            backdrop = glassBackdrop,
                            style = GlassStyles.BionicMediumRegular,
                            )
                            // 角标置顶层：长按时灰色按压胶囊会盖在库内角标上（缺一角），
                            // 占位角标只定尺寸，真角标画在整条底栏之上
                            badgeOffset?.let { offset ->
                                Box(Modifier.offset { IntOffset(offset.x.roundToInt(), offset.y.roundToInt()) }) {
                                    Badge { Text(updatesState.updates.size.toString()) }
                                }
                            }
                        }
                        }
                        }
                        }
                    }
                }
            },
        ) { padding ->
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .then(if (blurBackdrop != null) Modifier.layerBackdrop(blurBackdrop) else Modifier),
            ) {
                pagerContent(
                    Modifier
                        .fillMaxSize()
                        .then(
                            if (isRuntimeShaderSupported()) {
                                Modifier.layerBackdrop(glassBackdrop)
                            } else {
                                Modifier
                            },
                        ),
                    padding.calculateBottomPadding(),
                )
            }
        }
    }
    }
}

private fun HomePage.toTab(): MainTab = when (this) {
    HomePage.TODAY -> MainTab.Today
    HomePage.RANKING -> MainTab.Ranking
    HomePage.UPDATES -> MainTab.Updates
    HomePage.SEARCH -> MainTab.Search
    HomePage.DOWNLOADS -> MainTab.Downloads
    HomePage.SETTINGS -> MainTab.Settings
}

private val MainTab.icon
    get() = when (this) {
        MainTab.Today -> AppIcons.Create
        MainTab.Ranking -> AppIcons.Play
        // 应用列表用宫格图标，与「今日」的 Create 区分开
        MainTab.Updates -> AppIcons.Update
        MainTab.Search -> AppIcons.Search
        MainTab.Downloads -> AppIcons.Download
        MainTab.Settings -> AppIcons.Settings
    }

private val MainTab.labelRes
    get() = when (this) {
        MainTab.Today -> Res.string.nav_today
        MainTab.Ranking -> Res.string.nav_ranking
        MainTab.Updates -> Res.string.nav_updates
        MainTab.Search -> Res.string.nav_search
        MainTab.Downloads -> Res.string.nav_downloads
        MainTab.Settings -> Res.string.nav_settings
    }

@Composable
private fun Modifier.bottomBarVisibility(visible: Boolean): Modifier {
    // 与 GlassNavigationBar 的显隐弹簧和回场延迟一致。
    val scale = remember { Animatable(if (visible) 1f else 0.6f) }
    LaunchedEffect(visible) {
        if (visible) delay(100)
        scale.animateTo(if (visible) 1f else 0.6f, folmeSpring(1f, 0.3f))
    }
    return this.graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
        alpha = ((scale.value - 0.6f) / 0.4f).coerceIn(0f, 1f)
        val blur = ((1f - alpha) * 18f).dp.toPx()
        renderEffect = if (blur > 0.5f) BlurEffect(blur, blur, TileMode.Decal) else null
    }
}

@Composable
private fun navigationBadge(
    tab: MainTab,
    updateCount: Int,
    onAnchor: ((LayoutCoordinates) -> Unit)? = null,
): (@Composable () -> Unit)? {
    if (!LocalEnableNavigationBadge.current || tab != MainTab.Updates || updateCount <= 0) return null
    return {
        if (onAnchor == null) {
            Badge {
                Text(updateCount.toString())
            }
        } else {
            // 占位角标：只定尺寸与锚点位置，真角标由底栏顶层浮层绘制，
            // 避免长按时被灰色按压胶囊盖住一角
            Box(
                Modifier
                    .onGloballyPositioned(onAnchor)
                    .alpha(0f),
            ) {
                Badge {
                    Text(updateCount.toString())
                }
            }
        }
    }
}

@Stable
class MainPagerState(
    val pagerState: PagerState,
    private val coroutineScope: CoroutineScope,
) {
    var selectedPage by mutableIntStateOf(pagerState.currentPage)
        private set

    var isNavigating by mutableStateOf(false)
        private set

    private var navJob: Job? = null

    fun animateToPage(targetIndex: Int) {
        if (targetIndex == selectedPage) return
        navJob?.cancel()
        selectedPage = targetIndex
        isNavigating = true
        navJob = coroutineScope.launch {
            val myJob = coroutineContext.job
            try {
                pagerState.springAnimateToPage(targetIndex)
            } finally {
                if (navJob == myJob) {
                    isNavigating = false
                    if (pagerState.currentPage != targetIndex) selectedPage = pagerState.currentPage
                }
            }
        }
    }

    /** Sync [selectedPage] to the pager after a manual swipe (when not animating a tab tap). */
    fun syncPage() {
        if (!isNavigating && selectedPage != pagerState.currentPage) selectedPage =
            pagerState.currentPage
    }
}

@Composable
fun rememberMainPagerState(
    pagerState: PagerState,
    coroutineScope: CoroutineScope = rememberCoroutineScope(),
): MainPagerState =
    remember(pagerState, coroutineScope) { MainPagerState(pagerState, coroutineScope) }

@Composable
private fun MainScreenBackHandler(
    mainState: MainPagerState,
    navigator: Navigator,
    homeIndex: Int,
    multiSelectMode: Boolean = false,
    onExitMultiSelect: () -> Unit = {},
) {
    val isPagerBackHandlerEnabled by remember(homeIndex, multiSelectMode) {
        derivedStateOf {
            navigator.current() is Route.Main &&
                    navigator.backStackSize() == 1 &&
                    (multiSelectMode || mainState.selectedPage != homeIndex)
        }
    }
    val navEventState = rememberNavigationEventState(NavigationEventInfo.None)
    NavigationBackHandler(
        state = navEventState,
        isBackEnabled = isPagerBackHandlerEnabled,
        onBackCompleted = {
            // 多选模式：返回只退出多选，不回首页
            if (multiSelectMode) onExitMultiSelect() else mainState.animateToPage(homeIndex)
        },
    )
}

/**
 * 底栏总宽 = 每项宽度（图标间距）× 标签数 + 两侧留白。
 * [perItem] 即「左右间距」滑条的值；整条超出可用宽度时钳到可用宽度，绝不溢屏。
 */
private fun linearBottomBarWidth(
    maxWidth: androidx.compose.ui.unit.Dp,
    tabCount: Int,
    perItem: Float,
    sidePadding: androidx.compose.ui.unit.Dp = 16.dp,
): androidx.compose.ui.unit.Dp {
    val total = perItem.dp * tabCount + sidePadding
    return if (total > maxWidth) maxWidth else total
}