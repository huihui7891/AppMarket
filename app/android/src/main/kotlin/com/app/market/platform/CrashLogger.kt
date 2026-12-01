package com.app.market.platform

import android.content.Context
import android.os.Process
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.Executors
/**
 * 崩溃与启动过程日志。
 *
 * 日志只写应用私有目录 files/appmarket.log（私有目录 File 直写可靠，不受 scoped storage 影响）。
 * 不往自定义安装包保存目录写文件，用户通过「日志分享」导出。
 */
object CrashLogger {
    private val lock = Any()
    private var appContext: Context? = null
    /** 日志主文件：应用私有目录下，只写这里。 */
    private var file: File? = null
    private val format = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)
    /** 截断/复制这类重 IO 全走后台单线程，绝不在主线程（尤其启动路径）上碰。 */
    private val ioExecutor = Executors.newSingleThreadExecutor { r -> Thread(r, "log-io") }

    /**
     * 日志开关：默认开，保证即使 Application 初始化阶段读设置的 runCatching 被跳过，
     * 日志也照常写（用户要的是日志可用）。setEnabled 由设置项在运行期校正。
     */
    @Volatile
    private var logActive: Boolean = true

    fun setEnabled(value: Boolean) {
        val wasActive = logActive
        logActive = value
        // 从关到开：补一条启动记录，并对齐文件大小/截断。
        if (value && !wasActive) {
            log("=== logging enabled pid=${Process.myPid()} ===")
            ioExecutor.execute {
                synchronized(lock) {
                    alignedBytesLocked()
                    enforceLimitLocked()
                }
            }
        }
    }

    /** 日志体积上限（字节）；0 = 不限制。超限截断旧内容，只保留尾部一半（最新日志）。 */
    @Volatile
    var maxBytes: Int = 1024 * 1024
    /** 已写字节估算（后台对齐一次真实大小；只用于触发限额检查，允许少量偏差）。 */
    @Volatile
    private var writtenBytes = 0L
    /** 单条消息长度上限：一条 StackOverflow 堆栈能写 30MB，必须掐头。 */
    private const val MESSAGE_CHAR_CAP = 8000
    /** 日志在应用私有 filesDir 根目录（与历史日志文件位置一致）。 */
    fun init(context: Context) {
        appContext = context.applicationContext
        val target = File(context.filesDir, "appmarket.log")
        file = target
        // 无条件先写一条启动记录：Application 初始化阶段读设置的 runCatching 可能整体跳过，
        // 导致 setEnabled 没被调用；这里直接落盘，保证日志文件一定存在、分享一定找得到。
        runCatching {
            target.parentFile?.mkdirs()
            target.appendText("${format.format(Date())} === process start pid=${Process.myPid()} ===\n")
            writtenBytes = target.length()
        }
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            log("FATAL on thread '${thread.name}': ${error.stackTraceToString()}")
            // 交给默认处理器，保留系统崩溃上报与进程终止语义
            System.exit(2)
        }
        com.app.market.domain.diagnostic.AppLog.sink = { log(it) }
    }

    fun log(message: String) {
        if (!logActive) return
        val capped =
            if (message.length > MESSAGE_CHAR_CAP) message.take(MESSAGE_CHAR_CAP) + "\n…[单条日志过长已截断]"
            else message
        val line = "${format.format(Date())} $capped\n"
        synchronized(lock) {
            runCatching {
                val target = file ?: return
                target.parentFile?.mkdirs()
                target.appendText(line)
                writtenBytes += line.length
                if (maxBytes > 0 && writtenBytes > maxBytes) {
                    ioExecutor.execute { synchronized(lock) { enforceLimitLocked() } }
                }
            }
        }
    }

    /** 按当前主文件长度对齐已写字节估算。 */
    private fun alignedBytesLocked() {
        writtenBytes = file?.length() ?: 0L
    }

    /** 超过体积上限时截断：丢掉旧的，保留最新的尾部一半。调用方须持有 [lock]。 */
    private fun enforceLimitLocked() {
        val limit = maxBytes
        if (limit <= 0 || writtenBytes <= limit) return
        val target = file ?: return
        val keep = (limit / 2).toLong().coerceAtLeast(8 * 1024)
        val tail = runCatching { target.inputStream().use { readTail(it, keep) } }.getOrNull() ?: return
        target.writeText("${format.format(Date())} === log truncated (over size limit) ===\n")
        target.appendBytes(tail)
        writtenBytes = keep
    }

    /** 流式读取尾部 [keep] 字节。 */
    private fun readTail(input: java.io.InputStream, keep: Long): ByteArray {
        val chunk = ByteArray(64 * 1024)
        var ring = ByteArray(0)
        while (true) {
            val n = input.read(chunk)
            if (n < 0) break
            val merged = ring + chunk.copyOfRange(0, n)
            ring = if (merged.size <= keep) {
                merged
            } else {
                merged.copyOfRange(merged.size - keep.toInt(), merged.size)
            }
        }
        return ring
    }

}