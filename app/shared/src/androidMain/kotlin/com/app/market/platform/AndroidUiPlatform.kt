package com.app.market.platform

import android.content.ClipData
import android.content.ComponentName
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.provider.Settings
import androidx.core.content.FileProvider
import android.widget.Toast
import com.app.market.domain.repository.InstallerPreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlin.coroutines.resume
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

class AndroidUiPlatform(
    private val context: Context,
    private val permissions: AndroidPermissionCoordinator,
    private val saveLocations: AndroidSaveLocationCoordinator,
    private val installerPreferences: InstallerPreferencesRepository,
) : UiPlatform {
    override val packageInstallationSupported: Boolean = true

    override fun shareText(text: String): ShareResult {
        val send = Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_TEXT, text)
        val chooser = Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return if (runCatching { context.startActivity(chooser) }.isSuccess) ShareResult.Shared else ShareResult.Failed
    }

    override fun copyText(text: String): Boolean = runCatching {
        val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
        clipboard.setPrimaryClip(ClipData.newPlainText(null, text))
        true
    }.getOrDefault(false)

    override suspend fun shareLogFile(): ShareResult = withContext(Dispatchers.IO) {
        runCatching {
            val custom = installerPreferences.customPackageSavePath()
            val logFile = if (custom) {
                File(installerPreferences.packageSaveDirectory(), "appmarket.log")
            } else {
                File(File(context.filesDir, InstallerPreferencesRepository.PRIVATE_LOG_DIRECTORY), "appmarket.log")
            }
            if (!logFile.isFile) return@runCatching ShareResult.Failed
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", logFile)
            val send = Intent(Intent.ACTION_SEND)
            send.type = "text/plain"
            send.putExtra(Intent.EXTRA_STREAM, uri)
            send.clipData = ClipData.newRawUri(null, uri)
            send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            val chooser = Intent.createChooser(send, null).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (runCatching { context.startActivity(chooser) }.isSuccess) ShareResult.Shared else ShareResult.Failed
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

    private fun saveImage(url: String, fileName: String): ImageSaveResult {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 15_000
            readTimeout = 30_000
            instanceFollowRedirects = true
        }
        try {
            connection.inputStream.use { input ->
                val mime = connection.contentType?.substringBefore(";")?.takeIf { it.startsWith("image/") } ?: "image/jpeg"
                val extension = imageExtension(url, mime)
                val displayName = "${sanitizeFileName(fileName)}.$extension"
                val resolver = context.contentResolver
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    val values = ContentValues().apply {
                        put(MediaStore.Images.Media.DISPLAY_NAME, displayName)
                        put(MediaStore.Images.Media.MIME_TYPE, mime)
                        put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Market")
                        put(MediaStore.Images.Media.IS_PENDING, 1)
                    }
                    val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                        ?: error("Unable to create image file")
                    try {
                        resolver.openOutputStream(uri)?.use { output -> input.copyTo(output) }
                            ?: error("Unable to write image file")
                        values.clear()
                        values.put(MediaStore.Images.Media.IS_PENDING, 0)
                        resolver.update(uri, values, null, null)
                    } catch (error: Throwable) {
                        runCatching { resolver.delete(uri, null, null) }
                        throw error
                    }
                } else {
                    val dir = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), "Market")
                    dir.mkdirs()
                    File(dir, displayName).outputStream().use { output -> input.copyTo(output) }
                }
            }
        } finally {
            connection.disconnect()
        }
        return ImageSaveResult.Saved
    }

    private fun sanitizeFileName(value: String): String =
        value.ifBlank { "image" }.replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_").trim('_').ifBlank { "image" }

    private fun imageExtension(url: String, mime: String): String {
        val fromUrl = url.substringBefore("?").substringAfterLast('.', "").lowercase()
        if (fromUrl in setOf("jpg", "jpeg", "png", "webp", "gif")) return if (fromUrl == "jpeg") "jpg" else fromUrl
        return when (mime) {
            "image/png" -> "png"
            "image/webp" -> "webp"
            "image/gif" -> "gif"
            else -> "jpg"
        }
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