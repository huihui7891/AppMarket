package com.app.market.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 玻璃（背景模式）统一入口。
 *
 * 所有「是否背景模式」的判断都从这里走，组件内不再直接写
 * `LocalAppBackgroundImage.current != null`。
 * 数值（透明度等）集中在 [GlassTokens]，不在各组件里硬编码。
 */
@Composable
fun isGlassMode(): Boolean = LocalAppBackgroundImage.current != null

/** 背景模式下的统一数值。修改外观只改这里。 */
object GlassTokens {
    /** iOS 风格清透胶囊：保留纹理，折射集中在边缘。 */
    val CapsuleBlurRadius = 4.dp
    val CardBlurRadius = 8.dp
    val RefractionHeight = 12.dp
    val RefractionAmount = 24.dp
    /** 卡片表面染色透明度（surfaceContainer）。 */
    const val CardTintAlpha = 0.12f
    /** 弹窗底色染色透明度：比卡片更实，让玻璃底色可见但不遮挡背景。 */
    const val DialogTintAlpha = 0.30f
    /** 中性轨道（如开关关闭态）透明度（onSurface）。 */
    const val NeutralTrackAlpha = 0.16f
    /** 强调填充（主色/安装绿/更新蓝）透明度。 */
    const val AccentFillAlpha = 0.65f
    /** 中性填充（次要按钮灰）透明度：与强调填充一致，蓝色透多少灰色就透多少。 */
    const val NeutralFillAlpha = AccentFillAlpha
    /** 胶囊/页签表面透明度：规则玻璃底栏用较实的中性底色压住背景。 */
    const val CapsuleSurfaceAlpha = 0.4f
}

/** 卡片的玻璃表面染色。 */
@Composable
fun glassCardTint(): Color = MiuixTheme.colorScheme.surfaceContainer.copy(alpha = GlassTokens.CardTintAlpha)

/** 强调填充色（主色半透明），用于玻璃模式下的按钮底色。 */
@Composable
fun glassAccentFill(base: Color = MiuixTheme.colorScheme.primary): Color =
    base.copy(alpha = GlassTokens.AccentFillAlpha)

/** 中性轨道色（onSurface 半透明），用于玻璃模式下的关闭态。 */
@Composable
fun glassNeutralTrack(): Color =
    MiuixTheme.colorScheme.onSurface.copy(alpha = GlassTokens.NeutralTrackAlpha)

/**
 * 中性填充灰（真正的灰色，不是 onSurface 前景色），用于玻璃模式下「取消 / 另存」等次要按钮底色。
 * 深色主题用深灰、浅色主题用浅灰——这是用户确认过的灰色；单一中灰在高透明下会泛白/泛黑。
 * 透明度与 [glassAccentFill] 一致：蓝色透多少，灰色就透多少。
 */
private val NeutralFillGrayDark = Color(0xFF4A4A4F)
private val NeutralFillGrayLight = Color(0xFFB8B8BD)

@Composable
fun glassNeutralSolid(): Color =
    (if (isSystemInDarkTheme()) NeutralFillGrayDark else NeutralFillGrayLight)
        .copy(alpha = GlassTokens.NeutralFillAlpha)
