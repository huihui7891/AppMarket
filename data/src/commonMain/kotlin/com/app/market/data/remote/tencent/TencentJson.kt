package com.app.market.data.remote.tencent

import com.app.market.domain.exception.AppNotListedException
import com.app.market.domain.exception.MarketException
import com.app.market.domain.model.market.AppDetail
import com.app.market.domain.model.market.AppScreenshot
import com.app.market.domain.model.market.AppSource
import com.app.market.domain.model.market.MarketAppInfo
import com.app.market.domain.model.market.ScreenshotOrientation
import com.app.market.domain.model.market.SearchPage
import com.app.market.domain.model.today.TodayFeaturedItem
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

internal data class TencentDetail(
    val detail: AppDetail,
    val url: String,
    val checksum: String,
    val abis: List<String> = emptyList(),
    val md5: String = "",
)

internal fun parseTencentSearch(html: String): SearchPage =
    parseTencentList(html, "/search", "YYB_HOME_SEARCH_NORMAL_GAME")

internal fun parseTencentRecommendations(html: String): List<TodayFeaturedItem> =
    tencentRows(html, "/recommend-list", "yybn_editorchoice_morelist").mapNotNull { row ->
        val app = row.tencentApp() ?: return@mapNotNull null
        val cover = tencentHttpsUrl(row.text("audited_snapshots").substringBefore(',')).ifBlank { app.icon }
        TodayFeaturedItem(app.packageName, app.displayName, row.text("editor_intro"), cover, app, showTitleLabel = false)
    }.distinctBy { it.rId }

internal fun parseTencentList(html: String, page: String, cardId: String): SearchPage {
    val items = tencentRows(html, page, cardId).mapNotNull { it.tencentApp() }.distinctBy { it.packageName.lowercase() }
    return SearchPage(items, hasMore = false)
}

private fun tencentRows(html: String, page: String, cardId: String): List<JsonObject> {
    val script = Regex("<script\\b[^>]*\\bid\\s*=\\s*[\"']__NEXT_DATA__[\"'][^>]*>(.*?)</script>",
        setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE)).find(html)?.groupValues?.get(1)
        ?: throw MarketException("应用宝页面缺少应用数据")
    val root = jsonObject(script)
    // 旧地址被重定向到首页时不能把首页推荐当作搜索结果。
    if (root.text("page") != page) throw MarketException("应用宝未返回对应页面")
    val response = root.obj("props")?.obj("pageProps")?.obj("dynamicCardResponse")
        ?: throw MarketException("应用宝响应缺少应用列表")
    if (response.text("ret") != "0") throw MarketException(response.text("msg").ifBlank { "应用宝请求失败" })
    val cards = response.obj("data")?.get("components") as? JsonArray
        ?: throw MarketException("应用宝响应缺少应用列表")
    return cards.mapNotNull { it as? JsonObject }
        .filter { it.text("cardId") == cardId }
        .flatMap { ((it.obj("data")?.get("itemData") as? JsonArray).orEmpty()) }
        .filterIsInstance<JsonObject>()
}

private fun JsonObject.tencentApp(): MarketAppInfo? {
    val packageName = text("pkg_name")
    val id = number("app_id")
    // 微信小游戏（game_type=2）也有 app_id，但 pkg_name 是小程序 ID，不是 Android 包名。
    if (packageName.isBlank() || id <= 0L) return null
    when (text("game_type")) {
        "2", "7", "8" -> return null
    }
    return MarketAppInfo(
        appId = id, packageName = packageName,
        displayName = text("name").ifBlank { packageName },
        publisherName = text("developer"),
        versionName = text("version_name"), versionCode = number("version_code"),
        icon = tencentHttpsUrl(text("icon")), apkSize = number("apk_size"),
        ratingScore = text("average_rating").toDoubleOrNull()?.coerceIn(0.0, 5.0) ?: 0.0,
        source = AppSource.TENCENT, openLink = "https://sj.qq.com/appdetail/$packageName",
        category = text("cate_name_new"),
        subscribeState = if (number("is_booking") == 1L) 1 else 0,
    )
}

internal fun parseTencentDetail(text: String, packageName: String): TencentDetail {
    val root = jsonObject(text)
    if (root.text("ret") != "0") throw MarketException(root.text("err_msg").ifBlank { "应用宝详情请求失败" })
    val records = root.obj("app_detail_records") ?: throw MarketException("应用宝详情响应缺少应用记录")
    val record = records[packageName] as? JsonObject ?: throw AppNotListedException()
    val info = record.obj("app_info") ?: throw MarketException("应用宝详情缺少应用信息")
    val apk = record.obj("apk_all_data") ?: throw MarketException("应用宝详情缺少安装包信息")
    if (apk.text("package_name") != packageName || info.text("package_name") != packageName) {
        throw MarketException("应用宝返回的应用包名不匹配")
    }
    val url = tencentHttpsUrl(apk.text("url"))
    val unavailable = url.isBlank() || (info["online_status"] as? JsonPrimitive)?.longOrNull == 0L
    val rating = record.obj("app_rating_info")
    val app = MarketAppInfo(
        appId = apk.number("app_id"), packageName = packageName,
        displayName = apk.text("name").ifBlank { info.text("name") }.ifBlank { packageName },
        publisherName = info.text("developer").ifBlank { info.text("author") },
        versionName = apk.text("version_name"), versionCode = apk.number("version_code"),
        icon = tencentHttpsUrl(apk.text("logo256").ifBlank { apk.text("logo_big") }),
        apkSize = apk.number("size_byte"),
        ratingScore = rating?.text("average_rating")?.toDoubleOrNull()?.coerceIn(0.0, 5.0) ?: 0.0,
        changeLog = apk.text("feature"), category = info.text("category_name_new").ifBlank { info.text("category_name") },
        downloadCount = info.number("download_cnt_total"),
        openLink = "https://sj.qq.com/appdetail/$packageName", source = AppSource.TENCENT,
        downloadBlockReason = if (unavailable) "应用宝暂不提供下载" else "",
    )
    val screenshots = (apk["snapshot_bigs"] as? JsonArray).orEmpty()
        .mapNotNull { (it as? JsonPrimitive)?.contentOrNull?.let(::tencentHttpsUrl)?.takeIf(String::isNotBlank) }
        .distinct().map { AppScreenshot(it, ScreenshotOrientation.PORTRAIT) }
    val md5 = apk.text("apk_md5").takeIf { it.matches(Regex("[a-fA-F0-9]{32}")) }.orEmpty()
    return TencentDetail(
        detail = AppDetail(
            app = app, brief = info.text("editor_intro"), introduction = info.text("desc"),
            changeLog = app.changeLog, category = app.category,
            ageClassification = info.number("suitable_age").takeIf { it > 0 }?.toString().orEmpty(),
            downloadCount = app.downloadCount, registrationNum = info.text("icp_number"),
            updateTime = apk.number("update_time") * 1000L,
            privacyUrl = tencentHttpsUrl(info.text("privacy_agreement")), screenshots = screenshots,
            commentCount = rating?.number("rating_count") ?: 0L, comments = emptyList(), sameDeveloperApps = emptyList(),
        ),
        url = url,
        checksum = apk.text("sha256").takeIf { it.matches(Regex("[a-fA-F0-9]{64}")) }
            ?: md5,
        md5 = md5,
        abis = tencentAbis(apk.text("platform")),
    )
}

/**
 * 把应用宝 `apk_all_data.platform` 位掩码翻译成原生库 ABI 列表。
 *
 * `platform` 描述的是「这个被托管的包内含哪些 ABI」，不是可以请求的偏好参数，
 * 所以改参数拿不到另一个变体。实测 12 个包零例外地符合下列位含义：
 * 256 = armeabi、512 = armeabi-v7a、1024 = arm64-v8a、2048 = x86。
 *
 * | 包 | platform | 实测 ABI |
 * | --- | --- | --- |
 * | com.tencent.mm | 1026 | arm64-v8a |
 * | com.taobao.taobao | 1539 | arm64-v8a + armeabi-v7a |
 * | com.eg.android.AlipayGphone | 257 | armeabi |
 * | com.xingin.xhs | 513 | armeabi-v7a |
 * | tv.danmaku.bili | 2561 | armeabi-v7a + x86 |
 *
 * 低两位（1、2）始终出现在不同组合里但含义未知，与 ABI 判定无关，直接忽略。
 * 解析不出已知位时返回空列表，调用方按「未知」处理，不误判成 32 位。
 */
internal fun tencentAbis(raw: String): List<String> {
    val mask = raw.trim().toIntOrNull() ?: return emptyList()
    if (mask <= 0) return emptyList()
    return buildList {
        if (mask and 256 != 0) add("armeabi")
        if (mask and 512 != 0) add("armeabi-v7a")
        if (mask and 1024 != 0) add("arm64-v8a")
        if (mask and 2048 != 0) add("x86")
    }
}

internal fun tencentHttpsUrl(raw: String): String = when {
    raw.startsWith("https://", true) -> raw
    raw.startsWith("http://", true) -> "https://" + raw.substring(7)
    raw.startsWith("//") -> "https:$raw"
    else -> ""
}
private fun jsonObject(text: String): JsonObject =
    runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull()
        ?: throw MarketException("应用宝返回了无效响应")
private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject
private fun JsonObject.text(key: String): String = (this[key] as? JsonPrimitive)?.contentOrNull.orEmpty()
private fun JsonObject.number(key: String): Long = (this[key] as? JsonPrimitive)?.longOrNull ?: 0L
