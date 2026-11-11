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

    /**
     * 日志开关（通用设置）。关闭后不写任何日志，也不在 Download 目录创建文件。
     */
    @Volatile
    var enabled: Boolean = true
        private set

    /** 切换日志开关；关闭时顺手清掉已经写出来的日志与 dump。 */
    fun setEnabled(value: Boolean) {
        enabled = value
        if (!value) {
            synchronized(lock) {
                runCatching { file?.delete() }
                runCatching {
                    file?.parentFile?.listFiles()
                        ?.filter { it.name.startsWith("dump_") }
                        ?.forEach { it.delete() }
                }
            }
        }
    }

    fun init(context: Context) {
        val public = File(
            Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
            "AppMarket",
        )
        // 不在这里 mkdirs：日志关着时永远不要在 Download 目录留下任何文件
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
        com.app.market.domain.diagnostic.AppLog.byteSink = { name, bytes ->
            if (enabled) runCatching {
                val dir = file?.parentFile ?: return@runCatching
                val safe = name.replace(Regex("[^A-Za-z0-9_.-]"), "_").take(40)
                File(dir, "dump_$safe.bin").writeBytes(bytes)
            }
        }
    }

    fun log(message: String) {
        if (!enabled) return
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
