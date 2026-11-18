package com.app.market.data.repository

import com.app.market.data.remote.google.GooglePlayApi
import com.app.market.data.remote.google.GoogleAppRecord
import com.app.market.domain.exception.MarketException
import com.app.market.domain.model.download.DownloadMeta
import com.app.market.domain.model.download.DownloadPart
import com.app.market.domain.model.market.AppComment
import com.app.market.domain.model.market.AppDetail
import com.app.market.domain.model.market.AppScreenshot
import com.app.market.domain.model.market.MarketAppInfo
import com.app.market.domain.model.market.ScreenshotOrientation
import com.app.market.domain.model.market.SearchPage
import com.app.market.domain.model.market.AppSource
import com.app.market.domain.repository.GooglePlayRepository
import com.app.market.domain.repository.InstalledPackagesRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.GlobalScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal class GooglePlayRepositoryImpl(
    private val api: GooglePlayApi,
    private val installedPackages: InstalledPackagesRepository,
) : GooglePlayRepository {
    override fun devicePropertiesSnapshot(): Map<String, String> =
        com.app.market.data.remote.google.GoogleDeviceProperties

    override fun currentGsfId(): String? = api.currentGsfId()
    override fun setGsfId(id: String) = api.setGsfId(id)

    override suspend fun resetGoogleIdentity() {
        api.resetSession()
        api.warmUp()
    }

    init {
        // 冷启动后台预建 Google 鉴权会话：首次搜索/更新免等握手
        GlobalScope.launch { runCatching { api.warmUp() } }
    }

    override suspend fun search(keyword: String, page: Int): SearchPage = withContext(Dispatchers.Default) {
        val items = api.search(keyword, page)
        SearchPage(items = items.map(::toMarketAppInfo), hasMore = items.isNotEmpty())
    }

    override suspend fun rankedApps(page: Int): SearchPage = withContext(Dispatchers.Default) {
        val items = api.topChart(page)
        SearchPage(items = items.map(::toMarketAppInfo), hasMore = items.size >= 20)
    }

    override suspend fun appDetail(packageName: String): AppDetail = withContext(Dispatchers.Default) {
        val record = retryGoogle("应用详情") { api.details(packageName) }
        val app = toMarketAppInfo(record)
        AppDetail(
            app = app,
            brief = record.subtitle.take(120),
            introduction = record.description,
            changeLog = record.recentChanges,
            category = "",
            ageClassification = "",
            downloadCount = record.downloadCountText.filter { it.isDigit() }.toLongOrNull() ?: 0L,
            registrationNum = "",
            updateTime = 0L,
            privacyUrl = "",
            screenshots = record.screenshots.map { AppScreenshot(it, ScreenshotOrientation.PORTRAIT) },
            commentCount = 0L,
            comments = emptyList<AppComment>(),
            sameDeveloperApps = emptyList(),
        )
    }

    override suspend fun downloadMeta(app: MarketAppInfo): DownloadMeta = withContext(Dispatchers.Default) {
        buildMeta(app)
    }

    override suspend fun downloadUpdateMeta(app: MarketAppInfo): DownloadMeta = downloadMeta(app)

    /**
     * Google Play 接口偶发 401（token 过期）/限流：统一重试（最多 3 次，间隔递增）。
     * [GooglePlayApi] 内部对 401 已有一次强制换 token 的自愈。
     */
    private suspend fun <T> retryGoogle(operation: String, block: suspend () -> T): T {
        var lastError: Exception? = null
        for (attempt in 1..3) {
            try {
                return block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                com.app.market.domain.diagnostic.AppLog.log(
                    "GoogleOp[$operation] attempt=$attempt fail: ${e::class.simpleName}: ${e.message}",
                )
                if (attempt < 3) delay(1000L * attempt)
            }
        }
        throw MarketException("Google Play${operation}多次重试仍失败：${lastError?.message ?: "未知错误"}", lastError)
    }

    override suspend fun checkUpdates(): List<MarketAppInfo> = withContext(Dispatchers.Default) {
        val installed = installedPackages.installed()
            .associate { it.packageName.lowercase() to it }
        if (installed.isEmpty()) return@withContext emptyList()
        // 已装应用动辄几百个，按 40 个一批分块请求。
        // 关键：这些批次必须并发 —— 串行时 8 批 × (请求 + 最多 2 次重试)
        // 叠加起来轻易超过更新检查的总超时，表现就是「Google 总是检查超时」。
        val fetched = coroutineScope {
            installed.keys
                .chunked(40)
                .map { chunk ->
                    async {
                        retryGoogle("更新检查") { api.getItems(chunk, fillSizes = false) }
                    }
                }
                .map { it.await() }
                .flatten()
        }
        // 同包名可能出现在多个批次里，按最大 versionCode 去重
        val byPackage = LinkedHashMap<String, GoogleAppRecord>()
        fetched.forEach { record ->
            val key = record.packageName.lowercase()
            val old = byPackage[key]
            if (old == null || record.versionCode > old.versionCode) byPackage[key] = record
        }
        // Google 自家应用（Google / Chrome / Play 服务这些）在 Play 上是按 ABI、按账号分批发布的：
        // 匿名批量接口偶尔只给出较低分支的 versionCode，而本机装的是更高分支，
        // 于是一比就被当成「已是最新版」。这几条改用登录通道的 details 再核一次，取更大的一边。
        val suspects = byPackage.values.filter { record ->
            val local = installed[record.packageName.lowercase()] ?: return@filter false
            needsVersionRecheck(record.packageName) && record.versionCode <= local.versionCode
        }
        if (suspects.isNotEmpty()) {
            // 条数少（十几条），限制并发避免把详情通道打到限流
            suspects.chunked(3).forEach { chunk ->
                val resolved = coroutineScope {
                    chunk.map { record ->
                        async {
                            runCatching { api.details(record.packageName) }.getOrNull()
                        }
                    }.awaitAll()
                }
                resolved.filterNotNull().forEach { detail ->
                    val key = detail.packageName.lowercase()
                    val old = byPackage[key]
                    if (old == null || detail.versionCode > old.versionCode) byPackage[key] = detail
                }
            }
        }
        val records = byPackage.values.toList()
        records
            .filter { record ->
                val local = installed[record.packageName.lowercase()] ?: return@filter false
                record.versionCode > local.versionCode
            }
            .map { record ->
                val local = installed[record.packageName.lowercase()]
                toMarketAppInfo(record).copy(
                    // 本机已装信息必须带上：更新页假更新剔除与「版本: x → y」显示都依赖它
                    installedVersionName = local?.versionName.orEmpty(),
                    installedVersionCode = local?.versionCode ?: 0L,
                    installedBaseApkPath = local?.baseApkPath.orEmpty(),
                    installedSplits = local?.splits ?: "0",
                    installedOldApkHash = local?.oldApkHash ?: "0",
                    isSystemApp = local?.isSystemApp ?: false,
                )
            }
            .sortedBy { it.displayName }
            // 体积只给真正有更新的几条补：delivery 一次请求，条数少不会拖慢检查
            .map { app ->
                if (app.apkSize > 0L) {
                    app
                } else {
                    val size = runCatching { api.delivery(app.packageName, app.versionCode).size }
                        .getOrDefault(0L)
                    if (size > 0L) app.copy(apkSize = size) else app
                }
            }
    }

    /**
     * 需要复核版本号的应用：这类在 Play 上按 ABI / 地区 / 账号多分支发布，
     * 匿名批量接口给出的 versionCode 可能低于本机所装分支，会被误判成「已是最新版」。
     */
    private fun needsVersionRecheck(packageName: String): Boolean {
        val pkg = packageName.lowercase()
        return pkg.startsWith("com.google.") ||
            pkg.startsWith("com.android.chrome") ||
            pkg.startsWith("com.android.vending") ||
            pkg.startsWith("com.android.gms") ||
            pkg.startsWith("com.twitter.android") ||
            pkg.startsWith("com.facebook.") ||
            pkg.startsWith("com.whatsapp") ||
            pkg.startsWith("com.instagram.android")
    }

    private suspend fun buildMeta(local: MarketAppInfo): DownloadMeta {
        val delivery = retryGoogle("下载地址获取") {
            api.delivery(local.packageName, local.versionCode)
        }
        // Google Play 按 ABI/DPI 分发 split APK：base + config.*，漏装任何一个都会
        // INSTALL_FAILED_MISSING_SPLIT。delivery 里的 splits 必须和 base 一起进 parts，
        // 安装侧会把全部 part 写进同一个 PackageInstaller session。
        val parts = buildList {
            add(DownloadPart("base", "base", delivery.url, delivery.size))
            delivery.splits.forEach { split ->
                add(DownloadPart(split.name, "split", split.url, split.size))
            }
        }
        return DownloadMeta(
            appId = local.appId,
            packageName = local.packageName,
            displayName = local.displayName,
            versionName = local.versionName,
            versionCode = local.versionCode,
            url = delivery.url,
            size = if (delivery.size > 0L) delivery.size else local.apkSize,
            parts = parts,
            installedBaseApkPath = local.installedBaseApkPath,
            icon = local.icon,
            changeLog = local.changeLog,
            // 不写 source 会落到默认值 XIAOMI，安装时 installer 会被写成小米商店
            source = AppSource.GOOGLE,
        )
    }
}

private fun toMarketAppInfo(record: GoogleAppRecord): MarketAppInfo = MarketAppInfo(
    appId = 0L,
    packageName = record.packageName,
    displayName = record.title,
    publisherName = record.publisher,
    versionName = record.versionString,
    versionCode = record.versionCode,
    icon = record.icon,
    apkSize = record.fileSize,
    ratingScore = record.ratingText.toDoubleOrNull() ?: 0.0,
    changeLog = record.recentChanges,
    summaryText = record.description.take(400),
    source = AppSource.GOOGLE,
    category = "",
    downloadCount = record.downloadCountText.filter { it.isDigit() }.toLongOrNull() ?: 0L,
)