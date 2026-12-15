package com.app.market.domain.repository

import com.app.market.domain.model.download.DownloadMeta
import com.app.market.domain.model.download.DownloadState
import com.app.market.domain.model.download.DownloadTaskKey
import com.app.market.domain.model.install.DeltaFallback
import com.app.market.domain.model.install.InstallUserAction
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow

interface DownloadRepository {
    val states: StateFlow<Map<String, DownloadState>>
    val taskStates: StateFlow<Map<DownloadTaskKey, DownloadState>>
    val installedPackages: SharedFlow<String>
    val deltaFallbacks: SharedFlow<DeltaFallback>
    val pendingUserAction: StateFlow<InstallUserAction?>
    fun prepareDownload(app: com.app.market.domain.model.market.MarketAppInfo) = Unit
    fun start(meta: DownloadMeta, installAfterDownload: Boolean = true, saveUri: String? = null)
    /** 续传已有系统下载或原始历史版本请求。其他任务由调用方刷新下载地址。 */
    suspend fun resumeExistingDownload(key: DownloadTaskKey): Boolean = false
    fun install(packageName: String)
    fun cancel(packageName: String)
    fun cancel(packageName: String, versionCode: Long)
    /** 按来源+版本精确暂停（同包同版本不同来源互不干扰）。 */
    fun cancel(key: DownloadTaskKey)
    fun clear(packageName: String)
    /** 只移除当前任务及其安装包，保留同包的其他版本和来源。 */
    fun clear(key: DownloadTaskKey)
    fun consumePendingUserAction()
}