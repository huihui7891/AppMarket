package com.app.market.ui.component

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import com.app.market.domain.model.download.DownloadPhase
import com.app.market.domain.model.download.DownloadState
import com.app.market.domain.model.download.taskKey
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.sin

/** 更新检查小进度条与概览卡片的双层海浪填充。 */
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
        // 后层振幅略大、半透明；两层振幅都按画布高度缩放，避免小进度条的浪尖过陡。
        drawSmoothWaveLayer(edge, size.height * 0.12f, phase + (kotlin.math.PI * 0.7).toFloat(), color.copy(alpha = color.alpha * 0.45f))
        drawSmoothWaveLayer(edge, size.height * 0.07f, phase, color)
    }
}

// iOS Core Animation 的 easeOut。高频更新时从当前显示值继续向新目标移动。
private val DownloadEaseOut = CubicBezierEasing(0f, 0f, 0.58f, 1f)

@Composable
internal fun animatedDownloadProgress(state: DownloadState): State<Float> {
    val target = ((state.progress ?: 0f) / 100f).coerceIn(0f, 1f)
    if (state.phase != DownloadPhase.QUEUED && state.phase != DownloadPhase.DOWNLOADING) {
        return rememberUpdatedState(target)
    }
    return key(state.taskKey) {
        animateFloatAsState(
            targetValue = target,
            animationSpec = tween(durationMillis = if (target == 1f) 90 else 160, easing = DownloadEaseOut),
            label = "downloadProgress",
        )
    }
}

/** 下载进度按钮专用海浪，振幅比例比更新页小。 */
@Composable
fun DownloadWaveFill(progress: State<Float>, color: Color, modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "downloadWave")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = (2f * kotlin.math.PI).toFloat(),
        animationSpec = infiniteRepeatable(tween(1800, easing = LinearEasing)),
        label = "downloadWavePhase",
    )
    Canvas(modifier) {
        val fraction = progress.value
        if (fraction <= 0f) return@Canvas
        val edge = size.width * fraction
        // 后层略大、相位超前、半透明；前层为正常色，振幅都控制在按钮高度的小比例内
        drawSmoothWaveLayer(edge, size.height * 0.075f, phase + (kotlin.math.PI * 0.7).toFloat(), color.copy(alpha = color.alpha * 0.45f))
        drawSmoothWaveLayer(edge, size.height * 0.045f, phase, color)
    }
}

/** 贝塞尔曲线版海浪：每段用三次贝塞尔连接，波形圆润、无折线感。 */
private fun DrawScope.drawSmoothWaveLayer(edge: Float, maxAmplitude: Float, phase: Float, color: Color) {
    if (size.width <= 0f || size.height <= 0f) return
    // 波长沿填充边缘纵向计算：宽而薄的条只显示一段舒缓的波形，较高的条可容纳更多波峰。
    val wavelength = size.width * 0.055f + size.height * 0.5f
    val angularFrequency = 2f * kotlin.math.PI.toFloat() / wavelength
    val amplitude = minOf(maxAmplitude, wavelength * 0.15f, edge, size.width - edge).coerceAtLeast(0f)
    val segments = ceil(size.height / wavelength * 4f).toInt().coerceAtLeast(1)
    fun xAt(y: Float): Float = edge + amplitude * sin(phase + y * angularFrequency)
    fun slopeAt(y: Float): Float = amplitude * angularFrequency * cos(phase + y * angularFrequency)
    val path = Path().apply {
        moveTo(0f, 0f)
        lineTo(xAt(0f).coerceIn(0f, size.width), 0f)
        for (i in 0 until segments) {
            val y0 = size.height * i / segments
            val y1 = size.height * (i + 1) / segments
            val h = (y1 - y0) / 3f
            // 相邻曲线在接点使用同一条切线，避免出现折角。
            val c1x = xAt(y0) + h * slopeAt(y0)
            val c2x = xAt(y1) - h * slopeAt(y1)
            cubicTo(c1x, y0 + h, c2x, y1 - h, xAt(y1), y1)
        }
        lineTo(0f, size.height)
        close()
    }
    drawPath(path, color)
}