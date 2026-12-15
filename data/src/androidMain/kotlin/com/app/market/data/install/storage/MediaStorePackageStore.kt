package com.app.market.data.install.storage

import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import com.app.market.domain.model.install.InstallRequest
import com.app.market.domain.model.installer.SavedPackage
import com.app.market.domain.model.installer.SavedPackageArtifact
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.InputStream

internal class MediaStorePackageStore(
    private val context: Context,
    private val index: SavedPackageIndex,
    private val preferences: com.app.market.domain.repository.InstallerPreferencesRepository,
) {
    /** 单个 artifact 的成品文件名。 */
    fun displayName(request: InstallRequest, index: Int, sessionName: String): String =
        displayFileName(request, index, sessionName)

    suspend fun list(): List<SavedPackage> = withContext(Dispatchers.IO) {
        val valid = mutableListOf<SavedPackage>()
        index.all().forEach { saved ->
            if (saved.artifacts.all { canRead(Uri.parse(it.uri)) }) {
                valid += saved
            } else {
                index.remove(saved.id)
            }
        }
        valid.sortedByDescending { it.modifiedAt }
    }

    suspend fun get(id: String): SavedPackage? = withContext(Dispatchers.IO) {
        index.get(id)?.takeIf { saved -> saved.artifacts.all { canRead(Uri.parse(it.uri)) } }
    }

    /** 登记已经下载好的安装包：文件就在保存路径里，这里只写索引并让媒体库收录，不再复制。 */
    suspend fun registerDownloaded(request: InstallRequest, files: List<File?>) : SavedPackage? =
        withContext(Dispatchers.IO) {
            val downloaded = files.filterNotNull().filter { it.isFile }
            if (downloaded.isEmpty()) return@withContext null
            val artifacts = downloaded.map { file ->
                SavedPackageArtifact(Uri.fromFile(file).toString(), file.name, file.length())
            }
            val saved = SavedPackage(
                id = request.id,
                fileName = artifacts.first().fileName,
                packageName = request.packageName,
                displayName = request.displayName,
                versionName = request.versionName,
                versionCode = request.versionCode,
                size = artifacts.sumOf { it.size },
                modifiedAt = System.currentTimeMillis(),
                artifacts = artifacts,
                icon = request.icon,
                source = request.marketSource,
            )
            index.put(saved)
            runCatching {
                MediaScannerConnection.scanFile(
                    context,
                    downloaded.map { it.absolutePath }.toTypedArray(),
                    arrayOf(APK_MIME),
                    null,
                )
            }
            saved
        }

    suspend fun delete(id: String) = withContext(Dispatchers.IO) {
        val entries = index.all()
        val saved = entries.firstOrNull { it.id == id } ?: return@withContext
        // 不同来源另存到同一目录时可能同名，仍被其他记录引用的文件留到最后一份删除。
        val otherUris = entries.asSequence().filter { it.id != id }
            .flatMap { it.artifacts.asSequence() }.map { it.uri }.toSet()
        saved.artifacts.forEach { artifact ->
            if (artifact.uri !in otherUris) deleteUri(Uri.parse(artifact.uri))
        }
        index.remove(id)
        if (saved.artifacts.size > 1) {
            // 只处理这个 split 包的空目录，不能遍历删除用户保存路径中的其他空文件夹。
            val root = runCatching { File(preferences.packageSaveDirectory()) }.getOrNull() ?: return@withContext
            val path = Uri.parse(saved.artifacts.first().uri).path ?: return@withContext
            val dir = File(path).parentFile ?: return@withContext
            if (dir.parentFile == root && dir.isDirectory && dir.listFiles()?.isEmpty() == true) {
                runCatching { dir.delete() }
            }
        }
    }

    fun openInput(uri: String): InputStream {
        val parsed = Uri.parse(uri)
        return when (parsed.scheme) {
            "content" -> context.contentResolver.openInputStream(parsed)
                ?: error("Unable to open saved package: $uri")

            "file", null -> File(requireNotNull(parsed.path)).inputStream()
            else -> error("Unsupported saved package URI: $uri")
        }
    }

    /** 成品文件名：单包用「应用名-版本名」，split 包各自沿用自己的 split 名。 */
    private fun displayFileName(request: InstallRequest, index: Int, sessionName: String): String {
        if (request.artifacts.size > 1) return sanitizeFileName(sessionName).ensureApkSuffix()
        val version = request.versionName.ifBlank { request.versionCode.toString() }
        return sanitizeFileName("${request.displayName}-$version").ensureApkSuffix()
    }

    private fun canRead(uri: Uri): Boolean = runCatching {
        when (uri.scheme) {
            "content" -> context.contentResolver.openFileDescriptor(uri, "r")?.use { true } ?: false
            "file", null -> File(requireNotNull(uri.path)).isFile
            else -> false
        }
    }.getOrDefault(false)

    private fun deleteUri(uri: Uri) {
        val deleted = when (uri.scheme) {
            "content" -> context.contentResolver.delete(uri, null, null) > 0 || !canRead(uri)
            "file", null -> File(requireNotNull(uri.path)).let { !it.exists() || it.delete() }
            else -> false
        }
        check(deleted) { "删除安装包失败：${uri.lastPathSegment}" }
    }

    private fun sanitizeFileName(value: String): String =
        value.ifBlank { "package" }
            .replace(Regex("[\\\\/:*?\"<>|\\s]+"), "_")
            .trim('_')
            .ifBlank { "package" }

    private fun String.ensureApkSuffix(): String =
        if (endsWith(".apk", ignoreCase = true)) this else "$this.apk"

    private companion object {
        const val APK_MIME = "application/vnd.android.package-archive"
    }
}