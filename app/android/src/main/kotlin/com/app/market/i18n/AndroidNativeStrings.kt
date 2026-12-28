package com.app.market.i18n

import android.content.Context
import android.content.res.Configuration
import androidx.annotation.StringRes
import java.util.Locale

/** Android 原生文案（通知/通道）与应用内语言同步所需的共享偏好。 */
internal object NativeAppLanguageStore {
    private const val PREFS = "app_language"
    private const val KEY = "language"

    fun set(context: Context, language: String) {
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY, language)
            .apply()
    }

    fun get(context: Context): String =
        context.applicationContext
            .getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, "")
            .orEmpty()
}

/**
 * 读取 Android 资源字符串并按应用内选择的语言取文案。
 * 未选择语言（空串）时沿用系统资源。
 */
internal fun Context.appString(@StringRes id: Int, vararg args: Any): String {
    val language = NativeAppLanguageStore.get(this)
    if (language.isBlank()) return getString(id, *args)
    val locale = Locale.forLanguageTag(language)
    val configuration = Configuration(resources.configuration).apply { setLocale(locale) }
    return createConfigurationContext(configuration).getString(id, *args)
}
