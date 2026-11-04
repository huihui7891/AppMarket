package com.app.market.data.repository

import com.app.market.data.remote.coolapk.CoolapkApi
import com.app.market.data.remote.coolapk.CoolapkAppRecord
import com.app.market.data.remote.coolapk.toMarketAppInfo
import com.app.market.domain.exception.MarketException
import com.app.market.domain.model.download.DownloadMeta
import com.app.market.domain.model.market.AppDetail
import com.app.market.domain.model.market.AppComment
import com.app.market.domain.model.market.AppScreenshot
import com.app.market.domain.model.market.ScreenshotOrientation
import com.app.market.domain.model.market.MarketAppInfo
import com.app.market.domain.model.market.SearchPage
import com.app.market.domain.repository.CoolapkRepository
import com.app.market.domain.repository.InstalledPackagesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

internal class CoolapkRepositoryImpl(
    private val api: CoolapkApi,
    private val installedPackages: InstalledPackagesRepository,
) : CoolapkRepository {

    override suspend fun search(keyword: String, page: Int): SearchPage = withContext(Dispatchers.Default) {
        val items = api.search(keyword, page + 1)
        SearchPage(items = items.map(CoolapkAppRecord::toMarketAppInfo), hasMore = items.isNotEmpty())
    }

    override suspend fun appDetail(packageName: String): AppDetail = withContext(Dispatchers.Default) {
        val record = api.detail(packageName)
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
            comments = runCatching {
                api.comments(record.appId).map {
                    AppComment(userName = it.userName, content = it.content, score = it.score)
                }
            }.getOrDefault(emptyList()),
            sameDeveloperApps = emptyList(),
        )
    }

    override suspend fun downloadMeta(app: MarketAppInfo): DownloadMeta = withContext(Dispatchers.Default) {
        val record = api.detail(app.packageName)
        buildMeta(record, app)
    }

    override suspend fun downloadUpdateMeta(app: MarketAppInfo): DownloadMeta = downloadMeta(app)

    override suspend fun checkUpdates(): List<MarketAppInfo> = withContext(Dispatchers.Default) {
        val installed = installedPackages.installed()
            .associate { it.packageName.lowercase() to it.versionCode }
        if (installed.isEmpty()) return@withContext emptyList()
        api.checkUpdates(installed).values
            .filter { record ->
                val local = installed[record.packageName.lowercase()] ?: return@filter false
                record.versionCode > local
            }
            .map(CoolapkAppRecord::toMarketAppInfo)
            .sortedBy { it.displayName }
    }

    private suspend fun buildMeta(record: CoolapkAppRecord, local: MarketAppInfo): DownloadMeta {
        val url = api.downloadUrl(record)
        if (url.isBlank()) throw MarketException("酷安未提供 ${record.displayName} 的下载地址")
        return DownloadMeta(
            appId = record.appId,
            packageName = record.packageName,
            displayName = record.displayName,
            versionName = record.versionName,
            versionCode = record.versionCode,
            url = url,
            size = record.apkSize,
            installedBaseApkPath = local.installedBaseApkPath,
            icon = record.icon,
            changeLog = record.changeLog,
        )
    }
}