package com.app.market.ui.component

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import com.app.market.ui.theme.LocalAppBackgroundImage
import top.yukonga.miuix.kmp.basic.Card as MiuixCard
import top.yukonga.miuix.kmp.basic.CardColors
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.glass.GlassCard
import top.yukonga.miuix.kmp.glass.GlassCardDefaults
import top.yukonga.miuix.kmp.utils.PressFeedbackType

@Composable
fun BackgroundAwareCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = CardDefaults.CornerRadius,
    insideMargin: PaddingValues = CardDefaults.InsideMargin,
    colors: CardColors = if (LocalOs4Overlay.current) GlassCardDefaults.colors() else CardDefaults.defaultColors(),
    content: @Composable ColumnScope.() -> Unit,
) {
    if (LocalOs4Overlay.current) {
        GlassCard(modifier = modifier, cornerRadius = cornerRadius, insideMargin = insideMargin, colors = colors, content = content)
        return
    }
    val active = LocalAppBackgroundImage.current != null
    MiuixCard(
        modifier = if (active) modifier.backgroundCardMaterial(cornerRadius) else modifier.cardGlass(cornerRadius),
        cornerRadius = cornerRadius,
        insideMargin = insideMargin,
        colors = if (active) colors.copy(color = Color.Transparent) else colors,
        content = content,
    )
}

@Composable
fun BackgroundAwareCard(
    modifier: Modifier = Modifier,
    cornerRadius: Dp = CardDefaults.CornerRadius,
    insideMargin: PaddingValues = CardDefaults.InsideMargin,
    colors: CardColors = if (LocalOs4Overlay.current) GlassCardDefaults.colors() else CardDefaults.defaultColors(),
    pressFeedbackType: PressFeedbackType = PressFeedbackType.None,
    showIndication: Boolean = false,
    holdDownState: Boolean = false,
    onClick: (() -> Unit)? = null,
    onLongPress: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (LocalOs4Overlay.current) {
        GlassCard(
            modifier = modifier, cornerRadius = cornerRadius, insideMargin = insideMargin, colors = colors,
            pressFeedbackType = pressFeedbackType, showIndication = showIndication, holdDownState = holdDownState,
            onClick = onClick, onLongPress = onLongPress, content = content,
        )
        return
    }
    val active = LocalAppBackgroundImage.current != null
    MiuixCard(
        modifier = if (active) modifier.backgroundCardMaterial(cornerRadius) else modifier.cardGlass(cornerRadius),
        cornerRadius = cornerRadius,
        insideMargin = insideMargin,
        colors = if (active) colors.copy(color = Color.Transparent) else colors,
        pressFeedbackType = pressFeedbackType,
        showIndication = showIndication,
        holdDownState = holdDownState,
        onClick = onClick,
        onLongPress = onLongPress,
        content = content,
    )
}
