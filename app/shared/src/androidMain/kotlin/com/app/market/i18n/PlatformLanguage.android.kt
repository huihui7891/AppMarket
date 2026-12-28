package com.app.market.i18n

actual fun platformSystemLanguage(): String = java.util.Locale.getDefault().language

actual fun platformCountryName(countryCode: String, language: String): String? = runCatching {
    val target = java.util.Locale.forLanguageTag(language.ifBlank { "en" })
    val region = java.util.Locale.Builder().setRegion(countryCode.uppercase()).build()
    target.getDisplayCountry(region).takeIf { it.isNotBlank() && !it.equals(countryCode, ignoreCase = true) }
}.getOrNull()
