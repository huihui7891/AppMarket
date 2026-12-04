package com.app.market.platform

import android.content.Context
import android.graphics.Color
import android.os.Build
import android.provider.Settings
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import org.json.JSONObject

/** 系统取色配置所在的 secure 设置项与其中的种子色字段（Android 13 起可用）。 */
private const val OVERLAY_SETTING = "theme_customization_overlay_packages"
private const val SEED_FIELD = "android.theme.customization.system_palette"

@Composable
actual fun rememberSystemMonetSeed(): Long? {
    val context = LocalContext.current
    return remember(context) { readSystemSeedColor(context) }
}

/**
 * 系统当前正在用的取色种子色（壁纸或用户在系统主题里选的颜色）。
 * 优先读系统主题定制配置里显式给出的种子色；MIUI 等 ROM 不提供该字段，
 * 退回到系统调色板的 accent1 源色 —— 它的 tone 40 就是源色本身。
 */
private fun readSystemSeedColor(context: Context): Long? {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        readSeedFromOverlaySetting(context)?.let { return it }
    }
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        return runCatching {
            val argb = context.resources.getColor(android.R.color.system_accent1_400, context.theme)
            argb.toLong() and 0xFFFFFFFFL
        }.getOrNull()
    }
    return null
}

private fun readSeedFromOverlaySetting(context: Context): Long? = runCatching {
    val json = Settings.Secure.getString(context.contentResolver, OVERLAY_SETTING) ?: return null
    val hex = JSONObject(json).optString(SEED_FIELD, "")
    if (hex.isBlank()) return null
    val argb = Color.parseColor(if (hex.startsWith("#")) hex else "#$hex")
    argb.toLong() and 0xFFFFFFFFL
}.getOrNull()