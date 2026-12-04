package com.app.market.ui.screen

import com.app.market.ui.util.toPlainStoreText
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.animation.animateContentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.market.domain.model.market.AppSource
import com.app.market.domain.model.update.UpdateHistoryEntry
import com.app.market.resources.Res
import com.app.market.resources.cancel
import com.app.market.resources.collapse_change_log
import com.app.market.resources.confirm
import com.app.market.resources.date_full
import com.app.market.resources.date_today
import com.app.market.resources.date_yesterday
import com.app.market.resources.expand_change_log
import com.app.market.resources.no_update_history
import com.app.market.resources.update_history
import com.app.market.resources.update_history_clear
import com.app.market.resources.update_history_clear_confirm
import com.app.market.resources.update_history_first_install
import com.app.market.ui.component.UpdateChangeLogText
import com.app.market.ui.component.AppIcon
import com.app.market.ui.component.DialogActions
import com.app.market.ui.component.backgroundCapsuleMaterial
import com.app.market.ui.component.LocalPopupGlassBackdrop
import com.app.market.ui.component.LocalPageGlassBackdrop
import com.app.market.ui.component.CardSegmentContainer
import com.app.market.ui.component.HistoryRecordRow
import com.app.market.ui.component.MarketScaffold
import com.app.market.ui.component.PageVerticalPadding
import com.app.market.ui.component.HistoryDetailDialog
import com.app.market.ui.component.SelfAppIconMarker
import com.app.market.viewmodel.SELF_UPDATE_APP_ID
import com.app.market.ui.component.SectionTitle
import com.app.market.ui.util.appDisplayName
import com.app.market.ui.util.appSourceLabel
import com.app.market.ui.util.appSourceBrandColor
import com.app.market.ui.util.currentLocalDate
import com.app.market.ui.util.formatDateTimeFull
import com.app.market.ui.util.formatTimeHm
import com.app.market.ui.util.localDateOf
import com.app.market.viewmodel.UpdateHistoryViewModel
import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDate
import kotlinx.datetime.minus
import kotlinx.datetime.number
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import com.app.market.ui.theme.PopupTheme
import com.app.market.ui.component.GlassAwareDialog
import com.app.market.ui.component.AppIcons

/** 同一天的历史记录分组（[entries] 保持新→旧）。 */
private data class HistoryDayGroup(val date: LocalDate, val entries: List<UpdateHistoryEntry>)

@Composable
fun UpdateHistoryScreen(
    viewModel: UpdateHistoryViewModel,
    onOpenDetail: (UpdateHistoryEntry) -> Unit,
    onBack: () -> Unit,
) {
    val entries by viewModel.entries.collectAsStateWithLifecycle()
    var showClearDialog by rememberSaveable { mutableStateOf(false) }
    // 点卡片看这条更新记录的详情，不再直接跳应用详情页
    // detailEntry 保留最后一次点击的内容（关闭时不清，供退场动画期间继续渲染），showDetail 控制显隐
    var detailEntry by remember { mutableStateOf<UpdateHistoryEntry?>(null) }
    var showDetail by remember { mutableStateOf(false) }

    MarketScaffold(
        title = stringResource(Res.string.update_history),
        onBack = onBack,
        actions = {
            if (entries.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clickable { showClearDialog = true },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = AppIcons.Delete,
                        contentDescription = stringResource(Res.string.update_history_clear),
                        tint = MiuixTheme.colorScheme.onSurface,
                    )
                }
            }
        },
    ) { innerPadding, backdropModifier, scrollBehavior ->
        val groups = remember(entries) {
            entries.groupBy { localDateOf(it.installedAt) }
                .map { (date, items) -> HistoryDayGroup(date, items) }
        }
        val layoutDirection = LocalLayoutDirection.current
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .then(backdropModifier)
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
                            stringResource(Res.string.no_update_history),
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            style = MiuixTheme.textStyles.main,
                        )
                    }
                }
            }
            groups.forEachIndexed { groupIndex, group ->
                item(key = "day-${group.date}") {
                    SectionTitle(
                        text = dayLabel(group.date),
                        topPadding = if (groupIndex == 0) 0.dp else 20.dp,
                    )
                }
                itemsIndexed(
                    group.entries,
                    key = { _, e -> "${e.packageName}:${e.installedAt}" },
                ) { index, entry ->
                    CardSegmentContainer(
                        isFirst = index == 0,
                        isLast = index == group.entries.lastIndex,
                        modifier = Modifier.animateItem(placementSpec = null),
                    ) {
                        HistoryRow(entry = entry, onShowDetail = { detailEntry = it; showDetail = true })
                    }
                }
            }
        }

    PopupTheme { GlassAwareDialog(
        show = showClearDialog,
        title = stringResource(Res.string.update_history_clear),
        summary = stringResource(Res.string.update_history_clear_confirm),
        onDismissRequest = { showClearDialog = false },
    ) {
        val confirmAction = { viewModel.clear(); showClearDialog = false }
        DialogActions(
            secondaryText = stringResource(Res.string.cancel),
            onSecondary = { showClearDialog = false },
            primaryText = stringResource(Res.string.confirm),
            onPrimary = confirmAction,
        )
    } }
    }

    detailEntry?.let { entry ->
        HistoryDetailDialog(
            show = showDetail,
            title = appDisplayName(entry.displayName, entry.source, entry.localLabel),
            packageName = entry.packageName,
            rows = listOf(
                "版本变化" to if (entry.previousVersionName.isEmpty()) {
                    "首次安装 " + entry.versionName
                } else {
                    "${entry.previousVersionName} → ${entry.versionName}"
                },
                "版本号" to entry.versionCode.takeIf { it > 0L }?.toString().orEmpty(),
                "时间" to formatDateTimeFull(entry.installedAt),
            ),
            onDismiss = { showDetail = false },
            sourceLabel = entry.source?.let { appSourceLabel(it) },
            onOpenSource = {
                showDetail = false
                onOpenDetail(entry)
            },
        )
    }
}

@Composable
private fun dayLabel(date: LocalDate): String {
    val today = currentLocalDate()
    return when (date) {
        today -> stringResource(Res.string.date_today)
        today.minus(1, DateTimeUnit.DAY) -> stringResource(Res.string.date_yesterday)
        else -> stringResource(Res.string.date_full, date.year, date.month.number, date.day)
    }
}

@Composable
private fun HistoryRow(
    entry: UpdateHistoryEntry,
    onShowDetail: (UpdateHistoryEntry) -> Unit,
) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable { onShowDetail(entry) },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        HistoryRecordRow(
            icon = when {
            // AppMarket 自己的记录（自更新）没有网络图标，用内置启动图标
            entry.appId == SELF_UPDATE_APP_ID -> SelfAppIconMarker
            else -> entry.icon
        },
            title = appDisplayName(entry.displayName, entry.source, entry.localLabel),
            subtitle = if (entry.previousVersionName.isEmpty()) {
                stringResource(Res.string.update_history_first_install, entry.versionName)
            } else {
                "${entry.previousVersionName} → ${entry.versionName}"
            },
            time = formatTimeHm(entry.installedAt),
            sourceLabel = entry.source?.let { appSourceLabel(it) },
            sourceColor = entry.source?.let { appSourceBrandColor(it) } ?: MiuixTheme.colorScheme.primary,
        )
        val entryLog = entry.changeLog.toPlainStoreText()
    if (entryLog.isNotBlank()) {
            var expanded by rememberSaveable(entry.packageName, entry.installedAt) { mutableStateOf(false) }
            Box(Modifier.fillMaxWidth().padding(horizontal = 16.dp).animateContentSize()) {
                UpdateChangeLogText(
                    text = entryLog,
                    expanded = expanded,
                    onExpandedChange = { expanded = it },
                    onOpenDetail = { onShowDetail(entry) },
                    onLongPress = null,
                )
            }
        }
    }
}