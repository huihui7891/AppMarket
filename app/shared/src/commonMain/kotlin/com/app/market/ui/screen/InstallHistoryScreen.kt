package com.app.market.ui.screen

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.market.domain.model.history.InstallHistoryAction
import com.app.market.resources.Res
import com.app.market.resources.action_failed
import com.app.market.resources.action_succeeded
import com.app.market.resources.cancel
import com.app.market.resources.clear_install_history
import com.app.market.resources.clear_install_history_summary
import com.app.market.resources.clear_records
import com.app.market.resources.confirm
import com.app.market.resources.date_today
import com.app.market.resources.date_yesterday
import com.app.market.resources.download
import com.app.market.resources.failure
import com.app.market.resources.install
import com.app.market.resources.install_date_ymd
import com.app.market.resources.install_history
import com.app.market.resources.install_method
import com.app.market.resources.no_install_records
import com.app.market.resources.operation_type
import com.app.market.resources.size
import com.app.market.resources.status
import com.app.market.resources.success
import com.app.market.resources.time
import com.app.market.resources.version_name
import com.app.market.i18n.appStringResource as stringResource
import com.app.market.domain.model.market.AppSource
import com.app.market.domain.model.history.InstallHistoryEntry
import com.app.market.ui.component.AppIcon
import com.app.market.ui.component.CardSegmentContainer
import com.app.market.ui.component.DialogActions
import com.app.market.ui.component.HistoryDetailDialog
import com.app.market.ui.component.HistoryRecordRow
import com.app.market.ui.component.SelfAppIconMarker
import com.app.market.viewmodel.SELF_UPDATE_APP_ID
import com.app.market.ui.component.installerModeLabel
import com.app.market.ui.component.MarketScaffold
import com.app.market.ui.component.PageVerticalPadding
import com.app.market.ui.component.SectionTitle
import com.app.market.ui.util.appDisplayName
import com.app.market.ui.util.appSourceLabel
import com.app.market.ui.util.appSourceBrandColor
import com.app.market.ui.util.currentLocalDate
import com.app.market.ui.util.formatDateTimeFull
import com.app.market.ui.util.formatSize
import com.app.market.ui.util.formatTimeHm
import com.app.market.ui.util.localDateOf
import com.app.market.viewmodel.InstallHistoryViewModel
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.number
import top.yukonga.miuix.kmp.basic.Icon
import com.app.market.ui.component.GlassTopAppBarIconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import com.app.market.ui.theme.PopupTheme
import com.app.market.ui.component.GlassAwareDialog
import com.app.market.ui.component.AppIcons

/** 成功绿 / 失败红（与项目状态色语义一致）。 */
private val SuccessGreen = Color(0xFF22C55E)
private val FailureRed = Color(0xFFDF3F55)

@Composable
fun InstallHistoryScreen(
    viewModel: InstallHistoryViewModel,
    onOpenDetail: (InstallHistoryEntry) -> Unit = {},
    onBack: () -> Unit,
) {
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    var showClearDialog by rememberSaveable { mutableStateOf(false) }
    // 点卡片看这次记录的详情（对齐 InstallerX-Revived），不再直接跳应用详情页
    // detailEntry 保留最后一次点击的内容（关闭时不清，供退场动画期间继续渲染），showDetail 控制显隐
    var detailEntry by remember { mutableStateOf<InstallHistoryEntry?>(null) }
    var showDetail by remember { mutableStateOf(false) }

    MarketScaffold(
        title = stringResource(Res.string.install_history),
        onBack = onBack,
        actions = {
            if (entries.isNotEmpty()) {
                GlassTopAppBarIconButton(onClick = { showClearDialog = true }) {
                    Icon(
                        imageVector = AppIcons.Delete,
                        contentDescription = stringResource(Res.string.clear_records),
                        tint = MiuixTheme.colorScheme.onSurface,
                    )
                }
            }
        },
    ) { innerPadding, scrollBehavior ->
        val groups = remember(entries) {
            entries.groupBy { localDateOf(it.timestamp) }
                .map { (date, items) -> date to items }
        }
        val layoutDirection = LocalLayoutDirection.current
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .scrollEndHaptic()
                .overScrollVertical()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(
                start = innerPadding.calculateStartPadding(layoutDirection),
                end = innerPadding.calculateEndPadding(layoutDirection),
                top = innerPadding.calculateTopPadding() + PageVerticalPadding,
                bottom = innerPadding.calculateBottomPadding() + PageVerticalPadding,
            ),
        ) {
            if (entries.isEmpty()) {
                item(key = "empty") {
                    Box(
                        modifier = Modifier.fillParentMaxSize(),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            stringResource(Res.string.no_install_records),
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            style = MiuixTheme.textStyles.main,
                        )
                    }
                }
            }
            groups.forEachIndexed { groupIndex, (date, items) ->
                item(key = "day-$date") {
                    SectionTitle(
                        text = installDayLabel(date),
                        topPadding = if (groupIndex == 0) 0.dp else 20.dp,
                    )
                }
                itemsIndexed(
                    items,
                    key = { _, e -> "${e.packageName}:${e.action}:${e.timestamp}" },
                ) { index, entry ->
                    CardSegmentContainer(
                        isFirst = index == 0,
                        isLast = index == items.lastIndex,
                        onClick = { detailEntry = entry; showDetail = true },
                    ) {
                        InstallHistoryRow(entry = entry)
                    }
                }
            }
        }
    }

    PopupTheme { GlassAwareDialog(
        show = showClearDialog,
        title = stringResource(Res.string.clear_install_history),
        summary = stringResource(Res.string.clear_install_history_summary),
        onDismissRequest = { showClearDialog = false },
    ) {
        DialogActions(
            secondaryText = stringResource(Res.string.cancel),
            onSecondary = { showClearDialog = false },
            primaryText = stringResource(Res.string.confirm),
            onPrimary = {
                viewModel.clear()
                showClearDialog = false
            },
        )
    } }

    detailEntry?.let { entry ->
        val actionLabel = if (entry.action == InstallHistoryAction.INSTALL) stringResource(Res.string.install) else stringResource(Res.string.download)
        HistoryDetailDialog(
            show = showDetail,
            title = appDisplayName(entry.displayName, entry.source, entry.localLabel),
            packageName = entry.packageName,
            rows = listOf(
                stringResource(Res.string.operation_type) to actionLabel,
                stringResource(Res.string.status) to if (entry.success) stringResource(Res.string.success) else stringResource(Res.string.failure),
                stringResource(Res.string.version_name) to entry.versionName.takeIf { it.isNotBlank() }?.let { "v$it" }.orEmpty(),
                stringResource(Res.string.size) to if (entry.apkSize > 0L) formatSize(entry.apkSize) else "",
                stringResource(Res.string.time) to formatDateTimeFull(entry.timestamp),
                stringResource(Res.string.install_method) to installerModeLabel(entry.installerMode),
            ),
            onDismiss = { showDetail = false },
            sourceLabel = entry.source?.let { appSourceLabel(it) },
            onOpenSource = {
                showDetail = false
                onOpenDetail(entry)
            },
            failureReason = if (entry.success) null else entry.detail,
        )
    }
}

@Composable
private fun installDayLabel(date: LocalDate): String {
    val today = currentLocalDate()
    return when (date) {
        today -> stringResource(Res.string.date_today)
        today.minus(1, DateTimeUnit.DAY) -> stringResource(Res.string.date_yesterday)
        else -> stringResource(Res.string.install_date_ymd, date.year, date.month.number, date.day)
    }
}

@Composable
private fun InstallHistoryRow(entry: InstallHistoryEntry) {
    val actionLabel = when (entry.action) {
        InstallHistoryAction.DOWNLOAD -> stringResource(Res.string.download)
        InstallHistoryAction.INSTALL -> stringResource(Res.string.install)
    }
    val statusLabel = if (entry.success) stringResource(Res.string.action_succeeded, actionLabel) else stringResource(Res.string.action_failed, actionLabel)
    HistoryRecordRow(
        icon = when {
            // AppMarket 自己的记录（自更新）没有网络图标，用内置启动图标
            entry.appId == SELF_UPDATE_APP_ID -> SelfAppIconMarker
            else -> entry.icon
        },
        title = appDisplayName(entry.displayName, entry.source, entry.localLabel),
        //副标题给版本号 / 体积 / 详情；名字已经在标题上，别再重复包名
        subtitle = buildString {
            if (entry.versionName.isNotBlank()) append("v").append(entry.versionName)
            if (entry.apkSize > 0L) {
                if (isNotEmpty()) append(" · ")
                append(formatSize(entry.apkSize))
            }
            if (entry.detail.isNotBlank()) {
                if (isNotEmpty()) append(" · ")
                append(entry.detail)
            }
            if (isEmpty()) append(entry.packageName)
        },
        time = formatTimeHm(entry.timestamp),
        sourceLabel = entry.source?.let { appSourceLabel(it) },
        sourceColor = entry.source?.let { appSourceBrandColor(it) } ?: MiuixTheme.colorScheme.primary,
        status = statusLabel,
        statusColor = if (entry.success) SuccessGreen else FailureRed,
    )
}