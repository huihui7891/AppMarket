package com.app.market.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.app.market.domain.model.download.DownloadState
import com.app.market.domain.diagnostic.AppLog
import com.app.market.domain.model.market.AppSource
import com.app.market.domain.model.market.MarketAppInfo
import com.app.market.domain.model.market.SearchPage
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import com.app.market.domain.model.market.isDownloadBlocked
import com.app.market.domain.model.market.isReservation
import com.app.market.domain.repository.DownloadRepository
import com.app.market.domain.repository.MarketSourceRepository
import com.app.market.domain.repository.PackageRepository
import com.app.market.domain.repository.SearchHistoryRepository
import com.app.market.domain.repository.UpdatePreferencesRepository
import com.app.market.platform.UiPlatform
import com.app.market.i18n.appStringOrNull
import com.app.market.ui.model.AppActionKind
import com.app.market.ui.model.SearchResultItem
import com.app.market.ui.model.resolveActionKind
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** 每个来源独立翻页，各自的结尾位置可能不同。 */
@Immutable
data class SourcePaging(val page: Int = 0, val hasMore: Boolean = false)

@Immutable
data class SearchUiState(
    val keyword: String = "",
    val loading: Boolean = false,
    val errorMessage: String = "",
    val showNoResults: Boolean = false,
    val results: List<SearchResultItem> = emptyList(),
    val history: List<String> = emptyList(),
    val selectedHistory: String? = null,
    /** Keyword the current [results] belong to (may differ from the live input [keyword]). */
    val activeKeyword: String = "",
    val paging: Map<AppSource, SourcePaging> = emptyMap(),
    val loadingMore: Boolean = false,
    /** Bumps on every completed search; used to invalidate an in-flight page load and reset scroll. */
    val searchEpoch: Int = 0,
    val sources: Set<AppSource> = AppSource.SearchSourceOptions.toSet(),
    /** 设置页持久化的搜索来源集合（快捷切换「全部/聚合」指向它，不被临时单源覆盖）。 */
    val configuredSources: Set<AppSource> = AppSource.SearchSourceOptions.toSet(),
    /** 当前是否为快捷切换的临时单源（非设置集合）。 */
    val temporarySource: Boolean = false,
) {
    val hasMore: Boolean get() = paging.values.any { it.hasMore }
}

/** Cap pages fetched per load-more trigger so an all-duplicate tail can't spin indefinitely. */
private const val MAX_PAGES_PER_LOAD = 4

/** 每次加载希望凑到的条目数（铺满一屏），不够就继续翻页。 */
private const val MinItemsPerLoad = 15

/** 首屏补齐时最多多翻几页，避免慢源拖太久。 */
private const val MaxFillPages = 3

/** 一次补齐/加载的总时间预算：超了就收工，别让底部的加载圈转个没完。 */
private const val FillBudgetMs = 12_000L

class SearchViewModel(
    private val sources: MarketSourceRepository,
    private val historyStore: SearchHistoryRepository,
    private val updatePrefs: UpdatePreferencesRepository,
    private val packages: PackageRepository,
    private val downloads: DownloadRepository,
    private val uiPlatform: UiPlatform,
) : ViewModel() {

    private val _uiState = MutableStateFlow(SearchUiState())
    // Event snapshots protect in-flight list resolution from committing an older package scan.
    private val installedChanges = MutableStateFlow<Map<String, com.app.market.domain.model.installed.PackageChange>>(emptyMap())
    val uiState: StateFlow<SearchUiState> = _uiState.asStateFlow()

    val downloadStates: StateFlow<Map<String, DownloadState>> = downloads.states
    private val pendingDownloads = mutableMapOf<String, Job>()

    /** 搜索结果的图标懒加载覆盖：packageName → 真图标（README 首图）。 */
    val iconOverrides = MutableStateFlow<Map<String, String>>(emptyMap())

    init {
        // 流式结果出来后，后台懒加载 LSPosed 条目的真图标（search.json 里没有图标数据）
        viewModelScope.launch {
            _uiState.map { it.results }.distinctUntilChanged().collect { results ->
                enrichLsposedIcons(results)
            }
        }
    }

    private fun enrichLsposedIcons(results: List<SearchResultItem>) {
        val pending = results.filter {
            it.app.source == AppSource.LSPOSED && it.app.installedVersionCode <= 0L &&
                it.app.packageName !in iconOverrides.value
        }
        if (pending.isEmpty()) return
        viewModelScope.launch {
            pending.forEach { item ->
                launch {
                    val raw = sources.lsposedIcon(item.app.packageName) ?: return@launch
                    val icon = raw.trim()
                    if (icon.isEmpty()) return@launch
                    iconOverrides.update { current -> current + mapOf(item.app.packageName to icon) }
                }
            }
        }
    }
    private var searchJob: Job? = null
    private var sourceOverride: Set<AppSource>? = null

    init {
        viewModelScope.launch { reloadHistory() }
        viewModelScope.launch {
            updatePrefs.searchSources.collect { sources ->
                val changed = _uiState.value.configuredSources != sources
                // 持久设置始终单独记录；临时单源切换不写回这里
                _uiState.update { it.copy(configuredSources = sources) }
                if (sourceOverride != null) return@collect
                _uiState.update { it.copy(sources = sources, temporarySource = false) }
                // 源变了旧结果就不作数，按当前关键词重搜
                if (changed) rerunActiveSearch()
            }
        }
        viewModelScope.launch {
            var previous = updatePrefs.searchPreferHigherVersion.value to updatePrefs.searchShowMultipleSources.value
            kotlinx.coroutines.flow.combine(updatePrefs.searchPreferHigherVersion, updatePrefs.searchShowMultipleSources) { version, multiple -> version to multiple }
                .collect { current ->
                    if (current != previous) {
                        previous = current
                        rerunActiveSearch()
                    }
                }
        }
        viewModelScope.launch {
            var activePriority = updatePrefs.searchSourcePriority.value
            updatePrefs.searchSourcePriority.collect { next ->
                if (next == activePriority) return@collect
                activePriority = next
                // 优先级变了，同包名可能该显示另一来源的条目：按当前词重排（不记历史、保留结果由 executeSearch 处理）
                rerunActiveSearch()
            }
        }
        viewModelScope.launch {
            packages.changes.collect { change ->
                installedChanges.update { it + (change.packageName to change) }
                applyInstalledState(
                    change.packageName,
                    change.installedVersionCode ?: 0L,
                    change.installedVersionName,
                )
                // PackageChangeHandler has already read PackageManager and updated the cache.
                // A detached second query can finish after a newer event and overwrite it.
            }
        }
    }

    fun setKeyword(value: String) {
        // Clearing the field drops results (history reappears) and resets pagination so infinite-scroll
        // won't refetch the old query; the in-flight search is cancelled so its late result can't repopulate.
        if (value.isBlank()) {
            searchJob?.cancel()
            searchJob = null
            _uiState.update {
                it.copy(
                    keyword = value,
                    loading = false,
                    results = emptyList(),
                    showNoResults = false,
                    errorMessage = "",
                    activeKeyword = "",
                    paging = emptyMap(),
                    loadingMore = false,
                )
            }
        } else {
            _uiState.update { it.copy(keyword = value) }
        }
    }

    fun clearSearch() {
        // Cancel the in-flight search and drop loading; else the spinner stays up and the late result
        // repopulates the just-cancelled search.
        searchJob?.cancel()
        searchJob = null
        sourceOverride = null
        _uiState.update {
            it.copy(
                keyword = "",
                loading = false,
                results = emptyList(),
                showNoResults = false,
                errorMessage = "",
                selectedHistory = null,
                activeKeyword = "",
                paging = emptyMap(),
                loadingMore = false,
            )
        }
    }

    fun selectHistory(keyword: String?) = _uiState.update { it.copy(selectedHistory = keyword) }
    /**
     * 搜索页快捷切换：单选，但**不写回持久设置**。
     * [source] 为 null 表示恢复「设置里的来源集合」（全部/聚合）。
     */
    fun selectQuickSource(source: AppSource?) {
        val configured = _uiState.value.configuredSources
        if (source != null) {
            sourceOverride = setOf(source)
            _uiState.update { it.copy(sources = setOf(source), temporarySource = true) }
        } else {
            if (configured.isEmpty()) return
            sourceOverride = null
            _uiState.update { it.copy(sources = configured, temporarySource = false) }
        }
        _uiState.update { it.copy(errorMessage = "", showNoResults = false) }
        // 不能走 runSearch()：它在 loading 时直接 return，会导致"加载中切来源"被吞掉。
        // 直接 executeSearch 取消在途搜索并按当前关键词重搜（不记历史、不保留旧来源结果）。
        val keyword = _uiState.value.keyword.trim()
        if (keyword.isNotBlank()) executeSearch(keyword, recordHistory = false, keepResults = false)
    }

    fun searchWith(keyword: String, sourcesOverride: Set<AppSource>? = null) {
        sourceOverride = sourcesOverride
        _uiState.update { state ->
            state.copy(keyword = keyword, sources = sourcesOverride ?: state.sources)
        }
        runSearch()
    }

    fun runSearch() {
        val keyword = _uiState.value.keyword.trim()
        if (keyword.isBlank() || _uiState.value.loading) return
        executeSearch(keyword, recordHistory = true, keepResults = keyword == _uiState.value.activeKeyword)
    }

    private fun rerunActiveSearch() {
        val keyword = _uiState.value.activeKeyword
        if (keyword.isBlank()) return
        executeSearch(keyword, recordHistory = false, keepResults = false)
    }

    private fun executeSearch(keyword: String, recordHistory: Boolean, keepResults: Boolean) {
        searchJob?.cancel()
        _uiState.update {
            it.copy(
                loading = true,
                loadingMore = false,
                errorMessage = "",
                showNoResults = false,
                results = if (keepResults) it.results else emptyList(),
                activeKeyword = if (keepResults) it.activeKeyword else "",
                paging = if (keepResults) it.paging else emptyMap(),
            )
        }
        if (recordHistory) {
            // 历史写入独立于 searchJob：清空搜索会取消 searchJob，不应连带丢掉刚搜过的词
            viewModelScope.launch {
                historyStore.add(keyword)
                reloadHistory()
            }
        }
        searchJob = viewModelScope.launch {
            val targetSources = sourceOverride ?: _uiState.value.sources
            fun cacheKey(src: AppSource) = if (src == AppSource.GITHUB) {
                "search_komi_v1:${updatePrefs.exactSearch.value}:$keyword"
            } else "search_v1:${src.token}:${updatePrefs.exactSearch.value}:${updatePrefs.googlePlayEngine.value}:$keyword"
            val fetched = LinkedHashMap<AppSource, Result<SearchPage>>()
            targetSources.forEach { src ->
                val cached = runCatchingCancellable { updatePrefs.readPageCache(cacheKey(src)) }.getOrNull()
                    ?.let(PageCacheCodec::decodeCategory)
                if (cached != null) fetched[src] = Result.success(SearchPage(cached.first, cached.second))
            }
            if (fetched.isNotEmpty()) {
                val restored = toItems(mergeApps(emptyList(), orderedApps(fetched, keyword)), emptyList())
                _uiState.update { it.copy(loading = false, results = withLatestInstalled(restored), activeKeyword = keyword, paging = pagingOf(fetched, targetSources.associateWith { 0 })) }
            }
            // 各来源独立刷新；失败时保留该来源的旧数据。
            val gate = Mutex()
            kotlinx.coroutines.coroutineScope {
                targetSources.forEach { src ->
                    launch {
                        // GitHub 仓库源：逐条上屏，不等到全部解析完
                        val incremental = runCatching { sources.searchIncremental(src, keyword, 0) }.getOrNull()
                        if (incremental != null) {
                            var incrementalLast: SearchPage? = null
                            try {
                                AppLog.measure("search.stream.${src.token}") {
                                    incremental.collect { page ->
                                        incrementalLast = page
                                        val snapshot: Map<AppSource, Result<SearchPage>> = gate.withLock {
                                            fetched[src] = Result.success(page)
                                            fetched.toMap()
                                        }
                                        val streamed = toItems(
                                            mergeApps(emptyList(), orderedApps(snapshot, keyword)),
                                            _uiState.value.results,
                                        )
                                        // 某来源先返回空不代表全局无结果：空流不提交，继续显示加载态，
                                        // 等所有来源跑完统一判定，避免 Google 还在飞就误报「没有结果」。
                                        if (streamed.isNotEmpty()) _uiState.update {
                                            it.copy(
                                                loading = false,
                                                results = withLatestInstalled(streamed),
                                                activeKeyword = keyword,
                                                paging = pagingOf(snapshot, pages = targetSources.associateWith { 0 }),
                                                showNoResults = false,
                                            )
                                        }
                                    }
                                }
                            incrementalLast?.let { page ->
                                runCatchingCancellable { updatePrefs.writePageCache(cacheKey(src), PageCacheCodec.encodeCategory(page.items, page.hasMore, 1)) }
                            }
                            } catch (error: kotlinx.coroutines.CancellationException) {
                                throw error
                            } catch (error: Throwable) {
                                gate.withLock { if (src !in fetched) fetched[src] = Result.failure(error) }
                            }
                            return@launch
                        }
                        val one = fetchPages(keyword, mapOf(src to 0))
                        one[src]?.getOrNull()?.let { page ->
                            runCatchingCancellable { updatePrefs.writePageCache(cacheKey(src), PageCacheCodec.encodeCategory(page.items, page.hasMore, 1)) }
                        }
                        val snapshot: Map<AppSource, Result<SearchPage>> = gate.withLock {
                            one.forEach { (source, result) -> if (result.isSuccess || source !in fetched) fetched[source] = result }
                            fetched.toMap()
                        }
                        if (snapshot.values.none { it.isSuccess }) return@launch
                        val streamed = toItems(mergeApps(emptyList(), orderedApps(snapshot, keyword)), emptyList())
                        // 同上：空流不提交，等所有来源跑完统一判定，别让快源空结果误报「没有结果」。
                        if (streamed.isNotEmpty()) _uiState.update {
                            it.copy(
                                loading = false,
                                results = withLatestInstalled(streamed),
                                activeKeyword = keyword,
                                paging = pagingOf(snapshot, pages = targetSources.associateWith { 0 }),
                                showNoResults = false,
                            )
                        }
                    }
                }
            }
            val all = fetched.toMap()
            // 单源故障不该挡住另一源的结果
            if (all.values.none { it.isSuccess }) {
                val failure = firstError(all)
                _uiState.update { it.copy(loading = false, errorMessage = failure?.message ?: "Search failed") }
                return@launch
            }
            var currentApps = mergeApps(emptyList(), orderedApps(all, keyword))
            var pagingNow = pagingOf(all, pages = targetSources.associateWith { 0 })
            var items = toItems(currentApps, emptyList())
            var fillAttempts = 0
            val fillDeadline = System.currentTimeMillis() + FillBudgetMs
            // 一屏铺满：精确搜索常常一页只命中 1~3 个，继续翻页补齐，别让首屏只有两三条
            while (
                items.size < MinItemsPerLoad &&
                fillAttempts < MaxFillPages &&
                System.currentTimeMillis() < fillDeadline &&
                pagingNow.values.any { it.hasMore }
            ) {
                fillAttempts++
                val nextPages = pagingNow.filterValues { it.hasMore }
                    .mapValues { (_, state) -> state.page + 1 }
                val more = fetchPages(keyword, nextPages)
                if (more.values.none { it.isSuccess }) break
                pagingNow = pagingNow + pagingOf(more, nextPages)
                val merged = mergeApps(currentApps, orderedApps(more, keyword))
                if (merged.size == currentApps.size) continue
                currentApps = merged
                items = toItems(currentApps, emptyList())
                _uiState.update {
                    it.copy(
                        loading = false,
                        results = withLatestInstalled(items),
                        activeKeyword = keyword,
                        paging = pagingNow,
                    )
                }
            }
            _uiState.update {
                it.copy(
                    loading = false,
                    results = withLatestInstalled(items),
                    activeKeyword = keyword,
                    paging = pagingNow,
                    showNoResults = items.isEmpty(),
                    searchEpoch = it.searchEpoch + 1,
                )
            }
        }
    }

    /**
     * Appends the next page(s), skipping all-duplicate pages so each trigger makes progress. Aborts if a
     * newer search supersedes this one (tracked by [SearchUiState.activeKeyword] + [SearchUiState.searchEpoch]).
     */
    fun loadMore() {
        val snapshot = _uiState.value
        if (snapshot.loading || snapshot.loadingMore || !snapshot.hasMore || snapshot.activeKeyword.isBlank()) return
        val baseKeyword = snapshot.activeKeyword
        val baseEpoch = snapshot.searchEpoch
        _uiState.update { it.copy(loadingMore = true) }
        viewModelScope.launch {
            fun superseded() = _uiState.value.let { it.activeKeyword != baseKeyword || it.searchEpoch != baseEpoch }
            var paging = snapshot.paging
            var addedCount = 0
            var failed = false
            var attempts = 0
            val loadDeadline = System.currentTimeMillis() + FillBudgetMs
            // 一次尽量铺满一屏：只要还没凑够 [MinItemsPerLoad] 条且还有更多页，就继续翻（受时间预算约束）
            while (addedCount < MinItemsPerLoad && attempts < MAX_PAGES_PER_LOAD &&
                System.currentTimeMillis() < loadDeadline &&
                paging.values.any { it.hasMore } && !superseded()
            ) {
                attempts++
                val nextPages = paging.filterValues { it.hasMore }.mapValues { (_, state) -> state.page + 1 }
                val fetched = fetchPages(baseKeyword, nextPages)
                if (fetched.values.none { it.isSuccess }) {
                    failed = true; break
                }
                // 失败的源保留原页码，下次触发重试
                paging = paging + pagingOf(fetched, nextPages)
                val incoming = orderedApps(fetched, baseKeyword)
                // Dedup + commit under the staleness guard: a superseded search flips it, so its page is dropped.
                val before = _uiState.value
                if (before.activeKeyword != baseKeyword || before.searchEpoch != baseEpoch) break
                val mergedApps = mergeApps(before.results.map { it.app }, incoming)
                addedCount += (mergedApps.size - before.results.size).coerceAtLeast(0)
                val resolved = toItems(mergedApps, before.results)
                val committedPaging = paging
                _uiState.update { state ->
                    if (state.activeKeyword != baseKeyword || state.searchEpoch != baseEpoch) state
                    else state.copy(results = withLatestInstalled(resolved), paging = committedPaging)
                }
            }
            val addedAny = addedCount > 0
            // Stop the spinner; keep hasMore on a transient failure (retry), else end pagination when no new items.
            _uiState.update { state ->
                when {
                    state.activeKeyword != baseKeyword || state.searchEpoch != baseEpoch -> state
                    addedAny || failed -> state.copy(loadingMore = false)
                    else -> state.copy(
                        loadingMore = false,
                        paging = state.paging.mapValues { (_, value) -> value.copy(hasMore = false) },
                    )
                }
            }
        }
    }

    /** 各源并发取指定页，单源异常收进 Result 交调用方判定；慢源超时返回空页不拖累其它源。 */
    private suspend fun fetchPages(keyword: String, pages: Map<AppSource, Int>): Map<AppSource, Result<SearchPage>> =
        coroutineScope {
            pages.map { (source, page) ->
                source to async {
                    val timeoutMs = timeoutFor(source)
                    runCatchingCancellable {
                        AppLog.measure("search.${source.token}") {
                            kotlinx.coroutines.withTimeoutOrNull(timeoutMs) {
                                searchSource(source, keyword, page)
                            } ?: throw IllegalStateException(
                                appStringOrNull("search_request_timeout", timeoutMs)
                                    ?: "搜索请求超时（${timeoutMs}ms）",
                            )
                        }
                    }
                }
            }.associate { (source, deferred) -> source to deferred.await() }
        }

    /**
     * 单个来源取一页。
     */
    private suspend fun searchSource(source: AppSource, keyword: String, page: Int): SearchPage =
        sources.search(source, keyword, page)

    /** 小米在前，再按关键词相关性排序 —— 相关的排前面，明显不相关的直接丢掉。 */
    private fun orderedApps(
        fetched: Map<AppSource, Result<SearchPage>>,
        keyword: String,
    ): List<MarketAppInfo> =
        // 按搜索来源优先级展平：高优先级来源的条目在前面（去重时同包名也由 mergeApps 取高优先级来源）
        rankByKeyword(
            fetched.keys.sortedBy(::searchSourceRank).flatMap { fetched[it]?.getOrNull()?.items.orEmpty() },
            keyword,
            exact = updatePrefs.exactSearch.value,
        )

    /** 精确搜索豁免的严格检索源：Google Play/LSPosed/GitLab/GitHub 返回的本就按关键词命中，别名/翻译不误杀。 */
    private val ExactSearchExemptSources = setOf(AppSource.GOOGLE, AppSource.LSPOSED, AppSource.GITLAB, AppSource.GITHUB)
    private val SOURCE_SEARCH_TIMEOUT_MS = 12_000L
    /** Google 首次搜索要现做分发器鉴权 + getItems 补图标 + 网页兜底，12 秒必然超时。 */
    private val GOOGLE_SEARCH_TIMEOUT_MS = 30_000L

    private fun timeoutFor(source: AppSource): Long =
        if (source == AppSource.GOOGLE) GOOGLE_SEARCH_TIMEOUT_MS else SOURCE_SEARCH_TIMEOUT_MS

    /**
     * 按关键词相关性排序 + 过滤掉明显不相关的条目。
     *
     * 小米/酷安这类商店的搜索是「猜你喜欢」式的，搜「微信」会带出一堆标题里根本没有「微信」
     * 的东西；Google Play 则是严格按关键词检索，所以只返回真正命中的。
     * 这里把两者拉齐：标题/副标题/包名至少有一处命中，否则丢弃。
     * 全部被丢时回退到原始顺序，避免关键词不在任何标题里时搜出一片空白。
     */
    private fun rankByKeyword(
        apps: List<MarketAppInfo>,
        keyword: String,
        exact: Boolean,
    ): List<MarketAppInfo> {
        val needle = keyword.trim().lowercase()
        if (needle.isEmpty()) return apps
        // 归一化：去空格/标点，「Chat GPT」「chat-gpt」都能命中「chatgpt」
        fun norm(s: String) = s.lowercase().filter { it.isLetterOrDigit() }
        val key = norm(needle)
        if (key.isEmpty()) return apps
        fun score(app: MarketAppInfo): Int {
            val name = norm(app.displayName)
            val pkg = norm(app.packageName)
            val publisher = norm(app.publisherName)
            // 只在精确搜索时给 Google 放宽：简介命中也算相关内容
            val summary = if (app.source == AppSource.GOOGLE) norm(app.summaryText) else ""
            return when {
                pkg == key || name == key -> 100
                name.startsWith(key) -> 80
                name.contains(key) -> 60
                pkg.contains(key) -> 40
                publisher.contains(key) -> 20
                summary.isNotEmpty() && summary.contains(key) -> 30
                else -> 0
            }
        }
        val scored = apps.map { it to score(it) }
        // 精确搜索：只接受「名称/包名命中」（≥40 分）。发行商命中、以及原本豁免的严格检索源，
// 在用户主动开精确搜索时一并不放行——否则搜「微信」会被腾讯系应用和商店推荐位塞满。
        val base = if (exact) {
            // 精确搜索对所有来源生效（包括 Google Play）：Google 额外承认「简介命中」（30 分），
            // 因为它在网页结果里常把相关应用放在一起，标题未必直接含关键词。
            scored.filter { (app, s) ->
                s >= 40 || (app.source == AppSource.GOOGLE && s >= 30)
            }
        } else {
            scored
        }
        AppLog.log("SearchFilter: kw=$keyword exact=$exact ${scored.size} -> ${base.size} (dropped ${scored.size - base.size})")
        return base
            .sortedByDescending { it.second }
            .map { it.first }
    }

    private fun withLatestInstalled(items: List<SearchResultItem>): List<SearchResultItem> {
        val changes = installedChanges.value
        return items.map { item ->
            val change = changes[item.app.packageName] ?: return@map item
            val code = change.installedVersionCode ?: 0L
            val app = item.app.copy(installedVersionCode = code, installedVersionName = change.installedVersionName)
            item.copy(app = app, actionKind = searchActionKind(app, code))
        }
    }

    /** 把某个包的最新「已安装版本」写回搜索结果，并重算按钮动作（安装/更新/打开）。 */
    private fun applyInstalledState(
        packageName: String,
        installedVersionCode: Long,
        installedVersionName: String,
    ) {
        _uiState.update { state ->
            state.copy(
                results = state.results.map { item ->
                    if (item.app.packageName != packageName) {
                        item
                    } else {
                        val app = item.app.copy(
                            installedVersionCode = installedVersionCode,
                            installedVersionName = installedVersionName,
                        )
                        item.copy(
                            app = app,
                            actionKind = searchActionKind(app, installedVersionCode),
                        )
                    }
                },
            )
        }
    }

    private fun pagingOf(
        fetched: Map<AppSource, Result<SearchPage>>,
        pages: Map<AppSource, Int>,
    ): Map<AppSource, SourcePaging> = fetched.mapNotNull { (source, result) ->
        val page = result.getOrNull() ?: return@mapNotNull null
        source to SourcePaging(pages[source] ?: 0, page.hasMore)
    }.toMap()

    private fun firstError(fetched: Map<AppSource, Result<SearchPage>>): Throwable? =
        fetched.values.firstNotNullOfOrNull { it.exceptionOrNull() }

    /**
     * With multi-source display disabled, collapse same-package results and cross-source aliases
     * with the same normalized title; when both publishers are known, a longer corporate-name form is tolerated.
     */
    private fun mergeApps(existing: List<MarketAppInfo>, incoming: List<MarketAppInfo>): List<MarketAppInfo> {
        val showMultipleSources = updatePrefs.searchShowMultipleSources.value
        val preferHigherVersion = updatePrefs.searchPreferHigherVersion.value

        fun better(candidate: MarketAppInfo, current: MarketAppInfo): Boolean {
            if (preferHigherVersion && candidate.versionCode > 0 && current.versionCode > 0 && candidate.versionCode != current.versionCode) {
                return candidate.versionCode > current.versionCode
            }
            val byRank = searchSourceRank(candidate.source).compareTo(searchSourceRank(current.source))
            if (byRank != 0) return byRank < 0
            return candidate.versionCode > current.versionCode
        }
        fun key(app: MarketAppInfo): Pair<String, AppSource?> =
            app.packageName to if (showMultipleSources) app.source else null
        fun identityText(value: String): String = value.trim().lowercase().filter { it.isLetterOrDigit() }
        fun sameCrossSourceApp(left: MarketAppInfo, right: MarketAppInfo): Boolean {
            if (left.source == right.source) return false
            val leftName = identityText(left.displayName)
            if (leftName.isEmpty() || leftName != identityText(right.displayName)) return false
            val leftPublisher = identityText(left.publisherName)
            val rightPublisher = identityText(right.publisherName)
            return leftPublisher.isEmpty() || rightPublisher.isEmpty() ||
                leftPublisher == rightPublisher ||
                (minOf(leftPublisher.length, rightPublisher.length) >= 4 &&
                    (leftPublisher.contains(rightPublisher) || rightPublisher.contains(leftPublisher)))
        }

        val byPackage = LinkedHashMap<Pair<String, AppSource?>, MarketAppInfo>(existing.size + incoming.size)
        existing.forEach { byPackage[key(it)] = it }
        incoming.forEach { app ->
            val appKey = key(app)
            val current = byPackage[appKey]
            if (current == null || better(app, current)) byPackage[appKey] = app
        }
        val merged = byPackage.values.toList()
        if (showMultipleSources) {
            if (!preferHigherVersion) return merged
            val orderedByPackage = merged.groupBy { it.packageName }.mapValues { (_, apps) ->
                apps.sortedWith(compareByDescending<MarketAppInfo> { it.versionCode.coerceAtLeast(0L) }
                    .thenBy { searchSourceRank(it.source) }).iterator()
            }
            return merged.map { orderedByPackage.getValue(it.packageName).next() }
        }

        val collapsed = ArrayList<MarketAppInfo>(merged.size)
        merged.forEach { candidate ->
            val duplicateIndex = collapsed.indexOfFirst { current -> sameCrossSourceApp(current, candidate) }
            if (duplicateIndex < 0) {
                collapsed += candidate
            } else if (better(candidate, collapsed[duplicateIndex])) {
                collapsed[duplicateIndex] = candidate
            }
        }
        return collapsed
    }

    /** 来源在「搜索来源优先级」里的名次：越小越靠前；不在自定义优先级里的排在后面。 */
    private fun searchSourceRank(source: AppSource): Int {
        val priority = updatePrefs.searchSourcePriority.value
        val index = priority.indexOf(source)
        if (index >= 0) return index
        val default = AppSource.SearchSourceOptions.indexOf(source)
        return priority.size + if (default >= 0) default else AppSource.SearchSourceOptions.size
    }

    /** Resolves each app's install/update/open action off-main (cached PackageManager lookup). */
    private suspend fun toItems(
        apps: List<MarketAppInfo>,
        existing: List<SearchResultItem>,
    ): List<SearchResultItem> {
        if (apps.isEmpty()) return emptyList()
        val known = existing.associateBy { it.app.packageName to it.app.source }
        // 按包名和来源区分，避免同应用不同来源的结果互相覆盖
        val changed = apps.filter { known[it.packageName to it.source]?.app != it }
        if (changed.isEmpty()) return apps.mapNotNull { known[it.packageName to it.source] }
        val installed = packages.installedVersionCodes(changed.map { it.packageName })
        val resolved = changed.associate { app ->
            val cachedVersionCode = installed[app.packageName] ?: 0L
            val installedVersionCode = if (cachedVersionCode in 1 until app.versionCode) {
                packages.freshInstalledVersionCode(app.packageName) ?: cachedVersionCode
            } else cachedVersionCode
            val resolvedApp = app.copy(installedVersionCode = installedVersionCode)
            (app.packageName to app.source) to SearchResultItem(
                resolvedApp,
                searchActionKind(resolvedApp, installedVersionCode),
            )
        }
        return apps.mapNotNull { resolved[it.packageName to it.source] ?: known[it.packageName to it.source] }
    }

    private fun searchActionKind(app: MarketAppInfo, installedVersionCode: Long): AppActionKind =
        if (app.isReservation()) AppActionKind.RESERVE
        else if (installedVersionCode > 0L && app.isDownloadBlocked()) AppActionKind.OPEN
        else resolveActionKind(installedVersionCode, app.versionCode)

    fun removeHistory(keyword: String) {
        _uiState.update { it.copy(selectedHistory = null) }
        viewModelScope.launch {
            historyStore.remove(keyword)
            reloadHistory()
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            historyStore.clear()
            reloadHistory()
        }
    }

    fun onAction(item: SearchResultItem) {
        if (item.actionKind == AppActionKind.RESERVE) return
        if (item.actionKind == AppActionKind.OPEN) {
            // OPPO/三星/华为的 openLink 只是商店深链回退，不是已安装应用的启动目标
            val opened = if (item.app.source.capabilities.prefersOpenLinkLaunch) {
                packages.openLink(item.app.openLink) || packages.openApp(item.app.packageName)
            } else {
                packages.openApp(item.app.packageName) || packages.openLink(item.app.openLink)
            }
            if (!opened) {
                uiPlatform.showToast(item.app.displayName)
            }
            return
        }
        download(item.app, item.actionKind == AppActionKind.UPDATE)
    }

    fun download(app: MarketAppInfo, update: Boolean = false) {
        startDownload(app, update)
    }

    private fun startDownload(app: MarketAppInfo, update: Boolean) {
        if (app.isDownloadBlocked()) return
        downloads.prepareDownload(app)
        if (app.packageName in pendingDownloads) return
        val job = viewModelScope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
            try {
                runCatchingCancellable {
                    if (update) {
                        sources.downloadUpdateMeta(app.source, app)
                    } else {
                        sources.downloadMeta(app.source, app, _uiState.value.keyword)
                    }
                }
                    // 下载完成即自动安装
                    .onSuccess { downloads.start(it) }
                    .onFailure { uiPlatform.showToast(it.message ?: "Download failed") }
            } finally {
                pendingDownloads.remove(app.packageName)
            }
        }
        pendingDownloads[app.packageName] = job
        job.start()
    }

    fun cancelDownloadPreparation(packageName: String) {
        pendingDownloads[packageName]?.cancel()
    }

    fun installDownloaded(packageName: String) = downloads.install(packageName)
    fun cancelDownload(packageName: String) = downloads.cancel(packageName)
    fun clearDownload(packageName: String) = downloads.clear(packageName)

    private suspend fun reloadHistory() {
        val history = historyStore.load()
        _uiState.update { it.copy(history = history) }
    }
}