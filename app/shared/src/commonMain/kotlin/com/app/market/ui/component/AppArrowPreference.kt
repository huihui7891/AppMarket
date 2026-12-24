package com.app.market.ui.component

import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import top.yukonga.miuix.kmp.preference.ArrowPreference as MiuixArrowPreference

/** App-level entry point for the Miuix OS4 arrow preference row. */
@Composable
fun AppArrowPreference(
    title: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    summary: String? = null,
    startAction: @Composable (() -> Unit)? = null,
    endActions: @Composable RowScope.() -> Unit = {},
) {
    MiuixArrowPreference(
        title = title,
        onClick = onClick,
        modifier = modifier,
        summary = summary,
        startAction = startAction,
        endActions = endActions,
    )
}
