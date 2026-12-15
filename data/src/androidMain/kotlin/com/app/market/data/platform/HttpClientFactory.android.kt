package com.app.market.data.platform

import com.app.market.domain.repository.ProxyMode
import com.app.market.domain.model.market.AppSource
import com.app.market.domain.repository.ProxySettingsRepository
import io.ktor.client.HttpClient
import io.ktor.client.engine.okhttp.OkHttp
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI

/**
 * 动态代理选择器：每次请求按「目标 host → 来源」反查，再按白/黑名单决定是否走代理。
 * 改设置立即生效，无需重建客户端；未启用/地址非法/未命中来源一律直连。
 *
 * API 请求与 APK 下载共用同一套规则 —— 下载链路（[com.app.market.data.install.network.InstallHttpClient）
 * 曾经漏配，开了代理搜索/检查更新都正常，唯独下载直连失败。
 */
fun marketProxySelector(proxy: ProxySettingsRepository): ProxySelector = object : ProxySelector() {
    override fun select(uri: URI): List<Proxy> {
        if (!proxy.enabled.value) return listOf(Proxy.NO_PROXY)
        val host = proxy.host.value.trim()
        val port = proxy.port.value.trim().toIntOrNull()
        if (host.isBlank() || port == null || port !in 1..65535) return listOf(Proxy.NO_PROXY)
        val source = ProxyHosts.sourceOf(uri.host) ?: return listOf(Proxy.NO_PROXY)
        // LSPosed 的模块数据（README 图标 / release 下载）托管在 GitHub ——
        // 仅这部分按「LSPosed 的数据」处理（勾 LSPosed 或 GitHub 任一即走代理）；
        // 其余 GitHub 流量只按 GitHub 来源判定，不牵连未勾选的来源。
        val hostLower = uri.host?.lowercase().orEmpty()
        val isLsposedHostedData = source == AppSource.GITHUB && (
            (uri.path ?: "").contains("Xposed-Modules-Repo", ignoreCase = true) ||
                hostLower.endsWith("objects.githubusercontent.com")
            )
        val effectiveSources =
            if (isLsposedHostedData) setOf(AppSource.GITHUB, AppSource.LSPOSED) else setOf(source)
        // 白/黑名单各存一份：白名单命中才走代理，黑名单命中才直连
        val shouldProxy = when (proxy.mode.value) {
            ProxyMode.WHITELIST -> effectiveSources.any { it in proxy.whitelist.value }
            ProxyMode.BLACKLIST -> effectiveSources.none { it in proxy.blacklist.value }
        }
        if (!shouldProxy) {
            com.app.market.domain.diagnostic.AppLog.log("ProxySelect: ${uri.host} -> ${source?.name} -> DIRECT")
            return listOf(Proxy.NO_PROXY)
        }
        com.app.market.domain.diagnostic.AppLog.log("ProxySelect: ${uri.host} -> ${source?.name} -> PROXY")
        val type = when (proxy.type.value.lowercase()) {
            "socks" -> Proxy.Type.SOCKS
            else -> Proxy.Type.HTTP
        }
        return listOf(Proxy(type, InetSocketAddress.createUnresolved(host, port)))
    }

    override fun connectFailed(uri: URI, sa: SocketAddress, ioe: java.io.IOException) = Unit
}

/** Android uses the platform TLS stack required by vendor risk control. */
fun createAndroidHttpClient(proxy: ProxySettingsRepository): HttpClient = HttpClient(OkHttp) {
    installSharedHttp(proxy)
    engine {
        config {
            proxySelector(marketProxySelector(proxy))
        }
    }
}