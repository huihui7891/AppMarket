package com.app.market.data.update

import com.app.market.data.install.network.InstallHttpClient
import com.app.market.domain.model.update.SelfUpdate
import com.app.market.domain.repository.SelfUpdateRepository
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import org.json.JSONObject

/** 仓库为私有仓库，请求需携带访问令牌；令牌随客户端分发仅适用于个人自用场景。 */
internal class GitLabSelfUpdateRepository(
    private val http: InstallHttpClient,
) : SelfUpdateRepository {
    override val projectUrl: String = PROJECT_URL
    override val authHeaders: Map<String, String> = mapOf("PRIVATE-TOKEN" to ACCESS_TOKEN)

    override suspend fun latestRelease(): SelfUpdate? {
        val response = http.client.get("$API_BASE/releases/permalink/latest") {
            header("PRIVATE-TOKEN", ACCESS_TOKEN)
        }
        if (response.status.value == 404) return null
        if (!response.status.isSuccess()) return null
        val root = JSONObject(response.bodyAsText())
        val apkUrl = root.optJSONObject("assets")
            ?.optJSONArray("links")
            ?.let { links ->
                (0 until links.length()).mapNotNull { links.optJSONObject(it) }
                    .firstOrNull { it.optString("url").endsWith(".apk", ignoreCase = true) }
                    ?: links.optJSONObject(0)
            }
            ?.optString("url")
            .orEmpty()
        if (apkUrl.isBlank()) return null
        return SelfUpdate(
            tag = root.optString("tag_name"),
            apkUrl = apkUrl,
            notes = root.optString("description"),
        )
    }

    private companion object {
        const val PROJECT_URL = "https://gitlab.com/FengGuan/AppMarket"
        const val API_BASE = "https://gitlab.com/api/v4/projects/88215952"
        const val ACCESS_TOKEN = "glpat-HNPIgff86imG1hZP0zKBUWM6MQpvOjEKdTpxM3R6aA8.01.170itqhu2"
    }
}