package com.app.market.data.repository

import com.app.market.data.remote.coolapk.CoolapkApi
import com.app.market.data.remote.coolapk.CoolapkAppRecord
import com.app.market.data.remote.coolapk.toMarketAppInfo
import com.app.market.domain.exception.MarketException
import com.app.market.domain.model.download.DownloadMeta
import com.app.market.domain.model.market.AppComments
import com.app.market.domain.model.market.AppDetail
import com.app.market.domain.model.market.AppComment
import com.app.market.domain.model.market.AppScreenshot
import com.app.market.domain.model.market.ScreenshotOrientation
import com.app.market.domain.model.market.MarketAppInfo
import com.app.market.domain.model.market.SearchPage
import com.app.market.domain.repository.CoolapkRepository
import com.app.market.domain.repository.InstalledPackagesRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

internal class CoolapkRepositoryImpl(
    private val api: CoolapkApi,
    private val installedPackages: InstalledPackagesRepository,
) : CoolapkRepository {
    // 同一匿名设备身份的下载解析串行执行，避免「全部更新」同时打详情/取址接口。
    private val downloadMutex = Mutex()

    override suspend fun search(keyword: String, page: Int): SearchPage = withContext(Dispatchers.Default) {
        val items = api.search(keyword, page + 1)
        SearchPage(items = items.map(CoolapkAppRecord::toMarketAppInfo), hasMore = items.isNotEmpty())
    }

    override suspend fun appComments(app: MarketAppInfo): AppComments {
        val items = api.comments(app.appId).map { AppComment(it.userName, it.content, it.score) }
        return AppComments(items, items.size.toLong())
    }

    override suspend fun appDetail(packageName: String): AppDetail = withContext(Dispatchers.Default) {
        val record = retryMarket("应用详情") { api.detail(packageName) }
        val app = record.toMarketAppInfo()
        AppDetail(
            app = app,
            brief = record.subtitle.ifBlank { record.description }.take(120),
            introduction = record.fullDescription.ifBlank { record.description },
            changeLog = record.changeLog.ifBlank { record.changeHistory },
            category = record.category,
            ageClassification = record.romVersion,
            downloadCount = record.downloadCount,
            registrationNum = record.beianNo,
            updateTime = 0L,
            privacyUrl = record.privacyUrl,
            screenshots = record.screenshots.map { AppScreenshot(it, ScreenshotOrientation.PORTRAIT) },
            commentCount = record.commentCount,
            comments = emptyList(),
            sameDeveloperApps = emptyList(),
        )
    }

    override suspend fun downloadMeta(app: MarketAppInfo): DownloadMeta = withContext(Dispatchers.Default) {
        downloadMutex.withLock {
            val record = retryMarket("应用详情") { api.detail(app.packageName) }
            buildMeta(record.toMarketAppInfo().copy(installedBaseApkPath = app.installedBaseApkPath))
        }
    }

    /** 接口/网络异常最多重试 3 次；取消立即向上传递，等待串行取址的任务不占用请求。 */
    private suspend fun <T> retryMarket(operation: String, block: suspend () -> T): T {
        var lastError: Exception? = null
        for (attempt in 1..3) {
            try {
                return block()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                lastError = e
                if (attempt < 3) delay(1000L * attempt)
            }
        }
        throw MarketException("酷安${operation}多次重试仍失败：${lastError?.message ?: "未知错误"}", lastError)
    }

    override suspend fun downloadUpdateMeta(app: MarketAppInfo): DownloadMeta = withContext(Dispatchers.Default) {
        downloadMutex.withLock {
            // checkUpdate 已给出取址所需的 ID/版本；详情可能为空或被限流，不能作为更新下载的前置条件。
            val resolved = if (app.appId > 0L && app.versionCode > 0L) {
                app
            } else {
                retryMarket("应用详情") { api.detail(app.packageName) }
                    .toMarketAppInfo().copy(installedBaseApkPath = app.installedBaseApkPath)
            }
            buildMeta(resolved)
        }
    }

    override suspend fun checkUpdates(): List<MarketAppInfo> = withContext(Dispatchers.Default) {
        val installed = installedPackages.installed()
            .associate { it.packageName.lowercase() to it }
        if (installed.isEmpty()) return@withContext emptyList()
        retryMarket("更新检查") {
            api.checkUpdates(installed.mapValues { (_, pkg) -> pkg.versionCode to pkg.oldApkHash })
        }.values
            .filter { record ->
                val local = installed[record.packageName.lowercase()] ?: return@filter false
                record.versionCode > local.versionCode
            }
            .map { record ->
                val local = installed[record.packageName.lowercase()]
                record.toMarketAppInfo().copy(
                    // 必须带上本机已装信息：缺了会显示「版本: - → x」，
                    // 且更新页的假更新剔除（版本名/版本号比对）会全部失效
                    installedVersionName = local?.versionName.orEmpty(),
                    installedVersionCode = local?.versionCode ?: 0L,
                    installedBaseApkPath = local?.baseApkPath.orEmpty(),
                    installedSplits = local?.splits ?: "0",
                    installedOldApkHash = local?.oldApkHash ?: "0",
                    isSystemApp = local?.isSystemApp ?: false,
                )
            }
            .sortedBy { it.displayName }
    }

    private suspend fun buildMeta(app: MarketAppInfo): DownloadMeta {
        val url = retryMarket("下载地址获取") { api.downloadUrl(app.appId, app.packageName, app.versionCode) }
        if (url.isBlank()) throw MarketException("酷安未提供 ${app.displayName} 的下载地址")
        return DownloadMeta(
            appId = app.appId,
            packageName = app.packageName,
            displayName = app.displayName,
            versionName = app.versionName,
            versionCode = app.versionCode,
            url = url,
            size = app.apkSize,
            installedBaseApkPath = app.installedBaseApkPath,
            icon = app.icon,
            changeLog = app.changeLog,
        )
    }
}