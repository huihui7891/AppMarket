package com.app.market.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.dp
import com.app.market.ui.theme.LocalAppBackgroundImage
import top.yukonga.miuix.kmp.basic.TextFieldDefaults
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 全局输入框统一圆角：与 AI 翻译提示词输入框一致（18.dp，无投影）。搜索页输入框除外。 */
internal val TextFieldCapsuleRadius = 18.dp

/**
 * 非搜索页输入框的统一胶囊材质：固定 18.dp 圆角、无投影。
 * 有背景走液态玻璃；输入框比普通胶囊用更强模糊/更实染色，压住背景纹理避免过透。
 * 无背景原样返回标准 Miuix 输入框。
 *
 * 页面内联材质只能用 image-only 的 [LocalPageGlassBackdrop]；
 * 绝不能采样包含页面自身的 [LocalPopupGlassBackdrop]，否则反馈采样会在组合期闪退。
 */
@Composable
internal fun Modifier.textFieldCapsuleMaterial(): Modifier =
    if (LocalAppBackgroundImage.current == null) {
        this
    } else {
        imageBackgroundCapsule(
            backdrop = LocalPageGlassBackdrop.current,
            cornerRadius = TextFieldCapsuleRadius,
            showShadow = false,
            blurRadius = TextFieldBlurRadius,
            tintAlpha = TextFieldTintAlpha,
        )
    }

/** 输入框专用材质强度：模糊更狠、染色更实，解决"太透看不清"。 */
private val TextFieldBlurRadius = 12.dp
private const val TextFieldTintAlpha = 0.28f

/** Text-field colors shared by all background-aware screens. */
@Composable
internal fun backgroundAwareTextFieldColors() =
    if (LocalAppBackgroundImage.current != null) {
        TextFieldDefaults.textFieldColors(
            backgroundColor = Color.Transparent,
            borderColor = Color.Transparent,
            labelColor = if (MiuixTheme.colorScheme.onBackground.luminance() > 0.5f) Color.White else Color.Black,
        )
    } else {
        TextFieldDefaults.textFieldColors()
    }

/** Detail titles use the same contrast rule as scaffold section titles. */
@Composable
internal fun backgroundAwareSectionTitleColor(): Color =
    if (LocalAppBackgroundImage.current != null) {
        if (MiuixTheme.colorScheme.onBackground.luminance() > 0.5f) Color.White else Color.Black
    } else {
        MiuixTheme.colorScheme.onBackgroundVariant
    }