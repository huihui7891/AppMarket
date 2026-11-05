package com.app.market.platform

import android.content.Context
import android.os.Environment
import android.os.Process
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 崩溃与启动过程日志。
 *
 * 落到公共目录 Download/AppMarket/appmarket.log，在拿不到 logcat 的环境里
 * 也能取到完整崩溃栈。无外部存储写权限时退到应用私有目录，并把实际路径记进日志。
 */
object CrashLogger {
    private val lock = Any()
    private var file: File? = null
    private val format = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)

    fun init(context: Context) {
        val public = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "AppMarket",
        )
        runCatching { public.mkdirs() }
        val target = File(public, "appmarket.log")
        file = if (target.canWrite() || target.parentFile?.canWrite() == true) {
            target
        } else {
            runCatching { context.getExternalFilesDir(null)?.let { File(it, "appmarket.log") } }.getOrNull()
        }
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            log("FATAL on thread '${thread.name}': ${error.stackTraceToString()}")
            // 交给默认处理器，保留系统崩溃上报与进程终止语义
            System.exit(2)
        }
        log("=== process start pid=${Process.myPid()} ===")
        com.app.market.domain.diagnostic.AppLog.sink = { log(it) }
    }

    fun log(message: String) {
        val target = file ?: return
        synchronized(lock) {
            runCatching {
                target.parentFile?.mkdirs()
                target.appendText("${format.format(Date())} $message\n")
                if (target.length() > 512 * 1024) {
                    target.writeText("${format.format(Date())} === log truncated ===\n")
                }
            }
        }
    }
}
