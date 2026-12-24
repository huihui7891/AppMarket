package com.app.market.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.app.market.ui.theme.LocalAppBackgroundImage
import top.yukonga.miuix.kmp.blur.Backdrop

val LocalPageGlassBackdrop = staticCompositionLocalOf<Backdrop?> { null }
/** Root-hosted overlays sample the page; inline materials must use [LocalPageGlassBackdrop]. */
val LocalPopupGlassBackdrop = staticCompositionLocalOf<Backdrop?> { null }

/** iOS 材质沿用底栏的 vibrancy、4dp 模糊与 24dp 折射；OS4 沿用 Bionic 预设。 */
@Composable
fun Modifier.backgroundCardMaterial(topRadius: Dp = 16.dp, bottomRadius: Dp = topRadius, segmented: Boolean = false): Modifier {
    if (LocalAppBackgroundImage.current == null) return this
    return imageBackgroundCard(topRadius, bottomRadius, segmented)
}