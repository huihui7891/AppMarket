package com.app.market.platform

import android.os.Build
import android.view.FrameMetrics
import android.view.Window
import com.app.market.domain.diagnostic.AppLog

/** 按页面汇总，避免逐帧写日志。旧系统没有帧期限，用当前刷新周期估算。 */
internal class FrameStats : Window.OnFrameMetricsAvailableListener {
    private var page = AppLog.screen
    private var count = 0
    private var slow = 0
    private var worst = 0L
    private var layout = 0L
    private var draw = 0L

    override fun onFrameMetricsAvailable(window: Window, metrics: FrameMetrics, dropCountSinceLastInvocation: Int) {
        val screen = AppLog.screen
        if (page != screen) {
            flush()
            page = screen
        }
        val duration = metrics.getMetric(FrameMetrics.TOTAL_DURATION)
        if (duration <= 0) return
        val deadline = if (Build.VERSION.SDK_INT >= 31) metrics.getMetric(FrameMetrics.DEADLINE) else 0L
        val budget = if (deadline > 0) deadline else (1_000_000_000 / (window.decorView.display?.refreshRate ?: 60f)).toLong()
        count++
        if (duration > budget) slow++
        worst = maxOf(worst, duration)
        layout += metrics.getMetric(FrameMetrics.LAYOUT_MEASURE_DURATION)
        draw += metrics.getMetric(FrameMetrics.DRAW_DURATION)
        if (count >= 120) flush()
    }

    fun flush() {
        if (count == 0) return
        AppLog.performanceSink?.invoke(
            "screen=$page frames=$count overBudget=$slow maxMs=${worst / 1_000_000} " +
                "avgLayoutUs=${layout / count / 1000} avgDrawUs=${draw / count / 1000}",
        )
        count = 0
        slow = 0
        worst = 0L
        layout = 0L
        draw = 0L
    }
}
