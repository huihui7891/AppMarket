package com.app.market.data.platform

import android.content.Context

internal class AndroidThemePlatformPreferences(
    private val context: Context,
) : ThemePlatformPreferences {
    // Snapshot before the theme observer mirrors predictive back, even for its default value.
    override val hasPreviousUse = context.getSharedPreferences(
        ThemePlatformPreferenceContract.PREFERENCES_NAME, Context.MODE_PRIVATE,
    ).contains(ThemePlatformPreferenceContract.PREDICTIVE_BACK_KEY) || runCatching {
        val info = context.packageManager.getPackageInfo(context.packageName, 0)
        info.firstInstallTime != info.lastUpdateTime
    }.getOrDefault(true)

    override fun setPredictiveBackEnabled(enabled: Boolean) {
        context.getSharedPreferences(ThemePlatformPreferenceContract.PREFERENCES_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(ThemePlatformPreferenceContract.PREDICTIVE_BACK_KEY, enabled)
            .apply()
    }
}
