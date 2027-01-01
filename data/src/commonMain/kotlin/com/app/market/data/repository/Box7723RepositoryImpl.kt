package com.app.market.data.repository

import com.app.market.data.remote.box7723.Box7723Api
import com.app.market.domain.model.download.DownloadMeta
import com.app.market.domain.model.market.AppComments
import com.app.market.domain.model.market.AppDetail
import com.app.market.domain.model.market.MarketAppInfo
import com.app.market.domain.model.market.SearchPage
import com.app.market.domain.repository.Box7723Repository
import com.app.market.domain.repository.InstalledPackagesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

internal class Box7723RepositoryImpl(
    private val api: Box7723Api,
    private val installedPackages: InstalledPackagesRepository,
) : Box7723Repository {

    // 详情页没有下载量，只复用近期搜索命中的同一站内 ID，不为单条详情再发搜索请求。
    private val recentCounts = MutableStateFlow<Map<Long, Long>>(emptyMap())

    override suspend fun search(keyword: String, page: Int): SearchPage = withContext(Dispatchers.Default) {
        val result = api.search(keyword, page)
        val counts = result.items.associate { it.appId to it.downloadCount }
        recentCounts.update { (counts + it.filterKeys { id -> id !in counts }).entries.take(100).associate { it.toPair() } }
        result
    }

    override suspend fun appDetail(appId: Long): AppDetail = withContext(Dispatchers.Default) {
        val detail = api.appDetail(appId)
        val count = recentCounts.value[appId] ?: detail.downloadCount
        val installed = runCatching {
            if (detail.app.hasPackageName) installedPackages.installedPackage(detail.app.packageName) else null
        }.getOrNull()
        val app = detail.app.copy(downloadCount = count)
        detail.copy(app = if (installed == null) app else app.withInstalled(installed), downloadCount = count)
    }

    override suspend fun appComments(appId: Long): AppComments = api.appComments(appId)

    override suspend fun downloadMeta(app: MarketAppInfo): DownloadMeta = withContext(Dispatchers.Default) {
        api.downloadMeta(app)
    }
}

private fun MarketAppInfo.withInstalled(installed: com.app.market.domain.model.installed.InstalledPackage): MarketAppInfo = copy(
    isSystemApp = installed.isSystemApp,
    installedVersionName = installed.versionName,
    installedVersionCode = installed.versionCode,
    installedOldApkHash = installed.oldApkHash,
    installedBaseApkPath = installed.baseApkPath,
    installedSplits = installed.splits,
)
