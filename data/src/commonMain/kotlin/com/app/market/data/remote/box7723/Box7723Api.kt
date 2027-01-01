package com.app.market.data.remote.box7723

import com.app.market.data.remote.marketDate
import com.app.market.data.remote.marketDownloadCount
import com.app.market.data.remote.resolveAvailability
import com.app.market.domain.exception.MarketException
import com.app.market.domain.model.download.DownloadMeta
import com.app.market.domain.model.market.AppComment
import com.app.market.domain.model.market.AppComments
import com.app.market.domain.model.market.AppDetail
import com.app.market.domain.model.market.AppScreenshot
import com.app.market.domain.model.market.AppSource
import com.app.market.domain.model.market.MarketAppInfo
import com.app.market.domain.model.market.ScreenshotOrientation
import com.app.market.domain.model.market.SearchPage
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.encodeURLParameter
import io.ktor.http.isSuccess
import io.ktor.utils.io.readBuffer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

internal data class Box7723ApiConfig(
    val baseUrl: String = "https://3g.7723.cn",
)

private const val DefaultPageLimit = 20
private const val UserAgentMobile =
    "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/120.0.0.0 Mobile Safari/537.36"

private val HtmlTag = Regex("<[^>]+>")
private val ItemPairPattern = Regex("""<p class="item-l">([^<]+)</p>\s*<p class="item-r">([\s\S]*?)</p>""")
private val ScreenshotPattern = Regex("""<img\b[^>]*?\b(?:data-src|src)="([^"]*/attachments/jietu/[^"]+)"""")
private val EditorIntroPattern = Regex("""<p class="detail-phrase__des">([\s\S]*?)</p>""")
private val AppDescPattern = Regex("""<div class="detail-introduce__con[^>]*>([\s\S]*?)<div class="more |<div class="detail-desc__info"[^>]*>\s*<p[^>]*>([\s\S]*?)</p>""")
private val TitlePattern = Regex("""<h1 class="words"[^>]*>([^<]+)</h1>""")
private val IconPattern = Regex("""<img[^>]+src="([^"]+/attachments/icons/[^"]+)"""")

internal class Box7723Api(
    private val client: HttpClient,
    private val config: Box7723ApiConfig = Box7723ApiConfig(),
) {
    private suspend fun request(path: String, appId: Long? = null): JsonObject {
        val response = client.get(config.baseUrl + path) {
            header(HttpHeaders.UserAgent, UserAgentMobile)
            header("X-Requested-With", "XMLHttpRequest")
            header(HttpHeaders.Accept, "application/json")
            if (appId != null) header(HttpHeaders.Referrer, "${config.baseUrl}/apps/$appId")
        }
        if (!response.status.isSuccess()) throw MarketException("7723 请求失败：HTTP ${response.status.value}")
        val text = response.bodyAsText()
        return runCatching { Json.parseToJsonElement(text).jsonObject }.getOrNull()
            ?: throw MarketException("7723 未返回有效数据")
    }

    /**
     * 搜索 7723 应用/游戏（严格过滤掉 UP 资源）。
     */
    suspend fun search(keyword: String, page: Int = 0): SearchPage {
        val query = keyword.trim()
        if (query.isBlank()) return SearchPage(items = emptyList(), hasMore = false)

        val targetPage = (page + 1).coerceAtLeast(1)
        val root = request("/search?keyword=${query.encodeURLParameter()}&page=$targetPage&limit=$DefaultPageLimit")
        val dataList = (root["data"] as? JsonArray).orEmpty()
        val apps = mutableListOf<MarketAppInfo>()

        for (elem in dataList) {
            val obj = elem as? JsonObject ?: continue
            val detailUrl = obj["detail_url"]?.jsonPrimitive?.contentOrNull.orEmpty()

            val id = obj["id"]?.jsonPrimitive?.longOrNull ?: continue
            if (id <= 0 || detailUrl != "/apps/$id") continue

            val title = obj["title"]?.jsonPrimitive?.contentOrNull.orEmpty().cleanHtmlText()
            val icon = obj["icon"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val intro = obj["intro"]?.jsonPrimitive?.contentOrNull.orEmpty().cleanHtmlText()
            val sizeStr = obj["size"]?.jsonPrimitive?.contentOrNull.orEmpty()
            val size = parseDisplaySize(sizeStr)

            apps.add(
                MarketAppInfo(
                    appId = id,
                    packageName = "com.box7723.app$id", // 详情页中会更新真实包名
                    displayName = title,
                    publisherName = "",
                    versionName = "",
                    versionCode = 0L,
                    icon = icon.secureUrl(),
                    apkSize = size,
                    ratingScore = 0.0,
                    summaryText = intro,
                    downloadCount = marketDownloadCount(obj["new_down_total"]?.jsonPrimitive?.contentOrNull.orEmpty()),
                    openLink = "${config.baseUrl}/apps/$id",
                    source = AppSource.BOX7723,
                )
            )
        }

        return SearchPage(
            items = apps,
            hasMore = dataList.size >= DefaultPageLimit,
        ).resolveAvailability(needsCheck = { it.apkSize == 0L }) { app ->
            val detail = appDetail(app.appId).app
            app.copy(subscribeState = detail.subscribeState, downloadBlockReason = detail.downloadBlockReason)
        }
    }

    /**
     * 获取应用详情，解析包名、版本、截图、描述等。
     */
    suspend fun appDetail(appId: Long): AppDetail {
        val url = "${config.baseUrl}/apps/$appId"
        val response = client.get(url) {
            header(HttpHeaders.UserAgent, UserAgentMobile)
        }

        if (!response.status.isSuccess()) {
            throw MarketException("获取 7723 应用详情失败：HTTP ${response.status.value}")
        }

        val html = response.bodyAsText()

        // 提取 key-value 属性
        val properties = mutableMapOf<String, String>()
        for (match in ItemPairPattern.findAll(html)) {
            val key = match.groupValues[1].cleanHtmlText()
            val value = match.groupValues[2].cleanHtmlText()
            properties[key] = value
        }

        val title = TitlePattern.find(html)?.groupValues?.get(1)?.cleanHtmlText()
            ?.takeIf { it.isNotBlank() } ?: throw MarketException("7723 未返回应用详情")
        val packageName = properties["APK包名"].orEmpty().takeIf { it.contains('.') && it.none(Char::isWhitespace) }.orEmpty()
        val reserved = "处于预约阶段" in html
        val unavailable = reserved || packageName.isBlank() || "暂无直接下载地址" in html
        val brief = EditorIntroPattern.find(html)?.groupValues?.get(1)?.cleanHtmlText().orEmpty()
        val description = AppDescPattern.find(html)?.groupValues?.drop(1)?.firstOrNull { it.isNotBlank() }
            ?.cleanHtmlText().orEmpty()
        val category = properties["分类"].orEmpty().lines().map { it.trim() }.lastOrNull { it.isNotEmpty() }.orEmpty()
        val orientation = if (">横屏<" in html) ScreenshotOrientation.LANDSCAPE else ScreenshotOrientation.PORTRAIT
        val screenshots = ScreenshotPattern.findAll(html.substringBefore("class=\"detail-introduce\"")).map { match ->
            val src = match.groupValues[1].cleanHtmlText().secureUrl()
            AppScreenshot(src, orientation, src.substringBefore("?x-oss-process="))
        }.distinctBy { it.url }.toList()
        val app = MarketAppInfo(
            appId = appId,
            packageName = packageName.ifBlank { "7723:$appId" },
            displayName = title,
            publisherName = properties["供应商"] ?: properties["厂商"] ?: properties["应用来源"].orEmpty(),
            versionName = properties["游戏版本"] ?: properties["版本"].orEmpty(),
            versionCode = 0L,
            icon = IconPattern.find(html)?.groupValues?.get(1).orEmpty().cleanHtmlText().secureUrl(),
            apkSize = parseDisplaySize(properties["游戏大小"] ?: properties["大小"].orEmpty()),
            ratingScore = 0.0,
            category = category,
            summaryText = brief,
            subscribeState = if (reserved) 1 else 0,
            downloadBlockReason = if (unavailable) "7723 暂不提供下载" else "",
            openLink = url,
            source = AppSource.BOX7723,
        )
        return AppDetail(
            app = app, brief = brief, introduction = description.ifBlank { brief }, changeLog = "",
            category = category, ageClassification = "", downloadCount = 0L,
            registrationNum = properties["APP备案"].orEmpty(),
            updateTime = marketDate(properties["更新时间"] ?: properties["发布时间"].orEmpty()),
            privacyUrl = if ("/apps/$appId/cs/2" in html) "$url/cs/2" else "",
            screenshots = screenshots, comments = emptyList(), sameDeveloperApps = emptyList(),
        )
    }

    suspend fun appComments(appId: Long): AppComments {
        val data = request("/apps/$appId/comment?page=1&limit=20", appId)["data"] as? JsonObject
        val comments = (data?.get("normal") as? JsonArray).orEmpty().mapNotNull { item ->
            val row = item as? JsonObject ?: return@mapNotNull null
            val content = row["content"]?.jsonPrimitive?.contentOrNull?.cleanHtmlText().orEmpty()
            if (content.isBlank()) return@mapNotNull null
            AppComment(row["name"]?.jsonPrimitive?.contentOrNull.orEmpty(), content, 0.0)
        }
        return AppComments(comments, data?.get("total")?.jsonPrimitive?.longOrNull ?: comments.size.toLong())
    }

    suspend fun downloadMeta(app: MarketAppInfo): DownloadMeta {
        val id = app.appId
        val target = if (app.needsPackageLookup || app.packageName.isBlank()) appDetail(id).app else app
        if (target.downloadBlockReason.isNotBlank() || !target.hasPackageName) {
            throw MarketException("7723 暂不提供下载")
        }
        val url = request("/game/down/$id", id)["downsurl"]?.jsonPrimitive?.contentOrNull.orEmpty().secureUrl()
        if (!url.startsWith("${config.baseUrl}/apps/download/") || !url.substringBefore('?').endsWith("/$id.apk")) {
            throw MarketException("7723 未提供该应用的下载地址")
        }
        val referer = "${config.baseUrl}/apps/$id"
        // 页面大小为取整后的展示值，分片和完整性检查必须使用实际文件长度。
        val size = client.prepareGet(url) {
            header(HttpHeaders.UserAgent, UserAgentMobile)
            header(HttpHeaders.Referrer, referer)
            header(HttpHeaders.Range, "bytes=0-3")
        }.execute { response ->
            if (!response.status.isSuccess() || response.bodyAsChannel().readBuffer(4).readInt() != 0x504b0304) {
                throw MarketException("7723 下载地址未返回安装包")
            }
            val length = if (response.status.value == 206) {
                response.headers[HttpHeaders.ContentRange]?.substringAfterLast('/')
            } else response.headers[HttpHeaders.ContentLength]
            length?.toLongOrNull() ?: 0L
        }
        return DownloadMeta(
            id, target.packageName, target.displayName, target.versionName, target.versionCode, url, size,
            icon = target.icon, source = AppSource.BOX7723,
            requestHeaders = mapOf(HttpHeaders.UserAgent to UserAgentMobile, HttpHeaders.Referrer to referer),
        )
    }
}

private fun String.secureUrl(): String = if (startsWith("//")) "https:$this" else replaceFirst("http://", "https://")

private fun String.cleanHtmlText(): String =
    replace("&middot;", "·")
        .replace("&nbsp;", " ")
        .replace("&reg;", "®")
        .replace("&copy;", "©")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace(Regex("<br\\s*/?>", RegexOption.IGNORE_CASE), "\n")
        .replace(HtmlTag, "")
        .trim()

private fun parseDisplaySize(raw: String): Long {
    val clean = raw.trim().uppercase()
    if (clean.isBlank()) return 0L
    return when {
        clean.endsWith("GB") -> {
            val num = clean.removeSuffix("GB").trim().toDoubleOrNull() ?: 0.0
            (num * 1024 * 1024 * 1024).toLong()
        }
        clean.endsWith("MB") -> {
            val num = clean.removeSuffix("MB").trim().toDoubleOrNull() ?: 0.0
            (num * 1024 * 1024).toLong()
        }
        clean.endsWith("KB") -> {
            val num = clean.removeSuffix("KB").trim().toDoubleOrNull() ?: 0.0
            (num * 1024).toLong()
        }
        clean.endsWith("B") -> {
            clean.removeSuffix("B").trim().toLongOrNull() ?: 0L
        }
        else -> 0L
    }
}
