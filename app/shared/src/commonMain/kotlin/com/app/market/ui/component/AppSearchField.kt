package com.app.market.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import com.app.market.ui.theme.isGlassMode
import top.yukonga.miuix.kmp.basic.InputField
import top.yukonga.miuix.kmp.blur.layerBackdrop
import top.yukonga.miuix.kmp.blur.rememberLayerBackdrop
import top.yukonga.miuix.kmp.glass.GlassSearchOverlayDefaults
import top.yukonga.miuix.kmp.glass.glassPanel
import top.yukonga.miuix.kmp.material.GlassShape
import top.yukonga.miuix.kmp.material.GlassStyles
import top.yukonga.miuix.kmp.theme.LocalContentColor
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun SearchGlassRow(content: @Composable RowScope.(surface: Modifier) -> Unit) {
    if (isGlassMode()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            content(Modifier.backgroundCapsuleMaterial())
        }
        return
    }
    val colors = MiuixTheme.colorScheme
    val shape = GlassShape(GlassSearchOverlayDefaults.BarHeight / 2)
    Box(Modifier.fillMaxWidth()) {
        val backdrop = LocalPageGlassBackdrop.current ?: run {
            // 纯色只供玻璃采样，不在搜索框与取消按钮背后铺满整行。
            val surface = rememberLayerBackdrop(onDrawUnderlay = { drawRect(colors.background) })
            Spacer(Modifier.matchParentSize().layerBackdrop(surface))
            surface
        }
        val surface = Modifier.glassPanel(
            backdrop = backdrop,
            shape = shape,
            style = GlassStyles.BionicMediumRegular,
            material = GlassSearchOverlayDefaults.material(),
            stroke = GlassSearchOverlayDefaults.stroke(),
            shadow = GlassSearchOverlayDefaults.shadow(),
            shading = false,
            fallback = Modifier.clip(shape).background(colors.surfaceContainerHigh),
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            content(surface)
        }
    }
}

@Composable
internal fun AppSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: (String) -> Unit,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    glassSurface: Modifier? = null,
    plainBackgroundColor: Color = MiuixTheme.colorScheme.surfaceContainerHigh,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
    trailingIcon: @Composable (() -> Unit)? = null,
) {
    val glass = glassSurface != null || isGlassMode()
    val colors = MiuixTheme.colorScheme
    MiuixTheme(
        colors = if (glass) colors.copy(onSurfaceContainerHigh = colors.onSurface) else colors,
    ) {
        CompositionLocalProvider(LocalContentColor provides MiuixTheme.colorScheme.onSurface) {
            InputField(
                query = query,
                onQueryChange = onQueryChange,
                onSearch = onSearch,
                expanded = expanded,
                onExpandedChange = onExpandedChange,
                label = label,
                trailingIcon = trailingIcon,
                interactionSource = interactionSource,
                color = if (glass) Color.Transparent else plainBackgroundColor,
                modifier = modifier.then(glassSurface ?: Modifier.backgroundCapsuleMaterial()),
            )
        }
    }
}
