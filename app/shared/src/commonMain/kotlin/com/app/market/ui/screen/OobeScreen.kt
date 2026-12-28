package com.app.market.ui.screen

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.updateTransition
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.app.market.platform.AppLauncherIcon
import com.app.market.platform.UiPlatform
import com.app.market.resources.Res
import com.app.market.resources.app_name
import com.app.market.resources.back
import com.app.market.resources.oobe_complete_title
import com.app.market.resources.oobe_continue
import com.app.market.resources.oobe_install_permission_title
import com.app.market.resources.oobe_start
import com.app.market.ui.component.AppIcons
import com.app.market.ui.component.CollapsibleMarketScaffold
import com.app.market.ui.component.LocalPageGlassBackdrop
import com.app.market.ui.component.OobeGlassAction
import com.app.market.ui.component.OobeGlassArrow
import com.app.market.ui.component.blur.rememberBlurEnabled
import com.app.market.ui.component.liquid.rememberCombinedBackdrop
import com.app.market.ui.component.rememberOobeShader
import com.app.market.ui.theme.LocalAppBackgroundImage
import com.app.market.ui.theme.LocalAppDarkTheme
import com.app.market.viewmodel.InstallerSettingsViewModel
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt
import com.app.market.i18n.appStringResource as stringResource
import org.koin.compose.koinInject
import org.koin.compose.viewmodel.koinViewModel
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.nav.core.rememberNavSystemCornerRadius
import top.yukonga.miuix.kmp.theme.MiuixTheme

private val OobeGlowRed = Color(0xFFF52828)
private val OobeGlowMid = Color(0xFF9AA8F5)
private val OobeGlowBlue = Color(0xFF4D4AD7)

private enum class OobePage { Welcome, Installer, Complete }

internal const val OobeExpandMillis = 350
// Use the same linear playhead for the button lift and the reveal, including on back.
private const val ButtonPeak = 0.2f

internal fun oobeRevealProgress(progress: Float): Float =
    FastOutSlowInEasing.transform(((progress - ButtonPeak) / (1f - ButtonPeak)).coerceIn(0f, 1f))

private fun Modifier.oobeButtonPop(progress: Float): Modifier = graphicsLayer {
    val lift = (1f - abs(progress / ButtonPeak - 1f)).coerceIn(0f, 1f)
    val pop = LinearOutSlowInEasing.transform(lift)
    scaleX = 1f + 0.12f * pop
    scaleY = scaleX
    translationY = -6.dp.toPx() * pop
}

private val SlideTiming = Easing { t -> ((1.0 - cos(PI * t)) / 2.0).toFloat() }

// HyperOS rounded-window spring: damping 0.95, response 0.39 s, zero initial velocity.
private const val WelcomeMillis = 497
private val welcomeDecay = 0.95 * 2 * PI / 0.39
private val welcomeFrequency = 2 * PI / 0.39 * sqrt(1 - 0.95 * 0.95)

private fun welcomeSpring(elapsedMillis: Float): Float {
    if (elapsedMillis >= WelcomeMillis) return 1f
    val t = elapsedMillis / 1000.0
    val phase = welcomeFrequency * t
    return (1 - exp(-welcomeDecay * t) * (cos(phase) + welcomeDecay / welcomeFrequency * sin(phase))).toFloat()
}

private class OobeTransition(fraction: Float, returning: Boolean) {
    private val elapsed = (if (returning) 1f - fraction else fraction) * WelcomeMillis
    private val motion = welcomeSpring(elapsed)
    private val first100ms = (elapsed / 100f).coerceAtMost(1f)
    val progress = if (returning) 1f - motion else motion
    val pageAlpha = if (returning) ((200f - elapsed) / 100f).coerceIn(0f, 1f) else first100ms
    val blurRadius = 40f * (if (returning) 1f - first100ms else first100ms)
}

@Composable
private fun Modifier.oobeExit(transition: OobeTransition): Modifier {
    val blurEnabled = rememberBlurEnabled().value
    val screenRadius = rememberNavSystemCornerRadius()
    return background(Color.Black).drawWithContent {
        drawContent()
        if (transition.progress > 0f) drawRect(Color.Black, alpha = 0.5f * transition.progress)
    }.graphicsLayer {
        scaleX = lerp(1f, 0.9f, transition.progress)
        scaleY = scaleX
        shape = RoundedCornerShape(screenRadius / scaleX)
        clip = transition.progress > 0f
    }.graphicsLayer {
        val radius = transition.blurRadius
        renderEffect = if (blurEnabled && radius > 0f) BlurEffect(radius, radius, TileMode.Decal) else null
    }
}

@Composable
private fun Modifier.oobeReveal(
    button: GraphicsLayer,
    bounds: Rect,
    transition: OobeTransition,
): Modifier {
    val progress = transition.progress
    val pageAlpha = transition.pageAlpha
    val screenRadius = with(LocalDensity.current) { rememberNavSystemCornerRadius().toPx() }
    return drawWithContent {
        if (progress >= 1f || bounds.isEmpty) {
            drawContent()
            return@drawWithContent
        }
        val cx = lerp(bounds.center.x, center.x, progress)
        val cy = lerp(bounds.center.y, center.y, progress)
        val width = lerp(bounds.width, size.width, progress)
        val ratio = lerp(bounds.width / bounds.height, size.width / size.height, progress)
        val height = width / ratio
        val reveal = Rect(cx - width / 2f, cy - height / 2f, cx + width / 2f, cy + height / 2f)
        val radius = lerp(minOf(bounds.width, bounds.height) / 2f, screenRadius, progress)
        val window = Path().apply { addRoundRect(RoundRect(reveal, CornerRadius(radius, radius))) }
        clipPath(window) {
            // Fill the window uniformly and crop the excess instead of stretching the page.
            val zoom = max(width / size.width, height / size.height)
            withTransform({
                translate(reveal.left, reveal.top)
                scale(zoom, zoom, pivot = Offset.Zero)
            }) { this@drawWithContent.drawContent() }
            if (pageAlpha < 1f) {
                button.alpha = 1f - pageAlpha
                translate(cx - bounds.width / 2f, cy - bounds.height / 2f) { drawLayer(button) }
            }
        }
    }.graphicsLayer { alpha = pageAlpha }
}

private fun Modifier.launchButton(layer: GraphicsLayer, visible: Boolean, returning: Boolean) = drawWithContent {
    if (visible || returning) layer.record { this@drawWithContent.drawContent() }
    if (visible) {
        layer.alpha = 1f
        drawLayer(layer)
    }
}

// Reveal the destination through a rounded window that grows from the launch button.
internal fun Modifier.oobeExpandFrom(
    origin: Rect,
    progress: () -> Float,
    opacity: () -> Float,
): Modifier = graphicsLayer {
    val p = progress().coerceIn(0f, 1f)
    val radius = origin.height * 0.5f
    shape = GenericShape { bounds, _ ->
        val left = lerp(origin.left, 0f, p)
        val top = lerp(origin.top, 0f, p)
        val right = lerp(origin.right, bounds.width, p)
        val bottom = lerp(origin.bottom, bounds.height, p)
        addRoundRect(
            RoundRect(
                Rect(left, top, right, bottom),
                CornerRadius(radius, radius),
            ),
        )
    }
    clip = p < 1f
    scaleX = lerp(0.94f, 1f, p)
    scaleY = scaleX
    transformOrigin = TransformOrigin(
        pivotFractionX = (origin.center.x / size.width.coerceAtLeast(1f)).coerceIn(0f, 1f),
        pivotFractionY = (origin.center.y / size.height.coerceAtLeast(1f)).coerceIn(0f, 1f),
    )
    alpha = opacity()
}

@Composable
internal fun OobeScreen(enteringApp: Boolean, appEnterProgress: () -> Float, onComplete: (Rect) -> Unit) {
    val hasInstaller = koinInject<UiPlatform>().packageInstallationSupported
    val firstPage = if (hasInstaller) OobePage.Installer else OobePage.Complete
    var page by rememberSaveable { mutableStateOf(OobePage.Welcome) }
    val transition = updateTransition(page, label = "oobe")
    // 0..1 expands from the arrow; 1..2 slides a full screen. Back retraces the same path.
    val position by transition.animateFloat(
        transitionSpec = {
            if (initialState == OobePage.Welcome || targetState == OobePage.Welcome) {
                tween(WelcomeMillis, easing = LinearEasing)
            } else {
                tween(350, easing = SlideTiming)
            }
        },
        label = "oobe-page",
    ) {
        when (it) {
            OobePage.Welcome -> 0f
            OobePage.Installer -> 1f
            OobePage.Complete -> if (hasInstaller) 2f else 1f
        }
    }
    val welcome = OobeTransition(position.coerceIn(0f, 1f), returning = page == OobePage.Welcome)
    val flow = rememberOobeColorFlow(welcome.progress)
    val slide = (position - 1f).coerceIn(0f, 1f)
    val ready = !enteringApp && transition.currentState == page
    val buttonLayer = rememberGraphicsLayer()
    var buttonBounds by remember { mutableStateOf(Rect.Zero) }
    var viewportOrigin by remember { mutableStateOf(Offset.Zero) }
    val welcomeScroll = rememberScrollState()
    val installerScroll = rememberLazyListState()

    fun back() {
        if (enteringApp || transition.currentState != page) return
        page = if (page == OobePage.Complete && hasInstaller) OobePage.Installer else OobePage.Welcome
    }
    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = page != OobePage.Welcome || transition.currentState != OobePage.Welcome,
        onBackCompleted = ::back,
    )

    Box(
        Modifier.fillMaxSize().clipToBounds()
            .onGloballyPositioned { viewportOrigin = it.positionInRoot() }
            .pointerInput(Unit) {
                awaitPointerEventScope { while (true) awaitPointerEvent() }
            },
    ) {
        val bounds = buttonBounds.translate(-viewportOrigin)
        if (page == OobePage.Welcome || transition.currentState == OobePage.Welcome) {
            OobeBackground(Modifier.fillMaxSize().oobeExit(welcome), flow) {
                OobeWelcomePage(
                    ready = ready && page == OobePage.Welcome,
                    scroll = welcomeScroll,
                    buttonLayer = buttonLayer,
                    onButtonPositioned = { if (welcome.progress == 0f || buttonBounds.isEmpty) buttonBounds = it },
                    onContinue = { page = firstPage },
                )
            }
        }
        if (page != OobePage.Welcome || transition.currentState != OobePage.Welcome) {
            OobeBackground(Modifier.fillMaxSize().oobeReveal(buttonLayer, bounds, welcome), flow) {
                if (hasInstaller && (page == OobePage.Installer || transition.currentState == OobePage.Installer)) {
                    Box(Modifier.fillMaxSize().graphicsLayer { translationX = -size.width * slide }) {
                        OobeInstallerPage(
                            onBack = ::back,
                            active = ready && page == OobePage.Installer,
                            scroll = installerScroll,
                            onContinue = { page = OobePage.Complete },
                        )
                    }
                }
                if (page == OobePage.Complete || transition.currentState == OobePage.Complete) {
                    Box(Modifier.fillMaxSize().graphicsLayer {
                        translationX = if (hasInstaller) size.width * (1f - slide) else 0f
                    }) {
                        OobeCompletePage(
                            enabled = ready && page == OobePage.Complete,
                            buttonPop = if (enteringApp) appEnterProgress() else 0f,
                            onStart = { onComplete(it.translate(-viewportOrigin)) },
                        )
                        if (!enteringApp) OobeBack(::back)
                    }
                }
            }
        }
    }
}

@Composable
private fun OobeBack(onBack: () -> Unit) {
    Box(
        Modifier.systemBarsPadding().padding(start = 16.dp, top = 8.dp)
            .size(48.dp).clickable(onClick = onBack),
        contentAlignment = Alignment.Center,
    ) {
        Icon(imageVector = AppIcons.Back, contentDescription = stringResource(Res.string.back), tint = MiuixTheme.colorScheme.onSurface)
    }
}

@Composable
private fun OobeBackground(modifier: Modifier, flow: Modifier, content: @Composable () -> Unit) {
    val backdrop = rememberLayerBackdrop()
    Box(modifier) {
        Box(Modifier.fillMaxSize().layerBackdrop(backdrop).then(flow))
        CompositionLocalProvider(
            LocalPageGlassBackdrop provides backdrop,
            LocalAppBackgroundImage provides null,
            content = content,
        )
    }
}

@Composable
private fun OobeInstallerPage(
    onBack: () -> Unit,
    active: Boolean,
    scroll: LazyListState,
    onContinue: () -> Unit,
) {
    val viewModel = koinViewModel<InstallerSettingsViewModel>()
    val settings by viewModel.uiState.collectAsStateWithLifecycle()
    val privileges by viewModel.privileges.collectAsStateWithLifecycle()
    LaunchedEffect(viewModel) { viewModel.refreshPrivileges() }
    InstallerPicker(settings, viewModel::dismissThirdPartyInstallerPicker, viewModel::selectThirdPartyInstaller)
    var loaded by remember { mutableStateOf(false) }
    LaunchedEffect(viewModel) {
        viewModel.awaitInstallerSettings()
        loaded = true
    }

    CollapsibleMarketScaffold(
        title = stringResource(Res.string.oobe_install_permission_title),
        onBack = onBack,
        containerColor = Color.Transparent,
        expandedContent = {
            Text(
                text = stringResource(Res.string.oobe_install_permission_title),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 8.dp),
                style = MiuixTheme.textStyles.title1,
                color = MiuixTheme.colorScheme.onSurface,
                maxLines = 2,
            )
        },
    ) { innerPadding, backdropModifier, scrollBehavior ->
        val listBackdrop = rememberLayerBackdrop()
        val flow = LocalPageGlassBackdrop.current
        Box(Modifier.fillMaxSize()) {
            Box(Modifier.fillMaxSize().then(backdropModifier)) {
                LazyColumn(
                    state = scroll,
                    modifier = Modifier.fillMaxSize().layerBackdrop(listBackdrop)
                        .nestedScroll(scrollBehavior.nestedScrollConnection),
                    contentPadding = PaddingValues(
                        start = 12.dp,
                        end = 12.dp,
                        top = innerPadding.calculateTopPadding() + 12.dp,
                        bottom = innerPadding.calculateBottomPadding() + 104.dp,
                    ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (loaded) installerSettingsItems(settings, privileges, viewModel, viewModel::setMode)
                }
            }
            OobeGlassAction(
                text = stringResource(Res.string.oobe_continue),
                enabled = active,
                modifier = Modifier.align(Alignment.BottomCenter).padding(horizontal = 24.dp, vertical = 24.dp),
                backdrop = if (flow != null) rememberCombinedBackdrop(flow, listBackdrop) else listBackdrop,
                onClick = onContinue,
            )
        }
    }
}

@Composable
private fun OobeCompletePage(enabled: Boolean, buttonPop: Float, onStart: (Rect) -> Unit) {
    var buttonBounds by remember { mutableStateOf(Rect.Zero) }
    Box(Modifier.fillMaxSize().systemBarsPadding().padding(horizontal = 24.dp)) {
        Column(
            modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState())
                .padding(top = 64.dp, bottom = 124.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            AppLauncherIcon(stringResource(Res.string.app_name), Modifier.size(90.dp))
            Spacer(Modifier.height(20.dp))
            OobeTitle()
            Spacer(Modifier.height(30.dp))
            Text(
                text = stringResource(Res.string.oobe_complete_title),
                color = MiuixTheme.colorScheme.onBackground.copy(alpha = 0.75f),
                fontSize = 24.sp, textAlign = TextAlign.Center,
            )
        }
        OobeGlassAction(
            text = stringResource(Res.string.oobe_start),
            enabled = enabled && buttonBounds.width > 0f && buttonBounds.height > 0f,
            modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 44.dp)
                .onGloballyPositioned { buttonBounds = it.boundsInRoot() }
                .oobeButtonPop(buttonPop),
            onClick = { onStart(buttonBounds) },
        )
    }
}

private val CubicOut = Easing { t -> 1f - (1f - t) * (1f - t) * (1f - t) }

@Composable
private fun OobeWelcomePage(
    ready: Boolean,
    scroll: ScrollState,
    buttonLayer: GraphicsLayer,
    onButtonPositioned: (Rect) -> Unit,
    onContinue: () -> Unit,
) {
    // Re-entering from the guide should restore the finished logo, not replay the intro.
    val intro = remember { ready }
    val logoScale = remember { Animatable(if (intro) 0.5f else 1f) }
    val logoAlpha = remember { Animatable(if (intro) 0f else 1f) }
    val button = remember { Animatable(if (intro) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (!intro) return@LaunchedEffect
        launch {
            logoScale.animateTo(0.95f, tween(440, easing = Easing { sin(it * PI / 2).toFloat() }))
            logoScale.animateTo(1f, tween(700, easing = CubicOut))
        }
        launch { logoAlpha.animateTo(1f, tween(300, delayMillis = 60, easing = LinearOutSlowInEasing)) }
        button.animateTo(1f, tween(450, delayMillis = 1340, easing = CubicOut))
    }
    val brand = Modifier.graphicsLayer {
        scaleX = logoScale.value
        scaleY = logoScale.value
        alpha = logoAlpha.value
    }
    BoxWithConstraints(Modifier.fillMaxSize()) {
        // Keep the three weights bounded even in a short landscape window.
        val titleHeight = with(LocalDensity.current) { 45.28.sp.toDp() }
        val pageHeight = maxOf(maxHeight, 90.dp + (titleHeight + 112.dp) * 2.25f)
        Box(Modifier.fillMaxSize().verticalScroll(scroll, enabled = ready)) {
            Column(
                modifier = Modifier.fillMaxWidth().height(pageHeight),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(Modifier.weight(30f))
                AppLauncherIcon(stringResource(Res.string.app_name), brand.size(90.dp))
                Box(Modifier.weight(40f).fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
                    Box(Modifier.padding(top = 20.dp).then(brand)) { OobeTitle() }
                    OobeGlassArrow(
                        modifier = Modifier.align(Alignment.BottomCenter).padding(4.5.dp).size(70.dp)
                            .onGloballyPositioned { onButtonPositioned(Rect(it.positionInRoot(), it.size.toSize())) }
                            .graphicsLayer {
                                scaleX = 0.9f + button.value * 0.1f
                                scaleY = scaleX
                                alpha = button.value
                            }
                            .launchButton(buttonLayer, visible = ready, returning = !intro),
                        onClick = { if (ready && button.value == 1f) onContinue() },
                    ) {
                        val description = stringResource(Res.string.oobe_continue)
                        Canvas(Modifier.size(29.dp, 20.dp).semantics { contentDescription = description }) {
                            drawWelcomeArrow(1f)
                        }
                    }
                }
                Spacer(Modifier.weight(20f))
            }
        }
    }
}

private fun DrawScope.drawWelcomeArrow(alpha: Float) {
    val color = Color.White.copy(alpha = alpha)
    val stroke = size.height * 0.112f
    val tip = Offset(size.width * 0.93f, center.y)
    val tail = Offset(size.width * 0.07f, center.y)
    val head = size.height * 0.4f
    drawLine(color, tail, tip, stroke, StrokeCap.Round)
    drawLine(color, tip, tip - Offset(head, head), stroke, StrokeCap.Round)
    drawLine(color, tip, tip + Offset(-head, head), stroke, StrokeCap.Round)
}

@Composable
private fun OobeTitle() {
    Text(
        text = stringResource(Res.string.app_name),
        color = if (LocalAppDarkTheme.current) Color(0xFFD6D7FF) else Color(0xFF3936A5),
        fontSize = 36.sp,
        lineHeight = 45.28.sp,
        maxLines = 1,
        fontWeight = FontWeight.SemiBold,
        textAlign = TextAlign.Center,
    )
}

@Composable
private fun rememberOobeColorFlow(configuring: Float): Modifier {
    val shader = rememberOobeShader()
    val dark = LocalAppDarkTheme.current
    val opacity = if (dark) lerp(0.36f, 0.28f, configuring) else lerp(1f, 0.82f, configuring)
    val flow = rememberInfiniteTransition(label = "oobe-color-flow")
    val time by flow.animateFloat(
        initialValue = 0f,
        targetValue = 120f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 120_000, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "oobe-color-flow-time",
    )
    val admissionTime = remember { Animatable(0f) }

    LaunchedEffect(Unit) {
        admissionTime.animateTo(
            targetValue = 1.6f,
            animationSpec = tween(durationMillis = 1_600, easing = LinearEasing),
        )
    }

    return Modifier.background(MiuixTheme.colorScheme.background).drawBehind {
        if (shader != null) {
            shader.invoke(this, max(time, admissionTime.value), opacity)
            return@drawBehind
        }
        drawOobeColorFlow(
            time = time,
            opacity = opacity,
            admissionTime = admissionTime.value,
        )
    }
}

private fun DrawScope.drawOobeColorFlow(
    time: Float,
    opacity: Float,
    admissionTime: Float,
) {
    val width = size.width
    val height = size.height
    val radius = max(width, height) * 0.82f
    val phase = time / 12f * (2f * PI.toFloat())
    val driftX = sin(phase.toDouble()).toFloat()
    val driftY = cos((phase * 0.73f).toDouble()).toFloat()
    val center = Offset(
        x = width * (0.38f + driftX * 0.16f),
        y = height * (0.4f + driftY * 0.12f),
    )
    val secondCenter = Offset(
        x = width * (0.7f - driftY * 0.14f),
        y = height * (0.55f + driftX * 0.13f),
    )
    val circleTime = admissionTime * 0.9f
    val maskTime = (circleTime - 0.3f).coerceIn(0f, 1f)
    val revealProgress = 1f - (1f - maskTime) * (1f - maskTime)

    val flowLayers: DrawScope.() -> Unit = {
        drawRect(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0f to OobeGlowRed.copy(alpha = 0.51f),
                    0.36f to OobeGlowMid.copy(alpha = 0.27f),
                    0.72f to OobeGlowBlue.copy(alpha = 0.2f),
                    1f to Color.Transparent,
                ),
                center = center,
                radius = radius,
            ),
            alpha = opacity,
        )
        drawRect(
            brush = Brush.radialGradient(
                colorStops = arrayOf(
                    0f to OobeGlowBlue.copy(alpha = 0.54f),
                    0.48f to OobeGlowMid.copy(alpha = 0.17f),
                    1f to Color.Transparent,
                ),
                center = secondCenter,
                radius = radius * 0.9f,
            ),
            alpha = opacity,
        )

        if (circleTime <= 1f) {
            val easedProgress = circleTime / (1.4f - circleTime * 0.4f)
            val outer = easedProgress.coerceIn(0.005f, 0.98f)
            val inner = (outer - 0.4f).coerceAtLeast(0f)
            val span = outer - inner
            drawRect(
                brush = Brush.radialGradient(
                    colorStops = arrayOf(
                        0f to Color.Transparent,
                        (inner + span * 0.02f) to Color.Transparent,
                        (inner + span * 0.2f) to Color(0xFF803407).copy(alpha = 0.4f),
                        (inner + span * 0.48f) to Color(0xFF0018A7).copy(alpha = 0.38f),
                        (inner + span * 0.78f) to Color(0xFF80E7A7).copy(alpha = 0.51f),
                        outer to Color(0xFFFFE7A7).copy(alpha = 0.18f),
                        1f to Color.Transparent,
                    ),
                    center = Offset(width * 0.5f, height * 0.4f),
                    radius = radius,
                ),
                alpha = opacity,
            )
        }
    }

    if (revealProgress < 1f) {
        val revealRadius = max(width, height) * revealProgress.coerceAtLeast(0.001f)
        val origin = Offset(width * 0.5f, height * 0.4f)
        val reveal = Path().apply {
            addOval(
                Rect(
                    left = origin.x - revealRadius,
                    top = origin.y - revealRadius,
                    right = origin.x + revealRadius,
                    bottom = origin.y + revealRadius,
                ),
            )
        }
        clipPath(reveal) { flowLayers() }
    } else {
        flowLayers()
    }
}
