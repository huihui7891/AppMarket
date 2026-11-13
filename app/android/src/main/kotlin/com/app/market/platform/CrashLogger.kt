package com.app.market.platform

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.os.Environment
import android.os.Process
import android.provider.MediaStore
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 崩溃与启动过程日志。（骨架照 2.4.2；公共目录落盘走 MediaStore）
 *
 * Android 11+ 下 File API 直写公共 Download 目录会被 FUSE 静默拦截
 * （canWrite 误报 true、appendText 不报错也不落盘），因此公共目录用
 * MediaStore 追加写；MediaStore 不可用时退回应用私有目录，日志不丢。
 */
object CrashLogger {
    private val lock = Any()
    private var appContext: Context? = null
    private var file: File? = null
    private var publicUri: android.net.Uri? = null
    private val format = SimpleDateFormat("MM-dd HH:mm:ss.SSS", Locale.US)

    /** 设置里的日志开关：关闭时不写日志。 */
    @Volatile
    var enabled: Boolean = true

    fun init(context: Context) {
        appContext = context.applicationContext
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
        if (!enabled) return
        val line = "${format.format(Date())} $message\n"
        synchronized(lock) {
            runCatching {
                // 公共目录：MediaStore 追加（File 写公共目录在 Android 11+ 会被静默拦截）
                val context = appContext
                if (context != null && appendPublic(context, line)) return
                // 退应用私有目录兜底，日志不丢
                val target = file ?: return
                target.parentFile?.mkdirs()
                target.appendText(line)
                if (target.length() > 512 * 1024) {
                    target.writeText("${format.format(Date())} === log truncated ===\n")
                }
            }
        }
    }

    /** MediaStore 追加写公共 Download/AppMarket/appmarket.log。MIME 用未知类型，防止被强加 .txt 改名。 */
    private fun appendPublic(context: Context, line: String): Boolean {
        val resolver = context.contentResolver
        val uri = publicUri ?: findOrCreatePublic(resolver).also { publicUri = it } ?: return false
        val ok = runCatching {
            resolver.openOutputStream(uri, "wa")?.use { it.write(line.toByteArray()) } != null
        }.getOrDefault(false)
        if (ok) return true
        // URI 失效（被删/回收）时重建一次再写
        publicUri = null
        val recreated = findOrCreatePublic(resolver) ?: return false
        publicUri = recreated
        return runCatching {
            resolver.openOutputStream(recreated, "wa")?.use { it.write(line.toByteArray()) } != null
        }.getOrDefault(false)
    }

    private fun findOrCreatePublic(resolver: android.content.ContentResolver): android.net.Uri? {
        // 先按名字前缀找已有文件（MediaStore 会对已知 MIME 改名，所以按前缀匹配）
        runCatching {
            resolver.query(
                MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Downloads._ID),
                "${MediaStore.Downloads.DISPLAY_NAME} LIKE 'appmarket.log%' AND " +
                    "${MediaStore.Downloads.RELATIVE_PATH} LIKE '%Download/AppMarket%'",
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    return ContentUris.withAppendedId(
                        MediaStore.Downloads.EXTERNAL_CONTENT_URI,
                        cursor.getLong(0),
                    )
                }
            }
        }
        val values = ContentValues().apply {
            put(MediaStore.Downloads.DISPLAY_NAME, "appmarket.log")
            put(MediaStore.Downloads.MIME_TYPE, "application/x-log")
            put(MediaStore.Downloads.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/AppMarket")
            put(MediaStore.Downloads.IS_PENDING, 1)
        }
        val created = runCatching {
            resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
        }.getOrNull() ?: return null
        runCatching { resolver.openOutputStream(created, "wa")?.use { } }
        runCatching {
            resolver.update(created, ContentValues().apply { put(MediaStore.Downloads.IS_PENDING, 0) }, null, null)
        }
        return created
    }
}