package com.app.market.platform

import androidx.compose.runtime.Composable

@Composable
internal expect fun rememberJsonDestination(fileName: String = "AppMarket.json", onSelected: ((String) -> Unit) -> Unit): () -> Unit

@Composable
internal expect fun rememberJsonSource(onSelected: (() -> String) -> Unit): () -> Unit
