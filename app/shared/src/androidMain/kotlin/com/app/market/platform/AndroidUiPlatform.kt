package com.app.market.platform

import android.content.ClipData
import android.content.ComponentName
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import androidx.core.content.FileProvider
import android.widget.Toast
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import java.io.File
import java.io.OutputStream
import coil3.BitmapImage
import coil3.SingletonImageLoader
import coil3.memory.MemoryCache
import io.ktor.client.HttpClient
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import io.ktor.utils.io.jvm.javaio.toInputStream

class AndroidUiPlatform(
    private val context: Context,
    private val permissions: AndroidPermissionCoordinator,
    private val saveLocations: AndroidSaveLocationCoordinator,
    private val http: HttpClient,
) : UiPlatform {
    override val packageInstallationSupported: Boolean = true

    override fun shareText(text: String): ShareResult {
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, text)
        val chooser = Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return if (runCatching { context.startActivity(chooser) }.isSuccess) ShareResult.Shared else ShareResult.Failed
    }

    override fun clipboardText(): String? {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        return clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.text?.toString()
    }

    override fun copyText(text: String): Boolean = runCatching {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(null, text))
        true
    }.getOrDefault(false)

    override suspend fun shareLogFile(): ShareResult = withContext(Dispatchers.IO) {
        runCatching {
            // 日志主文件在私有目录 files/appmarket.log，与 CrashLogger 一致。
            val logFile = File(context.filesDir, "appmarket.log")
            if (!logFile.isFile) return@runCatching ShareResult.Failed
            shareFile(logFile, "text/plain")
        }.getOrDefault(ShareResult.Failed)
    }

    private fun shareFile(file: File, mime: String): ShareResult {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val send = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(null, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        return ShareResult.Shared
    }

    override suspend fun shareImage(url: String): ShareResult = withContext(Dispatchers.IO) {
        runCatching {
            val dir = File(context.cacheDir, "shared_images").apply { mkdirs() }
            val cutoff = System.currentTimeMillis() - 24 * 60 * 60 * 1000L
            dir.listFiles()?.filter { it.lastModified() < cutoff }?.forEach { it.delete() }
            withImage(url) { mime, write ->
                val file = File.createTempFile("image-", ".${imageExtension(url, mime)}", dir)
                file.outputStream().use(write)
                shareFile(file, mime)
            }
        }.getOrDefault(ShareResult.Failed)
    }

    override suspend fun exportLogFile(fileName: String, content: String): String? =
        withContext(Dispatchers.IO) {
            runCatching {
                // 失败日志落到 Download/AppMarket/logs，用户直接从文件管理器取走
                val dir = File(
                    Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                    "AppMarket/logs",
                )
                dir.mkdirs()
                val file = File(dir, fileName)
                file.writeText(content)
                file.absolutePath
            }.getOrNull()
        }

    override fun showToast(message: String) {
        if (Looper.myLooper() == Looper.getMainLooper()) {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        } else {
            Handler(Looper.getMainLooper()).post {
                Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
            }
        }
    }

    override fun openAppSettings(): Boolean {
        val intent = Intent(
            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.fromParts("package", context.packageName, null),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return runCatching { context.startActivity(intent) }.isSuccess
    }

    override fun openUnknownSourcesSettings(): Boolean {
        val intent = Intent(
            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
            Uri.fromParts("package", context.packageName, null),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        if (runCatching { context.startActivity(intent) }.isSuccess) return true

        // Some vendor ROMs do not expose the per-app unknown-sources activity.
        // Keep the permission dialog useful by falling back to this app's settings.
        return openAppSettings()
    }

    override fun openInOtherAppStore(packageName: String): Boolean {
        if (packageName.isBlank()) return false
        val marketIntent = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("market://details?id=${Uri.encode(packageName)}"),
        )
        val targets = queryIntentActivities(marketIntent)
            .asSequence()
            .filter { it.activityInfo.packageName != context.packageName }
            .distinctBy { it.activityInfo.packageName to it.activityInfo.name }
            .map { target ->
                Intent(marketIntent)
                    .setComponent(ComponentName(target.activityInfo.packageName, target.activityInfo.name))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            }
            .toList()
        if (targets.isEmpty()) return false

        val launchIntent = if (targets.size == 1) {
            targets.single()
        } else {
            Intent.createChooser(targets.first(), null)
                .putExtra(Intent.EXTRA_INITIAL_INTENTS, targets.drop(1).toTypedArray())
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(launchIntent) }.isSuccess
    }

    override fun requestInstalledAppsPermission(onResult: (Boolean) -> Unit): Boolean =
        permissions.requestInstalledApps(onResult)

    override suspend fun pickSaveUri(fileName: String, mimeType: String): String? =
        suspendCancellableCoroutine { cont ->
            val started = saveLocations.pick(mimeType, fileName) { uri ->
                if (cont.isActive) cont.resume(uri)
            }
            if (!started && cont.isActive) cont.resume(null)
        }

    override suspend fun pickDirectoryPath(): String? =
        suspendCancellableCoroutine { cont ->
            val started = saveLocations.pickDirectory { path ->
                if (cont.isActive) cont.resume(path)
            }
            if (!started && cont.isActive) cont.resume(null)
        }
    override fun requestPostNotificationsPermission(onResult: () -> Unit): Boolean =
        permissions.requestNotifications(onResult)

    override suspend fun saveImageToPictures(url: String, fileName: String): ImageSaveResult =
        withContext(Dispatchers.IO) {
            runCatching { saveImage(url, fileName) }.getOrDefault(ImageSaveResult.Failed)
        }

    // 先复制 Coil 缓存的原始字节以保留动图和透明通道；仅有内存位图时导出 PNG。
    private suspend fun <T> withImage(url: String, consume: (String, (OutputStream) -> Unit) -> T): T {
        val loader = SingletonImageLoader.get(context)
        loader.diskCache?.openSnapshot(url)?.use { snapshot ->
            val file = snapshot.data.toFile()
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.path, bounds)
            val mime = bounds.outMimeType ?: if (url.substringBefore('?').endsWith(".svg", true)) "image/svg+xml" else null
            if (mime != null) return consume(mime) { output -> file.inputStream().use { it.copyTo(output) } }
        }
        val cached = loader.memoryCache?.get(MemoryCache.Key(url))?.image as? BitmapImage
        if (cached != null) return consume("image/png") { output ->
            check(cached.bitmap.compress(Bitmap.CompressFormat.PNG, 100, output))
        }
        return http.prepareGet(url).execute { response ->
            check(response.status.isSuccess())
            val mime = response.headers[HttpHeaders.ContentType]?.substringBefore(";")?.takeIf { it.startsWith("image/") } ?: "image/jpeg"
            response.bodyAsChannel().toInputStream().use { input ->
                consume(mime) { output -> input.copyTo(output) }
            }
        }
    }

    private suspend fun saveImage(url: String, fileName: String): ImageSaveResult = withImage(url) { mime, write ->
        val extension = imageExtension(url, mime)
        val displayName = "${sanitizeFileName(fileName)}.$extension"
        val resolver = context.contentResolver
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                put(MediaStore.Images.Media.MIME_TYPE, mime)
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/AppMarket")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("Unable to create image file")
            try {
                resolver.openOutputStream(uri)?.use(write)
                    ?: error("Unable to write image file")
                values.clear()
                values.put(MediaStore.Images.Media.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } catch (error: Throwable) {
                runCatching { resolver.delete(uri, null, null) }
                throw error
            }
        } else {
            val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "AppMarket")
            dir.mkdirs()
            File(dir, displayName).outputStream().use(write)
        }
        ImageSaveResult.Saved
    }

    private fun sanitizeFileName(value: String): String =
        value.ifBlank { "image" }.replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_").trim('_').ifBlank { "image" }

    private fun imageExtension(url: String, mime: String): String = when (mime) {
        "image/jpeg" -> "jpg"
        "image/svg+xml" -> "svg"
        else -> android.webkit.MimeTypeMap.getSingleton().getExtensionFromMimeType(mime)
            ?: url.substringBefore('?').substringAfterLast('.').lowercase().takeIf { it in setOf("png", "webp", "gif", "avif") }
            ?: "jpg"
    }

    private fun queryIntentActivities(intent: Intent): List<ResolveInfo> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.queryIntentActivities(
                intent,
                PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong()),
            )
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_DEFAULT_ONLY)
        }
}