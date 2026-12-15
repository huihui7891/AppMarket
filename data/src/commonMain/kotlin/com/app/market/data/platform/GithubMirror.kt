package com.app.market.data.platform

import com.app.market.domain.exception.MarketException
import com.app.market.domain.repository.ProxySettingsRepository
import io.ktor.client.HttpClientConfig
import io.ktor.client.plugins.api.SendingRequest
import io.ktor.client.plugins.api.createClientPlugin
import io.ktor.http.HttpMethod
import io.ktor.http.URLProtocol
import io.ktor.http.Url
import io.ktor.http.takeFrom
import kotlinx.coroutines.flow.first

private val githubDomains = listOf("github.com", "githubusercontent.com", "githubassets.com", "github.io")
private val privateQueryKeys = setOf("access_token", "token", "client_secret", "private_token")

// 只向镜像传递公开内容所需的请求头。保留 README 格式协商和 APK 分段、续传所需的头。
private val publicHeaders = setOf(
    "accept", "accept-encoding", "accept-language", "user-agent", "x-github-api-version",
    "range", "if-range", "if-none-match", "if-modified-since", "cache-control",
)

internal fun isGithubMirrorHeader(name: String): Boolean = name.lowercase() in publicHeaders

internal suspend fun ProxySettingsRepository.githubMirrorPrefix(): String? {
    // 冷启动时等待开关与地址都读完，防止首批请求绕过镜像或误用默认地址。
    if (!loaded.value) loaded.first { it }
    if (!githubMirrorEnabled.value) return null
    return githubMirror.value.trim().trimEnd('/').ifEmpty { null }
}

/** 仅在发送时生成镜像地址，数据库、链接和下载任务均保留 GitHub 原始 URL。 */
internal suspend fun ProxySettingsRepository.githubMirrorUrl(original: Url): Url? {
    val host = original.host.lowercase()
    if (githubDomains.none { host == it || host.endsWith(".$it") }) return null
    if (original.protocol != URLProtocol.HTTPS && original.protocol != URLProtocol.HTTP) return null
    if (host == "api.github.com" && (original.encodedPath == "/user" || original.encodedPath == "/rate_limit")) return null
    if (original.user != null || original.password != null || original.parameters.names().any { it.lowercase() in privateQueryKeys }) return null

    val prefix = githubMirrorPrefix() ?: return null
    val mirror = runCatching { Url(prefix) }.getOrNull()
    if (mirror == null || mirror.protocol != URLProtocol.HTTPS || mirror.host.isBlank() ||
        mirror.user != null || mirror.password != null || '?' in prefix || '#' in prefix
    ) throw MarketException("请填写有效的 HTTPS GitHub 镜像地址")
    if (original.toString().startsWith("$prefix/", ignoreCase = true)) return null
    return Url("$prefix/$original")
}

internal fun HttpClientConfig<*>.installGithubMirror(proxy: ProxySettingsRepository) {
    install(createClientPlugin("GithubMirror") {
        // SendingRequest 也覆盖重定向，且在 HttpCookies 填入 Cookie 后过滤请求头。
        on(SendingRequest) { request, _ ->
            if (request.method != HttpMethod.Get && request.method != HttpMethod.Head) return@on
            val target = proxy.githubMirrorUrl(request.url.build()) ?: return@on
            request.headers.names().filterNot(::isGithubMirrorHeader).forEach { request.headers.remove(it) }
            request.url.takeFrom(target)
        }
    })
}
