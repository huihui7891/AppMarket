package com.app.market.ui.component

import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import top.yukonga.miuix.kmp.glass.GlassPopupItem
import top.yukonga.miuix.kmp.glass.GlassPopupAnchor
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import com.app.market.domain.model.market.AppSource
import com.app.market.ui.util.appSourceLabel
import com.app.market.ui.widget.MiuixDropdown
import top.yukonga.miuix.kmp.glass.GlassPopupDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.roundToInt

/** 来源优先级支持整行长按拖动和直接拖动手柄，关闭面板时提交。 */
@Composable
fun UpdateSourcePriorityPicker(
    show: Boolean,
    order: List<AppSource>,
    selected: Set<AppSource>? = null,
    anchorBounds: Rect,
    anchor: GlassPopupAnchor,
    onCommit: (List<AppSource>) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    var checked by remember(show) { mutableStateOf(selected) }
    val localOrder = remember(show) { mutableStateListOf<AppSource>().apply { addAll(order) } }
    var draggingSource by remember(show) { mutableStateOf<AppSource?>(null) }
    var dragOffset by remember(show) { mutableFloatStateOf(0f) }
    var rowHeightPx by remember(show) { mutableFloatStateOf(0f) }

    // 拖动位移累计；越过一行高度即与相邻行交换
    fun applyDrag(deltaY: Float) {
        dragOffset += deltaY
        val source = draggingSource ?: return
        val current = localOrder.indexOf(source)
        if (current < 0) return
        if (dragOffset > rowHeightPx && current < localOrder.lastIndex) {
            localOrder[current] = localOrder[current + 1]
            localOrder[current + 1] = source
            dragOffset -= rowHeightPx
        } else if (dragOffset < -rowHeightPx && current > 0) {
            localOrder[current] = localOrder[current - 1]
            localOrder[current - 1] = source
            dragOffset += rowHeightPx
        }
    }

    fun startDrag(source: AppSource) {
        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
        draggingSource = source
        dragOffset = 0f
    }

    fun endDrag() {
        draggingSource = null
        dragOffset = 0f
    }

    AppDropdownPopup(
        show = show,
        anchorBounds = anchorBounds,
        anchor = anchor,
        onDismissRequest = {
            onCommit(localOrder.filter { checked?.contains(it) != false })
            onDismissRequest()
        },
    ) {
        localOrder.forEach { source ->
            key(source) {
                val dragging = draggingSource == source
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = GlassPopupDefaults.ItemMinHeight)
                        .onSizeChanged { rowHeightPx = it.height.toFloat() }
                        .offset { IntOffset(0, if (dragging) dragOffset.roundToInt() else 0) }
                        .pointerInput(source) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = { startDrag(source) },
                                onDragEnd = { endDrag() },
                                onDragCancel = { endDrag() },
                                onDrag = { change, amount ->
                                    change.consume()
                                    applyDrag(amount.y)
                                },
                            )
                        }
                        .padding(
                            horizontal = GlassPopupDefaults.ItemPaddingHorizontal,
                            vertical = GlassPopupDefaults.ItemPaddingVertical,
                        ),
                ) {
                    val selection = checked
                    if (selection != null) {
                        DialogSelectionRow(
                            checked = source in selection,
                            modifier = Modifier.weight(1f),
                            onCheckedChange = { enabled ->
                                if (enabled) checked = selection + source
                                else if (selection.size > 1) checked = selection - source
                            },
                        ) { Text(appSourceLabel(source), maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    } else Text(
                        text = appSourceLabel(source),
                        modifier = Modifier.weight(1f),
                        fontSize = MiuixTheme.textStyles.body1.fontSize,
                        fontWeight = FontWeight.Medium,
                        color = MiuixTheme.colorScheme.onSurfaceContainer,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    // 手柄可直接拖动，其他区域长按后拖动。
                    Box(
                        modifier = Modifier
                            .padding(start = GlassPopupDefaults.ItemIconGap)
                            .size(GlassPopupDefaults.ItemIconSize)
                            .pointerInput(source) {
                                detectDragGestures(
                                    onDragStart = { startDrag(source) },
                                    onDragEnd = { endDrag() },
                                    onDragCancel = { endDrag() },
                                    onDrag = { change, amount ->
                                        change.consume()
                                        applyDrag(amount.y)
                                    },
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = "≡",
                            fontSize = MiuixTheme.textStyles.body2.fontSize,
                            fontWeight = FontWeight.Medium,
                            color = MiuixTheme.colorScheme.onSurfaceContainerVariant,
                        )
                    }
                }
            }
        }
    }
}

/** 更新与搜索的来源多选共用 Miuix 菜单项，关闭面板时提交。 */
@Composable
fun UpdateSourceSelectionPicker(
    show: Boolean,
    options: List<AppSource>,
    selected: Set<AppSource>,
    anchorBounds: Rect,
    anchor: GlassPopupAnchor,
    onCommit: (Set<AppSource>) -> Unit,
    onDismissRequest: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val localSelected = remember(show) { mutableStateListOf<AppSource>().apply { addAll(selected) } }
    AppDropdownPopup(
        show = show,
        anchorBounds = anchorBounds,
        anchor = anchor,
        onDismissRequest = {
            // 至少保留一个来源，否则更新检查没有可跑的源
            onCommit(localSelected.toSet().ifEmpty { selected })
            onDismissRequest()
        },
    ) {
        options.forEach { source ->
            key(source) {
                val checked = source in localSelected
                GlassPopupItem(
                    text = appSourceLabel(source),
                    selected = checked,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                        if (checked) localSelected.remove(source) else localSelected.add(source)
                    },
                )
            }
        }
    }
}

/**
 * 搜索页的来源快捷切换：就是原本的单选下拉框（[MiuixDropdown]），
 * 仅在「设置里的多选来源」超过一个时，于**首位**多出一项「聚合/全部」——
 * 全选显示 allLabel，部分多选显示 aggregateLabel；只选一个或没选则不显示该项。
 * 选中某个来源为临时单源切换，不写回持久设置；选中首项为恢复设置里的集合。
 */
@Composable
fun SearchSourceSwitch(
    options: List<AppSource>,
    configuredSources: Set<AppSource>,
    temporarySource: Boolean,
    currentSources: Set<AppSource>,
    onSelectSingle: (AppSource) -> Unit,
    onSelectAggregate: () -> Unit,
    modifier: Modifier = Modifier,
    invertOnBackground: Boolean = false,
    allLabel: String,
    aggregateLabel: String,
) {
    val orderedConfigured = options.filter { it in configuredSources }
    val showAggregate = orderedConfigured.size > 1
    val aggregateText = if (orderedConfigured.size == options.size && options.isNotEmpty()) allLabel else aggregateLabel

    // appSourceLabel 是 @Composable，必须在 composable 上下文先算好，
    // 不能塞进 buildList / joinToString 这类非 composable lambda。
    val optionLabels = options.map { appSourceLabel(it) }
    val items = buildList {
        if (showAggregate) add(aggregateText)
        addAll(optionLabels)
    }

    // 当前选中索引：临时单源→对应来源；否则→聚合项（若显示）
    val selectedIndex = when {
        temporarySource && currentSources.size == 1 -> {
            val idx = options.indexOf(currentSources.first())
            if (idx >= 0) idx + if (showAggregate) 1 else 0 else 0
        }
        showAggregate -> 0
        else -> {
            val first = orderedConfigured.firstOrNull() ?: options.firstOrNull()
            val idx = first?.let { options.indexOf(it) } ?: 0
            idx.coerceAtLeast(0)
        }
    }

    MiuixDropdown(
        items = items,
        selectedIndex = selectedIndex.coerceIn(0, (items.size - 1).coerceAtLeast(0)),
        onSelectedIndexChange = { index ->
            if (showAggregate && index == 0) {
                onSelectAggregate()
            } else {
                val sourceIndex = index - if (showAggregate) 1 else 0
                options.getOrNull(sourceIndex)?.let(onSelectSingle)
            }
        },
        modifier = modifier,
        invertOnBackground = invertOnBackground,
    )
}