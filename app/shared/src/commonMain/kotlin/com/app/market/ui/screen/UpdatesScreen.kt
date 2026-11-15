package com.app.market.ui.screen

import com.app.market.ui.util.appSourceLetterColors
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.withStyle
import com.app.market.ui.util.toPlainStoreText
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.EaseInOutCubic
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.util.lerp
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import com.app.market.resources.update_source_skipped
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.market.domain.model.download.DownloadPhase
import com.app.market.domain.model.download.DownloadState
import com.app.market.domain.model.market.AppSource
import com.app.market.domain.model.market.MarketAppInfo
import com.app.market.platform.UiPlatform
import com.app.market.resources.Res
import com.app.market.resources.app_list_permission_refresh_hint
import com.app.market.resources.app_list_permission_required
import com.app.market.resources.back
import com.app.market.resources.collapse_change_log
import com.app.market.resources.expand_change_log
import com.app.market.resources.go_to_settings
import com.app.market.resources.ignore_once
import com.app.market.resources.ignore_permanent
import com.app.market.resources.nav_updates
import com.app.market.resources.no_change_log
import com.app.market.resources.pull_refresh_done
import com.app.market.resources.pull_refresh_pull
import com.app.market.resources.pull_refresh_refreshing
import com.app.market.resources.pull_refresh_release
import com.app.market.resources.no_updates
import com.app.market.resources.num_updates_pending
import com.app.market.resources.update
import com.app.market.resources.update_all
import com.app.market.resources.update_check_failed
import com.app.market.resources.update_check_progress
import com.app.market.resources.updates_title
import com.app.market.resources.version_transition
import com.app.market.resources.version_transition_label
import com.app.market.ui.component.AppActionButton
import com.app.market.ui.component.SourceTag
import com.app.market.ui.component.rememberDownloadSourceBadge
import com.app.market.ui.component.AppButton
import com.app.market.ui.component.AppIcon
import com.app.market.ui.component.CardSegmentContainer
import com.app.market.ui.component.LoadingBox
import com.app.market.ui.component.ModuleReadmeText
import com.app.market.ui.component.MainTabScaffold
import com.app.market.ui.component.PageVerticalPadding
import com.app.market.ui.model.AppActionKind
import com.app.market.ui.util.APP_MARKET_LABEL
import com.app.market.ui.util.appSourceBrandBrush
import com.app.market.domain.model.theme.DownloadSourceBadge
import com.app.market.ui.util.appSourceBrandColor
import com.app.market.ui.util.AppMarketBrandColor
import com.app.market.ui.util.appDisplayName
import com.app.market.ui.util.appMarketBrandBrush
import com.app.market.ui.util.appSourceBrandColor
import com.app.market.ui.util.appSourceLabel
import com.app.market.ui.util.formatSize
import com.app.market.ui.util.markdownToHtml
import com.app.market.viewmodel.SELF_UPDATE_APP_ID
import com.app.market.viewmodel.UpdatesViewModel
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.LinearProgressIndicator
import top.yukonga.miuix.kmp.basic.PullToRefresh
import top.yukonga.miuix.kmp.basic.rememberPullToRefreshState
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Back
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
fun UpdatesTab(
    viewModel: UpdatesViewModel,
    bottomPadding: Dp,
    onOpenDetail: (MarketAppInfo) -> Unit,
) {
    val uiPlatform = koinInject<UiPlatform>()
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val downloadStates = viewModel.downloadStates.collectAsStateWithLifecycle()
    val skippedSources by viewModel.skippedSources.collectAsStateWithLifecycle()
    // 有来源超时被跳过：弹一次提示后立即复位，避免重组时重复弹
    val skippedTemplate = stringResource(Res.string.update_source_skipped)
    val skippedNames = skippedSources.map { appSourceLabel(it) }.joinToString("、")
    LaunchedEffect(skippedSources) {
        if (skippedSources.isEmpty()) return@LaunchedEffect
        // 占位符 %1$s 里的 $ 在 Kotlin 字符串中是模板起点，用常量拼接规避
        val placeholder = "%1" + "$" + "s"
        uiPlatform.showToast(skippedTemplate.replace(placeholder, skippedNames))
        viewModel.clearSkippedSources()
    }
    val listState = rememberLazyListState()

    MainTabScaffold(
        title = stringResource(Res.string.nav_updates)
    ) { topPadding, backdropModifier, scrollBehavior ->
        val listPadding = PaddingValues(
            start = 12.dp,
            end = 12.dp,
            top = PageVerticalPadding,
            bottom = bottomPadding + PageVerticalPadding,
        )
        val content = when {
            state.updates.isNotEmpty() -> UpdatesContent.Cards
            state.loading -> UpdatesContent.Loading
            state.appListPermissionRequired -> UpdatesContent.PermissionRequired
            state.checkFailed -> UpdatesContent.Error
            else -> UpdatesContent.Empty
        }
        Column(Modifier.fillMaxSize().padding(top = topPadding)) {
            // Fade between the full-screen states and the card list; keyed on the state shape so a data
            // refresh doesn't re-fade the whole tree (cards animate individually via animateItem).
            Crossfade(
                targetState = content,
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(MiuixTheme.colorScheme.surface)
                    .then(backdropModifier), label = "updates"
            ) { target ->
            when (target) {
                // 检测中显示原本的全屏进度条
                UpdatesContent.Loading -> UpdatesCheckingProgress(
                    done = state.checkDone,
                    total = state.checkTotal,
                    modifier = Modifier.fillMaxSize().padding(listPadding),
                )
                UpdatesContent.PermissionRequired -> AppListPermissionRequiredState(
                    modifier = Modifier.fillMaxSize().padding(listPadding),
                    uiPlatform = uiPlatform,
                )

                // 「全部已是最新」和「检查失败」两个空态也要能下拉重新检查：
                // 之前只有卡片列表包了 PullToRefresh，没有更新时下拉完全没反应
                UpdatesContent.Error -> RefreshableHint(
                    text = stringResource(Res.string.update_check_failed),
                    padding = listPadding,
                    refreshing = state.loading,
                    onRefresh = { viewModel.refresh() },
                )

                UpdatesContent.Empty -> RefreshableHint(
                    text = stringResource(Res.string.no_updates),
                    padding = listPadding,
                    refreshing = state.loading,
                    onRefresh = { viewModel.refresh() },
                )

                UpdatesContent.Cards -> Column(Modifier.fillMaxSize()) {
                    val pullToRefreshState = rememberPullToRefreshState()
                    PullToRefresh(
                        // 检测中的进度只看卡片顶部那条进度（「检查更新中 x/y」），
                        // 不再让下拉刷新头部弹那个转圈动画；下拉手势仍然可用（松手就收回去）
                        isRefreshing = false,
                        onRefresh = { viewModel.refresh() },
                        pullToRefreshState = pullToRefreshState,
                        contentPadding = PaddingValues(),
                        // 下拉只作为「重新检查」的触发手势：不显示任何刷新文案，
                        // 进度统一由卡片顶部的检查进度条表达
                        refreshTexts = listOf("", "", "", ""),
                    ) {
                    UpdatesCardList(
                        updates = state.updates,
                        downloadStates = downloadStates,
                        checkDone = state.checkDone,
                        checkTotal = state.checkTotal,
                        listState = listState,
                        listPadding = listPadding,
                        viewModel = viewModel,
                        onOpenDetail = onOpenDetail,
                        modifier = Modifier
                            .fillMaxHeight()
                            .scrollEndHaptic()
                            .overScrollVertical()
                            .nestedScroll(scrollBehavior.nestedScrollConnection)
                    )
                    }
                }
            }
        }
        }
    }
}

private enum class UpdatesContent { Loading, PermissionRequired, Error, Empty, Cards }

@Composable
private fun UpdatesCardList(
    updates: List<MarketAppInfo>,
    downloadStates: State<Map<String, DownloadState>>,
    checkDone: Int,
    checkTotal: Int,
    listState: LazyListState,
    listPadding: PaddingValues,
    viewModel: UpdatesViewModel,
    onOpenDetail: (MarketAppInfo) -> Unit,
    modifier: Modifier
) {
    val showUpdateSource by viewModel.showUpdateSource.collectAsStateWithLifecycle()
    val updateActionText = stringResource(Res.string.update)
    val totalUpdateSize = remember(updates) {
        updates.sumOf { app -> app.deltaSize.takeIf { it > 0 } ?: app.apkSize }
    }
    val sourceBadge = rememberDownloadSourceBadge()
    val sourceBranded = sourceBadge == DownloadSourceBadge.BRAND
    LazyColumn(
        state = listState,
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(0.dp),
        contentPadding = listPadding,
    ) {
        item(key = "summary") {
            // 与刚进更新页弹出的检测进度条同一口径：已拉取到的更新来源 / 更新来源总数
            val batchProgress = if (checkTotal > 0) checkDone.toFloat() / checkTotal else 0f
            // 进度色块：检测期间蓝色铺底，满了回到白卡
            val filling = batchProgress > 0f && batchProgress < 1f
            Card(
                modifier = Modifier
                    .padding(bottom = 20.dp)
                    .fillMaxWidth(),
            ) {
                Box(Modifier.fillMaxWidth()) {
                    if (filling) {
                        Box(
                            Modifier
                                .matchParentSize()
                                .background(
                                    Brush.horizontalGradient(
                                        0f to AppMarketBrandColor,
                                        batchProgress to AppMarketBrandColor,
                                        batchProgress to Color.Transparent,
                                        1f to Color.Transparent,
                                    )
                                ),
                        )
                    }
                    val checking = checkTotal > 0 && checkDone < checkTotal
                    // 检查完成：标题「向下 + 变大 + 平移居中」一个连续动画；检查中保持原样
                    val titleAnim by animateFloatAsState(
                        targetValue = if (checking) 0f else 1f,
                        animationSpec = tween(durationMillis = 400, easing = EaseInOutCubic),
                    )
                    val titleColor = if (filling) Color.White else MiuixTheme.colorScheme.onSurface
                    val subColor = if (filling) Color.White.copy(alpha = 0.85f) else MiuixTheme.colorScheme.onSurfaceVariantSummary
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        BoxWithConstraints(modifier = Modifier.weight(1f)) {
                            val titleText = stringResource(Res.string.num_updates_pending, updates.size)
                            // 高度仅由 titleAnim 一条动画驱动（不要再叠 animateContentSize，双动画会打架抽搐）
                            Box(
                                contentAlignment = Alignment.CenterStart,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = lerp(72f, 38f, titleAnim).dp),
                            ) {
                                // 居中组只含「待更新」标题 + 检查进度行：这两行的中间 = 内容区中心
                                Column {
                                    Text(
                                        text = titleText,
                                        color = titleColor,
                                        fontSize = 22.sp,
                                        fontWeight = FontWeight.Medium,
                                        lineHeight = 26.sp,
                                    )
                                    if (checking) {
                                        Text(
                                            text = stringResource(Res.string.update_check_progress, checkDone, checkTotal),
                                            color = subColor,
                                            style = MiuixTheme.textStyles.body2.copy(lineHeight = 16.sp),
                                        )
                                    }
                                }
                            }
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            AppButton(
                                text = stringResource(Res.string.update_all),
                                onClick = { viewModel.downloadAll(updates) },
                                cornerRadius = 100.dp,
                                minHeight = 34.dp,
                                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                colors = ButtonDefaults.buttonColorsPrimary(),
                            )
                            // 更新总大小：常显在「全部更新」下方（原来挂在检查进度里，检查完会消失）
                            if (totalUpdateSize > 0L) {
                                Text(
                                    text = formatSize(totalUpdateSize),
                                    color = subColor,
                                    style = MiuixTheme.textStyles.body2.copy(lineHeight = 14.sp),
                                    modifier = Modifier.padding(top = 6.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
        itemsIndexed(updates, key = { _, app -> app.packageName }) { index, app ->
            val packageName = app.packageName
            // LSPosed 模块：用本地已安装图标的 PNG 覆盖（仓库接口不带图标）
            val iconOverrides by viewModel.iconOverrides.collectAsStateWithLifecycle()
            val rowApp = iconOverrides[packageName]?.let { app.copy(icon = it) } ?: app
            val downloadState by remember(packageName, app.versionCode) {
                derivedStateOf {
                    // 换源后旧来源的 DownloadState 仍按 packageName 留在 map 里，
                    // 新来源同 packageName 但不同 versionCode 的条目不能 join 到旧进度，
                    // 否则会误显示 100%（旧任务已完成的状态）。
                    downloadStates.value[packageName]?.takeIf { it.versionCode == app.versionCode }
                }
            }
            CardSegmentContainer(
                isFirst = index == 0,
                isLast = index == updates.lastIndex,
                modifier = Modifier.animateItem(placementSpec = null),
                horizontalPadding = 0.dp,
                // 自更新走 AppMarket 品牌渐变；Google Play 用图标四色渐变；其余来源铺单色品牌底
                containerBrush = if (!sourceBranded) {
                    null
                } else {
                    run {
                        val base = CardDefaults.defaultColors().color
                        if (app.appId == SELF_UPDATE_APP_ID) {
                            appMarketBrandBrush(base)
                        } else {
                            appSourceBrandBrush(app.source, base)
                        }
                    }
                },
                containerColor = if (!sourceBranded) {
                    CardDefaults.defaultColors().color
                } else {
                    run {
                        val base = CardDefaults.defaultColors().color
                        if (app.appId == SELF_UPDATE_APP_ID || appSourceBrandBrush(app.source, base) != null) {
                            null
                        } else {
                            lerp(base, appSourceBrandColor(app.source), 0.22f)
                        }
                    }
                },
            ) {
                UpdateItemRow(
                    app = rowApp,
                    downloadState = downloadState,
                    onOpenDetail = { if (app.appId != SELF_UPDATE_APP_ID) onOpenDetail(app) },
                    onAction = { viewModel.download(app) },
                    onInstallDownloaded = viewModel::installDownloaded,
                    showSource = sourceBranded,
                    sourceBranded = sourceBranded,
                    sourceLabelTag = if (sourceBadge == DownloadSourceBadge.PLAIN) {
                        appSourceLabel(app.source)
                    } else {
                        null
                    },
                    onCancel = viewModel::cancelDownload,
                    onIgnoreOnce = { viewModel.ignoreOnce(app) },
                    onIgnorePermanent = { viewModel.ignorePermanently(app) },
                    actionText = updateActionText,
                )
            }
        }
    }
}

@Composable
private fun UpdatesHeader(onBack: () -> Unit) {
    val layoutDirection = LocalLayoutDirection.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 12.dp, top = 12.dp, end = 12.dp),
        verticalArrangement = Arrangement.spacedBy(24.dp),
        horizontalAlignment = Alignment.Start,
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clickable(onClick = onBack),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = MiuixIcons.Back,
                contentDescription = stringResource(Res.string.back),
                tint = MiuixTheme.colorScheme.onSurface,
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        scaleX = if (layoutDirection == LayoutDirection.Rtl) -1f else 1f
                    },
            )
        }
        Box(
            modifier = Modifier.padding(horizontal = 16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(Res.string.updates_title),
                color = MiuixTheme.colorScheme.onSurface,
                style = MiuixTheme.textStyles.title1.copy(lineHeight = 40.sp),
            )
        }
    }
}

// 也被更新历史页复用：折叠态把日志空白压平成单行
/** 更新卡片展开/收起的统一动画：正文高度变化与操作行出入场共用一个时长。 */
private val changeLogExpandSpec = tween<IntSize>(durationMillis = 220)
private val changeLogFadeSpec = tween<Float>(durationMillis = 220)

internal val WhitespaceRegex = Regex("\\s+")

@Composable
private fun UpdateItemRow(
    app: MarketAppInfo,
    downloadState: DownloadState?,
    actionText: String,
    onOpenDetail: () -> Unit,
    onAction: () -> Unit,
    onInstallDownloaded: (String) -> Unit,
    onCancel: (String) -> Unit,
    onIgnoreOnce: () -> Unit,
    onIgnorePermanent: () -> Unit,
    showSource: Boolean = true,
    sourceBranded: Boolean = true,
    sourceLabelTag: String? = null,
) {
    var expanded by remember(app.packageName, app.versionCode) { mutableStateOf(false) }
    val changeLog = app.changeLog.toPlainStoreText().ifBlank { stringResource(Res.string.no_change_log) }
    // 折叠态把换行等空白压平成单行连续文字，避免首行只是「新增」之类的小标题
    val collapsedChangeLog = remember(changeLog) {
        changeLog.replace(WhitespaceRegex, " ").trim()
    }
    // 「展开」除了展开日志还负责露出忽略操作，因此折叠态始终显示，不做溢出检测
    val showMore = !expanded
    val changeLogStyle = MiuixTheme.textStyles.body2
    val isSelfUpdate = app.appId == SELF_UPDATE_APP_ID
    val uriHandler = LocalUriHandler.current
    // 品牌水印：来源名放大铺在卡片右下角，14% 透明度压在品牌底色上；showSource=false 时隐藏
    // 自更新不来自任何市场源，水印直接写品牌名，避免出现「小米」
    val brandText = when {
        !showSource -> ""
        app.appId == SELF_UPDATE_APP_ID -> APP_MARKET_LABEL
        else -> appSourceLabel(app.source)
    }
    // 水印色：自更新用品牌蓝，其余来源用各自品牌色
    val brandColor = when {
        !sourceBranded -> MiuixTheme.colorScheme.onSurfaceVariantActions
        app.appId == SELF_UPDATE_APP_ID -> AppMarketBrandColor
        else -> appSourceBrandColor(app.source)
    }
    val textMeasurer = rememberTextMeasurer()
    // Google Play 的水印用 Play 图标那种四色连续渐变（蓝→绿→黄→红）的混色，
    // 不是单色 —— 单色铺上去就是一团蓝，跟品牌识别对不上。
    val dark = MiuixTheme.colorScheme.onBackground.luminance() > 0.5f
    val letterColors = if (sourceBranded) appSourceLetterColors(app.source, dark) else null
    val isGooglePlay = sourceBranded && app.appId != SELF_UPDATE_APP_ID && app.source == AppSource.GOOGLE
    // 彩色（渐变/逐字母）比单色更容易被底色吃掉，透明度给得更高一档
    val brandAlpha = if (isGooglePlay || letterColors != null) 0.30f else 0.14f
    val brandTextLayout = remember(brandText, letterColors) {
        if (brandText.isEmpty()) null
        else textMeasurer.measure(
            text = buildAnnotatedString {
                when {
                    letterColors != null -> brandText.forEachIndexed { index, ch ->
                        withStyle(
                            SpanStyle(
                                color = letterColors.getOrElse(index) { letterColors[0] }
                                    .copy(alpha = brandAlpha),
                            ),
                        ) {
                            append(ch)
                        }
                    }
                    else -> append(brandText)
                }
            },
            style = TextStyle(
                fontWeight = FontWeight.Black,
                fontSize = 40.sp,
                letterSpacing = 2.sp,
            ),
        )
    }
    Box(modifier = Modifier.fillMaxWidth()) {
        if (brandTextLayout != null) {
        // 品牌字放大排在卡片右下，半透明水印感；裁切保证不越出卡片
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(
                    with(androidx.compose.ui.platform.LocalDensity.current) {
                        brandTextLayout.size.height.toDp() + 8.dp
                    }
                )
                .clipToBounds(),
        ) {
            val textTop = size.height - brandTextLayout.size.height - 4.dp.toPx()
            val textLeft = size.width - brandTextLayout.size.width - 20.dp.toPx()
            if (isGooglePlay) {
                drawText(
                    textLayoutResult = brandTextLayout,
                    color = brandColor.copy(alpha = 0.18f),
                    topLeft = Offset(x = textLeft, y = textTop),
                )
            } else {
                drawText(
                    textLayoutResult = brandTextLayout,
                    // 逐字母配色时颜色已经写进 AnnotatedString，这里让 drawText 用文字自带的颜色
                    color = if (letterColors != null) {
                        androidx.compose.ui.graphics.Color.Unspecified
                    } else {
                        brandColor.copy(alpha = 0.14f)
                    },
                    topLeft = Offset(x = textLeft, y = textTop),
                )
            }
        }
        }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenDetail)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AppIcon(
                    url = app.icon,
                    contentDescription = appDisplayName(app.displayName, app.source),
                    size = 48.dp,
                )
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = appDisplayName(app.displayName, app.source),
                            modifier = Modifier.weight(1f, fill = false),
                            color = MiuixTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = MiuixTheme.textStyles.headline1.copy(
                                fontWeight = FontWeight.Medium,
                                lineHeight = 22.sp,
                            ),
                        )
                        if (!sourceLabelTag.isNullOrBlank()) {
                            Spacer(Modifier.width(6.dp))
                            // 来源标签自己限宽+省略，绝不把应用名挤掉
                            SourceTag(
                                text = sourceLabelTag,
                                modifier = Modifier.widthIn(max = 96.dp),
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = stringResource(Res.string.version_transition_label),
                            maxLines = 1,
                            style = MiuixTheme.textStyles.body2.copy(lineHeight = 18.sp),
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                        Text(
                            text = stringResource(
                                Res.string.version_transition,
                                app.installedVersionName.ifBlank { "-" },
                                app.versionName,
                            ),
                            modifier = Modifier
                                .padding(start = 4.dp)
                                .basicMarquee(iterations = Int.MAX_VALUE),
                            maxLines = 1,
                            style = MiuixTheme.textStyles.body2.copy(lineHeight = 18.sp),
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                    Text(
                        text = updateSizeText(app),
                        maxLines = 1,
                        style = MiuixTheme.textStyles.body2.copy(lineHeight = 18.sp),
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
            AppActionButton(
                packageName = app.packageName,
                actionText = actionText,
                actionKind = AppActionKind.UPDATE,
                downloadState = downloadState,
                onAction = onAction,
                onResumeDownload = onAction,
                onInstallDownloaded = onInstallDownloaded,
                onCancel = onCancel,
                minHeight = 34.dp,
                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            )
        }
        // 展开/收起统一用同一个时长：正文高度动画和操作行的出入场同步，
        // 原来正文走 animateContentSize 的默认弹簧、操作行是硬出现，看起来一快一慢
        Box(
            Modifier
                .fillMaxWidth()
                .animateContentSize(animationSpec = changeLogExpandSpec),
        ) {
            SelectionContainer(modifier = Modifier.fillMaxWidth()) {
                if (isSelfUpdate && expanded) {
                    // 自更新日志一般就是 .md 写的发布说明：展开后按 Markdown 渲染
                    ModuleReadmeText(
                        html = remember(changeLog) { markdownToHtml(changeLog) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 44.dp),
                        onOpenLink = { url -> runCatching { uriHandler.openUri(url) } },
                    )
                } else {
                    Text(
                        text = if (expanded) changeLog else collapsedChangeLog,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(end = 44.dp),
                        maxLines = if (expanded) Int.MAX_VALUE else 1,
                        overflow = TextOverflow.Clip,
                        color = MiuixTheme.colorScheme.onSurfaceSecondary,
                        style = changeLogStyle,
                    )
                }
            }
            if (showMore) {
                Row(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .height(IntrinsicSize.Min)
                        .clickable(interactionSource = null, indication = null) {
                            expanded = true
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = stringResource(Res.string.expand_change_log),
                        color = MiuixTheme.colorScheme.primary,
                        style = changeLogStyle,
                    )
                }
            }
        }
        AnimatedVisibility(
            visible = expanded,
            enter = expandVertically(animationSpec = changeLogExpandSpec, expandFrom = Alignment.Top) +
                fadeIn(animationSpec = changeLogFadeSpec),
            exit = shrinkVertically(animationSpec = changeLogExpandSpec, shrinkTowards = Alignment.Top) +
                fadeOut(animationSpec = changeLogFadeSpec),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(
                        text = stringResource(Res.string.ignore_once),
                        modifier = Modifier.clickable(
                            interactionSource = null,
                            indication = null,
                            onClick = onIgnoreOnce,
                        ),
                        color = MiuixTheme.colorScheme.primary,
                        style = changeLogStyle,
                    )
                    Text(
                        text = stringResource(Res.string.ignore_permanent),
                        modifier = Modifier.clickable(
                            interactionSource = null,
                            indication = null,
                            onClick = onIgnorePermanent,
                        ),
                        color = MiuixTheme.colorScheme.primary,
                        style = changeLogStyle,
                    )
                }
                Text(
                    text = stringResource(Res.string.collapse_change_log),
                    modifier = Modifier.clickable(interactionSource = null, indication = null) {
                        expanded = false
                    },
                    color = MiuixTheme.colorScheme.primary,
                    style = changeLogStyle,
                )
            }
        }
    }
    }
}
internal fun updateSizeText(app: MarketAppInfo) = buildAnnotatedString {
    val fullSize = formatSize(app.apkSize)
    val hasDelta = app.deltaSize > 0L && app.deltaSize < app.apkSize
    if (!hasDelta) {
        append(fullSize)
        return@buildAnnotatedString
    }

    append(formatSize(app.deltaSize))
    append("  ")
    val fullSizeStart = length
    append(fullSize)
    addStyle(
        SpanStyle(textDecoration = TextDecoration.LineThrough),
        fullSizeStart,
        length,
    )
}

/** 更新检查进度条：确定态进度 + 「检查更新中 x/y」。total<=0 时无进度可报，不显示。 */
@Composable
private fun UpdateCheckProgressBar(done: Int, total: Int, modifier: Modifier = Modifier) {
    val progress = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        LinearProgressIndicator(
            progress = progress,
            modifier = Modifier.fillMaxWidth(),
        )
        Text(
            text = stringResource(Res.string.update_check_progress, done, total),
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            style = MiuixTheme.textStyles.body2,
        )
    }
}

/** 还没有任何结果时的全屏检查中状态。 */
@Composable
private fun UpdatesCheckingProgress(done: Int, total: Int, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier.padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        UpdateCheckProgressBar(done = done, total = total, modifier = Modifier.fillMaxWidth())
    }
}

/** 空态提示 + 下拉刷新：提示文案本身不可滚动，套一层 verticalScroll 才能把下拉手势交给 PullToRefresh。 */
@Composable
private fun RefreshableHint(
    text: String,
    padding: PaddingValues,
    refreshing: Boolean,
    onRefresh: () -> Unit,
) {
    val pullToRefreshState = rememberPullToRefreshState()
    PullToRefresh(
        isRefreshing = refreshing,
        onRefresh = onRefresh,
        pullToRefreshState = pullToRefreshState,
        contentPadding = PaddingValues(),
        refreshTexts = listOf("", "", "", ""),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.Center,
        ) {
            UpdatesHint(text, padding)
        }
    }
}

@Composable
private fun UpdatesHint(text: String, padding: PaddingValues) {
    Box(
        modifier = Modifier.fillMaxSize().padding(padding),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            style = MiuixTheme.textStyles.main,
        )
    }
}

@Composable
private fun AppListPermissionRequiredState(
    modifier: Modifier = Modifier,
    uiPlatform: UiPlatform,
) {
    Column(
        modifier = modifier.padding(horizontal = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            stringResource(Res.string.app_list_permission_required),
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            textAlign = TextAlign.Center,
            style = MiuixTheme.textStyles.main,
        )
        Text(
            stringResource(Res.string.app_list_permission_refresh_hint),
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            textAlign = TextAlign.Center,
            style = MiuixTheme.textStyles.body2,
        )
        AppButton(
            text = stringResource(Res.string.go_to_settings),
            onClick = { uiPlatform.openAppSettings() },
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = 100.dp,
            colors = ButtonDefaults.buttonColorsPrimary(),
        )
    }
}
