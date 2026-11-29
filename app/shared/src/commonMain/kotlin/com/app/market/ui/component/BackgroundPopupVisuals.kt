package com.app.market.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.app.market.ui.theme.LocalAppBackgroundImage
import top.yukonga.miuix.kmp.glass.GlassPopupVisuals
import androidx.compose.ui.Modifier

/**
 * 下拉弹窗的外观入口。弹窗定位与 arc 动画始终来自 miuix，这里只决定材质。
 * 背景模式与无背景模式分开写，互不影响。
 */
@Composable
fun backgroundAwarePopupVisuals(isDark: Boolean): GlassPopupVisuals =
    if (LocalAppBackgroundImage.current == null) {
        noBackgroundPopupVisuals(isDark)
    } else {
        liquidCapsulePopupVisuals(isDark)
    }

/** 与主题下拉共用完整的 miuix 玻璃参数；仅背景模式下调用。 */
@Composable
fun Modifier.backgroundCapsuleMaterial(): Modifier = backgroundCapsuleMaterial(LocalPageGlassBackdrop.current)

@Composable
fun Modifier.backgroundCapsuleMaterial(
    backdrop: top.yukonga.miuix.kmp.blur.Backdrop?,
    cornerRadius: androidx.compose.ui.unit.Dp = 50.dp,
    showShadow: Boolean = true,
): Modifier {
    if (LocalAppBackgroundImage.current == null) return this
    return imageBackgroundCapsule(backdrop, cornerRadius, showShadow)
}