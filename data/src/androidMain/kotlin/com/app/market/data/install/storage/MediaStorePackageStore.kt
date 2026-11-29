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
        val saved = index.get(id) ?: return@withContext
        saved.artifacts.forEach { artifact -> deleteUri(Uri.parse(artifact.uri)) }
        index.remove(id)
        cleanupEmptyDirs()
    }

    /** 清掉保存路径下已经空了的子目录（split APK 分组目录在包删除后留空壳）。 */
    private suspend fun cleanupEmptyDirs() {
        val root = runCatching { File(preferences.packageSaveDirectory()) }.getOrNull() ?: return
        root.listFiles()?.forEach { dir ->
            if (dir.isDirectory) {
                runCatching { if (dir.listFiles()?.isEmpty() == true) dir.delete() }
            }
        }
    }

    /** 清理索引中已安装版本的安装包。 */
    suspend fun sweepOrphans() = withContext(Dispatchers.IO) {
        if (!runCatching { preferences.deletePackageAfterInstall() }.getOrDefault(false)) {
            return@withContext Unit
        }
        runCatching { sweepInstalledPackages() }
        runCatching { cleanupEmptyDirs() }
    }

    /** 清理私有目录中版本不高于已安装版本的安装包。 */
    suspend fun sweepPrivateInstalledPackages() = withContext(Dispatchers.IO) {
        val root = File(context.filesDir, com.app.market.domain.repository.InstallerPreferencesRepository.PRIVATE_PACKAGE_SAVE_DIRECTORY).canonicalFile
        sweepInstalledPackages { saved ->
            saved.artifacts.isNotEmpty() && saved.artifacts.all { artifact ->
                val uri = Uri.parse(artifact.uri)
                if (uri.scheme != "file" && uri.scheme != null) false
                else runCatching {
                    val path = File(requireNotNull(uri.path)).canonicalFile.path
                    path.startsWith(root.path + File.separator)
                }.getOrDefault(false)
            }
        }
    }

    @Suppress("DEPRECATION")
    private suspend fun sweepInstalledPackages(
        include: (SavedPackage) -> Boolean = { true },
    ) {
        index.all().forEach { saved ->
            if (!include(saved)) return@forEach
            if (saved.versionCode <= 0L) return@forEach
            val installed = runCatching {
                val info = context.packageManager.getPackageInfo(saved.packageName, 0)
                if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                    info.longVersionCode
                } else {
                    info.versionCode.toLong()
                }
            }.getOrNull() ?: return@forEach
            if (installed >= saved.versionCode) delete(saved.id)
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
        when (uri.scheme) {
            "content" -> context.contentResolver.delete(uri, null, null)
            "file", null -> File(requireNotNull(uri.path)).delete()
        }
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