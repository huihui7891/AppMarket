package com.app.market.platform

import androidx.compose.runtime.Composable

/**
 * 系统（壁纸）Monet 种子色，ARGB 打包成 Long；读不到或不支持的平台返回 null。
 */
@Composable
expect fun rememberSystemMonetSeed(): Long?
