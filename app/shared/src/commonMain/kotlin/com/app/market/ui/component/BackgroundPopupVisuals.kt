package com.app.market.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.app.market.ui.theme.LocalAppBackgroundImage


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