package com.app.market.viewmodel

import com.app.market.domain.diagnostic.AppLog
import com.app.market.domain.repository.FavoriteApp
import com.app.market.domain.repository.MarketSourceRepository
import com.app.market.domain.repository.UpdatePreferencesRepository

internal suspend fun loadFavoriteIcon(
    app: FavoriteApp,
    prefs: UpdatePreferencesRepository,
    sources: MarketSourceRepository,
): String {
    val key = "favorite_icon_v1:${app.source.token}:${app.appId}:${app.packageName}"
    runCatchingCancellable { prefs.readPageCache(key) }.getOrNull()?.takeIf { it.isNotBlank() }?.let { return it }

    val detailKey = PageCacheCodec.detailKey(app.source, app.appId, app.packageName)
    val icon = runCatchingCancellable { prefs.readPageCache(detailKey) }.getOrNull()
        ?.let(PageCacheCodec::decodeDetail)?.app?.icon?.takeIf { it.isNotBlank() }
        ?: AppLog.measure("favorites.icon.${app.source.token}") {
            sources.appDetail(app.source, app.appId, app.packageName).app.icon
        }
    if (icon.isNotBlank()) runCatchingCancellable { prefs.writePageCache(key, icon) }
    return icon
}
