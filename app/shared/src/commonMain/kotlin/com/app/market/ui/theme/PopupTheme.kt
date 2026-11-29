package com.app.market.ui.theme

import androidx.compose.runtime.Composable

/**
 * 弹窗主题的薄封装：无背景时保持标准 Miuix；背景模式下**不能**把 surface/background
 * 改成不透明实色，否则 root popupHost 里的 GlassDialog 会被盖成纯色 Miuix 面板。
 * 玻璃材质由 GlassDialog 自己按 backdrop 绘制，这里只保留原色。
 */
@Composable
fun PopupTheme(content: @Composable () -> Unit) {
    content()
}