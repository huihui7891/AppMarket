package com.app.market.ui.screen

import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.CompositionLocalProvider
import com.app.market.ui.component.LocalPageGlassBackdrop
import com.app.market.ui.component.rememberOverlayBackdrop
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.window.Popup
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.market.domain.model.download.DownloadPhase
import com.app.market.domain.model.download.DownloadState
import com.app.market.ui.component.ErrorDetails
import com.app.market.ui.component.DownloadRemoveButton
import com.app.market.resources.Res
import com.app.market.resources.delete
import com.app.market.resources.cancel_all
import com.app.market.resources.cancel_all_message
import com.app.market.resources.cancel
import com.app.market.resources.cancel_download_title
import com.app.market.resources.confirm
import com.app.market.resources.download
import com.app.market.resources.download_section_active
import com.app.market.resources.download_section_completed
import com.app.market.resources.download_section_completed_clear
import com.app.market.resources.download_section_completed_clear_confirm
import com.app.market.resources.download_failed
import com.app.market.resources.download_finished
import com.app.market.resources.download_paused
import com.app.market.resources.download_ready
import com.app.market.resources.downloading_apps
import com.app.market.resources.download_queue_title
import com.app.market.resources.downloading_apps_empty
import com.app.market.resources.downloading_short
import com.app.market.resources.installing_short
import com.app.market.resources.pause_all
import com.app.market.resources.start_all
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.text.selection.SelectionContainer
import com.app.market.resources.expand_change_log
import com.app.market.resources.collapse_change_log
import com.app.market.resources.version_transition
import com.app.market.resources.version_transition_label
import com.app.market.ui.component.AppActionButton
import com.app.market.ui.component.SourceTag
import com.app.market.ui.component.rememberDownloadSourceBadge
import com.app.market.ui.component.AppCompactButton
import com.app.market.ui.component.AppIconDropdownMenu
import com.app.market.domain.model.market.AppSource
import com.app.market.ui.component.AppIcon
import com.app.market.ui.component.SelfAppIconMarker
import com.app.market.viewmodel.SELF_UPDATE_APP_ID
import com.app.market.ui.component.AppTextButton
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import com.app.market.ui.util.AppMarketBrandColor
import com.app.market.domain.model.theme.DownloadSourceBadge
import com.app.market.ui.util.appSourceBrandColor
import com.app.market.ui.util.appSourceLabel
import com.app.market.ui.util.appSourceLetterColors
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.graphics.luminance
import com.app.market.ui.component.CardSegmentContainer
import com.app.market.ui.component.SectionTitle
import com.app.market.ui.component.MainTabScaffold
import com.app.market.ui.component.mainTabPadding
import com.app.market.ui.component.MarketScaffold
import com.app.market.ui.component.PageVerticalPadding
import com.app.market.ui.model.AppActionKind
import androidx.compose.ui.graphics.lerp
import com.app.market.ui.util.appDisplayName
import com.app.market.ui.util.toPlainStoreText
import com.app.market.ui.util.appSourceBrandBrush
import com.app.market.viewmodel.DownloadingAppsViewModel
import com.app.market.i18n.appStringResource as stringResource
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import com.app.market.ui.theme.PopupTheme
import com.app.market.ui.component.GlassAwareDialog

@Composable
fun DownloadingAppsScreen(
    viewModel: DownloadingAppsViewModel,
    onOpenDetail: (DownloadState) -> Unit,
    onBack: (() -> Unit)? = null,
    bottomPadding: Dp = 0.dp,
) {
    val iconOverrides by viewModel.iconOverrides.collectAsStateWithLifecycle()
    val states by viewModel.downloadStates.collectAsStateWithLifecycle()
    val showPartProgress by viewModel.showPartProgress.collectAsStateWithLifecycle()
    // 直接用「来源+版本+包名」的 DownloadTaskKey 当 key，天然区分不同来源/版本，不另造字符串 ID
    val entries = remember(states) {
        states.toList().sortedWith { (_, a), (_, b) -> DownloadOrder.compare(a, b) }
    }
    val installedVersions = remember { mutableStateOf(emptyMap<String, Long>()) }
    LaunchedEffect(entries) {
        if (entries.isNotEmpty()) {
            installedVersions.value = viewModel.installedVersions(entries.map { it.second.packageName })
        }
    }
    val downloadText = stringResource(Res.string.download)
    // 分成两组：未完成（下载中/排队/暂停/失败/安装中）在上，已下载待安装在下。
    val activeEntries = remember(entries) {
        entries.filter { (_, st) -> st.phase != DownloadPhase.DOWNLOADED }
    }
    val completedEntries = remember(entries) {
        entries.filter { (_, st) -> st.phase == DownloadPhase.DOWNLOADED }
    }
    var bulkCancelConfirmVisible by remember { mutableStateOf(false) }
    var clearCompletedConfirmVisible by remember { mutableStateOf(false) }
    val moreActions: @Composable RowScope.() -> Unit = {
        BulkActionsMenu(
            onResumeAll = viewModel::resumeAll,
            onPauseAll = viewModel::pauseAll,
            onCancelAll = { bulkCancelConfirmVisible = true },
        )
    }

    val listState = rememberLazyListState()
    val title = stringResource(Res.string.download_queue_title)
    val listContent: @Composable (Modifier, PaddingValues) -> Unit = { listModifier, innerPadding ->
        Box(Modifier.fillMaxSize()) {
            if (entries.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(innerPadding),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(Res.string.downloading_apps_empty),
                        style = MiuixTheme.textStyles.main,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            } else {
                val sourceBadge = rememberDownloadSourceBadge()
                val sourceBranded = sourceBadge == DownloadSourceBadge.BRAND
                val activeTitle = stringResource(Res.string.download_section_active)
                val completedTitle = stringResource(Res.string.download_section_completed)
                val activeEmpty = stringResource(Res.string.downloading_apps_empty)
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize().scrollEndHaptic().overScrollVertical().then(listModifier),
                    contentPadding = innerPadding.mainTabPadding(bottomPadding, top = PageVerticalPadding),
                ) {
                    // 每个分组内的行卡片独立成一组：首尾各自带圆角，中间的方角。
                    fun LazyListScope.downloadGroup(
                        groupKey: String,
                        title: String,
                        items: List<Pair<com.app.market.domain.model.download.DownloadTaskKey, DownloadState>>,
                        emptyPlaceholder: String? = null,
                        first: Boolean = false,
                    ) {
                        if (items.isEmpty() && emptyPlaceholder == null) return
                        item(key = "${groupKey}-title") {
                            SectionTitle(text = title, topPadding = if (first) 0.dp else 20.dp)
                        }
                        if (items.isEmpty()) {
                            item(key = "${groupKey}-empty") {
                                Box(
                                    modifier = Modifier.fillMaxWidth().padding(vertical = 48.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        text = emptyPlaceholder.orEmpty(),
                                        style = MiuixTheme.textStyles.body2,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    )
                                }
                            }
                            return
                        }
                        // 每个分组只创建一个连续卡片容器；行内容直接放在容器内部，
                        // 避免每行独立 drawBackdrop 后在长更新日志处露出圆角接缝。
                        item(key = "${groupKey}-card") {
                            val groupSource = items.firstOrNull()?.second?.source
                            CardSegmentContainer(
                                isFirst = true,
                                isLast = true,
                                horizontalPadding = 0.dp,
                                modifier = Modifier.animateItem(placementSpec = null),
                                containerBrush = if (sourceBranded) {
                                    run {
                                        val base = CardDefaults.defaultColors().color
                                        groupSource?.let { appSourceBrandBrush(it, base) }
                                    }
                                } else {
                                    null
                                },
                                containerColor = if (!sourceBranded) {
                                    CardDefaults.defaultColors().color
                                } else {
                                    run {
                                        val base = CardDefaults.defaultColors().color
                                        if (groupSource != null && appSourceBrandBrush(groupSource, base) == null) {
                                            lerp(base, appSourceBrandColor(groupSource), 0.22f)
                                        } else {
                                            null
                                        }
                                    }
                                },
                            ) {
                                items.forEach { entry ->
                                    key(entry.first) {
                                        val state = entry.second
                                        val icon = iconOverrides[state.packageName]
                                        DownloadingAppRow(
                                            state = if (icon != null) state.copy(icon = icon) else state,
                                            showPartProgress = showPartProgress,
                                            actionText = downloadText,
                                            isUpdate = installedVersions.value[state.packageName]
                                                ?.let { state.versionCode > it } == true,
                                            onOpenDetail = { onOpenDetail(state) },
                                            onResume = { viewModel.resume(state) },
                                            onInstallDownloaded = { viewModel.installDownloaded(state) },
                                            onRemove = { viewModel.remove(entry.first) },
                                            onCancel = { viewModel.pause(entry.first) },
                                            sourceLabelTag = if (sourceBadge == DownloadSourceBadge.PLAIN) {
                                                state.source?.let { appSourceLabel(it) }
                                            } else {
                                                null
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }

                    downloadGroup(
                        groupKey = "active",
                        title = activeTitle,
                        items = activeEntries,
                        emptyPlaceholder = activeEmpty,
                        first = true,
                    )
                    downloadGroup(
                        groupKey = "completed",
                        title = completedTitle,
                        items = completedEntries,
                    )
                }
            }
        }
    }

    if (onBack != null) {
        MarketScaffold(
            title = title,
            onBack = onBack,
            actions = moreActions,
        ) { innerPadding, scrollBehavior ->
            listContent(Modifier.nestedScroll(scrollBehavior.nestedScrollConnection), innerPadding)
        }
    } else {
        MainTabScaffold(
            title = title,
            isContentScrolled = entries.isNotEmpty() && listState.canScrollBackward,
            actions = moreActions,
        ) { innerPadding, scrollBehavior ->
            LaunchedEffect(entries.isEmpty()) {
                if (entries.isEmpty()) scrollBehavior.state.heightOffset = 0f
            }
            listContent(Modifier.nestedScroll(scrollBehavior.nestedScrollConnection), innerPadding)
        }
    }
    PopupTheme { GlassAwareDialog(
        show = bulkCancelConfirmVisible,
        title = stringResource(Res.string.cancel_all),
        onDismissRequest = { bulkCancelConfirmVisible = false },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = stringResource(Res.string.cancel_all_message),
                color = MiuixTheme.colorScheme.onSurface,
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                AppTextButton(
                    modifier = Modifier.weight(1f),
                    text = stringResource(Res.string.cancel),
                    onClick = { bulkCancelConfirmVisible = false },
                )
                Spacer(Modifier.width(16.dp))
                AppTextButton(
                    modifier = Modifier.weight(1f),
                    text = stringResource(Res.string.confirm),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        bulkCancelConfirmVisible = false
                        viewModel.removeAll()
                    },
                )
            }
        }
    } }
    PopupTheme { GlassAwareDialog(
        show = clearCompletedConfirmVisible,
        title = stringResource(Res.string.download_section_completed_clear),
        onDismissRequest = { clearCompletedConfirmVisible = false },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = stringResource(Res.string.download_section_completed_clear_confirm),
                color = MiuixTheme.colorScheme.onSurface,
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                AppTextButton(
                    modifier = Modifier.weight(1f),
                    text = stringResource(Res.string.cancel),
                    onClick = { clearCompletedConfirmVisible = false },
                )
                Spacer(Modifier.width(16.dp))
                AppTextButton(
                    modifier = Modifier.weight(1f),
                    text = stringResource(Res.string.confirm),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        clearCompletedConfirmVisible = false
                        viewModel.clearCompleted()
                    },
                )
            }
        }
    } }
}

/** 下载管理的批量操作菜单，和详情页共用三点按钮及变换动画。 */
@Composable
private fun BulkActionsMenu(
    onResumeAll: () -> Unit,
    onPauseAll: () -> Unit,
    onCancelAll: () -> Unit,
) {
    AppIconDropdownMenu(
        iconTint = Color.Black,
        items = listOf(
            stringResource(Res.string.start_all) to onResumeAll,
            stringResource(Res.string.pause_all) to onPauseAll,
            stringResource(Res.string.cancel_all) to onCancelAll,
        ),
    )
}

@Composable
private fun DownloadingAppRow(
    state: DownloadState,
    showPartProgress: Boolean,
    actionText: String,
    isUpdate: Boolean,
    onOpenDetail: () -> Unit,
    onResume: () -> Unit,
    onInstallDownloaded: () -> Unit,
    onRemove: () -> Unit,
    onCancel: () -> Unit,
    sourceLabelTag: String? = null,
) {
    // 与更新卡片同一套品牌水印：Google Play 逐字母四色（logo 做法），其余来源单色
    val sourceBadge = rememberDownloadSourceBadge()
    Box(modifier = Modifier.fillMaxWidth()) {
        val brandText = if (sourceBadge != DownloadSourceBadge.BRAND) {
            ""
        } else {
            state.source?.let { appSourceLabel(it) }.orEmpty()
        }
        val brandLayer = if (brandText.isNotEmpty() && LocalPageGlassBackdrop.current != null) rememberLayerBackdrop() else null
        if (brandText.isNotEmpty()) {
            val textMeasurer = rememberTextMeasurer()
            val brandColor = if (sourceBadge == DownloadSourceBadge.BRAND) {
                state.source?.let { appSourceBrandColor(it) } ?: AppMarketBrandColor
            } else {
                MiuixTheme.colorScheme.onSurfaceVariantSummary
            }
            val dark = MiuixTheme.colorScheme.onBackground.luminance() > 0.5f
            val letterColors = if (sourceBadge == DownloadSourceBadge.BRAND) {
                state.source?.let { appSourceLetterColors(it, dark) }
            } else {
                null
            }
            // 彩色（逐字母）比单色更容易被底色吃掉，透明度给得更高一档
            val brandAlpha = if (letterColors != null) 0.30f else 0.14f
            val brandTextLayout = remember(brandText, letterColors) {
                textMeasurer.measure(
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
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(
                        with(androidx.compose.ui.platform.LocalDensity.current) {
                            brandTextLayout.size.height.toDp() + 8.dp
                        }
                    )
                    .then(if (brandLayer != null) Modifier.layerBackdrop(brandLayer) else Modifier)
                    .clipToBounds(),
            ) {
                drawText(
                    textLayoutResult = brandTextLayout,
                    color = if (letterColors != null) Color.Unspecified else brandColor.copy(alpha = brandAlpha),
                    topLeft = Offset(
                        x = size.width - brandTextLayout.size.width - 20.dp.toPx(),
                        y = size.height - brandTextLayout.size.height - 4.dp.toPx(),
                    ),
                )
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
                        // Prefer the installed icon supplied by the ViewModel; otherwise keep the task icon.
                        url = if (state.appId == SELF_UPDATE_APP_ID) SelfAppIconMarker else state.icon,
                        contentDescription = appDisplayName(state.displayName, state.source),
                        size = 48.dp,
                    )
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = appDisplayName(state.displayName, state.source),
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
                                text = if (state.installedVersionName.isBlank()) {
                                    // 全新下载：没有旧版本可对比，直接显示要下载的版本
                                    state.versionName.ifBlank { "-" }
                                } else {
                                    stringResource(
                                        Res.string.version_transition,
                                        state.installedVersionName,
                                        state.versionName.ifBlank { "-" },
                                    )
                                },
                                modifier = Modifier.padding(start = 4.dp),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MiuixTheme.textStyles.body2.copy(lineHeight = 18.sp),
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                        Text(
                            text = downloadSizeText(state),
                            maxLines = 1,
                            style = MiuixTheme.textStyles.body2.copy(lineHeight = 18.sp),
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
                // 移除键属于任务行，不能随进度按钮切换到重试或安装而消失。
                DownloadRemoveButton(
                    contentDescription = stringResource(
                        when (state.phase) {
                            DownloadPhase.QUEUED, DownloadPhase.DOWNLOADING, DownloadPhase.PAUSED -> Res.string.cancel_download_title
                            else -> Res.string.delete
                        },
                    ),
                    onClick = onRemove,
                )
                Spacer(Modifier.width(2.dp))
                CompositionLocalProvider(LocalPageGlassBackdrop provides rememberOverlayBackdrop(brandLayer)) {
                    AppActionButton(
                        showTransferCancel = false,
                        packageName = state.packageName,
                        actionText = actionText,
                        actionKind = if (isUpdate) AppActionKind.UPDATE else AppActionKind.INSTALL,
                        downloadState = state,
                        onAction = onResume,
                        onResumeDownload = onResume,
                        onInstallDownloaded = { onInstallDownloaded() },
                        onCancel = { onCancel() },
                        minHeight = 34.dp,
                        insideMargin = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                    )
                }
            }
            if (showPartProgress && state.parts.isNotEmpty() &&
                (state.phase == DownloadPhase.DOWNLOADING || state.phase == DownloadPhase.PAUSED)) {
                val parts = state.parts.sortedBy { it.from }
                val total = (parts.last().to + 1).coerceAtLeast(1L).toDouble()
                Canvas(Modifier.fillMaxWidth().height(4.dp)) {
                    drawRect(Color.Gray.copy(alpha = 0.15f))
                    parts.forEach { part ->
                        val start = (part.from / total * size.width).toFloat()
                        val width = (part.downloaded / total * size.width).toFloat()
                        val color = when {
                            part.injured -> Color(0xFFE05252)
                            part.isCompleted -> Color(0xFF448AFF)
                            part.active -> Color(0xFF44B86B)
                            else -> Color(0xFF448AFF).copy(alpha = 0.25f)
                        }
                        drawRect(color, topLeft = Offset(start, 0f), size = androidx.compose.ui.geometry.Size(width, size.height))
                    }
                }
            }
            if (state.phase == DownloadPhase.FAILED && state.errorMessage.isNotBlank()) {
                ErrorDetails(raw = state.errorMessage)
            }
            if (state.changeLog.isNotBlank()) {
                var expanded by remember { mutableStateOf(false) }
                // 只有单行显示被截断（内容比一行长）时才需要「展开」按钮，
                // 一行放得下的更新日志不该出现一个点了也没变化的箭头
                var overflows by remember(state.changeLog) { mutableStateOf(false) }
                val changeLog = remember(state.changeLog) { state.changeLog.toPlainStoreText() }
                // 与更新页同款：折叠态把换行压平成单行连续文字，首行不会只剩「近期更新:」这种小标题
                val collapsedChangeLog = remember(changeLog) {
                    changeLog.replace(WhitespaceRegex, " ").trim()
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .animateContentSize(),
                ) {
                    SelectionContainer(modifier = Modifier.fillMaxWidth()) {
                        Text(
                            text = if (expanded) changeLog else collapsedChangeLog,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(end = if (overflows || expanded) 44.dp else 0.dp),
                            maxLines = if (expanded) Int.MAX_VALUE else 1,
                            overflow = TextOverflow.Clip,
                            onTextLayout = { result ->
                                if (!expanded) overflows = result.hasVisualOverflow || result.lineCount > 1
                            },
                            color = MiuixTheme.colorScheme.onSurfaceSecondary,
                            style = MiuixTheme.textStyles.body2,
                        )
                    }
                    if (overflows || expanded) {
                        Text(
                            text = stringResource(
                                if (expanded) Res.string.collapse_change_log else Res.string.expand_change_log,
                            ),
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .clickable(interactionSource = null, indication = null) { expanded = !expanded },
                            color = MiuixTheme.colorScheme.primary,
                            style = MiuixTheme.textStyles.body2,
                        )
                    }
                }
            }
        }
    }
}

/** 大小行：与更新卡片的「大小」同款式。 */
private fun downloadSizeText(state: DownloadState): String = com.app.market.ui.util.formatSize(state.apkSize)

private val PhaseRank = mapOf(
    DownloadPhase.DOWNLOADING to 0,
    DownloadPhase.INSTALLING to 1,
    DownloadPhase.AWAITING_USER_ACTION to 2,
    DownloadPhase.QUEUED to 3,
    DownloadPhase.PAUSED to 4,
    DownloadPhase.FAILED to 5,
    DownloadPhase.DOWNLOADED to 6,
)

@Composable
private fun statusText(state: DownloadState): String = when (state.phase) {
    DownloadPhase.QUEUED -> stringResource(Res.string.downloading_short)
    DownloadPhase.DOWNLOADING -> if ((state.progress ?: 0f) >= 100f) {
        stringResource(Res.string.installing_short)
    } else {
        state.progress?.let { com.app.market.domain.model.download.formatPercent(it) }
            ?: stringResource(Res.string.downloading_short)
    }
    DownloadPhase.PAUSED -> state.progress
        ?.let { "${stringResource(Res.string.download_paused)} · ${com.app.market.domain.model.download.formatPercent(it)}" }
        ?: stringResource(Res.string.download_paused)
    DownloadPhase.INSTALLING -> stringResource(Res.string.installing_short)
    DownloadPhase.AWAITING_USER_ACTION -> stringResource(Res.string.installing_short)
    DownloadPhase.DOWNLOADED -> if (state.isComplete) {
        stringResource(Res.string.download_ready)
    } else {
        stringResource(Res.string.download_finished)
    }

    DownloadPhase.FAILED -> stringResource(Res.string.download_failed)
}

/** 下载顺序：进行中的排前面，已结束的沉底；同相位按提交顺序（列表即插入顺序）保持稳定。 */
private val DownloadOrder = compareBy<DownloadState> { PhaseRank[it.phase] ?: Int.MAX_VALUE }

// Repository images are used only when an installed icon is unavailable.