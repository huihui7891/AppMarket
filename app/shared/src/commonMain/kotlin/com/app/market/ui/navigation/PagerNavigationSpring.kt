package com.app.market.ui.navigation

import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.spring
import androidx.compose.ui.unit.IntOffset
import top.yukonga.miuix.kmp.utils.PagerNavigationSpringSpec

/** 榜单的水平位移需要 IntOffset，弹簧参数跟随 Miuix 的翻页动画。 */
internal val PagerNavigationOffsetSpec: SpringSpec<IntOffset> = spring(
    stiffness = PagerNavigationSpringSpec.stiffness,
    dampingRatio = PagerNavigationSpringSpec.dampingRatio,
    visibilityThreshold = IntOffset(1, 1),
)