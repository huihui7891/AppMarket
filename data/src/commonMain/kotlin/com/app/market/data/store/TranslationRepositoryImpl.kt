package com.app.market.data.store

import com.app.market.data.local.PreferencesDataSource
import com.app.market.data.local.preferences.TranslationPreferenceKeys
import com.app.market.domain.model.translation.TranslationProvider
import com.app.market.domain.repository.TranslationRepository
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.encodeURLParameter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

/**
 * 详情页翻译实现：
 * - Google：translate.googleapis.com 免密钥端点
 * - 微软：edge 免费鉴权换 token 后走 cognitive translator v3
 * - AI：任意 OpenAI 兼容 /chat/completions 端点
 * 长文本按段落切块逐段翻译后再拼回去（接口对单次长度有限制）。
 */
internal class TranslationRepositoryImpl(
    private val preferences: PreferencesDataSource,
    private val scope: CoroutineScope,
    private val json: Json,
    private val http: () -> HttpClient,
) : TranslationRepository {

    private val _provider = MutableStateFlow(TranslationProvider.GOOGLE)
    override val provider: StateFlow<TranslationProvider> = _provider.asStateFlow()
    private val _aiBaseUrl = MutableStateFlow("")
    override val aiBaseUrl: StateFlow<String> = _aiBaseUrl.asStateFlow()
    private val _aiApiKey = MutableStateFlow("")
    override val aiApiKey: StateFlow<String> = _aiApiKey.asStateFlow()
    private val _aiModel = MutableStateFlow("")
    override val aiModel: StateFlow<String> = _aiModel.asStateFlow()
    private val _aiPrompt = MutableStateFlow("")
    override val aiPrompt: StateFlow<String> = _aiPrompt.asStateFlow()

    /** 微软 edge 鉴权 token 有效期 10 分钟，缓存起来少打一次接口。 */
    private var msToken: String = ""

    init {
        scope.launch {
            runCatching { preferences.observe(TranslationPreferenceKeys.Provider).collect { _provider.value = TranslationProvider.parse(it) } }
        }
        scope.launch {
            runCatching { preferences.observe(TranslationPreferenceKeys.AiBaseUrl).collect { _aiBaseUrl.value = it.orEmpty() } }
        }
        scope.launch {
            runCatching { preferences.observe(TranslationPreferenceKeys.AiApiKey).collect { _aiApiKey.value = it.orEmpty() } }
        }
        scope.launch {
            runCatching { preferences.observe(TranslationPreferenceKeys.AiModel).collect { _aiModel.value = it.orEmpty() } }
        }
        scope.launch {
            runCatching { preferences.observe(TranslationPreferenceKeys.AiPrompt).collect { _aiPrompt.value = it.orEmpty() } }
        }
    }

    override suspend fun setProvider(provider: TranslationProvider) {
        _provider.value = provider
        preferences.put(TranslationPreferenceKeys.Provider, provider.name)
    }

    override suspend fun setAiBaseUrl(value: String) {
        _aiBaseUrl.value = value
        preferences.put(TranslationPreferenceKeys.AiBaseUrl, value)
    }

    override suspend fun setAiApiKey(value: String) {
        _aiApiKey.value = value
        preferences.put(TranslationPreferenceKeys.AiApiKey, value)
    }

    override suspend fun setAiModel(value: String) {
        _aiModel.value = value
        preferences.put(TranslationPreferenceKeys.AiModel, value)
    }

    override suspend fun setAiPrompt(value: String) {
        _aiPrompt.value = value
        preferences.put(TranslationPreferenceKeys.AiPrompt, value)
    }

    /** 拉取模型列表：OpenAI 兼容的 /models 接口。 */
    override suspend fun fetchModels(): List<String> {
        val base = _aiBaseUrl.value.trim().trimEnd('/')
        if (base.isEmpty()) error("请先填写接口地址")
        val endpoint = if (base.endsWith("/models")) base else "$base/models"
        val key = _aiApiKey.value.trim()
        val response = http().get(endpoint) {
            if (key.isNotEmpty()) header(HttpHeaders.Authorization, "Bearer $key")
        }
        val body = response.bodyAsText()
        if (!response.status.isSuccess()) error("拉取模型列表失败(${response.status.value})：" + body.take(160))
        val root = runCatching { json.parseToJsonElement(body).jsonObject }.getOrNull()
            ?: error("模型列表返回异常：" + body.take(160))
        val ids = root["data"]?.jsonArray?.mapNotNull {
            runCatching { it.jsonObject["id"]?.jsonPrimitive?.content }.getOrNull()
        }.orEmpty()
        if (ids.isEmpty()) error("模型列表为空：" + body.take(160))
        return ids
    }

    /** 设置页「测试连接」：用当前引擎翻一句话，成功返回可展示的说明。 */
    override suspend fun testConnection(): String {
        val sample = translate("Hello, world!")
        return sample
    }

    override suspend fun translate(text: String): String {
        val content = text.trim()
        if (content.isEmpty()) return ""
        val engine = _provider.value
        // 按段落逐段翻译：整篇丢给接口时，长文本经常只回来一部分译文（后面的段落原样返回）
        val parts = mutableListOf<String>()
        for (chunkText in chunk(content, MAX_CHUNK_CHARS)) {
            val translated: String = runCatching<String> {
                when (engine) {
                    TranslationProvider.GOOGLE -> google(chunkText)
                    TranslationProvider.MICROSOFT -> microsoft(chunkText)
                    TranslationProvider.AI -> ai(chunkText)
                }
            }.getOrElse { error ->
                // 第一段就失败：把原因抛给界面；后续段失败则保留原文继续
                if (parts.isEmpty()) throw error else chunkText
            }
            if (translated.isNotBlank()) parts += translated
        }
        return parts.joinToString("\n\n").trim()
    }

    private suspend fun google(text: String): String {
        val url = "https://translate.googleapis.com/translate_a/single?client=gtx&sl=auto&tl=$GOOGLE_TARGET&dt=t&q=" +
                text.encodeURLParameter()
        val body = http().get(url) { header(HttpHeaders.UserAgent, USER_AGENT) }.bodyAsText()
        val segments = runCatching { json.parseToJsonElement(body).jsonArray[0].jsonArray }.getOrNull()
            ?: error("Google翻译返回异常：" + body.take(120))
        val out = buildString {
            segments.forEach { seg ->
                // 有些分段是 [null, ""]（无可译内容）：用 contentOrNull 跳过而不是抛异常
                seg.jsonArray.firstOrNull()?.jsonPrimitive?.contentOrNull?.let(::append)
            }
        }
        return out.trim().ifBlank { error("Google翻译没有返回内容") }
    }

    private suspend fun microsoftToken(): String {
        if (msToken.isNotBlank()) return msToken
        val response = http().get("https://edge.microsoft.com/translate/auth") {
            header(HttpHeaders.UserAgent, USER_AGENT)
            // edge 的鉴权端点要求来自浏览器上下文；缺 Referer 会直接 401/403
            header(HttpHeaders.Referrer, "https://www.bing.com/translator")
            header(HttpHeaders.Accept, "*/*")
        }
        val body = response.bodyAsText().trim()
        if (!response.status.isSuccess() || body.isBlank()) {
            error("微软翻译鉴权失败(${response.status.value})，请检查网络/代理：" + body.take(100))
        }
        msToken = body
        return body
    }

    private suspend fun microsoft(text: String): String {
        val token = microsoftToken()
        val payload = buildJsonArray { add(buildJsonObject { put("Text", text) }) }.toString()
        val response = http().post(
            "https://api-edge.cognitive.microsofttranslator.com/translate?api-version=3.0&to=$MS_TARGET",
        ) {
            header(HttpHeaders.Authorization, "Bearer $token")
            header(HttpHeaders.UserAgent, USER_AGENT)
            header(HttpHeaders.Referrer, "https://www.bing.com/translator")
            contentType(ContentType.Application.Json)
            setBody(payload)
        }
        val body = response.bodyAsText()
        if (!response.status.isSuccess()) {
            // token 过期/被拒：清缓存让下次重新鉴权
            msToken = ""
            error("微软翻译失败(${response.status.value})：" + body.take(160))
        }
        val root = runCatching { json.parseToJsonElement(body).jsonArray }.getOrNull()
            ?: error("微软翻译返回异常：" + body.take(120))
        val out = runCatching {
            root.first().jsonObject["translations"]!!.jsonArray.first().jsonObject["text"]!!.jsonPrimitive.content
        }.getOrNull()
        return out?.trim().orEmpty().ifBlank { error("微软翻译没有返回内容：" + body.take(120)) }
    }

    private suspend fun ai(text: String): String {
        val base = _aiBaseUrl.value.trim().trimEnd('/')
        if (base.isEmpty()) error("请先在设置-通用-翻译里填写 AI 接口地址")
        val model = _aiModel.value.trim().ifEmpty { DEFAULT_AI_MODEL }
        val endpoint = if (base.endsWith("/chat/completions")) base else "$base/chat/completions"
        val key = _aiApiKey.value.trim()
        val payload = buildJsonObject {
            put("model", model)
            put("temperature", 0.2)
            put(
                "messages",
                buildJsonArray {
                    add(buildJsonObject {
                        put("role", "system")
                        put(
                            "content",
                            _aiPrompt.value.trim().ifEmpty {
                                DEFAULT_PROMPT
                            },
                        )
                    })
                    add(buildJsonObject {
                        put("role", "user")
                        put("content", text)
                    })
                },
            )
        }.toString()
        val body = http().post(endpoint) {
            contentType(ContentType.Application.Json)
            if (key.isNotEmpty()) header(HttpHeaders.Authorization, "Bearer $key")
            setBody(payload)
        }.bodyAsText()
        val out = runCatching {
            json.parseToJsonElement(body).jsonObject["choices"]!!.jsonArray
                .first().jsonObject["message"]!!.jsonObject["content"]!!.jsonPrimitive.content
        }.getOrNull()
        return out?.trim().orEmpty().ifBlank { error("AI翻译失败：" + body.take(160)) }
    }

    /** 按段落切块，尽量不把一段话劈开。 */
    /** 按空行切段，再把段落打包到 [limit] 以内：每段都单独发，避免长文本只翻一部分。 */
    private fun chunk(text: String, limit: Int): List<String> {
        if (text.isBlank()) return emptyList()
        val out = mutableListOf<String>()
        val buffer = StringBuilder()
        fun flush() {
            if (buffer.isNotEmpty()) {
                out += buffer.toString()
                buffer.clear()
            }
        }
        text.split(Regex("\n{2,}")).forEach { paragraph ->
            if (paragraph.isBlank()) return@forEach
            val piece = paragraph.trim()
            if (buffer.length + piece.length + 2 > limit) flush()
            if (piece.length > limit) {
                piece.chunked(limit).forEach { part ->
                    if (buffer.isNotEmpty()) flush()
                    out += part
                }
            } else {
                if (buffer.isNotEmpty()) buffer.append("\n\n")
                buffer.append(piece)
            }
        }
        flush()
        return out.ifEmpty { listOf(text) }
    }

    private companion object {
        const val GOOGLE_TARGET = "zh-CN"
        const val MS_TARGET = "zh-Hans"
        const val DEFAULT_AI_MODEL = "gpt-4o-mini"
        const val MAX_CHUNK_CHARS = 1200
        const val DEFAULT_PROMPT =
            "你是专业的软件介绍翻译引擎。把用户给出的内容翻译成简体中文，保留 Markdown 结构、代码块和链接地址，不要解释、不要添加任何前后缀。"

        const val USER_AGENT = "Mozilla/5.0 (Linux; Android 15) AppMarket"
    }
}
