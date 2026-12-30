package com.app.market.data.store

import com.app.market.data.local.PreferencesDataSource
import com.app.market.data.local.StringPreferenceKey
import com.app.market.domain.model.market.AppSource
import com.app.market.domain.repository.FavoriteApp
import com.app.market.domain.repository.FavoritesRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

internal class FavoritesRepositoryImpl(
    private val prefs: PreferencesDataSource,
    private val json: Json,
    scope: CoroutineScope,
) : FavoritesRepository {
    private val key = StringPreferenceKey("favorites", "apps")
    private val mutex = Mutex()

    @Serializable
    private data class Entry(val source: AppSource, val appId: Long, val packageName: String, val displayName: String)

    private fun decode(text: String) = json.decodeFromString<List<Entry>>(text).map {
        FavoriteApp(it.source, it.appId, it.packageName, it.displayName)
    }

    private val stored = prefs.observe(key).map { decode(it ?: "[]") }

    override val favorites = stored.stateIn(scope, SharingStarted.Lazily, null)

    override suspend fun setFavorite(app: FavoriteApp, enabled: Boolean) = mutex.withLock {
        val updated = stored.first().filterNot(app::matches).toMutableList()
        if (enabled) updated.add(0, app)
        save(updated)
    }

    override suspend fun removeFavorites(apps: Set<FavoriteApp>) = mutex.withLock {
        save(stored.first().filterNot { it in apps })
    }

    override fun exportJson(apps: List<FavoriteApp>): String = json.encodeToString(apps.map {
        Entry(it.source, it.appId, it.packageName, it.displayName)
    })

    override suspend fun importJson(text: String): Int {
        val incoming = decode(text)
        require(incoming.isNotEmpty())
        for (app in incoming) {
            require(app.packageName.isNotBlank() || app.displayName.isNotBlank())
            if (app.packageName.isBlank() || app.source == AppSource.TAPTAP) require(app.appId > 0)
        }
        return mutex.withLock {
            val current = stored.first()
            val merged = current.toMutableList()
            for (app in incoming) {
                if (merged.none(app::matches)) merged.add(app)
            }
            if (merged.size != current.size) save(merged)
            merged.size - current.size
        }
    }

    private suspend fun save(apps: List<FavoriteApp>) {
        prefs.put(key, exportJson(apps))
    }
}
