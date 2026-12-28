package com.app.market.ui.component

import com.app.market.resources.Res
import com.app.market.resources.installer_mode_third_party
import com.app.market.resources.installer_mode_root
import com.app.market.resources.installer_mode_system
import com.app.market.resources.installer_mode_default
import com.app.market.resources.close
import com.app.market.resources.failure_reason
import com.app.market.resources.view_app_detail
import com.app.market.resources.history_source
import com.app.market.resources.package_name
import com.app.market.i18n.appStringResource as stringResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.app.market.ui.theme.isGlassMode
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.app.market.domain.model.installer.InstallerMode
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.LocalDismissState
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.window.WindowBottomSheet
import com.app.market.ui.component.AppIcons

/**
 * 历史记录详情：对齐 InstallerX-Revived 的记录详情页——
 * 底部滑出面板、左上角 ✕ 关闭、每个字段「小灰标签 + 大号取值」竖排堆叠。
 * 绘制和关闭动画由共用的 HistorySheetDialog 管理。
 */
@Composable
fun HistoryDetailDialog(
    show: Boolean = true,
    title: String,
    packageName: String,
    rows: List<Pair<String, String>>,
    onDismiss: () -> Unit,
    sourceLabel: String? = null,
    onOpenSource: (() -> Unit)? = null,
    /** 失败原因（原始报错全文）；为 null 表示这条记录是成功的，不显示错误区。 */
    failureReason: String? = null,
) {
    HistorySheetDialog(show = show, title = title, onDismiss = onDismiss) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            DetailField(label = stringResource(Res.string.package_name), value = packageName)
            rows.forEach { (label, value) ->
                if (value.isNotBlank()) DetailField(label = label, value = value)
            }
            if (!sourceLabel.isNullOrBlank() && onOpenSource != null) {
                DetailField(
                    label = stringResource(Res.string.history_source),
                    value = stringResource(Res.string.view_app_detail, sourceLabel),
                    valueColor = MiuixTheme.colorScheme.primary,
                    onClick = onOpenSource,
                )
            }
            if (failureReason != null) {
                Column {
                    Text(stringResource(Res.string.failure_reason), color = MiuixTheme.colorScheme.onSurfaceVariantSummary, style = MiuixTheme.textStyles.footnote1)
                    Spacer(Modifier.height(3.dp))
                    ErrorDetails(raw = failureReason, color = MiuixTheme.colorScheme.error)
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

/** 更新历史、安装历史和历史版本共用的底部面板，跟随背景模式切换材质。 */
@Composable
fun HistorySheetDialog(
    show: Boolean,
    title: String,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    val closeAction: @Composable () -> Unit = {
        val dismissState = LocalDismissState.current
        IconButton(onClick = { dismissState?.invoke() ?: onDismiss() }) {
            Icon(
                imageVector = AppIcons.Close,
                contentDescription = stringResource(Res.string.close),
                tint = MiuixTheme.colorScheme.onSurface,
            )
        }
    }
    val insideMargin = DpSize(24.dp, 0.dp)
    if (isGlassMode()) {
        val backdrop = LocalPopupGlassBackdrop.current ?: LocalPageGlassBackdrop.current
        OverlayBottomSheet(
            show = show,
            title = title,
            backgroundColor = Color.Transparent,
            surface = {
                Modifier.backgroundCardMaterial(topRadius = cornerRadius, bottomRadius = 0.dp)
            },
            startAction = closeAction,
            insideMargin = insideMargin,
            onDismissRequest = onDismiss,
            renderInRootScaffold = true,
        ) {
            CompositionLocalProvider(
                LocalDialogGlassScope provides true,
                LocalPopupGlassBackdrop provides backdrop,
                content = content,
            )
        }
    } else {
        WindowBottomSheet(
            show = show,
            backgroundColor = MiuixTheme.colorScheme.surfaceContainerHigh,
            startAction = closeAction,
            title = title,
            insideMargin = insideMargin,
            onDismissRequest = onDismiss,
            content = content,
        )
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

/** 安装方式 key → 当前语言标签（历史里只存 key，旧记录为空时返回空串）。 */
@Composable
fun installerModeLabel(key: String): String = when (key) {
    InstallerMode.STANDARD.key -> stringResource(Res.string.installer_mode_default)
    InstallerMode.SYSTEM.key -> stringResource(Res.string.installer_mode_system)
    InstallerMode.ROOT.key -> stringResource(Res.string.installer_mode_root)
    InstallerMode.SHIZUKU.key -> "Shizuku"
    InstallerMode.DHIZUKU.key -> "Dhizuku"
    InstallerMode.THIRD_PARTY.key -> stringResource(Res.string.installer_mode_third_party)
    else -> ""
}