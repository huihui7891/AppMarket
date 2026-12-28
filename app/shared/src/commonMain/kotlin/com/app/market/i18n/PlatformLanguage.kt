package com.app.market.i18n

/** 按应用内语言返回国家/地区的显示名；无法解析时返回 null。 */
expect fun platformCountryName(countryCode: String, language: String): String?
