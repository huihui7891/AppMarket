package com.app.market.ui.component

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.app.market.ui.theme.glassAccentFill
import com.app.market.ui.theme.glassNeutralSolid
import com.app.market.ui.theme.isGlassMode
import top.yukonga.miuix.kmp.basic.ButtonDefaults

/**
 * 弹窗底部按钮行：左侧次要（灰）+ 右侧主要（蓝）。
 * 配色与设备信息页「保存 / 另存为模板」保持一致。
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
        AppButton(
            text = secondaryText,
            onClick = onSecondary,
            modifier = Modifier.weight(1f),
            cornerRadius = 100.dp,
            minHeight = 40.dp,
            insideMargin = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
            colors = if (glass) ButtonDefaults.buttonColors(
                color = glassNeutralSolid(),
                contentColor = ButtonDefaults.buttonColors().contentColor,
            ) else ButtonDefaults.buttonColors(),
            glassCapsule = true,
            glassPreserveContainer = true,
            glassCornerRadius = 50.dp,
            glassShowShadow = false,
        )
        Spacer(Modifier.width(16.dp))
        AppButton(
            text = primaryText,
            onClick = onPrimary,
            modifier = Modifier.weight(1f),
            cornerRadius = 100.dp,
            minHeight = 40.dp,
            insideMargin = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
            colors = if (glass) ButtonDefaults.buttonColors(
                color = glassAccentFill(),
                contentColor = ButtonDefaults.buttonColorsPrimary().contentColor,
            ) else ButtonDefaults.buttonColorsPrimary(),
            glassCapsule = true,
            glassPreserveContainer = true,
            glassCornerRadius = 50.dp,
            glassShowShadow = false,
        )
    }
}
