package com.app.market.ui.component

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import top.yukonga.miuix.kmp.preference.RadioButtonLocation
import top.yukonga.miuix.kmp.preference.RadioButtonPreference as MiuixRadioButtonPreference

/** App-level entry point for the Miuix OS4 radio preference row. */
@Composable
fun AppRadioButtonPreference(
    title: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    insideMargin: PaddingValues? = null,
) {
    if (insideMargin == null) {
        MiuixRadioButtonPreference(
            title = title,
            summary = summary,
            selected = selected,
            onClick = onClick,
            modifier = modifier,
            radioButtonLocation = RadioButtonLocation.End,
        )
    } else {
        MiuixRadioButtonPreference(
            title = title,
            summary = summary,
            selected = selected,
            onClick = onClick,
            modifier = modifier,
            radioButtonLocation = RadioButtonLocation.End,
            insideMargin = insideMargin,
        )
    }
}
