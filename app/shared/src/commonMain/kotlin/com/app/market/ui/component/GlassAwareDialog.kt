package com.app.market.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.app.market.ui.theme.LocalAppBackgroundImage
import com.app.market.ui.theme.LocalLiquidBottomBarStyle
import com.app.market.ui.theme.PopupTheme
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogDefaults
import top.yukonga.miuix.kmp.window.WindowDialog

/** 当前内容是否在统一弹窗的玻璃作用域内：背景模式 true，无背景 false。 */
val LocalDialogGlassScope = staticCompositionLocalOf { false }

/**
 * 全应用统一弹窗容器：无背景走标准 Miuix [WindowDialog] 并套 PopupTheme；
 * 有背景走 root-hosted Miuix [GlassDialog]，**不套 PopupTheme**（否则不透明 surface
 * 会把玻璃盖成实色 miuix 面板），并采样弹窗 backdrop。向下提供玻璃作用域与弹窗
 * backdrop，让弹窗内所有按钮/输入框/卡片自动接入同一套液态玻璃材质。
 */
@Composable
fun GlassAwareDialog(
    show: Boolean,
    title: String? = null,
    summary: String? = null,
    onDismissRequest: () -> Unit,
    modifier: Modifier = Modifier,
    insideMargin: DpSize? = null,
    content: @Composable () -> Unit,
) {
    val glass = LocalAppBackgroundImage.current != null
    if (!glass) {
        // 无背景：保持原行为，PopupTheme + WindowDialog。
        PopupTheme {
            WindowDialogBody(
                show, title, summary, onDismissRequest, modifier, insideMargin, content,
            )
        }
    } else {
        // 背景模式：直接用外层 MiuixTheme，不套不透明 PopupTheme，让玻璃生效。
        val dialogBackdrop = LocalPopupGlassBackdrop.current ?: LocalPageGlassBackdrop.current
        // iOS 底栏用 App 统一 dialog 材质（更实染色）；OS4 保留库 Bionic 默认材质。
        val dialogMaterial = if (LocalLiquidBottomBarStyle.current == "os4") {
            GlassDialogDefaults.material()
        } else {
            glassDialogMaterial()
        }
        val scopedContent: @Composable () -> Unit = {
            CompositionLocalProvider(
                LocalDialogGlassScope provides true,
                LocalPopupGlassBackdrop provides dialogBackdrop,
                content = content,
            )
        }
        GlassDialog(
            show = show,
            title = title,
            summary = summary,
            onDismissRequest = onDismissRequest,
            modifier = modifier,
            backdrop = dialogBackdrop,
            material = dialogMaterial,
            renderInRootScaffold = true,
            insideMargin = insideMargin ?: DpSize(24.dp, 24.dp),
            content = scopedContent,
        )
    }
}

@Composable
private fun WindowDialogBody(
    show: Boolean,
    title: String?,
    summary: String?,
    onDismissRequest: () -> Unit,
    modifier: Modifier,
    insideMargin: DpSize?,
    content: @Composable () -> Unit,
) {
    val scopedContent: @Composable () -> Unit = {
        CompositionLocalProvider(LocalDialogGlassScope provides false, content = content)
    }
    if (insideMargin == null) {
        WindowDialog(
            show = show,
            title = title,
            summary = summary,
            onDismissRequest = onDismissRequest,
            modifier = modifier,
            content = scopedContent,
        )
    } else {
        WindowDialog(
            show = show,
            title = title,
            summary = summary,
            onDismissRequest = onDismissRequest,
            modifier = modifier,
            insideMargin = insideMargin,
            content = scopedContent,
        )
    }
}