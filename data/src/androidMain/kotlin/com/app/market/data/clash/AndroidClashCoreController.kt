package com.app.market.data.clash

import android.content.Context
import com.app.market.data.platform.debugLog
import com.app.market.domain.exception.MarketException
import com.app.market.domain.repository.ClashCoreController
import com.app.market.domain.repository.ClashState
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.put
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.content.TextContent
import io.ktor.http.isSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap

/**
 * 内置 Clash（mihomo）内核。
 *
 * 内核以 `libmihomo.so` 形式随 APK 打进 jniLibs，安装后由系统释放到
 * `nativeLibraryDir`（只有该目录下的文件允许执行）。这里：
 *  1. 拉订阅 → 校验是 Clash YAML（含 `proxies:`）→ 强制注入
 *     mixed-port / mode=global / external-controller 后落盘 config.yaml
 *  2. 起 `libmihomo.so -d <工作目录> -f config.yaml` 子进程
 *  3. 轮询本地端口直到可用（就绪判定），失败则回滚并把内核输出回显
 *  4. 用 external-controller API 读取节点列表 / 切换 GLOBAL 节点（无需重启）
 *
 * 之所以用 `mode: global`：App 侧的「按来源走代理」已经决定了哪些请求发到本
 * 端口，进了内核就不需要再做规则分流；相反全局模式让 GLOBAL 这一组的选择器
 * 直接生效，节点切换一条 PUT 就能即时改。
 */
internal class AndroidClashCoreController(
    private val context: Context,
    private val clientProvider: () -> HttpClient,
) : ClashCoreController {

    private val _state = MutableStateFlow(ClashState.STOPPED)
    override val state: StateFlow<ClashState> = _state.asStateFlow()

    private val _mixedPort = MutableStateFlow(0)
    override val mixedPort: StateFlow<Int> = _mixedPort.asStateFlow()

    private val _lastError = MutableStateFlow("")
    override val lastError: StateFlow<String> = _lastError.asStateFlow()

    private val _nodes = MutableStateFlow<List<String>>(emptyList())
    override val nodes: StateFlow<List<String>> = _nodes.asStateFlow()

    private val _selectedNode = MutableStateFlow("")
    override val selectedNode: StateFlow<String> = _selectedNode.asStateFlow()

    private val _delays = MutableStateFlow<Map<String, Int>>(emptyMap())
    override val delays: StateFlow<Map<String, Int>> = _delays.asStateFlow()

    private val _testing = MutableStateFlow(false)
    override val testing: StateFlow<Boolean> = _testing.asStateFlow()
    private val _timeouts = MutableStateFlow<Set<String>>(emptySet())
    override val timeouts: StateFlow<Set<String>> = _timeouts.asStateFlow()

    private val controllerScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    override fun startDelayTest() { controllerScope.launch { testDelays() } }

    private var process: Process? = null

    private val workDir: File get() = File(context.filesDir, "clash").apply { mkdirs() }
    private val configFile: File get() = File(workDir, "config.yaml")
    private val apiBase: String get() = "http://127.0.0.1:$ControllerPort"

    override suspend fun start(subscriptionUrl: String) = withContext(Dispatchers.IO) {
        val url = subscriptionUrl.trim()
        if (url.isEmpty()) throw MarketException("订阅地址为空")
        _state.value = ClashState.STARTING
        _lastError.value = ""
        runCatching {
            stopInternal()
            _nodes.value = emptyList()

            val raw = fetchSubscription(url)
            // 端口留空（0）时随机挑一个可用端口：固定 7890 在多开/其它客户端占用时起不来
            val port = resolvePort()
            if (port == ControllerPort) throw MarketException("混合端口不能与控制端口相同")
            if (!isPortFree(port)) throw MarketException("混合端口 $port 已被占用")
            if (!isPortFree(ControllerPort)) throw MarketException("内核控制端口 $ControllerPort 已被占用")
            _mixedPort.value = port
            val config = buildConfig(raw, port)
            configFile.writeText(config)

            val binary = resolveBinary() ?: throw MarketException("内核未安装，请先在右上角下载内核")

            val proc = ProcessBuilder(
                binary.absolutePath,
                "-d", workDir.absolutePath,
                "-f", configFile.absolutePath,
            )
                .redirectErrorStream(true)
                .start()
            process = proc

            // 必须持续消费内核输出：管道写满会把子进程卡死；顺便留存日志用于失败回显
            val outputBuffer = StringBuilder()
            Thread {
                runCatching {
                    proc.inputStream.bufferedReader().forEachLine { line ->
                        synchronized(outputBuffer) {
                            if (outputBuffer.length < 8_000) outputBuffer.appendLine(line)
                        }
                    }
                }
            }.apply { isDaemon = true }.start()

            // 等端口就绪：最多 12 秒
            val deadline = System.currentTimeMillis() + 12_000
            var ready = false
            while (System.currentTimeMillis() < deadline) {
                if (!proc.isAlive) break
                if (portOpen(_mixedPort.value)) { ready = true; break }
                kotlinx.coroutines.delay(100)
            }
            if (!ready) {
                val output = synchronized(outputBuffer) { outputBuffer.toString() }
                stopInternal()
                throw MarketException(briefReason(output).ifBlank { "内核启动失败" })
            }
            debugLog("ClashCore") { "mihomo mixed port ready: ${_mixedPort.value}" }
            while (System.currentTimeMillis() < deadline && proc.isAlive) {
                refreshNodes()
                if (_nodes.value.isNotEmpty()) break
                kotlinx.coroutines.delay(100)
            }
            // global 模式下 GLOBAL 默认是 DIRECT，必须显式选一个节点，否则等于没开代理
            val target = _selectedNode.value.takeIf { it.isNotBlank() && it in _nodes.value && it !in BuiltinNames }
                ?: _nodes.value.firstOrNull()
                ?: throw MarketException("内核未返回可用节点")
            selectNode(target)
            _state.value = ClashState.RUNNING
        }.onFailure { error ->
            stopInternal()
            _state.value = ClashState.FAILED
            _lastError.value = error.message ?: error.toString()
            _nodes.value = emptyList()
            debugLog("ClashCore") { "start failed: $error" }
            throw if (error is MarketException) error else MarketException(error.message ?: "内核启动失败")
        }
        Unit
    }

    override suspend fun stop() = withContext(Dispatchers.IO) {
        stopInternal()
        _state.value = ClashState.STOPPED
        _nodes.value = emptyList()
        _selectedNode.value = ""
    }

    override suspend fun setMixedPort(port: Int) {
        // 0 = 未指定，启动时随机分配
        if (port == 0 || port in 1024..65535) _mixedPort.value = port
    }

    /** 已指定端口就沿用；留空（0）则随机找一个当前空闲的端口。 */
    private fun resolvePort(): Int {
        val configured = _mixedPort.value
        if (configured in 1024..65535) return configured
        repeat(20) {
            val candidate = (20_000..60_000).random()
            if (isPortFree(candidate)) return candidate
        }
        return DefaultMixedPort
    }

    private fun isPortFree(port: Int): Boolean =
        runCatching { java.net.ServerSocket(port).use { true } }.getOrDefault(false)

    /** 内核二进制：本安装包自带的 nativeLibraryDir（Android 只允许执行这里）。 */
    private fun resolveBinary(): File? =
        File(context.applicationInfo.nativeLibraryDir, CoreLibName).takeIf { it.exists() }

    override suspend fun refreshNodes() = withContext(Dispatchers.IO) {
        val body = runCatching {
            val response = clientProvider().get("$apiBase/proxies")
            if (!response.status.isSuccess()) return@runCatching null
            response.bodyAsText()
        }.getOrNull() ?: return@withContext

        val global = runCatching {
            Json.parseToJsonElement(body).jsonObject["proxies"]?.jsonObject?.get("GLOBAL")?.jsonObject
        }.getOrNull() ?: return@withContext

        val all = runCatching {
            global["all"]?.jsonArray?.mapNotNull { it.jsonPrimitive.contentOrNull }.orEmpty()
        }.getOrDefault(emptyList())
            // DIRECT / REJECT 之类的内置项不给用户选
            .filterNot { it in BuiltinNames }
        val now = runCatching { global["now"]?.jsonPrimitive?.contentOrNull.orEmpty() }.getOrDefault("")

        _nodes.value = all
        if (now.isNotBlank() && now !in BuiltinNames) _selectedNode.value = now
    }

    override suspend fun selectNode(name: String) = withContext(Dispatchers.IO) {
        if (name.isBlank()) return@withContext
        val payload = buildJsonObject { put("name", name) }.toString()
        val response = clientProvider().put("$apiBase/proxies/GLOBAL") {
            setBody(TextContent(payload, ContentType.Application.Json))
        }
        if (!response.status.isSuccess()) {
            throw MarketException("切换节点失败（HTTP ${response.status.value}）")
        }
        _selectedNode.value = name
        debugLog("ClashCore") { "select node -> $name" }
    }

    override suspend fun testDelays() = withContext(Dispatchers.IO) {
        val targets = _nodes.value
        if (targets.isEmpty()) return@withContext
        if (_testing.value) return@withContext
        _testing.value = true
        _delays.value = emptyMap()
        _timeouts.value = emptySet()
        try {
            val collected = ConcurrentHashMap<String, Int>()
            val failed = ConcurrentHashMap.newKeySet<String>()
            val limit = Semaphore(TestConcurrency)
            coroutineScope {
                targets.map { name ->
                    async {
                        limit.withPermit {
                            val ms = probeDelay(name)
                            if (ms != null) {
                                collected[name] = ms
                                _delays.value = collected.toMap()
                            } else {
                                failed.add(name)
                                _timeouts.value = failed.toSet()
                            }
                        }
                    }
                }.awaitAll()
            }
            _delays.value = collected.toMap()
            _timeouts.value = failed.toSet()
            debugLog("ClashCore") { "delay test done: ${collected.size}/${targets.size} 可用" }
        } finally {
            _testing.value = false
        }
    }

    /** 让内核代为测试某个节点的延迟；不可用返回 null。 */
    private suspend fun probeDelay(name: String): Int? {
        val encoded = runCatching { java.net.URLEncoder.encode(name, "UTF-8").replace("+", "%20") }.getOrNull() ?: return null
        val url = "$apiBase/proxies/$encoded/delay?timeout=$DelayTimeoutMs&url=$DelayTestUrl"
        val body = withTimeoutOrNull(DelayTimeoutMs.toLong() + 2_000) {
            runCatching {
                val response = clientProvider().get(url)
                if (!response.status.isSuccess()) return@runCatching null
                response.bodyAsText()
            }.getOrNull()
        } ?: return null
        return runCatching {
            Json.parseToJsonElement(body).jsonObject["delay"]?.jsonPrimitive?.intOrNull
        }.getOrNull()
    }

    private fun stopInternal() {
        runCatching { process?.destroy() }
        runCatching { process?.waitFor() }
        process = null
    }

    private fun portOpen(port: Int): Boolean = runCatching {
        Socket().use { it.connect(InetSocketAddress("127.0.0.1", port), 400) }
        true
    }.getOrDefault(false)

    private suspend fun fetchSubscription(url: String): String {
        val response = clientProvider().get(url) { }
        if (!response.status.isSuccess()) {
            throw MarketException("订阅拉取失败（HTTP ${response.status.value}）")
        }
        return resolveClashConfig(response.bodyAsText())
    }

    /**
     * 订阅内容有几种形态，按顺序尝试：
     *  1. 直接就是 Clash YAML（含 `proxies:`）
     *  2. base64 包了一层的 Clash YAML
     *  3. base64 或明文的 v2ray 节点链接列表（`anytls://` `vless://` …）→ 中转成 Clash 配置
     */
    private fun resolveClashConfig(text: String): String {
        val variants = buildList {
            add(text)
            decodeBase64Variants(text).forEach { add(it) }
        }
        for (variant in variants) if (variant.contains("proxies:")) return variant
        for (variant in variants) linksToConfig(variant)?.let { return it }
        throw MarketException("订阅里没有识别到 Clash 配置或节点链接")
    }

    /** 原文若是 base64，返回解码后的候选（Default / UrlSafe 各试一次，自动补 padding）。 */
    private fun decodeBase64Variants(text: String): List<String> {
        val compact = text.filterNot { it.isWhitespace() }
        if (compact.isEmpty() || !compact.matches(Regex("[A-Za-z0-9+/=_-]+"))) return emptyList()
        val padded = compact.padEnd((compact.length + 3) / 4 * 4, '=')
        val decoders = listOf(kotlin.io.encoding.Base64.Default, kotlin.io.encoding.Base64.UrlSafe)
        return decoders.mapNotNull { decoder ->
            runCatching { decoder.decode(padded).decodeToString() }
                .getOrNull()
                ?.takeIf { it != text }
        }
    }

    /** 把 v2ray 链接列表转成一份最小 Clash 配置；不是链接列表就返回 null。 */
    private fun linksToConfig(text: String): String? {
        val entries = ArrayList<String>()
        val usedNames = HashSet<String>()
        for (line in text.lineSequence()) {
            val link = line.trim()
            if (!link.contains("://") || link.startsWith("#")) continue
            linkToClashProxy(link, usedNames)?.let { entries.add(it) }
        }
        if (entries.isEmpty()) return null
        return buildString {
            appendLine("mixed-port: $DefaultMixedPort")
            appendLine("allow-lan: false")
            appendLine("mode: global")
            appendLine("log-level: warning")
            appendLine("external-controller: 127.0.0.1:$ControllerPort")
            appendLine("proxies:")
            entries.forEach { appendLine(it) }
        }
    }

    /**
     * 单个节点链接 → Clash `proxies` 列表里的一项。
     * 目前覆盖任何订阅最常见的三种：anytls / vless（含 reality、ws）/ trojan。
     */
    private fun linkToClashProxy(link: String, usedNames: MutableSet<String>): String? {
        val scheme = link.substringBefore("://", "").lowercase()
        if (scheme !in SupportedSchemes) return null

        val body = link.substringAfter("://")
        val fragment = if (body.contains('#')) body.substringAfterLast('#') else ""
        val beforeFragment = if (body.contains('#')) body.substringBeforeLast('#') else body
        val queryRaw = if (beforeFragment.contains('?')) beforeFragment.substringAfter('?') else ""
        val main = if (beforeFragment.contains('?')) beforeFragment.substringBefore('?') else beforeFragment
        val userInfo = if (main.contains('@')) main.substringBeforeLast('@') else ""
        val hostPort = if (main.contains('@')) main.substringAfterLast('@') else main
        val host = hostPort.substringBeforeLast(':', hostPort).trim().removeSurrounding("[", "]")
        val port = hostPort.substringAfterLast(':', "").toIntOrNull() ?: return null
        if (host.isBlank()) return null

        val query = parseQuery(queryRaw)
        val rawName = urlDecode(fragment).trim()
        // 机场常把「剩余流量」「到期时间」这类广告当成节点塞进列表，直接丢掉
        if (InfoNameKeywords.any { rawName.contains(it) }) return null
        val display = rawName.ifBlank { "$host:$port" }
        val name = uniqueName(display, usedNames)

        val common = buildString {
            append("name: ${yamlString(name)}, server: ${yamlString(host)}, port: $port")
        }
        return when (scheme) {
            "anytls" -> {
                if (userInfo.isBlank()) return null
                "- {$common, type: anytls, password: ${yamlString(userInfo)}" +
                    query.opt("sni")?.let { ", sni: ${yamlString(it)}" }.orEmpty() +
                    commonTail(query) + "}"
            }
            "trojan" -> {
                if (userInfo.isBlank()) return null
                "- {$common, type: trojan, password: ${yamlString(userInfo)}" +
                    query.opt("sni")?.let { ", sni: ${yamlString(it)}" }.orEmpty() +
                    query.opt("type")?.let { if (it != "tcp") ", network: ${yamlString(it)}" else "" }.orEmpty() +
                    commonTail(query) + "}"
            }
            "vless" -> {
                if (userInfo.isBlank()) return null
                val security = query["security"].orEmpty()
                val network = query["type"].orEmpty().ifBlank { "tcp" }
                buildString {
                    append("- {$common, type: vless, uuid: ${yamlString(userInfo)}")
                    append(", network: ${yamlString(network)}")
                    if (security == "tls" || security == "reality") {
                        append(", tls: true")
                        (query.opt("servername") ?: query.opt("sni"))
                            ?.let { append(", servername: ${yamlString(it)}") }
                    }
                    query.opt("flow")?.let { if (it.isNotBlank()) append(", flow: ${yamlString(it)}") }
                    query.opt("fp")?.let { append(", client-fingerprint: ${yamlString(it)}") }
                    if (security == "reality") {
                        val pbk = query.opt("pbk")
                        val sid = query.opt("sid")
                        if (pbk != null) {
                            append(", reality-opts: {public-key: ${yamlString(pbk)}")
                            if (sid != null) append(", short-id: ${yamlString(sid)}")
                            query.opt("spx")?.let { append(", spider-x: ${yamlString(it)}") }
                            append("}")
                        }
                    }
                    if (network == "ws") {
                        val path = query.opt("path") ?: "/"
                        append(", ws-opts: {path: ${yamlString(path)}")
                        query.opt("host")?.let { append(", headers: {Host: ${yamlString(it)}}") }
                        append("}")
                    }
                    append(", udp: true}")
                }
            }
            else -> null
        }
    }

    /** sni / insecure / alpn 这类通用尾巴。 */
    private fun commonTail(query: Map<String, String>): String = buildString {
        if (query["insecure"] == "1" || query["allowinsecure"] == "1" || query["skip-cert-verify"] == "1") {
            append(", skip-cert-verify: true")
        }
        query.opt("alpn")?.let { append(", alpn: [${it.split(',').joinToString(", ") { v -> yamlString(v.trim()) }}]") }
        append(", client-fingerprint: chrome")
        append(", udp: true")
    }

    private fun parseQuery(raw: String): Map<String, String> =
        raw.split('&')
            .mapNotNull { part ->
                val key = part.substringBefore('=', "").trim().lowercase()
                if (key.isBlank()) null else key to urlDecode(part.substringAfter('=', ""))
            }
            .toMap()

    private fun Map<String, String>.opt(key: String): String? = this[key]?.takeIf { it.isNotBlank() }

    private fun urlDecode(value: String): String = runCatching {
        // URLDecoder 会把 '+' 当空格，先转义掉避免破坏内容
        java.net.URLDecoder.decode(value.replace("+", "%2B"), "UTF-8")
    }.getOrDefault(value)

    private fun yamlString(value: String): String =
        "\"" + value.replace("\\", "\\\\").replace("\"", "\\\"") + "\""

    private fun uniqueName(base: String, used: MutableSet<String>): String {
        if (used.add(base)) return base
        var index = 2
        while (!used.add("$base #$index")) index++
        return "$base #$index"
    }

    /**
     * 用订阅原文当配置，但强制覆写几个键：
     *  - `mixed-port`：App 靠它把流量指过来
     *  - `mode: global`：让 GLOBAL 选择器接管，节点切换即时生效
     *  - `external-controller`：本地 API，供节点列表/切换使用
     * 同时清掉订阅里可能自带的其它入口端口，避免端口冲突。
     */
    private fun buildConfig(raw: String, mixedPort: Int): String {
        var config = raw.replace(Regex("(?m)^(port|socks-port|redir-port|tproxy-port):.*\\r?\\n"), "")
        config = setKey(config, "mixed-port", mixedPort.toString())
        config = setKey(config, "mode", "global")
        config = setKey(config, "allow-lan", "false")
        config = setKey(config, "log-level", "warning")
        config = setKey(config, "external-controller", "127.0.0.1:$ControllerPort")
        return ensureAutoGroup(config)
    }

    /**
     * 注入一个 url-test 自动选节点组（[AutoGroupName]）。
     *
     * mihomo 的 GLOBAL 选择器只能选「具体节点」或「已有的组」，想提供「自动」这一项，
     * 就必须在配置里声明一个组。用 `include-all` 自动纳入全部节点，不必逐个列举。
     * 原配置已有 proxy-groups 时把组追加进那个块，不覆盖 —— 避免打断 rules 里已有的组引用。
     */
    private fun ensureAutoGroup(config: String): String {
        if (config.contains("- name: $AutoGroupName")) return config
        val group = listOf(
            "  - name: $AutoGroupName",
            "    type: url-test",
            "    include-all: true",
            "    url: $AutoGroupTestUrl",
            "    interval: 300",
            "    tolerance: 50",
        )
        val lines = config.lines()
        val header = lines.indexOfFirst { it.trimStart().startsWith("proxy-groups:") }
        return if (header >= 0) {
            (lines.take(header + 1) + group + lines.drop(header + 1)).joinToString("\n")
        } else {
            config.trimEnd('\n') + "\nproxy-groups:\n" + group.joinToString("\n") + "\n"
        }
    }

    /** 有该键就替换整行，没有就插到文件开头。 */
    private fun setKey(config: String, key: String, value: String): String {
        val pattern = Regex("(?m)^${Regex.escape(key)}:.*$")
        val line = "$key: $value"
        return if (pattern.containsMatchIn(config)) config.replace(pattern, line) else "$line\n$config"
    }

    /** 把内核输出压成一行短原因，避免整段日志糊到界面上。 */
    private fun briefReason(output: String): String {
        val line = output.lineSequence()
            .map { it.trim() }
            .firstOrNull { it.contains("level=fatal") || it.contains("error", ignoreCase = true) || it.isNotBlank() }
            .orEmpty()
        val tail = line.substringAfter("msg=", line)
        return tail.trim().trim('"').take(120)
    }

    private companion object {
        const val DefaultMixedPort = 7890
        const val ControllerPort = 19090

        /** 自动选节点组名：url-test 组，GLOBAL 可以选它。 */
        const val AutoGroupName = "自动选择"

        /** url-test 组的测速地址（明文 URL，与节点的延迟测试目标保持一致）。 */
        const val AutoGroupTestUrl = "http://cp.cloudflare.com/generate_204"

        /** 承载内核二进制的文件名（APK 内以 .so 形式打包，安装后释放到 nativeLibraryDir）。 */
        const val CoreLibName = "libmihomo.so"

        /**
         * 测速并发数。
         *
         * 别调太高：所有节点共用同一条出口带宽，并发多了会互相抢占，
         * 测出来的延迟比真实值虚高一大截。4 路是准确度和总耗时的折中。
         */
        const val TestConcurrency = 4

        /** 单节点测速超时。 */
        const val DelayTimeoutMs = 3_000

        /**
         * 测速目标：Cloudflare 边缘节点的空响应页。
         *
         * 实测过 3 个目标（同样的节点、同样的 4 并发、各 87 个节点）：
         *   gstatic 中位数 807ms / google HTTPS 618ms / **cloudflare 289ms**
         * gstatic 在国内本身就慢，测出来的是「节点到 gstatic」而不是节点质量；
         * cloudflare 全球边缘节点响应快，最能反映节点的真实可用延迟。
         */
        const val DelayTestUrl = "http%3A%2F%2Fcp.cloudflare.com%2Fgenerate_204"

        /** 能转换的节点链接协议。 */
        val SupportedSchemes = setOf("anytls", "vless", "trojan")

        /** mihomo 内置的策略名，不算真实节点。 */
        val BuiltinNames = setOf("DIRECT", "REJECT", "REJECT-DROP", "PASS", "COMPATIBLE", "GLOBAL")

        /** 机场常把「剩余流量」「到期时间」这类说明塞成节点，直接当广告丢掉。 */
        val InfoNameKeywords = listOf(
            "剩余流量", "距离下次", "重置剩余", "剩余", "到期", "过期",
            "官网", "套餐", "客服", "群组", "订阅", "试用", "购买",
        )
    }
}