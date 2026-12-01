package com.app.market.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.app.market.domain.model.download.DownloadState
import com.app.market.domain.model.download.DownloadTaskKey
import com.app.market.domain.model.market.AppSource
import com.app.market.domain.model.market.HistoricalVersion
import com.app.market.domain.repository.DownloadRepository
import com.app.market.domain.repository.UpdatePreferencesRepository
import com.app.market.domain.repository.WandoujiaRepository
import com.app.market.platform.UiPlatform
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class HistoricalVersionsUiState(
    val loading: Boolean = true,
    val loadingMore: Boolean = false,
    val errorMessage: String = "",
    val items: List<HistoricalVersion> = emptyList(),
    val nextOffset: Int? = 0,
) {
    val hasMore: Boolean get() = nextOffset != null
}

class HistoricalVersionsViewModel(
    private val wandoujia: WandoujiaRepository,
    private val downloads: DownloadRepository,
    private val prefs: UpdatePreferencesRepository,
    private val uiPlatform: UiPlatform,
) : ViewModel() {
    private val _uiState = MutableStateFlow(HistoricalVersionsUiState())
    val uiState: StateFlow<HistoricalVersionsUiState> = _uiState.asStateFlow()
    val downloadStates: StateFlow<Map<DownloadTaskKey, DownloadState>> = downloads.taskStates

    private var loadedKey: Pair<Long, String>? = null

    fun load(appId: Long, packageName: String, force: Boolean = false) {
        val key = appId to packageName
        // 只拦截「正在加载同一个 key」的重复请求；切到别的 app 允许发起新请求。
        if (_uiState.value.loading && loadedKey == key) return
        loadedKey = key
        val cacheKey = "wandoujia_history_v1:$appId:$packageName"
        viewModelScope.launch {
            // 先读持久缓存（受「页面缓存」开关控制且非强制刷新时；关闭时 readPageCache 返回 null）。
            val cached = if (force) null else runCatchingCancellable {
                prefs.readPageCache(cacheKey)?.let(PageCacheCodec::decodeWandoujiaHistory)
            }.getOrNull()
            if (!cached.isNullOrEmpty()) {
                _uiState.value = HistoricalVersionsUiState(loading = false, items = cached, nextOffset = null)
                return@launch
            }
            _uiState.value = HistoricalVersionsUiState()
            runCatchingCancellable { wandoujia.historicalVersions(appId, packageName, offset = 0) }
                .onSuccess { first ->
                    if (first.items.isEmpty()) {
                        _uiState.update { it.copy(loading = false) }
                        return@onSuccess
                    }
                    // 逐页流式上屏：抓到一页就显示一页，不再攒满 50 页后一次性灌入（那是「先一点点→一堆→卡死」的根源）。
                    val all = ArrayList(first.items)
                    _uiState.update { it.copy(loading = false, loadingMore = first.nextOffset != null, items = all.toList(), nextOffset = first.nextOffset) }
                    var offset = first.nextOffset
                    var guard = 0
                    while (offset != null && guard < 50) {
                        guard++
                        val page = runCatchingCancellable {
                            wandoujia.historicalVersions(appId, packageName, offset)
                        }.getOrNull() ?: break
                        if (page.items.isEmpty()) break
                        val known = all.asSequence().map { it.versionId }.toHashSet()
                        all.addAll(page.items.filterNot { it.versionId in known })
                        _uiState.update { it.copy(items = all.toList(), nextOffset = page.nextOffset) }
                        offset = page.nextOffset
                    }
                    // 补页结束，清除「后台补页中」标记，避免 loadMore 守卫一直拦截。
                    _uiState.update { it.copy(loadingMore = false, nextOffset = null) }
                    runCatchingCancellable {
                        prefs.writePageCache(cacheKey, PageCacheCodec.encodeWandoujiaHistory(all))
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(loading = false, errorMessage = error.message ?: "History request failed")
                    }
                }
        }
    }

    fun loadMore(appId: Long, packageName: String) {
        val offset = _uiState.value.nextOffset ?: return
        if (_uiState.value.loading || _uiState.value.loadingMore) return
        _uiState.update { it.copy(loadingMore = true, errorMessage = "") }
        viewModelScope.launch {
            runCatchingCancellable { wandoujia.historicalVersions(appId, packageName, offset) }
                .onSuccess { page ->
                    _uiState.update { state ->
                        val known = state.items.asSequence().map { it.versionId }.toHashSet()
                        state.copy(
                            loadingMore = false,
                            items = state.items + page.items.filterNot { it.versionId in known },
                            nextOffset = page.nextOffset,
                            errorMessage = "",
                        )
                    }
                }
                .onFailure { error ->
                    _uiState.update {
                        it.copy(
                            loadingMore = false,
                            errorMessage = error.message ?: "History request failed",
                        )
                    }
                }
        }
    }

    fun retry(appId: Long, packageName: String) {
        if (_uiState.value.loading || _uiState.value.loadingMore) return
        if (_uiState.value.items.isEmpty()) {
            loadedKey = null
            load(appId, packageName, force = true)
        } else {
            loadMore(appId, packageName)
        }
    }

    fun download(version: HistoricalVersion) {
        runCatching { wandoujia.historicalDownloadMeta(version) }
            .onSuccess { downloads.start(it, installAfterDownload = false) }
            .onFailure { uiPlatform.showToast(it.message ?: "Download failed") }
    }

    fun saveAs(version: HistoricalVersion) {
        viewModelScope.launch {
            // 选文件夹，App 自己拼文件名，避免系统预建 0 字节占位造成双文件。
            val dir = uiPlatform.pickDirectoryPath() ?: return@launch
            val savePath = dir.trimEnd('/') + "/" + "${version.displayName}-${version.versionName}.apk"
            runCatchingCancellable { wandoujia.historicalDownloadMeta(version) }
                .onSuccess { downloads.start(it, installAfterDownload = false, saveUri = "file://$savePath") }
                .onFailure { uiPlatform.showToast(it.message ?: "Download failed") }
        }
    }

    fun pause(version: HistoricalVersion) {
        downloads.cancel(DownloadTaskKey(version.packageName, version.versionCode, AppSource.WANDOUJIA))
    }
}