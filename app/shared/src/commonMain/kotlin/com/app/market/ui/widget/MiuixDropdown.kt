package com.app.market.ui.widget

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.app.market.ui.component.AppDropdownPopup
import com.app.market.ui.component.LocalPageGlassBackdrop
import com.app.market.ui.component.imageBackgroundCapsule
import com.app.market.ui.theme.isGlassMode
import com.app.market.i18n.appStringResource as stringResource
import com.app.market.resources.Res
import com.app.market.resources.no_options
import top.yukonga.miuix.kmp.basic.DropdownArrowEndAction
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.glass.GlassPopupAnchor
import top.yukonga.miuix.kmp.glass.GlassPopupItem
import top.yukonga.miuix.kmp.glass.glassPopupAnchorRow
import top.yukonga.miuix.kmp.glass.glassPopupAnchorValue
import top.yukonga.miuix.kmp.glass.rememberGlassPopupAnchor
import top.yukonga.miuix.kmp.theme.MiuixTheme

@Composable
fun MiuixDropdown(
    items: List<String>,
    selectedIndex: Int,
    onSelectedIndexChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    placeholder: String? = null,
    invertOnBackground: Boolean = false,
) {
    var expanded by remember { mutableStateOf(false) }
    val anchor = rememberGlassPopupAnchor()
    var rowBounds by remember { mutableStateOf(Rect.Zero) }
    val haptics = LocalHapticFeedback.current
    val actualEnabled = enabled && items.isNotEmpty()
    val popupOpen = expanded && actualEnabled

    LaunchedEffect(actualEnabled) {
        if (!actualEnabled) expanded = false
    }

    MiuixDropdownButton(
        text = items.getOrNull(selectedIndex) ?: placeholder ?: stringResource(Res.string.no_options),
        anchor = anchor,
        modifier = modifier.onGloballyPositioned { rowBounds = it.boundsInWindow() },
        enabled = actualEnabled,
        invertOnBackground = invertOnBackground,
        onClick = { expanded = true },
    )
    AppDropdownPopup(
        show = popupOpen,
        onDismissRequest = { expanded = false },
        anchorBounds = rowBounds,
        anchor = anchor,
    ) {
        items.forEachIndexed { index, text ->
            GlassPopupItem(
                text = text,
                selected = selectedIndex == index,
                onClick = {
                    if (expanded) {
                        haptics.performHapticFeedback(HapticFeedbackType.Confirm)
                        expanded = false
                        onSelectedIndexChange(index)
                    }
                },
            )
        }
    }
}

@Composable
internal fun MiuixDropdownButton(
    text: String,
    anchor: GlassPopupAnchor,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    invertOnBackground: Boolean = false,
    onClickLabel: String? = null,
    onClick: () -> Unit,
) {
    val haptics = LocalHapticFeedback.current
    val useCapsule = invertOnBackground && isGlassMode()
    val colors = MiuixTheme.colorScheme
    Box(
        modifier = modifier
            .glassPopupAnchorRow(anchor)
            // 整个胶囊跟随锚点淡出，展开时不拆卸正在采样壁纸的玻璃节点。
            .then(
                if (useCapsule) Modifier.glassPopupAnchorValue(anchor).imageBackgroundCapsule(
                    backdrop = LocalPageGlassBackdrop.current,
                    cornerRadius = 50.dp,
                    showShadow = true,
                    tintAlpha = 0f,
                ) else Modifier,
            )
            .clickable(
                interactionSource = null,
                indication = null,
                enabled = enabled,
                role = Role.DropdownList,
                onClickLabel = onClickLabel,
            ) {
                onClick()
                haptics.performHapticFeedback(HapticFeedbackType.ContextClick)
            }
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(
            modifier = if (useCapsule) Modifier else Modifier.glassPopupAnchorValue(anchor),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = text,
                modifier = Modifier.weight(1f, fill = false).padding(end = 8.dp),
                style = MiuixTheme.textStyles.subtitle,
                color = when {
                    !enabled -> colors.disabledOnSecondaryVariant
                    useCapsule -> colors.onBackground
                    else -> colors.onBackgroundVariant
                },
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            DropdownArrowEndAction(
                actionColor = if (enabled) colors.onSurfaceVariantActions else colors.disabledOnSecondaryVariant,
            )
        }
    }
}
