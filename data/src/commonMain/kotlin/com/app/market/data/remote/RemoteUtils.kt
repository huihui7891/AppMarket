package com.app.market.data.remote

import com.app.market.domain.model.market.MarketAppInfo
import com.app.market.domain.model.market.SearchPage
import io.ktor.http.encodeURLParameter
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.LocalDate
import kotlinx.datetime.TimeZone
import kotlinx.datetime.atStartOfDayIn
import kotlin.random.Random

/** 表单体 / 查询参数统一编码，供各来源协议复用。 */
internal fun urlEncodeParameters(values: Map<String, String>): String =
    values.entries.joinToString("&") { (key, value) ->
        "${key.encodeURLParameter()}=${value.encodeURLParameter()}"
    }

internal fun Long.kibToBytes(): Long = if (this > 0L) this * 1024L else 0L

internal fun Long.secondsToMillis(): Long = if (this > 0L) this * 1000L else 0L

internal fun randomHex(bytes: Int): String = Random.nextBytes(bytes).joinToString("") { byte ->
    (byte.toInt() and 0xff).toString(16).padStart(2, '0')
}

@OptIn(kotlin.time.ExperimentalTime::class)
internal fun marketDate(raw: String): Long = runCatching {
    LocalDate.parse(raw.take(10)).atStartOfDayIn(TimeZone.of("Asia/Shanghai")).toEpochMilliseconds()
}.getOrDefault(0L)

internal fun marketDownloadCount(raw: String): Long {
    val value = raw.trim().replace(",", "")
    val unit = when {
        '亿' in value -> 100_000_000
        '万' in value -> 10_000
        else -> 1
    }
    return ((value.takeWhile { it.isDigit() || it == '.' }.toDoubleOrNull() ?: 0.0) * unit).toLong()
}

/** 只为列表无法判定的条目补查详情；等待并发名额也计入超时，单条失败保留原始信息。 */
internal suspend fun SearchPage.resolveAvailability(
    needsCheck: (MarketAppInfo) -> Boolean,
    lookup: suspend (MarketAppInfo) -> MarketAppInfo,
): SearchPage = coroutineScope {
    val slots = Semaphore(4)
    val resolved = items.map { app ->
        async {
            if (!needsCheck(app)) return@async app
            try {
                withTimeoutOrNull(4_000L) { slots.withPermit { lookup(app) } } ?: app
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                app
            }
        }
    }.awaitAll()
    copy(items = resolved)
}
