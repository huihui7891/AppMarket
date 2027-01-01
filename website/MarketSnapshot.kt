// 在 :data 的 desktopRuntimeClasspath（含 desktopJar）下运行，参数为输出目录和可选的来源 token。
import com.app.market.di.dataModules
import com.app.market.domain.model.market.*
import com.app.market.domain.model.today.TodayArticleBlock
import com.app.market.domain.repository.MarketSourceRepository
import kotlinx.coroutines.*
import kotlinx.serialization.json.*
import org.koin.core.context.startKoin
import org.koin.core.context.stopKoin
import java.io.File
import java.time.LocalDate

// 静态页面只发布可由浏览器直接获取的整包，不保存客户端请求头或临时签名。
private val directSources = setOf(AppSource.XIAOMI, AppSource.VIVO, AppSource.TENCENT, AppSource.MEIZU, AppSource.WANDOUJIA)

private suspend fun todayApk(repo: MarketSourceRepository, source: AppSource, app: MarketAppInfo): String? {
    if (source !in directSources || app.isReservation() || app.isDownloadBlocked()) return null
    val meta = try {
        repo.downloadMeta(source, app)
    } catch (e: Exception) {
        currentCoroutineContext().ensureActive()
        System.err.println("$source ${app.packageName}: 无法获取下载地址")
        return null
    }
    if (meta.parts.size != 1 || meta.packageName != app.packageName || !meta.url.startsWith("https://")) return null
    if (app.versionCode > 0 && meta.versionCode > 0 && app.versionCode != meta.versionCode) return null
    val url = meta.url.substringBefore('?')
    return when {
        // 跨域下载时浏览器会忽略 download 文件名，小米 CDN 支持在资源 ID 后附加文件名。
        source == AppSource.XIAOMI && "/download/AppStore/" in url -> "$url/${app.packageName}.apk"
        url.endsWith(".apk", ignoreCase = true) -> url
        else -> null
    }
}

private suspend fun todayDetail(repo: MarketSourceRepository, source: AppSource, app: MarketAppInfo): JsonObject? {
    val detail = try {
        repo.appDetail(source, app.appId, app.packageName)
    } catch (e: Exception) {
        currentCoroutineContext().ensureActive()
        System.err.println("$source ${app.appId}: 无法获取应用详情")
        return null
    }
    return buildJsonObject {
        val info = detail.app
        if (info.ratingScore > 0) put("rating", info.ratingScore)
        val reviews = maxOf(detail.commentCount, detail.comments.size.toLong())
        if (reviews > 0) put("reviews", reviews)
        put("downloads", detail.downloadCount)
        detail.reservationCount?.let { put("reservations", it) }
        if (detail.ageClassification.isNotBlank()) put("age", detail.ageClassification)
        if (info.versionCode > 0) put("versionCode", info.versionCode)
        if (info.apkSize > 0 && app.apkSize <= 0) put("size", info.apkSize)
        if (info.versionName.isNotBlank() && app.versionName.isBlank()) put("version", info.versionName)
        if (detail.updateTime > 0) put("updated", detail.updateTime)
        if (detail.registrationNum.isNotBlank()) put("registration", detail.registrationNum)
        if (detail.privacyUrl.isNotBlank()) put("privacy", detail.privacyUrl)
        // 这四个来源已经用同一份应用介绍生成今日正文。
        if (source !in setOf(AppSource.WANDOUJIA, AppSource.APPCHINA, AppSource.TENCENT, AppSource.MEIZU)) {
            val introduction = detail.introduction.ifBlank { detail.brief }
            if (introduction.isNotBlank()) put("introduction", introduction)
        }
        if (detail.screenshots.isNotEmpty()) putJsonArray("screenshots") {
            for (shot in detail.screenshots) addJsonObject {
                put("url", shot.url.replaceFirst("http:", "https:"))
                if (shot.expandedUrl != shot.url) put("full", shot.expandedUrl.replaceFirst("http:", "https:"))
            }
        }
    }
}

private suspend fun export(repo: MarketSourceRepository, source: AppSource, dir: File) {
    val apps = mutableListOf<JsonObject>()
    val indices = mutableMapOf<String, Int>()
    val groups = linkedMapOf<String, List<Int>>()
    val articles = mutableListOf<JsonObject>()
    suspend fun add(app: MarketAppInfo, today: Boolean = false): Int {
        val key = if (source == AppSource.TAPTAP || source == AppSource.KUAIBAO || app.packageName.isBlank()) app.appId.toString() else app.packageName
        return indices.getOrPut(key) {
            apps += buildJsonObject {
                put("repo", key)
                if (today) {
                    todayApk(repo, source, app)?.let { put("downloadUrl", it) }
                    todayDetail(repo, source, app)?.let { put("detail", it) }
                }
                put("appId", app.appId)
                put("name", app.displayName)
                put("icon", app.icon.replaceFirst("http:", "https:"))
                if (app.versionName.isNotBlank()) put("version", app.versionName)
                if (app.versionCode > 0) put("versionCode", app.versionCode)
                if (app.downloadCount > 0) put("downloads", app.downloadCount)
                if (app.ratingScore > 0) put("rating", app.ratingScore)
                if (app.apkSize > 0) put("size", app.apkSize)
                if (app.publisherName.isNotBlank()) put("publisher", app.publisherName)
                if (app.category.isNotBlank()) put("category", app.category)
                if (app.summaryText.isNotBlank()) put("summary", app.summaryText.take(180))
            }
            apps.lastIndex
        }
    }
    if (source.capabilities.supportsTodayFeed) {
        val feed = repo.goldMiFeed(source, pageSize = 20)
        for (item in feed.items.distinctBy { it.rId }) {
            if (item.rId.isBlank()) continue
            val detail = try {
                repo.todayArticle(source, item.rId)
            } catch (e: Exception) {
                currentCoroutineContext().ensureActive()
                System.err.println("$source ${item.rId}: ${e.message}")
                null
            }
            val blocks = detail?.blocks.orEmpty()
            val featured = detail?.apps.orEmpty().ifEmpty { item.apps }.map { add(it, today = true) }.distinct()
            val header = detail?.headerImage.orEmpty().ifBlank { item.coverImage }.replaceFirst("http:", "https:")
            val cover = item.coverImage.replaceFirst("http:", "https:").ifBlank { header }
            articles += buildJsonObject {
                put("id", item.rId)
                put("title", detail?.title.orEmpty().ifBlank { item.title })
                put("summary", item.summary)
                put("cover", cover)
                if (header != cover) put("header", header)
                if (item.showTitleLabel) put("award", item.awardName.ifBlank { detail?.awardName.orEmpty().ifBlank { "今日推荐" } })
                if (!item.showCoverText) put("hideText", true)
                put("apps", JsonArray(featured.map(::JsonPrimitive)))
                putJsonArray("blocks") {
                    for (block in blocks) addJsonObject {
                        when (block) {
                            is TodayArticleBlock.RichText -> put("html", block.html)
                            is TodayArticleBlock.Banner -> put("image", block.imageUrl.replaceFirst("http:", "https:"))
                            is TodayArticleBlock.Image -> put("image", block.imageUrl.replaceFirst("http:", "https:"))
                            is TodayArticleBlock.App -> put("app", add(block.value, today = true))
                        }
                    }
                }
            }
        }
        check(articles.isNotEmpty()) { "今日推荐为空" }
    }
    suspend fun chart(name: String, kind: AppCategory, sub: AppSubCategory = AppSubCategory.TOOLS,
                      game: GameSubCategory = GameSubCategory.ALL, ranking: GameRanking = GameRanking.HOT,
                      option: String? = null) {
        val first = repo.categoryApps(source, kind, sub, ranking, game, option)
        val rows = if (source == AppSource.APPCHINA && first.hasMore) {
            first.items + repo.categoryApps(source, kind, page = 1).items
        } else first.items
        if (rows.isNotEmpty()) groups[name] = rows.map { add(it) }.distinct()
    }
    if (source in AppSource.CategorySources) {
        when (source) {
            AppSource.XIAOMI -> {
                val labels = listOf("工具", "影音", "社交", "办公", "教育", "购物", "运动")
                for (sub in AppSubCategory.entries) chart("应用/${labels[sub.ordinal]}", AppCategory.APPS, sub)
                val games = listOf("全部", "战争策略", "动作枪战", "赛车体育", "网游RPG", "卡牌对战", "格斗快打", "儿童益智", "休闲创意", "飞行射击", "跑酷闯关")
                for (game in GameSubCategory.entries) chart("游戏/${games[game.ordinal]}", AppCategory.GAMES, game = game)
            }
            AppSource.TAPTAP -> for (rank in GameRanking.entries) {
                val label = listOf("热门", "新品", "热卖")[rank.ordinal]
                chart("游戏/$label", AppCategory.GAMES, ranking = rank)
            }
            AppSource.OPPO, AppSource.GOOGLE -> for (kind in listOf(AppCategory.APPS, AppCategory.GAMES)) {
                val name = if (kind == AppCategory.APPS) "应用" else "游戏"
                for (opt in repo.categoryOptions(source, kind)) chart("$name/${opt.name}", kind, option = opt.id)
            }
            else -> {
                chart("应用", AppCategory.APPS)
                chart("游戏", AppCategory.GAMES)
            }
        }
        check(groups.keys.any { it != "今日推荐" }) { "榜单为空" }
    }
    val header = buildJsonObject {
        put("date", LocalDate.now().toString())
        putJsonObject("groups") { groups.forEach { (name, ids) -> put(name, JsonArray(ids.map(::JsonPrimitive))) } }
    }
    val today = if (articles.isEmpty()) "" else articles.joinToString(",\n", ",\"articles\":[\n", "\n]")
    File(dir, "${source.token}.json").writeText(header.toString().dropLast(1) + today + ",\"apps\":[\n" + apps.joinToString(",\n") + "\n]}\n")
    println("$source ${apps.size} apps ${groups.mapValues { it.value.size }}")
}

fun main(args: Array<String>) = runBlocking<Unit> {
    val dir = File(args.first()).apply { mkdirs() }
    val koin = startKoin { modules(dataModules) }.koin
    try {
        val repo = koin.get<MarketSourceRepository>()
        val stores = AppSource.entries.filter { it.capabilities.supportsTodayFeed || it in AppSource.CategorySources && it != AppSource.GITHUB }
        val requested = args.drop(1)
        require(requested.all { token -> stores.any { it.token == token } }) { "不是今日或榜单来源：$requested" }
        stores.filter { requested.isEmpty() || it.token in requested }
            .map { source -> async { export(repo, source, dir) } }.awaitAll()
    } finally {
        stopKoin()
    }
}
