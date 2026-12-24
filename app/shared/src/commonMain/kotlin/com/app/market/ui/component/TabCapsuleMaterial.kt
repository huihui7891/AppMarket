package com.app.market.ui.component

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.ui.unit.dp
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassSegmentedTabRow
import top.yukonga.miuix.kmp.glass.GlassScrollableTabRow
import top.yukonga.miuix.kmp.glass.GlassTabRow
import top.yukonga.miuix.kmp.glass.GlassTabRowDefaults
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.theme.MiuixTheme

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
            stroke = GlassTabRowDefaults.stroke(),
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
            stroke = GlassTabRowDefaults.stroke(),
            material = material,
        )
    }
}

@Composable
internal fun AppSegmentedCapsuleTabs(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pageBackdrop = LocalPageGlassBackdrop.current
    Box(modifier.fillMaxWidth()) {
        if (pageBackdrop != null) {
            val visuals = imageBackgroundCapsuleVisuals()
            GlassSegmentedTabRow(
                tabs = tabs,
                selectedIndex = selectedIndex,
                onSelect = onSelect,
                backdrop = pageBackdrop,
                style = visuals.style,
                material = visuals.material,
                trackColor = Color.Transparent,
                surfaceAlpha = 1f,
                modifier = Modifier.fillMaxWidth(),
            )
        } else {
            val surface = rememberLayerBackdrop(backgroundColor = MiuixTheme.colorScheme.surface)
            Spacer(Modifier.matchParentSize().layerBackdrop(surface))
            GlassSegmentedTabRow(
                tabs = tabs,
                selectedIndex = selectedIndex,
                onSelect = onSelect,
                backdrop = surface,
                surfaceAlpha = 0f,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
internal fun AppSelectionCapsuleTabs(
    tabs: List<String>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = MiuixTheme.colorScheme
    val pageBackdrop = LocalPageGlassBackdrop.current
    val visuals = if (pageBackdrop != null) imageBackgroundCapsuleVisuals() else null
    Box(modifier.fillMaxWidth()) {
        val surfaceBackdrop = if (pageBackdrop == null && top.yukonga.miuix.kmp.material.isRuntimeShaderSupported()) {
            rememberLayerBackdrop(backgroundColor = colors.surface)
        } else null
        if (surfaceBackdrop != null) {
            Spacer(Modifier.matchParentSize().layerBackdrop(surfaceBackdrop))
        }
        GlassScrollableTabRow(
            tabs = tabs,
            selectedIndex = selectedIndex,
            onSelect = onSelect,
            backdrop = pageBackdrop ?: surfaceBackdrop,
            modifier = Modifier.fillMaxWidth(),
            style = visuals?.style ?: GlassDefaults.style(colors.background.luminance() < 0.5f),
            material = if (visuals == null) GlassTabRowDefaults.material() else visuals.material,
            colors = GlassTabRowDefaults.primaryColors(selectedContainerColor = colors.primary),
            tabGap = 8.dp,
            minTabWidth = GlassTabRowDefaults.Height,
        )
    }
}
