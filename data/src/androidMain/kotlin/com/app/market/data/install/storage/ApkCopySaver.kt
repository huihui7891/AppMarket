package com.app.market.data.install.storage
import android.content.Context
import android.net.Uri
import android.os.Environment
import com.app.market.domain.diagnostic.AppLog
import com.app.market.domain.model.install.InstallRequest
import com.app.market.domain.repository.InstallerPreferencesRepository
import java.io.File

/**
 * 「另存应用安装包」：下载完成后把安装包副本写到用户指定文件夹，
 * 与「保存到 Download」（MediaStore）相互独立，专门用于把历史版本等安装包
 * 攒到自己选的目录。失败只记日志，不影响下载与安装。
 */
internal object ApkCopySaver {
    suspend fun save(
        context: Context,
        request: InstallRequest,
        staged: List<File?>,
        preferences: InstallerPreferencesRepository,
    ) {
        // 「另存」：任务带目标文档 uri（系统文件管理器所选位置）时直接写入，与开关/固定目录无关
        val saveUri = request.saveUri
        if (saveUri != null) {
            runCatching {
                val file = staged.firstOrNull { it?.isFile == true } ?: error("暂存文件缺失")
                // 单包另存时下载已直接写进系统占位文档（staged 就是目标文件），
                // 这里路径相同就跳过；反解不了 uri 的兜底场景才需要真正复制。
                val targetPath = uriToPath(context, Uri.parse(saveUri))
                if (targetPath != null && java.io.File(targetPath).canonicalFile == file.canonicalFile) {
                    AppLog.log("ApkCopy skip: save target is the staged file")
                    return@runCatching
                }
                val output = context.contentResolver.openOutputStream(Uri.parse(saveUri))
                    ?: error("无法打开目标位置")
                output.use { out -> file.inputStream().use { input -> input.copyTo(out) } }
                AppLog.log("ApkCopy saved to uri for ${request.packageName}")
            }.onFailure { error ->
                AppLog.log("ApkCopy saveUri fail ${request.packageName}: ${error.message}")
            }
            return
        }
        if (!preferences.apkCopyEnabled()) return
        val configured = preferences.apkCopyDirectory().trim()
        val dir = if (configured.isNotBlank()) {
            File(configured)
        } else {
            File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),
                "AppMarketPackages",
            )
        }
        runCatching {
            if (!dir.isDirectory && !dir.mkdirs()) {
                error("无法创建目录 ${dir.absolutePath}")
            }
            val baseName = sanitize("${request.displayName}-${request.versionName}(${request.versionCode})")
            request.artifacts.forEachIndexed { index, artifact ->
                val file = staged.getOrNull(index) ?: return@forEachIndexed
                if (!file.isFile) return@forEachIndexed
                val target = if (request.artifacts.size == 1) {
                    File(dir, "$baseName.apk")
                } else {
                    File(dir, "$baseName-${sanitize(artifact.name)}.apk")
                }
                // 同名副本已存在（同版本重复下载）时直接跳过，不覆盖
                if (target.exists()) return@forEachIndexed
                file.copyTo(target, overwrite = false)
                AppLog.log("ApkCopy saved ${target.absolutePath}")
            }
        }.onFailure { error ->
            AppLog.log("ApkCopy fail ${request.packageName}: ${error.message}")
        }
    }

    /** 把另存 uri 反解成实际文件；用于让下载直接写进系统已建好的占位文档。解析不了返回 null。 */
    internal fun saveTargetFile(context: Context, saveUri: String): File? =
        uriToPath(context, Uri.parse(saveUri))?.let(::File)

    /** 把另存 uri 反解为文件系统路径；解析不了返回 null（那就照常写 uri）。 */
    private fun uriToPath(context: Context, uri: Uri): String? = runCatching {
        when {
            uri.scheme == "file" -> uri.path
            uri.authority == "com.android.externalstorage.documents" -> {
                val docId = android.provider.DocumentsContract.getDocumentId(uri) ?: return@runCatching null
                val parts = docId.split(":", limit = 2)
                val rel = parts.getOrElse(1) { "" }
                val base = if (parts[0] == "primary") {
                    android.os.Environment.getExternalStorageDirectory().absolutePath
                } else {
                    "/storage/${parts[0]}"
                }
                if (rel.isEmpty()) base else "$base/$rel"
            }
            else -> null
        }
    }.getOrNull()

    private fun sanitize(value: String): String =
        value.replace(Regex("[\\\\/:*?\"<>|]"), "_").trim().ifBlank { "app" }
}