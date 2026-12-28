package com.app.market.ui.util

import com.app.market.i18n.appStringOrNull
import com.app.market.domain.model.market.MarketAppInfo
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.number
import kotlinx.datetime.toLocalDateTime
import kotlinx.datetime.todayIn
import kotlin.math.round
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.time.Instant

/** 大小标签：不足 1000MB 显示 "12.3MB"，否则 "1.5GB"；非正数返回空串。 */
fun formatSize(size: Long): String {
    if (size <= 0) return ""
    val mb = size / 1024.0 / 1024.0
    val scaledMb = round(mb * 10).toLong()
    if (scaledMb < 10_000) return "${scaledMb / 10}.${scaledMb % 10}MB"
    // GB 档按「截断」显示，与小米商店一致：1748020KB(1.667GiB) 显示 1.6GB，而不是四舍五入成 1.7GB
    val scaledGb = (mb / 1024 * 10).toLong()
    return "${scaledGb / 10}.${scaledGb % 10}GB"
}

private const val WAN = 10_000L
private const val YI = 100_000_000L

/**
 * 人类可读的计数：低于一万显示原值，一万及以上用「万」，一亿及以上用「亿」，
 * 例如 50000 -> "5万"、123456 -> "12.3万"、250000000 -> "2.5亿"。非正数返回空串。
 */
fun formatCount(count: Long): String {
    if (count <= 0) return ""
    val smallUnit = appStringOrNull("count_small_divisor")?.toLongOrNull()?.takeIf { it > 0 } ?: WAN
    val bigUnit = appStringOrNull("count_big_divisor")?.toLongOrNull()?.takeIf { it > smallUnit } ?: YI
    val smallSuffix = appStringOrNull("count_unit_small") ?: "万"
    val bigSuffix = appStringOrNull("count_unit_big") ?: "亿"
    return when {
        count < smallUnit -> count.toString()
        count < bigUnit -> oneDecimal(count, smallUnit) + smallSuffix
        else -> oneDecimal(count, bigUnit) + bigSuffix
    }
}

/** 「今日」应用卡片副标题，优先展示商店分类和安装次数。 */
fun MarketAppInfo.todayAppSummary(): String = buildList {
    category.trim().takeIf(String::isNotBlank)?.let(::add)
    formatCount(downloadCount).takeIf(String::isNotBlank)?.let { count ->
        add(appStringOrNull("today_install_count", count) ?: "${count}次安装")
    }
}.joinToString(" | ").ifBlank { publisherName.ifBlank { packageName } }

/** 今日奖项标签：标题已经是应用名时不重复显示应用名。 */
fun todayAwardLabel(awardName: String, title: String, appName: String?): String {
    val normalizedTitle = title.trim()
    return if (normalizedTitle.isBlank() || normalizedTitle == appName?.trim()) {
        awardName
    } else {
        "$awardName · $normalizedTitle"
    }
}

/** 以 [unit] 为单位缩放并保留一位小数，整数时省略小数部分（5.0 -> "5"）。 */
private fun oneDecimal(value: Long, unit: Long): String {
    val scaled = round(value.toDouble() / unit * 10).toLong()
    return if (scaled % 10 == 0L) "${scaled / 10}" else "${scaled / 10}.${scaled % 10}"
}

@OptIn(ExperimentalTime::class)
fun localDateOf(epochMillis: Long): LocalDate =
    Instant.fromEpochMilliseconds(epochMillis).toLocalDateTime(TimeZone.currentSystemDefault()).date

@OptIn(ExperimentalTime::class)
fun currentLocalDate(): LocalDate = Clock.System.todayIn(TimeZone.currentSystemDefault())

/** "2026年11月16日 12:31" 完整日期时间标签（系统时区）。 */
@OptIn(ExperimentalTime::class)
fun formatDateTimeFull(epochMillis: Long): String {
    val dateTime = Instant.fromEpochMilliseconds(epochMillis)
        .toLocalDateTime(TimeZone.currentSystemDefault())
    val hour = dateTime.hour.toString().padStart(2, '0')
    val minute = dateTime.minute.toString().padStart(2, '0')
    return appStringOrNull(
        "date_time_full",
        dateTime.year,
        dateTime.month.number,
        dateTime.day,
        hour,
        minute,
    ) ?: "${dateTime.year}年${dateTime.month.number}月${dateTime.day}日 $hour:$minute"
}

/** "HH:mm" 时刻标签（系统时区）。 */
@OptIn(ExperimentalTime::class)
fun formatTimeHm(epochMillis: Long): String {
    val time = Instant.fromEpochMilliseconds(epochMillis).toLocalDateTime(TimeZone.currentSystemDefault()).time
    return "${time.hour.toString().padStart(2, '0')}:${time.minute.toString().padStart(2, '0')}"
}
