package com.app.market.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import com.app.market.ui.theme.GlassTokens
import com.app.market.ui.theme.LocalAppBackgroundImage
import com.app.market.ui.theme.LocalAppDarkTheme
import top.yukonga.miuix.kmp.blur.Backdrop
import top.yukonga.miuix.kmp.glass.glassPanel
import top.yukonga.miuix.kmp.material.GlassShape
import androidx.compose.ui.unit.dp
import com.app.market.ui.theme.LocalLiquidBottomBarStyle
import top.yukonga.miuix.kmp.glass.GlassPopupDefaults
import top.yukonga.miuix.kmp.glass.GlassPopupVisuals
import top.yukonga.miuix.kmp.glass.GlassTabRowDefaults
import top.yukonga.miuix.kmp.material.GlassColorBlendMode
import top.yukonga.miuix.kmp.material.GlassColorLayer
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.material.GlassMaterial
import top.yukonga.miuix.kmp.material.GlassStyles
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 背景模式（有液态胶囊）：弹窗与胶囊同源材质。
 * OS4 底栏用 BionicMediumRegular，iOS 底栏用主题玻璃样式；模糊与表面色对齐胶囊参数。
 */
@Composable
internal fun liquidCapsulePopupVisuals(isDark: Boolean): GlassPopupVisuals {
    val style = if (LocalLiquidBottomBarStyle.current == "os4") {
        GlassStyles.BionicMediumRegular
    } else {
        GlassDefaults.style(isDark)
    }
    // 注意：GlassPopupDefaults.visuals() 内部已按参数 remember，不在此重复缓存。
    return GlassPopupDefaults.visuals(
        style = style,
        material = GlassMaterial(
            blurRadius = 14.dp,
            first = GlassColorLayer(
                color = MiuixTheme.colorScheme.surfaceContainer.copy(alpha = GlassTokens.CardTintAlpha),
                mode = GlassColorBlendMode.SrcOver,
            ),
        ),
    )
}

@Composable
internal fun clearLiquidMaterial(radius: Dp): GlassMaterial = remember(radius) {
    GlassMaterial(
        blurRadius = radius,
        first = GlassColorLayer(
            color = Color.Transparent,
            mode = GlassColorBlendMode.SrcOver,
        ),
    )
}

@Composable
internal fun appDropdownPopupVisuals(): GlassPopupVisuals =
    if (LocalAppBackgroundImage.current != null && (LocalPopupGlassBackdrop.current ?: LocalPageGlassBackdrop.current) != null) {
        liquidCapsulePopupVisuals(LocalAppDarkTheme.current).copy(
            // 下拉菜单沿用胶囊的轻染色材质，避免使用弹窗的高染色把背景压白。
            containerColor = Color.Transparent,
        )
    } else {
        GlassPopupDefaults.visuals()
    }

/** 弹窗玻璃材质：与胶囊同源，但染色更实，保证弹窗底色有可见的液态玻璃质感。 */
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
 * Background-image capsule. Inline action controls can opt out of the popup's drop shadow.
 * 输入框可传更强的 [blurRadius] 与更实的 [tintAlpha] 压住背景纹理；按钮等保持默认（3.dp / CardTintAlpha）。
 * OS4 沿用 Bionic 预设，不覆盖其材质。
 */
@Composable
internal fun Modifier.imageBackgroundCapsule(
    backdrop: Backdrop?,
    cornerRadius: Dp,
    showShadow: Boolean,
    blurRadius: Dp? = null,
    tintAlpha: Float? = null,
): Modifier {
    val visuals = imageBackgroundCapsuleVisuals(blurRadius, tintAlpha)
    val shape = GlassShape(cornerRadius)
    return glassPanel(
        backdrop = backdrop,
        shape = shape,
        style = visuals.style,
        alpha = visuals.alpha,
        material = visuals.material,
        // Use the same theme-aware edge highlight as the ranking subtabs.
        stroke = GlassTabRowDefaults.stroke(),
        shadow = if (showShadow) visuals.shadow else null,
        shading = false,
        fallback = Modifier.clip(shape).background(visuals.containerColor),
    )
}

/** 让原生玻璃标签沿用背景图的采样参数，无需在标签外再画一层玻璃。 */
@Composable
internal fun imageBackgroundCapsuleVisuals(
    blurRadius: Dp? = null,
    tintAlpha: Float? = null,
): GlassPopupVisuals {
    val visuals = liquidCapsulePopupVisuals(LocalAppDarkTheme.current)
    val os4 = LocalLiquidBottomBarStyle.current == "os4"
    val capsuleStyle = if (os4) visuals.style.copy(
        blur = visuals.style.blur.copy(
            small = visuals.style.blur.small * 0.75f,
            big = visuals.style.blur.big * 0.75f,
        ),
    ) else visuals.style
    val capsuleMaterial = if (tintAlpha == 0f) {
        clearLiquidMaterial(blurRadius ?: 3.dp)
    } else if (os4) {
        null
    } else {
        visuals.material?.let { mat ->
            if (blurRadius == null && tintAlpha == null) {
                mat.copy(blurRadius = 3.dp)
            } else {
                mat.copy(
                    blurRadius = blurRadius ?: 3.dp,
                    first = mat.first.copy(
                        color = MiuixTheme.colorScheme.surfaceContainer.copy(alpha = tintAlpha ?: GlassTokens.CardTintAlpha),
                    ),
                )
            }
        }
    }
    return visuals.copy(style = capsuleStyle, material = capsuleMaterial)
}