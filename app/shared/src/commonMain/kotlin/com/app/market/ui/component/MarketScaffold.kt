package com.app.market.ui.component

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastFirst
import androidx.compose.ui.util.fastRoundToInt
import com.app.market.resources.Res
import com.app.market.resources.back
import com.app.market.ui.component.blur.BackgroundGlassProvider
import com.app.market.ui.component.blur.progressiveBottomBarBlur
import com.app.market.ui.component.blur.rememberBlurEnabled
import com.app.market.ui.component.liquid.rememberCombinedBackdrop
import com.app.market.ui.util.rememberIsWideScreen
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.anim.folmeSpring
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.MiuixScrollBehavior
import top.yukonga.miuix.kmp.basic.Scaffold
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.TopAppBarDefaults
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.ui.graphics.RectangleShape
import com.app.market.ui.theme.isGlassMode
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.ProgressiveBlur
import top.yukonga.miuix.kmp.blur.progressiveTextureBlur
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassTopAppBar
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.app.market.ui.component.AppIcons

private val LocalTopBarCapsuleBackdrop = compositionLocalOf<Backdrop?> { null }

@Composable
private fun WallpaperTopBarCapsule(
    backdrop: Backdrop?,
    capsuleAlpha: Float = 1f,
    content: @Composable () -> Unit,
) {
    if (backdrop == null) {
        content()
    } else {
        Box {
            Box(
                Modifier.matchParentSize()
                    .graphicsLayer { alpha = capsuleAlpha }
                    .imageBackgroundCapsule(
                        backdrop = backdrop,
                        cornerRadius = GlassTopAppBarDefaults.ButtonSize / 2,
                        showShadow = false,
                    ),
            )
            content()
        }
    }
}

@Composable
internal fun MarketGlassTopAppBar(
    title: String,
    scrollBehavior: ScrollBehavior?,
    isContentScrolled: Boolean,
    backdrop: Backdrop?,
    wallpaperBackdrop: Backdrop?,
    blurEnabled: Boolean,
    glassMode: Boolean,
    surfaceColor: Color,
    modifier: Modifier = Modifier,
    expandable: Boolean = true,
    largeTitle: String = title,
    defaultWindowInsetsPadding: Boolean = true,
    titleAlpha: () -> Float = { 1f },
    backgroundAlpha: (() -> Float)? = null,
    wrapWallpaperControls: Boolean = false,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    bottomContent: @Composable () -> Unit = {},
) {
    val resolvedBackgroundAlpha = backgroundAlpha ?: { 1f }
    val wallpaperBlurAlpha = remember(scrollBehavior, isContentScrolled) {
        { scrollBehavior?.state?.collapsedFraction?.coerceIn(0f, 1f) ?: if (isContentScrolled) 1f else 0f }
    }
    val bandColor = if (glassMode) Color.Transparent else surfaceColor
    val bandBrush = remember(bandColor) { GlassTopAppBarDefaults.bandBrush(bandColor) }
    val wrapWallPaperControls = wrapWallpaperControls && glassMode && wallpaperBackdrop != null && backdrop != null
    val resolvedNavigationIcon: @Composable () -> Unit = {
        if (wrapWallPaperControls) {
            WallpaperTopBarCapsule(backdrop = backdrop, content = navigationIcon)
        } else {
            navigationIcon()
        }
    }
    val resolvedActions: @Composable RowScope.() -> Unit = {
        if (wrapWallPaperControls) {
            WallpaperTopBarCapsule(backdrop) {
                Row { actions() }
            }
        } else {
            actions()
        }
    }

    Box(modifier) {
        if (glassMode && blurEnabled && wallpaperBackdrop != null && backdrop != null) {
            Box(
                Modifier.matchParentSize()
                    .graphicsLayer { alpha = wallpaperBlurAlpha().coerceIn(0f, 1f) }
                    .progressiveTextureBlur(
                        backdrop = backdrop,
                        shape = RectangleShape,
                        gradient = ProgressiveBlur.Top.copy(curve = 0.6f),
                        blurRadius = GlassTopAppBarDefaults.ProgressiveBlurRadius.value,
                    ),
            )
        }
        CompositionLocalProvider(
            LocalTopBarCapsuleBackdrop provides if (glassMode && wallpaperBackdrop != null) backdrop else null,
        ) {
            GlassTopAppBar(
                title = title,
                expandable = expandable,
                largeTitle = largeTitle,
                scrollBehavior = scrollBehavior,
                isContentScrolled = isContentScrolled,
                backdrop = if (glassMode) null else backdrop,
                progressiveBlur = blurEnabled && !glassMode,
                bandBrush = bandBrush,
                defaultWindowInsetsPadding = defaultWindowInsetsPadding,
                titleAlpha = titleAlpha,
                backgroundAlpha = resolvedBackgroundAlpha,
                navigationIcon = resolvedNavigationIcon,
                actions = resolvedActions,
                bottomContent = bottomContent,
            )
        }
    }
}

@Composable
fun AdaptiveTopAppBar(
    title: String,
    scrollBehavior: ScrollBehavior,
    color: Color = MiuixTheme.colorScheme.surface,
    navigationIcon: @Composable () -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    bottomContent: @Composable () -> Unit = {},
    backdrop: Backdrop? = null,
    wallpaperBackdrop: Backdrop? = null,
    blurEnabled: Boolean = false,
    glassMode: Boolean = false,
) {
    val isContentScrolled by remember(scrollBehavior) {
        derivedStateOf {
            scrollBehavior.state.contentOffset < -1f || scrollBehavior.state.overscrollOffset < -1f
        }
    }
    MarketGlassTopAppBar(
        title = title,
        scrollBehavior = scrollBehavior,
        isContentScrolled = isContentScrolled,
        backdrop = backdrop,
        wallpaperBackdrop = wallpaperBackdrop,
        blurEnabled = blurEnabled,
        glassMode = glassMode,
        surfaceColor = color,
        expandable = !rememberIsWideScreen(),
        wrapWallpaperControls = true,
        navigationIcon = navigationIcon,
        actions = actions,
        bottomContent = bottomContent,
    )
}

/**
 * MIUIX glass top bar whose expanded title area accepts arbitrary content.
 * The top toolbar and its material are still rendered by Miuix [GlassTopAppBar].
 */
@Composable
fun CollapsibleContentTopAppBar(
    title: String,
    scrollBehavior: ScrollBehavior,
    modifier: Modifier = Modifier,
    color: Color = MiuixTheme.colorScheme.surface,
    navigationIcon: @Composable (capsuleAlpha: Float) -> Unit = {},
    actions: @Composable RowScope.() -> Unit = {},
    alwaysShowActions: Boolean = false,
    expandedContentBehindToolbar: Boolean = false,
    applyWindowInsets: Boolean = true,
    backdrop: Backdrop? = null,
    wallpaperBackdrop: Backdrop? = null,
    blurEnabled: Boolean = false,
    glassMode: Boolean = false,
    expandedContent: @Composable () -> Unit,
) {
    val density = LocalDensity.current
    val toolbarHeightPx = with(density) { TopAppBarDefaults.CollapsedHeight.roundToPx() }
    val systemTopInsetPx = WindowInsets.systemBars.getTop(density)
    val topInsetPx = if (expandedContentBehindToolbar && applyWindowInsets) systemTopInsetPx else 0
    val collapsedHeightPx = toolbarHeightPx + topInsetPx
    val heightOffset = remember(scrollBehavior) { { scrollBehavior.state.heightOffset } }
    val collapsedFraction = remember(scrollBehavior) { { scrollBehavior.state.collapsedFraction } }
    val expandedAlpha = remember(scrollBehavior) {
        { 1f - (collapsedFraction() * 3f).coerceIn(0f, 1f) }
    }
    val compactContentVisible by remember(scrollBehavior) {
        derivedStateOf { scrollBehavior.state.collapsedFraction * 3f >= 1f }
    }
    val compactTitleAlpha = remember { Animatable(if (compactContentVisible) 1f else 0f) }

    LaunchedEffect(compactContentVisible) {
        val animation = if (compactContentVisible) {
            folmeSpring<Float>(damping = 1f, response = 0.3f)
        } else {
            folmeSpring<Float>(damping = 1f, response = 0.15f)
        }
        compactTitleAlpha.animateTo(if (compactContentVisible) 1f else 0f, animation)
    }

    Layout(
        content = {
            Box(
                Modifier
                    .layoutId("expandedContent")
                    .then(
                        if (expandedContentBehindToolbar) {
                            Modifier
                        } else {
                            Modifier.padding(
                                top = with(density) {
                                    (toolbarHeightPx + if (applyWindowInsets) systemTopInsetPx else 0).toDp()
                                },
                            )
                        },
                    )
                    .graphicsLayer { alpha = expandedAlpha() },
            ) {
                Box(
                    modifier = Modifier
                        .offset { IntOffset(0, heightOffset().fastRoundToInt()) }
                        .onSizeChanged { size ->
                            val expansionHeight = if (expandedContentBehindToolbar) {
                                (size.height - collapsedHeightPx).coerceAtLeast(0)
                            } else {
                                size.height
                            }
                            val limit = -expansionHeight.toFloat()
                            if (scrollBehavior.state.heightOffsetLimit != limit) {
                                scrollBehavior.state.heightOffsetLimit = limit
                            }
                        },
                ) {
                    expandedContent()
                }
            }
            Box(Modifier.layoutId("glassToolbar")) {
                MarketGlassTopAppBar(
                    title = title,
                    scrollBehavior = scrollBehavior,
                    isContentScrolled = compactContentVisible,
                    backdrop = backdrop,
                    wallpaperBackdrop = wallpaperBackdrop,
                    blurEnabled = blurEnabled,
                    glassMode = glassMode,
                    surfaceColor = color,
                    modifier = if (applyWindowInsets) Modifier else Modifier.offset {
                        IntOffset(0, -systemTopInsetPx)
                    },
                    expandable = false,
                    defaultWindowInsetsPadding = false,
                    titleAlpha = { compactTitleAlpha.value },
                    navigationIcon = { navigationIcon(compactTitleAlpha.value) },
                    actions = {
                        if (compactContentVisible || alwaysShowActions) actions()
                    },
                )
            }
        },
        modifier = modifier
            .then(
                if (!applyWindowInsets) {
                    Modifier
                } else {
                    Modifier
                        .windowInsetsPadding(
                            WindowInsets.displayCutout.only(WindowInsetsSides.Horizontal),
                        )
                        .windowInsetsPadding(
                            WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal),
                        )
                },
            )
            .clipToBounds()
            .pointerInput(Unit) { detectTapGestures { } },
    ) { measurables, constraints ->
        val glassToolbar = measurables.fastFirst { it.layoutId == "glassToolbar" }
            .measure(constraints.copy(minWidth = 0, minHeight = 0))
        val expanded = measurables.fastFirst { it.layoutId == "expandedContent" }
            .measure(
                constraints.copy(
                    minWidth = 0,
                    minHeight = 0,
                    maxHeight = Constraints.Infinity,
                ),
            )
        val expansion = (expanded.height - collapsedHeightPx).coerceAtLeast(0)
        val barHeight = (collapsedHeightPx + expansion + heightOffset().fastRoundToInt())
            .coerceIn(collapsedHeightPx, collapsedHeightPx + expansion)

        layout(constraints.maxWidth, barHeight) {
            expanded.placeRelative(x = 0, y = 0)
            glassToolbar.placeRelative(x = 0, y = 0)
        }
    }
}

@Composable
internal fun GlassTopAppBarIconButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    useWallpaperCapsule: Boolean = false,
    capsuleAlpha: Float = 1f,
    content: @Composable () -> Unit,
) {
    val imageBackgroundActive = isGlassMode()
    val button: @Composable () -> Unit = {
        GlassIconButton(
            onClick = onClick,
            modifier = modifier,
            size = GlassTopAppBarDefaults.ButtonSize,
            surfaceAlpha = 0f,
            fill = if (imageBackgroundActive) Color.Transparent else GlassTopAppBarDefaults.buttonFill(),
            stroke = if (imageBackgroundActive) null else GlassTopAppBarDefaults.buttonStroke(),
            shadow = null,
        ) {
            content()
        }
    }
    WallpaperTopBarCapsule(
        backdrop = if (useWallpaperCapsule) LocalTopBarCapsuleBackdrop.current else null,
        capsuleAlpha = capsuleAlpha,
        content = button,
    )
}

@Composable
fun CollapsibleMarketScaffold(
    title: String,
    onBack: () -> Unit,
    actions: @Composable RowScope.() -> Unit = {},
    alwaysShowActions: Boolean = false,
    expandedContentBehindToolbar: Boolean = false,
    expandedNavigationIconTint: Color = MiuixTheme.colorScheme.onSurface,
    showNavigationIcon: Boolean = true,
    navigationIconModifier: Modifier = Modifier,
    applyWindowInsets: Boolean = true,
    expandedContent: @Composable () -> Unit,
    content: @Composable (
        innerPadding: PaddingValues,
        backdropModifier: Modifier,
        scrollBehavior: ScrollBehavior,
    ) -> Unit,
) {
    val scrollBehavior = MiuixScrollBehavior()
    val blurEnabled = rememberBlurEnabled().value
    val glassMode = isGlassMode()
    val wallpaper = LocalPageGlassBackdrop.current
    val background = backgroundAwareContainerColor()
    val page = if (!isRuntimeShaderSupported() || blurEnabled || wallpaper != null) {
        rememberLayerBackdrop(backgroundColor = background)
    } else null
    val backdrop = if (wallpaper != null && page != null) rememberCombinedBackdrop(wallpaper, page) else page
    val navigationIconTint = if (expandedContentBehindToolbar) {
        lerp(
            expandedNavigationIconTint,
            MiuixTheme.colorScheme.onSurface,
            (scrollBehavior.state.collapsedFraction * 3f).coerceIn(0f, 1f),
        )
    } else {
        MiuixTheme.colorScheme.onSurface
    }

    Scaffold(
        modifier = Modifier.backgroundAwarePage(),
        containerColor = backgroundAwareContainerColor(),
        topBar = {
            CollapsibleContentTopAppBar(
                title = title,
                color = MiuixTheme.colorScheme.surface,
                scrollBehavior = scrollBehavior,
                backdrop = backdrop,
                wallpaperBackdrop = wallpaper,
                blurEnabled = blurEnabled,
                glassMode = glassMode,
                navigationIcon = { capsuleAlpha ->
                    if (showNavigationIcon) {
                        val layoutDirection = LocalLayoutDirection.current
                        GlassTopAppBarIconButton(
                            onClick = onBack,
                            modifier = navigationIconModifier,
                            useWallpaperCapsule = true,
                            capsuleAlpha = capsuleAlpha,
                        ) {
                            Icon(
                                imageVector = AppIcons.Back,
                                contentDescription = stringResource(Res.string.back),
                                tint = navigationIconTint,
                                modifier = Modifier.graphicsLayer {
                                    scaleX = if (layoutDirection == LayoutDirection.Rtl) -1f else 1f
                                },
                            )
                        }
                    }
                },
                actions = actions,
                alwaysShowActions = alwaysShowActions,
                expandedContentBehindToolbar = expandedContentBehindToolbar,
                applyWindowInsets = applyWindowInsets,
                expandedContent = expandedContent,
            )
        },
        contentWindowInsets = if (applyWindowInsets) {
            WindowInsets.systemBars.union(WindowInsets.displayCutout)
        } else {
            WindowInsets(0)
        },
    ) { innerPadding ->
        val backdropModifier = if (page != null) Modifier.layerBackdrop(page) else Modifier
        BackgroundGlassProvider { content(innerPadding, backdropModifier, scrollBehavior) }
    }
}

/**
 * Blurred, collapsible-app-bar scaffold used by the pushed sub-screens.
 * The [content] receives the inner padding, a backdrop [Modifier] to apply to its scrollable
 * container (so the bars frost over it) and the [ScrollBehavior] to wire into nested scroll.
 */
@Composable
fun MarketScaffold(
    title: String,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable RowScope.() -> Unit = {},
    bottomContent: @Composable (ScrollBehavior) -> Unit = {},
    content: @Composable (innerPadding: PaddingValues, backdropModifier: Modifier, scrollBehavior: ScrollBehavior) -> Unit,
) {
    val scrollBehavior = MiuixScrollBehavior()
    val blurEnabled = rememberBlurEnabled().value
    val glassMode = isGlassMode()
    val wallpaper = LocalPageGlassBackdrop.current
    val background = backgroundAwareContainerColor()
    val page = if (!isRuntimeShaderSupported() || blurEnabled || wallpaper != null) {
        rememberLayerBackdrop(backgroundColor = background)
    } else null
    val backdrop = if (wallpaper != null && page != null) rememberCombinedBackdrop(wallpaper, page) else page

    Scaffold(
        modifier = modifier.backgroundAwarePage(),
        containerColor = background,
        topBar = {
            AdaptiveTopAppBar(
                title = title,
                color = MiuixTheme.colorScheme.surface,
                scrollBehavior = scrollBehavior,
                backdrop = backdrop,
                wallpaperBackdrop = wallpaper,
                blurEnabled = blurEnabled,
                glassMode = glassMode,
                navigationIcon = {
                    val layoutDirection = LocalLayoutDirection.current
                    GlassTopAppBarIconButton(onClick = onBack) {
                        Icon(
                            imageVector = AppIcons.Back,
                            contentDescription = stringResource(Res.string.back),
                            tint = MiuixTheme.colorScheme.onSurface,
                            modifier = Modifier.graphicsLayer {
                                scaleX = if (layoutDirection == LayoutDirection.Rtl) -1f else 1f
                            },
                        )
                    }
                },
                actions = actions,
                bottomContent = { bottomContent(scrollBehavior) },
            )
        },
    ) { innerPadding ->
        val backdropModifier = if (page != null) Modifier.layerBackdrop(page) else Modifier
        BackgroundGlassProvider { content(innerPadding, backdropModifier, scrollBehavior) }
    }
}

/** 主界面每页最多一个右上角操作，下载页用自己的批量操作菜单。 */
internal val LocalMainTabActions = compositionLocalOf<(@Composable RowScope.() -> Unit)?> { null }
internal val LocalMainTabActionCapsuleSuppressed = compositionLocalOf { false }

@Composable
internal fun MainTabScaffold(
    title: String,
    isContentScrolled: Boolean,
    actions: (@Composable RowScope.() -> Unit)? = LocalMainTabActions.current,
    bottomTransitionHeight: Dp = 0.dp,
    scrollBehavior: ScrollBehavior = MiuixScrollBehavior(),
    content: @Composable (innerPadding: PaddingValues, scrollBehavior: ScrollBehavior) -> Unit,
) {
    val surfaceColor = MiuixTheme.colorScheme.surface
    val background = backgroundAwareContainerColor()
    val blurEnabled = rememberBlurEnabled().value
    val glassVisible = blurEnabled || actions != null
    val wallpaper = LocalPageGlassBackdrop.current
    val page = if (glassVisible && (!isRuntimeShaderSupported() || blurEnabled || wallpaper != null)) {
        rememberLayerBackdrop(backgroundColor = background)
    } else null
    val backdrop = if (wallpaper != null && page != null) rememberCombinedBackdrop(wallpaper, page) else page
    val glassMode = isGlassMode()
    val hasHeaderAction = actions != null && LocalMainTabActions.current != null
    // 与 Miuix TopAppBarLayout 的居中小标题使用同一折叠阈值。
    val smallTitleVisible by remember(scrollBehavior) {
        derivedStateOf { scrollBehavior.state.collapsedFraction * 3f >= 1f }
    }
    Scaffold(
        modifier = Modifier.fillMaxSize().windowInsetsPadding(
            WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Horizontal),
        ),
        containerColor = background,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            MarketGlassTopAppBar(
                title = title,
                scrollBehavior = scrollBehavior,
                isContentScrolled = if (hasHeaderAction) smallTitleVisible else isContentScrolled,
                backdrop = backdrop,
                wallpaperBackdrop = wallpaper,
                blurEnabled = blurEnabled,
                glassMode = glassMode,
                surfaceColor = surfaceColor,
                actions = {
                    if (glassMode && wallpaper != null && hasHeaderAction && !LocalMainTabActionCapsuleSuppressed.current) {
                        val visibility = animateFloatAsState(
                            targetValue = if (smallTitleVisible) 1f else 0f,
                            animationSpec = folmeSpring<Float>(damping = 1f, response = if (smallTitleVisible) 0.3f else 0.15f),
                        )
                        WallpaperTopBarCapsule(
                            backdrop = backdrop,
                            capsuleAlpha = visibility.value,
                        ) {
                            Row { actions?.invoke(this) }
                        }
                    } else {
                        actions?.invoke(this)
                    }
                },
            )
        },
    ) { innerPadding ->
        Box(Modifier.fillMaxSize()) {
            // 只采样页面内容，不把顶栏和底部过渡层录进背景。
            Box(Modifier.fillMaxSize().then(if (page != null) Modifier.layerBackdrop(page) else Modifier)) {
                BackgroundGlassProvider { content(innerPadding, scrollBehavior) }
            }
            if (bottomTransitionHeight > 0.dp && !glassMode) {
                Box(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(bottomTransitionHeight)
                        .then(
                            if (blurEnabled && wallpaper == null && page != null) {
                                Modifier.progressiveBottomBarBlur(page)
                            } else {
                                Modifier.background(Brush.verticalGradient(
                                    0f to surfaceColor.copy(alpha = 0f),
                                    1f to surfaceColor.copy(alpha = 0.8f),
                                ))
                            },
                        ),
                )
            }
        }
    }
}

/** 在列表布局时读取顶栏高度，避免折叠过程逐帧重组页面。 */
@Composable
internal fun PaddingValues.mainTabPadding(
    bottomPadding: Dp,
    horizontal: Dp = 12.dp,
    top: Dp = 0.dp,
): PaddingValues = remember(this, bottomPadding, horizontal, top) {
    val margins = PaddingValues(start = horizontal, end = horizontal, bottom = bottomPadding + PageVerticalPadding)
    object : PaddingValues by margins {
        override fun calculateTopPadding(): Dp = this@mainTabPadding.calculateTopPadding() + top
    }
}

/**
 * Like `padding(top = …)` but reads [top] in the layout phase, so a frame-rate value relayouts
 * instead of recomposing. Mirrors KernelSU's tab-bar spacing under collapsible top bars.
 */
fun Modifier.deferredTopPadding(top: () -> Dp): Modifier = layout { measurable, constraints ->
    val topPx = top().roundToPx().coerceAtLeast(0)
    val placeable = measurable.measure(
        Constraints(
            minWidth = constraints.minWidth,
            maxWidth = constraints.maxWidth,
            minHeight = (constraints.minHeight - topPx).coerceAtLeast(0),
            maxHeight = if (constraints.maxHeight == Constraints.Infinity) {
                Constraints.Infinity
            } else {
                (constraints.maxHeight - topPx).coerceAtLeast(0)
            },
        ),
    )
    val width = constraints.constrainWidth(placeable.width)
    val height = constraints.constrainHeight(placeable.height + topPx)
    layout(width, height) {
        placeable.place(0, topPx)
    }
}

/**
 * Uniform vertical gap used app-wide: between the app bars and scrollable page content, and
 * between stacked page elements. Screens add it to their content padding so every page opens
 * and closes with the same breathing room.
 */
val PageVerticalPadding = 12.dp

/**
 * Section header used across every screen. Wraps Miuix [SmallTitle] with a single, uniform
 * [insideMargin] so the top gap above every section title is identical app-wide regardless of what
 * precedes it — 20.dp, slightly larger than [PageVerticalPadding] to set groups apart. To keep
 * that gap uniform, the element directly above a [SectionTitle] must not add its own bottom
 * margin — the title alone owns the spacing (28.dp horizontal keeps the text aligned with
 * card-row content, which sits at 12.dp card margin + 16.dp inner inset). A title that sits
 * directly under the top bar should pass [topPadding] = 0.dp — there the page's
 * [PageVerticalPadding] content inset alone provides the gap.
 */
@Composable
fun SectionTitle(
    text: String,
    modifier: Modifier = Modifier,
    topPadding: Dp = 20.dp,
) {
    SmallTitle(
        text = text,
        modifier = modifier,
        textColor = backgroundAwareSectionTitleColor(),
        insideMargin = PaddingValues(start = 16.dp, top = topPadding, end = 16.dp, bottom = 8.dp),
    )
}