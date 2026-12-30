package com.app.market.ui.screen

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.app.market.domain.repository.ConfigBackup
import com.app.market.domain.repository.ConfigRestore
import com.app.market.i18n.appStringResource as stringResource
import com.app.market.platform.UiPlatform
import com.app.market.platform.rememberJsonDestination
import com.app.market.platform.rememberJsonSource
import com.app.market.resources.Res
import com.app.market.resources.cancel
import com.app.market.resources.export_config
import com.app.market.resources.import_config
import com.app.market.resources.import_error
import com.app.market.resources.import_preview
import com.app.market.resources.import_success
import com.app.market.resources.restore
import com.app.market.resources.save_error
import com.app.market.resources.saved
import com.app.market.ui.component.AppArrowPreference
import com.app.market.ui.component.DialogActions
import com.app.market.ui.component.GlassAwareDialog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

@Composable
internal fun ConfigBackupPreferences() {
    val scope = rememberCoroutineScope()
    val backup = koinInject<ConfigBackup>()
    val platform = koinInject<UiPlatform>()
    val saved = stringResource(Res.string.saved)
    val saveError = stringResource(Res.string.save_error)
    val importError = stringResource(Res.string.import_error)
    val restored = stringResource(Res.string.import_success)
    var pending by remember { mutableStateOf<ConfigRestore?>(null) }
    var busy by remember { mutableStateOf(false) }

    fun runTask(failure: String, action: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                platform.showToast(failure)
            } finally {
                busy = false
            }
        }
    }

    val export = rememberJsonDestination { write ->
        runTask(saveError) {
            withContext(Dispatchers.IO) { write(backup.exportJson()) }
            platform.showToast(saved)
        }
    }
    val select = rememberJsonSource { read ->
        runTask(importError) {
            pending = withContext(Dispatchers.IO) { backup.prepareRestore(read()) }
        }
    }
    AppArrowPreference(title = stringResource(Res.string.export_config), onClick = { if (!busy) export() })
    AppArrowPreference(title = stringResource(Res.string.import_config), onClick = { if (!busy) select() })
    pending?.let { preview ->
        GlassAwareDialog(
            show = true,
            title = stringResource(Res.string.import_config),
            summary = stringResource(Res.string.import_preview, preview.count),
            onDismissRequest = { pending = null },
        ) {
            DialogActions(
                secondaryText = stringResource(Res.string.cancel),
                onSecondary = { pending = null },
                primaryText = stringResource(Res.string.restore),
                onPrimary = {
                    pending = null
                    runTask(saveError) {
                        withContext(Dispatchers.IO) { preview.apply() }
                        platform.showToast(restored)
                    }
                },
            )
        }
    }
}
