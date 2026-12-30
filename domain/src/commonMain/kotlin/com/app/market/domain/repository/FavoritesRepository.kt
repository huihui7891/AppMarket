package com.app.market.domain.repository

import com.app.market.domain.model.market.AppSource
import kotlinx.coroutines.flow.StateFlow

data class FavoriteApp(
    val source: AppSource,
    val appId: Long,
    val packageName: String,
    val displayName: String,
) {
    fun matches(other: FavoriteApp): Boolean = source == other.source &&
        if (packageName.isBlank() || source == AppSource.TAPTAP) appId == other.appId
        else packageName == other.packageName
}

interface FavoritesRepository {
    val favorites: StateFlow<List<FavoriteApp>?>
    suspend fun setFavorite(app: FavoriteApp, enabled: Boolean)
    suspend fun removeFavorites(apps: Set<FavoriteApp>)
    fun exportJson(apps: List<FavoriteApp>): String
    suspend fun importJson(text: String): Int
}
