package com.app.market.ui.widget

// 照搬 ArpCut 的 MiuixDropdown（原自 miuix-kotlin-multiplatform contributors，Apache-2.0）
// SmallTitle 风格的排序下拉：粗体文字 + 上下双箭头，点击弹出选项菜单，选中项带勾。
// 弹出面板照抄 miuix-glass 官方 GlassDropdownPreference 的模式（InstallerX Revived 同款 OS4 交互）：
// MiuixPopupUtils.PopupLayout 窗口级承载 + GlassDropdownPopup（GlassMotion 弹出动画、value 淡出）。
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.ui.draw.blur
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import top.yukonga.miuix.kmp.basic.PopupPositionProvider
import top.yukonga.miuix.kmp.basic.Text
import com.app.market.ui.component.backgroundCapsuleMaterial
import com.app.market.ui.component.LocalPageGlassBackdrop
import com.app.market.ui.theme.LocalLiquidBottomBarStyle
import top.yukonga.miuix.kmp.glass.GlassPopupDefaults
import top.yukonga.miuix.kmp.material.GlassDefaults
import top.yukonga.miuix.kmp.material.GlassStyles
import androidx.compose.foundation.isSystemInDarkTheme
import top.yukonga.miuix.kmp.glass.GlassDropdownPopup
import top.yukonga.miuix.kmp.glass.GlassPopupItem
import top.yukonga.miuix.kmp.glass.glassPopupAnchorValue
import top.yukonga.miuix.kmp.glass.rememberGlassPopupAnchor
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.basic.ArrowUpDown
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.app.market.ui.theme.LocalOpaqueSurface
import com.app.market.ui.theme.LocalAppBackgroundImage
import top.yukonga.miuix.kmp.utils.MiuixPopupUtils

/** 其他页面（应用详情/下载页）下拉弹出沿用的定位器：锚点左对齐、下方展开、贴边收敛。 */
internal val DropdownWithStartMarginProvider = object : PopupPositionProvider {
    override fun calculatePosition(
        anchorBounds: IntRect,
        windowBounds: IntRect,
        layoutDirection: LayoutDirection,
        popupContentSize: IntSize,
        popupMargin: IntRect,
        alignment: PopupPositionProvider.Align,
    ): IntOffset {
        val offsetX = (if (layoutDirection == LayoutDirection.Ltr) {
            anchorBounds.left + 12.dp.value
        } else {
            anchorBounds.right - popupContentSize.width - 12.dp.value
        }).toInt()
        val offsetY = if (windowBounds.bottom - anchorBounds.bottom > popupContentSize.height) {
            anchorBounds.bottom + popupMargin.bottom
        } else if (anchorBounds.top - windowBounds.top > popupContentSize.height) {
            anchorBounds.top - popupContentSize.height - popupMargin.top
        } else {
            anchorBounds.top + anchorBounds.height / 2 - popupContentSize.height / 2
        }
        return IntOffset(
            x = offsetX.coerceIn(
                windowBounds.left,
                (windowBounds.right - popupContentSize.width - popupMargin.right).coerceAtLeast(windowBounds.left),
            ),
            y = offsetY.coerceIn(
                (windowBounds.top + popupMargin.top).coerceAtMost(
                    windowBounds.bottom - popupContentSize.height - popupMargin.bottom,
                ),
                windowBounds.bottom - popupContentSize.height - popupMargin.bottom,
            ),
        )
    }

    override fun getMargins(): PaddingValues = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
}

@Composable
fun MiuixDropdown(
    items: List<String>,
    selectedIndex: Int,
    onSelectedIndexChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    placeholder: String = "无选项",
    invertOnBackground: Boolean = false,
) {
    val isDropdownExpanded = remember { mutableStateOf(false) }
    val mounted = remember { mutableStateOf(false) }
    var popupVisible by remember { mutableStateOf(false) }
    var pendingSelection by remember { mutableStateOf<Int?>(null) }
    val currentOnSelectedIndexChange by rememberUpdatedState(onSelectedIndexChange)
    val anchor = rememberGlassPopupAnchor()
    var rowBounds by remember { mutableStateOf(Rect.Zero) }
    val hapticFeedback = LocalHapticFeedback.current
    val pageBackdrop = if (LocalAppBackgroundImage.current != null) com.app.market.ui.component.LocalPopupGlassBackdrop.current ?: LocalPageGlassBackdrop.current else null
    val backgroundStyle = LocalLiquidBottomBarStyle.current
    val isDark = isSystemInDarkTheme()
    val invert = invertOnBackground && LocalAppBackgroundImage.current != null
    // Animate only the background-mode source switcher; the popup keeps its own motion.
    val blurEnabled = invert
    val anchorBlur by animateDpAsState(
        targetValue = if (blurEnabled && isDropdownExpanded.value) 8.dp else 0.dp,
        animationSpec = tween(durationMillis = 180),
        label = "sourceSwitchAnchorBlur",
    )
    val popupBlur by animateDpAsState(
        targetValue = if (blurEnabled && !popupVisible) 8.dp else 0.dp,
        animationSpec = tween(durationMillis = 220),
        label = "sourceSwitchPopupBlur",
    )
    val itemsNotEmpty = items.isNotEmpty()
    val actualEnabled = enabled && itemsNotEmpty
    val interaction = remember { MutableInteractionSource() }
    // 面板退场动画完成后再卸载弹出层（GlassDropdownPopup 要求组合保持到退场结束）
    LaunchedEffect(isDropdownExpanded.value, mounted.value) {
        if (isDropdownExpanded.value && mounted.value) {
            androidx.compose.runtime.withFrameNanos { }
            popupVisible = true
        } else {
            popupVisible = false
            if (mounted.value) {
                // 仅用于退场动画结束后卸载弹层，不影响选择生效时机
                delay(700)
                mounted.value = false
            }
        }
    }
    Box(modifier = modifier) {
        Row(
            modifier = Modifier
                .onGloballyPositioned { rowBounds = it.boundsInWindow() }
                .glassPopupAnchorValue(anchor)
                .then(if (blurEnabled) Modifier.blur(anchorBlur) else Modifier)
                .then(if (invert) Modifier.backgroundCapsuleMaterial() else Modifier)
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    enabled = actualEnabled,
                    onClick = {
                        if (!isDropdownExpanded.value) mounted.value = true
                        isDropdownExpanded.value = !isDropdownExpanded.value
                        if (isDropdownExpanded.value) {
                            hapticFeedback.performHapticFeedback(HapticFeedbackType.ContextClick)
                        }
                    },
                )
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val textColor = if (actualEnabled) {
                if (invert) {
                    if (MiuixTheme.colorScheme.onBackground.luminance() > 0.5f) Color.White else Color.Black
                } else MiuixTheme.colorScheme.onBackgroundVariant
            } else {
                MiuixTheme.colorScheme.disabledOnSecondaryVariant
            }
            Text(
                text = items.getOrNull(selectedIndex) ?: placeholder,
                style = MiuixTheme.textStyles.subtitle,
                color = textColor,
            )
            val iconColor = if (actualEnabled) {
                MiuixTheme.colorScheme.onSurfaceVariantActions
            } else {
                MiuixTheme.colorScheme.disabledOnSecondaryVariant
            }
            Image(
                modifier = Modifier.size(10.dp, 16.dp),
                imageVector = MiuixIcons.Basic.ArrowUpDown,
                colorFilter = ColorFilter.tint(iconColor),
                contentDescription = "展开选项",
            )
        }
        if (mounted.value) {
            val popupColors = if (LocalAppBackgroundImage.current != null) {
                MiuixTheme.colorScheme.copy(surface = LocalOpaqueSurface.current, background = LocalOpaqueSurface.current)
            } else MiuixTheme.colorScheme
            MiuixTheme(colors = popupColors) {
            MiuixPopupUtils.PopupLayout(
                visible = mounted,
                enableWindowDim = false,
                enableBackHandler = true,
                enterTransition = EnterTransition.None,
                exitTransition = ExitTransition.None,
                renderInRootScaffold = true,
            ) {
                Box(
                    modifier = Modifier.fillMaxSize()
                        .then(if (blurEnabled) Modifier.blur(popupBlur) else Modifier),
                ) {
                    GlassDropdownPopup(
                        show = popupVisible,
                        onDismissRequest = { isDropdownExpanded.value = false },
                        anchorBounds = rowBounds,
                        backdrop = pageBackdrop,
                        visuals = com.app.market.ui.component.backgroundAwarePopupVisuals(isDark),
                        anchor = anchor,
                    ) {
                        items.forEachIndexed { index, text ->
                            GlassPopupItem(
                                text = text,
                                selected = selectedIndex == index,
                                onClick = {
                                    if (isDropdownExpanded.value) {
                                        hapticFeedback.performHapticFeedback(HapticFeedbackType.Confirm)
                                        onSelectedIndexChange(index)
                                        isDropdownExpanded.value = false
                                    }
                                },
                            )
                        }
            }
            }
        }
    }
}
    }
}