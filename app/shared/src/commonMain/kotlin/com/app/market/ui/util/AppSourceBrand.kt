package com.app.market.ui.util

import androidx.compose.ui.graphics.Color
import com.app.market.domain.model.market.AppSource

/**
 * 来源品牌色：更新卡片「来源品牌化」底色用，取各商店标志性主色。
 * 实际使用时按比例混入卡片底色（见 UpdatesScreen），保证深浅主题下正文可读。
 */
fun appSourceBrandColor(source: AppSource): Color = when (source) {
    AppSource.XIAOMI -> Color(0xFFFF6900) // 小米橙
    AppSource.VIVO -> Color(0xFF415FFF) // vivo 蓝
    AppSource.WANDOUJIA -> Color(0xFF66BB44) // 豌豆荚绿
    AppSource.OPPO -> Color(0xFF00A651) // OPPO 绿
    AppSource.SAMSUNG -> Color(0xFF1428A0) // 三星蓝
    AppSource.HONOR -> Color(0xFF0A84FF) // 荣耀蓝
    AppSource.HUAWEI -> Color(0xFFC7000B) // 华为红
    AppSource.TAPTAP -> Color(0xFF28A8FF) // TapTap 蓝
    AppSource.COOLAPK -> Color(0xFF1AAD19) // 酷安绿
    AppSource.KUAIBAO -> Color(0xFFFF6A00) // 好游快爆橙
    AppSource.APPCHINA -> Color(0xFF00A0E9) // 应用汇蓝
    AppSource.TENCENT -> Color(0xFF00A4FF) // 应用宝蓝
    AppSource.BOX7723 -> Color(0xFF3EB575) // 7723 绿
    AppSource.FDROID -> Color(0xFF1976D2) // F-Droid 蓝
    AppSource.IZZYONDROID -> Color(0xFF00897B) // Izzy 青绿
    AppSource.FDROID_TUNA -> Color(0xFF64B5F6) // 清华镜像浅蓝
    AppSource.X360 -> Color(0xFF2BA24C) // 360 绿
    AppSource.SHOUDJI -> Color(0xFFE64A19) // 手机乐园橙红
    AppSource.HAIS -> Color(0xFF0097A7) // 海狮青
    AppSource.GITHUB -> Color(0xFF24292F) // GitHub 墨黑
    AppSource.LSPOSED -> Color(0xFFD32F2F) // LSPosed 红
    AppSource.GITLAB -> Color(0xFFFC6D26) // GitLab 橙
}

/** AppMarket 自更新卡片的水印名：不带来源，直接写品牌名。 */
const val APP_MARKET_LABEL = "AppMarket"

/** AppMarket 自更新卡片的主品牌色。 */
val AppMarketBrandColor = Color(0xFF3B82F6)

/** 自更新卡片底色：卡片底色 → 品牌色的横向渐变。 */
fun appMarketBrandBrush(
    base: Color,
): androidx.compose.ui.graphics.Brush =
    androidx.compose.ui.graphics.Brush.horizontalGradient(
        listOf(base, AppMarketBrandColor.copy(alpha = 0.22f)),
    )
