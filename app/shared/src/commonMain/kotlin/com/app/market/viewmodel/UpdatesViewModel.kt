package com.app.market.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.app.market.domain.exception.InstalledPackagesUnavailableException
import com.app.market.domain.model.download.DownloadMeta
import com.app.market.domain.model.download.DownloadState
import com.app.market.domain.model.market.AppSource
import com.app.market.domain.model.market.MarketAppInfo
import com.app.market.domain.model.preference.HomePage
import com.app.market.domain.model.update.IgnoredUpdate
import com.app.market.domain.model.update.SelfUpdate
import com.app.market.domain.repository.DownloadRepository
import com.app.market.domain.repository.MarketSourceRepository
import com.app.market.domain.repository.PackageRepository
import com.app.market.domain.repository.SelfUpdateRepository
import com.app.market.domain.repository.UpdatePreferencesRepository
import com.app.market.platform.UiPlatform
import com.app.market.resources.Res
import com.app.market.resources.check_update_current
import com.app.market.resources.check_update_failed
import com.app.market.resources.update_available_title
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import misc.VersionInfo
import org.jetbrains.compose.resources.getString

/** 自更新行的虚拟 appId（自更新不来自任何市场源）。 */
internal const val SELF_UPDATE_APP_ID = -1L


@Immutable
data class UpdatesUiState(
    val loading: Boolean = false,
    val checkFailed: Boolean = false,
    val appListPermissionRequired: Boolean = false,
    /** 更新检查进度：已完成来源数 / 需检查来源数。total 为 0 表示无进度可报。 */
    val checkDone: Int = 0,
    val checkTotal: Int = 0,
    val showSystemUpdates: Boolean = true,
    val removeSearchAds: Boolean = false,
    val filterQuickGames: Boolean = false,
    val filterReservationApps: Boolean = false,
    val updates: List<MarketAppInfo> = emptyList(),
)

/** Raw (unfiltered) update-check result. The visible [UpdatesUiState] is derived from this + prefs. */
private data class RawUpdates(
    val loading: Boolean = false,
    val checkFailed: Boolean = false,
    val appListPermissionRequired: Boolean = false,
    /** 已完成来源数（含失败的来源：跑完就算一个）。 */
    val checkDone: Int = 0,
    /** 待检查来源总数；单源检查时为 1，「全部」时为支持更新的来源数。 */
    val checkTotal: Int = 0,
    val all: List<MarketAppInfo> = emptyList(),
    /** 自身新版本（AppMarket 自更新），作为普通更新行并入列表。 */
    val selfUpdate: MarketAppInfo? = null,
)

/** 自更新检查状态（更新列表里的 AppMarket 行）。 */
@Immutable
data class SelfUpdateUiState(
    val checking: Boolean = false,
    val update: SelfUpdate? = null,
)

class UpdatesViewModel(
    private val sources: MarketSourceRepository,
    private val prefs: UpdatePreferencesRepository,
    private val downloads: DownloadRepository,
    private val packages: PackageRepository,
    private val uiPlatform: UiPlatform,
    private val selfUpdateRepository: SelfUpdateRepository,
) : ViewModel() {

    // Seeded loading=true so Compose can request notification permission before the first live check
    // without flashing "no updates".
    private val _raw = MutableStateFlow(RawUpdates(loading = true))

    val downloadStates: StateFlow<Map<String, DownloadState>> = downloads.states

    // Separate flow (not in [uiState]) so the pager can read the seeded value synchronously.
    val homePage: StateFlow<HomePage> = prefs.homePage
    val searchSources: StateFlow<Set<AppSource>> = prefs.searchSources
    val todaySource: StateFlow<AppSource> = prefs.todaySource
    val commentSource: StateFlow<AppSource?> = prefs.commentSource
    val categorySource: StateFlow<AppSource> = prefs.categorySource
    val appCategorySource: StateFlow<AppSource> = prefs.appCategorySource
    val gameCategorySource: StateFlow<AppSource> = prefs.gameCategorySource
    val updateSource: StateFlow<AppSource?> = prefs.updateSource

    // App-detail display toggles; consumed by the detail screen, surfaced here for the settings UI.
    val showAppComments: StateFlow<Boolean> = prefs.showAppComments
    val showSameDeveloper: StateFlow<Boolean> = prefs.showSameDeveloper
    val showPromotions: StateFlow<Boolean> = prefs.showPromotions

    /** 进入应用时识别剪贴板中的商店链接。 */
    val detectClipboardLinks: StateFlow<Boolean> = prefs.detectClipboardLinks

    // 全局应用名精简开关；App 根部经 CompositionLocal 下发，这里仅供设置页读写。
    val stripAppNameSubtitle: StateFlow<Boolean> = prefs.stripAppNameSubtitle

    // Visible list = pure function of the raw result + preference flows; filtered off-main via flowOn.
    val uiState: StateFlow<UpdatesUiState> =
        combine(
            _raw,
            prefs.showSystemUpdates,
            prefs.removeSearchAds,
            combine(prefs.filterQuickGames, prefs.filterReservationApps) { games, reservations -> games to reservations },
            combine(prefs.permanentIgnores, prefs.onceIgnores) { permanent, once -> permanent to once },
        ) { raw, showSystem, removeAds, filters, ignores ->
            derive(raw, showSystem, removeAds, filters.first, filters.second, ignores.first, ignores.second)
        }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.Eagerly, UpdatesUiState(loading = true))

    private val pendingDownloads = mutableSetOf<String>()
    private var initialCheckStarted = false
    private var checkJob: kotlinx.coroutines.Job? = null
    /** 检查更新过程中收到安装完成事件的「包名 → 已装版本号」，用于剔除被来源结果重新带回来的条目。 */
    private val installedDuringCheck = mutableMapOf<String, Long>()
    /** 本轮检查因超时被跳过的来源；UI 消费后调 [clearSkippedSources] 复位。 */
    private val _skippedSources = MutableStateFlow<List<AppSource>>(emptyList())
    val skippedSources: StateFlow<List<AppSource>> = _skippedSources.asStateFlow()
    fun clearSkippedSources() { _skippedSources.value = emptyList() }

    /** 自更新检查状态（AppMarket 新版本行 / 关于页开关）。 */
    private val _selfUpdateState = MutableStateFlow(SelfUpdateUiState())
    val selfUpdateState: StateFlow<SelfUpdateUiState> = _selfUpdateState.asStateFlow()
    private var latestSelfUpdate: SelfUpdate? = null

    init {
        // Seed the last result for an instant warm launch — reconciled against the installed set so
        // out-of-band updates don't flash a stale row. Only while the live check hasn't returned yet.
        viewModelScope.launch {
            val selectedSource = prefs.updateSource.value
            // The legacy cache is Xiaomi-owned. Never show it while a non-Xiaomi update source is selected.
            val cached = if (selectedSource == AppSource.XIAOMI || selectedSource == null) {
                sources.loadReconciledCachedUpdates()
            } else {
                emptyList()
            }
            if (cached.isNotEmpty()) {
                _raw.update { if (it.all.isEmpty()) it.copy(all = cached) else it }
            }
        }
        viewModelScope.launch {
            packages.changes.collect { change ->
                val installedVersion = change.installedVersionCode ?: return@collect
                // 检查更新进行中时，来源结果会整体覆盖 all，把刚装好的项又带回来；
                // 登记已装版本，写入时统一剔除。
                installedDuringCheck[change.packageName] = installedVersion
                // 检查更新进行中时，来源结果会整体覆盖 all，把刚装好的项带回来；
                // 登记已装版本，写入时统一剔除。
                installedDuringCheck[change.packageName] = installedVersion
                _raw.update {
                    it.copy(
                        all = it.all.filterNot { app ->
                            app.packageName == change.packageName && installedVersion >= app.versionCode
                        },
                        selfUpdate = it.selfUpdate?.takeUnless { app ->
                            app.packageName == change.packageName && installedVersion >= app.versionCode
                        },
                    )
                }
            }
        }
        viewModelScope.launch {
            var activeSource = prefs.updateSource.value
            prefs.updateSource.collect { nextSource ->
                if (nextSource == activeSource) return@collect
                activeSource = nextSource
                // Source-owned IDs, refs and delta metadata cannot survive a source switch.
                _raw.value = RawUpdates(loading = initialCheckStarted)
                if (initialCheckStarted) runCheck()
            }
        }
    }

    fun setShowSystemUpdates(value: Boolean) = persist { prefs.setShowSystemUpdates(value) }
    fun setRemoveSearchAds(value: Boolean) = persist { prefs.setRemoveSearchAds(value) }
    fun setFilterQuickGames(value: Boolean) = persist { prefs.setFilterQuickGames(value) }
    fun setFilterReservationApps(value: Boolean) = persist { prefs.setFilterReservationApps(value) }
    fun setShowAppComments(value: Boolean) = persist { prefs.setShowAppComments(value) }
    fun setShowSameDeveloper(value: Boolean) = persist { prefs.setShowSameDeveloper(value) }
    fun setShowPromotions(value: Boolean) = persist { prefs.setShowPromotions(value) }
    fun setDetectClipboardLinks(value: Boolean) = persist { prefs.setDetectClipboardLinks(value) }
    fun setStripAppNameSubtitle(value: Boolean) = persist { prefs.setStripAppNameSubtitle(value) }
    fun setHomePage(value: HomePage) = persist { prefs.setHomePage(value) }

    /** 设置项「更新检查超时时间」（秒）。 */
    val checkTimeoutSeconds: StateFlow<Int> = prefs.checkTimeoutSeconds
    fun setCheckTimeoutSeconds(value: Int) = persist { prefs.setCheckTimeoutSeconds(value) }
    /** 单来源检查超时毫秒数；卡死的源超过该时长即跳过。 */
    private fun checkTimeoutMillis(): Long = prefs.checkTimeoutSeconds.value.coerceAtLeast(1) * 1000L

    /** 剔除已装版本已追平/超过目标版本的条目（检查更新进行中安装完成时，来源结果会把它重新带回来）。 */
    private fun dropAlreadyInstalled(apps: List<MarketAppInfo>): List<MarketAppInfo> =
        apps.filterNot { app ->
            val installed = installedDuringCheck[app.packageName] ?: return@filterNot false
            installed >= app.versionCode
        }
    fun setSearchSource(value: AppSource) = persist { prefs.setSearchSources(setOf(value)) }
    fun setCategorySource(value: AppSource) = persist { prefs.setCategorySource(value) }
    fun setAppCategorySource(value: AppSource) = persist { prefs.setAppCategorySource(value) }
    fun setGameCategorySource(value: AppSource) = persist { prefs.setGameCategorySource(value) }
    fun setTodaySource(value: AppSource) = persist { prefs.setTodaySource(value) }
    fun setCommentSource(value: AppSource?) = persist { prefs.setCommentSource(value) }
    fun setUpdateSource(value: AppSource?) = persist { prefs.setUpdateSource(value) }
    /** 更新页卡片来源角标（更新来源为「全部」时显示）。 */
    val showUpdateSource: StateFlow<Boolean> = prefs.showUpdateSource
    fun setShowUpdateSource(value: Boolean) = persist { prefs.setShowUpdateSource(value) }

    fun startInitialCheck() {
        if (initialCheckStarted) return
        initialCheckStarted = true
        runCheck()
        checkSelfUpdate(userInitiated = false)
    }

    private fun runCheck() {
        checkJob?.cancel()
        _raw.update {
            it.copy(
                loading = true,
                checkFailed = false,
                appListPermissionRequired = false,
                checkDone = 0,
                checkTotal = 0,
            )
        }
        checkJob = viewModelScope.launch {
            // 本轮检查因超时被跳过的来源，检查结束后统一提示
            val timedOut = mutableListOf<AppSource>()
            try {
                val selectedSource = prefs.updateSource.value
                var latestLiveUpdates: List<MarketAppInfo>? = null
                if (selectedSource == null) {
                    // 全部来源：并发检查，单源失败不拖垮整体，同一应用取最高版本号展示
                    val pendingSources = AppSource.UpdateSourceOptions
                    _raw.update { it.copy(checkTotal = pendingSources.size, checkDone = 0) }
                    val perSourceResults = mutableMapOf<AppSource, List<MarketAppInfo>>()
                    var succeededSources = 0
                    coroutineScope {
                        pendingSources.forEach { source ->
                            launch {
                                try {
                                    // 卡住的来源（lsposed / GitHub / GitLab 等自建源常见）不能拖住整体：
                                    // 超时即视为该源失败，进度条推进，最后统一提示哪几个源跳过了。
                                    withTimeoutOrNull(checkTimeoutMillis()) {
                                    sources.checkUpdatesFlow(source).collect { updates ->
                                        perSourceResults[source] = updates
                                        val merged = mergeHighestVersion(perSourceResults.values.flatten())
                                        latestLiveUpdates = merged
                                        _raw.update { current ->
                                            current.copy(
                                                all = dropAlreadyInstalled(preserveKnownDeltaSizes(current.all, merged)),
                                                appListPermissionRequired = false,
                                            )
                                        }
                                    }
                                    succeededSources++
                                    }
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: InstalledPackagesUnavailableException) {
                                    throw e
                                } catch (_: Throwable) {
                                    // 单个来源检查失败（网络/协议）不阻断其他来源
                                } finally {
                                    // 该来源跑完（成功或失败/超时）即推进进度条
                                    if (perSourceResults[source] == null) {
                                        synchronized(timedOut) { timedOut.add(source) }
                                    }
                                    _raw.update { current ->
                                        current.copy(checkDone = (current.checkDone + 1).coerceAtMost(current.checkTotal))
                                    }
                                }
                            }
                        }
                    }
                    if (succeededSources == 0) {
                        throw IllegalStateException("All update sources failed")
                    }
                } else {
                    _raw.update { it.copy(checkTotal = 1, checkDone = 0) }
                    try {
                        withTimeoutOrNull(checkTimeoutMillis()) {
                        sources.checkUpdatesFlow(selectedSource).collect { updates ->
                            latestLiveUpdates = updates
                            _raw.update { current ->
                                current.copy(
                                    all = dropAlreadyInstalled(preserveKnownDeltaSizes(current.all, updates)),
                                    appListPermissionRequired = false,
                                )
                            }
                        }
                        }
                    } finally {
                        if (latestLiveUpdates == null) {
                            synchronized(timedOut) { timedOut.add(selectedSource) }
                        }
                        _raw.update { current ->
                            current.copy(checkDone = (current.checkDone + 1).coerceAtMost(current.checkTotal))
                        }
                    }
                }
                val finalUpdates = latestLiveUpdates ?: _raw.value.all
                _raw.update {
                    it.copy(
                        loading = false,
                        checkFailed = false,
                        appListPermissionRequired = false,
                        all = finalUpdates,
                    )
                }
                // 空结果不覆盖缓存：市场接口偶发返回空时保住暖启动列表（已装上的行会在对账时被剔除），
                // 避免一次静默的空响应把更新列表“洗没”且重启后依然为空
                if ((selectedSource == AppSource.XIAOMI || selectedSource == null) && finalUpdates.isNotEmpty()) {
                    prefs.saveCachedUpdates(finalUpdates)
                }
                // 有来源因超时被跳过：提示用户（不阻断其他来源的检查结果）
                if (timedOut.isNotEmpty()) {
                    _skippedSources.value = timedOut.distinct()
                }
            } catch (_: InstalledPackagesUnavailableException) {
                _raw.update { it.copy(loading = false, checkFailed = false, appListPermissionRequired = true) }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                _raw.update { it.copy(loading = false, checkFailed = true, appListPermissionRequired = false) }
            }
        }
    }

    fun download(app: MarketAppInfo) {
        if (!pendingDownloads.add(app.packageName)) return
        viewModelScope.launch {
            try {
                if (app.appId == SELF_UPDATE_APP_ID) {
                    // 自更新：走与普通应用完全相同的下载/安装管道（进度、速度、取消、安装提示共享）
                    val update = latestSelfUpdate ?: return@launch
                    downloads.start(
                        DownloadMeta(
                            appId = SELF_UPDATE_APP_ID,
                            packageName = app.packageName,
                            displayName = app.displayName,
                            versionName = app.versionName,
                            versionCode = app.versionCode,
                            url = update.apkUrl,
                            size = app.apkSize,
                            changeLog = app.changeLog,
                            requestHeaders = selfUpdateRepository.authHeaders,
                        ),
                    )
                    return@launch
                }
                runCatchingCancellable {
                    sources.downloadUpdateMeta(app.source, app)
                }
                    .onSuccess { downloads.start(it) }
                    .onFailure { uiPlatform.showToast(it.message ?: "Download failed") }
            } finally {
                pendingDownloads.remove(app.packageName)
            }
        }
    }

    fun downloadAll(apps: List<MarketAppInfo>) {
        apps.forEach(::download)
    }
    /** 全部来源合并：同一应用取版本最高的一条（版本名优先，无法比较时回退 versionCode；下载元数据随胜出来源）。 */
    private fun mergeHighestVersion(apps: List<MarketAppInfo>): List<MarketAppInfo> =
        apps.groupBy(MarketAppInfo::packageName)
            .mapNotNull { (_, group) ->
                group.maxWithOrNull(Comparator { a, b ->
                    val byName = compareVersionNames(a.versionName, b.versionName)
                    if (byName != null && byName != 0) byName else a.versionCode.compareTo(b.versionCode)
                })
            }

    /** 版本名数字化分段：「2.1.13.5」→ [2,1,13,5]；无法解析返回 null。 */
    private fun versionNameSegments(name: String): List<Long>? {
        val runs = Regex("\\d+").findAll(name).toList()
        if (runs.isEmpty()) return null
        return runs.map { it.value.toLongOrNull() ?: return null }
    }

    /** 比较版本名：负=lhs 更旧，0=相当，正=lhs 更新；任一无法解析返回 null（调用方保守放行）。 */
    private fun compareVersionNames(lhs: String, rhs: String): Int? {
        val a = versionNameSegments(lhs) ?: return null
        val b = versionNameSegments(rhs) ?: return null
        val len = maxOf(a.size, b.size)
        for (i in 0 until len) {
            val diff = a.getOrElse(i) { 0L }.compareTo(b.getOrElse(i) { 0L })
            if (diff != 0) return diff
        }
        return 0
    }

    /** 关于页「检查更新」/启动自检：检查 AppMarket 自身新版本，命中后作为普通更新行并入更新列表。 */
    fun checkSelfUpdate(userInitiated: Boolean) {
        if (_selfUpdateState.value.checking) return
        viewModelScope.launch {
            _selfUpdateState.update { it.copy(checking = true) }
            val latest = try {
                selfUpdateRepository.latestRelease()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Throwable) {
                _selfUpdateState.update { it.copy(checking = false) }
                if (userInitiated) uiPlatform.showToast(getString(Res.string.check_update_failed))
                return@launch
            }
            val update = latest?.takeIf { isSelfUpdateNewer(it.tag) }
            latestSelfUpdate = update
            _selfUpdateState.update { it.copy(checking = false, update = update) }
            _raw.update { it.copy(selfUpdate = update?.toMarketApp()) }
            when {
                update != null && userInitiated ->
                    uiPlatform.showToast("${getString(Res.string.update_available_title)} ${update.tag}")
                update == null && userInitiated ->
                    uiPlatform.showToast(getString(Res.string.check_update_current))
            }
        }
    }

    /** 自身新版本折算为普通更新行，随其余更新共同展示/下载/安装。 */
    private fun SelfUpdate.toMarketApp(): MarketAppInfo = MarketAppInfo(
        appId = SELF_UPDATE_APP_ID,
        packageName = packages.selfPackageName,
        displayName = "AppMarket",
        publisherName = "",
        versionName = tag.removePrefix("v"),
        versionCode = versionCode,
        icon = "",
        apkSize = size,
        ratingScore = 0.0,
        changeLog = notes,
        installedVersionName = VersionInfo.VERSION_NAME,
        installedVersionCode = VersionInfo.VERSION_CODE.toLong(),
    )

    private fun isSelfUpdateNewer(tag: String): Boolean {
        val remote = parseSelfUpdateTag(tag) ?: return false
        // 用本机实际版本做基准，避免发版时漏改常量导致同版本反复推送
        val current = parseSelfUpdateTag(VersionInfo.VERSION_NAME) ?: return false
        for (index in remote.indices) {
            if (remote[index] != current[index]) return remote[index] > current[index]
        }
        return false
    }

    private fun parseSelfUpdateTag(tag: String): List<Int>? {
        val body = tag.trim().removePrefix("v")
        val numbers = body.substringBefore('-').split('.').map { it.toIntOrNull() ?: return null }
        if (numbers.size != 3) return null
        val suffix = body.substringAfter('-', "").removePrefix("mt").toIntOrNull() ?: 0
        return numbers + suffix
    }

    fun installDownloaded(packageName: String) = downloads.install(packageName)
    fun cancelDownload(packageName: String) = downloads.cancel(packageName)

    fun ignoreOnce(app: MarketAppInfo) = persist { prefs.ignoreOnce(app) }
    fun ignorePermanently(app: MarketAppInfo) = persist { prefs.ignorePermanently(app) }

    private fun persist(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    private fun derive(
        raw: RawUpdates,
        showSystem: Boolean,
        removeAds: Boolean,
        filterGames: Boolean,
        filterReservations: Boolean,
        permanent: List<IgnoredUpdate>,
        once: List<IgnoredUpdate>,
    ): UpdatesUiState {
        val visible = (listOfNotNull(raw.selfUpdate) + raw.all)
            .filter { showSystem || !it.isSystemApp }
            .filterNot { app ->
                // 市场脏数据防护：版本名低于本机已装的「更新」直接剔除（versionCode 跨源不可比，
                // 会出现 code 更大但版本名更旧的假更新，如 2.1.13.5 → 2.1.0）
                val installedName = app.installedVersionName
                installedName.isNotBlank() &&
                        (compareVersionNames(app.versionName, installedName) ?: 0) < 0
            }
            .filterNot { app ->
                permanent.any { it.packageName == app.packageName } ||
                        once.any { it.packageName == app.packageName && it.versionCode == app.versionCode }
            }
        return UpdatesUiState(
            loading = raw.loading,
            checkFailed = raw.checkFailed,
            appListPermissionRequired = raw.appListPermissionRequired,
            checkDone = raw.checkDone,
            checkTotal = raw.checkTotal,
            showSystemUpdates = showSystem,
            removeSearchAds = removeAds,
            filterQuickGames = filterGames,
            filterReservationApps = filterReservations,
            updates = visible,
        )
    }
}

internal fun mergeUpdateSources(
    primary: List<MarketAppInfo>,
    secondary: List<MarketAppInfo>,
): List<MarketAppInfo> {
    val merged = LinkedHashMap<String, MarketAppInfo>(primary.size + secondary.size)
    primary.forEach { merged[it.packageName] = it }
    secondary.forEach { incoming ->
        val current = merged[incoming.packageName]
        if (current == null || incoming.versionCode > current.versionCode) {
            merged[incoming.packageName] = incoming
        }
    }
    return merged.values.toList()
}

internal fun preserveKnownDeltaSizes(
    previous: List<MarketAppInfo>,
    incoming: List<MarketAppInfo>,
): List<MarketAppInfo> {
    if (incoming.isEmpty()) return incoming
    val sourceSafeIncoming = incoming.map { app ->
        // 三星商店的 deltaSize 语义不可信，展示阶段强制清零
        if (!app.source.capabilities.reportsDeltaSize && app.deltaSize != 0L) {
            app.copy(deltaSize = 0L)
        } else {
            app
        }
    }
    if (previous.isEmpty()) return sourceSafeIncoming
    val previousByPackage = previous.associateBy(MarketAppInfo::packageName)
    return sourceSafeIncoming.map { current ->
        val cached = previousByPackage[current.packageName] ?: return@map current
        val cachedDeltaSize = cached.deltaSize.takeIf { deltaSize ->
            current.deltaSize <= 0L &&
                    deltaSize > 0L &&
                    deltaSize < current.apkSize &&
                    cached.source == current.source &&
                    cached.versionCode == current.versionCode &&
                    cached.installedVersionCode == current.installedVersionCode &&
                    cached.apkSize == current.apkSize &&
                    cached.installedBaseApkPath == current.installedBaseApkPath &&
                    cached.installedSplits == current.installedSplits
        }
        if (cachedDeltaSize == null) current else current.copy(deltaSize = cachedDeltaSize)
    }
}
