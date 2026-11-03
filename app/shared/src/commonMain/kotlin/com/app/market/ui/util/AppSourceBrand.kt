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
}
