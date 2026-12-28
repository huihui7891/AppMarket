package com.app.market.data.platform

internal interface ThemePlatformPreferences {
    val hasPreviousUse: Boolean get() = false
    fun setPredictiveBackEnabled(enabled: Boolean)
}
