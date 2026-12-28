package com.app.market.i18n

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.app.market.resources.Res
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.json.Json
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.getString as platformGetString
import org.jetbrains.compose.resources.stringResource as platformStringResource

/** 界面支持的应用内语言（「跟随系统」另由空字符串表示）。 */
val SupportedLanguageCodes = listOf("en", "zh", "ja", "ko", "de", "fr", "es", "ru")

expect fun platformSystemLanguage(): String

fun resolveAppLanguage(preference: String, systemLanguage: String = platformSystemLanguage()): String {
    val code = preference.trim().lowercase()
    if (code in SupportedLanguageCodes) return code
    val language = systemLanguage.trim().lowercase().substringBefore('-')
    return language.takeIf { it in SupportedLanguageCodes } ?: "en"
}

/**
 * 应用内字符串包。
 *
 * Compose Multiplatform 的资源环境直接从系统 Locale 构造，不能通过普通重组切换到
 * 应用内选择的语言。这里把各语言的静态文案打包为 composeResources/files 下的 JSON，
 * 在根节点加载，界面字符串通过 [appStringResource] / [appGetString] 读取。
 */
object AppStringsStore {
    var strings by mutableStateOf<Map<String, String>>(emptyMap())
        private set
    var effectiveLanguage by mutableStateOf("")
        private set
    var loaded by mutableStateOf(false)
        private set

    suspend fun load(preference: String) {
        val target = resolveAppLanguage(preference)
        if (loaded && effectiveLanguage == target) return
        val bundle = readBundle(target) ?: if (target != "en") readBundle("en") else null
        strings = bundle.orEmpty()
        effectiveLanguage = target
        loaded = true
    }

    private suspend fun readBundle(language: String): Map<String, String>? = runCatching {
        val bytes = Res.readBytes("files/i18n/strings-$language.json")
        Json.decodeFromString<Map<String, String>>(bytes.decodeToString())
    }.getOrNull()
}

private val Placeholder = Regex("%(\\d+)\\$([sd])|%%")

internal fun formatLocalized(template: String, args: Array<out Any>): String {
    if (!template.contains('%')) return template
    var result = Placeholder.replace(template) { match ->
        val token = match.value
        if (token == "%%") {
            "%"
        } else {
            val index = match.groupValues[1].toIntOrNull()
            val arg = index?.let { args.getOrNull(it - 1) }
            arg?.toString() ?: token
        }
    }
    return result
}


/** 非 Compose 上下文读取已加载的语言包；未加载（如单元测试）时返回 null，由调用方回退默认文案。 */
fun appStringOrNull(key: String, vararg formatArgs: Any): String? {
    val template = AppStringsStore.strings[key] ?: return null
    return formatLocalized(template, formatArgs)
}

@Composable
fun appStringResource(resource: StringResource, vararg formatArgs: Any): String {
    val strings = AppStringsStore.strings
    val template = strings[resource.key]
    if (template != null) return formatLocalized(template, formatArgs)
    return platformStringResource(resource, *formatArgs)
}

suspend fun appGetString(resource: StringResource, vararg formatArgs: Any): String {
    val template = AppStringsStore.strings[resource.key]
    if (template != null) return formatLocalized(template, formatArgs)
    return platformGetString(resource, *formatArgs)
}
