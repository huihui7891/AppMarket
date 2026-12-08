package com.app.market.data.install.storage

import android.content.Context
import com.app.market.data.install.InstallPipelineException
import com.app.market.domain.model.install.InstallFailureCode
import com.app.market.domain.model.install.InstallRequest
import com.app.market.domain.repository.InstallerPreferencesRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

/**
 * 下载落点。自定义保存路径打开时直接写用户选的目录，关闭时写应用私有目录（原 download_staging）。
 * 文件名带任务标记，下载完成后原地改名成成品，不再多存一份副本。
 */
internal class ArtifactStagingStore(
    private val context: Context,
    private val preferences: InstallerPreferencesRepository,
    private val systemDownloader: com.app.market.data.install.SystemDownloadManager,
) {
    /** 保存目录；不可写按存储错误直接失败。 */
    suspend fun directory(): File = directory(null)

    /** 该请求的保存目录：split 包在根目录下再套一层「包名-版本号」子目录。 */
    suspend fun directory(request: InstallRequest): File = directory(subPathOf(request))

    private suspend fun directory(subPath: String?): File = withContext(Dispatchers.IO) {
        val base = if (preferences.customPackageSavePath()) {
            File(preferences.packageSaveDirectory())
        } else {
            privateDirectory()
        }
        val target = if (subPath.isNullOrBlank()) base else File(base, subPath)
        if (!target.isDirectory && !target.mkdirs()) {
            throw InstallPipelineException(
                InstallFailureCode.STORAGE,
                "无法创建安装包保存目录：${target.absolutePath}",
            )
        }
        val probe = File(target, PROBE_NAME)
        // 只以写入成功判定：并发任务可能已抢先删掉探针，delete 返回 false 不代表目录不可写。
        // SD 卡挂载/权限就绪有延迟，失败不立即判死，小退避重试后再失败才报错。
        var writable = false
        for (attempt in 0 until WRITE_PROBE_ATTEMPTS) {
            if (attempt > 0) delay(WRITE_PROBE_RETRY_DELAY_MS)
            writable = runCatching {
                probe.writeBytes(ByteArray(0))
                runCatching { probe.delete() }
                true
            }.getOrDefault(false)
            if (writable) break
        }
        if (!writable) {
            throw InstallPipelineException(
                InstallFailureCode.STORAGE,
                "安装包保存目录不可写：${target.absolutePath}",
            )
        }
        target
    }

    /** 下载中的半成品：直接以 .apk 结尾（预创建、边下边写），靠任务标记与成品区分。 */
    fun partFile(directory: File, taskId: String, index: Int, name: String): File =
        File(directory, "${sanitize(name)}.${marker(taskId)}$index.apk")

    /** 增量补丁的半成品，与成品同目录。 */
    fun patchFile(directory: File, taskId: String, index: Int): File =
        File(directory, ".patch-${marker(taskId)}$index$PART_SUFFIX")

    /** 下载开始前检查剩余空间。 */
    fun ensureSpaceFor(directory: File, requiredBytes: Long) {
        if (requiredBytes <= 0L) return
        val usable = runCatching { directory.usableSpace }.getOrDefault(Long.MAX_VALUE)
        if (usable < requiredBytes) {
            throw InstallPipelineException(
                InstallFailureCode.STORAGE,
                "存储空间不足：还需 ${requiredBytes / 1024 / 1024} MB，可用 ${usable / 1024 / 1024} MB",
            )
        }
    }

    /** 半成品原地改名成成品；同名已存在时补序号。 */
    fun finalize(part: File, name: String): File {
        val parent = part.parentFile ?: return part
        val fileName = if (name.endsWith(".apk", ignoreCase = true)) name else "$name.apk"
        val stem = fileName.removeSuffix(".apk")
        var candidate = File(parent, fileName)
        var number = 1
        while (candidate.exists()) {
            candidate = File(parent, "$stem-$number.apk")
            number += 1
        }
        if (part.renameTo(candidate)) return candidate
        part.inputStream().use { input ->
            candidate.outputStream().use { output -> input.copyTo(output) }
        }
        part.delete()
        return candidate
    }

    /** 删除该任务留下的半成品与断点记录。 */
    suspend fun clear(taskId: String) = withContext(Dispatchers.IO) {
        systemDownloader.clear(taskId)
        val mark = marker(taskId)
        searchRoots().forEach { root ->
            root.walkTopDown().forEach { file ->
                if (file.isFile && file.name.contains(mark)) runCatching { file.delete() }
            }
        }
    }

    /**
     * 清掉不属于 [taskIds] 的下载中残留：半成品 .apk、分片状态 .segments、补丁 .part
     * 都带任务标记；已改名的成品文件不带标记，不能在这里删。
     */
    suspend fun retainOnly(taskIds: Collection<String>) = withContext(Dispatchers.IO) {
        systemDownloader.retainOnly(taskIds)
        val keep = taskIds.map { marker(it) }
        searchRoots().forEach { root ->
            root.walkTopDown().forEach { file ->
                if (!file.isFile || !isStagingArtifact(file.name)) return@forEach
                if (keep.none { file.name.contains(it) }) runCatching { file.delete() }
            }
        }
    }

    /** 下载中产物：带任务标记的半成品，或分片续传状态。成品文件名不含这些特征。 */
    private fun isStagingArtifact(name: String): Boolean =
        name.contains(".dl-") || name.contains("-dl-") || name.endsWith(".segments")

    private suspend fun searchRoots(): List<File> = listOf(
        privateDirectory(),
        File(context.filesDir, "segment_states"),
        runCatching { File(preferences.packageSaveDirectory()) }.getOrNull(),
    ).filterNotNull().distinct()

    private fun privateDirectory(): File = File(
        context.filesDir,
        InstallerPreferencesRepository.PRIVATE_PACKAGE_SAVE_DIRECTORY,
    )

    /** split 包按包名-版本号分目录，单包直接放根目录。 */
    private fun subPathOf(request: InstallRequest): String? =
        if (request.artifacts.size <= 1) null
        else sanitize("${request.packageName}-${request.versionCode}")

    /** 任务标记，前后都带分隔符，避免前缀误匹配。 */
    private fun marker(taskId: String): String = "dl-${sanitize(taskId)}-"

    private fun sanitize(value: String): String =
        value.replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "package" }

    private companion object {
        const val PART_SUFFIX = ".abdm.part"
        const val PROBE_NAME = ".write-probe"

        /** 可写性探针的退避重试：SD 卡挂载/权限就绪有延迟，"偶尔不可写"多为瞬时。 */
        const val WRITE_PROBE_ATTEMPTS = 3
        const val WRITE_PROBE_RETRY_DELAY_MS = 500L
    }
}