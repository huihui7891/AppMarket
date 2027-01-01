package com.app.market.ui.screen

import com.app.market.domain.repository.FavoriteApp
import com.app.market.domain.repository.FavoritesRepository
import com.app.market.resources.favorite_add
import com.app.market.resources.favorite_remove
import com.app.market.resources.save_error
import com.app.market.ui.util.toPlainStoreText
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.MutatePriority
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.FlingBehavior
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.foundation.border
import com.app.market.ui.component.AppSegmentedCapsuleTabs
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.window.Dialog
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import com.app.market.ui.component.SaveableImageBox
import com.app.market.ui.component.AppIconDropdownMenu
import com.app.market.ui.component.backgroundCapsuleMaterial
import com.app.market.ui.component.CardSegmentContainer
import com.app.market.ui.theme.LocalAppDarkTheme
import com.app.market.ui.theme.LocalAppBackgroundImage
import com.app.market.ui.component.DialogActions
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.input.pointer.util.VelocityTracker
// 页签切换动画已移除，相关 import 一并清理
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.zIndex
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import coil3.SingletonImageLoader
import coil3.compose.AsyncImagePainter
import coil3.compose.LocalPlatformContext
import coil3.compose.rememberAsyncImagePainter
import coil3.request.ImageRequest
import com.app.market.domain.model.download.DownloadState
import com.app.market.domain.model.market.AppComment
import com.app.market.domain.model.market.AppDetail
import com.app.market.domain.model.market.AppScreenshot
import com.app.market.domain.model.market.AppSource
import com.app.market.domain.model.market.AppVideo
import com.app.market.domain.model.market.MarketAppInfo
import com.app.market.domain.model.market.MarketLink
import com.app.market.domain.model.market.ScreenshotOrientation
import com.app.market.domain.model.market.isDownloadBlocked
import com.app.market.domain.model.market.isReservation
import com.app.market.platform.ShareResult
import com.app.market.platform.UiPlatform
import com.app.market.resources.download
import com.app.market.resources.save_as
import com.app.market.domain.repository.TranslationRepository
import com.app.market.ui.util.translationMessage
import com.app.market.ui.util.translationTarget
import com.app.market.ui.component.translateIconVector
import com.app.market.ui.util.detailTranslationSource
import com.app.market.ui.util.htmlToPlainText
import com.app.market.ui.util.translateHtmlInPlace
import com.app.market.ui.util.translateMarkdownInPlace
import com.app.market.resources.Res
import com.app.market.resources.age_rating
import com.app.market.resources.app_detail
import com.app.market.resources.app_info
import com.app.market.resources.app_size
import com.app.market.resources.app_update_time
import com.app.market.resources.app_version_name
import com.app.market.resources.app_version_code
import com.app.market.resources.cancel
import com.app.market.resources.cancel_download
import com.app.market.resources.confirm
import com.app.market.resources.detail_attachments
import com.app.market.resources.detail_back_to_source
import com.app.market.resources.detail_collaborators
import com.app.market.resources.detail_collapse_versions
import com.app.market.resources.detail_document_load_failed
import com.app.market.resources.detail_history_load_failed
import com.app.market.resources.detail_homepage
import com.app.market.resources.detail_installed_label
import com.app.market.resources.detail_loading_dots
import com.app.market.resources.detail_module_attachments
import com.app.market.resources.detail_no_older_versions
import com.app.market.resources.detail_open_source_link
import com.app.market.resources.detail_package_name_label
import com.app.market.resources.detail_readme_load_failed
import com.app.market.resources.detail_show_versions
import com.app.market.resources.detail_tab_info
import com.app.market.resources.detail_tab_readme
import com.app.market.resources.detail_tab_versions
import com.app.market.resources.no_translatable_content
import com.app.market.resources.translation
import com.app.market.resources.translation_failed
import com.app.market.resources.translation_in_progress
import com.app.market.resources.translated
import com.app.market.resources.update_required
import com.app.market.resources.manual_pick_version
import com.app.market.resources.manual_update_version_code
import com.app.market.resources.no_historical_versions
import com.app.market.resources.no_results
import com.app.market.resources.retry
import com.app.market.resources.comments_and_scores
import com.app.market.resources.date_full
import com.app.market.resources.download_count
import com.app.market.resources.historical_versions
import com.app.market.resources.historical_versions_summary
import com.app.market.resources.ic_star
import com.app.market.resources.ic_star_fill
import com.app.market.resources.introduction
import com.app.market.resources.more_options
import com.app.market.resources.no_other_app_store
import com.app.market.resources.num_comments
import com.app.market.resources.open
import com.app.market.resources.download_unavailable
import com.app.market.resources.open_in_other_app_store
import com.app.market.resources.open_link_failed
import com.app.market.resources.package_name
import com.app.market.resources.preview
import com.app.market.resources.privacy_policy
import com.app.market.resources.registration_num
import com.app.market.resources.reinstall
import com.app.market.resources.reserve
import com.app.market.resources.reservation_count
import com.app.market.resources.reservation_only
import com.app.market.resources.share
import com.app.market.resources.share_failed
import com.app.market.resources.share_link_copied
import com.app.market.resources.tap_to_open
import com.app.market.resources.update
import com.app.market.resources.video_play
import com.app.market.resources.view_more
import com.app.market.resources.view_offer
import com.app.market.ui.component.ModuleReadmeText
import com.app.market.ui.component.ReadmeBlock
import com.app.market.ui.component.parseReadmeBlocks
import com.app.market.ui.component.AppActionButton
import com.app.market.ui.component.CancelableDownloadPhases
import com.app.market.ui.component.ProgressButtonWidth
import com.app.market.ui.component.TransferCancelButton
import com.app.market.ui.component.AppAsyncImage
import com.app.market.ui.component.AppButton
import com.app.market.ui.component.AppTextButton
import com.app.market.ui.component.ErrorDetails
import com.app.market.ui.component.AppIcon
import com.app.market.ui.component.AppVideoViewer
import com.app.market.ui.component.backgroundAwareSectionTitleColor
import com.app.market.ui.component.AppSearchField
import com.app.market.ui.component.DialogSelectionRow
import com.app.market.ui.component.SearchGlassRow
import com.app.market.ui.component.CollapsibleMarketScaffold
import com.app.market.ui.component.GlassTopAppBarIconButton
import com.app.market.ui.component.TopBarActionWithStatus
import com.app.market.ui.component.backgroundAwareContainerColor
import com.app.market.ui.component.cardGlass
import com.app.market.ui.component.LoadingBox
import com.app.market.ui.component.PageVerticalPadding
import com.app.market.ui.model.AppActionKind
import com.app.market.ui.model.actionKind
import com.app.market.ui.util.allowColorSampling
import com.app.market.ui.util.animatedRect
import com.app.market.ui.util.appDisplayName
import com.app.market.ui.util.formatCount
import com.app.market.ui.util.formatSize
import com.app.market.ui.util.installActionText
import com.app.market.ui.util.localDateOf
import com.app.market.ui.util.splitAppDisplayName
import com.app.market.ui.util.topRegionLuminance
import com.app.market.viewmodel.AppDetailViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.number
import org.jetbrains.compose.resources.painterResource
import com.app.market.i18n.appStringResource as stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import com.app.market.ui.theme.PopupTheme
import com.app.market.ui.component.GlassAwareDialog
import com.app.market.ui.component.HistorySheetDialog
import top.yukonga.miuix.kmp.basic.InfiniteProgressIndicator
import top.yukonga.miuix.kmp.anim.folmeSpring
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import com.app.market.ui.component.BackgroundAwareCard as Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.glass.GlassSegmentedTabRowDefaults
import top.yukonga.miuix.kmp.basic.Text
import com.app.market.ui.component.CommentsSheet
import top.yukonga.miuix.kmp.squircle.squircleBackground
import top.yukonga.miuix.kmp.squircle.squircleClip
import top.yukonga.miuix.kmp.squircle.squircleSurface
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.springAnimateToPage
import top.yukonga.miuix.kmp.utils.PagerNavigationSpringSpec
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.milliseconds
import com.app.market.ui.component.AppIcons
import com.app.market.viewmodel.HistoricalVersionsUiState
import com.app.market.viewmodel.HistoricalVersionsViewModel
import com.app.market.ui.component.SourceTag
import com.app.market.ui.component.UpdateSourceSelectionPicker
import com.app.market.ui.util.appSourceLabel
import com.app.market.resources.history_sources
import com.app.market.resources.update_source_all
import com.app.market.resources.update_source_aggregate
import com.app.market.ui.widget.MiuixDropdownButton
import com.app.market.domain.model.market.AppHistoricalVersion
import androidx.compose.ui.layout.boundsInWindow
import top.yukonga.miuix.kmp.glass.rememberGlassPopupAnchor

private val PREVIEW_ITEM_HEIGHT = 200.dp
private const val PORTRAIT_SCREENSHOT_RATIO = 5f / 9f
private const val SCREENSHOT_RATIO_TIMEOUT_MS = 5_000L
private const val SCREENSHOT_RATIO_SAMPLE_PX = 256
private const val SCREENSHOT_RATIO_CONCURRENCY = 3

private const val SCREENSHOT_VIEWER_ANIM_MS = 400
private const val SCREENSHOT_CORNER_DP = 16f
private const val LANDSCAPE_SCREENSHOT_RATIO = 16f / 9f

private const val PROMOTION_EXPANDED_RATIO = 9f / 16f

// miuix sheet 把手区 24dp + 空标题行 18dp

@Composable
fun AppDetailScreen(
    viewModel: AppDetailViewModel,
    appId: Long,
    packageName: String,
    initialDisplayName: String,
    externalQuery: String? = null,
    source: AppSource = AppSource.XIAOMI,
    onOpenDetail: (MarketAppInfo) -> Unit,
    onOpenHistory: (MarketAppInfo) -> Unit,
    onBack: () -> Unit,
) {
    val uiPlatform = koinInject<UiPlatform>()
    val uriHandler = LocalUriHandler.current
    LaunchedEffect(appId, packageName, externalQuery, source) {
        viewModel.load(appId, packageName, externalQuery, source)
    }
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val downloadStates = viewModel.downloadStates.collectAsStateWithLifecycle()

    val installText = installActionText()
    val updateText = stringResource(Res.string.update)
    val openText = stringResource(Res.string.open)
    val reserveText = stringResource(Res.string.reserve)
    val current = state.detail
    val currentActionKind = state.actionKind
    val currentPackageName = current?.app?.packageName
    // 下载进度由按钮读取，避免每次变化都重组整个详情页。
    val currentDownloadState = remember(currentPackageName) {
        derivedStateOf { currentPackageName?.let { downloadStates.value[it] } }
    }
    val canRedownload = current != null && !current.app.isDownloadBlocked() && currentActionKind == AppActionKind.OPEN
    val actionKind = currentActionKind ?: current?.app?.actionKind()
    val actionText = if (current?.reservationCount != null && actionKind == AppActionKind.RESERVE) {
        stringResource(Res.string.reservation_only)
    } else if (current?.app?.isDownloadBlocked() == true && actionKind != AppActionKind.OPEN) {
        stringResource(Res.string.download_unavailable)
    } else when (actionKind) {
        AppActionKind.INSTALL -> installText
        AppActionKind.UPDATE -> updateText
        AppActionKind.OPEN -> openText
        AppActionKind.RESERVE -> reserveText
        null -> ""
    }
    val collapsedTitle = when {
        current != null -> appDisplayName(current.app)
        source in AppSource.RepositorySources -> appDisplayName(initialDisplayName.ifBlank { packageName }, source)
        else -> stringResource(Res.string.app_detail)
    }

    // ---- 详情翻译：右上角按钮 → 弹层展示译文（不破坏原有渲染结构） ----
    val translations = koinInject<TranslationRepository>()
    val target = translationTarget()
    val translationScope = key(target) { rememberCoroutineScope() }
    var translation by remember(target) { mutableStateOf(DetailTranslationState()) }
    val detailTabs = when (current?.app?.source) {
        AppSource.GITHUB -> listOf("README", "Releases")
        AppSource.LSPOSED -> listOf(
            stringResource(Res.string.detail_tab_readme),
            stringResource(Res.string.detail_tab_versions),
            stringResource(Res.string.detail_tab_info),
        )
        else -> emptyList()
    }
    val detailPager = if (detailTabs.isEmpty()) null else key(appId, packageName, source) {
        rememberPagerState { detailTabs.size }
    }
    val detailTab = detailPager?.currentPage ?: 0
    val moduleReleases by viewModel.moduleReleases.collectAsStateWithLifecycle()
    // 浏览器插件式整页翻译：按当前页签把正文换成译文，再点一次恢复原文
    // 「已翻译」只认当前页签真实存在的译文：失败/没翻过/换页签都不算
    val hasTranslationForTab = if (detailTab == 1) {
        translation.latest.isNotBlank() || translation.logs.isNotEmpty()
    } else {
        translation.readme.isNotBlank() || translation.readmeHtml.isNotBlank()
    }
    val noTranslatableContent = stringResource(Res.string.no_translatable_content)
    val toggleTranslation: () -> Unit = {
        if (!translation.loading) if (hasTranslationForTab) {
            translation = DetailTranslationState()
        } else {
            val detail = current
            if (detail == null) {
                translation = DetailTranslationState(error = noTranslatableContent)
            } else {
                translation = DetailTranslationState(active = true, loading = true)
                val translationTab = detailTab
                val releaseSnapshot = moduleReleases.take(6)
                translationScope.launch {
                    try {
                        val result = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
                            if (translationTab == 1) {
                                val latest = if (detail.changeLog.isNotBlank())
                                    translateMarkdownInPlace(detail.changeLog) { translations.translate(it, target) } else ""
                                val logs = linkedMapOf<String, String>()
                                releaseSnapshot.forEach { release ->
                                    if (release.changeLog.isNotBlank()) logs[release.tagName.ifBlank { release.name }] =
                                        translateMarkdownInPlace(release.changeLog) { translations.translate(it, target) }
                                }
                                DetailTranslationState(active = true, latest = latest, logs = logs)
                            } else if (detail.app.source == AppSource.GITLAB && detail.introductionHtml.isNotBlank()) {
                                DetailTranslationState(active = true, readme = translateMarkdownInPlace(detail.introductionHtml) { translations.translate(it, target) })
                            } else if (detail.introductionHtml.isNotBlank() && detail.app.source in AppSource.RepositorySources) {
                                DetailTranslationState(active = true, readmeHtml = translateHtmlInPlace(detail.introductionHtml) { translations.translate(it, target) })
                            } else {
                                val raw = detail.introductionHtml.ifBlank { detail.introduction.ifBlank { detail.brief } }
                                val src = htmlToPlainText(raw)
                                DetailTranslationState(active = true, readme = if (src.isNotBlank()) translations.translate(src, target) else "")
                            }
                        }
                        translation = result
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (error: Throwable) {
                        translation = DetailTranslationState(error = error.translationMessage(Res.string.translation_failed))
                    }
                }
            }
        }
    }
    PopupTheme {
        GlassAwareDialog(
            show = translation.error.isNotBlank(),
            title = stringResource(Res.string.translation_failed),
            onDismissRequest = { translation = translation.copy(error = "") },
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ErrorDetails(raw = translation.error)
                AppTextButton(
                    text = stringResource(Res.string.confirm),
                    onClick = { translation = translation.copy(error = "") },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
    // 翻译状态同时用于图标描述和按钮下方的文字。
    val translationLabel = when {
        translation.loading -> stringResource(Res.string.translation_in_progress)
        hasTranslationForTab -> stringResource(Res.string.translated)
        translation.error.isNotBlank() -> stringResource(Res.string.translation_failed)
        else -> stringResource(Res.string.translation)
    }
    val translationButton: @Composable (Float) -> Unit = { capsuleAlpha ->
        GlassTopAppBarIconButton(
            useWallpaperCapsule = true,
            capsuleAlpha = capsuleAlpha,
            onClick = toggleTranslation,
        ) {
            val darkTheme = LocalAppDarkTheme.current
            val iconWhite = if (darkTheme) Color.White else MiuixTheme.colorScheme.onSurface
            Icon(
                imageVector = remember(darkTheme, iconWhite) { translateIconVector(iconWhite) },
                contentDescription = translationLabel,
                tint = Color.Unspecified,
                modifier = Modifier.size(18.dp),
            )
        }
    }
    val noOtherAppStoreText = stringResource(Res.string.no_other_app_store)
    val openInOtherAppStore: (String) -> Unit = { targetPackageName ->
        if (!uiPlatform.openInOtherAppStore(targetPackageName)) {
            uiPlatform.showToast(noOtherAppStoreText)
        }
    }
    val shareCopiedText = stringResource(Res.string.share_link_copied)
    val shareFailedText = stringResource(Res.string.share_failed)
    val shareApp: () -> Unit = {
        current?.app?.let { app ->
            // 仅 TapTap 需要站内 id 才能还原，其余来源只带包名与来源
            val link = MarketLink(app.packageName, app.source, app.appId.takeIf { app.source == AppSource.TAPTAP } ?: 0L)
            when (uiPlatform.shareText("$collapsedTitle\n${link.toUnifiedUri()}")) {
                ShareResult.Shared -> Unit
                ShareResult.Copied -> uiPlatform.showToast(shareCopiedText)
                ShareResult.Failed, ShareResult.Unsupported -> uiPlatform.showToast(shareFailedText)
            }
        }
    }
    val phase = when {
        current != null -> DetailPhase.Content
        state.errorMessage.isNotEmpty() -> DetailPhase.Error
        else -> DetailPhase.Loading
    }
    // 预取截图真实宽高比；只要比例，故限解码尺寸与并发
    val platformContext = LocalPlatformContext.current
    val screenshotRatios = remember(current?.app?.appId) { mutableStateMapOf<String, Float>() }
    LaunchedEffect(current?.screenshots) {
        val screenshots = current?.screenshots ?: return@LaunchedEffect
        val imageLoader = SingletonImageLoader.get(platformContext)
        val slots = Semaphore(SCREENSHOT_RATIO_CONCURRENCY)
        for (shot in screenshots) {
            if (screenshotRatios.containsKey(shot.url)) continue
            launch {
                val image = slots.withPermit {
                    withTimeoutOrNull(SCREENSHOT_RATIO_TIMEOUT_MS.milliseconds) {
                        imageLoader.execute(
                            ImageRequest.Builder(platformContext)
                                .data(shot.url)
                                .size(SCREENSHOT_RATIO_SAMPLE_PX)
                                .build()
                        ).image
                    }
                }
                screenshotRatios[shot.url] = if (image != null && image.width > 0 && image.height > 0) {
                    image.width.toFloat() / image.height
                } else {
                    screenshotAspectRatio(shot.orientation)
                }
            }
        }
    }

    var expandedScreenshot by rememberSaveable(appId) { mutableIntStateOf(-1) }
    var showVersionPicker by rememberSaveable(appId) { mutableStateOf(false) }
    val screenshotCardBounds = remember { mutableStateMapOf<String, Rect>() }
    var playingVideo by remember(appId) { mutableStateOf<AppVideo?>(null) }
    val videoCardBounds = remember { mutableStateMapOf<String, Rect>() }

    SelectionContainer(modifier = Modifier.fillMaxSize()) {
        Box(modifier = Modifier.fillMaxSize()) {
            CollapsibleMarketScaffold(
                title = collapsedTitle,
                onBack = onBack,
                actions = { capsuleAlpha ->
                    if (current != null) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FavoriteButton(current.app, capsuleAlpha)
                            TopBarActionWithStatus(translationLabel.takeIf { translation.loading || hasTranslationForTab }) {
                                translationButton(capsuleAlpha)
                            }
                            if (current.app.source in AppSource.RepositorySources) {
                                val target = current.app.openLink.ifBlank { current.homepageUrl }
                                if (target.isNotBlank()) {
                                    val openFailedText = stringResource(Res.string.open_link_failed)
                                    GlassTopAppBarIconButton(
                                        useWallpaperCapsule = true,
                                        capsuleAlpha = capsuleAlpha,
                                        onClick = {
                                            runCatching { uriHandler.openUri(target) }
                                                .onFailure { uiPlatform.showToast(openFailedText) }
                                        },
                                    ) {
                                        Icon(
                                            imageVector = AppIcons.Link,
                                            contentDescription = stringResource(Res.string.detail_open_source_link),
                                            tint = MiuixTheme.colorScheme.onSurface,
                                        )
                                    }
                                }
                            }
                        }
                    }
                },
                expandedContent = {
                    if ((current?.app?.source ?: source) in AppSource.RepositorySources) {
                        Text(
                            text = collapsedTitle,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                            style = MiuixTheme.textStyles.title1,
                            color = MiuixTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else if (current != null && actionKind != null) {
                        Box(Modifier.padding(bottom = 12.dp)) {
                            AppDetailHeading(
                                detail = current,
                                actionText = actionText,
                                actionKind = actionKind,
                                downloadStateProvider = currentDownloadState,
                                canOpenOtherAppStore = uiPlatform.packageInstallationSupported &&
                                    current.app.source != AppSource.MEIZU && current.app.source != AppSource.BOX4399,
                                canRedownload = canRedownload,
                                onShare = shareApp,
                                onOpenOtherAppStore = { openInOtherAppStore(current.app.packageName) },
                                onRedownload = { viewModel.redownload(current.app) },
                                onAction = {
                                    when (actionKind) {
                                        AppActionKind.OPEN -> viewModel.openApp(current.app)
                                        AppActionKind.INSTALL, AppActionKind.UPDATE -> viewModel.install(
                                            current.app
                                        )

                                        AppActionKind.RESERVE -> Unit
                                    }
                                },
                                onResumeDownload = {
                                    when (actionKind) {
                                        AppActionKind.OPEN -> viewModel.redownload(current.app)
                                        AppActionKind.INSTALL, AppActionKind.UPDATE -> viewModel.install(
                                            current.app
                                        )

                                        AppActionKind.RESERVE -> Unit
                                    }
                                },
                                onInstallDownloaded = viewModel::installDownloaded,
                                onCancel = viewModel::cancelDownload,
                                onPickVersion = { showVersionPicker = true },
                            )
                            val history: HistoricalVersionsViewModel = koinViewModel(key = "history:${current.app.packageName}")
                            val wdjState by history.uiState.collectAsStateWithLifecycle()
                            val indexed by history.indexed.collectAsStateWithLifecycle()
                            val googleState by viewModel.historicalVersions.collectAsStateWithLifecycle()
                            val saved by history.historySources.collectAsStateWithLifecycle()
                            val sources = listOf(AppSource.WANDOUJIA, AppSource.GOOGLE, AppSource.FDROID, AppSource.IZZYONDROID)
                            val selectedSources = sources.intersect(saved).ifEmpty {
                                when (current.app.source) {
                                    AppSource.FDROID, AppSource.IZZYONDROID, AppSource.GOOGLE -> setOf(current.app.source)
                                    else -> setOf(AppSource.WANDOUJIA, AppSource.GOOGLE)
                                }
                            }
                            val pkg = current.app.packageName
                            var retry by remember(pkg) { mutableIntStateOf(0) }
                            var wdjId by remember(pkg) { mutableStateOf<Long?>(null) }
                            var probeError by remember(pkg) { mutableStateOf("") }
                            if (showVersionPicker) selectedSources.forEach { source ->
                                key(source) {
                                    LaunchedEffect(pkg, retry) {
                                        when (source) {
                                            AppSource.GOOGLE -> viewModel.loadHistoricalVersions(pkg, force = retry > 0)
                                            AppSource.WANDOUJIA -> {
                                                wdjId = null
                                                probeError = ""
                                                val id = try {
                                                    viewModel.findWandoujiaId(current.app)
                                                } catch (e: kotlinx.coroutines.CancellationException) {
                                                    throw e
                                                } catch (e: Exception) {
                                                    probeError = e.message.orEmpty()
                                                    0L
                                                }
                                                wdjId = id
                                                if (id > 0) history.load(id, pkg, force = retry > 0)
                                            }
                                            else -> history.loadIndex(source, pkg)
                                        }
                                    }
                                }
                            }
                            val states = indexed + (AppSource.WANDOUJIA to if ((wdjId ?: 0) > 0) wdjState
                                else HistoricalVersionsUiState(loading = wdjId == null, errorMessage = probeError))
                            val entries = remember(pkg, selectedSources, states, googleState.versions) {
                                selectedSources.flatMap { source ->
                                    if (source == AppSource.GOOGLE) googleState.versions.map { it to source }
                                    else states[source]?.items.orEmpty().filter { it.packageName == pkg }.map { version ->
                                        val timestamp = version.updatedAt.takeIf { it > 0L } ?: version.createdAt
                                        val date = if (timestamp > 0L) localDateOf(timestamp).toString() else ""
                                        AppHistoricalVersion(version.versionCode, version.versionName, date) to source
                                    }
                                }.distinctBy { (entry, source) -> entry.versionCode to source }
                                    .sortedByDescending { it.first.versionCode }
                            }
                            PickVersionDialog(
                                show = showVersionPicker,
                                selected = selectedSources,
                                options = sources,
                                onSourcesChange = history::setHistorySources,
                                versions = entries,
                                loading = entries.isEmpty() && selectedSources.any {
                                    if (it == AppSource.GOOGLE) googleState.loading || googleState.packageName != pkg
                                    else states[it]?.loading != false
                                },
                                errorMessage = if (entries.isNotEmpty()) "" else selectedSources.mapNotNull {
                                    if (it == AppSource.GOOGLE) googleState.errorMessage else states[it]?.errorMessage
                                }.filter { it.isNotBlank() }.joinToString("\n"),
                                onRetry = { retry++ },
                                onSubmit = { targets, save ->
                                    targets.forEach { (entry, source) ->
                                        if (source == AppSource.GOOGLE) {
                                            val app = current.app.copy(source = source, downloadBlockReason = "")
                                            if (save) viewModel.saveVersionAs(app, entry.versionCode, entry.versionName)
                                            else viewModel.installVersion(app, entry.versionCode, entry.versionName)
                                        } else states[source]?.items?.firstOrNull {
                                            it.packageName == pkg && it.versionCode == entry.versionCode
                                        }?.let { history.submit(source, it, save) }
                                    }
                                    if (targets.isNotEmpty()) showVersionPicker = false
                                },
                                onDismiss = { showVersionPicker = false },
                            )
                        }
                    }
                },
            ) { innerPadding, backdropModifier, scrollBehavior ->
                val layoutDirection = LocalLayoutDirection.current
                val contentPadding = PaddingValues(
                    start = innerPadding.calculateStartPadding(layoutDirection),
                    end = innerPadding.calculateEndPadding(layoutDirection),
                    top = innerPadding.calculateTopPadding() + PageVerticalPadding,
                    bottom = innerPadding.calculateBottomPadding() + PageVerticalPadding,
                )
                Crossfade(
                    targetState = phase,
                    modifier = Modifier
                        .fillMaxSize()
                        .background(backgroundAwareContainerColor())
                        .then(backdropModifier),
                    label = "detail",
                ) { target ->
                    when (target) {
                        DetailPhase.Loading -> LoadingBox(Modifier.fillMaxSize())
                        DetailPhase.Error -> Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 32.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            com.app.market.ui.component.ErrorDetails(
                                raw = state.errorMessage,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }

                        DetailPhase.Content -> current?.let { detail ->
                            CompositionLocalProvider(
                                LocalTranslatedReadme provides translation.readme
                                    .takeIf { translation.active && it.isNotBlank() },
                                LocalTranslatedReadmeHtml provides translation.readmeHtml
                                    .takeIf { translation.active && it.isNotBlank() },
                                LocalTranslatedLatest provides translation.latest
                                    .takeIf { translation.active && it.isNotBlank() },
                                LocalTranslatedLogs provides if (translation.active) {
                                    translation.logs
                                } else {
                                    emptyMap()
                                },
                            ) {
                            AppDetailContent(
                                detailTabs = detailTabs,
                                detailPager = detailPager,
                                current = detail,
                                downloadStates = downloadStates,
                                contentPadding = contentPadding,
                                scrollBehavior = scrollBehavior,
                                viewModel = viewModel,
                                onOpenDetail = onOpenDetail,
                                onOpenHistory = onOpenHistory,
                                screenshotRatios = screenshotRatios,
                                hiddenScreenshot = expandedScreenshot,
                                onExpandScreenshot = { expandedScreenshot = it },
                                onScreenshotCardPositioned = { url, bounds ->
                                    if (bounds == null) screenshotCardBounds.remove(url) else screenshotCardBounds[url] = bounds
                                },
                                onPlayVideo = { playingVideo = it },
                                playingVideoUrl = playingVideo?.url,
                                onVideoCardPositioned = { url, bounds ->
                                    if (bounds == null) videoCardBounds.remove(url) else videoCardBounds[url] = bounds
                                },
                            )
                            }
                        }
                    }
                }
            }

            current?.takeIf { expandedScreenshot >= 0 && it.screenshots.isNotEmpty() }?.let { detail ->
                ScreenshotViewer(
                    screenshots = detail.screenshots,
                    screenshotRatios = screenshotRatios,
                    cardBounds = screenshotCardBounds,
                    initialPage = expandedScreenshot.coerceIn(0, detail.screenshots.lastIndex),
                    onPageChange = { expandedScreenshot = it },
                    onClosed = { expandedScreenshot = -1 },
                )
            }

            playingVideo?.let { video ->
                AppVideoViewer(
                    video = video,
                    cardBounds = videoCardBounds[video.url],
                    onClosed = { playingVideo = null },
                )
            }
        }
    }
}

private enum class DetailPhase { Loading, Error, Content }

/** 整页翻译状态：按页签分别保存译文（README / 最新版正文 / 历史版本正文）。 */
private data class DetailTranslationState(
    val active: Boolean = false,
    val loading: Boolean = false,
    val readme: String = "",
    /** 仓库 README 的原地翻译（HTML），图片/链接/排版保留。 */
    val readmeHtml: String = "",
    val latest: String = "",
    val logs: Map<String, String> = emptyMap(),
    val error: String = "",
)
/** 译文下发给正文渲染点（不改子组件签名）。 */
internal val LocalTranslatedReadme = compositionLocalOf<String?> { null }
internal val LocalTranslatedReadmeHtml = compositionLocalOf<String?> { null }
internal val LocalTranslatedLatest = compositionLocalOf<String?> { null }
internal val LocalTranslatedLogs = compositionLocalOf<Map<String, String>> { emptyMap() }

@Composable
private fun rememberDetailBlocks(
    content: String,
    markdown: Boolean,
    linkBaseUrl: String = "",
    blockKey: String = content,
): State<List<ReadmeBlock>> {
    val blocks = remember(blockKey, markdown, linkBaseUrl) { mutableStateOf(emptyList<ReadmeBlock>()) }
    LaunchedEffect(blocks, content) {
        blocks.value = if (content.isBlank()) emptyList() else withContext(Dispatchers.Default) {
            parseReadmeBlocks(if (markdown) markdownToHtml(content) else content, linkBaseUrl)
        }
    }
    return blocks
}

// NavDisplay checks consumption after the children. Leave an outward swipe on the first page to it.
private fun Modifier.detailPageGestures(
    pager: PagerState,
    fling: FlingBehavior,
    direction: LayoutDirection,
) = pointerInput(pager, fling, direction) {
    val sign = if (direction == LayoutDirection.Ltr) -1f else 1f
    coroutineScope {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            var firstDelta = 0f
            val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, overSlop ->
                if (pager.canScrollBackward || (change.position.x - down.position.x) * sign > 0f) {
                    firstDelta = overSlop * sign
                    change.consume()
                }
            } ?: return@awaitEachGesture

            val tracker = VelocityTracker()
            tracker.addPosition(down.uptimeMillis, down.position)
            tracker.addPosition(start.uptimeMillis, start.position)
            val deltas = Channel<Float>(Channel.UNLIMITED)
            var velocity = 0f
            launch {
                pager.scroll(MutatePriority.UserInput) {
                    scrollBy(firstDelta)
                    for (delta in deltas) scrollBy(delta)
                    with(fling) { performFling(velocity) }
                }
            }
            try {
                val released = horizontalDrag(start.id) { change ->
                    tracker.addPosition(change.uptimeMillis, change.position)
                    deltas.trySend(change.positionChange().x * sign)
                    change.consume()
                }
                if (released) velocity = tracker.calculateVelocity().x * sign
            } finally {
                deltas.close()
            }
        }
    }
}

@Composable
private fun AppDetailContent(
    detailTabs: List<String>,
    detailPager: PagerState?,
    current: AppDetail,
    downloadStates: State<Map<String, DownloadState>>,
    contentPadding: PaddingValues,
    scrollBehavior: ScrollBehavior,
    viewModel: AppDetailViewModel,
    onOpenDetail: (MarketAppInfo) -> Unit,
    onOpenHistory: (MarketAppInfo) -> Unit,
    screenshotRatios: Map<String, Float>,
    hiddenScreenshot: Int,
    onExpandScreenshot: (Int) -> Unit,
    onScreenshotCardPositioned: (String, Rect?) -> Unit,
    onPlayVideo: (AppVideo) -> Unit,
    playingVideoUrl: String?,
    onVideoCardPositioned: (String, Rect?) -> Unit,
) {
    val installText = installActionText()
    val reserveText = stringResource(Res.string.reserve)
    val previewTitle = stringResource(Res.string.preview)
    val appInfoTitle = stringResource(Res.string.app_info)

    // 评分/评价：取不到就传空串，空的一方在统计行里隐藏，剩下的居中
    val ratingValue = current.app.ratingScore
        .takeIf { !it.isNaN() && it > 0.0 }
        ?.let { formatRating(it) }
        ?: ""
    val commentCount = maxOf(current.commentCount, current.comments.size.toLong())
    val commentsLabel = if (commentCount > 0) {
        stringResource(
            Res.string.num_comments,
            formatCount(commentCount).ifBlank { "0" }
        )
    } else {
        ""
    }
    val commentsTitle = stringResource(Res.string.comments_and_scores)

    val ageLabel = stringResource(Res.string.age_rating)
    val countLabel = stringResource(if (current.reservationCount != null) Res.string.reservation_count else Res.string.download_count)
    val registrationLabel = stringResource(Res.string.registration_num)
    val privacyLabel = stringResource(Res.string.privacy_policy)
    val packageNameLabel = stringResource(Res.string.package_name)
    val tapToOpenText = stringResource(Res.string.tap_to_open)
    val viewMoreText = stringResource(Res.string.view_more)
    val appSizeLabel = stringResource(Res.string.app_size)
    val versionNameLabel = stringResource(Res.string.app_version_name)
    val versionCodeLabel = stringResource(Res.string.app_version_code)
    val updateTimeLabel = stringResource(Res.string.app_update_time)
    val introduction = current.introduction.ifBlank { current.brief }
    val uriHandler = LocalUriHandler.current
    var readmeDocUrl by rememberSaveable(current.app.appId) { mutableStateOf<String?>(null) }
    var readmeHistory by rememberSaveable(current.app.appId) { mutableStateOf<List<String>>(emptyList()) }
    val onReadmeBack: () -> Unit = {
        readmeDocUrl = readmeHistory.lastOrNull()
        if (readmeHistory.isNotEmpty()) readmeHistory = readmeHistory.dropLast(1)
    }
    val onOpenReadmeLink: (String) -> Unit = { link ->
        val internal = resolveReadmeInternalUrl(current.app.openLink, current.introductionHtml, link)
        if (internal != null) {
            if (readmeDocUrl != null) readmeHistory = readmeHistory + readmeDocUrl!!
            readmeDocUrl = internal
        } else {
            runCatching { uriHandler.openUri(link) }
        }
    }
    // README 里的 .md 链接：不弹窗，直接在当前页把正文换掉，返回键退回
    val readmeBackState = rememberNavigationEventState(NavigationEventInfo.None)
    NavigationBackHandler(
        state = readmeBackState,
        isBackEnabled = readmeDocUrl != null,
        onBackCompleted = { onReadmeBack() },
    )

    var showCommentsSheet by rememberSaveable(current.app.appId) { mutableStateOf(false) }
    var historyExpanded by remember(current.app.openLink.ifBlank { current.app.packageName }) { mutableStateOf(false) }
    val releaseHistory by viewModel.moduleReleases.collectAsStateWithLifecycle()
    val isRepositorySource = detailPager != null
    val github = current.app.source == AppSource.GITHUB
    val releaseUnavailable = github && current.app.isDownloadBlocked()
    val releasesLoading by viewModel.moduleReleasesLoading.collectAsStateWithLifecycle()
    val latestAssets by viewModel.moduleAssets.collectAsStateWithLifecycle()
    val older = remember(releaseHistory, latestAssets, github) {
        if (github && latestAssets.isNotEmpty()) {
            releaseHistory.filterNot { release -> release.assets.any { it.url == latestAssets.first().url } }
        } else releaseHistory.drop(1)
    }
    val toggleHistory = {
        historyExpanded = !historyExpanded
        if (github && historyExpanded) viewModel.loadModuleHistory(current.app)
    }
    // 在页签外准备两份正文，切换页签只读取已解析的块。译文、原文或链接根地址改变才重新解析。
    val readmeBlocks = if (isRepositorySource) {
        val html = LocalTranslatedReadmeHtml.current
        val markdown = LocalTranslatedReadme.current
        val content = html ?: markdown ?: current.introductionHtml
        if (content.isBlank()) null else rememberDetailBlocks(
            content = content,
            markdown = html == null && (markdown != null || current.app.source == AppSource.GITLAB),
            linkBaseUrl = remember(current.app.openLink) { readmeRawBaseUrl(current.app.openLink) },
        )
    } else null
    val latestBlocks = if (isRepositorySource) {
        // 同一版本刷新时保留正文，避免解析期间列表高度骤减导致滚动位置被重置。
        rememberDetailBlocks(
            LocalTranslatedLatest.current ?: current.changeLog,
            markdown = true,
            blockKey = "${current.app.openLink}:${current.app.versionName}",
        )
    } else null
    // 长 README 按小段交给外层 LazyColumn，避免每次切回都测量整篇正文并加载所有图片。
    val readmeSections = if (current.app.source == AppSource.GITHUB && current.introductionHtml.isNotBlank() &&
        current.screenshots.isEmpty() && current.videos.isEmpty() && readmeBlocks != null
    ) {
        val blocks = readmeBlocks.value
        remember(blocks) { blocks.chunked(6) }
    } else emptyList()
    val splitReadme = readmeDocUrl == null && readmeSections.size > 1
    val listModifier = Modifier.fillMaxSize()
        .scrollEndHaptic()
        .overScrollVertical()
        .nestedScroll(scrollBehavior.nestedScrollConnection)
    val detailItems: LazyListScope.(Int) -> Unit = { page ->
        if (!isRepositorySource) {
        item(key = "stats") {
            AppDetailStatsRow(
                rating = ratingValue,
                reviews = commentsLabel,
                downloads = (current.reservationCount ?: current.downloadCount)
                    .takeUnless { current.app.source == AppSource.SAMSUNG }
                    ?.let { formatCount(it).ifBlank { "0" } },
                downloadsLabel = countLabel,
                appSize = formatSize(current.app.apkSize).ifBlank { "--" },
                appSizeLabel = appSizeLabel,
                ageClassification = current.ageClassification,
                ageLabel = ageLabel,
                onReviewsClick = if (current.comments.isNotEmpty()) {
                    { showCommentsSheet = true }
                } else {
                    null
                },
            )
        }
        }

        val showReadmeTab = !isRepositorySource || page == 0
        if (isRepositorySource && current.app.source == AppSource.GITHUB && page == 0 &&
            current.introductionHtml.isBlank()
        ) {
            item(key = "readmeRetry") {
                RetryHintCard(
                    text = stringResource(Res.string.detail_readme_load_failed),
                    onClick = viewModel::retryLoad,
                )
            }
        }
        val openDocUrl = readmeDocUrl
        if (showReadmeTab && openDocUrl != null) {
            item(key = "readmeDoc") {
                LsposedReadmeDoc(
                    url = openDocUrl,
                    viewModel = viewModel,
                    onBack = onReadmeBack,
                    onOpenLink = onOpenReadmeLink,
                )
            }
        } else if (showReadmeTab && splitReadme) {
            itemsIndexed(readmeSections, key = { index, _ -> "readme:$index" }) { index, section ->
                val first = index == 0
                val last = index == readmeSections.lastIndex
                CardSegmentContainer(
                    isFirst = first,
                    isLast = last,
                    modifier = Modifier.padding(bottom = if (last) 20.dp else 0.dp),
                ) {
                    ModuleReadmeText(
                        blocks = section,
                        modifier = Modifier.padding(
                            start = 16.dp, end = 16.dp,
                            top = if (first) 16.dp else 4.dp,
                            bottom = if (last) 16.dp else 4.dp,
                        ),
                        onOpenLink = onOpenReadmeLink,
                    )
                }
            }
        } else if (
            showReadmeTab && (current.videos.isNotEmpty() || current.screenshots.isNotEmpty() ||
                introduction.isNotBlank() || (isRepositorySource && current.introductionHtml.isNotBlank()))
        ) {
            item(key = "preview") {
                PreviewAndIntroductionSection(
                    current = current,
                    screenshotsTitle = previewTitle,
                    showFullIntroduction = current.app.source in com.app.market.domain.model.market.AppSource.RepositorySources,
                    screenshotRatios = screenshotRatios,
                    hiddenScreenshot = hiddenScreenshot,
                    onExpandScreenshot = onExpandScreenshot,
                    onScreenshotCardPositioned = onScreenshotCardPositioned,
                    onPlayVideo = onPlayVideo,
                    playingVideoUrl = playingVideoUrl,
                    onVideoCardPositioned = onVideoCardPositioned,
                    introduction = introduction,
                    readmeBlocks = readmeBlocks?.value,
                    onOpenReadmeLink = onOpenReadmeLink,
                )
            }
        }

        if (isRepositorySource && page == 2) {
            item(key = "appinfo") {
                LsposedModuleInfo(
                    detail = current,
                    onOpenUrl = { url -> runCatching { uriHandler.openUri(url) } },
                )
            }
        } else if (!isRepositorySource) item(key = "appinfo") {
            DetailSection(
                title = appInfoTitle,
            ) {
                Card(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp),
                    cornerRadius = 16.dp,
                    insideMargin = PaddingValues(16.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        if (current.app.hasPackageName) InfoLine(packageNameLabel, current.app.packageName)
                        InfoLine(versionNameLabel, current.app.versionName)
                        InfoLine(versionCodeLabel, current.app.versionCode.toString())
                        if (current.updateTime > 0L) {
                            val date = localDateOf(current.updateTime)
                            InfoLine(
                                updateTimeLabel,
                                stringResource(
                                    Res.string.date_full,
                                    date.year,
                                    date.month.number,
                                    date.day
                                ),
                            )
                        }
                        if (current.registrationNum.isNotBlank()) {
                            InfoLine(registrationLabel, current.registrationNum)
                        }
                        if (current.privacyUrl.isNotBlank()) {
                            InfoLine(
                                label = privacyLabel,
                                value = tapToOpenText,
                                valueColor = MiuixTheme.colorScheme.primary,
                                onValueClick = { uriHandler.openUri(current.privacyUrl) },
                            )
                        }
                        if (isRepositorySource) {
                            // 模块详情不显示统计行，包大小放到应用信息最底下
                            InfoLine(appSizeLabel, formatSize(current.app.apkSize).ifBlank { "--" })
                        }
                        if (isRepositorySource) {
                            val assets by viewModel.moduleAssets.collectAsStateWithLifecycle()
                            val selectedAsset by viewModel.selectedAssetName.collectAsStateWithLifecycle()
                            if (assets.size > 1) {
                                // 一版多附件（国内版/国际版、arm64/arm 等）：点这里选要下载哪一份
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = stringResource(Res.string.detail_module_attachments),
                                        style = MiuixTheme.textStyles.body2,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                        modifier = Modifier.weight(1f),
                                    )
                                    com.app.market.ui.widget.MiuixDropdown(
                                        items = assets.map { "${it.name} · ${formatSize(it.size)}" },
                                        selectedIndex = assets.indexOfFirst { it.name == selectedAsset }
                                            .coerceAtLeast(0),
                                        onSelectedIndexChange = { index ->
                                            viewModel.selectModuleAsset(assets[index].name)
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (releaseUnavailable && page == 1) {
            item(key = "releaseRetry") {
                RetryHintCard(
                    text = "${current.app.downloadBlockReason} · ${stringResource(Res.string.retry)}",
                    onClick = viewModel::retryLoad,
                )
            }
        } else if (isRepositorySource && page == 1) {
            item(key = "lspVersions") {
                val moduleAction = current.app.actionKind()
                val moduleDownloadState = remember(current.app.packageName) {
                    derivedStateOf { downloadStates.value[current.app.packageName] }
                }
                val moduleActionText = when (moduleAction) {
                    AppActionKind.INSTALL -> installText
                    AppActionKind.UPDATE -> stringResource(Res.string.update)
                    AppActionKind.OPEN -> stringResource(Res.string.open)
                    AppActionKind.RESERVE -> reserveText
                }
                LsposedModuleVersions(
                    current = current,
                    changeLogBlocks = latestBlocks?.value.orEmpty(),
                    viewModel = viewModel,
                    showBadges = current.app.source == AppSource.GITHUB,
                    actionText = moduleActionText,
                    actionKind = moduleAction,
                    downloadStateProvider = moduleDownloadState,
                    onAction = {
                        when (moduleAction) {
                            AppActionKind.OPEN -> viewModel.openApp(current.app)
                            AppActionKind.INSTALL, AppActionKind.UPDATE -> viewModel.install(current.app)
                            AppActionKind.RESERVE -> Unit
                        }
                    },
                    onInstallDownloaded = viewModel::installDownloaded,
                    onCancel = viewModel::cancelDownload,
                )
            }
            if (historyExpanded) {
                if (github && !releasesLoading && older.isEmpty()) item(key = "historyHint") {
                    val failed = releaseHistory.isEmpty()
                    RetryHintCard(
                        text = stringResource(if (failed) Res.string.detail_history_load_failed else Res.string.detail_no_older_versions),
                        onClick = if (failed) ({ viewModel.loadModuleHistory(current.app) }) else null,
                    )
                }
                itemsIndexed(older, key = { index, release -> "history:${release.tagName.ifBlank { ":$index" }}" }) { _, release ->
                    ReleaseHistoryCard(current.app, release, viewModel, current.app.source == AppSource.GITHUB)
                }
                if (github && releasesLoading) item(key = "historyLoading") { LoadingBox() }
            }
        }

        if (current.comments.isNotEmpty()) {
            item(key = "comments") {
                val displayedComments = current.comments.take(2)
                DetailSection(
                    title = commentsTitle,
                ) {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        cornerRadius = 16.dp,
                        insideMargin = PaddingValues(16.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                            Column {
                                Text(
                                    text = formatRating(current.app.ratingScore),
                                    color = MiuixTheme.colorScheme.onSurface,
                                    style = MiuixTheme.textStyles.title1.copy(lineHeight = 40.sp),
                                )
                                Text(
                                    text = commentsLabel,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    style = MiuixTheme.textStyles.body2.copy(lineHeight = 18.sp),
                                )
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                displayedComments.forEach { comment ->
                                    CommentContent(comment)
                                }
                            }
                            if (current.comments.size > 2) {
                                Text(
                                    text = viewMoreText,
                                    color = MiuixTheme.colorScheme.primary,
                                    style = MiuixTheme.textStyles.main.copy(lineHeight = 22.sp),
                                    modifier = Modifier.clickable { showCommentsSheet = true },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (detailPager == null) {
        LazyColumn(
            modifier = listModifier,
            contentPadding = contentPadding,
            verticalArrangement = Arrangement.spacedBy(20.dp),
        ) { detailItems(0) }
    } else {
        val scope = rememberCoroutineScope()
        val direction = LocalLayoutDirection.current
        val fling = PagerDefaults.flingBehavior(
            state = detailPager,
            snapAnimationSpec = PagerNavigationSpringSpec,
        )
        val pageLists = List(detailTabs.size) { rememberLazyListState() }
        val tabsHeight = GlassSegmentedTabRowDefaults.Height
        Box(
            modifier = Modifier.fillMaxSize()
                .padding(
                    start = contentPadding.calculateStartPadding(direction),
                    end = contentPadding.calculateEndPadding(direction),
                )
                .clipToBounds()
                .detailPageGestures(detailPager, fling, direction),
        ) {
            HorizontalPager(
                state = detailPager,
                modifier = Modifier.fillMaxSize(),
                userScrollEnabled = false,
                flingBehavior = fling,
                overscrollEffect = null,
            ) { page ->
                val contiguousSections = page == 0 && splitReadme
                LazyColumn(
                    state = pageLists[page],
                    modifier = listModifier,
                    contentPadding = PaddingValues(
                        top = contentPadding.calculateTopPadding(),
                        bottom = contentPadding.calculateBottomPadding(),
                    ),
                    verticalArrangement = Arrangement.spacedBy(if (contiguousSections) 0.dp else 20.dp),
                ) {
                    item(key = "tabsSpace") {
                        Spacer(Modifier.height(tabsHeight + if (contiguousSections) PageVerticalPadding else 0.dp))
                    }
                    detailItems(page)
                    if (page == 1 && !releaseUnavailable && (github || older.isNotEmpty())) {
                        item(key = "historyToggle") {
                            AppButton(
                                text = stringResource(if (historyExpanded) Res.string.detail_collapse_versions else Res.string.detail_show_versions),
                                onClick = toggleHistory,
                                modifier = Modifier.fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                                    .offset(y = -(ButtonDefaults.MinHeight / 4))
                                    .cardGlass(50.dp),
                                glassCapsule = true,
                                cornerRadius = 50.dp,
                            )
                        }
                    }
                }
            }
            // 共用一条页签，只跟随当前列表纵向滚动，不参与横向翻页。
            // 松手时指示器会立即归位，点击翻页不能等到正文滑过半程才更新选中项。
            var pendingTab by remember(detailPager) { mutableIntStateOf(-1) }
            val selectedTab = if (pendingTab >= 0) pendingTab else detailPager.currentPage
            AppSegmentedCapsuleTabs(
                tabs = detailTabs,
                selectedIndex = selectedTab,
                onSelect = { index ->
                    if (index != selectedTab) {
                        pendingTab = index
                        scope.launch {
                            try {
                                detailPager.springAnimateToPage(index)
                            } finally {
                                if (pendingTab == index) pendingTab = -1
                            }
                        }
                    }
                },
                modifier = Modifier.padding(horizontal = 12.dp).layout { measurable, constraints ->
                    val tabs = measurable.measure(constraints)
                    layout(tabs.width, tabs.height) {
                        val list = pageLists[detailPager.settledPage]
                        if (list.firstVisibleItemIndex == 0) {
                            val y = contentPadding.calculateTopPadding().roundToPx() - list.firstVisibleItemScrollOffset
                            tabs.placeRelative(0, y)
                        }
                    }
                },
            )
        }
    }

    CommentsSheet(
        show = showCommentsSheet,
        title = commentsTitle,
        onDismissRequest = { showCommentsSheet = false },
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            item(key = "comments-summary") {
                Column {
                    Text(
                        text = formatRating(current.app.ratingScore),
                        color = MiuixTheme.colorScheme.onSurface,
                        style = MiuixTheme.textStyles.title1.copy(lineHeight = 40.sp),
                    )
                    Text(
                        text = commentsLabel,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        style = MiuixTheme.textStyles.body2.copy(lineHeight = 18.sp),
                    )
                }
            }
            itemsIndexed(
                items = current.comments,
                key = { index, comment -> "${index}_${comment.userName}" },
            ) { _, comment ->
                CommentContent(comment)
            }
        }
    }

}

@Composable
private fun AppDetailStatsRow(
    rating: String,
    reviews: String,
    downloads: String?,
    downloadsLabel: String,
    appSize: String,
    appSizeLabel: String,
    /** 空串表示没有分级信息，整格连同分隔线一起省掉。 */
    ageClassification: String,
    ageLabel: String,
    /** 无评论正文时传 null，否则点开只是空面板。 */
    onReviewsClick: (() -> Unit)?,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 评分/评价格：两者都拿不到时整格连分隔线一起省略；缺一个时另一个在格内居中
        var hasPrev = false
        if (rating.isNotBlank() || reviews.isNotBlank()) {
            DetailStat(
                value = rating,
                label = reviews,
                showStar = rating.isNotBlank(),
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (onReviewsClick != null) {
                            Modifier.clickable(
                                interactionSource = null,
                                indication = null,
                                onClick = onReviewsClick,
                            )
                        } else {
                            Modifier
                        }
                    ),
            )
            hasPrev = true
        }
        if (downloads != null) {
            if (hasPrev) DetailStatDivider()
            DetailStat(
                value = downloads,
                label = downloadsLabel,
                modifier = Modifier.weight(1f),
            )
            hasPrev = true
        }
        if (hasPrev) DetailStatDivider()
        DetailStat(
            value = appSize,
            label = appSizeLabel,
            modifier = Modifier.weight(1f),
        )
        if (ageClassification.isNotBlank()) {
            DetailStatDivider()
            DetailStat(
                value = ageClassification,
                label = ageLabel,
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun DetailStat(
    value: String,
    label: String,
    modifier: Modifier = Modifier,
    showStar: Boolean = false,
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        if (value.isNotBlank()) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = value,
                    color = MiuixTheme.colorScheme.onSurface,
                    style = MiuixTheme.textStyles.main.copy(lineHeight = 20.sp),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (showStar) {
                    Icon(
                        painter = painterResource(Res.drawable.ic_star_fill),
                        contentDescription = null,
                        tint = MiuixTheme.colorScheme.onSurface,
                        modifier = Modifier.size(16.dp)
                    )
                }
            }
        }
        if (label.isNotBlank()) {
            Text(
                text = label,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                style = MiuixTheme.textStyles.body2.copy(fontSize = 12.sp, lineHeight = 16.sp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun DetailStatDivider() {
    Box(
        modifier = Modifier
            .width(1.dp)
            .height(28.dp)
            .background(MiuixTheme.colorScheme.onSurface.copy(alpha = 0.12f)),
    )
}

@Composable
private fun PreviewAndIntroductionSection(
    current: AppDetail,
    screenshotsTitle: String,
    showFullIntroduction: Boolean = false,
    screenshotRatios: Map<String, Float>,
    hiddenScreenshot: Int,
    onExpandScreenshot: (Int) -> Unit,
    onScreenshotCardPositioned: (String, Rect?) -> Unit,
    onPlayVideo: (AppVideo) -> Unit,
    playingVideoUrl: String?,
    onVideoCardPositioned: (String, Rect?) -> Unit,
    introduction: String,
    readmeBlocks: List<ReadmeBlock>?,
    onOpenReadmeLink: (String) -> Unit = {},
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {

        if (current.videos.isNotEmpty() || current.screenshots.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SmallTitle(
                    text = screenshotsTitle,
                    textColor = backgroundAwareSectionTitleColor(),
                    insideMargin = PaddingValues(horizontal = 28.dp, vertical = 0.dp),
                )
                val readyPrefix = current.screenshots
                    .indexOfFirst { !screenshotRatios.containsKey(it.url) }
                    .let { if (it < 0) current.screenshots.size else it }
                LazyRow(
                    modifier = Modifier.height(PREVIEW_ITEM_HEIGHT),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                ) {
                    itemsIndexed(
                        current.videos,
                        key = { _, video -> video.url },
                    ) { _, video ->
                        VideoPreviewCard(
                            video = video,
                            hidden = video.url == playingVideoUrl,
                            onClick = { onPlayVideo(video) },
                            onPositioned = { bounds -> onVideoCardPositioned(video.url, bounds) },
                        )
                    }
                    itemsIndexed(
                        current.screenshots.take(readyPrefix),
                        key = { _, shot -> shot.url }) { index, shot ->
                        SaveableImageBox(
                            url = shot.expandedUrl,
                            fileName = "${current.app.packageName}_screenshot_${index + 1}",
                            onClick = { onExpandScreenshot(index) },
                        ) {
                            // 滚出视口即移除记录，收回动画据此判断目标是否在场
                            DisposableEffect(shot.url) {
                                onDispose { onScreenshotCardPositioned(shot.url, null) }
                            }
                            Screenshot(
                                screenshot = shot,
                                ratio = screenshotRatios.getValue(shot.url),
                                modifier = Modifier
                                    // positionInRoot 不受父容器裁剪影响；boundsInRoot 会把半可见卡片裁成半张
                                    .onGloballyPositioned {
                                        onScreenshotCardPositioned(shot.url, Rect(it.positionInRoot(), it.size.toSize()))
                                    }
                                    .graphicsLayer { alpha = if (index == hiddenScreenshot) 0f else 1f }
                                    .squircleClip(16.dp),
                            )
                        }
                    }
                }
            }
        }

        if (introduction.isNotBlank() || (showFullIntroduction && readmeBlocks != null)) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (current.app.source != com.app.market.domain.model.market.AppSource.GITHUB) {
                    SmallTitle(
                        text = if (current.app.source in com.app.market.domain.model.market.AppSource.RepositorySources) {
                            "\u6a21\u5757\u4ecb\u7ecd"
                        } else {
                            stringResource(Res.string.introduction)
                        },
                        textColor = backgroundAwareSectionTitleColor(),
                        insideMargin = PaddingValues(horizontal = 28.dp, vertical = 0.dp),
                    )
                }
                if (showFullIntroduction) {
                    // LSPosed 模块：README 本来就是 Markdown（仓库给的是渲染好的 HTML），
                    // 按标题/列表/代码块的结构渲染，而不是拍平成一大段纯文本。
                    // README 正文和 Releases 一样叠在液态玻璃卡片上（背景模式下由 BackgroundAwareCard 提供材质）
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp),
                        cornerRadius = 16.dp,
                        insideMargin = PaddingValues(16.dp),
                    ) {
                        if (readmeBlocks != null) {
                            ModuleReadmeText(blocks = readmeBlocks, onOpenLink = onOpenReadmeLink)
                        } else {
                            Text(
                                text = introduction,
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurface,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                } else {
                    // 普通来源的「应用介绍」：翻译开启时把文字换成译文，
                    // 卡片/字体/排版与原文完全一致（以前译文走裸 Text，白卡片和字体会变）
                    val translatedIntro = LocalTranslatedReadme.current
                    IntroductionSummary(
                        rawText = introduction,
                        overrideText = translatedIntro,
                    )
                }
            }
        }
    }
}

@Composable
private fun VideoPreviewCard(
    video: AppVideo,
    hidden: Boolean,
    onClick: () -> Unit,
    onPositioned: (Rect?) -> Unit,
    modifier: Modifier = Modifier,
) {
    DisposableEffect(video.url) {
        onDispose { onPositioned(null) }
    }
    Box(
        modifier = modifier
            .height(PREVIEW_ITEM_HEIGHT)
            .aspectRatio(screenshotAspectRatio(video.orientation))
            .onGloballyPositioned {
                onPositioned(Rect(it.positionInRoot(), it.size.toSize()))
            }
            .graphicsLayer { alpha = if (hidden) 0f else 1f }
            .squircleSurface(
                color = MiuixTheme.colorScheme.surfaceContainer,
                cornerRadius = 16.dp,
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        AppAsyncImage(
            url = video.coverUrl,
            contentDescription = video.title.takeIf { it.isNotBlank() },
            contentScale = ContentScale.Crop,
            modifier = Modifier.matchParentSize(),
        )
        Box(
            modifier = Modifier
                .size(44.dp)
                .squircleBackground(
                    color = Color.Black.copy(alpha = 0.35f),
                    cornerRadius = 22.dp,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                modifier = Modifier.padding(start = 2.dp),
                imageVector = AppIcons.Play,
                contentDescription = stringResource(Res.string.video_play),
                tint = Color.White,
            )
        }
    }
}

@Composable
private fun IntroductionSummary(
    rawText: String,
    /** 翻译后的纯文本译文：直接用它渲染（同一张卡片、同一字体），不再过 HTML 拍平 */
    overrideText: String? = null,
) {
    // 商店返回的简介是 HTML 片段，先把 <br> 之类转成换行，否则界面上会出现字面量标签
    val text = remember(rawText, overrideText) { overrideText ?: rawText.toPlainStoreText() }
    // 应用介绍默认展开，不再折叠成 3 行
    var expanded by remember(text) { mutableStateOf(true) }
    var hasVisualOverflow by remember(text) { mutableStateOf(false) }
    val showMore = !expanded && hasVisualOverflow
    val descriptionStyle = MiuixTheme.textStyles.paragraph.copy(lineHeight = 22.sp)
    Box(
        modifier = Modifier
            .padding(horizontal = 12.dp)
            .fillMaxWidth(),
    ) {
        Card(Modifier.fillMaxWidth(), insideMargin = PaddingValues(16.dp)) {
            val surface = MiuixTheme.colorScheme.surfaceContainer
            Box(Modifier.fillMaxWidth()) {
                Text(
                    text = text,
                    modifier = Modifier.fillMaxWidth(),
                    color = MiuixTheme.colorScheme.onSurface,
                    style = descriptionStyle,
                    maxLines = if (expanded) Int.MAX_VALUE else 3,
                    overflow = TextOverflow.Clip,
                    onTextLayout = { result ->
                        if (!expanded) hasVisualOverflow = result.hasVisualOverflow
                    },
                )
                if (showMore) {
                    Row(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .height(IntrinsicSize.Min)
                            .clickable { expanded = true },
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            Modifier
                                .width(58.dp)
                                .fillMaxHeight()
                                .background(
                                    Brush.horizontalGradient(
                                        0f to Color.Transparent,
                                        1f to surface,
                                    ),
                                ),
                        )
                        Text(
                            text = stringResource(Res.string.view_more),
                            modifier = Modifier.background(surface),
                            color = MiuixTheme.colorScheme.primary,
                            style = descriptionStyle,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailSection(
    title: String,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Zero vertical inside margin: the list's 20.dp item spacing and this column's 8.dp gap
        // own the vertical rhythm, matching the app-wide SectionTitle look.
        SmallTitle(
            text = title,
            textColor = backgroundAwareSectionTitleColor(),
            insideMargin = PaddingValues(horizontal = 28.dp, vertical = 0.dp),
        )
        content()
    }
}

@Composable
private fun FavoriteButton(app: MarketAppInfo, capsuleAlpha: Float) {
    val repository = koinInject<FavoritesRepository>()
    val favorites by repository.favorites.collectAsStateWithLifecycle()
    val entry = FavoriteApp(app.source, app.appId, app.packageName, app.displayName)
    val saved = favorites?.any(entry::matches) ?: return
    val scope = rememberCoroutineScope()
    val platform = koinInject<UiPlatform>()
    val saveError = stringResource(Res.string.save_error)
    GlassTopAppBarIconButton(
        useWallpaperCapsule = true,
        capsuleAlpha = capsuleAlpha,
        onClick = {
            scope.launch {
                try {
                    repository.setFavorite(entry, !saved)
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    platform.showToast(saveError)
                }
            }
        },
    ) {
        Icon(
            imageVector = if (saved) AppIcons.StarFilled else AppIcons.Star,
            contentDescription = stringResource(if (saved) Res.string.favorite_remove else Res.string.favorite_add),
            tint = if (saved) Color(0xFFFFC107) else MiuixTheme.colorScheme.onSurface,
            modifier = Modifier.size(22.dp),
        )
    }
}

@Composable
private fun AppDetailHeading(
    detail: AppDetail,
    actionText: String,
    actionKind: AppActionKind,
    downloadStateProvider: State<DownloadState?>,
    canOpenOtherAppStore: Boolean,
    canRedownload: Boolean,
    onShare: () -> Unit,
    onOpenOtherAppStore: () -> Unit,
    onAction: () -> Unit,
    onResumeDownload: () -> Unit,
    onInstallDownloaded: (String) -> Unit,
    onCancel: (String) -> Unit,
    onRedownload: () -> Unit,
    onPickVersion: () -> Unit = {},
) {
    Row(
        modifier = Modifier
            .padding(top = 12.dp)
            .padding(horizontal = 12.dp)
            .height(IntrinsicSize.Min),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SaveableImageBox(
            url = detail.app.icon,
            fileName = "${detail.app.packageName}_icon",
        ) {
            AppIcon(
                url = detail.app.icon,
                contentDescription = appDisplayName(detail.app),
                size = 96.dp,
            )
        }
        Column(
            modifier = Modifier
                .weight(1f, fill = false)
                .fillMaxHeight(),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.Start,
        ) {
            Column {
                Text(
                    text = appDisplayName(detail.app),
                    modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
                    color = MiuixTheme.colorScheme.onSurface,
                    style = MiuixTheme.textStyles.title2.copy(lineHeight = 30.sp),
                    maxLines = 1,
                )
                Text(
                    text = detail.app.publisherName.ifBlank { if (detail.app.hasPackageName) detail.app.packageName else detail.app.category },
                    modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
                    color = MiuixTheme.colorScheme.onSurfaceVariantActions,
                    style = MiuixTheme.textStyles.body2.copy(lineHeight = 18.sp),
                    maxLines = 1,
                )
            }
            Row(
                // 固定高度 + 顶对齐：点「下载」后按钮下方会多出速度行，高度变化不能顶着按钮上下跳
                modifier = Modifier.height(60.dp).padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.Top,
            ) {
                // 下载按钮不再为左侧取消 ✕ 预留位置（与更新页速度行同款：内容按自身宽度靠左/靠右排布）。
                DetailActionButton(
                    packageName = detail.app.packageName,
                    actionText = actionText,
                    actionKind = actionKind,
                    downloadStateProvider = downloadStateProvider,
                    enabled = actionKind == AppActionKind.OPEN || !detail.app.isDownloadBlocked(),
                    onAction = onAction,
                    onResumeDownload = onResumeDownload,
                    onInstallDownloaded = onInstallDownloaded,
                    onCancel = onCancel,
                    minHeight = 32.dp,
                )
                if (detail.app.hasPackageName) DetailMoreMenu(
                    canOpenOtherAppStore = canOpenOtherAppStore,
                    canRedownload = canRedownload,
                    onShare = onShare,
                    onOpenOtherAppStore = onOpenOtherAppStore,
                    onRedownload = onRedownload,
                    onPickVersion = onPickVersion,
                )
            }
        }
    }
}

/** 下载操作旁的三点菜单，使用与下载管理相同的玻璃变换锚点。 */
@Composable
private fun DetailMoreMenu(
    canOpenOtherAppStore: Boolean,
    canRedownload: Boolean,
    onShare: () -> Unit,
    onOpenOtherAppStore: () -> Unit,
    onRedownload: () -> Unit,
    onPickVersion: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    AppIconDropdownMenu(
        modifier = modifier,
        inline = true,
        iconTint = Color.Black,
        items = buildList {
            add(stringResource(Res.string.share) to onShare)
            if (canOpenOtherAppStore) {
                add(stringResource(Res.string.open_in_other_app_store) to onOpenOtherAppStore)
            }
            if (canRedownload) {
                add(stringResource(Res.string.reinstall) to onRedownload)
            }
            add(stringResource(Res.string.manual_pick_version) to onPickVersion)
        },
    )
}

/** 各来源的同一版本可分别勾选、下载或另存。 */
@Composable
private fun PickVersionDialog(
    show: Boolean,
    versions: List<Pair<AppHistoricalVersion, AppSource>>,
    selected: Set<AppSource>,
    options: List<AppSource>,
    onSourcesChange: (Set<AppSource>) -> Unit,
    loading: Boolean,
    errorMessage: String,
    onRetry: () -> Unit,
    onSubmit: (List<Pair<AppHistoricalVersion, AppSource>>, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    var filter by remember(show) { mutableStateOf("") }
    var multiSelected by remember(show, selected) { mutableStateOf<Set<Pair<Long, AppSource>>>(emptySet()) }
    var choosing by remember(show) { mutableStateOf(false) }
    var bounds by remember { mutableStateOf(Rect.Zero) }
    val anchor = rememberGlassPopupAnchor()
    val filtered = remember(filter, versions) {
        if (filter.isBlank()) versions
        else versions.filter { (it, _) ->
            it.displayVersionCode.toString().startsWith(filter) || it.versionName.contains(filter, ignoreCase = true)
        }
    }
    fun submit(save: Boolean) {
        onSubmit(versions.filter { (entry, source) -> (entry.versionCode to source) in multiSelected }, save)
    }
    val scrollBehavior = key(show) { MiuixScrollBehavior() }
    HistorySheetDialog(
        scrollBehavior = scrollBehavior,
        show = show,
        title = stringResource(Res.string.manual_pick_version),
        onDismiss = {
            multiSelected = emptySet()
            onDismiss()
        },
        sourceAction = {
            MiuixDropdownButton(
                text = when {
                    selected.size == 1 -> appSourceLabel(selected.first())
                    selected.containsAll(options) -> stringResource(Res.string.update_source_all)
                    else -> stringResource(Res.string.update_source_aggregate)
                },
                anchor = anchor,
                modifier = Modifier.onGloballyPositioned { bounds = it.boundsInWindow() },
                invertOnBackground = true,
                onClickLabel = stringResource(Res.string.history_sources),
                onClick = { choosing = true },
            )
            UpdateSourceSelectionPicker(
                show = choosing,
                options = options,
                selected = selected,
                anchorBounds = bounds,
                anchor = anchor,
                onCommit = onSourcesChange,
                onDismissRequest = { choosing = false },
            )
        },
        bottomContent = {
            var filterExpanded by remember(show) { mutableStateOf(false) }
            val focusManager = LocalFocusManager.current
            Box(Modifier.padding(horizontal = 24.dp)) {
                SearchGlassRow { surface ->
                    AppSearchField(
                        query = filter,
                        onQueryChange = { filter = it.trim() },
                        onSearch = {
                            filterExpanded = false
                            focusManager.clearFocus()
                        },
                        expanded = filterExpanded,
                        onExpandedChange = { filterExpanded = it },
                        label = stringResource(Res.string.manual_update_version_code),
                        modifier = Modifier.fillMaxWidth(),
                        glassSurface = surface,
                    )
                }
            }
        },
        bottomActions = {
            Box(Modifier.navigationBarsPadding().padding(start = 24.dp, end = 24.dp, bottom = 12.dp)) {
                DialogActions(
                    secondaryText = stringResource(Res.string.save_as),
                    onSecondary = { submit(true) },
                    primaryText = stringResource(Res.string.download),
                    onPrimary = { submit(false) },
                )
            }
        },
    ) { topPadding, bottomPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxWidth().nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = topPadding + 12.dp, bottom = bottomPadding + 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when {
                loading -> item {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        horizontalArrangement = Arrangement.Center,
                    ) {
                        InfiniteProgressIndicator(size = 18.dp)
                    }
                }
                errorMessage.isNotEmpty() -> item {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(vertical = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        com.app.market.ui.component.ErrorDetails(
                            raw = errorMessage,
                            color = MiuixTheme.colorScheme.onErrorContainer,
                        )
                        AppTextButton(
                            glassCapsule = true,
                            text = stringResource(Res.string.retry),
                            onClick = onRetry,
                            textStyle = MiuixTheme.textStyles.body2.copy(fontSize = 17.sp),
                            modifier = Modifier.padding(top = 8.dp),
                        )
                    }
                }
                filtered.isEmpty() -> item {
                    Text(
                        text = stringResource(
                            if (versions.isEmpty()) Res.string.no_historical_versions else Res.string.no_results,
                        ),
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        style = MiuixTheme.textStyles.body2,
                        modifier = Modifier.padding(vertical = 12.dp),
                    )
                }
                else -> itemsIndexed(
                    items = filtered,
                    key = { _, (entry, source) -> "${source.token}:${entry.versionCode}" },
                ) { _, (entry, source) ->
                    val id = entry.versionCode to source
                    DialogSelectionRow(
                        checked = id in multiSelected,
                        onCheckedChange = { checked ->
                            multiSelected = if (checked) multiSelected + id else multiSelected - id
                        },
                        modifier = Modifier.padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
                        checkboxAtEnd = true,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                text = entry.versionName.ifBlank { "-" },
                                style = MiuixTheme.textStyles.body2,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = "${entry.displayVersionCode} · ${entry.date}",
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                        SourceTag(text = appSourceLabel(source))
                        Spacer(Modifier.width(8.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailActionButton(
    packageName: String,
    actionText: String,
    actionKind: AppActionKind,
    downloadStateProvider: State<DownloadState?>,
    enabled: Boolean = true,
    onAction: () -> Unit,
    onResumeDownload: () -> Unit,
    onInstallDownloaded: (String) -> Unit,
    onCancel: (String) -> Unit,
    minHeight: Dp,
    modifier: Modifier = Modifier,
) {
    val downloadState = downloadStateProvider.value
    val cancelable = downloadState?.takeIf {
        actionKind != AppActionKind.RESERVE && it.phase in CancelableDownloadPhases
    }
    Row(modifier = modifier, verticalAlignment = Alignment.Top) {
        // 放在按钮状态分支外，进度刷新不重播，任务结束也能完整收起。
        AnimatedVisibility(
            visible = cancelable != null,
            enter = expandHorizontally(folmeSpring(1f, 0.3f), expandFrom = Alignment.End) +
                scaleIn(folmeSpring(0.8f, 0.3f), initialScale = 0.6f) + fadeIn(folmeSpring(1f, 0.25f)),
            exit = shrinkHorizontally(folmeSpring(1f, 0.25f), shrinkTowards = Alignment.End) +
                scaleOut(folmeSpring(1f, 0.25f), targetScale = 0.6f) + fadeOut(folmeSpring(1f, 0.2f)),
        ) {
            Box(Modifier.padding(end = 2.dp)) { TransferCancelButton(cancelable) }
        }
        // 背景模式复用应用卡片的液态胶囊；无背景模式保留详情页原有按钮样式。
        if (downloadState == null && (LocalAppBackgroundImage.current == null || actionKind == AppActionKind.RESERVE)) {
            AppButton(
                // 「安装」入口统一显示「下载」（与 AppActionButton 的文案一致）
                text = if (actionKind == AppActionKind.INSTALL) stringResource(Res.string.download) else actionText,
                onClick = onAction,
                enabled = enabled && actionKind != AppActionKind.RESERVE,
                colors = if (actionKind == AppActionKind.OPEN || actionKind == AppActionKind.RESERVE) {
                    ButtonDefaults.buttonColors()
                } else {
                    ButtonDefaults.buttonColorsPrimary()
                },
                cornerRadius = 100.dp,
                minHeight = minHeight,
                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                // 与进度按钮同宽：空闲 → 下载中 切换不跳框
                modifier = Modifier.width(ProgressButtonWidth),
            )
        } else {
            AppActionButton(
                packageName = packageName,
                actionText = actionText,
                actionKind = actionKind,
                downloadState = downloadState,
                enabled = enabled && actionKind != AppActionKind.RESERVE,
                onAction = onAction,
                onResumeDownload = onResumeDownload,
                onInstallDownloaded = onInstallDownloaded,
                onCancel = onCancel,
                minHeight = minHeight,
                insideMargin = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                showTransferCancel = false,
            )
        }
    }
}

@Composable
private fun Screenshot(
    screenshot: AppScreenshot,
    ratio: Float,
    modifier: Modifier = Modifier,
) {
    AppAsyncImage(
        url = screenshot.url,
        contentDescription = null,
        contentScale = ContentScale.Crop,
        modifier = modifier
            .height(PREVIEW_ITEM_HEIGHT)
            .aspectRatio(ratio),
    )
}

// 全屏截图查看层：变换阶段绘制独立图层，浏览阶段是纯 Pager，二者在进度端点处像素对齐无缝切换
@Composable
private fun ScreenshotViewer(
    screenshots: List<AppScreenshot>,
    screenshotRatios: Map<String, Float>,
    cardBounds: Map<String, Rect>,
    initialPage: Int,
    onPageChange: (Int) -> Unit,
    onClosed: () -> Unit,
) {
    val pagerState = rememberPagerState(initialPage = initialPage) { screenshots.size }
    val currentOnPageChange by rememberUpdatedState(onPageChange)
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.currentPage }.collect { currentOnPageChange(it) }
    }

    // 0 = 卡片位置，1 = 全屏
    val progress = remember { Animatable(0f) }
    var browsing by remember { mutableStateOf(false) }
    var closing by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        progress.animateTo(1f, tween(SCREENSHOT_VIEWER_ANIM_MS))
        browsing = true
    }
    val animationScope = rememberCoroutineScope()
    val dismiss: () -> Unit = {
        if (!closing) {
            closing = true
            browsing = false
            animationScope.launch {
                progress.animateTo(0f, tween(SCREENSHOT_VIEWER_ANIM_MS))
                onClosed()
            }
        }
    }

    val backState = rememberNavigationEventState(NavigationEventInfo.None)
    NavigationBackHandler(
        state = backState,
        isBackEnabled = !closing,
        onBackCompleted = dismiss,
    )

    // 卡片位置以根坐标系上报，需换算到查看层自身坐标系（宽屏侧栏等场景下两者原点不同）
    var viewerOrigin by remember { mutableStateOf(Offset.Zero) }
    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .onGloballyPositioned { viewerOrigin = it.positionInRoot() }
            .pointerInput(Unit) { detectTapGestures { dismiss() } },
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = progress.value }
                .background(Color.Black),
        )

        HorizontalPager(
            state = pagerState,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = if (browsing) 1f else 0f },
            userScrollEnabled = browsing,
        ) { page ->
            val shot = screenshots[page]
            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                AppAsyncImage(
                    url = shot.expandedUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    placeholderMemoryCacheUrl = shot.url,
                    modifier = Modifier.aspectRatio(
                        screenshotRatios[shot.url] ?: screenshotAspectRatio(shot.orientation)
                    ),
                )
            }
        }

        if (!browsing) {
            val shot = screenshots[pagerState.currentPage]
            val ratio = screenshotRatios[shot.url] ?: screenshotAspectRatio(shot.orientation)
            val containerWidth = constraints.maxWidth.toFloat()
            val containerHeight = constraints.maxHeight.toFloat()
            val fitWidth = minOf(containerWidth, containerHeight * ratio)
            val fitRect = Rect(
                Offset((containerWidth - fitWidth) / 2f, (containerHeight - fitWidth / ratio) / 2f),
                Size(fitWidth, fitWidth / ratio),
            )
            val cardRect = cardBounds[shot.url]?.translate(-viewerOrigin)
                ?: offscreenCardRect(screenshots, pagerState.currentPage, cardBounds, containerWidth, viewerOrigin)
                ?: fitRect
            // 圆角量化：squircleClip 每次半径变化都要重建笔刷
            val cornerDp by remember(progress) {
                derivedStateOf { (SCREENSHOT_CORNER_DP * (1f - progress.value)).roundToInt() }
            }
            AppAsyncImage(
                url = shot.expandedUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                placeholderMemoryCacheUrl = shot.url,
                modifier = Modifier
                    .animatedRect { lerp(cardRect, fitRect, progress.value) }
                    .squircleClip(cornerDp.dp),
            )
        }
    }
}

// 目标卡片已滚出视口时的收回终点：按最近已知卡片推算，飞向对应一侧屏幕外
private fun offscreenCardRect(
    screenshots: List<AppScreenshot>,
    targetIndex: Int,
    cardBounds: Map<String, Rect>,
    containerWidth: Float,
    viewerOrigin: Offset,
): Rect? {
    val known = screenshots.withIndex().mapNotNull { (index, shot) ->
        cardBounds[shot.url]?.let { index to it.translate(-viewerOrigin) }
    }
    val nearest = known.minByOrNull { abs(it.first - targetIndex) } ?: return null
    val reference = nearest.second
    val left = if (targetIndex > nearest.first) containerWidth else -reference.width
    return Rect(Offset(left, reference.top), Size(reference.width, reference.height))
}

internal fun screenshotAspectRatio(orientation: ScreenshotOrientation): Float =
    when (orientation) {
        ScreenshotOrientation.PORTRAIT -> PORTRAIT_SCREENSHOT_RATIO
        ScreenshotOrientation.LANDSCAPE -> LANDSCAPE_SCREENSHOT_RATIO
    }

@Composable
private fun CommentContent(comment: AppComment) {
    val body = remember(comment.content) {
        comment.content.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .joinToString("\n")
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CommentHeader(comment)
        Text(
            text = body,
            color = MiuixTheme.colorScheme.onSurface,
            style = MiuixTheme.textStyles.paragraph.copy(lineHeight = 22.sp),
        )
    }
}

@Composable
private fun CommentHeader(comment: AppComment) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = comment.userName,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            style = MiuixTheme.textStyles.headline1.copy(lineHeight = 22.sp),
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        if (comment.score > 0) {
            Row {
                // 无 key 的 remember 在 item 位置复用时会保留上一条评论的评分
                val filled = remember(comment.score) { comment.score.roundToInt().coerceIn(1, 5) }
                repeat(5) { index ->
                    if (index < filled) {
                        Icon(
                            painter = painterResource(
                                Res.drawable.ic_star_fill
                            ),
                            contentDescription = null,
                            tint = Color(0xFFFFC100),
                            modifier = Modifier.size(16.dp)
                        )
                    } else {
                        Icon(
                            painter = painterResource(
                                Res.drawable.ic_star
                            ),
                            contentDescription = null,
                            tint = MiuixTheme.colorScheme.onSurface.copy(0.2f),
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoLine(
    label: String,
    value: String,
    valueColor: Color = MiuixTheme.colorScheme.onSurface,
    onValueClick: (() -> Unit)? = null,
) {
    if (value.isBlank()) return
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            style = MiuixTheme.textStyles.headline1.copy(lineHeight = 22.sp),
            fontWeight = FontWeight.Medium,
            maxLines = 1,
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .then(
                    if (onValueClick != null) {
                        Modifier.clickable(
                            onClick = onValueClick,
                            indication = null,
                            interactionSource = null,
                        )
                    } else {
                        Modifier
                    },
                ),
            contentAlignment = Alignment.TopEnd,
        ) {
            Text(
                text = value,
                modifier = Modifier.basicMarquee(iterations = Int.MAX_VALUE),
                color = valueColor,
                style = MiuixTheme.textStyles.body2.copy(lineHeight = 18.sp),
                textAlign = TextAlign.End,
                maxLines = 1,
            )
        }
    }
}

private fun formatRating(score: Double): String =
    ((score * 10).roundToInt() / 10.0).toString()
/**
 * LSPosed 模块详情头部：应用名 / 包名 / 已安装版本 / 需要更新（对齐 LSPosed Manager 的仓库页）。
 */
@Composable
private fun LsposedModuleHeader(current: AppDetail) {
    val app = current.app
    val installed = app.installedVersionCode > 0L
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        cornerRadius = 18.dp,
        insideMargin = PaddingValues(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = appDisplayName(app),
                style = MiuixTheme.textStyles.title2,
                fontWeight = FontWeight.SemiBold,
                color = MiuixTheme.colorScheme.onSurface,
            )
            Text(
                text = stringResource(Res.string.detail_package_name_label, app.packageName),
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (installed) {
                    LsposedChip(
                        text = stringResource(
                            Res.string.detail_installed_label,
                            app.installedVersionName.ifBlank { app.installedVersionCode.toString() },
                        ),
                        highlight = false,
                    )
                }
                if (installed && app.installedVersionCode < app.versionCode) {
                    LsposedChip(text = stringResource(Res.string.update_required), highlight = true)
                }
            }
        }
    }
}

@Composable
private fun LsposedChip(text: String, highlight: Boolean) {
    val shape = RoundedCornerShape(10.dp)
    val backgroundMode = LocalAppBackgroundImage.current != null
    Text(
        text = text,
        style = MiuixTheme.textStyles.footnote1,
        color = if (highlight) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface,
        modifier = Modifier
            .then(
                if (backgroundMode) {
                    Modifier.backgroundCapsuleMaterial()
                } else {
                    Modifier.clip(shape)
                }
            )
            .then(
                if (highlight && !backgroundMode) {
                    Modifier.border(1.dp, MiuixTheme.colorScheme.primary, shape)
                } else if (!backgroundMode) {
                    Modifier.background(MiuixTheme.colorScheme.surfaceContainerHigh)
                } else {
                    Modifier
                },
            )
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

private fun String.isMarkdownDoc(): Boolean {
    val clean = substringBefore('#').lowercase()
    return clean.endsWith(".md") || clean.endsWith(".markdown")
}

private fun escapeHtmlText(text: String): String = text
    .replace("&", "&amp;")
    .replace("<", "&lt;")
    .replace(">", "&gt;")

/** 极简 markdown → HTML：只覆盖 README 常见语法，输出交给 ModuleReadmeText 渲染。 */
internal fun markdownToHtml(markdown: String, depth: Int = 0): String {
    if (depth >= 16) return escapeHtmlText(markdown)
    val out = StringBuilder()
    val definitions = Regex("(?m)^\\s*\\[([^]\\n]+)]\\s*:\\s*<?([^\\s>]+)>?[^\\n]*$")
    val refs = definitions.findAll(markdown).associate { it.groupValues[1].trim().lowercase() to it.groupValues[2] }
    var source = definitions.replace(markdown, "")
    source = Regex("!\\[([^]\\n]*)]\\[([^]\\n]*)]\\[([^]\\n]*)]").replace(source) { m ->
        val image = refs[m.groupValues[2].ifBlank { m.groupValues[1] }.lowercase()]
        val target = refs[m.groupValues[3].ifBlank { m.groupValues[1] }.lowercase()]
        if (image != null && target != null) "<a href=\"$target\"><img src=\"$image\" alt=\"${m.groupValues[1]}\"></a>" else m.value
    }
    source = Regex("!\\[([^]\\n]*)]\\[([^]\\n]*)]").replace(source) { match ->
        val alt = match.groupValues[1]
        val image = refs[match.groupValues[2].ifBlank { alt }.trim().lowercase()]
        if (image != null) "<img src=\"$image\" alt=\"${escapeHtmlText(alt).replace("\"", "&quot;")}\">" else match.value
    }
    source = Regex("(?<!!)\\[([^]\\n]+)]\\[([^]\\n]*)]").replace(source) { m ->
        val target = refs[m.groupValues[2].ifBlank { m.groupValues[1] }.lowercase()]
        if (target != null) "[${m.groupValues[1]}]($target)" else m.value
    }
    var inCode = false
    var list = ""
    fun closeList() {
        if (list.isNotEmpty()) out.append("</$list>")
        list = ""
    }
    var inTable = false
    val lines = source.replace("\r\n", "\n").lines()
    var next = 0
    while (next < lines.size) {
        val lineIndex = next++
        val raw = lines[lineIndex]
        val line = raw.trimEnd()
        val trimmed = line.trim()
        val separator = Regex("^\\|?\\s*:?-{3,}:?\\s*(\\|\\s*:?-{3,}:?\\s*)+\\|?$")
        val isTableRow = trimmed.startsWith("|") && trimmed.endsWith("|")
        if (!inCode && isTableRow && (inTable || (lineIndex + 1 < lines.size && separator.matches(lines[lineIndex + 1].trim())))) {
            if (separator.matches(trimmed)) continue
            val header = !inTable
            if (header) { closeList(); out.append("<table>"); inTable = true }
            val tag = if (header) "th" else "td"
            out.append("<tr>")
            trimmed.removePrefix("|").removeSuffix("|").split('|').forEach { cell ->
                out.append("<$tag>").append(inlineMarkdown(cell.trim())).append("</$tag>")
            }
            out.append("</tr>")
            continue
        }
        if (inTable) { out.append("</table>"); inTable = false }
        if (trimmed.startsWith("```")) {
            out.append(if (inCode) "</pre>" else "<pre>")
            inCode = !inCode
            continue
        }
        if (inCode) {
            out.append(escapeHtmlText(line)).append('\n')
            continue
        }
        if (trimmed.isEmpty()) {
            closeList()
            continue
        }
        val heading = Regex("^(#{1,6})\\s+(.*)$").find(trimmed)
        val bullet = Regex("""^(?:[-*+]|(\d+)[.)])\s+(.*)$""").find(trimmed)
        when {
            heading != null -> {
                closeList()
                val level = heading.groupValues[1].length
                out.append("<h").append(level).append('>')
                    .append(inlineMarkdown(heading.groupValues[2]))
                    .append("</h").append(level).append('>')
            }

            bullet != null -> {
                val number = bullet.groupValues[1]
                val type = if (number.isEmpty()) "ul" else "ol"
                if (type != list) {
                    closeList()
                    list = type
                    out.append(if (type == "ol") "<ol start=\"$number\">" else "<ul>")
                }
                out.append("<li>").append(inlineMarkdown(bullet.groupValues[2])).append("</li>")
            }

            trimmed.startsWith(">") -> {
                closeList()
                val quote = mutableListOf(trimmed.drop(1).trimStart())
                while (next < lines.size && lines[next].trimStart().startsWith('>')) {
                    quote += lines[next++].trimStart().drop(1).trimStart()
                }
                val alert = Regex("""\[!(NOTE|TIP|IMPORTANT|WARNING|CAUTION)]""").matchEntire(quote.first())
                if (alert != null) {
                    quote.removeAt(0)
                    out.append("<blockquote class=\"markdown-alert-${alert.groupValues[1].lowercase()}\">")
                } else out.append("<blockquote>")
                out.append(markdownToHtml(quote.joinToString("\n"), depth + 1)).append("</blockquote>")
            }

            trimmed.all { it == '-' || it == '*' || it == '_' } && trimmed.length >= 3 -> {
                closeList()
                out.append("<hr/>")
            }

            Regex("""(?i)</?(?:p|div|center|h[1-6])(?:\s[^>]*)?>""").matches(trimmed) -> {
                closeList()
                // 单独占一行的 HTML 容器保留到闭合处，让内部图片继承对齐方式。
                out.append(trimmed)
            }

            else -> {
                closeList()
                out.append("<p>").append(inlineMarkdown(trimmed)).append("</p>")
            }
        }
    }
    if (inTable) out.append("</table>")
    closeList()
    if (inCode) out.append("</pre>")
    return out.toString()
}

/** 行内语法：图片 / 链接 / 粗体 / 斜体 / 行内代码。 */
private fun inlineMarkdown(text: String): String {
    var s = Regex("""!\[([^]]*)]\(<([^>]+)>\)""").replace(text) {
        val url = it.groupValues[2].replace(" ", "%20").replace("(", "%28").replace(")", "%29")
        "![${it.groupValues[1]}]($url)"
    }
    s = Regex("!\\[([^\\]]*)]\\(([^)\\s]+)[^)]*\\)").replace(s) { m ->
        val alt = m.groupValues[1]
        val url = m.groupValues[2]
        "<img src=\"" + url + "\" alt=\"" + alt + "\">"
    }
    s = Regex("\\[([^\\]]+)]\\(([^)\\s]+)[^)]*\\)").replace(s) { m ->
        val label = m.groupValues[1]
        val url = m.groupValues[2]
        "<a href=\"" + url + "\">" + label + "</a>"
    }
    s = Regex("\\*\\*([^*]+)\\*\\*").replace(s) { "<strong>" + it.groupValues[1] + "</strong>" }
    s = Regex("(?<!\\*)\\*([^*\\n]+)\\*(?!\\*)").replace(s) { "<em>" + it.groupValues[1] + "</em>" }
    s = Regex("`([^`]+)`").replace(s) { "<code>" + it.groupValues[1] + "</code>" }
    return s
}

/**
 * README 里的链接 → 可在应用内渲染的 raw 文本地址。
 * 相对路径按当前仓库 main 分支补全；github.com/.../blob/... 转 raw.githubusercontent.com；
 * 其它外部链接返回 null（交给系统浏览器）。
 */
private fun resolveReadmeInternalUrl(pageUrl: String, readmeHtml: String, link: String): String? {
    if (link.isBlank()) return null
    val isDoc = Regex("\\.(md|markdown|txt)(#.*)?$", RegexOption.IGNORE_CASE).containsMatchIn(link)
    if (link.startsWith("http://", true) || link.startsWith("https://", true)) {
        if (!isDoc) return null
        if (link.contains("github.com/") && link.contains("/blob/")) {
            return link.replace("https://github.com/", "https://raw.githubusercontent.com/")
                .replace("/blob/", "/")
        }
        return link
    }
    if (!isDoc) return null
    // 相对路径：按仓库 raw 根 + README 所在目录补全
    val base = readmeRawBaseUrl(pageUrl).ifBlank { return null }
    val docDir = Regex("(?is)data-path=\"([^\"]+)\"").find(readmeHtml)
        ?.groupValues?.get(1)
        ?.substringBeforeLast('/', "")
        .orEmpty()
    val dir = if (docDir.isBlank()) "" else "$docDir/"
    val relative = link.removePrefix("./").removePrefix("/")
    return base + dir + relative
}

/** github.com/owner/repo → raw.githubusercontent.com/owner/repo/main/ */
private fun readmeRawBaseUrl(openLink: String): String {
    val repo = openLink.trimEnd('/').removeSuffix(".git")
    if (repo.isBlank()) return ""
    if (repo.startsWith("https://gitlab.com/")) return "$repo/-/raw/HEAD/"
    if (repo.contains("github.com/")) {
        return repo.replace("https://github.com/", "https://raw.githubusercontent.com/") + "/main/"
    }
    return ""
}

/** 详情页的轻量提示卡：加载失败时给一条可点的重试入口。 */
@Composable
private fun RetryHintCard(text: String, onClick: (() -> Unit)?) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .then(if (onClick != null) Modifier.clickable { onClick() } else Modifier),
        cornerRadius = 14.dp,
        insideMargin = PaddingValues(16.dp),
    ) {
        Text(
            text = text,
            style = MiuixTheme.textStyles.body2,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
    }
}

/** Latest（绿框）/ Pre-release（黄框）。 */
@Composable
private fun ReleaseBadge(text: String, prerelease: Boolean) {
    val color = if (prerelease) {
        androidx.compose.ui.graphics.Color(0xFFB56C00)
    } else {
        MiuixTheme.colorScheme.primary
    }
    val shape = RoundedCornerShape(100.dp)
    Text(
        text = text,
        style = MiuixTheme.textStyles.footnote1,
        color = color,
        modifier = Modifier
            .clip(shape)
            .border(1.dp, color, shape)
            .padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

private fun isPrereleaseTag(tag: String): Boolean {
    val t = tag.lowercase()
    return listOf("beta", "alpha", "rc", "nightly", "preview", "dev").any { t.contains(it) }
}

/** 版本页签：对齐 LSPosed Manager 的发布卡（版本号 / 日期 / What's Changed / 附件 / 下载按钮）。 */
@Composable
private fun LsposedModuleVersions(
    current: AppDetail,
    changeLogBlocks: List<ReadmeBlock>,
    viewModel: AppDetailViewModel,
    showBadges: Boolean = false,
    actionText: String,
    actionKind: AppActionKind,
    downloadStateProvider: State<DownloadState?>,
    onAction: () -> Unit,
    onInstallDownloaded: (String) -> Unit,
    onCancel: (String) -> Unit,
) {
    val app = current.app
    val assets by viewModel.moduleAssets.collectAsStateWithLifecycle()
    val selectedAsset by viewModel.selectedAssetName.collectAsStateWithLifecycle()
    val assetName = selectedAsset ?: assets.firstOrNull()?.name ?: if (app.source == AppSource.GITHUB || app.source == AppSource.GITLAB) "--" else (app.packageName + ".apk")
    val assetSize = assets.firstOrNull { it.name == assetName }?.size ?: app.apkSize
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp),
        cornerRadius = 16.dp,
        insideMargin = PaddingValues(16.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "v" + app.versionName.ifBlank { "--" }.removePrefix("v"),
                    style = MiuixTheme.textStyles.title3,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurface,
                )
                if (showBadges) {
                    Spacer(Modifier.width(8.dp))
                    ReleaseBadge(text = "Latest", prerelease = false)
                } else if (showBadges) {
                    Spacer(Modifier.width(8.dp))
                }
                Spacer(Modifier.weight(1f))
                if (current.updateTime > 0L) {
                    val date = localDateOf(current.updateTime)
                    Text(
                        text = stringResource(
                            Res.string.date_full,
                            date.year,
                            date.month.number,
                            date.day,
                        ),
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
            }
            Text(
                text = app.versionCode.toString() + "-" + app.versionName,
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
            if (changeLogBlocks.isNotEmpty()) {
                Text(
                    text = "What's Changed",
                    style = MiuixTheme.textStyles.title3,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(top = 6.dp),
                )
                ModuleReadmeText(blocks = changeLogBlocks)
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 6.dp)
                    .height(1.dp)
                    .background(MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.2f)),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = assetName,
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurface,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = formatSize(assetSize).ifBlank { "--" },
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    )
                }
                Spacer(Modifier.width(8.dp))
                DetailActionButton(
                    packageName = app.packageName,
                    actionText = actionText,
                    actionKind = actionKind,
                    downloadStateProvider = downloadStateProvider,
                    enabled = actionKind == AppActionKind.OPEN || !app.isDownloadBlocked(),
                    onAction = onAction,
                    onResumeDownload = onAction,
                    onInstallDownloaded = onInstallDownloaded,
                    onCancel = onCancel,
                    minHeight = 32.dp,
                )
            }
            if (assets.size > 1) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(Res.string.detail_attachments),
                        style = MiuixTheme.textStyles.body2,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.weight(1f),
                    )
                    com.app.market.ui.widget.MiuixDropdown(
                        items = assets.map { it.name + " · " + formatSize(it.size) },
                        selectedIndex = assets.indexOfFirst { it.name == assetName }.coerceAtLeast(0),
                        onSelectedIndexChange = { index -> viewModel.selectModuleAsset(assets[index].name) },
                    )
                }
            }
        }
    }
}

/** 历史版本：默认折叠，点「显示历史版本」展开成紧凑卡片。 */
@Composable
private fun ReleaseHistoryCard(
    app: MarketAppInfo,
    release: com.app.market.domain.model.market.ModuleRelease,
    viewModel: AppDetailViewModel,
    showBadges: Boolean,
) {
                Card(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp),
                    cornerRadius = 16.dp,
                    insideMargin = PaddingValues(16.dp),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "v" + release.name.ifBlank { release.tagName }.removePrefix("v"),
                                    style = MiuixTheme.textStyles.title3,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MiuixTheme.colorScheme.onSurface,
                                )
                                if (showBadges) {
                                    ReleaseBadge(
                                        text = if (isPrereleaseTag(release.tagName.ifBlank { release.name })) {
                                            "Pre-release"
                                        } else {
                                            "Latest"
                                        },
                                        prerelease = isPrereleaseTag(release.tagName.ifBlank { release.name }),
                                    )
                                }
                            }
                            if (release.publishedAt > 0L) {
                                val date = localDateOf(release.publishedAt)
                                Column(horizontalAlignment = Alignment.End) {
                                    listOf("${date.year}", "${date.month.number}", "${date.day}").forEach { part ->
                                        Text(
                                            text = part,
                                            style = MiuixTheme.textStyles.footnote1,
                                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                            maxLines = 1,
                                            softWrap = false,
                                        )
                                    }
                                }
                            }
                        }
                        val releaseLog = LocalTranslatedLogs.current[release.tagName.ifBlank { release.name }]
                            ?: release.changeLog
                        if (releaseLog.isNotBlank()) {
                            val blocks by rememberDetailBlocks(releaseLog, markdown = true)
                            ModuleReadmeText(blocks = blocks)
                        }
                        if (release.assets.isNotEmpty()) {
                            // 与最新版卡片同款分割线：正文与附件行之间隔开
                            Box(
                                Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 6.dp)
                                    .height(1.dp)
                                    .background(MiuixTheme.colorScheme.onSurfaceVariantSummary.copy(alpha = 0.2f)),
                            )
                        }
                        release.assets.forEach { asset ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = asset.name,
                                        style = MiuixTheme.textStyles.body2,
                                        color = MiuixTheme.colorScheme.onSurface,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = formatSize(asset.size).ifBlank { "--" },
                                        style = MiuixTheme.textStyles.footnote1,
                                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                    )
                                }
                                Spacer(Modifier.width(8.dp))
                                AppButton(
                                    text = stringResource(Res.string.download),
                                    onClick = {
                                        viewModel.downloadReleaseAsset(
                                            app = app,
                                            versionName = release.name.ifBlank { release.tagName },
                                            versionCode = release.versionCode,
                                            asset = asset,
                                        )
                                    },
                                    colors = ButtonDefaults.buttonColorsPrimary(),
                                    cornerRadius = 100.dp,
                                    minHeight = 32.dp,
                                    insideMargin = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                                    modifier = Modifier.width(ProgressButtonWidth),
                                )
                            }
                        }
                    }
                }
}

/** 信息页签：对齐 LSPosed Manager（主页链接 + 协作者）。 */
@Composable
private fun LsposedModuleInfo(
    detail: AppDetail,
    onOpenUrl: (String) -> Unit,
) {
    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        LsposedModuleHeader(detail)
        if (detail.homepageUrl.isNotBlank()) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                cornerRadius = 16.dp,
                insideMargin = PaddingValues(16.dp),
                onClick = { onOpenUrl(detail.homepageUrl) },
                showIndication = true,
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Text(
                        text = stringResource(Res.string.detail_homepage),
                        style = MiuixTheme.textStyles.title3,
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = detail.homepageUrl,
                        style = MiuixTheme.textStyles.footnote1,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        if (detail.collaborators.isNotEmpty()) {
            Text(
                text = stringResource(Res.string.detail_collaborators),
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                modifier = Modifier.padding(horizontal = 28.dp),
            )
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                cornerRadius = 16.dp,
                insideMargin = PaddingValues(16.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    detail.collaborators.forEach { person ->
                        Column {
                            Text(
                                text = person.name.ifBlank { person.login },
                                style = MiuixTheme.textStyles.title3,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                            if (person.login.isNotBlank()) {
                                Text(
                                    text = person.login,
                                    style = MiuixTheme.textStyles.footnote1,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

/** README 里 .md 链接的应用内查看器：直接替换当前页面内容，返回键/返回箭头退回 README。 */
@Composable
private fun LsposedReadmeDoc(
    url: String,
    viewModel: AppDetailViewModel,
    onBack: () -> Unit,
    onOpenLink: (String) -> Unit = {},
) {
    var text by remember(url) { mutableStateOf<String?>(null) }
    var failed by remember(url) { mutableStateOf(false) }
    LaunchedEffect(url) {
        text = viewModel.cachedDocText(url)
        val loaded = viewModel.loadDocText(url)
        if (loaded == null) failed = true else if (loaded != text) text = loaded
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .clip(RoundedCornerShape(100.dp))
                .clickable { onBack() }
                .padding(vertical = 4.dp, horizontal = 4.dp),
        ) {
            Icon(
                imageVector = AppIcons.Back,
                contentDescription = null,
                tint = MiuixTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp),
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = stringResource(Res.string.detail_back_to_source, url.substringAfterLast('/')),
                style = MiuixTheme.textStyles.footnote1,
                color = MiuixTheme.colorScheme.primary,
            )
        }
        val loaded = text
        if (loaded == null || !url.isMarkdownDoc()) {
            Text(
                text = loaded ?: stringResource(
                    if (failed) Res.string.detail_document_load_failed else Res.string.detail_loading_dots
                ),
                style = MiuixTheme.textStyles.body2.copy(
                    fontFamily = FontFamily.Monospace,
                    lineHeight = 20.sp,
                ),
                color = MiuixTheme.colorScheme.onSurface,
            )
        } else {
            // .md 原文转成 HTML 再交给 README 渲染器（和 GitHub 网页一样的排版）
            val blocks by rememberDetailBlocks(loaded, markdown = true, linkBaseUrl = url.substringBeforeLast('/') + "/")
            ModuleReadmeText(blocks = blocks, onOpenLink = onOpenLink)
        }
    }
}