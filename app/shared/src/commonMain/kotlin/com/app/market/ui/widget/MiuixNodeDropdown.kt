package com.app.market.ui.widget

// 「节点」下拉。
//
// 定位不再交给 GlassDropdownPopup：它拿内容高度去算位置，近百个节点时会把面板翻到锚点上方，
// 表现为「弹窗偏移」。这里直接用 Compose Popup + 自己算的偏移：
// 面板右边缘对齐这一行的右边缘，默认贴在行下方展开，下方放不下才翻到上方。
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.DropdownArrowEndAction
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 面板宽度：固定宽度，名称单行省略，延迟贴右，互不挤压。 */
private val NodePanelWidth = 264.dp

/** 面板最大高度，超出后内部滚动。 */
private val NodePanelMaxHeight = 300.dp

@Composable
fun MiuixNodeDropdown(
    title: String,
    value: String,
    nodes: List<String>,
    delays: Map<String, Int>,
    timeouts: Set<String>,
    selected: String,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    var rowBounds by remember { mutableStateOf(Rect.Zero) }
    val haptic = LocalHapticFeedback.current
    val density = LocalDensity.current
    val windowHeight = LocalWindowInfo.current.containerSize.height

    // 展开瞬间做一次淡入 + 轻微放大，避免硬切
    var appeared by remember { mutableStateOf(false) }
    LaunchedEffect(expanded) {
        appeared = expanded
    }
    val progressTarget = if (appeared) 1f else 0f
    val progress by animateFloatAsState(
        targetValue = progressTarget,
        animationSpec = tween(durationMillis = 140),
        label = "node-dropdown",
    )

    val panelWidthPx = with(density) { NodePanelWidth.toPx() }
    val maxHeightPx = with(density) { NodePanelMaxHeight.toPx() }
    val marginPx = with(density) { 8.dp.toPx() }

    Box(modifier = modifier) {
        BasicComponent(
            modifier = Modifier.onGloballyPositioned { rowBounds = it.boundsInWindow() },
            title = title,
            insideMargin = BasicComponentDefaults.InsideMargin,
            endActions = {
                Text(
                    text = value,
                    modifier = Modifier
                        .padding(end = 8.dp)
                        .weight(1f, fill = false),
                    fontSize = MiuixTheme.textStyles.body2.fontSize,
                    color = MiuixTheme.colorScheme.onSurfaceVariantActions,
                    textAlign = TextAlign.End,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                DropdownArrowEndAction(
                    actionColor = MiuixTheme.colorScheme.onSurfaceVariantActions,
                )
            },
            onClick = {
                if (nodes.isEmpty()) return@BasicComponent
                expanded = !expanded
                if (expanded) haptic.performHapticFeedback(HapticFeedbackType.ContextClick)
            },
        )
        if (expanded) {
            // 偏移以本 Box 为原点：dx 让面板右边缘与这一行右边缘对齐，dy 贴在行下方。
            val dx = (rowBounds.width - panelWidthPx - marginPx).roundToInt()
            val below = rowBounds.height + marginPx
            val dy = if (rowBounds.bottom + below + maxHeightPx > windowHeight - marginPx) {
                -(maxHeightPx + marginPx).roundToInt()
            } else {
                below.roundToInt()
            }
            Popup(
                alignment = Alignment.TopStart,
                offset = IntOffset(dx, dy),
                onDismissRequest = { expanded = false },
                properties = PopupProperties(
                    focusable = true,
                    dismissOnBackPress = true,
                    dismissOnClickOutside = true,
                ),
            ) {
                Column(
                    modifier = Modifier
                        .graphicsLayer {
                            alpha = progress
                            scaleX = 0.96f + 0.04f * progress
                            scaleY = 0.96f + 0.04f * progress
                            transformOrigin = androidx.compose.ui.graphics.TransformOrigin(1f, 0f)
                        }
                        .width(NodePanelWidth)
                        .heightIn(max = NodePanelMaxHeight)
                        .shadow(
                            elevation = 18.dp,
                            shape = RoundedCornerShape(16.dp),
                            clip = false,
                        )
                        .background(MiuixTheme.colorScheme.surface)
                        .clip(RoundedCornerShape(16.dp))
                        .verticalScroll(rememberScrollState()),
                ) {
                    nodes.forEach { node ->
                        NodeOptionRow(
                            name = node,
                            latency = delays[node],
                            timedOut = node in timeouts,
                            selected = node == selected,
                            onClick = {
                                haptic.performHapticFeedback(HapticFeedbackType.Confirm)
                                onSelect(node)
                                expanded = false
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NodeOptionRow(
    name: String,
    latency: Int?,
    timedOut: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = name,
            modifier = Modifier.weight(1f),
            fontSize = MiuixTheme.textStyles.body1.fontSize,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            color = if (selected) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        when {
            latency != null -> Text(
                text = "$latency ms",
                modifier = Modifier.padding(start = 8.dp),
                fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                maxLines = 1,
            )
            timedOut -> Text(
                text = "超时",
                modifier = Modifier.padding(start = 8.dp),
                fontSize = MiuixTheme.textStyles.footnote1.fontSize,
                color = MiuixTheme.colorScheme.error,
                maxLines = 1,
            )
        }
        if (selected) {
            Text(
                text = "✓",
                modifier = Modifier.padding(start = 8.dp),
                fontSize = MiuixTheme.textStyles.body2.fontSize,
                fontWeight = FontWeight.Medium,
                color = MiuixTheme.colorScheme.primary,
            )
        }
    }
}