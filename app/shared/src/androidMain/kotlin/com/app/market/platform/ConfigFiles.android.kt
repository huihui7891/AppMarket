package com.app.market.platform

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts.CreateDocument
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext

@Composable
internal actual fun rememberJsonDestination(fileName: String, onSelected: ((String) -> Unit) -> Unit): () -> Unit {
    val resolver = LocalContext.current.contentResolver
    val launcher = rememberLauncherForActivityResult(CreateDocument("application/json")) { uri ->
        if (uri != null) onSelected { json ->
            checkNotNull(resolver.openOutputStream(uri, "wt")).bufferedWriter().use { it.write(json) }
        }
    }
    return { launcher.launch(fileName) }
}

@Composable
internal actual fun rememberJsonSource(onSelected: (() -> String) -> Unit): () -> Unit {
    val resolver = LocalContext.current.contentResolver
    val launcher = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) onSelected {
            checkNotNull(resolver.openInputStream(uri)).bufferedReader().use { it.readText() }
        }
    }
    return { launcher.launch(arrayOf("application/json", "text/json", "text/plain")) }
}
