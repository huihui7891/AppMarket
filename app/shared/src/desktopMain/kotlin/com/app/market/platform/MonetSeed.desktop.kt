package com.app.market.platform

import androidx.compose.runtime.Composable

/** 桌面端没有系统壁纸取色，返回 null。 */
@Composable
actual fun rememberSystemMonetSeed(): Long? = null
