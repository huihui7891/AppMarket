package com.app.market.ui.component

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.app.market.ui.theme.isGlassMode
import top.yukonga.miuix.kmp.glass.GlassDialog
import top.yukonga.miuix.kmp.glass.GlassDialogDefaults

/** 壁纸弹层使用专属液态胶囊；普通模式只在 OS4 弹层内切换输入框和卡片。 */
val LocalDialogGlassScope = staticCompositionLocalOf { false }
internal val LocalOs4Overlay = staticCompositionLocalOf { false }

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
    val wallpaper = isGlassMode()
    val backdrop = LocalPopupGlassBackdrop.current ?: LocalPageGlassBackdrop.current
    GlassDialog(
        show = show,
        title = title,
        summary = summary,
        onDismissRequest = onDismissRequest,
        modifier = modifier,
        backdrop = backdrop,
        material = if (wallpaper) glassDialogMaterial() else GlassDialogDefaults.material(),
        renderInRootScaffold = true,
        insideMargin = insideMargin ?: DpSize(24.dp, 24.dp),
    ) {
        CompositionLocalProvider(
            LocalDialogGlassScope provides wallpaper,
            LocalOs4Overlay provides !wallpaper,
            LocalPageGlassBackdrop provides if (wallpaper) backdrop else LocalPageGlassBackdrop.current,
            content = content,
        )
    }
}
