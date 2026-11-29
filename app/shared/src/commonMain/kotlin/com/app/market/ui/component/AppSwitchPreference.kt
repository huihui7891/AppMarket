package com.app.market.ui.component

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.app.market.ui.theme.LocalAppBackgroundImage
import top.yukonga.miuix.kmp.basic.BasicComponent
import top.yukonga.miuix.kmp.basic.BasicComponentColors
import top.yukonga.miuix.kmp.basic.BasicComponentDefaults
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.SwitchColors
import top.yukonga.miuix.kmp.basic.SwitchDefaults
import top.yukonga.miuix.kmp.preference.SwitchPreference as MiuixSwitchPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * 紧凑开关：开关本体。配色/材质与榜单页「仅看未安装」开关、[AppSwitchPreference] 完全一致。
 * 背景模式走液态玻璃胶囊 + 0.65/0.16 轨道色；无背景走 Miuix 原生。
 */
@Composable
fun AppSwitch(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    keepColorsWhenDisabled: Boolean = false,
) {
    val colors = glassSwitchColors().let { base ->
        if (keepColorsWhenDisabled) {
            val scheme = MiuixTheme.colorScheme
            base.copy(
                disabledCheckedThumbColor = scheme.onPrimary,
                disabledUncheckedThumbColor = scheme.onSecondary,
                disabledCheckedTrackColor = if (LocalAppBackgroundImage.current != null) {
                    scheme.primary.copy(alpha = 0.65f)
                } else scheme.primary,
                disabledUncheckedTrackColor = if (LocalAppBackgroundImage.current != null) {
                    scheme.onSurface.copy(alpha = 0.16f)
                } else scheme.secondary,
            )
        } else base
    }
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        enabled = enabled,
        modifier = if (LocalAppBackgroundImage.current != null) modifier.backgroundCapsuleMaterial() else modifier,
        colors = colors,
    )
}

/** 与榜单开关同一套轨道色：背景模式半透明，无背景用 Miuix 默认。 */
@Composable
private fun glassSwitchColors(): SwitchColors =
    if (LocalAppBackgroundImage.current == null) {
        SwitchDefaults.switchColors()
    } else {
        SwitchDefaults.switchColors(
            checkedTrackColor = MiuixTheme.colorScheme.primary.copy(alpha = 0.65f),
            uncheckedTrackColor = MiuixTheme.colorScheme.onSurface.copy(alpha = 0.16f),
        )
    }

/**
 * 设置项开关整行。无背景走 Miuix 原生 SwitchPreference；背景模式下改用 BasicComponent +
 * 与榜单完全相同的玻璃 Switch，保证全 App 开关配色/材质统一，禁用态不发白。
 */
@Composable
fun AppSwitchPreference(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    title: String,
    modifier: Modifier = Modifier,
    titleColor: BasicComponentColors = BasicComponentDefaults.titleColor(),
    summary: String? = null,
    summaryColor: BasicComponentColors = BasicComponentDefaults.summaryColor(),
    startAction: @Composable (() -> Unit)? = null,
    endActions: @Composable RowScope.() -> Unit = {},
    bottomAction: (@Composable () -> Unit)? = null,
    switchColors: SwitchColors = SwitchDefaults.switchColors(),
    insideMargin: PaddingValues = BasicComponentDefaults.InsideMargin,
    holdDownState: Boolean = false,
    enabled: Boolean = true,
    keepColorsWhenDisabled: Boolean = false,
) {
    val resolvedTitleColor = if (keepColorsWhenDisabled) titleColor.copy(disabledColor = titleColor.color) else titleColor
    val resolvedSummaryColor = if (keepColorsWhenDisabled) summaryColor.copy(disabledColor = summaryColor.color) else summaryColor
    val colorScheme = MiuixTheme.colorScheme
    // 禁用态保留正常配色（修代理启动期间整行发白）；背景模式下再叠加玻璃轨道色。
    val defaultSwitchColors = if (keepColorsWhenDisabled) {
        switchColors.copy(
            disabledCheckedThumbColor = colorScheme.onPrimary,
            disabledUncheckedThumbColor = colorScheme.onSecondary,
            disabledCheckedTrackColor = colorScheme.primary,
            disabledUncheckedTrackColor = colorScheme.secondary,
        )
    } else switchColors
    if (LocalAppBackgroundImage.current == null) {
        MiuixSwitchPreference(
            checked = checked, onCheckedChange = onCheckedChange, title = title, modifier = modifier,
            titleColor = resolvedTitleColor, summary = summary, summaryColor = resolvedSummaryColor,
            startAction = startAction, endActions = endActions, bottomAction = bottomAction,
            switchColors = defaultSwitchColors, insideMargin = insideMargin, holdDownState = holdDownState, enabled = enabled,
        )
        return
    }
    val glassColors = glassSwitchColors().let { base ->
        if (keepColorsWhenDisabled) {
            base.copy(
                disabledCheckedTrackColor = colorScheme.primary.copy(alpha = 0.65f),
                disabledUncheckedTrackColor = colorScheme.onSurface.copy(alpha = 0.16f),
            )
        } else base
    }
    BasicComponent(
        modifier = modifier, title = title, titleColor = resolvedTitleColor, summary = summary,
        summaryColor = resolvedSummaryColor, startAction = startAction, insideMargin = insideMargin,
        bottomAction = bottomAction, role = Role.Switch, holdDownState = holdDownState, enabled = enabled,
        onClick = { if (enabled) onCheckedChange(!checked) },
        endActions = {
            Row(Modifier.padding(end = 8.dp).align(Alignment.CenterVertically).weight(1f, fill = false)) { endActions() }
            Switch(
                checked = checked, onCheckedChange = onCheckedChange, enabled = enabled,
                modifier = Modifier.backgroundCapsuleMaterial(),
                colors = glassColors,
            )
        },
    )
}