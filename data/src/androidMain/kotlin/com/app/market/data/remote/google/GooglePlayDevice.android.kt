package com.app.market.data.remote.google

import android.os.Build

/**
 * 本机 Build 字段：设置里把「Google Play 设备指纹来源」切成「本机」时，
 * 用这些值覆盖预置的 Pixel 9a 指纹（机型 / 系统版本决定 Play 下发的兼容集）。
 */
internal actual fun localDeviceBuildProperties(): Map<String, String> = buildMap {
    fun put(key: String, value: String?) {
        val v = value?.trim().orEmpty()
        if (v.isNotEmpty() && v != "unknown") put(key, v)
    }
    // 只替换「机型身份」，系统版本/SDK/硬件/屏幕等继续用预置值：
    // Play 的兼容集（Vending.version、Platforms、GL、屏幕）是按预置 Android 15 环境调过的，
    // 换成真机的 Android 16 会让 Vending 版本与平台不匹配，返回空结果或判为未收录。
    put("Build.BRAND", Build.BRAND)
    put("Build.MANUFACTURER", Build.MANUFACTURER)
    put("Build.MODEL", Build.MODEL)
    put("Build.DEVICE", Build.DEVICE)
    put("Build.PRODUCT", Build.PRODUCT)
    put("Build.ID", Build.ID)
    put("Build.FINGERPRINT", Build.FINGERPRINT)
    put("UserReadableName", "${Build.MANUFACTURER} ${Build.MODEL}".trim())
}