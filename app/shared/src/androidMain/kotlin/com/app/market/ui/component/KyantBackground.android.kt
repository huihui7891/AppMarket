package com.app.market.ui.component

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.isRuntimeShaderSupported

private val LocalKyantBackground = staticCompositionLocalOf<LayerBackdrop?> { null }

@Composable
actual fun KyantBackgroundProvider(content: @Composable () -> Unit) {
    val backdrop = rememberLayerBackdrop()
    CompositionLocalProvider(LocalKyantBackground provides backdrop, content = content)
}

@Composable
actual fun Modifier.kyantBackgroundSource(): Modifier {
    val backdrop = LocalKyantBackground.current ?: return this
    return layerBackdrop(backdrop)
}

@Composable
actual fun Modifier.kyantBackgroundMaterial(topRadius: Dp, bottomRadius: Dp, tint: Color, segmented: Boolean, fallback: Modifier): Modifier {
    val backdrop = LocalKyantBackground.current
    if (backdrop == null || !isRuntimeShaderSupported()) return then(fallback)
    val shape = RoundedCornerShape(topStart = topRadius, topEnd = topRadius, bottomStart = bottomRadius, bottomEnd = bottomRadius)
    val pill = topRadius >= 40.dp && bottomRadius >= 40.dp
    val os4 = com.app.market.ui.theme.LocalLiquidBottomBarStyle.current == "os4"
    return drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            vibrancy()
            blur(if (pill) 10.dp.toPx() else 18.dp.toPx())
            if (!segmented) lens(if (pill) 12.dp.toPx() else 16.dp.toPx(), if (os4) 28.dp.toPx() else 24.dp.toPx(), depthEffect = false)
        },
        highlight = if (segmented) null else ({ com.kyant.backdrop.highlight.Highlight.Default.copy(alpha = 0.055f) }),
        shadow = null,
        onDrawSurface = { drawRect(tint) },
    )
}