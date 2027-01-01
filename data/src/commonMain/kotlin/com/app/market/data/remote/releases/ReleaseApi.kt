package com.app.market.data.remote.releases

import com.app.market.data.local.PreferencesDataSource
import com.app.market.data.local.StringPreferenceKey
import com.app.market.data.platform.githubMirrorPrefix
import com.app.market.data.remote.fdroid.fdjArray
import com.app.market.data.remote.fdroid.fdjLong
import com.app.market.data.remote.fdroid.fdjObject
import com.app.market.data.remote.fdroid.fdjString
import com.app.market.domain.exception.MarketException
import com.app.market.domain.model.market.AppSource
import com.app.market.domain.repository.ProxySettingsRepository
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.Url
import io.ktor.http.encodeURLParameter
import io.ktor.utils.io.readBuffer
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.io.IOException
import kotlinx.io.readString
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement

@Serializable
internal data class ReleaseRepositoryRef(val source: AppSource, val path: String) {
    val link: String get() = "https://${if (source == AppSource.GITHUB) "github.com" else "gitlab.com"}/$path"
}

internal data class ReleaseAsset(val name: String, val url: String, val size: Long, val sha256: String = "")
internal data class RepositoryRelease(
    val ref: ReleaseRepositoryRef, val description: String, val notes: String,
    val icon: String, val assets: List<ReleaseAsset>,
    val stars: Long = 0L, val updatedAt: String = "",
    val publishedAt: String = "",
    /** release 的 tag 名（版本号文本）。 */
    val tagName: String = "",
)

/** 一条搜索命中：仓库引用 + 搜索接口已给出的简介与图标，用于省掉额外的 /repos 请求。 */
internal data class ReleaseSearchHit(
    val ref: ReleaseRepositoryRef,
    val description: String = "",
    val icon: String = "",
    /** 仓库星标数（列表卡显示用）。 */
    val stars: Long = 0L,
    /** ISO8601 最后推送时间（列表卡显示用）。 */
    val updatedAt: String = "",
    val fromKomi: Boolean = false,
)

internal class ReleaseApi(
    private val client: HttpClient,
    private val preferences: PreferencesDataSource,
    private val proxy: ProxySettingsRepository,
) {
    private val githubTokenKey = StringPreferenceKey("release_sources", "github.token")
    // 公开 API 走镜像时不读取个人令牌。登录与额度查询单独请求 GitHub 本站。
    private suspend fun githubToken(): String =
        if (proxy.githubMirrorPrefix() == null) preferences.read(githubTokenKey).orEmpty().trim() else ""
    private val json = Json { ignoreUnknownKeys = true }

    /** 用令牌换取 GitHub 登录名，令牌无效时抛出 [MarketException]。 */
    suspend fun viewerLogin(token: String): String {
        val response = client.get("$GITHUB_API/user") {
            header(HttpHeaders.UserAgent, "Trove")
            header(HttpHeaders.Accept, "application/vnd.github+json")
            header(HttpHeaders.Authorization, "Bearer ${token.trim()}")
        }
        if (response.status.value == 401) throw MarketException("GitHub 令牌无效或已过期")
        if (response.status.value !in 200..299) throw MarketException("GitHub 登录失败：HTTP ${response.status.value}")
        val login = json.parseToJsonElement(response.bodyAsText()).fdjString("login").trim()
        if (login.isEmpty()) throw MarketException("GitHub 未返回登录名")
        return login
    }

    /** 查询令牌的剩余额度，用于设置页提示；查询失败返回 null。 */
    suspend fun rateLimit(token: String): Pair<Int, Int>? {
        val response = runCatching {
            client.get("$GITHUB_API/rate_limit") {
                header(HttpHeaders.UserAgent, "Trove")
                header(HttpHeaders.Accept, "application/vnd.github+json")
                if (token.isNotBlank()) header(HttpHeaders.Authorization, "Bearer ${token.trim()}")
            }
        }.getOrNull() ?: return null
        if (response.status.value !in 200..299) return null
        val root = runCatching { json.parseToJsonElement(response.bodyAsText()) }.getOrNull() ?: return null
        val core = root.fdjObject("resources").fdjObject("core")
        return core.fdjLong("remaining").toInt() to core.fdjLong("limit").toInt()
    }

    private suspend fun <T> komiOrNull(request: suspend () -> T?): T? = try {
        withTimeoutOrNull(5_000) { request() }
    } catch (error: CancellationException) {
        throw error
    } catch (_: Exception) {
        null
    }

    private fun komiHit(entry: JsonElement): ReleaseSearchHit? {
        val path = entry.fdjString("htmlUrl").ifBlank { entry.fdjString("fullName") }
        val ref = parseReleaseRepository(AppSource.GITHUB, path) ?: return null
        return ReleaseSearchHit(ref, entry.fdjString("description"), entry.fdjObject("owner").fdjString("avatarUrl"),
            entry.fdjLong("stargazersCount"), entry.fdjString("pushedAt"), fromKomi = true)
    }

    private fun projectHit(ref: ReleaseRepositoryRef, entry: JsonElement) = ReleaseSearchHit(
        ref = ref,
        description = entry.fdjString("description"),
        icon = if (ref.source == AppSource.GITHUB) entry.fdjObject("owner").fdjString("avatar_url")
            else entry.fdjString("avatar_url"),
        stars = entry.fdjLong("stargazers_count"),
        updatedAt = entry.fdjString("pushed_at"),
    )

    suspend fun search(source: AppSource, keyword: String, page: Int): Pair<List<ReleaseSearchHit>, Boolean> {
        if (source == AppSource.GITHUB) {
            komiOrNull {
                val offset = page * PAGE_SIZE
                val root = get("$KOMI_API/search") {
                    parameter("q", keyword); parameter("platform", "android"); parameter("sort", "relevance")
                    parameter("limit", PAGE_SIZE); parameter("offset", offset)
                }
                val entries = root.fdjArray("items") ?: return@komiOrNull null
                val hits = entries.filterNot { it.fdjString("hasInstallersAndroid") == "false" }.mapNotNull(::komiHit)
                val total = root.fdjLong("totalHits", -1)
                val hasMore = if (total >= 0) offset + entries.size < total else entries.size == PAGE_SIZE
                hits to (entries.isNotEmpty() && hasMore)
            }?.let { return it }
        }
        val root = if (source == AppSource.GITHUB) {
            get("$GITHUB_API/search/repositories") {
                parameter("q", keyword)
                parameter("per_page", PAGE_SIZE); parameter("page", page + 1)
            }
        } else {
            get("https://gitlab.com/api/v4/projects") {
                parameter("search", keyword); parameter("simple", "true"); parameter("visibility", "public")
                parameter("order_by", "star_count"); parameter("sort", "desc")
                parameter("per_page", PAGE_SIZE); parameter("page", page + 1)
            }
        }
        val entries = if (source == AppSource.GITHUB) root.fdjArray("items").orEmpty() else (root as? JsonArray).orEmpty()
        val refs = entries.mapNotNull { entry ->
            val link = entry.fdjString(if (source == AppSource.GITHUB) "html_url" else "web_url")
            parseReleaseRepository(source, link)?.let { projectHit(it, entry) }
        }
        val hasMore = if (source == AppSource.GITHUB) (page + 1) * PAGE_SIZE < root.fdjLong("total_count")
            else entries.size >= PAGE_SIZE
        return refs to hasMore
    }

    /** Komi 后端榜单和发现流；不切换到其他来源。 */
    suspend fun komiPage(option: String, page: Int): Pair<List<ReleaseSearchHit>, Boolean> {
        val charts = mapOf("trending" to "trending", "releases" to "new-releases", "popular" to "most-popular")
        val category = charts[option]
        val root = if (category != null) {
            get("$KOMI_API/categories/$category/android")
        } else {
            get("$KOMI_API/feed") {
                parameter("platform", "android"); parameter("page", page + 1); parameter("limit", 20)
            }
        } ?: throw MarketException("Komi 榜单请求没有返回数据")
        val entries = if (category != null) {
            val all = (root as? JsonArray) ?: throw MarketException("Komi 榜单响应格式错误")
            all.drop(page * 20).take(20)
        } else root.fdjArray("items") ?: throw MarketException("Komi 发现响应格式错误")
        val topicCodes = when (option) {
            "ai" -> setOf("ai")
            "privacy" -> setOf("privacy", "security")
            "networking" -> setOf("networking", "browser", "messaging")
            "media" -> setOf("audio", "video", "photo")
            "social" -> setOf("social")
            "reading" -> setOf("reader", "notes")
            "tools" -> setOf("launcher", "backup", "self-hosted")
            else -> emptySet()
        }
        val hits = entries.filter { entry ->
            topicCodes.isEmpty() || entry.fdjArray("topicCodes").orEmpty().any { it.toString().trim('"').lowercase() in topicCodes }
        }.mapNotNull(::komiHit)
        val hasMore = if (category != null) (page + 1) * 20 < (root as JsonArray).size
            else root.fdjString("hasMore") == "true"
        return hits to hasMore
    }

    suspend fun githubRepository(ref: ReleaseRepositoryRef): ReleaseSearchHit? =
        komiOrNull {
            get("$KOMI_API/repo/${ref.path}")?.let(::komiHit)?.takeIf { it.ref.path.equals(ref.path, true) }
        } ?: get("$GITHUB_API/repos/${ref.path}")?.let { projectHit(ref, it) }

    suspend fun gitlabExists(ref: ReleaseRepositoryRef): Boolean =
        get("https://gitlab.com/api/v4/projects/${ref.path.encodeURLParameter()}") != null

    /** GitHub 优先取最新发布，缺少 APK 时按发布顺序查找可用版本。 */
    suspend fun latest(
        ref: ReleaseRepositoryRef,
        includePrereleases: Boolean = false,
        hit: ReleaseSearchHit? = null,
        preview: Boolean = false,
    ): RepositoryRelease? {
        val project = if (ref.source == AppSource.GITHUB) "$GITHUB_API/repos/${ref.path}"
            else "https://gitlab.com/api/v4/projects/${ref.path.encodeURLParameter()}"
        val summary = hit ?: try {
            get(project)?.let { projectHit(ref, it) } ?: return null
        } catch (error: IOException) {
            if (ref.source != AppSource.GITHUB) throw error
            // 仓库摘要仅用于图标和简介，连接中断不应阻止读取原站发布。
            ReleaseSearchHit(ref)
        }
        fun githubRelease(entry: JsonElement) = entry.fdjString("draft") != "true" &&
            (includePrereleases || entry.fdjString("prerelease") != "true") && githubAssets(entry).isNotEmpty()

        val release = if (ref.source == AppSource.GITHUB) {
            suspend fun firstRelease(url: String) = (get(url) {
                parameter("per_page", 1)
                parameter("page", 1)
            } as? JsonArray)?.firstOrNull()

            // Komi 仅用于列表预览；详情和下载以 GitHub 返回的附件为准。
            val cachedRelease = if (preview) komiOrNull {
                firstRelease("$KOMI_API/releases/${ref.path}")?.takeIf(::githubRelease)?.takeIf { entry ->
                    val tag = entry.fdjString("tag_name")
                    tag.isNotBlank() && tag != "." && tag != ".." && githubAssets(entry).all { asset ->
                        asset.url == "${ref.link}/releases/download/${tag.encodeURLParameter()}/${asset.name.encodeURLParameter()}"
                    }
                }
            } else null
            cachedRelease ?: run {
                val latest = try {
                    if (includePrereleases) firstRelease("$project/releases") else get("$project/releases/latest")
                } catch (_: IOException) {
                    // /latest 的连接或响应流中断时，改用同一仓库的发布列表。
                    null
                }
                // 多平台仓库可能先发布桌面版。仅补查最近一页，避免在搜索和榜单预览时遍历历史。
                latest?.takeIf(::githubRelease) ?: releaseEntries("$project/releases")
                    .take(RELEASE_PAGE_SIZE).firstOrNull { githubRelease(it) }
            }
        } else {
            releaseEntries("$project/releases").firstOrNull {
                it.fdjString("upcoming_release") != "true" && gitlabAssets(it).isNotEmpty() &&
                    (includePrereleases ||
                        !Regex("(?i)(alpha|beta|rc|nightly|snapshot)([._-]?\\d*)?(?:\\+[0-9a-z.-]+)?$")
                            .containsMatchIn(it.fdjString("tag_name")))
            }
        } ?: return null
        return RepositoryRelease(
            ref = ref, description = summary.description,
            notes = release.fdjString(if (ref.source == AppSource.GITHUB) "body" else "description"),
            icon = summary.icon,
            stars = summary.stars,
            updatedAt = summary.updatedAt,
            publishedAt = release.fdjString(if (ref.source == AppSource.GITHUB) "published_at" else "released_at"),
            tagName = release.fdjString("tag_name"),
            assets = if (ref.source == AppSource.GITHUB) githubAssets(release) else gitlabAssets(release),
        )
    }

    /** README 渲染后的 HTML（GitHub 用 vnd.github.html，直接是排好版的 HTML）；失败返回空串。 */
    /** README 正文缓存： GitHub 偶发 403/超时会让自述文件整页空白，缓存下来下次进页面直接出。 */
    private val readmeCache = mutableMapOf<String, String>()

    suspend fun readmeHtml(ref: ReleaseRepositoryRef): String {
        val cacheKey = ref.source.token + ":" + ref.path
        if (ref.source != AppSource.GITHUB) readmeCache[cacheKey]?.let { return it }
        val url = if (ref.source == AppSource.GITHUB) {
            "$GITHUB_API/repos/${ref.path}/readme"
        } else {
            "https://gitlab.com/api/v4/projects/${ref.path.encodeURLParameter()}/repository/files/README.md/raw"
        }
        val token = if (url.startsWith("$GITHUB_API/")) githubToken() else ""
        // 失败（额度、超时、TLS 抖动）重试一次，仍失败才返回空
        repeat(2) { attempt ->
            val response = runCatching {
                client.get(url) {
                    header(HttpHeaders.UserAgent, "Trove")
                    header(
                        HttpHeaders.Accept,
                        if (ref.source == AppSource.GITHUB) "application/vnd.github.html" else "text/plain",
                    )
                    if (token.isNotBlank()) header(HttpHeaders.Authorization, "Bearer ${token.trim()}")
                }
            }.getOrNull()
            if (response != null && response.status.value in 200..299) {
                val body = runCatching { response.bodyAsText() }.getOrDefault("")
                if (body.isNotBlank()) {
                    readmeCache[cacheKey] = body
                    return body
                }
            }
            if (attempt == 0) kotlinx.coroutines.delay(600)
        }
        return readmeCache[cacheKey].orEmpty()
    }

    private fun releaseEntries(url: String, retryFirst: Boolean = false) = flow {
        var offset = 0
        var pageSize = RELEASE_PAGE_SIZE
        var retry = retryFirst
        while (true) {
            val entries = try {
                get(url) {
                    parameter("per_page", pageSize)
                    parameter("page", offset / pageSize + 1)
                } as? JsonArray
            } catch (error: MarketException) {
                if (error.cause !is OversizedJson || pageSize == 1 || url.startsWith("https://gitlab.com/")) throw error
                // GitHub 每个附件都带上传者等元数据。10 → 5 → 1 均整除已读偏移，重试不跳页、不重复。
                pageSize = if (pageSize == RELEASE_PAGE_SIZE) 5 else 1
                continue
            }
            if (entries == null && offset == 0 && retry) {
                retry = false
                kotlinx.coroutines.delay(600)
                continue
            }
            entries ?: break
            for (entry in entries) emit(entry)
            if (entries.size < pageSize) break
            offset += entries.size
        }
    }

    /** 限制按原始发布条数计算，不因缩小分页而少取历史版本。 */
    suspend fun releases(ref: ReleaseRepositoryRef): List<RepositoryRelease> {
        val project = if (ref.source == AppSource.GITHUB) "$GITHUB_API/repos/${ref.path}"
        else "https://gitlab.com/api/v4/projects/${ref.path.encodeURLParameter()}"
        val parsed = mutableListOf<RepositoryRelease>()
        releaseEntries("$project/releases", retryFirst = true).take(100).collect { entry ->
            val assets = if (ref.source == AppSource.GITHUB) githubAssets(entry) else gitlabAssets(entry)
            if (assets.isEmpty()) return@collect
            parsed += RepositoryRelease(
                ref = ref,
                description = "",
                notes = entry.fdjString(if (ref.source == AppSource.GITHUB) "body" else "description"),
                icon = "",
                assets = assets,
                publishedAt = entry.fdjString(if (ref.source == AppSource.GITHUB) "published_at" else "released_at"),
                tagName = entry.fdjString("tag_name"),
            )
        }
        return parsed
    }

    private suspend fun get(url: String, configure: io.ktor.client.request.HttpRequestBuilder.() -> Unit = {}): JsonElement? {
        // 只有 GitHub 的 api.github.com 接受令牌；GitLab 匿名即可，避免把 GitHub 凭据发给第三方。
        val token = if (url.startsWith("$GITHUB_API/")) githubToken() else ""
        return withContext(Dispatchers.Default) {
            client.prepareGet(url) {
                header(HttpHeaders.UserAgent, "Trove")
                header(HttpHeaders.Accept, "application/json")
                if (token.isNotBlank()) header(HttpHeaders.Authorization, "Bearer ${token.trim()}")
                configure()
            }.execute { response -> parseResponse(response, url, token) }
        }
    }

    private class OversizedJson : Exception()

    // prepareGet 不预缓存响应。按解压后的实际字节限流，兼顾无 Content-Length 的响应。
    private suspend fun HttpResponse.readJsonText(): String {
        val buffer = bodyAsChannel().readBuffer(MAX_JSON_BYTES + 1L)
        if (buffer.size > MAX_JSON_BYTES) {
            throw MarketException("发布来源返回的数据过大", if (status.value in 200..299) OversizedJson() else null)
        }
        return buffer.readString()
    }

    private suspend fun parseResponse(response: HttpResponse, url: String, token: String): JsonElement? {
        if (response.status.value == 404) return null
        if (url.startsWith("$GITHUB_API/") && response.status.value !in 200..299 && proxy.githubMirrorPrefix() != null) {
            throw MarketException("GitHub 镜像请求失败（HTTP ${response.status.value}）")
        }
        if (!url.startsWith("$GITHUB_API/") && response.status.value !in 200..299) {
            throw MarketException("来源请求失败：HTTP ${response.status.value}")
        }
        // 403/429 的原因有三种，必须区分开，否则用户只会看到笼统的「额度用尽」：
        // 1) 真限流（body 里带 "rate limit"，可能是 core 也可能是 search 的独立配额）
        // 2) fine-grained 令牌没给 public 仓库读权限（body 里是 "Resource not accessible ..."）
        // 3) 其它拒绝（组织限制、仓库被禁等）
        if (response.status.value == 401 || response.status.value == 403 || response.status.value == 429) {
            val body = response.readJsonText()
            val message = runCatching { json.parseToJsonElement(body).fdjString("message") }.getOrDefault("")
            val remaining = response.headers["X-RateLimit-Remaining"]
            val limit = response.headers["X-RateLimit-Limit"]
            val resource = response.headers["X-RateLimit-Resource"] ?: "-"
            val used = response.headers["X-RateLimit-Used"] ?: "-"
            if (response.status.value == 401) {
                throw MarketException(
                    if (token.isNotBlank()) "GitHub 令牌已失效，请在设置中重新登录"
                    else "GitHub 拒绝了匿名请求，请在设置中登录 GitHub",
                )
            }
            if (message.contains("rate limit", ignoreCase = true)) {
                val hint = if (token.isNotBlank()) {
                    "该令牌在 $resource 上的配额已用尽"
                } else {
                    "请在设置中登录 GitHub 以提升额度（匿名仅 60 次/小时）"
                }
                throw MarketException("来源 API 请求次数已达上限（$resource 已用 $used/$limit），$hint")
            }
            if (message.contains("not accessible", ignoreCase = true) ||
                message.contains("Resource not accessible", ignoreCase = true)
            ) {
                throw MarketException("GitHub 令牌权限不足：请使用 classic token 并勾选 public_repo（当前令牌访问不了该仓库）")
            }
            if (message.isNotBlank()) throw MarketException("来源请求被拒绝：$message")
            throw MarketException("来源请求失败：HTTP ${response.status.value}")
        }
        if (response.status.value !in 200..299) throw MarketException("来源请求失败：HTTP ${response.status.value}")
        return json.parseToJsonElement(response.readJsonText())
    }

    private companion object {
        const val KOMI_API = "https://api.github-store.org/v1"
        const val PAGE_SIZE = 12
        const val RELEASE_PAGE_SIZE = 10
        const val MAX_JSON_BYTES = 2L * 1024 * 1024
        const val GITHUB_API = "https://api.github.com"
    }
}

internal fun parseReleaseRepository(source: AppSource, input: String): ReleaseRepositoryRef? {
    if (source != AppSource.GITHUB && source != AppSource.GITLAB) return null
    val host = if (source == AppSource.GITHUB) "github.com" else "gitlab.com"
    val candidate = input.trim()
    val path = if (candidate.startsWith("https://", true)) {
        val url = runCatching { Url(candidate) }.getOrNull() ?: return null
        if (!url.host.equals(host, true) || url.port != 443 || !url.user.isNullOrEmpty() || !url.password.isNullOrEmpty()) return null
        url.encodedPath.trim('/')
    } else {
        if (candidate.contains("://") || candidate.startsWith('/')) return null
        candidate.removePrefix("$host/").trim('/')
    }
    var parts = path.split('/').takeWhile { it != "-" }
    if (source == AppSource.GITHUB) parts = parts.take(2)
    if (parts.size < 2) return null
    parts = parts.dropLast(1) + parts.last().removeSuffix(".git")
    if (parts.any { !Regex("[A-Za-z0-9_][A-Za-z0-9_.-]*").matches(it) || it == "." || it == ".." }) return null
    return ReleaseRepositoryRef(source, parts.joinToString("/"))
}

internal fun githubAssets(release: JsonElement): List<ReleaseAsset> = release.fdjArray("assets").orEmpty().mapNotNull {
    val name = it.fdjString("name")
    val url = it.fdjString("browser_download_url")
    if (!name.endsWith(".apk", true) || !isPublicAssetUrl(url) || it.fdjString("state", "uploaded") != "uploaded") return@mapNotNull null
    val digest = it.fdjString("digest").removePrefix("sha256:")
    ReleaseAsset(name, url, it.fdjLong("size"), digest.takeIf { it.matches(Regex("[a-fA-F0-9]{64}")) }.orEmpty())
}

internal fun gitlabAssets(release: JsonElement): List<ReleaseAsset> = release.fdjObject("assets").fdjArray("links").orEmpty().mapNotNull {
    val url = it.fdjString("direct_asset_url").ifBlank { it.fdjString("url") }
    val name = it.fdjString("name").takeIf { it.endsWith(".apk", true) }
        ?: runCatching { Url(url).encodedPath.substringAfterLast('/') }.getOrNull().orEmpty()
    if (!name.endsWith(".apk", true) || !isPublicAssetUrl(url)) return@mapNotNull null
    ReleaseAsset(name, url, 0L)
}

private fun isPublicAssetUrl(value: String): Boolean = runCatching {
    val url = Url(value)
    url.protocol.name == "https" && url.user.isNullOrEmpty() && url.password.isNullOrEmpty() && url.host.isNotBlank()
}.getOrDefault(false)