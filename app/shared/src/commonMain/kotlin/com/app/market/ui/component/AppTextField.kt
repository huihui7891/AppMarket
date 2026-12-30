package com.app.market.ui.component

import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.VisualTransformation
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.glass.GlassTextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** App-level entry point for the Miuix OS4 text field surface. */
@Composable
fun AppTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    label: String? = null,
    enabled: Boolean = true,
    readOnly: Boolean = false,
    singleLine: Boolean = false,
    maxLines: Int = Int.MAX_VALUE,
    useLabelAsPlaceholder: Boolean = false,
    textStyle: TextStyle = MiuixTheme.textStyles.body1,
    cursorBrush: Brush = SolidColor(MiuixTheme.colorScheme.primary),
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    visualTransformation: VisualTransformation = VisualTransformation.None,
    trailingIcon: (@Composable (() -> Unit))? = null,
) {
    if (LocalOs4Overlay.current) {
        GlassTextField(
            value = value,
            onValueChange = onValueChange,
            modifier = modifier,
            label = label.orEmpty(),
            enabled = enabled,
            readOnly = readOnly,
            singleLine = singleLine,
            maxLines = maxLines,
            useLabelAsPlaceholder = useLabelAsPlaceholder,
            textStyle = textStyle,
            cursorBrush = cursorBrush,
            keyboardOptions = keyboardOptions,
            visualTransformation = visualTransformation,
            trailingIcon = trailingIcon,
        )
        return
    }
    TextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.textFieldCapsuleMaterial(),
        label = label.orEmpty(),
        enabled = enabled,
        readOnly = readOnly,
        singleLine = singleLine,
        maxLines = maxLines,
        useLabelAsPlaceholder = useLabelAsPlaceholder,
        textStyle = textStyle,
        cursorBrush = cursorBrush,
        keyboardOptions = keyboardOptions,
        visualTransformation = visualTransformation,
        trailingIcon = trailingIcon,
        colors = backgroundAwareTextFieldColors(),
    )
}
