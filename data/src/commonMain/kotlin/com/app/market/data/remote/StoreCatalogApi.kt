package com.app.market.data.remote

import com.app.market.data.remote.tencent.TencentApi
import com.app.market.data.remote.tencent.TencentDetail
import com.app.market.domain.exception.AppNotListedException
import com.app.market.domain.exception.MarketException
import com.app.market.domain.model.download.DownloadMeta
import com.app.market.domain.model.download.DownloadPart
import com.app.market.domain.model.market.*
import com.app.market.domain.model.today.TodayFeaturedItem
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.encodeURLParameter
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.*

private const val Lenovo = "https://www.lenovomm.com"
// 联想网页评论接口固定的 Web 客户端标识。
private const val LenovoWebClient = "21552078-1a2-2-9999-1-3-1_240_i100000000000012t19700101000000001_c25434d1p4"
private const val Meizu = "https://app.meizu.com"
private const val Games = "https://a.4399.cn"
private const val GamePageSize = 6
private const val FlymePageSize = 4
private const val Unavailable = "当前应用暂不可下载"
private const val PageSize = 18
private val packagePattern = Regex("[a-zA-Z0-9_]+(?:[.][a-zA-Z0-9_]+)+")
private val md5Pattern = Regex("[a-fA-F0-9]{32}")
private val gameApkUrl = Regex("https://[a-z0-9-]+\\.yxhapk\\.com/[^\\s]+")
private val entity = Regex("&#x([0-9a-fA-F]{1,6});")
private fun String.plain() = replace(Regex("<br\\s*/?>"), "\n").replace(Regex("<[^>]+>"), "")
    .replace(entity) { match ->
        val code = match.groupValues[1].toInt(16)
        if (code <= 65535) code.toChar().toString() else match.value
    }.replace("&amp;", "&").trim()
private fun JsonObject.text(name: String) = (get(name) as? JsonPrimitive)?.contentOrNull.orEmpty()
private fun JsonObject.number(name: String) = text(name).toLongOrNull() ?: 0L
private fun String.field(pattern: String) = Regex(pattern).find(this)?.groupValues?.get(1).orEmpty().plain()
private fun String.secure() = replaceFirst("http://", "https://")

internal class StoreCatalogApi(private val client: HttpClient, private val tencent: TencentApi) {
    private suspend fun read(url: String): String {
        val response = client.get(url)
        if (!response.status.isSuccess()) throw MarketException("HTTP ${response.status.value}")
        return response.bodyAsText()
    }

    suspend fun search(source: AppSource, keyword: String, page: Int): SearchPage {
        val q = keyword.trim().encodeURLParameter()
        if (q.isEmpty() || (page > 0 && source == AppSource.LENOVO)) return SearchPage(emptyList(), false)
        return when (source) {
            AppSource.MEIZU -> coroutineScope {
                val games = async { flyme(q, page, 2) }
                val apps = flyme(q, page, 1)
                val gamePage = games.await()
                SearchPage((apps.items + gamePage.items).distinctBy { it.packageName }, apps.hasMore || gamePage.hasMore)
            }
            AppSource.LENOVO -> {
                val json = Json.parseToJsonElement(read("$Lenovo/api/search?kw=$q&si=0&cnt=$PageSize")).jsonObject
                val result = json["result"] as? JsonObject ?: return SearchPage(emptyList(), false)
                val docs = result["docs"] as? JsonArray ?: return SearchPage(emptyList(), false)
                val items = docs.mapNotNull {
                    val d = it.jsonObject
                    val pkg = d.text("apppack")
                    if (!packagePattern.matches(pkg) || d.text("ispay") != "0") return@mapNotNull null
                    MarketAppInfo(d.number("lcaid"), pkg, d.text("appname"), "", d.text("appversion"),
                        d.number("appversioncode"), d.text("iconaddr"), d.number("db_apksize"), ratingScore = d.number("star").toDouble(),
                        source = source, openLink = "$Lenovo/appdetail/$pkg/0", summaryText = d.text("humanDesc"))
                }
                SearchPage(items.distinctBy { it.packageName }, false)
            }
            AppSource.BOX4399 -> coroutineScope {
                // 网页只提供游戏 ID，分批向客户端目录确认对应 APK，不能用游戏盒的下载链接。
                val rows = read("$Games/search.html?w=$q").split("<li class=\"m_game_item\">").drop(1)
                val items = rows.drop(page * GamePageSize).take(GamePageSize).mapNotNull { row ->
                    val id = row.field("/game-id-([0-9]+)\\.html").toLongOrNull() ?: return@mapNotNull null
                    async { optional { gameData(id).game() } }
                }.awaitAll().filterNotNull()
                SearchPage(items.distinctBy { it.packageName }, (page + 1) * GamePageSize < rows.size)
            }
            else -> error(source)
        }
    }

    // 单个条目的详情或分发记录失败时，不影响同页其他应用。
    private inline fun <T> optional(load: () -> T): T? = try {
        load()
    } catch (e: CancellationException) {
        throw e
    } catch (_: Exception) {
        null
    }

    private suspend fun flyme(q: String, page: Int, category: Int): SearchPage {
        val url = "$Meizu/apps/public/search/page?keyword=$q&cat_id=$category&start=${page * FlymePageSize}&max=$FlymePageSize"
        val result = Json.parseToJsonElement(read(url)).jsonObject
        if (result.number("code") != 200L) throw MarketException(result.text("message"))
        val data = result["value"] as? JsonObject ?: return SearchPage(emptyList(), false)
        val rows = data["list"] as? JsonArray ?: return SearchPage(emptyList(), false)
        // 搜索页不含分发方，按包名查客户端详情后再决定是否允许下载。
        val items = coroutineScope {
            rows.mapNotNull { row ->
                val app = row as? JsonObject ?: return@mapNotNull null
                val pkg = app.text("package_name")
                if (!packagePattern.matches(pkg)) return@mapNotNull null
                async {
                    val detail = optional { flymeData(pkg, app.number("id")) }
                    (detail ?: app).flymeApp(verified = detail != null)
                }
            }.awaitAll()
        }
        return SearchPage(items, rows.isNotEmpty() && (page + 1) * FlymePageSize < data.number("totalCount"))
    }

    private suspend fun flymeData(pkg: String, id: Long): JsonObject {
        require(packagePattern.matches(pkg))
        val json = Json.parseToJsonElement(read("https://api-app.meizu.com/apps/public/detail?package_name=$pkg")).jsonObject
        if (json.number("code") == 123001L) throw AppNotListedException()
        val data = json["value"] as? JsonObject ?: throw MarketException(json.text("message"))
        require(json.number("code") == 200L && data.text("package_name") == pkg && (id <= 0 || id == data.number("id")))
        return data
    }

    // 仅接受魅族明确标注的分发方，且必须是同一份 APK，不能用同版本的其他渠道包替代。
    private suspend fun JsonObject.flymeRecord(): TencentDetail? {
        val digest = text("digest")
        if (text("free") != "true" || !md5Pattern.matches(digest) || number("size") <= 0 || number("version_code") <= 0 ||
            (get("sources") as? JsonArray).orEmpty().none { (it as? JsonObject)?.text("name") == "应用宝" }) return null
        val record = tencent.detail(text("package_name"))
        val apk = record.detail.app
        return record.takeIf {
            !apk.isDownloadBlocked() && apk.versionCode == number("version_code") && apk.apkSize == number("size") &&
                it.md5.equals(digest, ignoreCase = true)
        }
    }

    private suspend fun JsonObject.flymeApp(verified: Boolean = true): MarketAppInfo {
        val available = verified && optional { flymeRecord() } != null
        val pkg = text("package_name")
        return MarketAppInfo(number("id"), pkg, text("name").plain(), text("publisher").plain(),
            text("version_name"), number("version_code"), text("icon").secure(), number("size"),
            ratingScore = text("avg_score").toDoubleOrNull() ?: 0.0, source = AppSource.MEIZU,
            downloadBlockReason = if (available) "" else Unavailable, category = text("category_name").plain(),
            downloadCount = number("download_count"), summaryText = text("recommend_desc").plain())
    }

    private suspend fun gameData(id: Long, pkg: String = ""): JsonObject {
        require(id > 0 || packagePattern.matches(pkg))
        val query = if (id > 0) "id=$id" else "package=$pkg"
        val url = "https://cdn.yxhapi.com/app/android/v5.1.2/gameDetail-index.html?$query"
        val json = Json.parseToJsonElement(read(url)).jsonObject
        if (json.number("code") == 805L) throw AppNotListedException()
        val data = json["result"] as? JsonObject
        if (json.number("code") != 100L || data == null || data.number("id") <= 0 || data.text("appname").isBlank() ||
            (id > 0 && data.number("id") != id)) throw MarketException(json.text("message"))
        return data
    }

    private fun JsonObject.game(): MarketAppInfo {
        val id = number("id")
        val pkg = text("packag")
        val hasPackage = packagePattern.matches(pkg) && !pkg.startsWith("4399.init.") && pkg != "com.m4399.gamecenter"
        val available = hasPackage && text("dl_paid") == "0" && text("status") == "1" && text("down_type") == "1" &&
            number("xapk") == 0L && number("need_packet") == 0L && number("size_byte") > 0L && number("versioncode") > 0L &&
            md5Pattern.matches(text("md5_file")) && gameApkUrl.matches(text("downurl"))
        return MarketAppInfo(id, if (hasPackage) pkg else "4399:$id", text("appname"),
            (get("dev_info") as? JsonObject)?.text("name").orEmpty(), text("version"), number("versioncode"),
            text("icopath").secure(), number("size_byte"), ratingScore = 0.0, source = AppSource.BOX4399,
            downloadBlockReason = if (available) "" else Unavailable, category = text("kind_name"), downloadCount = number("downnum"),
            summaryText = text("review"), changeLog = text("applog").plain())
    }

    suspend fun latest(source: AppSource, pkg: String, installedVersion: Long): MarketAppInfo? {
        if (!packagePattern.matches(pkg)) return null
        return try {
            val app = when (source) {
                AppSource.LENOVO -> detail(source, 0, pkg).app
                AppSource.MEIZU -> {
                    val data = flymeData(pkg, 0)
                    // 仅存在更高版本时才向分发方核验 APK。
                    data.flymeApp(verified = data.number("version_code") > installedVersion)
                }
                AppSource.BOX4399 -> gameData(0, pkg).game()
                else -> error(source)
            }
            app.takeIf { it.packageName == pkg }
        } catch (_: AppNotListedException) {
            null
        }
    }

    suspend fun comments(app: MarketAppInfo): AppComments {
        if (app.source == AppSource.BOX4399) {
            val comments = gameData(app.appId, app.packageName)["comment"] as? JsonObject
            val items = (comments?.get("data") as? JsonArray).orEmpty().mapNotNull {
                val row = it as? JsonObject ?: return@mapNotNull null
                val content = row.text("content").plain()
                if (content.isBlank()) return@mapNotNull null
                AppComment(row.text("nick"), content, row.number("score").toDouble())
            }
            return AppComments(items, comments?.number("num") ?: 0L)
        }
        require(app.source == AppSource.LENOVO && packagePattern.matches(app.packageName))
        val url = "$Lenovo/api/comment?bizCode=APP&bizIdentity=${app.packageName}&si=1&c=10&clientid=$LenovoWebClient"
        val root = Json.parseToJsonElement(read(url)).jsonObject
        val data = root["data"] as? JsonObject ?: throw MarketException(root.text("message"))
        val items = (data["datalist"] as? JsonArray).orEmpty().mapNotNull {
            val row = (it as? JsonObject)?.get("comment") as? JsonObject ?: return@mapNotNull null
            val content = row.text("content").plain()
            if (row.text("bizIdentity") != app.packageName || content.isBlank()) return@mapNotNull null
            AppComment(row.text("userName"), content, row.number("grade").toDouble())
        }
        return AppComments(items, data.number("totalCount"))
    }

    private suspend fun flymeSection(games: Boolean, recommended: Boolean): List<JsonObject> {
        val html = read(if (games) "$Meizu/games/public/index" else "$Meizu/apps/public/index")
        val section = if (recommended) {
            html.substringAfter("编辑推荐</span>", "").substringBefore("<div class=\"app_recommend")
        } else {
            html.substringAfter("id=\"freeList\"", "").substringBefore("</ul>")
        }
        val entries = Regex("""data-param="([\w.]+)"\s+data-appId="(\d+)"""").findAll(section)
            .distinctBy { it.groupValues[1] }.toList()
        return coroutineScope {
            entries.chunked(FlymePageSize).flatMap { batch ->
                batch.map { match -> async {
                    val (_, pkg, id) = match.groupValues
                    optional { flymeData(pkg, id.toLong()) }
                } }.awaitAll().filterNotNull()
            }
        }
    }

    suspend fun flymeRanking(games: Boolean): SearchPage = coroutineScope {
        val rows = flymeSection(games, recommended = false)
        SearchPage(rows.map { async { it.flymeApp() } }.awaitAll(), hasMore = false)
    }

    suspend fun flymeRecommendations(): List<TodayFeaturedItem> = coroutineScope {
        flymeSection(games = false, recommended = true).map { data -> async {
            val app = data.flymeApp()
            val image = (data["images"] as? JsonArray)?.firstOrNull() as? JsonObject
            val cover = image?.text("image").orEmpty().secure().ifBlank { app.icon }
            TodayFeaturedItem(app.packageName, app.displayName, app.summaryText, cover, app, showTitleLabel = false)
        } }.awaitAll()
    }

    suspend fun detail(source: AppSource, id: Long, pkg: String): AppDetail {
        if (source == AppSource.BOX4399) {
            val data = gameData(id, pkg)
            val app = data.game()
            require(pkg.isBlank() || pkg == "4399:$id" || pkg == data.text("packag"))
            val images = (data["screens"] as? JsonArray).orEmpty().map { it.jsonObject.text("url") }
            return app.detail(data.text("appinfo").plain(), images).copy(
                commentCount = (data["comment"] as? JsonObject)?.number("num") ?: 0L,
                updateTime = data.number("dateline") * 1000L, registrationNum = data.text("beian_number"),
                privacyUrl = (data["privacy_policy"] as? JsonObject)?.text("url").orEmpty())
        }
        require(packagePattern.matches(pkg))
        if (source == AppSource.LENOVO) {
            val url = "$Lenovo/appdetail/$pkg/0"
            val raw = read(url).substringAfter("__NEXT_DATA__ = ").substringBefore(";__NEXT_LOADED_PAGES__")
            val root = Json.parseToJsonElement(raw).jsonObject
            if (root.text("page") == "/") throw AppNotListedException()
            val d = root.getValue("props").jsonObject.getValue("pageProps").jsonObject["appInfo"] as? JsonObject
                ?: throw AppNotListedException()
            require(d.text("packageName") == pkg && d.text("ispay") == "0")
            val app = MarketAppInfo(d.number("lcaid"), pkg, d.text("name"), d.text("developerName"), d.text("version"),
                d.number("versioncode"), d.text("iconAddr"), d.number("apkSize"), ratingScore = d.text("averageStar").toDoubleOrNull() ?: 0.0,
                source = source, openLink = url, changeLog = d.text("updateDesc").plain(), summaryText = d.text("shortDesc"),
                category = d.text("typeName"), downloadCount = d.number("realDownCount"))
            return app.detail(d.text("description").plain(), (d["snapList"] as? JsonArray).orEmpty().map { it.jsonObject.text("APPIMG_PATH") })
                .copy(commentCount = d.number("commentsNum"), updateTime = d.number("publishDate"), privacyUrl = d.text("privacyProtocolUrl"), registrationNum = d.text("putOnRecordInfo"))
        }
        val data = flymeData(pkg, id)
        val app = data.flymeApp()
        val images = (data["images"] as? JsonArray).orEmpty().map { it.jsonObject.text("image") }
        return app.copy(changeLog = data.text("update_description").plain()).detail(data.text("description").plain(), images)
            .copy(commentCount = data.number("evaluate_count"), updateTime = data.number("version_time"), privacyUrl = data.text("privacy_policy_url"),
                registrationNum = data.text("serviceRecordNumber"))
    }

    private fun MarketAppInfo.detail(description: String, images: List<String> = emptyList()): AppDetail {
        if (displayName.isBlank()) throw MarketException("${source.token}: $packageName")
        return AppDetail(this, summaryText, description, changeLog, category, "", downloadCount, "",
            privacyUrl = "", screenshots = images.filter { it.isNotBlank() }.map { AppScreenshot(it.secure(), ScreenshotOrientation.PORTRAIT) },
            comments = emptyList(), sameDeveloperApps = emptyList())
    }

    suspend fun download(app: MarketAppInfo): DownloadMeta {
        if (app.source == AppSource.MEIZU) {
            val data = flymeData(app.packageName, app.appId)
            val record = data.flymeRecord() ?: throw MarketException(Unavailable)
            return tencent.downloadMeta(app, record).copy(
                appId = data.number("id"), source = app.source, icon = data.text("icon").secure(),
                displayName = data.text("name").plain(), versionName = data.text("version_name"),
            )
        }
        if (app.source == AppSource.BOX4399) {
            val data = gameData(app.appId, app.packageName)
            val target = data.game()
            if (target.isDownloadBlocked() || target.packageName != app.packageName) throw MarketException(Unavailable)
            val url = data.text("downurl")
            return DownloadMeta(target.appId, target.packageName, target.displayName, target.versionName, target.versionCode,
                url, target.apkSize, icon = target.icon, source = target.source,
                parts = listOf(DownloadPart("", "base", url, target.apkSize, hash = data.text("md5_file"))),
                requestHeaders = mapOf(HttpHeaders.UserAgent to "4399GameCenter/9.7.0.48"))
        }
        require(app.source == AppSource.LENOVO && packagePattern.matches(app.packageName))
        return DownloadMeta(app.appId, app.packageName, app.displayName, app.versionName, app.versionCode,
            "https://3g.lenovomm.com/w3g/yydownload/${app.packageName}/17071", app.apkSize, icon = app.icon, source = app.source)
    }
}
