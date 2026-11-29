package com.app.market.ui.component

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import kotlin.math.sin

/** 海浪进度填充：更新页拉取进度条与下载进度按钮共用。 */
@Composable
fun OceanProgressFill(progress: Float, color: Color, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "oceanWave")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * kotlin.math.PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing)),
        label = "oceanWavePhase",
    )
    Canvas(modifier) {
        val fraction = progress.coerceIn(0f, 1f)
        if (fraction <= 0f) return@Canvas
        val edge = size.width * fraction
        // 双层海浪：后层振幅大、相位超前、半透明；前层振幅小、正常色，叠加出纵深
        drawWaveLayer(edge, 7.dp.toPx(), phase + (kotlin.math.PI * 0.7).toFloat(), color.copy(alpha = color.alpha * 0.45f))
        drawWaveLayer(edge, 4.dp.toPx(), phase, color)
    }
}

/**
 * 下载进度按钮专用海浪：与更新页的 OceanProgressFill 分离，互不影响。
 * 振幅小（按钮高度只有 34dp），波形用贝塞尔曲线绘制，边缘圆润。
 */
@Composable
fun DownloadWaveFill(progress: Float, color: Color, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "downloadWave")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * kotlin.math.PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing)),
        label = "downloadWavePhase",
    )
    Canvas(modifier) {
        val fraction = progress.coerceIn(0f, 1f)
        if (fraction <= 0f) return@Canvas
        val edge = size.width * fraction
        // 后层略大、相位超前、半透明；前层为正常色，振幅都控制在按钮高度的小比例内
        drawSmoothWaveLayer(edge, 2.5.dp.toPx(), phase + (kotlin.math.PI * 0.7).toFloat(), color.copy(alpha = color.alpha * 0.45f))
        drawSmoothWaveLayer(edge, 1.5.dp.toPx(), phase, color)
    }
}

/** 贝塞尔曲线版海浪：每段用三次贝塞尔连接，波形圆润、无折线感。 */
fun DrawScope.drawSmoothWaveLayer(edge: Float, maxAmplitude: Float, phase: Float, color: Color) {
    val amplitude = minOf(maxAmplitude, edge, size.width - edge).coerceAtLeast(0f)
    val segments = 4
    val cycles = 1.5f
    fun xAt(y: Float): Float {
        val t = y / size.height
        return edge + amplitude * sin(phase + t * 2f * kotlin.math.PI.toFloat() * cycles)
    }
    val path = Path().apply {
        moveTo(0f, 0f)
        lineTo(xAt(0f).coerceIn(0f, size.width), 0f)
        for (i in 0 until segments) {
            val y0 = size.height * i / segments
            val y1 = size.height * (i + 1) / segments
            val h = (y1 - y0) / 3f
            // 控制点沿切线方向取 1/3 段高，保证相邻段平滑衔接
            val c1x = xAt(y0 + h).coerceIn(0f, size.width)
            val c2x = xAt(y1 - h).coerceIn(0f, size.width)
            cubicTo(c1x, y0 + h, c2x, y1 - h, xAt(y1).coerceIn(0f, size.width), y1)
        }
        lineTo(0f, size.height)
        close()
    }
    drawPath(path, color)
}

fun DrawScope.drawWaveLayer(edge: Float, maxAmplitude: Float, phase: Float, color: Color) {
    val amplitude = minOf(maxAmplitude, edge, size.width - edge).coerceAtLeast(0f)
    val steps = 32
    val path = Path().apply {
        moveTo(0f, 0f)
        for (step in 0..steps) {
            val y = size.height * step / steps
            val x = edge + amplitude * sin(phase + step * (2f * kotlin.math.PI.toFloat() * 1.5f / steps))
            lineTo(x.coerceIn(0f, size.width), y)
        }
        lineTo(0f, size.height)
        close()
    }
    drawPath(path, color)
}