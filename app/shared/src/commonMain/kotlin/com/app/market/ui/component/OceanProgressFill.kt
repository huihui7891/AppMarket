package com.app.market.ui.component

import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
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
import kotlin.time.TimeSource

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

@Composable
internal fun animatedDownloadProgress(state: DownloadState): State<Float> {
    val target = ((state.progress ?: 0f) / 100f).coerceIn(0f, 1f)
    if (state.phase != DownloadPhase.DOWNLOADING && state.phase != DownloadPhase.QUEUED) {
        return rememberUpdatedState(target)
    }
    val motion = remember(state.taskKey) { DownloadProgressMotion(target) }
    LaunchedEffect(motion, target) {
        motion.moveTo(target, state.speedBps, state.apkSize)
    }
    return motion.progress
}

private class DownloadProgressMotion(initial: Float) {
    val progress = AnimationState(initial)
    private var previous = initial
    private var sampledAt = TimeSource.Monotonic.markNow()

    suspend fun moveTo(target: Float, speedBps: Long, size: Long) {
        if (target == previous) return
        val interval = (sampledAt.elapsedNow().inWholeMilliseconds / 1000f).coerceIn(0.1f, 0.7f)
        sampledAt = TimeSource.Monotonic.markNow()
        val delta = target - previous
        previous = target
        // 重新下载或总量修正时，以真实进度为准，不沿用上一段的速度。
        if (delta < 0f) {
            progress.animateTo(target, snap())
            return
        }

        // 百分比比测速窗口更新更快；限制滞后的网速对本段速率的影响。
        val observed = delta / interval
        val rate = if (speedBps > 0L && size > 0L) {
            val reported = (speedBps.toFloat() / size).coerceIn(observed * 0.5f, observed * 2f)
            observed * 0.6f + reported * 0.4f
        } else observed
        val distance = target - progress.value
        // 给下一次上报留出衔接余量；接近完成时缩短追赶时间，断流时最多走到已确认的位置。
        val duration = (distance / rate * 1.1f).coerceIn(interval * 1.2f, interval * 1.6f)
            .coerceAtMost(0.12f + (1f - target) / rate)
        // 贝塞尔起始斜率 = 上一帧速度 / 本段平均速度，末端平滑停下。
        val velocity = progress.velocity
        val slope = if (velocity > 0f) velocity * duration / distance else 1f
        val easing = CubicBezierEasing(0.25f, (slope * 0.25f).coerceIn(0f, 1f), 0.85f, 1f)
        progress.animateTo(target, tween((duration * 1000).toInt(), easing = easing), sequentialAnimation = velocity > 0f)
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