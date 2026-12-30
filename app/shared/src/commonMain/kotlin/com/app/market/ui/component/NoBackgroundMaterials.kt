package com.app.market.ui.component

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.offset
import com.app.market.ui.theme.LocalAppDarkTheme
import com.app.market.ui.theme.LocalCardGlass
import top.yukonga.miuix.kmp.glass.glassPanel
import top.yukonga.miuix.kmp.material.GlassEdgeStrokes
import top.yukonga.miuix.kmp.material.GlassShadows
import top.yukonga.miuix.kmp.material.GlassShape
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

@Composable
internal fun Modifier.cardGlass(radius: Dp, isFirst: Boolean = true, isLast: Boolean = true): Modifier {
    if (!LocalCardGlass.current) return this
    val dark = LocalAppDarkTheme.current
    // 只绘制外沿柔光，底色、渐变与按压反馈仍由卡片本身绘制。
    val panel = Modifier.glassPanel(
        backdrop = null,
        shape = remember(radius) { GlassShape(radius) },
        style = GlassDefaults.style(dark),
        stroke = GlassEdgeStrokes.forTheme(dark),
        shadow = GlassShadows.Regular,
        fallback = Modifier,
    )
    if (isFirst && isLast) return then(panel)

    // 将分段相接处的圆角和横边延伸到行外再裁掉，只保留整组卡片的外轮廓。
    val top = if (isFirst) 0.dp else radius
    val bottom = if (isLast) 0.dp else radius
    return drawWithContent {
        val outset = GlassShadows.Regular.radius * 2
        clipRect(-outset, if (isFirst) -outset else 0f, size.width + outset, size.height + if (isLast) outset else 0f) {
            this@drawWithContent.drawContent()
        }
    }.layout { measurable, constraints ->
        val y = top.roundToPx()
        val extra = y + bottom.roundToPx()
        val panelRow = measurable.measure(constraints.offset(vertical = extra))
        layout(panelRow.width, panelRow.height - extra) { panelRow.place(0, -y) }
    }.then(panel).padding(top = top, bottom = bottom)
}

/** Plain segmented cards keep the original squircle/brush rendering. */
@Composable
internal fun Modifier.plainSegmentMaterial(topCorner: Dp, bottomCorner: Dp, color: Color, brush: Brush?): Modifier = when {
    topCorner == 0.dp && bottomCorner == 0.dp ->
        if (brush != null) background(brush) else background(color)
    brush != null -> squircleClip(topCorner, topCorner, bottomCorner, bottomCorner).background(brush)
    else -> squircleSurface(color, topCorner, topCorner, bottomCorner, bottomCorner)
}
