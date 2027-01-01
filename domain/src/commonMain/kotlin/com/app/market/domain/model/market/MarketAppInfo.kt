package com.app.market.domain.model.market

data class MarketAppInfo(
    val appId: Long,
    val packageName: String,
    val displayName: String,
    val publisherName: String,
    val versionName: String,
    val versionCode: Long,
    val icon: String,
    val apkSize: Long,
    val deltaSize: Long = 0L,
    val ratingScore: Double,
    val changeLog: String = "",
    val isSystemApp: Boolean = false,
    val openLink: String = "",
    val installedVersionName: String = "",
    val installedVersionCode: Long = 0L,
    val installedOldApkHash: String = "0",
    val installedBaseApkPath: String = "",
    val installedSplits: String = "0",
    val type: String = "",
    val isAd: Boolean = false,
    /** 服务端预约状态:0 未开放预约、1 可预约、2 已预约(对齐官方 AppSubscribeState)。 */
    val subscribeState: Int = 0,
    /** 服务端标记的"暂不可提供下载"原因(空串=可下载;vivo 的 problemSearchTips 等)。 */
    val downloadBlockReason: String = "",
    val source: AppSource = AppSource.XIAOMI,
    val category: String = "",
    val downloadCount: Long = 0L,
    /** 列表用的简介（LSPosed 模块仓库的 summary）。 */
    val summaryText: String = "",
    /** 列表用的更新时间文本，如「3天前」。 */
    val releaseTimeText: String = "",
    /** 本地真实应用名（PackageManager label）；显示层按「获取真实应用名」开关在它与 [displayName] 间即时选用。 */
    val localLabel: String = "",
) {
    // 这两家列表只给站内 ID，点击下载后才能取到真实包名。
    val needsPackageLookup: Boolean get() = when (source) {
        AppSource.KUAIBAO -> packageName.isBlank() || packageName == "kuaibao:$appId"
        AppSource.BOX7723 -> packageName == "com.box7723.app$appId"
        else -> false
    }

    val hasPackageName: Boolean get() = !needsPackageLookup && when (source) {
        AppSource.BOX4399 -> !packageName.startsWith("4399:")
        AppSource.BOX7723 -> !packageName.startsWith("7723:")
        else -> true
    }
}

fun MarketAppInfo.hasInstalledSplits(): Boolean =
    installedSplits.isNotBlank() && installedSplits != "0"

/** 预约期应用;带可下载版本的「预约+测试」类游戏不算,仍走下载。 */
fun MarketAppInfo.isReservation(): Boolean = subscribeState > 0 && versionCode <= 0L

/** 服务端禁止下载的应用(problemLevel 非 0 / downloadDisable 等),UI 应禁用下载点击。 */
fun MarketAppInfo.isDownloadBlocked(): Boolean = downloadBlockReason.isNotBlank() || (!hasPackageName && !needsPackageLookup)

/** 搜索先排除非安装包和明确不可下载的结果；预约项由独立开关决定。 */
fun MarketAppInfo.isHiddenFromSearch(filterQuickGames: Boolean, filterReservations: Boolean): Boolean = when {
    type.equals("miniProgram", true) || type.equals("miniGame", true) -> true
    filterQuickGames && (type.equals("quickGame", true) || type.equals("quickApp", true)) -> true
    isReservation() -> filterReservations
    else -> isDownloadBlocked()
}
