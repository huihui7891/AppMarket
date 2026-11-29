package com.app.market.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import kotlinx.coroutines.delay
import com.app.market.domain.model.installer.InstallerMode
import com.app.market.ui.theme.LocalAppBackgroundImage
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 历史记录详情：对齐 InstallerX-Revived 的记录详情页——
 * 底部滑出面板、左上角 ✕ 关闭、每个字段「小灰标签 + 大号取值」竖排堆叠。
 * 用独立窗口实现，避免嵌在页面布局里被父容器高度压成 0 而点不开。
 */
@Composable
fun HistoryDetailDialog(
    title: String,
    packageName: String,
    rows: List<Pair<String, String>>,
    onDismiss: () -> Unit,
    sourceLabel: String? = null,
    onOpenSource: (() -> Unit)? = null,
    /** 失败原因（原始报错全文）；为 null 表示这条记录是成功的，不显示错误区。 */
    failureReason: String? = null,
) {
    HistorySheetDialog(show = true, title = title, onDismiss = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            DetailField(label = "包名", value = packageName)
            rows.forEach { (label, value) ->
                if (value.isNotBlank()) DetailField(label = label, value = value)
            }
            if (!sourceLabel.isNullOrBlank() && onOpenSource != null) {
                DetailField(
                    label = "来源",
                    value = "$sourceLabel · 查看应用详情 ›",
                    valueColor = MiuixTheme.colorScheme.primary,
                    onClick = onOpenSource,
                )
            }
            if (failureReason != null) {
                Column {
                    Text("失败原因", color = MiuixTheme.colorScheme.onSurfaceVariantSummary, style = MiuixTheme.textStyles.footnote1)
                    Spacer(Modifier.height(3.dp))
                    ErrorDetails(raw = failureReason, color = MiuixTheme.colorScheme.error)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

/**
 * 历史面板公共外壳（更新历史 / 详情页历史版本共用同一套）：
 * 底部滑出、半透明遮罩点击关闭、左上角 ✕ + 标题，背景模式下走 backgroundCardMaterial。
 * 内容区通过 [content] 注入，保留各页面自己的功能（更新历史是只读字段，详情页是版本列表+下载）。
 */
@Composable
fun HistorySheetDialog(
    show: Boolean,
    title: String,
    onDismiss: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    // 出场动画：调用方把 show 置 false 后仍保留窗口，等滑出动画结束再卸载。
    var rendered by remember { mutableStateOf(show) }
    val slide by animateFloatAsState(
        targetValue = if (show) 0f else 1f,
        animationSpec = tween(durationMillis = 240),
        label = "historySheetSlide",
    )
    LaunchedEffect(show) {
        if (show) {
            rendered = true
        } else {
            delay(240) // 与滑出 tween 同步；结束后卸载窗口
            rendered = false
        }
    }
    if (!rendered) return

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            // 遮罩：点击关闭
            Box(
                Modifier
                    .fillMaxSize()
                    .background(Color.Black.copy(alpha = 0.28f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onDismiss,
                    ),
            )
            Column(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .offset { IntOffset(0, (slide * 600).toInt()) }
                    .fillMaxWidth()
                    // 最高高度与 InstallerX-Revived 的 WindowBottomSheet 一致：不写死 dp，
                    // 上限取当前窗口可用高度，内容少时自适应、内容多时最多铺到屏幕顶部。
                    .heightIn(max = maxHeight)
                    .then(
                        if (LocalAppBackgroundImage.current != null) {
                            Modifier.backgroundCardMaterial(topRadius = 24.dp, bottomRadius = 0.dp)
                        } else {
                            Modifier.background(MiuixTheme.colorScheme.surface, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp))
                        },
                    )
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                content = {
                    // 头部：左 ✕，右标题（InstallerX 同款，不用居中大标题）
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = onDismiss,
                            modifier = Modifier.size(30.dp),
                        ) {
                            Icon(
                                imageVector = MiuixIcons.Close,
                                contentDescription = "关闭",
                                tint = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            )
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = title,
                            style = MiuixTheme.textStyles.title3,
                            color = MiuixTheme.colorScheme.onSurface,
                        )
                    }
                    Spacer(Modifier.height(12.dp))
                    content()
                },
            )
        }
    }
}

/** 一条详情字段：小号灰标签在上，正文取值在下，与 InstallerX-Revived 记录详情一致。 */
@Composable
private fun DetailField(
    label: String,
    value: String,
    valueColor: Color = MiuixTheme.colorScheme.onSurface,
    onClick: (() -> Unit)? = null,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (onClick != null) {
                    Modifier.clickable(onClick = onClick)
                } else {
                    Modifier
                },
            ),
    ) {
        Text(
            text = label,
            style = MiuixTheme.textStyles.footnote1,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            text = value,
            style = MiuixTheme.textStyles.body1,
            color = valueColor,
        )
    }
}

/** 安装方式 key → 中文标签（历史里只存 key，旧记录为空时返回空串）。 */
fun installerModeLabel(key: String): String = when (key) {
    InstallerMode.STANDARD.key -> "默认安装"
    InstallerMode.SYSTEM.key -> "系统权限静默安装"
    InstallerMode.ROOT.key -> "Root 静默安装"
    InstallerMode.SHIZUKU.key -> "Shizuku"
    InstallerMode.DHIZUKU.key -> "Dhizuku"
    InstallerMode.THIRD_PARTY.key -> "第三方安装器"
    else -> ""
}