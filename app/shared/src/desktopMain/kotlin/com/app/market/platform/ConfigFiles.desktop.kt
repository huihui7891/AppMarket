package com.app.market.platform

import androidx.compose.runtime.Composable
import java.awt.FileDialog
import java.awt.Frame
import java.io.File

private fun chooseFile(mode: Int, fileName: String? = null, onSelected: (File) -> Unit) {
    val dialog = FileDialog(null as Frame?, "AppMarket", mode)
    try {
        if (fileName != null) dialog.file = fileName
        dialog.isVisible = true
        dialog.file?.let { onSelected(File(dialog.directory, it)) }
    } finally {
        dialog.dispose()
    }
}

@Composable
internal actual fun rememberJsonDestination(fileName: String, onSelected: ((String) -> Unit) -> Unit): () -> Unit = {
    chooseFile(FileDialog.SAVE, fileName) { file -> onSelected { json -> file.writeText(json) } }
}

@Composable
internal actual fun rememberJsonSource(onSelected: (() -> String) -> Unit): () -> Unit = {
    chooseFile(FileDialog.LOAD) { file -> onSelected { file.readText() } }
}
