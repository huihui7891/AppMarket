package com.app.market.data.platform

internal class DesktopThemePlatformPreferences : ThemePlatformPreferences {
    override val hasPreviousUse = java.io.File(System.getProperty("user.home"), ".app-market/config.properties").exists()
    override fun setPredictiveBackEnabled(enabled: Boolean) = Unit
}
