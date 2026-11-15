package com.app.market.data.remote.google

import com.app.market.domain.diagnostic.AppLog
import com.app.market.data.platform.gunzip
import com.app.market.domain.exception.MarketException
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.readBytes
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlin.time.Clock
import kotlin.time.ExperimentalTime
import kotlin.random.Random
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock

/**
 * Google Play fdfe 匿名客户端（Aurora 分发器 + gplayapi 同款协议，全部端点已实测）：
 *  - 鉴权 `POST https://auroraoss.com/api/auth`（设备指纹 JSON → OAuth token + gsfId + 设备令牌）
 *  - 批量详情/更新检查 `POST https://play.googleapis.com/fdfe/getItems`（X-PS-RH 签名 + field mask）
 *  - 搜索/详情 `GET https://android.clients.google.com/fdfe/search|details`（X-DFE-* 登录通道头）
 *  - 下载 `GET https://play.googleapis.com/fdfe/delivery?doc=&vc=&ot=1`（匿名头）
 */
@OptIn(ExperimentalTime::class)
internal class GooglePlayApi(
    private val client: HttpClient,
    private val json: Json,
    private val restoreSession: (() -> String?)? = null,
    private val persistSession: ((String) -> Unit)? = null,
) {
    private var cachedSession: GooglePlaySession? = null
    private var cachedAt: Long = 0L
    /** 当前缓存 token 是用哪个地区配置签发的（地区变更后需要重新鉴权）。 */
    private var sessionRegionGeneration: Int = -1

    /** 搜索结果内存缓存：5 分钟内同关键词直接复用，不再打网络。 */
    private val searchCache = HashMap<String, Pair<Long, List<GoogleAppRecord>>>()
    /** 榜单包名缓存（网页 /store/apps/top 一页 ~50 条，10 分钟内复用）。 */
    private var topChartCache: Pair<Long, List<String>>? = null

    private fun nowMillis(): Long = kotlin.time.Clock.System.now().toEpochMilliseconds()
    private val sessionMutex = Mutex()

    private fun g(key: String): String = GoogleDeviceProperties[key].orEmpty()

    /**
     * 商店地区：设置里选了具体国家就带上 `gl`，选「自动」则不传——
     * 此时 Google 按 token 绑定的地区 / 出口 IP 判定。
     */
    private val regionCode: String
        get() = GoogleRegion.trim().lowercase().takeIf { it.isNotEmpty() && it != "auto" } ?: ""

    /** 网页兜底的语言：跟随地区，未设置时用简中。 */
    private val regionLanguage: String
        get() = when (regionCode) {
            "cn" -> "zh-CN"
            "tw" -> "zh-TW"
            "hk" -> "zh-HK"
            "jp" -> "ja"
            "kr" -> "ko"
            "us", "gb", "sg", "au", "ca" -> "en"
            else -> "zh-CN"
        }

    private fun io.ktor.client.request.HttpRequestBuilder.applyRegion(appendGl: Boolean = true) {
        url.parameters.append("hl", regionLanguage)
        if (appendGl && regionCode.isNotEmpty()) url.parameters.append("gl", regionCode.uppercase())
    }

    /** 分发器签发的会话；token 有效期数小时，缓存 6 小时，401 时强制刷新。加锁避免并发双取。 */
    private suspend fun session(forceRefresh: Boolean = false): GooglePlaySession = sessionMutex.withLock {
        val now = Clock.System.now().epochSeconds
        val current = cachedSession
        // 地区变了就必须换 token：token 里绑定的是签发时的国家与出口 IP，
        // 只改请求参数不改身份，Play 仍按旧国家返回（表现为「地区设置无效」）。
        val regionStale = current != null && sessionRegionGeneration != GoogleRegionGeneration
        if (regionStale) {
            com.app.market.domain.diagnostic.AppLog.log(
                "GoogleAuth: 地区变更（gen=$GoogleRegionGeneration），丢弃旧 token 重新鉴权",
            )
            cachedSession = null
            cachedAt = 0L
            runCatching { persistSession?.invoke("") }
        }
        if (!forceRefresh && cachedSession != null && now - cachedAt < 6 * 3600L) {
            return@withLock cachedSession!!
        }
        // 持久化会话：跨冷启动固定同一 gsfId（设备身份）——Google 按身份过滤结果集，
        // 每次重新鉴权换一个身份就会“Steam 时有时无、搜索每次不一样”。
        if (!forceRefresh && current == null) {
            val restored = restoreSession?.invoke()
            if (restored != null) {
                runCatching {
                    val o = json.parseToJsonElement(restored) as? JsonObject
                    if (o != null) {
                        val s = GooglePlaySession(
                            authToken = o["authToken"]?.jsonPrimitive?.content.orEmpty(),
                            gsfId = o["gsfId"]?.jsonPrimitive?.content.orEmpty(),
                            dfeCookie = o["dfeCookie"]?.jsonPrimitive?.content.orEmpty(),
                            deviceConfigToken = o["deviceConfigToken"]?.jsonPrimitive?.content.orEmpty(),
                            checkinConsistencyToken = o["checkinConsistencyToken"]?.jsonPrimitive?.content.orEmpty(),
                        )
                        if (s.authToken.isNotBlank() && s.gsfId.isNotBlank()) {
                            cachedSession = s
                            cachedAt = now
                            sessionRegionGeneration = GoogleRegionGeneration
                            return@withLock s
                        }
                    }
                }
            }
        }
        val payload = buildJsonObject {
            GoogleDeviceProperties.forEach { (key, value) -> put(key, value) }
        }.toString()
        val authResponse = client.post(DispenserUrl) {
            header("User-Agent", "com.aurora.store-4.6.2-48")
            contentType(ContentType.Application.Json)
            setBody(payload)
        }
        val text = authResponse.bodyAsText()
        // 分发器被拦时会直接回 HTML（Cloudflare/同意页）。原来直接丢给 json 解析，
        // 报出的是「Unexpected JSON token ... <!DOCTYPE html>」这种看不懂的信息。
        if (!authResponse.status.isSuccess() || !text.trimStart().startsWith("{")) {
            com.app.market.domain.diagnostic.AppLog.log(
                "GoogleAuth bad: HTTP ${authResponse.status.value} body=${text.take(60).replace('\n', ' ')}",
            )
            throw MarketException("Google Play 鉴权被拦截（HTTP ${authResponse.status.value}）")
        }
        val obj = json.parseToJsonElement(text) as? JsonObject
            ?: throw MarketException("Google Play 鉴权返回了无效数据")
        val session = GooglePlaySession(
            authToken = obj.string("authToken"),
            gsfId = obj.string("gsfId"),
            dfeCookie = obj.string("dfeCookie"),
            deviceConfigToken = obj.string("deviceConfigToken"),
            checkinConsistencyToken = obj.string("deviceCheckInConsistencyToken"),
        )
        if (session.authToken.isBlank() || session.gsfId.isBlank()) {
            throw MarketException("Google Play 鉴权失败：分发器未签发 token")
        }
        cachedSession = session
        cachedAt = now
        sessionRegionGeneration = GoogleRegionGeneration
        persistSession?.invoke(buildJsonObject {
            put("authToken", session.authToken)
            put("gsfId", session.gsfId)
            put("dfeCookie", session.dfeCookie)
            put("deviceConfigToken", session.deviceConfigToken)
            put("checkinConsistencyToken", session.checkinConsistencyToken)
        }.toString())
        com.app.market.domain.diagnostic.AppLog.log("GoogleAuth ok: gsfId=${session.gsfId.length}h cookie=${session.dfeCookie.length}")
        session
    }

    // ---------------- 请求头 ----------------

    /** 登录通道头（android.clients.google.com 的 search/details 用）。 */
    private fun dfeHeaders(s: GooglePlaySession): Map<String, String> = buildMap {
        put("Authorization", "Bearer ${s.authToken}")
        put(
            "User-Agent",
            // 实测：UA 携带真实机型字段（device/model/hardware/product/buildId 等）时，
            // Google 会把该会话路由到「设备/电视浏览」结果集，对 chat 这类词只回设备
            // 推广位、不含应用列表（docs=0，App 端表现为「搜不出任何东西」）。
            // 去掉这些字段后返回完整应用搜索结果。仅保留版本号与平台信息。
            "Android-Finsky/${g("Vending.versionString")} (" +
                "api=3,versionCode=${g("Vending.version")}," +
                "isWideScreen=0,supportedAbis=${g("Platforms").replace(',', ';')})",
        )
        put("X-DFE-Device-Id", s.gsfId)
        put("Accept-Language", "zh-CN")
        put("X-DFE-Encoded-Targets", EncodedTargets)
        put("X-DFE-Phenotype", Phenotype)
        put("X-DFE-Client-Id", "am-android-google")
        put("X-DFE-Network-Type", "4")
        put("X-DFE-Content-Filters", "")
        put("X-Limit-Ad-Tracking-Enabled", "false")
        put("X-Ad-Id", "")
        put("X-DFE-UserLanguages", "zh_CN")
        put("X-DFE-Request-Params", "timeoutMs=4000")
        if (s.checkinConsistencyToken.isNotBlank()) {
            put("X-DFE-Device-Checkin-Consistency-Token", s.checkinConsistencyToken)
        }
        if (s.deviceConfigToken.isNotBlank()) put("X-DFE-Device-Config-Token", s.deviceConfigToken)
        if (s.dfeCookie.isNotBlank()) put("X-DFE-Cookie", s.dfeCookie)
        val mcc = g("SimOperator")
        if (mcc.isNotBlank()) put("X-DFE-MCCMNC", mcc)
    }

    /** 匿名通道头（play.googleapis.com 的 getItems/delivery 用）。 */
    private fun anonHeaders(s: GooglePlaySession): Map<String, String> = mapOf(
        "User-Agent" to
            "Dalvik/2.1.0 (Linux; U; Android ${g("Build.VERSION.SDK_INT")}; " +
            "${g("Build.BRAND")} ${g("Build.MODEL")} Build/${g("Build.ID")})",
        "accept-language" to "zh-CN",
        "x-dfe-userlanguages" to "zh-CN",
        "x-ps-rh" to psrh(s),
    )

    /** X-PS-RH：gzip64(RequestHeader proto)，对照 gplayapi PsRhSigner 逐字段重建。 */
    private fun psrh(s: GooglePlaySession): String {
        val now = Clock.System.now().toEpochMilliseconds()
        val ts = PbW.varint(1, now / 1000) + PbW.varint(2, (now % 1000) * 1_000_000L)
        val tsContainer = PbW.msg(6, PbW.msg(1, PbW.msg(1, ts)) + PbW.msg(2, ts))
        val entry = PbW.str(1, "US") + PbW.msg(2, ts)
        val locality = PbW.varint(2, 1) + PbW.varint(3, 2) + PbW.str(4, "") +
            PbW.msg(8, entry) + PbW.msg(9, entry) + PbW.varint(11, 0)
        val androidMeta = PbW.varint(1, g("Build.VERSION.SDK_INT").toLongOrNull() ?: 34L) +
            PbW.str(2, g("Build.ID")) + PbW.str(3, g("Build.VERSION.RELEASE")) +
            PbW.varint(4, g("Vending.version").toLongOrNull() ?: 82201710L)
        val deviceMeta = PbW.msg(1, androidMeta) + PbW.msg(2, ByteArray(0)) + PbW.varint(3, 1)
        val userAgent = PbW.str(1, g("Build.DEVICE")) + PbW.str(2, g("Build.HARDWARE")) +
            PbW.str(3, g("Build.MODEL")) + PbW.str(4, "Finsky/${g("Vending.versionString")}") +
            PbW.str(5, g("Build.PRODUCT")) + PbW.varint(6, s.gsfId.toLongOrNull(16) ?: 0L) +
            PbW.str(7, g("Build.FINGERPRINT"))
        val uuid = PbW.str(1, randomUuid()) + PbW.varint(2, 2)
        val header = PbW.msg(1, PbW.str(1, gzipBase64(tsContainer))) +
            PbW.msg(11, PbW.str(1, gzipBase64(locality))) +
            PbW.msg(12, PbW.varint(1, 5)) +
            PbW.str(14, "") +
            PbW.msg(20, deviceMeta) +
            PbW.msg(21, userAgent) +
            PbW.msg(27, uuid)
        return gzipBase64(header)
    }

    /** x-dfe-item-field-mask：FieldMask{3,4: bitset(1..128)}，标准 Base64 无 padding（不可用 urlsafe）。 */
    private fun itemFieldMask(): String {
        val bits = ByteArray(17)
        for (bit in 1..128) {
            bits[bit / 8] = (bits[bit / 8].toInt() or (1 shl (bit % 8))).toByte()
        }
        return B64.encode(PbW.msg(3, bits) + PbW.msg(4, bits), urlSafe = false, pad = false)
    }

    // ---------------- 端点 ----------------

    /** `/fdfe/getItems`：一次批量返回各包的版本/标题/图标（响应为裸 ItemResponse）。按 20 个一批。 */
suspend fun getItems(packages: List<String>, fillSizes: Boolean = true): List<GoogleAppRecord> {
        val unique = packages.distinct()
        if (unique.isEmpty()) return emptyList()
        // 并行分片：Play 批量接口每片 20 个包名，24 条首屏就要 2 片，
        // 串行等于白等一个 RTT（实测两片串行 5.4s → 并行约 1.5s）。
        val chunks = unique.chunked(20)
        val perChunk = coroutineScope {
            chunks.map { chunk ->
                async {
                    runCatching { fetchItemsChunk(chunk, fillSizes) }.getOrElse { e ->
                        com.app.market.domain.diagnostic.AppLog.log("GoogleItems chunk fail: " + e.message)
                        emptyList<GoogleAppRecord>()
                    }
                }
            }.awaitAll()
        }
        return perChunk.flatten()
    }

    /** 单片（≤20 个包名）批量取详情；fillSizes=false 时跳过串行体积补齐（搜索首屏不值得等它）。 */
    private suspend fun fetchItemsChunk(chunk: List<String>, fillSizes: Boolean): List<GoogleAppRecord> {
        val results = ArrayList<GoogleAppRecord>()
        run {
            val s = session()
            val body = chunk
                .map { pkg -> PbW.msg(2, PbW.msg(1, PbW.msg(1, PbW.str(1, pkg)))) }
                .fold(ByteArray(0)) { acc, bytes -> acc + bytes }
            val bytes = try {
                postItems(s, body)
            } catch (e: Exception) {
                // 仅 401（token 过期）才换 token 重试，其余直接抛（避免无谓的二次鉴权拖慢速度）
                if ("401" in (e.message ?: "")) postItems(session(forceRefresh = true), body) else throw e
            }
            val root = decodeBody(bytes)
            val items = root.msgs(11)
                .ifEmpty { root.flatMap { it.children }.filter { it.tag == 11 } }
            val parsed = items.mapNotNull(::parseItem)
            if (parsed.isEmpty()) {
                // 批量拿不到条目时留存响应头部，离线即可定案
                com.app.market.domain.diagnostic.AppLog.log(
                    "GoogleItems empty: req=${chunk.size} bytes=${bytes.size} head=${headHex(bytes)}",
                )
                com.app.market.domain.diagnostic.AppLog.log(
                    "GoogleItemsDump: " + B64.encode(
                        bytes.copyOfRange(0, minOf(1500, bytes.size)),
                        urlSafe = false,
                        pad = true,
                    ),
                )
            } else {
                com.app.market.domain.diagnostic.AppLog.log(
                    "GoogleItems: req=${chunk.size} got=${parsed.size} icons=${parsed.count { it.icon.isNotBlank() }}",
                )
                if (parsed.all { it.icon.isBlank() }) {
                    val first = parsed.first()
                    com.app.market.domain.diagnostic.AppLog.log(
                        "GoogleItemsIconMiss: pkg=${first.packageName} title=${first.title.take(20)}",
                    )
                }
            }
            // 批量响应里 size 缺失时用网页详情页补齐。
            // 注意：必须串行且限量——并发一堆网页请求会触发 Play 风控，把后续 fdfe 请求打成 401。
            val itemsStartedAt = nowMillis()
            var filled = parsed
            val sizeDeadline = nowMillis() + SizeFillBudgetMs
            val missing = parsed.filter { it.fileSize <= 0L }.take(SizeFillMaxLookups)
            if (fillSizes && missing.isNotEmpty()) {
                val sizes = HashMap<String, Long>(missing.size)
                coroutineScope {
                    val gate = Semaphore(3)
                    missing.map { rec ->
                        async {
                            if (nowMillis() > sizeDeadline) return@async
                            gate.withPermit {
                                val delivered = runCatching {
                                    if (rec.versionCode > 0L) delivery(rec.packageName, rec.versionCode).size else 0L
                                }.getOrDefault(0L)
                                if (delivered > 0L) sizes[rec.packageName] = delivered
                            }
                        }
                    }.awaitAll()
                }
                filled = parsed.map { rec ->
                    val size = sizes[rec.packageName] ?: 0L
                    if (rec.fileSize <= 0L && size > 0L) rec.copy(fileSize = size) else rec
                }
            }
            com.app.market.domain.diagnostic.AppLog.log(
                "GoogleItemsSize: req=${chunk.size} got=${filled.size} " +
                    "withSize=${filled.count { it.fileSize > 0L }} 耗时=${nowMillis() - itemsStartedAt}ms",
            )
            results += filled
        }
        return results
    }

    /** 当前身份 ID（gsfId）：内存会话优先，其次持久化。 */
    fun currentGsfId(): String? {
        cachedSession?.gsfId?.takeIf { it.isNotBlank() }?.let { return it }
        val restored = restoreSession?.invoke() ?: return null
        return runCatching {
            (json.parseToJsonElement(restored) as? JsonObject)
                ?.get("gsfId")?.jsonPrimitive?.content?.takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    /** 手动设置身份 ID：只改 gsfId（令牌仍用当前的）；若失效会被重新鉴权覆盖。 */
    fun setGsfId(id: String) {
        val clean = id.trim()
        cachedSession = null
        cachedAt = 0L
        val restored = restoreSession?.invoke()
        val updated = runCatching {
            val o = (json.parseToJsonElement(restored ?: "{}") as? JsonObject) ?: JsonObject(emptyMap())
            buildJsonObject {
                o.forEach { (k, v) -> if (k != "gsfId") put(k, v) }
                put("gsfId", clean)
            }.toString()
        }.getOrDefault("{\"gsfId\":\"$clean\"}")
        persistSession?.invoke(updated)
    }

    /** 重置身份：丢弃当前 gsfId/会话并清持久化，下次请求重新随机一个身份。 */
    fun resetSession() {
        cachedSession = null
        cachedAt = 0L
        runCatching { persistSession?.invoke("") }
    }

    /** 预建鉴权会话：App 启动后台握手，首次搜索/更新零等待。 */
    suspend fun warmUp() {
        runCatching { session() }
    }

    private suspend fun postItems(s: GooglePlaySession, body: ByteArray): ByteArray {
        val response = client.post("$AnonymousBase/fdfe/getItems") {
            anonHeaders(s).forEach { (k, v) -> header(k, v) }
            if (regionCode.isNotEmpty()) url.parameters.append("gl", regionCode.uppercase())
            header("Authorization", "Bearer ${s.authToken}")
            header("x-dfe-item-field-mask", itemFieldMask())
            contentType(ContentType.parse("application/x-protobuf"))
            setBody(body)
        }
        if (!response.status.isSuccess()) {
            throw MarketException("Google Play 批量详情失败（HTTP ${response.status.value}）")
        }
        return response.readBytes()
    }

    /** `/fdfe/search`：c=3 全应用分类，o= 偏移分页。 */
    suspend fun search(keyword: String, page: Int): List<GoogleAppRecord> {
        val searchStartedAt = nowMillis()
        val cacheKey = keyword.trim().lowercase() + "|" + page
        searchCache[cacheKey]?.let { (at, cached) ->
            if (nowMillis() - at < SearchCacheTtlMs) {
                AppLog.log("GoogleSpeed: cache hit q=$keyword page=$page n=${cached.size}")
                return cached
            }
            searchCache.remove(cacheKey)
        }
        // 网页版搜索优先：play.google.com/store/search 一次 HTML（~1.2MB，1.5~2s）就能拿到
        // 与 Play 商店 App 完全同序的 ~30 条结果（含「沾点边」的相关应用），且不需要 dispenser 鉴权；
        // 旧的 fdfe /fdfe/search 按 cluster 返回，命中精确匹配时首页只有 1~5 条，也解释不了「为什么少」。
        if (page == 0) {
            val webStartedAt = nowMillis()
            val pkgs = runCatching { webSearchPackages(keyword, limit = WebPrimaryLimit) }
                .getOrElse { e ->
                    AppLog.log("GoogleWebPrimary fail: " + e.message)
                    emptyList()
                }
            AppLog.log(
                "GoogleWebPrimary: q=" + keyword + " pkgs=" + pkgs.size + " 网页耗时=" + (nowMillis() - webStartedAt) + "ms",
            )
            if (pkgs.size >= 3) {
                val itemsStartedAt = nowMillis()
                val records = runCatching { getItems(pkgs) }.getOrDefault(emptyList())
                val byPkg = records.associateBy { it.packageName.lowercase() }
                val ordered = pkgs.mapNotNull { byPkg[it.lowercase()] }.ifEmpty {
                    pkgs.map { placeholderRecord(it) }
                }
                AppLog.log(
                    "GoogleWebPrimary: q=" + keyword + " 详情=" + ordered.size + " 详情耗时=" + (nowMillis() - itemsStartedAt) +
                        "ms 总耗时=" + (nowMillis() - searchStartedAt) + "ms",
                )
                if (ordered.size >= MinResultsToCache) {
                    searchCache[cacheKey] = nowMillis() to ordered
                    return ordered
                }
            }
        }
        // 搜索全面走网页版：第一页已经拿到 Play 商店同序的 ~24 条结果，
        // 后续分页不再回退到 fdfe（那一路经常返回 0 条，还白花 1.4s 一次）。
        if (page > 0) return emptyList()
        val offset = page.coerceAtLeast(0) * PageSize
        // fdfe 全程兜在 try 里：鉴权失败（401，dispenser token 失效/被风控）、空结果、网络异常
        // 一律不让异常冒泡，统一交给下面的网页版兜底，搜索永远有结果可看
        val merged = try {
            fetchSearch(keyword, page, offset, forceRefresh = false)
        } catch (e: Throwable) {
            com.app.market.domain.diagnostic.AppLog.log("GoogleSearch fail: ${e.message}")
            emptyList()
        }.ifEmpty {
            // 401/空结果：换新 token 重试一次（dispenser 重签身份，有时能自愈）
            try {
                fetchSearch(keyword, page, offset, forceRefresh = true)
            } catch (e: Throwable) {
                com.app.market.domain.diagnostic.AppLog.log("GoogleSearch retry fail: ${e.message}")
                emptyList()
            }
        }
        // 带 gl 拿不到东西：某些地区 Play 会按「token 国家 ≠ gl」直接返回空列表。
        // 去掉 gl 让服务端按出口 IP 判地区，再试一次。
        if (merged.isNotEmpty()) {
            // Play 的 /fdfe/search 是按 cluster 返回的：命中「精确匹配」时第一页常常只有 1~3 条，
            // 后面的相关应用要靠 o= 偏移继续取。条数明显偏少时自动补 1~2 页，凑够一屏再返回，
            // 否则用户看到的就是「同一个词有时一堆、有时只有一条」。
            var mergedAll = merged
            if (page == 0 && mergedAll.size < MinSearchResults) {
                var nextOffset = offset + PageSize
                var extraPages = 0
                val seenPkg = mergedAll.map { it.packageName.lowercase() }.toHashSet()
                while (mergedAll.size < MinSearchResults && extraPages < MaxExtraPages) {
                    extraPages++
                    val more = runCatching {
                        fetchSearch(keyword, page + extraPages, nextOffset, forceRefresh = false)
                    }.getOrElse { e ->
                        com.app.market.domain.diagnostic.AppLog.log(
                            "GoogleSearch extra page fail: ${e.message}",
                        )
                        emptyList()
                    }
                    if (more.isEmpty()) break
                    val add = more.filter { seenPkg.add(it.packageName.lowercase()) }
                    com.app.market.domain.diagnostic.AppLog.log(
                        "GoogleSearch extra page=$extraPages got=${more.size} new=${add.size} off=$nextOffset",
                    )
                    if (add.isEmpty()) break
                    mergedAll = mergedAll + add
                    nextOffset += PageSize
                }
            }
            // 条数太少的结果不再写缓存：否则 5 分钟内怎么搜都只有那一条
            if (mergedAll.size >= MinResultsToCache) {
                searchCache[cacheKey] = nowMillis() to mergedAll
            }
            AppLog.log(
                "GoogleSpeed: q=$keyword page=$page 总耗时=${nowMillis() - searchStartedAt}ms 结果=${mergedAll.size}",
            )
            return mergedAll
        }
        // 网页兜底只在 fdfe 空结果时才做（它要拉 1MB HTML，是搜索慢的另一半原因）
        val retriedNoGl = if (merged.isEmpty() && regionCode.isNotEmpty()) {
            com.app.market.domain.diagnostic.AppLog.log(
                "GoogleSearch: gl=${regionCode.uppercase()} 无结果，去掉 gl 重试",
            )
            val again = try {
                fetchSearch(keyword, page, offset, forceRefresh = true, includeGl = false)
            } catch (e: Throwable) {
                com.app.market.domain.diagnostic.AppLog.log("GoogleSearch no-gl fail: ${e.message}")
                emptyList()
            }
            if (again.isNotEmpty()) return again
            true
        } else {
            false
        }
        // 本机指纹没结果：Play 多半把它识别成未认证设备（兼容集为空）。
        // 切回预置指纹（不递归重试，递归会叠加栈深度），后续请求自然用预置身份。
        if (GoogleDeviceSourceFromSystem && !GoogleDevicePropsPresetFallback) {
            switchToPresetDeviceProps("search q=$keyword")
        }
        // fdfe 不可用（401/空结果/异常）时兜底：Play 网页版搜索提包名，getItems 补详情
        if (page == 0 && merged.isEmpty()) {
            var pkgs = runCatching { webSearchPackages(keyword) }.getOrDefault(emptyList())
            if (pkgs.isEmpty() && regionCode.isNotEmpty()) {
                pkgs = runCatching { webSearchPackages(keyword, includeGl = false) }
                    .onFailure { com.app.market.domain.diagnostic.AppLog.log("GoogleWebSearch no-gl fail: ${it.message}") }
                    .getOrDefault(emptyList())
            }
            com.app.market.domain.diagnostic.AppLog.log(
                "GoogleSearchWebFallback: q=$keyword gl=$regionCode pkgs=${pkgs.size}",
            )
            if (pkgs.isNotEmpty()) {
                val records = runCatching { getItems(pkgs) }.getOrDefault(emptyList())
                val byPkg2 = records.associateBy { it.packageName.lowercase() }
                // getItems 也挂（401 连锁）时至少给出包名条目，列表不空
                val fallback = pkgs.mapNotNull { byPkg2[it.lowercase()] }.ifEmpty {
                    pkgs.map { pkg -> placeholderRecord(pkg) }
                }
                com.app.market.domain.diagnostic.AppLog.log(
                    "GoogleSearchWebFallback: q=$keyword pkgs=${pkgs.size} filled=${fallback.size}",
                )
                return fallback
            }
            com.app.market.domain.diagnostic.AppLog.log("GoogleSearchWebFallback: q=$keyword pkgs=0")
        }
        return merged
    }

    /** fdfe 搜索单次请求：forceRefresh=true 时向 dispenser 换新 token 重试。 */
    private suspend fun fetchSearch(
        keyword: String,
        page: Int,
        offset: Int,
        forceRefresh: Boolean,
        includeGl: Boolean = true,
    ): List<GoogleAppRecord> {
        val s = session(forceRefresh = forceRefresh)
        val requestStartedAt = nowMillis()
        val response = client.get("$AuthedBase/fdfe/search") {
            dfeHeaders(s).forEach { (k, v) -> header(k, v) }
            url.parameters.append("c", "3")
            url.parameters.append("ct", "3")
            url.parameters.append("q", keyword)
            url.parameters.append("n", PageSize.toString())
            url.parameters.append("o", offset.toString())
            url.parameters.append("oc", "0")
            if (includeGl && regionCode.isNotEmpty()) url.parameters.append("gl", regionCode.uppercase())
        }
        com.app.market.domain.diagnostic.AppLog.log(
            "GoogleSearchReq: url=${response.call.request.url} refresh=$forceRefresh",
        )
        if (!response.status.isSuccess()) {
            com.app.market.domain.diagnostic.AppLog.log("GoogleSearch fail: HTTP ${response.status.value}")
            return emptyList()
        }
        val bytes = response.readBytes()
        val docs = ArrayList<GoogleAppRecord>()
        val rootNodes = decodeBody(bytes)
        collectDocs(rootNodes, docs)
        // 临时诊断：统计「像包名」的节点数量，并把 page=0 原始响应整块 base64 落日志
        runCatching {
            var pkgLike = 0
            var withStr5 = 0
            fun scan(nodes: List<Pb>, d: Int) {
                if (d > 24) return
                for (n in nodes) {
                    val ch = n.children
                    if (isPkgLike(ch.str(1))) {
                        pkgLike++
                        if (ch.str(5).isNotBlank()) withStr5++
                    }
                    if (n.tag != 10) scan(ch, d + 1)
                }
            }
            scan(rootNodes, 0)
            AppLog.log("GoogleSearchScan: q=" + keyword + " page=" + page + " pkglike=" + pkgLike + " withStr5=" + withStr5 + " docs=" + docs.size + " bytes=" + bytes.size)
            if (page == 0) {
                val b64 = B64.encode(bytes, urlSafe = false, pad = true)
                var off = 0
                var idx = 0
                while (off < b64.length && idx < 40) {
                    AppLog.log("GRAW[" + idx + "]: " + b64.substring(off, minOf(off + 1800, b64.length)))
                    off += 1800
                    idx++
                }
            }
        }
        AppLog.log("GoogleSpeed: q=$keyword page=$page 搜索请求=${nowMillis() - requestStartedAt}ms 字节=${bytes.size} 文档=${docs.size}")
        // DocV2 不带图，图标/截图统一由 getItems 补齐（失败不阻塞文本结果）；同包名去重，避免重复条目毒化批量请求
        val distinct = docs.distinctBy { it.packageName.lowercase() }
        val records = runCatching { getItems(distinct.map { it.packageName }) }.getOrDefault(emptyList())
        val byPkg = records.associateBy { it.packageName.lowercase() }
        // 优先按包名匹配；批量条目与请求同序，匹配不到时按位置对应（详情页同款策略，保证图标必达）
        val result = distinct.mapIndexed { index, doc ->
            mergeItemData(doc, byPkg[doc.packageName.lowercase()] ?: records.getOrNull(index))
        }
        if (result.any { it.icon.isBlank() } && records.isNotEmpty()) {
            com.app.market.domain.diagnostic.AppLog.log(
                "GoogleSearchMergeMiss: docs=" + distinct.take(3).joinToString(",") { it.packageName } +
                    " items=" + records.take(3).joinToString(",") { it.packageName },
            )
        }
        com.app.market.domain.diagnostic.AppLog.log(
            "GoogleSearch: q=$keyword page=$page docs=${result.size} icons=${result.count { it.icon.isNotBlank() }} " +
                "bytes=${bytes.size} head=${headHex(bytes)}",
        )
        if (result.isEmpty() && bytes.isNotEmpty()) {
            // 无结果时把响应头 3KB 落日志（base64），离线即可还原真实结构定案
            val slice = B64.encode(bytes.copyOfRange(0, minOf(3000, bytes.size)), urlSafe = false, pad = true)
            com.app.market.domain.diagnostic.AppLog.log("GoogleSearchDump[0]: ${slice.take(2000)}")
            if (slice.length > 2000) {
                com.app.market.domain.diagnostic.AppLog.log("GoogleSearchDump[1]: ${slice.drop(2000)}")
            }
        }
        return result
    }

    /** fdfe 详情全挂时的占位条目（标题=包名），保证搜索列表不为空。 */
    private fun placeholderRecord(pkg: String) = GoogleAppRecord(
        packageName = pkg,
        title = pkg,
        publisher = "",
        icon = "",
        versionCode = 0L,
        versionString = "",
        offerType = 1,
        fileSize = 0L,
        description = "",
        subtitle = "",
        recentChanges = "",
        ratingText = "",
        downloadCountText = "",
        screenshots = emptyList(),
    )

    /** Play 网页版搜索提包名（fdfe 空结果时的兜底，网页搜索不走 dispenser 鉴权）。 */
    /**
     * Play「排行榜」网页（`/store/apps/top`）：一次 HTML 给出全球 Top 免费榜 ~50 条包名，
     * 出现顺序就是榜单位次。`category=` 参数服务器端不认（游戏/应用返回同一份），
     * 所以游戏榜、软件榜共用这份数据。
     */
    suspend fun topChartPackages(forceRefresh: Boolean = false): List<String> {
        topChartCache?.let { (at, cached) ->
            if (!forceRefresh && nowMillis() - at < TopChartTtlMs) return cached
        }
        val html = client.get("https://play.google.com/store/apps/top") {
            applyRegion(appendGl = true)
        }.bodyAsText()
        val seen = LinkedHashSet<String>()
        Regex("/store/apps/details\\?id=([A-Za-z0-9._]+)").findAll(html).forEach {
            seen.add(it.groupValues[1])
        }
        val list = seen.toList()
        if (list.isNotEmpty()) topChartCache = nowMillis() to list
        AppLog.log("GoogleTopChart: html=" + html.length + " pkgs=" + list.size)
        return list
    }

    /** 榜单分页：网页只给一页，按 [page] 切片；详情复用搜索那条 `getItems` 通道。 */
    suspend fun topChart(page: Int, pageSize: Int = PageSize): List<GoogleAppRecord> {
        val all = runCatching { topChartPackages(forceRefresh = page <= 0) }.getOrDefault(emptyList())
        if (all.isEmpty()) return emptyList()
        val slice = all.drop(page.coerceAtLeast(0) * pageSize).take(pageSize)
        if (slice.isEmpty()) return emptyList()
        val records = runCatching { getItems(slice, fillSizes = true) }.getOrDefault(emptyList())
        val byPkg = records.associateBy { it.packageName.lowercase() }
        val ordered = slice.map { byPkg[it.lowercase()] ?: placeholderRecord(it) }
        AppLog.log("GoogleTopChart: page=" + page + " 条数=" + ordered.size)
        return ordered
    }

    private suspend fun webSearchPackages(
        keyword: String,
        includeGl: Boolean = true,
        limit: Int = PageSize,
    ): List<String> {
        val html = client.get("https://play.google.com/store/search") {
            url.parameters.append("q", keyword)
            url.parameters.append("c", "apps")
            applyRegion(appendGl = includeGl)
        }.bodyAsText()
        val seen = LinkedHashSet<String>()
        Regex("/store/apps/details\\?id=([A-Za-z0-9._]+)").findAll(html).forEach {
            seen.add(it.groupValues[1])
        }
        // 新版网页把应用 id 嵌在 baton 数据里（不再是 details 链接），
        // 只靠上面的正则经常 0 条 → 再扫一遍「包名形态」的字符串
        if (seen.size < 3) {
            val candidate = Regex("""["\\/]([a-zA-Z][a-zA-Z0-9_]*(?:\.[a-zA-Z0-9_]+){2,})["\\/]""")
            candidate.findAll(html).forEach { match ->
                val pkg = match.groupValues[1]
                if (pkg.count { it == '.' } < 2) return@forEach
                if (pkg.length > 60) return@forEach
                val lower = pkg.lowercase()
                val noise = listOf(
                    "googleapis", "gstatic", "googleusercontent", "schema.org", "w3.org",
                    "google.com", "android.com", "android.clients", "play.store",
                )
                if (noise.any { lower.contains(it) }) return@forEach
                if (!lower.startsWith("com.") && !lower.startsWith("org.") &&
                    !lower.startsWith("net.") && !lower.startsWith("io.") &&
                    !lower.startsWith("cn.") && !lower.startsWith("me.") &&
                    !lower.startsWith("app.") && !lower.startsWith("dev.")
                ) return@forEach
                seen.add(pkg)
            }
        }
        com.app.market.domain.diagnostic.AppLog.log(
            "GoogleWebSearch: q=$keyword html=${html.length} pkgs=${seen.size}",
        )
        return seen.take(limit)
    }

    /**
     * 详情（简介/更新日志/评分等）。三级取法，任一级成功即返回：
     * ① 登录通道 `fdfe/details`（文本最全）；
     * ② 匿名 `getItems`（搜索/更新用的同一条通道，标题/图标/版本/大小/简介/截图都有）；
     * ③ Play 网页详情页补简介与大小。
     * 之前只走 ①，一旦 Google 把 `android.clients.google.com` 的 token 打成 401，
     * 详情页就彻底打不开（搜索和更新却正常，因为走的是 ②）。
     */
    /** 本机指纹不可用：切回预置指纹并重置身份，让下一次请求用新 gsfId 重新鉴权。 */
    private fun switchToPresetDeviceProps(reason: String) {
        GoogleDevicePropsPresetFallback = true
        resetSession()
        com.app.market.domain.diagnostic.AppLog.log(
            "GoogleDeviceProps: 本机指纹不可用，已回退预置指纹（$reason）",
        )
    }

    suspend fun details(packageName: String): GoogleAppRecord {
        if (GoogleDeviceSourceFromSystem && !GoogleDevicePropsPresetFallback) {
            // 先探一次：本机指纹如果连详情都拿不到，切回预置指纹后继续走正常流程（不递归）
            val probed = runCatching { getItems(listOf(packageName)).firstOrNull() }.getOrNull()
            if (probed == null) switchToPresetDeviceProps("details $packageName")
        }
        val authed = runCatching { authedDetails(packageName) }
            .onFailure {
                com.app.market.domain.diagnostic.AppLog.log(
                    "GoogleDetails authed fail: ${it.message?.take(120)}",
                )
            }
            .getOrNull()
        if (authed != null) return authed
        // 兜底：匿名批量接口（不需要登录通道 token 的刷新）
        val item = runCatching { getItems(listOf(packageName)).firstOrNull() }
            .onFailure {
                com.app.market.domain.diagnostic.AppLog.log(
                    "GoogleDetails items fail: ${it.message?.take(120)}",
                )
            }
            .getOrNull() ?: throw MarketException("Google Play 未收录该应用")
        val web = runCatching { webDetails(packageName) }.getOrDefault(WebDetails())
        return item.copy(
            title = item.title.ifBlank { packageName },
            description = item.description.ifBlank { web.description },
            recentChanges = item.recentChanges.ifBlank { web.recentChanges },
            fileSize = if (item.fileSize > 0L) item.fileSize else web.size,
        )
    }

    /** 登录通道详情（`/fdfe/details`）；被风控返回网页时抛异常，交给 [details] 兜底。 */
    private suspend fun authedDetails(packageName: String): GoogleAppRecord {
        suspend fun fetch(s: GooglePlaySession) = client.get("$AuthedBase/fdfe/details") {
            dfeHeaders(s).forEach { (k, v) -> header(k, v) }
            url.parameters.append("doc", packageName)
            if (regionCode.isNotEmpty()) url.parameters.append("gl", regionCode.uppercase())
        }
        var response = fetch(session())
        // 401 = token 被风控/过期：换新 token 再试一次；刷新本身失败也不要让它顶掉原响应
        if (response.status.value == 401) {
            response = runCatching { fetch(session(forceRefresh = true)) }.getOrElse { response }
        }
        if (!response.status.isSuccess()) {
            throw MarketException("Google Play 详情失败（HTTP ${response.status.value}）")
        }
        val bytes = response.readBytes()
        val head = bytes.decodeToString(0, minOf(bytes.size, 24)).trim().lowercase()
        if (head.startsWith("<")) {
            throw MarketException("Google Play 详情被拦截（返回网页）")
        }
        val docs = ArrayList<GoogleAppRecord>()
        collectDocs(decodeBody(bytes), docs)
        val doc = docs.firstOrNull() ?: throw MarketException("Google Play 未收录该应用")
        // 图标/截图由 getItems 补齐（失败不阻塞详情文本）
        val item = runCatching { getItems(listOf(doc.packageName)) }
            .getOrDefault(emptyList())
            .firstOrNull()
        return mergeItemData(doc, item)
    }

    /** Play 网页详情页补的文本/大小（fdfe 全挂时才有值）。 */
    private data class WebDetails(
        val description: String = "",
        val recentChanges: String = "",
        val size: Long = 0L,
    )

    /** Play 网页详情页：只取简介与大小，取不到就是空（不抛异常）。 */
    private suspend fun webDetails(packageName: String): WebDetails = runCatching {
        val html = client.get("https://play.google.com/store/apps/details") {
            url.parameters.append("id", packageName)
            applyRegion()
            header("User-Agent", WebUserAgent)
        }.bodyAsText()
        val desc = Regex("data-g-id=\"description\"[^>]*>(.*?)</div>", RegexOption.DOT_MATCHES_ALL)
            .find(html)?.groupValues?.getOrNull(1)
            ?.let(::stripHtml).orEmpty()
        WebDetails(description = desc, size = parseWebSize(html))
    }.getOrDefault(WebDetails())

    /** 去标签/反转义，给网页兜底文本用。 */
    private fun stripHtml(raw: String): String = raw
        .replace(Regex("<br\\s*/?>"), "\n")
        .replace(Regex("<[^>]+>"), "")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", 34.toChar().toString())
        .replace("&#39;", "'")
        .replace("&nbsp;", " ")
        .trim()

    /** Play 网页详情页兜底取 APK 大小（fdfe 响应里 size 常缺失）。 */
    private suspend fun webAppSize(packageName: String): Long = runCatching {
        val html = client.get("https://play.google.com/store/apps/details") {
            url.parameters.append("id", packageName)
            applyRegion()
            header("User-Agent", WebUserAgent)
        }.bodyAsText()
        parseWebSize(html)
    }.getOrDefault(0L)

    /** 从网页 HTML 取大小：优先页面文本节点里的「12 MB」，否则退到任意处第一处匹配。 */
    private fun parseWebSize(html: String): Long {
        val textNode = Regex(">([0-9.]+) (GB|MB|KB)<").find(html)
        val match = textNode ?: Regex("([0-9.]+) (GB|MB|KB)").find(html) ?: return 0L
        val value = match.groupValues[1].toDoubleOrNull() ?: return 0L
        val unit = when (match.groupValues[2]) {
            "GB" -> 1024L * 1024 * 1024
            "MB" -> 1024L * 1024
            else -> 1024L
        }
        return (value * unit).toLong()
    }

    /** `/fdfe/delivery`：解析下载直链（base APK；响应另含 split 分发，见 [GoogleDelivery.splits]）。 */
    suspend fun delivery(packageName: String, versionCode: Long): GoogleDelivery {
        val s = session()
        val response = client.get("$AnonymousBase/fdfe/delivery") {
            anonHeaders(s).forEach { (k, v) -> header(k, v) }
            url.parameters.append("doc", packageName)
            url.parameters.append("vc", versionCode.toString())
            url.parameters.append("ot", "1")
        }
        if (!response.status.isSuccess()) {
            throw MarketException("Google Play 下载解析失败（HTTP ${response.status.value}）")
        }
        val root = decodeBody(response.readBytes())
        // 正常信封 payload→delivery_response=21；退化信封下退而扫描 21 节点
        val deliveryResponse = root.msg(1)?.children?.msg(21)?.children
            ?: root.flatMap { it.children }.firstOrNull { it.tag == 21 }?.children
            ?: emptyList()
        val status = deliveryResponse.long(1).toInt()
        if (status != 1) {
            throw MarketException("Google Play 未提供下载（status=$status）")
        }
        val appDelivery = deliveryResponse.msg(2)?.children ?: emptyList()
        val url = appDelivery.str(3)
        if (url.isBlank()) throw MarketException("Google Play 未提供 ${packageName} 的下载地址")
        val cookies = appDelivery.msgs(5).mapNotNull { cookie ->
            val name = cookie.children.str(1)
            val value = cookie.children.str(2)
            if (name.isBlank()) null else name to value
        }
        val splits = appDelivery.msgs(15).mapNotNull { split ->
            val name = split.children.str(1)
            val splitUrl = split.children.str(5)
            if (name.isBlank() || splitUrl.isBlank()) null else GoogleSplit(name, splitUrl, split.children.long(2))
        }
        return GoogleDelivery(
            url = url,
            size = appDelivery.long(1),
            sha1 = appDelivery.str(2),
            sha256 = appDelivery.str(19),
            cookies = cookies,
            splits = splits,
        )
    }

    // ---------------- 解析 ----------------

    /**
     * 响应解码：极少数路径上响应会带 gzip 而客户端未透明解压，
     * 按魔数识别后先行解包，其余情况原样解析。
     */
    private fun decodeBody(bytes: ByteArray): List<Pb> {
        val raw = if (bytes.size > 2 &&
            (bytes[0].toInt() and 0xFF) == 0x1F && (bytes[1].toInt() and 0xFF) == 0x8B
        ) {
            gunzip(bytes)
        } else {
            bytes
        }
        return Pb.parse(raw)
    }

    private fun headHex(bytes: ByteArray): String =
        bytes.take(8).joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }

    /** 包名形态：字母开头、含点、无空格。 */
    private fun isPkgLike(value: String): Boolean =
        value.length in 3..120 && value.none { it.isWhitespace() } &&
            value.first().isLetter() && '.' in value && !value.startsWith("http")

    /** 任意信封下收集 DocV2 形态节点（1=包名、5=标题；开发者字段部分变体缺失），命中即不再下探（跳过相关推荐子文档）。 */
    private fun collectDocs(nodes: List<Pb>, out: MutableList<GoogleAppRecord>, depth: Int = 0) {
        // 深度保护：Google 响应层级约 8 层，超过 24 层必然是畸形数据，
        // 继续下探只会把线程栈耗尽（表现为 StackOverflowError: stack size xxxKB）。
        if (depth > 24) return
        for (node in nodes) {
            val children = node.children
            if (isPkgLike(children.str(1)) && children.str(5).isNotBlank()) {
                parseDoc(node)?.let { out.add(it) }
                continue
            }
            if (node.tag != 10) collectDocs(children, out, depth + 1)
        }
    }

    /** ItemResponse.item（getItems）：包名在条目级 1.1.1（批量响应里 generic.1 是变长数组，不是包名）；genericMetadata=3 → versionInfo=2。 */
    private fun parseItem(item: Pb): GoogleAppRecord? {
        val children = item.children
        val generic = children.msg(3)?.children ?: emptyList()
        val pkg = children.msg(1)?.children?.msg(1)?.children?.str(1).orEmpty()
            .ifBlank { generic.msg(1)?.children?.str(1).orEmpty() }
            .takeIf(::isPkgLike).orEmpty()
        if (pkg.isBlank()) return null
        val regional = children.msg(2)?.children ?: emptyList()
        // 版本信息的真实位置是 item.2(DocV2) → .3(appMetadata) → .2(versionInfo) → {1: versionCode, 2: versionString}。
        // 实测 item.2.3.2.1=1561310996 / item.2.3.2.2="21.45.82"。
        // 之前读的是 item.3（那是 field-mask 位图，一堆 1..128 的 varint），
        // 导致所有条目的 versionCode 都解析成 0 —— 更新检查永远比不出新版本。
        val meta = regional.msg(3)?.children ?: emptyList()
        val versionInfo = meta.msg(2)?.children
            ?: generic.msg(2)?.children
            ?: emptyList()
        // 更新日志在 appMetadata.9（{1: 文本, 2: 日期}）。实测 .15 是开发者联系方式，不是日志。
        val changeLog = meta.msg(9)?.children?.str(1).orEmpty()
        val description = regional.msg(8)?.children?.str(1).orEmpty()
        val title = regional.msg(2)?.children?.msg(1)?.children?.str(1).orEmpty()
        // 图标=条目内第一个「带尺寸」图片节点（3:{w,h}+6:{1:url} 形态）：
        // 账号头像等装饰图不带尺寸信息，天然被排除；先扫 regional（图标在此），再退全条目
        val dimensioned = ArrayList<String>()
        collectDimensionedImages(regional, dimensioned)
        if (dimensioned.isEmpty()) collectDimensionedImages(children, dimensioned)
        val icon = dimensioned.firstOrNull().orEmpty()
            .ifBlank {
                collectImageUrls(regional).firstOrNull {
                    "ACg8ocJtociE77" !in it && "/a-/ALV" !in it
                }.orEmpty()
            }
        // 截图：generic.10（每项 6.1 为图床 URL，1920x1080 等）
        val screenshots = generic.msgs(10).mapNotNull { shot ->
            shot.children.msg(6)?.children?.str(1)?.takeIf { it.isNotBlank() }
        }
        return GoogleAppRecord(
            packageName = pkg,
            title = title.ifBlank { pkg },
            publisher = generic.msg(3)?.children?.str(1).orEmpty(),
            icon = icon,
            versionCode = versionInfo.long(1),
            versionString = versionInfo.str(2),
            offerType = versionInfo.long(3).toInt().takeIf { it != 0 } ?: 1,
            fileSize = generic.msg(7)?.children?.long(1) ?: generic.long(7),
            description = description,
            subtitle = "",
            recentChanges = changeLog,
            ratingText = "",
            downloadCountText = generic.msg(8)?.children?.str(1).orEmpty(),
            screenshots = screenshots,
        )
    }

    /** DocV2（search/details）：1 包名 / 5 标题 / 6 开发者 / 7 简介 / 27 副标题 / 13→1 应用元数据。图标与截图不在 DocV2 里，由 getItems 补齐。 */
    private fun parseDoc(doc: Pb): GoogleAppRecord? {
        val children = doc.children
        val pkg = children.str(1)
        if (pkg.isBlank()) return null
        val meta = children.msg(13)?.children?.msg(1)?.children ?: emptyList()
        val rating = children.msg(14)?.children?.str(17)?.toDoubleOrNull() ?: 0.0
        return GoogleAppRecord(
            packageName = pkg,
            title = children.str(5).ifBlank { pkg },
            publisher = children.str(6).ifBlank { meta.str(1) },
            icon = "",
            versionCode = meta.long(3),
            versionString = meta.str(4),
            offerType = 1,
            fileSize = meta.long(9),
            description = children.str(7),
            subtitle = children.str(27),
            // 更新日志在 appMetadata.9.1（.9 里还有 .2 = 发布日期）；.15 是开发者联系方式
            recentChanges = meta.msg(9)?.children?.str(1).orEmpty(),
            ratingText = if (rating > 0.0) rating.toString() else "",
            downloadCountText = meta.str(13).ifBlank { meta.str(61) },
            screenshots = emptyList(),
        )
    }

    /** 用 getItems 的结果补齐 DocV2 缺失的图标/截图/更新日志（getItems 是唯一带图的端点）。 */
    private fun mergeItemData(doc: GoogleAppRecord, item: GoogleAppRecord?): GoogleAppRecord {
        if (item == null) return doc
        return doc.copy(
            icon = doc.icon.ifBlank { item.icon },
            screenshots = if (doc.screenshots.isNotEmpty()) doc.screenshots else item.screenshots,
            recentChanges = doc.recentChanges.ifBlank { item.recentChanges },
            fileSize = if (doc.fileSize > 0L) doc.fileSize else item.fileSize,
            downloadCountText = doc.downloadCountText.ifBlank { item.downloadCountText },
        )
    }

    /** 收集图床 URL（play-lh / lh3 等 googleusercontent 域都可能出现）；跳过 field 10（相关推荐子文档，内含其他应用图标）。 */
    private fun collectImageUrls(children: List<Pb>): List<String> {
        val out = ArrayList<String>()
        fun walk(nodes: List<Pb>, depth: Int = 0) {
            if (depth > 24) return
            for (node in nodes) {
                if (node.tag == 10) continue
                val value = node.asString
                if (value.startsWith("https://") && value.contains("googleusercontent.com")) out.add(value)
                walk(node.children, depth + 1)
            }
        }
        walk(children)
        return out.distinct()
    }

    /** 收集「带尺寸」图片节点（3:{w,h} + 6:{1:url}）：应用图标与截图的真形态，头像/徽章等装饰图不带尺寸。 */
    private fun collectDimensionedImages(children: List<Pb>, out: MutableList<String>, depth: Int = 0) {
        if (depth > 24) return
        for (node in children) {
            val inner = node.children
            val dims = inner.msg(3)?.children
            val url = inner.msg(6)?.children?.str(1).orEmpty()
            if (url.isNotBlank() && dims != null && dims.msg(1) != null && dims.msg(2) != null) {
                out.add(url)
            }
            collectDimensionedImages(inner, out, depth + 1)
        }
    }

    private fun randomUuid(): String {
        val bytes = ByteArray(16)
        Random.nextBytes(bytes)
        bytes[6] = (bytes[6].toInt() and 0x0F or 0x40).toByte()
        bytes[8] = (bytes[8].toInt() and 0x3F or 0x80).toByte()
        val hex = bytes.joinToString("") { (it.toInt() and 0xFF).toString(16).padStart(2, '0') }
        return "${hex.substring(0, 8)}-${hex.substring(8, 12)}-${hex.substring(12, 16)}-" +
            "${hex.substring(16, 20)}-${hex.substring(20, 32)}"
    }

    private fun JsonObject.string(key: String): String =
        this[key]?.let { runCatching { it.jsonPrimitive.contentOrNull }.getOrNull() }.orEmpty()
}

internal class GooglePlaySession(
    val authToken: String,
    val gsfId: String,
    val dfeCookie: String,
    val deviceConfigToken: String,
    val checkinConsistencyToken: String,
)

internal data class GoogleSplit(
    val name: String,
    val url: String,
    val size: Long,
)

internal data class GoogleDelivery(
    val url: String,
    val size: Long,
    val sha1: String,
    val sha256: String,
    val cookies: List<Pair<String, String>>,
    val splits: List<GoogleSplit>,
)

internal data class GoogleAppRecord(
    val packageName: String,
    val title: String,
    val publisher: String,
    val icon: String,
    val versionCode: Long,
    val versionString: String,
    val offerType: Int,
    val fileSize: Long,
    val description: String,
    val subtitle: String,
    val recentChanges: String,
    val ratingText: String,
    val downloadCountText: String,
    val screenshots: List<String>,
)

private const val DispenserUrl = "https://auroraoss.com/api/auth"
private const val AnonymousBase = "https://play.googleapis.com"
private const val AuthedBase = "https://android.clients.google.com"
private const val PageSize = 20

/** 首屏期望条数：低于这个数就自动补页（Play 按 cluster 返回，命中精确匹配时首页可能只有 1 条）。 */
private const val MinSearchResults = 8

/** 网页版搜索首屏取多少条：Play 商店一屏就是这个量级，多余的会拖慢详情批量请求。 */
private const val WebPrimaryLimit = 24

/** 首屏最多自动补几页（每页 PageSize 条），防止对 Play 打太多请求被风控。 */
private const val MaxExtraPages = 2

/** 结果条数低于此值时不写搜索缓存，避免「只抓到 1 条」被缓存 5 分钟。 */
private const val MinResultsToCache = 3

/** 单次批量最多用网页兜底补几个大小，避免触发风控。 */
private const val MaxWebSizeLookups = 3

/** 榜单包名缓存有效期（毫秒）：Play 榜单不会分钟级变化。 */
private const val TopChartTtlMs = 600_000L
/** 搜索结果内存缓存有效期（毫秒）。 */
private const val SearchCacheTtlMs = 300_000L

/** 搜索页体积补齐的总时间预算（毫秒）：超了就放弃，先出结果。 */
private const val SizeFillBudgetMs = 2_500L

/** 一次批量里最多给多少条补体积（并发 3，24 条首屏基本一次补齐）。 */
private const val SizeFillMaxLookups = 12

private const val WebUserAgent =
    "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0 Safari/537.36"

/** 登录通道必需的两个常量负载（gplayapi DfeSigner 同值）。 */
private const val EncodedTargets =
    "CAESN/qigQYC2AMBFfUbyA7SM5Ij/CvfBoIDgxHqGP8R3xzIBvoQtBKFDZ4HAY4FrwSVMasHBO0O2Q8akgYRAQECAQO7AQEpKZ0CnwECAwRrAQYBr9PPAoK7sQMBAQMCBAkIDAgBAwEDBAICBAUZEgMEBAMLAQEBBQEBAcYBARYED+cBfS8CHQEKkAEMMxcBIQoUDwYHIjd3DQ4MFk0JWGYZEREYAQOLAYEBFDMIEYMBAgICAgICOxkCD18LGQKEAcgDBIQBAgGLARkYCy8oBTJlBCUocxQn0QUBDkkGxgNZQq0BZSbeAmIDgAEBOgGtAaMCDAOQAZ4BBIEBKUtQUYYBQscDDxPSARA1oAEHAWmnAsMB2wFyywGLAxol+wImlwOOA80CtwN26A0WjwJVbQEJPAH+BRDeAfkHK/ABASEBCSAaHQemAzkaRiu2Ad8BdXeiAwEBGBUBBN4LEIABK4gB2AFLfwECAdoENq0CkQGMBsIBiQEtiwGgA1zyAUQ4uwS8AwhsvgPyAcEDF27vApsBHaICGhl3GSKxAR8MC6cBAgItmQYG9QIeywLvAeYBDArLAh8HASI4ELICDVmVBgsY/gHWARtcAsMBpALiAdsBA7QBpAJmIArpByn0AyAKBwHTARIHAX8D+AMBcRIBBbEDmwUBMacCHAciNp0BAQF0OgQLJDuSAh54kwFSP0eeAQQ4M5EBQgMEmwFXywFo0gFyWwMcapQBBugBPUW2AVgBKmy3AR6PAbMBGQxrUJECvQR+8gFoWDsYgQNwRSczBRXQAgtRswEW0ALMAREYAUEBIG6yATYCRE8OxgER8gMBvQEDRkwLc8MBTwHZAUOnAXiiBakDIbYBNNcCIUmuArIBSakBrgFHKs0EgwV/G3AD0wE6LgECtQJ4xQFwFbUCjQPkBS6vAQqEAUZF3QIM9wEhCoYCQhXsBCyZArQDugIziALWAdIBlQHwBdUErQE6qQaSA4EEIvYBHir9AQVLmgMCApsCKAwHuwgrENsBAjNYswEVmgIt7QJnN4wDEnta+wGfAcUBxgEtEFXQAQWdAUAeBcwBAQM7rAEJATJ0LENrdh73A6UBhAE+qwEeASxLZUMhDREuH0CGARbd7K0GlQo"
private const val Phenotype =
    "H4sIAAAAAAAAAB3OO3KjMAAA0KRNuWXukBkBQkAJ2MhgAZb5u2GCwQZbCH_EJ77QHmgvtDtbv-Z9_H63zXXU0NVPB1odlyGy7751Q3CitlPDvFd8lxhz3tpNmz7P92CFw73zdHU2Ie0Ad2kmR8lxhiErTFLt3RPGfJQHSDy7Clw10bg8kqf2owLokN4SecJTLoSwBnzQSd652_MOf2d1vKBNVedzg4ciPoLz2mQ8efGAgYeLou-l-PXn_7Sna1MfhHuySxt-4esulEDp8Sbq54CPPKjpANW-lkU2IZ0F92LBI-ukCKSptqeq1eXU96LD9nZfhKHdtjSWwJqUm_2r6pMHOxk01saVanmNopjX3YxQafC4iC6T55aRbC8nTI98AF_kItIQAJb5EQxnKTO7TZDWnr01HVPxelb9A2OWX6poidMWl16K54kcu_jhXw-JSBQkVcD_fPsLSZu6joIBAAA"