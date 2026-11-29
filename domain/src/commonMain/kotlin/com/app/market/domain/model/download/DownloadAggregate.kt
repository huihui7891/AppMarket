package com.app.market.domain.model.download

/**
 * 同一应用的多个历史版本同时下载时，把各版本任务状态聚合为一条「应用级」状态：
 * - 进度按包大小加权（无大小则算术平均），显示总进度而不是某一个版本；
 * - 速度求和、总大小求和；
 * - 相位取最活跃的（下载中 > 排队 > 安装中 > 等待确认 > 暂停 > 失败 > 已完成）；
 * - 版本名合并展示所选的多个版本。
 *
 * 用于详情页按钮：详情页本来就是「一个应用一条」，
 * 必须显示多版本总进度，而不是底层按包名覆盖后剩下的那一个版本。
 */
fun aggregateDownloadStates(states: Collection<DownloadState>): DownloadState? {
    val unique = states.distinctBy { it.taskKey }
    if (unique.isEmpty()) return null
    if (unique.size == 1) return unique.first()

    val base = unique.first()
    var weighted = 0.0
    var weightedSize = 0L
    var totalSize = 0L
    unique.forEach { st ->
        val size = st.apkSize.coerceAtLeast(0)
        totalSize += size
        if (st.progress != null) {
            weighted += st.progress!!.toDouble() * size
            weightedSize += size
        }
    }
    val progress = if (unique.all { it.progress != null }) {
        if (weightedSize > 0) (weighted / weightedSize).toFloat().coerceIn(0f, 100f)
        else unique.mapNotNull { it.progress }.average().toFloat().coerceIn(0f, 100f)
    } else null

    val phase = unique.map { it.phase }.minWithOrNull(PhasePriority) ?: base.phase
    val versionText = unique.joinToString("、") { it.versionName.ifBlank { it.versionCode.toString() } }
    return base.copy(
        progress = progress,
        apkSize = if (totalSize > 0) totalSize else base.apkSize,
        speedBps = unique.sumOf { it.speedBps.coerceAtLeast(0) },
        phase = phase,
        versionName = if (versionText.length <= 40) versionText else "多个版本（${unique.size}）",
        errorMessage = unique.firstOrNull { it.errorMessage.isNotBlank() }?.errorMessage.orEmpty(),
        savedPackageId = if (phase == DownloadPhase.DOWNLOADED) {
            unique.firstOrNull { !it.savedPackageId.isNullOrBlank() }?.savedPackageId
        } else base.savedPackageId,
    )
}

/** 越小越活跃：多个版本里只要有任何一个在下，整条就显示「下载中」。 */
private val PhasePriority = compareBy<DownloadPhase> {
    when (it) {
        DownloadPhase.DOWNLOADING -> 0
        DownloadPhase.QUEUED -> 1
        DownloadPhase.INSTALLING -> 2
        DownloadPhase.AWAITING_USER_ACTION -> 3
        DownloadPhase.PAUSED -> 4
        DownloadPhase.FAILED -> 5
        DownloadPhase.DOWNLOADED -> 6
    }
}

/**
 * 详情页按包名聚合：底层按包名聚合的 [byPackage] 保底（含已完成、被清理掉 task 的记录），
 * 再由按「来源+版本+包名」分任务的 [byTask] 派生覆盖同应用多版本，得到「一条 + 总进度」。
 */
fun mergedPackageDownloadStates(
    byPackage: Map<String, DownloadState>,
    byTask: Map<DownloadTaskKey, DownloadState>,
): Map<String, DownloadState> {
    val aggregated = byTask.values.groupBy { it.packageName }
        .mapValues { (_, list) -> aggregateDownloadStates(list) }
        .filterValues { it != null }
        .mapValues { it.value!! }
    return byPackage + aggregated
}

/**
 * 下载管理列表：直接用「来源+版本+包名」的 [DownloadTaskKey] 当 key，每个任务一行。
 * 同应用不同来源/不同版本天然是不同 key、显示成不同行，不需要另造字符串 ID。
 * [byPackage] 里没有对应任务的历史记录（已完成/恢复中）保底补一行。
 */
fun downloadRows(
    byPackage: Map<String, DownloadState>,
    byTask: Map<DownloadTaskKey, DownloadState>,
): Map<DownloadTaskKey, DownloadState> {
    val rows = LinkedHashMap<DownloadTaskKey, DownloadState>()
    rows.putAll(byTask)
    val packagesWithTask = byTask.values.mapTo(HashSet()) { it.packageName }
    byPackage.forEach { (pkg, st) ->
        if (pkg !in packagesWithTask) rows[st.taskKey] = st
    }
    return rows
}