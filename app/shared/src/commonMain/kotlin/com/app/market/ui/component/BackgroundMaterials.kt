package com.app.market.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.app.market.ui.component.liquid.lens
import com.app.market.ui.component.liquid.vibrancy
import com.app.market.ui.theme.GlassTokens
import com.app.market.ui.theme.LocalAppBackgroundImage
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.blur.blur
import top.yukonga.miuix.kmp.blur.drawBackdrop
import top.yukonga.miuix.kmp.glass.GlassPopupDefaults
import top.yukonga.miuix.kmp.glass.GlassPopupVisuals
import top.yukonga.miuix.kmp.material.GlassColorBlendMode
import top.yukonga.miuix.kmp.material.GlassColorLayer
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.material.GlassEdgeStrokes
import top.yukonga.miuix.kmp.material.GlassMaterial
import top.yukonga.miuix.kmp.material.drawEdgeStroke
import top.yukonga.miuix.kmp.material.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 原生玻璃标签和菜单共用主题染色与方向高光，材质不随底栏布局切换。 */
@Composable
internal fun liquidCapsulePopupVisuals(isDark: Boolean): GlassPopupVisuals =
    GlassPopupDefaults.visuals(
        style = GlassDefaults.style(isDark),
        stroke = if (isDark) GlassEdgeStrokes.MiddleDark else GlassEdgeStrokes.MiddleLight,
        material = GlassMaterial(
            blurRadius = GlassTokens.CapsuleBlurRadius,
            first = GlassColorLayer(
                color = MiuixTheme.colorScheme.surfaceContainer.copy(alpha = GlassTokens.CardTintAlpha),
                mode = GlassColorBlendMode.SrcOver,
            ),
        ),
    )

@Composable
internal fun appDropdownPopupVisuals(): GlassPopupVisuals =
    if (LocalAppBackgroundImage.current != null && (LocalPopupGlassBackdrop.current ?: LocalPageGlassBackdrop.current) != null) {
        liquidCapsulePopupVisuals(MiuixTheme.colorScheme.background.luminance() < 0.5f).copy(
            // 菜单保留 18dp 模糊和 30% 主题底色，压住封面纹理。
            material = glassDialogMaterial(),
            containerColor = Color.Transparent,
        )
    } else {
        GlassPopupDefaults.visuals()
    }

/** 弹窗使用更强模糊和染色，保证文字可读性。 */
@Composable
internal fun glassDialogMaterial(): GlassMaterial {
    val tint = MiuixTheme.colorScheme.surfaceContainer
    return remember(tint) {
        GlassMaterial(
            blurRadius = 18.dp,
            first = GlassColorLayer(
                color = tint.copy(alpha = GlassTokens.DialogTintAlpha),
                mode = GlassColorBlendMode.SrcOver,
            ),
        )
    }
}

/** Background-image card: the image-only Kyant backdrop avoids feedback sampling. */
@Composable
internal fun Modifier.imageBackgroundCard(topRadius: Dp, bottomRadius: Dp, segmented: Boolean): Modifier {
    val tint = MiuixTheme.colorScheme.surfaceContainer.copy(alpha = GlassTokens.CardTintAlpha)
    val shape = RoundedCornerShape(topStart = topRadius, topEnd = topRadius, bottomStart = bottomRadius, bottomEnd = bottomRadius)
    return kyantBackgroundMaterial(topRadius, bottomRadius, tint, segmented, Modifier.clip(shape).background(tint))
}

/**
 * 背景胶囊参考 Kyant0/AndroidLiquidGlass 的 LiquidButton（Apache 2.0）：
 * https://github.com/Kyant0/AndroidLiquidGlass/blob/kmp/app/src/commonMain/kotlin/com/kyant/backdrop/catalog/components/LiquidButton.kt
 * 先提色和模糊，再折射边缘，最后叠加主题染色、高光和可选投影。
 * 输入框仍可覆盖模糊和染色；调用方负责提供不包含自身的采样层。
 */
@Composable
internal fun Modifier.imageBackgroundCapsule(
    backdrop: Backdrop?,
    cornerRadius: Dp,
    showShadow: Boolean,
    blurRadius: Dp? = null,
    tintAlpha: Float? = null,
): Modifier {
    val isDark = MiuixTheme.colorScheme.background.luminance() < 0.5f
    val visuals = imageBackgroundCapsuleVisuals(blurRadius, tintAlpha)
    val shape = remember(cornerRadius) { RoundedCornerShape(cornerRadius) }
    val tint = MiuixTheme.colorScheme.surfaceContainer.copy(alpha = tintAlpha ?: GlassTokens.CardTintAlpha)
    val surface = if (showShadow) {
        dropShadow(
            shape = shape,
            shadow = Shadow(radius = 12.dp, color = Color.Black, alpha = if (isDark) 0.22f else 0.12f),
        )
    } else {
        this
    }
    if (backdrop == null || !isRuntimeShaderSupported()) {
        return surface.clip(shape).background(visuals.containerColor)
    }
    return surface.drawBackdrop(
        backdrop = backdrop,
        shape = { shape },
        effects = {
            vibrancy()
            val radius = (blurRadius ?: GlassTokens.CapsuleBlurRadius).toPx()
            blur(radius, radius)
            // 小按钮的镜片宽度不超过自身半径，避免整个图标底面都被拉扯。
            lens(
                refractionHeight = minOf(GlassTokens.RefractionHeight.toPx(), size.minDimension / 2f),
                refractionAmount = minOf(GlassTokens.RefractionAmount.toPx(), size.minDimension / 2f),
            )
        },
        onDrawSurface = {
            drawRect(tint)
            visuals.stroke?.let { drawEdgeStroke(shape, it, alpha = 0.75f) }
        },
    )
}

/** 让原生玻璃标签沿用背景图的模糊、染色和边缘高光。 */
@Composable
internal fun imageBackgroundCapsuleVisuals(
    blurRadius: Dp? = null,
    tintAlpha: Float? = null,
): GlassPopupVisuals {
    val visuals = liquidCapsulePopupVisuals(MiuixTheme.colorScheme.background.luminance() < 0.5f)
    return visuals.copy(
        material = visuals.material?.let { material ->
            material.copy(
                blurRadius = blurRadius ?: GlassTokens.CapsuleBlurRadius,
                first = material.first.copy(
                    color = MiuixTheme.colorScheme.surfaceContainer.copy(alpha = tintAlpha ?: GlassTokens.CardTintAlpha),
                ),
            )
        },
    )
}
