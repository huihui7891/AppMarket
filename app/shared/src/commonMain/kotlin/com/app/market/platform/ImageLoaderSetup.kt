package com.app.market.platform

import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.network.ktor3.KtorNetworkFetcherFactory
import io.ktor.client.HttpClient
import io.ktor.client.plugins.DefaultRequest
import io.ktor.http.HttpHeaders

internal expect fun imageDiskCache(context: PlatformContext): DiskCache?

/**
 * Registers Coil's singleton loader with the Koin-managed data-layer HTTP client.
 */
/**
 * 酷安图床（image.coolapk.com / avatar.coolapk.com 等）按 User-Agent 拦截：
 * 不带 UA 或带 Android 默认 UA 一律返回 `567 Unknown Status`，只有浏览器 UA 才正常出图
 * （实测同一条 URL：无 UA=567，浏览器 UA=200）。所以图片加载单独补一个浏览器 UA。
 *
 * 这里从共享的 [httpClient] 派生一个只给 Coil 用的 client，不影响各来源 API 自己的 UA/签名。
 */
private const val ImageUserAgent =
    "Mozilla/5.0 (Linux; Android 14; Mobile) AppleWebKit/537.36 (KHTML, like Gecko) " +
        "Chrome/120.0.0.0 Mobile Safari/537.36"

fun setupImageLoader(httpClient: HttpClient) {
    val imageClient = httpClient.config {
        install(DefaultRequest) {
            headers.append(HttpHeaders.UserAgent, ImageUserAgent)
        }
    }
    SingletonImageLoader.setSafe { context ->
        ImageLoader.Builder(context)
            .components { add(KtorNetworkFetcherFactory(httpClient = { imageClient })) }
            .apply { imageDiskCache(context)?.let(::diskCache) }
            .build()
    }
}
