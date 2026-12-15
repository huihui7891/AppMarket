package com.app.market.data.platform

import com.app.market.domain.repository.ProxySettingsRepository
import io.ktor.client.HttpClient
import io.ktor.client.HttpClientConfig
import io.ktor.client.engine.cio.CIO
import io.ktor.client.plugins.HttpRequestRetry
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.cookies.AcceptAllCookiesStorage
import io.ktor.client.plugins.cookies.HttpCookies

/** API 与图片加载共用的唯一客户端。Android 端另有使用平台 TLS 的 OkHttp 版本。 */
fun createHttpClient(proxy: ProxySettingsRepository): HttpClient = HttpClient(CIO) {
    installSharedHttp(proxy)
}

internal fun HttpClientConfig<*>.installSharedHttp(proxy: ProxySettingsRepository) {
    install(HttpCookies) {
        storage = AcceptAllCookiesStorage()
    }
    installGithubMirror(proxy)
    install(HttpTimeout) {
        // 之前 request 60s / connect 15s：一个卡死的请求就能吃掉整个更新检查窗口，
        // 表现成「某来源总是超时」。收紧到 30s / 10s，失败得更快、也更容易重试成功。
        requestTimeoutMillis = 30_000
        connectTimeoutMillis = 10_000
        socketTimeoutMillis = 20_000
    }
    // 地铁/电梯里的一次瞬断不该把整次检查更新或搜索打成失败态；这些请求语义上都是幂等的
    install(HttpRequestRetry) {
        retryOnExceptionOrServerErrors(maxRetries = 2)
        exponentialDelay(base = 2.0, maxDelayMs = 4_000)
    }
}
