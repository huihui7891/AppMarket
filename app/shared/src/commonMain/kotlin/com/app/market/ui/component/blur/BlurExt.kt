package com.app.market.ui.component.blur

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.app.market.ui.component.LocalPageGlassBackdrop
import com.app.market.ui.component.LocalPopupGlassBackdrop
import androidx.compose.ui.unit.IntSize
import kotlin.math.roundToInt
import androidx.compose.ui.graphics.RectangleShape
import com.app.market.ui.theme.LocalEnableBlur
import com.app.market.ui.theme.LocalOpaqueSurface
import com.app.market.ui.theme.LocalAppBackgroundImage
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurColors
import top.yukonga.miuix.kmp.blur.LayerBackdrop
import top.yukonga.miuix.kmp.blur.ProgressiveBlur
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.blur.progressiveTextureBlur
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.blur.textureBlur
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun Modifier.defaultBlurEffect(
    backdrop: LayerBackdrop,
): Modifier {
    val image = LocalAppBackgroundImage.current
    val surfaceColor = LocalOpaqueSurface.current
    val colors = BlurColors(blendColors = listOf(BlendColorEntry(color = surfaceColor.copy(if (image == null) 0.8f else 0.18f))))
    return this.textureBlur(
        backdrop = backdrop,
        shape = RectangleShape,
        blurRadius = 25f,
        colors = colors,
    )
}

@Composable
fun Modifier.progressiveBarBlur(
    backdrop: LayerBackdrop,
): Modifier = this.progressiveTextureBlur(
    backdrop = backdrop,
    shape = RectangleShape,
    blurRadius = 10f,
    gradient = ProgressiveBlur.Top.copy(curve = 2.2f),
    colors = BlurColors(
        blendColors = listOf(
            BlendColorEntry(color = MiuixTheme.colorScheme.surface.copy(0.3f)),
        ),
    ),
)

@Composable
fun Modifier.progressiveBottomBarBlur(
    backdrop: LayerBackdrop,
): Modifier = this.progressiveTextureBlur(
    backdrop = backdrop,
    shape = RectangleShape,
    blurRadius = 10f,
    gradient = ProgressiveBlur.Bottom.copy(curve = 2.2f),
    colors = BlurColors(
        blendColors = listOf(
            BlendColorEntry(color = MiuixTheme.colorScheme.surface.copy(0.3f)),
        ),
    ),
)

@Composable
fun rememberBlurEnabled(): State<Boolean> {
    val enabled = LocalEnableBlur.current
    return remember(enabled) { mutableStateOf(enabled && isRuntimeShaderSupported()) }
}

@Composable
fun rememberBackgroundGlassBackdrop(): LayerBackdrop? {
    val image = LocalAppBackgroundImage.current ?: return null
    if (!isRuntimeShaderSupported()) return null
    // rc06 会自动录制内容，纯壁纸采样层要挂在独立的空节点上。
    return rememberLayerBackdrop(
        backgroundColor = LocalOpaqueSurface.current,
        onDrawUnderlay = {
            if (size.width > 0f && size.height > 0f) {
                val scale = maxOf(size.width / image.width, size.height / image.height)
                val width = (image.width * scale).roundToInt()
                val height = (image.height * scale).roundToInt()
                drawImage(
                    image,
                    dstOffset = androidx.compose.ui.unit.IntOffset(
                        ((size.width - width) / 2f).roundToInt(),
                        ((size.height - height) / 2f).roundToInt(),
                    ),
                    dstSize = IntSize(width, height),
                )
            }
        },
    )
}

/**
 * Preserve the root popup backdrop when present. Page cards continue to sample the separate
 * image-only backdrop; only root-hosted overlays may sample the recorded page.
 */
@Composable
fun BackgroundGlassProvider(content: @Composable () -> Unit) {
    val popupBackdrop = LocalPopupGlassBackdrop.current ?: LocalPageGlassBackdrop.current
    CompositionLocalProvider(LocalPopupGlassBackdrop provides popupBackdrop, content = content)
}

@Composable
fun rememberBlurBackdrop(): LayerBackdrop? {
    if (!rememberBlurEnabled().value || !isRuntimeShaderSupported() || LocalAppBackgroundImage.current != null) return null
    return rememberLayerBackdrop(backgroundColor = LocalOpaqueSurface.current)
}

@Composable
fun BlurredBar(
    backdrop: LayerBackdrop?,
    blurActive: Boolean = rememberBlurEnabled().value,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = if (blurActive && backdrop != null) {
            Modifier.defaultBlurEffect(backdrop)
        } else {
            Modifier
        },
    ) {
        content()
    }
}