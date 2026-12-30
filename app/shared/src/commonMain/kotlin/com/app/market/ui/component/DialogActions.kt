package com.app.market.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.app.market.ui.theme.glassAccentFill
import com.app.market.ui.theme.glassNeutralSolid
import com.app.market.ui.theme.isGlassMode
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.glass.GlassDialogButton
import top.yukonga.miuix.kmp.glass.GlassDialogButtonRole
import top.yukonga.miuix.kmp.theme.LocalContentColor
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
internal fun DialogActionButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    primary: Boolean = false,
) {
    if (isGlassMode()) {
        AppButton(
            text = text,
            onClick = onClick,
            modifier = modifier,
            enabled = enabled,
            cornerRadius = 100.dp,
            minHeight = 40.dp,
            insideMargin = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
            colors = ButtonDefaults.buttonColors(
                color = if (primary) glassAccentFill() else glassNeutralSolid(),
                contentColor = if (primary) ButtonDefaults.buttonColorsPrimary().contentColor else ButtonDefaults.buttonColors().contentColor,
            ),
            glassCapsule = true,
            glassPreserveContainer = true,
            glassCornerRadius = 50.dp,
            glassShowShadow = false,
        )
        return
    }
    GlassDialogButton(
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        role = if (primary) GlassDialogButtonRole.Primary else GlassDialogButtonRole.Normal,
        insideMargin = PaddingValues(horizontal = 12.dp),
    ) {
        AppButtonText(
            text = text,
            color = LocalContentColor.current,
            textAlign = TextAlign.Center,
            textStyle = MiuixTheme.textStyles.button,
        )
    }
}

@Composable
fun DialogActions(
    secondaryText: String,
    onSecondary: () -> Unit,
    primaryText: String,
    onPrimary: () -> Unit,
    secondaryEnabled: Boolean = true,
    primaryEnabled: Boolean = true,
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(if (isGlassMode()) 16.dp else 12.dp)) {
        DialogActionButton(secondaryText, onSecondary, Modifier.weight(1f), enabled = secondaryEnabled)
        DialogActionButton(primaryText, onPrimary, Modifier.weight(1f), enabled = primaryEnabled, primary = true)
    }
}
