package com.app.market.domain.model.market

/** 搜索结果来源。[MarketAppInfo.appId] 语义随来源而变，均为对应商店的站内应用 id。 */
enum class AppSource(val token: String, val capabilities: SourceCapabilities) {
    XIAOMI(
        "xiaomi",
        SourceCapabilities(
            supportsComments = true,
            supportsSameDeveloperApps = true,
            prefersOpenLinkLaunch = true,
            reportsDeltaSize = true,
            supportsTodayFeed = true,
            todayFullCoverOverlay = true,
            supportsUpdates = true,
            supportsSearchAdsFilter = true,
            supportsQuickAppFilter = true,
            supportsReservationFilter = true,
            supportsPromotions = true,
        ),
    ),
    VIVO(
        "vivo",
        SourceCapabilities(
            supportsComments = false,
            supportsSameDeveloperApps = false,
            prefersOpenLinkLaunch = true,
            reportsDeltaSize = true,
            supportsTodayFeed = true,
            todayFullCoverOverlay = false,
            supportsUpdates = true,
            supportsSearchAdsFilter = true,
        ),
    ),
    WANDOUJIA(
        "wandoujia",
        SourceCapabilities(
            supportsComments = false,
            supportsSameDeveloperApps = false,
            prefersOpenLinkLaunch = true,
            reportsDeltaSize = true,
            supportsTodayFeed = false,
            todayFullCoverOverlay = false,
            // 豌豆荚无原生更新元数据协议，更新下载与手动更新均回退小米，不提供独立更新来源
            supportsUpdates = false,
        ),
    ),
    OPPO(
        "oppo",
        SourceCapabilities(
            supportsComments = true,
            supportsSameDeveloperApps = true,
            prefersOpenLinkLaunch = false,
            reportsDeltaSize = true,
            supportsTodayFeed = true,
            todayFullCoverOverlay = false,
            supportsUpdates = true,
            supportsSearchAdsFilter = true,
        ),
    ),
    SAMSUNG(
        "samsung",
        SourceCapabilities(
            supportsComments = false,
            supportsSameDeveloperApps = false,
            prefersOpenLinkLaunch = false,
            reportsDeltaSize = false,
            supportsTodayFeed = false,
            todayFullCoverOverlay = false,
            supportsUpdates = true,
        ),
    ),
    HONOR(
        "honor",
        SourceCapabilities(
            supportsComments = false,
            supportsSameDeveloperApps = false,
            prefersOpenLinkLaunch = false,
            reportsDeltaSize = true,
            supportsTodayFeed = false,
            todayFullCoverOverlay = false,
            supportsUpdates = true,
            supportsSearchAdsFilter = true,
        ),
    ),
    HUAWEI(
        "huawei",
        SourceCapabilities(
            supportsComments = false,
            supportsSameDeveloperApps = false,
            prefersOpenLinkLaunch = false,
            reportsDeltaSize = true,
            supportsTodayFeed = false,
            todayFullCoverOverlay = false,
            supportsUpdates = true,
            supportsSearchAdsFilter = true,
        ),
    ),
    TAPTAP(
        "taptap",
        SourceCapabilities(
            supportsComments = false,
            supportsSameDeveloperApps = false,
            prefersOpenLinkLaunch = false,
            reportsDeltaSize = false,
            supportsDeltaUpdates = true,
            supportsTodayFeed = true,
            todayFullCoverOverlay = false,
            supportsUpdates = true,
        ),
    ),
    // Google Play：Aurora 分发器匿名鉴权 + fdfe（getItems 批量详情 / delivery 下载）
    GOOGLE(
        "google",
        SourceCapabilities(
            supportsComments = false,
            supportsSameDeveloperApps = false,
            prefersOpenLinkLaunch = false,
            reportsDeltaSize = false,
            supportsTodayFeed = false,
            todayFullCoverOverlay = false,
            supportsUpdates = true,
        ),
    ),
    COOLAPK(
        "coolapk",
        SourceCapabilities(
            supportsComments = false,
            supportsSameDeveloperApps = false,
            prefersOpenLinkLaunch = false,
            reportsDeltaSize = false,
            supportsTodayFeed = false,
            todayFullCoverOverlay = false,
            supportsUpdates = true,
        ),
    ),
    KUAIBAO(
        "kuaibao",
        SourceCapabilities(
            supportsComments = true,
            supportsSameDeveloperApps = false,
            prefersOpenLinkLaunch = false,
            reportsDeltaSize = false,
            // 好游快爆推荐流（KuaibaoApi.recommendations）可作今日页内容
            supportsTodayFeed = true,
            todayFullCoverOverlay = false,
            // 网页渠道不暴露版本号，无独立更新协议，更新下载与手动更新均回退小米
            supportsUpdates = false,
        ),
    ),
    APPCHINA(
        "appchina",
        SourceCapabilities(
            supportsComments = true,
            supportsSameDeveloperApps = false,
            prefersOpenLinkLaunch = false,
            reportsDeltaSize = false,
            supportsTodayFeed = false,
            todayFullCoverOverlay = false,
            // 无原生批量接口，逐包搜索应用汇搜索结果中的 versionCode 做更新比对
            supportsUpdates = true,
            supportsHistoricalVersions = true,
        ),
    ),
    TENCENT(
        "tencent",
        SourceCapabilities(
            supportsComments = true,
            supportsSameDeveloperApps = false,
            prefersOpenLinkLaunch = false,
            reportsDeltaSize = false,
            supportsTodayFeed = false,
            todayFullCoverOverlay = false,
            supportsUpdates = true,
        ),
    ),
    BOX7723(
        "7723",
        SourceCapabilities(
            supportsComments = false,
            supportsSameDeveloperApps = false,
            prefersOpenLinkLaunch = true,
            reportsDeltaSize = false,
            supportsTodayFeed = false,
            todayFullCoverOverlay = false,
            supportsUpdates = false,
        ),
    ),
    FDROID(
        "fdroid",
        SourceCapabilities(
            supportsComments = false,
            supportsSameDeveloperApps = false,
            prefersOpenLinkLaunch = false,
            reportsDeltaSize = false,
            supportsTodayFeed = false,
            todayFullCoverOverlay = false,
            // P2 起基于仓库索引（index-v2）做本地更新比对；仅推签名指纹兼容的条目
            supportsUpdates = true,
            supportsHistoricalVersions = true,
        ),
    ),
    IZZYONDROID(
        "izzyondroid",
        SourceCapabilities(
            supportsComments = false, supportsSameDeveloperApps = false,
            prefersOpenLinkLaunch = false, reportsDeltaSize = false,
            supportsTodayFeed = false, todayFullCoverOverlay = false,
            supportsUpdates = true, supportsHistoricalVersions = true,
        ),
    ),
    FDROID_TUNA(
        "fdroid_tuna",
        SourceCapabilities(
            supportsComments = false, supportsSameDeveloperApps = false,
            prefersOpenLinkLaunch = false, reportsDeltaSize = false,
            supportsTodayFeed = false, todayFullCoverOverlay = false,
            supportsUpdates = true, supportsHistoricalVersions = true,
        ),
    ),
    X360(
        "360",
        SourceCapabilities(
            // 移动版 /message/index 返回结构化评论数组；分页参数未暴露，单次取首屏
            supportsComments = true,
            supportsSameDeveloperApps = false,
            prefersOpenLinkLaunch = false,
            reportsDeltaSize = false,
            supportsTodayFeed = false,
            todayFullCoverOverlay = false,
            // 无批量更新协议，仅作为搜索/下载/评论来源
            supportsUpdates = false,
        ),
    ),

    // 手机乐园：网页端站内搜索 / 详情 / 下载直链
    SHOUDJI(
        "shouji",
        SourceCapabilities(
            // 评论接口位于 tj.shouji.com.cn，详情页未注入 objType/objID，评论不可用
            supportsComments = false,
            supportsSameDeveloperApps = false,
            prefersOpenLinkLaunch = false,
            reportsDeltaSize = false,
            supportsTodayFeed = false,
            todayFullCoverOverlay = false,
            supportsUpdates = false,
        ),
    ),

    // 安卓盒 apk.hais.pw：APK 归档站，多来源变体 + 官方历史版本直链，无评论
    HAIS(
        "hais",
        SourceCapabilities(
            supportsComments = false,
            supportsSameDeveloperApps = false,
            prefersOpenLinkLaunch = false,
            reportsDeltaSize = false,
            supportsTodayFeed = false,
            todayFullCoverOverlay = false,
            supportsUpdates = false,
            supportsHistoricalVersions = true,
        ),
    ),
    GITHUB(
        "github",
        SourceCapabilities(
            supportsComments = false, supportsSameDeveloperApps = false,
            prefersOpenLinkLaunch = false, reportsDeltaSize = false,
            supportsTodayFeed = false, todayFullCoverOverlay = false, supportsUpdates = true,
        ),
    ),
    LSPOSED(
        "lsposed",
        SourceCapabilities(
            supportsComments = false,
            supportsSameDeveloperApps = false,
            prefersOpenLinkLaunch = false,
            reportsDeltaSize = false,
            supportsTodayFeed = false,
            todayFullCoverOverlay = false,
            // 以 Xposed Module Repository 的正式版 Release 做更新比对
            supportsUpdates = true,
        ),
    ),

    GITLAB(
        "gitlab",
        SourceCapabilities(
            supportsComments = false, supportsSameDeveloperApps = false,
            prefersOpenLinkLaunch = false, reportsDeltaSize = false,
            supportsTodayFeed = false, todayFullCoverOverlay = false, supportsUpdates = true,
        ),
    ),
    ;

    companion object {
        val Default: Set<AppSource> = setOf(WANDOUJIA)
        /** 今日页内容来源默认值；须为声明了 [SourceCapabilities.supportsTodayFeed] 的源。 */
        val DefaultTodaySource: AppSource = XIAOMI
        /** 游戏 / 应用分区的内容来源默认值；其余来源无原生分区接口，会回退小米。 */
        val DefaultCategorySource: AppSource = XIAOMI
        /** 应用页来源默认值。 */
        val DefaultAppCategorySource: AppSource = XIAOMI
        /** 游戏页来源默认值。 */
        val DefaultGameCategorySource: AppSource = XIAOMI

        /** 评论来源默认值；null 表示「跟随应用来源」（回退小米） */
    val DefaultCommentSource: AppSource? = null

    /**
     * 附加来源：GitHub / GitLab 只作为「Release 下载 + 关联仓库更新检查」的能力存在，
     * 不在来源设置里给用户选择（列表太长了），但运行时链路完全保留。
     */
    val ExtraSources: Set<AppSource> = setOf(GITHUB, GITLAB)

    /** 已下架的来源：不再出现在搜索/更新来源选项里，枚举保留以便解析历史配置。 */
    val Disabled: Set<AppSource> = setOf(FDROID, IZZYONDROID, FDROID_TUNA, X360, HAIS, SHOUDJI)

    /** 提供原生分区内容的来源，仅这些值在分区来源设置中有意义。 */
    val CategorySources: List<AppSource> = listOf(XIAOMI, TAPTAP, HUAWEI, OPPO, GOOGLE)
/** 分区来源下拉的可选项。 */
    val CategorySourceOptions: List<AppSource> = CategorySources
    /** 评论来源下拉的可选项：提供评论接口的来源，null 表示「跟随应用来源」。 */
    val CommentSources: List<AppSource> = entries.filter { it.capabilities.supportsComments && it !in Disabled }

    /** 解析最终用于取评论的来源：优先取用户偏好，否则跟随应用来源（不支持则回退小米）。 */
    fun effectiveCommentSource(preferred: AppSource?, app: AppSource): AppSource =
        preferred ?: if (app.capabilities.supportsComments) app else XIAOMI

    /** 搜索来源下拉的可选项：全量来源（含 HAIS 应用存档）减去已下架项。 */
    val SearchSourceOptions: List<AppSource> =
        entries.filterNot { it in Disabled || it in ExtraSources }
    /** 更新来源下拉的可选项。 */
    val UpdateSourceOptions: List<AppSource> =
        entries.filter { it.capabilities.supportsUpdates && it !in Disabled }
        /** 更新来源默认值；须为声明了 [SourceCapabilities.supportsUpdates] 的源。 */
        val DefaultUpdateSource: AppSource = XIAOMI

        fun parse(raw: String?): Set<AppSource> {
            if (raw.isNullOrBlank()) return Default
            // 旧版本允许多选；设置页改为单选后按枚举顺序保留第一个有效来源。
            val selected = entries.firstOrNull { source ->
                raw.split(',').any { it.trim() == source.token }
            }
            return selected?.let(::setOf) ?: Default
        }

        fun serialize(sources: Set<AppSource>): String =
            entries.filter { it in sources }.joinToString(",") { it.token }

        fun fromToken(raw: String?): AppSource? =
            entries.firstOrNull { it.token.equals(raw, ignoreCase = true) }
    }
}
