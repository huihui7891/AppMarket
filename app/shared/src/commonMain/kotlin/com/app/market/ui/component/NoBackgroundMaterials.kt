package com.app.market.ui.component

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import top.yukonga.miuix.kmp.squircle.squircleClip
import top.yukonga.miuix.kmp.squircle.squircleSurface
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.glass.GlassPopupDefaults
import top.yukonga.miuix.kmp.glass.GlassPopupVisuals
import top.yukonga.miuix.kmp.material.GlassDefaults

/** 无背景模式：miuix 原生弹窗材质，不做任何覆盖。 */
@Composable
internal fun noBackgroundPopupVisuals(isDark: Boolean): GlassPopupVisuals =
    GlassPopupDefaults.visuals(style = GlassDefaults.style(isDark))


/** Plain segmented cards keep the original squircle/brush rendering. */
@Composable
internal fun Modifier.plainSegmentMaterial(topCorner: Dp, bottomCorner: Dp, color: Color, brush: Brush?): Modifier = when {
    topCorner == 0.dp && bottomCorner == 0.dp ->
        if (brush != null) background(brush) else background(color)
    brush != null -> squircleClip(topCorner, topCorner, bottomCorner, bottomCorner).background(brush)
    else -> squircleSurface(color, topCorner, topCorner, bottomCorner, bottomCorner)
}
