package com.app.market.ui.component

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.app.market.ui.theme.isGlassMode
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 弹窗底部按钮行：左侧次要（灰色）+ 右侧主要（蓝色）。
 * 背景模式下两枚按钮都挂液态玻璃胶囊，与清除历史弹窗保持一致。
 */
@Composable
fun DialogActions(
    secondaryText: String,
    onSecondary: () -> Unit,
    primaryText: String,
    onPrimary: () -> Unit,
) {
    val glass = isGlassMode()
    Row(modifier = Modifier.fillMaxWidth()) {
        AppTextButton(
            modifier = Modifier.weight(1f),
            text = secondaryText,
            glassCapsule = true,
            colors = if (glass) {
                ButtonDefaults.textButtonColors(textColor = MiuixTheme.colorScheme.onSurface).copy(
                    disabledTextColor = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.4f),
                )
            } else ButtonDefaults.textButtonColors(),
            onClick = onSecondary,
        )
        Spacer(Modifier.width(16.dp))
        AppTextButton(
            modifier = Modifier.weight(1f),
            text = primaryText,
            glassCapsule = true,
            colors = if (glass) {
                ButtonDefaults.textButtonColors(textColor = MiuixTheme.colorScheme.primary).copy(
                    disabledTextColor = MiuixTheme.colorScheme.primary.copy(alpha = 0.4f),
                )
            } else ButtonDefaults.textButtonColorsPrimary(),
            onClick = onPrimary,
        )
    }
}