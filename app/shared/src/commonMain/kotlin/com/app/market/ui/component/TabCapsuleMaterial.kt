package com.app.market.ui.component

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import top.yukonga.miuix.kmp.glass.GlassScrollableTabRow
import top.yukonga.miuix.kmp.glass.GlassTabRow
import top.yukonga.miuix.kmp.glass.GlassTabRowDefaults
import top.yukonga.miuix.kmp.material.GlassDefaults

@Composable
internal fun AppCapsuleTabs(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    scrollable: Boolean,
    modifier: Modifier = Modifier,
) {
    val backdrop = LocalPageGlassBackdrop.current
    val visuals = if (backdrop != null) imageBackgroundCapsuleVisuals() else null
    val style = visuals?.style ?: GlassDefaults.Style
    // OS4 的 material 为空，由 Bionic 样式提供模糊。
    val material = if (visuals == null) GlassTabRowDefaults.material() else visuals.material
    if (scrollable) {
        GlassScrollableTabRow(
            tabs = tabs,
            selectedIndex = selectedIndex,
            onSelect = onSelect,
            backdrop = backdrop,
            modifier = modifier.fillMaxWidth(),
            style = style,
            material = material,
        )
    } else {
        GlassTabRow(
            tabs = tabs,
            selectedIndex = selectedIndex,
            onSelect = onSelect,
            backdrop = backdrop,
            modifier = modifier.fillMaxWidth(),
            style = style,
            material = material,
        )
    }
}
