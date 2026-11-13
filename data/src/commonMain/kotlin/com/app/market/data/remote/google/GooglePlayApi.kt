package com.app.market.data.remote.google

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
import kotlinx.coroutines.sync.Mutex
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
    private val sessionMutex = Mutex()

    private fun g(key: String): String = GoogleDeviceProperties[key].orEmpty()

    /** 分发器签发的会话；token 有效期数小时，缓存 6 小时，401 时强制刷新。加锁避免并发双取。 */
    private suspend fun session(forceRefresh: Boolean = false): GooglePlaySession = sessionMutex.withLock {
        val now = Clock.System.now().epochSeconds
        val current = cachedSession
        if (!forceRefresh && current != null && now - cachedAt < 6 * 3600L) return@withLock current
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
                            return@withLock s
                        }
                    }
                }
            }
        }
        val payload = buildJsonObject {
            GoogleDeviceProperties.forEach { (key, value) -> put(key, value) }
        }.toString()
        val text = client.post(DispenserUrl) {
            header("User-Agent", "com.aurora.store-4.6.2-48")
            contentType(ContentType.Application.Json)
            setBody(payload)
        }.bodyAsText()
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
suspend fun getItems(packages: List<String>): List<GoogleAppRecord> {
        val unique = packages.distinct()
        if (unique.isEmpty()) return emptyList()
        val results = ArrayList<GoogleAppRecord>()
        for (chunk in unique.chunked(20)) {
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
            results += parsed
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
        if (merged.isNotEmpty()) return merged
        // fdfe 不可用（401/空结果/异常）时兜底：Play 网页版搜索提包名，getItems 补详情
        if (page == 0) {
            val pkgs = runCatching { webSearchPackages(keyword) }.getOrDefault(emptyList())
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
    ): List<GoogleAppRecord> {
        val s = session(forceRefresh = forceRefresh)
        val response = client.get("$AuthedBase/fdfe/search") {
            dfeHeaders(s).forEach { (k, v) -> header(k, v) }
            url.parameters.append("c", "3")
            url.parameters.append("ct", "3")
            url.parameters.append("q", keyword)
            url.parameters.append("n", PageSize.toString())
            url.parameters.append("o", offset.toString())
            url.parameters.append("oc", "0")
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
        collectDocs(decodeBody(bytes), docs)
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
    private suspend fun webSearchPackages(keyword: String): List<String> {
        val html = client.get("https://play.google.com/store/search") {
            url.parameters.append("q", keyword)
            url.parameters.append("c", "apps")
            url.parameters.append("hl", "en")
            url.parameters.append("gl", "US")
        }.bodyAsText()
        val seen = LinkedHashSet<String>()
        Regex("/store/apps/details\\?id=([A-Za-z0-9._]+)").findAll(html).forEach {
            seen.add(it.groupValues[1])
        }
        return seen.take(PageSize)
    }

    /** `/fdfe/details`：详情（简介/更新日志/评分等）。 */
    suspend fun details(packageName: String): GoogleAppRecord {
        val s = session()
        val response = client.get("$AuthedBase/fdfe/details") {
            dfeHeaders(s).forEach { (k, v) -> header(k, v) }
            url.parameters.append("doc", packageName)
        }
        if (!response.status.isSuccess()) {
            throw MarketException("Google Play 详情失败（HTTP ${response.status.value}）")
        }
        val bytes = response.readBytes()
        val docs = ArrayList<GoogleAppRecord>()
        collectDocs(decodeBody(bytes), docs)
        val doc = docs.firstOrNull() ?: throw MarketException("Google Play 未收录该应用")
        // 图标/截图由 getItems 补齐（失败不阻塞详情文本）
        val item = runCatching { getItems(listOf(doc.packageName)) }
            .getOrDefault(emptyList())
            .firstOrNull()
        return mergeItemData(doc, item)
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
    private fun collectDocs(nodes: List<Pb>, out: MutableList<GoogleAppRecord>) {
        for (node in nodes) {
            val children = node.children
            if (isPkgLike(children.str(1)) && children.str(5).isNotBlank()) {
                parseDoc(node)?.let { out.add(it) }
                continue
            }
            if (node.tag != 10) collectDocs(children, out)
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
        fun walk(nodes: List<Pb>) {
            for (node in nodes) {
                if (node.tag == 10) continue
                val value = node.asString
                if (value.startsWith("https://") && value.contains("googleusercontent.com")) out.add(value)
                walk(node.children)
            }
        }
        walk(children)
        return out.distinct()
    }

    /** 收集「带尺寸」图片节点（3:{w,h} + 6:{1:url}）：应用图标与截图的真形态，头像/徽章等装饰图不带尺寸。 */
    private fun collectDimensionedImages(children: List<Pb>, out: MutableList<String>) {
        for (node in children) {
            val inner = node.children
            val dims = inner.msg(3)?.children
            val url = inner.msg(6)?.children?.str(1).orEmpty()
            if (url.isNotBlank() && dims != null && dims.msg(1) != null && dims.msg(2) != null) {
                out.add(url)
            }
            collectDimensionedImages(inner, out)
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

/** 登录通道必需的两个常量负载（gplayapi DfeSigner 同值）。 */
private const val EncodedTargets =
    "CAESN/qigQYC2AMBFfUbyA7SM5Ij/CvfBoIDgxHqGP8R3xzIBvoQtBKFDZ4HAY4FrwSVMasHBO0O2Q8akgYRAQECAQO7AQEpKZ0CnwECAwRrAQYBr9PPAoK7sQMBAQMCBAkIDAgBAwEDBAICBAUZEgMEBAMLAQEBBQEBAcYBARYED+cBfS8CHQEKkAEMMxcBIQoUDwYHIjd3DQ4MFk0JWGYZEREYAQOLAYEBFDMIEYMBAgICAgICOxkCD18LGQKEAcgDBIQBAgGLARkYCy8oBTJlBCUocxQn0QUBDkkGxgNZQq0BZSbeAmIDgAEBOgGtAaMCDAOQAZ4BBIEBKUtQUYYBQscDDxPSARA1oAEHAWmnAsMB2wFyywGLAxol+wImlwOOA80CtwN26A0WjwJVbQEJPAH+BRDeAfkHK/ABASEBCSAaHQemAzkaRiu2Ad8BdXeiAwEBGBUBBN4LEIABK4gB2AFLfwECAdoENq0CkQGMBsIBiQEtiwGgA1zyAUQ4uwS8AwhsvgPyAcEDF27vApsBHaICGhl3GSKxAR8MC6cBAgItmQYG9QIeywLvAeYBDArLAh8HASI4ELICDVmVBgsY/gHWARtcAsMBpALiAdsBA7QBpAJmIArpByn0AyAKBwHTARIHAX8D+AMBcRIBBbEDmwUBMacCHAciNp0BAQF0OgQLJDuSAh54kwFSP0eeAQQ4M5EBQgMEmwFXywFo0gFyWwMcapQBBugBPUW2AVgBKmy3AR6PAbMBGQxrUJECvQR+8gFoWDsYgQNwRSczBRXQAgtRswEW0ALMAREYAUEBIG6yATYCRE8OxgER8gMBvQEDRkwLc8MBTwHZAUOnAXiiBakDIbYBNNcCIUmuArIBSakBrgFHKs0EgwV/G3AD0wE6LgECtQJ4xQFwFbUCjQPkBS6vAQqEAUZF3QIM9wEhCoYCQhXsBCyZArQDugIziALWAdIBlQHwBdUErQE6qQaSA4EEIvYBHir9AQVLmgMCApsCKAwHuwgrENsBAjNYswEVmgIt7QJnN4wDEnta+wGfAcUBxgEtEFXQAQWdAUAeBcwBAQM7rAEJATJ0LENrdh73A6UBhAE+qwEeASxLZUMhDREuH0CGARbd7K0GlQo"
private const val Phenotype =
    "H4sIAAAAAAAAAB3OO3KjMAAA0KRNuWXukBkBQkAJ2MhgAZb5u2GCwQZbCH_EJ77QHmgvtDtbv-Z9_H63zXXU0NVPB1odlyGy7751Q3CitlPDvFd8lxhz3tpNmz7P92CFw73zdHU2Ie0Ad2kmR8lxhiErTFLt3RPGfJQHSDy7Clw10bg8kqf2owLokN4SecJTLoSwBnzQSd652_MOf2d1vKBNVedzg4ciPoLz2mQ8efGAgYeLou-l-PXn_7Sna1MfhHuySxt-4esulEDp8Sbq54CPPKjpANW-lkU2IZ0F92LBI-ukCKSptqeq1eXU96LD9nZfhKHdtjSWwJqUm_2r6pMHOxk01saVanmNopjX3YxQafC4iC6T55aRbC8nTI98AF_kItIQAJb5EQxnKTO7TZDWnr01HVPxelb9A2OWX6poidMWl16K54kcu_jhXw-JSBQkVcD_fPsLSZu6joIBAAA"