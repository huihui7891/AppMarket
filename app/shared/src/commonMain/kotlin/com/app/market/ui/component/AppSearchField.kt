package com.app.market.ui.component

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import com.app.market.ui.theme.isGlassMode
import top.yukonga.miuix.kmp.basic.InputField
import top.yukonga.miuix.kmp.theme.LocalContentColor
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun AppSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onSearch: (String) -> Unit,
    expanded: Boolean,
    onExpandedChange: (Boolean) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    plainBackgroundColor: Color = MiuixTheme.colorScheme.surfaceContainerHigh,
    interactionSource: MutableInteractionSource = remember { MutableInteractionSource() },
) {
    val glass = isGlassMode()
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
                interactionSource = interactionSource,
                color = if (glass) Color.Transparent else plainBackgroundColor,
                modifier = modifier.backgroundCapsuleMaterial(),
            )
        }
    }
}
