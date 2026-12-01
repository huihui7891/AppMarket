package com.app.market.domain.model.download

/**
 * 一个下载分片在某一时刻的位置与状态，仅用于绘制分片进度条。
 *
 * [from]/[to] 是闭区间字节偏移，[current] 是下一个待写入字节。
 */
data class DownloadPartState(
    val from: Long,
    val to: Long,
    val current: Long,
    /** 已被某个连接认领并在传输中。 */
    val active: Boolean = false,
    /** 连续失败次数达到上限后交给调度重试。 */
    val injured: Boolean = false,
) {
    val length: Long get() = (to - from + 1).coerceAtLeast(0L)
    val downloaded: Long get() = (minOf(current, to + 1) - from).coerceIn(0L, length)
    val isCompleted: Boolean get() = current > to
    /** 本分片完成度 0f..1f。 */
    val fraction: Float get() = if (length <= 0L) 0f else (downloaded.toDouble() / length).toFloat()
}