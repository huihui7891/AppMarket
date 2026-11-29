package com.app.market.domain.model.download

import com.app.market.domain.model.market.AppSource

/**
 * 下载任务的唯一身份。同一个包名下，不同来源、不同版本号是彼此独立的任务，
 * 下载管理要能同时显示（例如同一应用从 A 来源下 v1、从 B 来源下 v2）。
 *
 * source 统一为非空：未记录来源的旧任务按 [AppSource.XIAOMI] 兜底，
 * 保证 meta / state / 恢复出来的 record 三处算出的 key 完全一致。
 */
data class DownloadTaskKey(
    val packageName: String,
    val versionCode: Long,
    val source: AppSource = AppSource.XIAOMI,
)

val DownloadMeta.taskKey: DownloadTaskKey
    get() = DownloadTaskKey(packageName, versionCode, source)

val DownloadState.taskKey: DownloadTaskKey
    get() = DownloadTaskKey(packageName, versionCode, source ?: AppSource.XIAOMI)