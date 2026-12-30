package com.app.market.ui.component

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Checkbox

@Composable
internal fun DialogSelectionRow(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    checkboxAtEnd: Boolean = false,
    content: @Composable RowScope.() -> Unit,
) {
    val interactions = remember { MutableInteractionSource() }
    val haptics = LocalHapticFeedback.current
    val checkbox: @Composable () -> Unit = {
        Checkbox(
            state = if (checked) ToggleableState.On else ToggleableState.Off,
            onClick = null,
            modifier = Modifier.size(40.dp).clip(CircleShape).indication(interactions, LocalIndication.current),
        )
    }
    Row(
        modifier = modifier.fillMaxWidth().toggleable(
            value = checked,
            interactionSource = interactions,
            indication = null,
            role = Role.Checkbox,
            onValueChange = { enabled ->
                onCheckedChange(enabled)
                haptics.performHapticFeedback(if (enabled) HapticFeedbackType.ToggleOn else HapticFeedbackType.ToggleOff)
            },
        ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (!checkboxAtEnd) checkbox()
        content()
        if (checkboxAtEnd) checkbox()
    }
}
