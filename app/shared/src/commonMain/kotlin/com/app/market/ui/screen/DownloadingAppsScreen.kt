package com.app.market.ui.screen

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.market.domain.model.download.DownloadPhase
import com.app.market.domain.model.download.DownloadState
import com.app.market.resources.Res
import com.app.market.resources.cancel_all
import com.app.market.resources.cancel_all_message
import com.app.market.resources.cancel
import com.app.market.resources.cancel_download_title
import com.app.market.resources.confirm
import com.app.market.resources.download
import com.app.market.resources.download_failed
import com.app.market.resources.download_finished
import com.app.market.resources.download_paused
import com.app.market.resources.download_ready
import com.app.market.resources.downloading_apps
import com.app.market.resources.download_queue_title
import com.app.market.resources.downloading_apps_empty
import com.app.market.resources.downloading_short
import com.app.market.resources.installing_short
import com.app.market.resources.pause_all
import com.app.market.resources.start_all
import com.app.market.resources.waiting_install_confirmation
import com.app.market.ui.component.AppActionButton
import com.app.market.ui.component.AppCompactButton
import com.app.market.ui.component.AppIcon
import com.app.market.ui.component.AppTextButton
import com.app.market.ui.component.CardSegmentContainer
import com.app.market.ui.component.MainTabScaffold
import com.app.market.ui.component.MarketScaffold
import com.app.market.ui.component.PageVerticalPadding
import com.app.market.ui.model.AppActionKind
import com.app.market.ui.util.appDisplayName
import com.app.market.viewmodel.DownloadingAppsViewModel
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.ScrollBehavior
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import top.yukonga.miuix.kmp.window.WindowDialog

@Composable
fun DownloadingAppsScreen(
    viewModel: DownloadingAppsViewModel,
    onOpenDetail: (DownloadState) -> Unit,
    onBack: (() -> Unit)? = null,
    bottomPadding: Dp = 0.dp,
) {
    val states by viewModel.downloadStates.collectAsStateWithLifecycle()
    // 按下载顺序展示：进行中在前（下载 → 安装 → 等待确认），其后是排队、暂停、失败、已完成
    val entries = remember(states) { states.values.sortedWith(DownloadOrder) }
    // 控件配色语义与更新页一致：已装应用的更高版本任务=更新（蓝），新装=安装（绿）
    var installedVersions by remember { mutableStateOf(emptyMap<String, Long>()) }
    LaunchedEffect(states.keys) {
        installedVersions = viewModel.installedVersions(states.keys)
    }
    val downloadText = stringResource(Res.string.download)
    var bulkCancelConfirmVisible by remember { mutableStateOf(false) }
    // 列表内容抽共享：路由版（带回退栏）与底栏 Tab 版（无回退）复用同一实现
    val listContent: @Composable (Dp, Dp, Modifier, ScrollBehavior) -> Unit = { topPad, bottomPad, backdropModifier, scrollBehavior ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .then(backdropModifier)
                .scrollEndHaptic()
                .overScrollVertical()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(
                top = topPad + PageVerticalPadding,
                bottom = bottomPad + PageVerticalPadding,
            ),
        ) {
            if (entries.isEmpty()) {
                item(key = "empty") {
                    Box(
                        modifier = Modifier.fillParentMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = stringResource(Res.string.downloading_apps_empty),
                            style = MiuixTheme.textStyles.main,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        )
                    }
                }
            } else {
                // 批量操作条：吸顶显示
                stickyHeader(key = "bulk-actions") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(MiuixTheme.colorScheme.surface)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        AppCompactButton(
                            text = stringResource(Res.string.pause_all),
                            onClick = viewModel::pauseAll,
                            modifier = Modifier.weight(1f),
                            minHeight = 32.dp,
                        )
                        AppCompactButton(
                            text = stringResource(Res.string.start_all),
                            onClick = viewModel::resumeAll,
                            modifier = Modifier.weight(1f),
                            minHeight = 32.dp,
                        )
                        AppCompactButton(
                            text = stringResource(Res.string.cancel_all),
                            onClick = { bulkCancelConfirmVisible = true },
                            modifier = Modifier.weight(1f),
                            minHeight = 32.dp,
                        )
                    }
                }
                itemsIndexed(entries, key = { _, state -> state.packageName }) { index, state ->
                    CardSegmentContainer(
                        isFirst = index == 0,
                        isLast = index == entries.lastIndex,
                        modifier = Modifier.animateItem(placementSpec = null),
                    ) {
                        DownloadingAppRow(
                            state = state,
                            actionText = downloadText,
                            isUpdate = installedVersions[state.packageName]?.let { state.versionCode > it } == true,
                            onOpenDetail = { onOpenDetail(state) },
                            onResume = { viewModel.resume(state) },
                            onInstallDownloaded = viewModel::installDownloaded,
                            onCancel = viewModel::pause,
                        )
                    }
                }
            }
        }
    }
    if (onBack != null) {
        MarketScaffold(
            title = stringResource(Res.string.download_queue_title),
            onBack = onBack,
        ) { innerPadding, backdropModifier, scrollBehavior ->
            listContent(
                innerPadding.calculateTopPadding(),
                innerPadding.calculateBottomPadding(),
                backdropModifier,
                scrollBehavior,
            )
        }
    } else {
        MainTabScaffold(
            title = stringResource(Res.string.download_queue_title),
        ) { topPadding, backdropModifier, scrollBehavior ->
            listContent(topPadding, bottomPadding, backdropModifier, scrollBehavior)
        }
    }
    WindowDialog(
        show = bulkCancelConfirmVisible,
        title = stringResource(Res.string.cancel_all),
        onDismissRequest = { bulkCancelConfirmVisible = false },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = stringResource(Res.string.cancel_all_message),
                color = MiuixTheme.colorScheme.onSurface,
            )
            Row(modifier = Modifier.fillMaxWidth()) {
                AppTextButton(
                    modifier = Modifier.weight(1f),
                    text = stringResource(Res.string.cancel),
                    onClick = { bulkCancelConfirmVisible = false },
                )
                Spacer(Modifier.width(16.dp))
                AppTextButton(
                    modifier = Modifier.weight(1f),
                    text = stringResource(Res.string.confirm),
                    colors = ButtonDefaults.textButtonColorsPrimary(),
                    onClick = {
                        bulkCancelConfirmVisible = false
                        viewModel.removeAll()
                    },
                )
            }
        }
    }
}
@Composable
private fun DownloadingAppRow(
    state: DownloadState,
    actionText: String,
    isUpdate: Boolean,
    onOpenDetail: () -> Unit,
    onResume: () -> Unit,
    onInstallDownloaded: (String) -> Unit,
    onCancel: (String) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenDetail)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AppIcon(
            url = state.icon,
            contentDescription = appDisplayName(state.displayName, state.source),
            size = 48.dp,
        )
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = appDisplayName(state.displayName, state.source),
                color = MiuixTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MiuixTheme.textStyles.headline1.copy(fontWeight = FontWeight.Medium),
            )
            Text(
                text = statusText(state),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MiuixTheme.textStyles.body2,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            )
        }
        AppActionButton(
            packageName = state.packageName,
            actionText = actionText,
            actionKind = if (isUpdate) AppActionKind.UPDATE else AppActionKind.INSTALL,
            downloadState = state,
            onAction = onResume,
            onResumeDownload = onResume,
            onInstallDownloaded = onInstallDownloaded,
            onCancel = onCancel,
            minHeight = 34.dp,
            insideMargin = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
            modifier = Modifier.width(104.dp),
        )
    }
}

private val PhaseRank = mapOf(
    DownloadPhase.DOWNLOADING to 0,
    DownloadPhase.INSTALLING to 1,
    DownloadPhase.AWAITING_USER_ACTION to 2,
    DownloadPhase.QUEUED to 3,
    DownloadPhase.PAUSED to 4,
    DownloadPhase.FAILED to 5,
    DownloadPhase.DOWNLOADED to 6,
)

@Composable
private fun statusText(state: DownloadState): String = when (state.phase) {
    DownloadPhase.QUEUED -> stringResource(Res.string.downloading_short)
    DownloadPhase.DOWNLOADING -> state.progress?.let { "$it%" }
        ?: stringResource(Res.string.downloading_short)
    DownloadPhase.PAUSED -> state.progress
        ?.let { "${stringResource(Res.string.download_paused)} · $it%" }
        ?: stringResource(Res.string.download_paused)
    DownloadPhase.INSTALLING -> stringResource(Res.string.installing_short)
    DownloadPhase.AWAITING_USER_ACTION -> stringResource(Res.string.waiting_install_confirmation)
    DownloadPhase.DOWNLOADED -> if (state.isComplete) {
        stringResource(Res.string.download_ready)
    } else {
        stringResource(Res.string.download_finished)
    }

    DownloadPhase.FAILED -> state.errorMessage.ifBlank { stringResource(Res.string.download_failed) }
}

/** 下载顺序：进行中的排前面，已结束的沉底；同相位按提交顺序（列表即插入顺序）保持稳定。 */
private val DownloadOrder = compareBy<DownloadState> { PhaseRank[it.phase] ?: Int.MAX_VALUE }
