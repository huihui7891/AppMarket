package com.app.market.domain.diagnostic

/**
 * 极轻量的运行期埋点。
 *
 * 由平台层（Android 的 CrashLogger）挂上 [sink] 后即可把任意界面事件落到崩溃日志，
 * 用于在拿不到 logcat 的环境里定位「点了没反应」这类问题。未挂 sink 时静默丢弃。
 */
object AppLog {
    /** 平台注入的实际写入器。 */
    var sink: ((String) -> Unit)? = null

    fun log(message: String) {
        sink?.invoke(message)
    }
}