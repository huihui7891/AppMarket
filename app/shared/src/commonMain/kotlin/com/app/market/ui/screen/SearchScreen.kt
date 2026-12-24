package com.app.market.ui.screen

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.app.market.domain.model.download.DownloadState
import com.app.market.domain.model.market.AppSource
import com.app.market.domain.model.market.MarketAppInfo
import com.app.market.resources.Res
import com.app.market.resources.cancel
import com.app.market.resources.clear_history
import com.app.market.resources.search_history_clear_confirm
import com.app.market.ui.theme.PopupTheme
import com.app.market.ui.component.AppButton
import com.app.market.ui.component.GlassAwareDialog
import com.app.market.ui.theme.glassAccentFill
import com.app.market.ui.theme.glassNeutralSolid
import com.app.market.ui.theme.isGlassMode
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import com.app.market.resources.confirm
import com.app.market.resources.nav_search
import com.app.market.resources.no_results
import com.app.market.resources.proxy_unreachable
import com.app.market.resources.proxy_unreachable_hint
import com.app.market.resources.source_unreachable
import com.app.market.resources.open
import com.app.market.resources.reserve
import com.app.market.resources.search_hint
import com.app.market.resources.search_history
import com.app.market.resources.update
import com.app.market.resources.update_source
import com.app.market.resources.update_source_all
import com.app.market.resources.update_source_aggregate
import com.app.market.ui.component.AppSearchField
import com.app.market.ui.component.SearchSourceSwitch
import com.app.market.ui.component.blur.BackgroundGlassProvider
import com.app.market.ui.component.backgroundCapsuleMaterial
import com.app.market.ui.component.backgroundAwarePage
import com.app.market.ui.component.backgroundAwareContainerColor
import com.app.market.ui.component.AdaptiveTopAppBar
import com.app.market.ui.component.AppRow
import com.app.market.ui.component.LocalPageGlassBackdrop
import com.app.market.ui.component.LoadingBox
import com.app.market.ui.component.MainTabScaffold
import com.app.market.ui.component.mainTabPadding
import com.app.market.ui.component.PageVerticalPadding
import com.app.market.ui.theme.LocalAppBackgroundImage
import com.app.market.ui.component.blur.rememberBlurEnabled
import com.app.market.ui.component.liquid.rememberCombinedBackdrop
import com.app.market.ui.model.AppActionKind
import com.app.market.ui.util.installActionText
import com.app.market.ui.util.appSourceLabel
import com.app.market.ui.util.rememberIsWideScreen
import com.app.market.viewmodel.SearchUiState
import com.app.market.viewmodel.SearchViewModel
import com.app.market.viewmodel.UpdatesViewModel
import kotlinx.coroutines.flow.distinctUntilChanged
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.squircle.squircleSurface
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import kotlin.math.roundToInt
import com.app.market.ui.component.AppIcons

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
fun SearchTab(
    viewModel: SearchViewModel,
    updatesViewModel: UpdatesViewModel,
    bottomPadding: Dp,
    onOpenDetail: (MarketAppInfo) -> Unit,
    isCurrentPage: Boolean = true,
    focusRequestId: Int = 0,
    isMainTab: Boolean = false,
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val downloadStates = viewModel.downloadStates.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()

    // Infinite scroll: fire on entering the bottom zone; distinctUntilChanged stops a stale "at bottom"
    // from re-firing after a new search.
    LaunchedEffect(listState) {
        snapshotFlow {
            val info = listState.layoutInfo
            val lastVisible = info.visibleItemsInfo.lastOrNull()?.index ?: -1
            // 只在「用户正在滚动」时判触底：切页面回来/列表刷新后停在底部不算，避免每次进页面都自动加载下一页
            listState.isScrollInProgress &&
                lastVisible >= 0 &&
                info.totalItemsCount > 0 &&
                lastVisible >= info.totalItemsCount - 3
        }
            .distinctUntilChanged()
            .collect { atBottom -> if (atBottom) viewModel.loadMore() }
    }
    val scrollBehavior = MiuixScrollBehavior()
    // Reset scroll to top on every completed search (epoch changes even for a same-keyword re-search).
    LaunchedEffect(state.searchEpoch) {
        if (state.searchEpoch > 0) {
            listState.scrollToItem(0)
            if (isMainTab) scrollBehavior.state.heightOffset = 0f
        }
    }

    val collapsingTopPadding = if (isMainTab) {
        Modifier.padding(top = PageVerticalPadding)
    } else {
        Modifier.collapsingTopPadding(
            max = if (rememberIsWideScreen()) 0.dp else 12.dp,
            fraction = { scrollBehavior.state.collapsedFraction },
        )
    }
    var searchExpanded by remember { mutableStateOf(false) }
    val interactionSource = remember { MutableInteractionSource() }
    val isFocused by interactionSource.collectIsFocusedAsState()
    val focusManager = LocalFocusManager.current
    val focusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    var handledFocusRequestId by remember { mutableIntStateOf(focusRequestId) }

    LaunchedEffect(focusRequestId) {
        if (isCurrentPage && focusRequestId != handledFocusRequestId) {
            handledFocusRequestId = focusRequestId
            if (isMainTab) {
                listState.scrollToItem(0)
                scrollBehavior.state.heightOffset = 0f
            }
            searchExpanded = true
            // Let InputField apply its expanded state before requesting focus. This is required by
            // its Android 8 focus workaround, which temporarily disables the collapsed text field.
            withFrameNanos { }
            focusRequester.requestFocus()
            keyboardController?.show()
        }
    }

    // A search is "active" when the field is actually focused or a keyword is present (e.g. searched
    // via a history chip, which does not focus the field). Using the real focus state (not the
    // sticky `searchExpanded`, which only flips true on focus gain) keeps the cancel button and the
    // Back gating from sticking after focus is lost.
    val searchActive = isFocused || state.keyword.isNotEmpty()
    val dismissSearchInput: () -> Unit = {
        focusManager.clearFocus()
        keyboardController?.hide()
    }
    val cancelSearch: () -> Unit = {
        viewModel.clearSearch()
        searchExpanded = false
        dismissSearchInput()
    }

    // While a search is active, Back clears it first (taking priority over the pager's
    // back-to-home handler); only once there is no active search does Back fall through.
    val backState = rememberNavigationEventState(NavigationEventInfo.None)
    NavigationBackHandler(
        state = backState,
        isBackEnabled = isCurrentPage && searchActive,
        onBackCompleted = cancelSearch,
    )

    val searchField: @Composable () -> Unit = {
        val hasWallpaper = LocalAppBackgroundImage.current != null
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppSearchField(
                query = state.keyword,
                onQueryChange = viewModel::setKeyword,
                onSearch = {
                    viewModel.runSearch()
                    dismissSearchInput()
                },
                expanded = searchExpanded,
                onExpandedChange = { searchExpanded = it },
                label = stringResource(Res.string.search_hint),
                interactionSource = interactionSource,
                modifier = Modifier
                    .focusRequester(focusRequester)
                    .weight(1f)
                    .padding(horizontal = if (isMainTab) 0.dp else 12.dp)
                    .padding(bottom = 6.dp).then(collapsingTopPadding),
            )
            AnimatedVisibility(
                visible = searchActive,
                enter = expandHorizontally() + fadeIn(),
                exit = shrinkHorizontally() + fadeOut(),
            ) {
                Text(
                    text = stringResource(Res.string.cancel),
                    fontWeight = FontWeight.Bold,
                    color = MiuixTheme.colorScheme.primary,
                    modifier = Modifier
                        .padding(start = 4.dp, end = if (isMainTab) 4.dp else 16.dp)
                        .padding(bottom = 6.dp).then(collapsingTopPadding)
                        .then(if (hasWallpaper) Modifier.backgroundCapsuleMaterial() else Modifier)
                        .clickable(interactionSource = null, indication = null, onClick = cancelSearch)
                        .then(if (hasWallpaper) Modifier.padding(horizontal = 14.dp, vertical = 8.dp) else Modifier),
                )
            }
        }
    }

    val results: @Composable (PaddingValues, ScrollBehavior) -> Unit = { padding, behavior ->
        SearchResultsList(
            state = state,
            listState = listState,
            downloadStates = downloadStates,
            contentPadding = padding,
            scrollBehavior = behavior,
            searchField = if (isMainTab) searchField else null,
            viewModel = viewModel,
            updatesViewModel = updatesViewModel,
            onSearchHistory = { item ->
                viewModel.searchWith(item)
                dismissSearchInput()
            },
            onOpenDetail = onOpenDetail,
        )
    }
    if (isMainTab) {
        MainTabScaffold(
            title = stringResource(Res.string.nav_search),
            isContentScrolled = listState.canScrollBackward,
            scrollBehavior = scrollBehavior,
        ) { innerPadding, behavior ->
            results(innerPadding.mainTabPadding(bottomPadding), behavior)
        }
        return
    }

    // 独立搜索页保留原有顶栏与输入框。
    val blurEnabled = rememberBlurEnabled().value
    val glassMode = isGlassMode()
    val wallpaper = LocalPageGlassBackdrop.current
    val background = backgroundAwareContainerColor()
    val page = if (!isRuntimeShaderSupported() || blurEnabled || wallpaper != null) {
        rememberLayerBackdrop(backgroundColor = background)
    } else null
    val backdrop = if (wallpaper != null && page != null) rememberCombinedBackdrop(wallpaper, page) else page
    Scaffold(
        modifier = Modifier.backgroundAwarePage(),
        containerColor = background,
        topBar = {
            AdaptiveTopAppBar(
                title = stringResource(Res.string.nav_search),
                color = MiuixTheme.colorScheme.surface,
                scrollBehavior = scrollBehavior,
                backdrop = backdrop,
                wallpaperBackdrop = wallpaper,
                blurEnabled = blurEnabled,
                glassMode = glassMode,
                bottomContent = searchField,
            )
        },
    ) { innerPadding ->
        val backdropModifier = if (page != null) Modifier.layerBackdrop(page) else Modifier
        val contentPadding = PaddingValues(
            start = 12.dp,
            end = 12.dp,
            top = innerPadding.calculateTopPadding() + PageVerticalPadding,
            bottom = bottomPadding + PageVerticalPadding,
        )
        BackgroundGlassProvider {
            Crossfade(
                targetState = state.loading && state.results.isEmpty(),
                modifier = Modifier
                    .fillMaxSize()
                    .then(backdropModifier),
                label = "search",
            ) { fullScreenLoading ->
                if (fullScreenLoading) {
                    Column(Modifier.fillMaxSize().padding(contentPadding)) {
                        // 加载中也保留来源切换入口：否则搜索一直加载时按钮永远隐藏，无法换来源
                        SearchSourceSwitch(
                            options = AppSource.SearchSourceOptions,
                            configuredSources = state.configuredSources,
                            temporarySource = state.temporarySource,
                            currentSources = state.sources,
                            onSelectSingle = { viewModel.selectQuickSource(it) },
                            onSelectAggregate = { viewModel.selectQuickSource(null) },
                            invertOnBackground = true,
                            allLabel = stringResource(Res.string.update_source_all),
                            aggregateLabel = stringResource(Res.string.update_source_aggregate),
                        )
                        Box(Modifier.weight(1f).fillMaxWidth()) {
                            LoadingBox(Modifier.fillMaxSize())
                        }
                    }
                } else {
                    results(contentPadding, scrollBehavior)
                }
            }
        }
    }
}

/** 顶部留白按 [fraction] 从 [max] 收到 0，在布局阶段求值，组合不订阅折叠进度。 */
private fun Modifier.collapsingTopPadding(max: Dp, fraction: () -> Float): Modifier = layout { measurable, constraints ->
    val extra = (max.toPx() * (1f - fraction())).roundToInt().coerceAtLeast(0)
    val placeable = measurable.measure(constraints.offset(vertical = -extra))
    layout(placeable.width, placeable.height + extra) {
        placeable.place(0, extra)
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalLayoutApi::class)
@Composable
private fun SearchResultsList(
    state: SearchUiState,
    listState: LazyListState,
    downloadStates: State<Map<String, DownloadState>>,
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior,
    searchField: (@Composable () -> Unit)?,
    viewModel: SearchViewModel,
    updatesViewModel: UpdatesViewModel,
    onSearchHistory: (String) -> Unit,
    onOpenDetail: (MarketAppInfo) -> Unit,
) {
    val installText = installActionText()
    var showClearHistoryDialog by remember { mutableStateOf(false) }
    val updateText = stringResource(Res.string.update)
    val openText = stringResource(Res.string.open)
    val reserveText = stringResource(Res.string.reserve)
    val noResults = stringResource(Res.string.no_results)
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .scrollEndHaptic()
                .overScrollVertical()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            verticalArrangement = Arrangement.spacedBy(PageVerticalPadding),
            contentPadding = contentPadding,
        ) {
            // 主标签中把搜索框放在列表首项，独立页仍由顶栏承载。
            if (searchField != null) {
                item(key = "search-header") { searchField() }
            }
            // 左上角来源快捷切换（单选下拉，首位可为「全部/聚合」）
            item(key = "source-dropdown") {
                SearchSourceSwitch(
                    options = AppSource.SearchSourceOptions,
                    configuredSources = state.configuredSources,
                    temporarySource = state.temporarySource,
                    currentSources = state.sources,
                    onSelectSingle = { viewModel.selectQuickSource(it) },
                    onSelectAggregate = { viewModel.selectQuickSource(null) },
                    invertOnBackground = true,
                    allLabel = stringResource(Res.string.update_source_all),
                    aggregateLabel = stringResource(Res.string.update_source_aggregate),
                )
            }
            // 主标签加载中仍保留输入框和来源选择，避免切换列表时丢失焦点。
            if (state.loading && state.results.isEmpty() && searchField != null) {
                item(key = "initial-loading") { LoadingBox(Modifier.fillParentMaxHeight(0.5f)) }
                return@LazyColumn
            }
            if (state.loading && state.results.isNotEmpty()) item(key = "loading") { LoadingBox() }
            if (state.errorMessage.isNotEmpty()) {
                item(key = "error") {
                    com.app.market.ui.component.ErrorDetails(
                        raw = state.errorMessage,
                        modifier = Modifier.padding(horizontal = 4.dp),
                        color = MiuixTheme.colorScheme.onErrorContainer,
                    )
                }
            } else if (state.showNoResults) {
                item(key = "empty") {
                    Text(
                        noResults,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(horizontal = 4.dp)
                    )
                }
            }

            if (state.results.isEmpty() && state.keyword.isBlank() && state.history.isNotEmpty()) {
                item(key = "history") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                stringResource(Res.string.search_history),
                                style = MiuixTheme.textStyles.title4,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = stringResource(Res.string.clear_history),
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.primary,
                                modifier = Modifier
                                    .then(if (com.app.market.ui.theme.LocalAppBackgroundImage.current != null) Modifier.backgroundCapsuleMaterial() else Modifier)
                                    .clickable(interactionSource = null, indication = null) { showClearHistoryDialog = true }
                                    .then(if (com.app.market.ui.theme.LocalAppBackgroundImage.current != null) Modifier.padding(horizontal = 14.dp, vertical = 8.dp) else Modifier),
                            )
                        }
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            state.history.forEach { item ->
                                val selected = state.selectedHistory == item
                                Box(
                                    modifier = Modifier
                                        .then(if (com.app.market.ui.theme.LocalAppBackgroundImage.current != null) {
                                            Modifier.backgroundCapsuleMaterial()
                                        } else {
                                            Modifier.squircleSurface(color = MiuixTheme.colorScheme.surfaceContainer, cornerRadius = 14.dp)
                                        })
                                        .combinedClickable(
                                            onClick = { onSearchHistory(item) },
                                            onLongClick = { viewModel.selectHistory(item) },
                                        ),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(item, style = MiuixTheme.textStyles.body1)
                                        AnimatedVisibility(
                                            visible = selected,
                                            enter = expandHorizontally(expandFrom = Alignment.Start) + fadeIn(),
                                            exit = shrinkHorizontally(shrinkTowards = Alignment.Start) + fadeOut(),
                                        ) {
                                            Icon(
                                                imageVector = AppIcons.Close,
                                                contentDescription = null,
                                                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                                modifier = Modifier
                                                    .clickable(
                                                        interactionSource = null,
                                                        indication = null,
                                                        onClick = { viewModel.removeHistory(item) },
                                                    )
                                                    .padding(start = 8.dp)
                                                    .size(13.dp),
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            items(state.results, key = { "result:${it.app.source.token}:${it.app.packageName}" }) { item ->
                val iconOverrides by viewModel.iconOverrides.collectAsStateWithLifecycle()
                val app = if (item.app.installedVersionCode > 0L) item.app else
                    iconOverrides[item.app.packageName]?.let { item.app.copy(icon = it) } ?: item.app
                val packageName = app.packageName
                val downloadState by remember(packageName) {
                    derivedStateOf { downloadStates.value[packageName] }
                }
                AppRow(
                    app = app,
                    modifier = Modifier.animateItem(placementSpec = null),
                    actionText = when (item.actionKind) {
                        AppActionKind.INSTALL -> installText
                        AppActionKind.UPDATE -> updateText
                        AppActionKind.OPEN -> openText
                        AppActionKind.RESERVE -> reserveText
                    },
                    actionKind = item.actionKind,
                    downloadState = downloadState,
                    onOpenDetail = { onOpenDetail(app) },
                    onAction = { viewModel.onAction(item) },
                    onResumeDownload = { viewModel.download(app, item.actionKind == AppActionKind.UPDATE) },
                    onInstallDownloaded = viewModel::installDownloaded,
                    onCancel = viewModel::cancelDownload,
                    onCancelPreparing = { viewModel.cancelDownloadPreparation(packageName) },
                    showSearchTags = true,
                    // 搜索页多来源时强制显示来源角标，不随「来源显示」关闭（否则多个来源的结果无法区分）
                    showSourceTag = state.sources.size > 1,
                )
            }

            if (state.loadingMore) {
                item(key = "loadmore") { LoadingBox() }
            }
        }

        PopupTheme {
            GlassAwareDialog(
                show = showClearHistoryDialog,
                title = stringResource(Res.string.clear_history),
                summary = stringResource(Res.string.search_history_clear_confirm),
                onDismissRequest = { showClearHistoryDialog = false },
            ) {
                Row(modifier = Modifier.fillMaxWidth()) {
                    val glass = isGlassMode()
                    AppButton(
                        text = stringResource(Res.string.cancel),
                        modifier = Modifier.weight(1f),
                        cornerRadius = 100.dp,
                        minHeight = 40.dp,
                        insideMargin = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
                        colors = if (glass) ButtonDefaults.buttonColors(
                            color = glassNeutralSolid(),
                            contentColor = ButtonDefaults.buttonColors().contentColor,
                        ) else ButtonDefaults.buttonColors(),
                        glassCapsule = true,
                        glassPreserveContainer = true,
                        glassCornerRadius = 50.dp,
                        glassShowShadow = false,
                        onClick = { showClearHistoryDialog = false },
                    )
                    Spacer(Modifier.width(16.dp))
                    AppButton(
                        text = stringResource(Res.string.confirm),
                        modifier = Modifier.weight(1f),
                        cornerRadius = 100.dp,
                        minHeight = 40.dp,
                        insideMargin = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
                        colors = if (glass) ButtonDefaults.buttonColors(
                            color = glassAccentFill(),
                            contentColor = ButtonDefaults.buttonColorsPrimary().contentColor,
                        ) else ButtonDefaults.buttonColorsPrimary(),
                        glassCapsule = true,
                        glassPreserveContainer = true,
                        glassCornerRadius = 50.dp,
                        glassShowShadow = false,
                        onClick = {
                            viewModel.clearHistory()
                            showClearHistoryDialog = false
                        },
                    )
                }
            }
        }
    }
}