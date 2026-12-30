package com.app.market.ui.screen

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import com.app.market.domain.repository.FavoriteApp
import com.app.market.domain.repository.FavoritesRepository
import com.app.market.domain.repository.MarketSourceRepository
import com.app.market.domain.repository.UpdatePreferencesRepository
import com.app.market.i18n.appGetString
import com.app.market.i18n.appStringResource
import com.app.market.platform.UiPlatform
import com.app.market.platform.rememberJsonDestination
import com.app.market.platform.rememberJsonSource
import com.app.market.resources.Res
import com.app.market.resources.cancel
import com.app.market.resources.confirm
import com.app.market.resources.error_copied
import com.app.market.resources.favorite_remove
import com.app.market.resources.favorites
import com.app.market.resources.favorites_empty
import com.app.market.resources.favorites_export
import com.app.market.resources.favorites_export_clipboard
import com.app.market.resources.favorites_export_file
import com.app.market.resources.favorites_export_title
import com.app.market.resources.favorites_import_clipboard
import com.app.market.resources.favorites_import_error
import com.app.market.resources.favorites_import_file
import com.app.market.resources.favorites_imported
import com.app.market.resources.favorites_select_required
import com.app.market.resources.multi_select_all
import com.app.market.resources.save_error
import com.app.market.resources.saved
import com.app.market.ui.component.AppIconDropdownMenu
import com.app.market.ui.component.AppIcons
import com.app.market.ui.component.CardSegmentContainer
import com.app.market.ui.component.DialogActions
import com.app.market.ui.component.DialogSelectionRow
import com.app.market.ui.component.GlassAwareDialog
import com.app.market.ui.component.GlassTopAppBarIconButton
import com.app.market.ui.component.HistoryRecordRow
import com.app.market.ui.component.MarketScaffold
import com.app.market.ui.component.PageVerticalPadding
import com.app.market.ui.component.TopRightSelectAllButton
import com.app.market.ui.theme.PopupTheme
import com.app.market.ui.util.appSourceBrandColor
import com.app.market.ui.util.appSourceLabel
import com.app.market.viewmodel.loadFavoriteIcon
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject
import top.yukonga.miuix.kmp.basic.Checkbox
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
fun FavoritesScreen(onBack: () -> Unit, onOpen: (FavoriteApp) -> Unit) {
    val repository = koinInject<FavoritesRepository>()
    val sources = koinInject<MarketSourceRepository>()
    val prefs = koinInject<UpdatePreferencesRepository>()
    val icons = remember { mutableMapOf<FavoriteApp, String>() }
    val platform = koinInject<UiPlatform>()
    val scope = rememberCoroutineScope()
    val saveError = appStringResource(Res.string.save_error)
    val importError = appStringResource(Res.string.favorites_import_error)
    val empty = appStringResource(Res.string.favorites_empty)
    val favorites by repository.favorites.collectAsStateWithLifecycle()
    val apps = favorites.orEmpty()
    var selected by remember(apps) { mutableStateOf(emptySet<FavoriteApp>()) }
    val selecting = selected.isNotEmpty()
    val removeLabel = appStringResource(Res.string.favorite_remove)
    var showRemoveDialog by remember(selected) { mutableStateOf(false) }
    var exportToFile by remember { mutableStateOf<Boolean?>(null) }
    var pendingExport by remember { mutableStateOf(emptyList<FavoriteApp>()) }

    fun runTask(error: String, action: suspend () -> Unit) {
        scope.launch {
            try {
                action()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                platform.showToast(error)
            }
        }
    }

    fun importFavorites(read: () -> String) = runTask(importError) {
        val added = withContext(Dispatchers.IO) { repository.importJson(read()) }
        platform.showToast(appGetString(Res.string.favorites_imported, added))
    }
    val openFile = rememberJsonSource(::importFavorites)
    val saveFile = rememberJsonDestination("AppMarket-favorites.json") { write ->
        val chosen = pendingExport
        pendingExport = emptyList()
        runTask(saveError) {
            check(chosen.isNotEmpty())
            withContext(Dispatchers.IO) { write(repository.exportJson(chosen)) }
            platform.showToast(appGetString(Res.string.saved))
        }
    }
    fun export(toFile: Boolean) {
        if (apps.isEmpty()) platform.showToast(empty) else exportToFile = toFile
    }

    NavigationBackHandler(
        state = rememberNavigationEventState(NavigationEventInfo.None),
        isBackEnabled = selecting,
        onBackCompleted = {
            if (showRemoveDialog) showRemoveDialog = false else selected = emptySet()
        },
    )
    val title = appStringResource(Res.string.favorites)
    MarketScaffold(
        title = if (selecting) "$title (${selected.size})" else title,
        onBack = { if (selecting) selected = emptySet() else onBack() },
        actions = {
            if (selecting) {
                val all = selected.size == apps.size
                TopRightSelectAllButton(active = all, onClick = { selected = if (all) emptySet() else apps.toSet() })
                GlassTopAppBarIconButton(onClick = { showRemoveDialog = true }) {
                    Icon(
                        imageVector = AppIcons.Delete,
                        contentDescription = removeLabel,
                        tint = MiuixTheme.colorScheme.onSurface,
                    )
                }
            } else {
                AppIconDropdownMenu(
                    useTopBarButton = true,
                    icon = AppIcons.Add,
                    iconTint = MiuixTheme.colorScheme.onSurface,
                    items = listOf(
                        appStringResource(Res.string.favorites_import_clipboard) to {
                            importFavorites { platform.clipboardText().orEmpty() }
                        },
                        appStringResource(Res.string.favorites_import_file) to openFile,
                        appStringResource(Res.string.favorites_export_clipboard) to { export(false) },
                        appStringResource(Res.string.favorites_export_file) to { export(true) },
                    ),
                )
            }
        },
    ) { padding, scroll ->
        val layoutDirection = LocalLayoutDirection.current
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .scrollEndHaptic()
                .overScrollVertical()
                .nestedScroll(scroll.nestedScrollConnection),
            contentPadding = PaddingValues(
                start = padding.calculateStartPadding(layoutDirection),
                end = padding.calculateEndPadding(layoutDirection),
                top = padding.calculateTopPadding() + PageVerticalPadding,
                bottom = padding.calculateBottomPadding() + PageVerticalPadding,
            ),
        ) {
            if (favorites != null && apps.isEmpty()) {
                item(key = "empty") {
                    Box(Modifier.fillParentMaxSize(), contentAlignment = Alignment.Center) {
                        Text(empty, color = MiuixTheme.colorScheme.onSurfaceVariantSummary)
                    }
                }
            }
            itemsIndexed(apps, key = { _, app -> "${app.source}:${app.appId}:${app.packageName}" }) { index, app ->
                val icon by produceState(icons[app].orEmpty(), app) {
                    if (value.isNotBlank()) return@produceState
                    try {
                        val url = withContext(Dispatchers.Default) {
                            loadFavoriteIcon(app, prefs, sources)
                        }
                        icons[app] = url
                        value = url
                    } catch (e: CancellationException) {
                        throw e
                    } catch (_: Exception) {
                        // 离线时保留首字占位，不影响打开详情和移除收藏。
                    }
                }
                val checked = app in selected
                val toggle = { selected = if (checked) selected - app else selected + app }
                CardSegmentContainer(isFirst = index == 0, isLast = index == apps.lastIndex) {
                    Row(
                        modifier = Modifier.fillMaxWidth().combinedClickable(
                            onClick = { if (selecting) toggle() else onOpen(app) },
                            onLongClick = toggle,
                        ),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        HistoryRecordRow(
                            icon = icon,
                            title = app.displayName.ifBlank { app.packageName },
                            subtitle = app.packageName,
                            time = "",
                            modifier = Modifier.weight(1f),
                            sourceLabel = appSourceLabel(app.source),
                            sourceColor = appSourceBrandColor(app.source),
                        )
                        if (selecting) {
                            Checkbox(
                                state = if (checked) ToggleableState.On else ToggleableState.Off,
                                onClick = toggle,
                                modifier = Modifier.padding(end = 16.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    PopupTheme {
        GlassAwareDialog(
            show = showRemoveDialog,
            title = "$removeLabel (${selected.size})",
            onDismissRequest = { showRemoveDialog = false },
        ) {
            DialogActions(
                secondaryText = appStringResource(Res.string.cancel),
                onSecondary = { showRemoveDialog = false },
                primaryText = appStringResource(Res.string.confirm),
                onPrimary = {
                    val removing = selected
                    showRemoveDialog = false
                    runTask(saveError) { repository.removeFavorites(removing) }
                },
            )
        }
    }

    exportToFile?.let { toFile ->
        FavoritesExportDialog(apps, onDismiss = { exportToFile = null }) { chosen ->
            exportToFile = null
            if (toFile) {
                pendingExport = chosen
                saveFile()
            } else {
                runTask(saveError) {
                    val text = withContext(Dispatchers.Default) { repository.exportJson(chosen) }
                    check(platform.copyText(text))
                    platform.showToast(appGetString(Res.string.error_copied))
                }
            }
        }
    }
}

@Composable
private fun FavoritesExportDialog(
    apps: List<FavoriteApp>,
    onDismiss: () -> Unit,
    onExport: (List<FavoriteApp>) -> Unit,
) {
    var selected by remember(apps) { mutableStateOf(emptySet<FavoriteApp>()) }
    var showError by remember { mutableStateOf(false) }
    GlassAwareDialog(show = true, onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth()) {
            Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    appStringResource(Res.string.favorites_export_title),
                    style = MiuixTheme.textStyles.title4,
                    modifier = Modifier.weight(1f),
                )
                val all = selected.size == apps.size
                IconButton(onClick = { selected = if (all) emptySet() else apps.toSet() }) {
                    Icon(
                        imageVector = AppIcons.SelectAll,
                        contentDescription = appStringResource(Res.string.multi_select_all),
                        tint = if (all) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceVariantActions,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
            LazyColumn(Modifier.heightIn(max = 360.dp)) {
                items(apps) { app ->
                    DialogSelectionRow(
                        checked = app in selected,
                        onCheckedChange = { selected = if (it) selected + app else selected - app },
                        modifier = Modifier.padding(vertical = 3.dp),
                    ) {
                        Text(
                            "${app.displayName.ifBlank { app.packageName }} · ${appSourceLabel(app.source)}",
                            modifier = Modifier.weight(1f).padding(start = 5.dp),
                        )
                    }
                }
            }
            if (showError && selected.isEmpty()) {
                Text(appStringResource(Res.string.favorites_select_required), color = MiuixTheme.colorScheme.error)
            }
            Box(Modifier.padding(top = 16.dp)) {
                DialogActions(
                    secondaryText = appStringResource(Res.string.cancel),
                    onSecondary = onDismiss,
                    primaryText = appStringResource(Res.string.favorites_export),
                    onPrimary = {
                        if (selected.isEmpty()) showError = true else onExport(apps.filter { it in selected })
                    },
                )
            }
        }
    }
}
