package com.app.market.ui.component

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.app.market.resources.Res
import com.app.market.resources.cancel
import com.app.market.resources.confirm
import com.app.market.resources.reset_default
import com.app.market.resources.theme_page_scale
import com.app.market.resources.theme_page_scale_range
import com.app.market.i18n.appStringResource as stringResource
import top.yukonga.miuix.kmp.basic.Text
import com.app.market.ui.component.AppTextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun ScaleDialog(
    show: Boolean,
    onDismissRequest: () -> Unit,
    scaleProvider: () -> Float,
    onScaleChange: (Float) -> Unit,
    title: String? = null,
    summary: String? = null,
    range: IntRange = 80..110,
    suffix: String = "%",
    valueFactor: Float = 100f,
    resetValue: Float? = null,
    resetLabel: String? = null,
) {
    GlassAwareDialog(
        show = show,
        title = title ?: stringResource(Res.string.theme_page_scale),
        summary = summary ?: stringResource(Res.string.theme_page_scale_range),
        onDismissRequest = onDismissRequest,
    ) {
        var text by remember(show) { mutableStateOf((scaleProvider() * valueFactor).toInt().toString()) }
        AppTextField(
            modifier = Modifier.padding(bottom = 16.dp),
            value = text,
            maxLines = 1,
            trailingIcon = {
                Text(
                    text = suffix,
                    modifier = Modifier.padding(horizontal = 16.dp),
                    color = MiuixTheme.colorScheme.onSurfaceVariantActions,
                )
            },
            onValueChange = { newValue ->
                if (newValue.isEmpty() || newValue.all(Char::isDigit)) text = newValue
            },
        )
        DialogActions(
            secondaryText = resetValue?.let { resetLabel ?: stringResource(Res.string.reset_default) } ?: stringResource(Res.string.cancel),
            onSecondary = {
                if (resetValue != null) onScaleChange(resetValue)
                onDismissRequest()
            },
            primaryText = stringResource(Res.string.confirm),
            onPrimary = {
                val value = text.toIntOrNull()?.coerceIn(range.first, range.last)
                    ?: (scaleProvider() * valueFactor).toInt()
                onScaleChange(value / valueFactor)
                onDismissRequest()
            },
        )
    }
}