package com.app.market.data.clash

import android.content.Context
import android.os.Process
import android.util.AtomicFile
import com.app.market.domain.exception.MarketException
import com.app.market.domain.repository.ClashCoreInfo
import io.ktor.client.HttpClient
import io.ktor.client.plugins.timeout
import io.ktor.client.request.get
import io.ktor.client.request.head
import io.ktor.client.request.prepareGet
import io.ktor.client.statement.bodyAsChannel
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpStatusCode
import io.ktor.http.isSuccess
import io.ktor.utils.io.readAvailable
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.security.MessageDigest

/** Owns the optional core archive; no executable is extracted from the APK or shared storage. */
internal class AndroidClashCoreStore(
    context: Context,
    private val clientProvider: () -> HttpClient,
) {
    private val directory = File(context.filesDir, "clash/core").apply { mkdirs() }
    private val manifestFile = AtomicFile(File(directory, "installed.json"))
    private val mutex = Mutex()
    private val _core = MutableStateFlow(ClashCoreInfo())
    val core = _core.asStateFlow()

    init { refreshLocal() }

    suspend fun refresh() = withContext(Dispatchers.IO) {
        mutex.withLock {
            refreshLocal()
            try {
                val latest = latestManifest()
                _core.value = _core.value.copy(
                    latestVersion = latest.version,
                    updateAvailable = _core.value.installed && latest.version != _core.value.localVersion,
                    error = "",
                )
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _core.value = _core.value.copy(error = error.message ?: "查询内核版本失败")
            }
        }
    }

    suspend fun download() = withContext(Dispatchers.IO) {
        if (!mutex.tryLock()) return@withContext
        var temporary: File? = null
        try {
            check(Process.is64Bit()) { "当前应用进程不支持 arm64 内核" }
            _core.value = _core.value.copy(downloading = true, progress = 0f, error = "")
            val manifest = latestManifest()
            _core.value = _core.value.copy(latestVersion = manifest.version)
            val partial = File(directory, "download.part")
            temporary = partial
            val digest = MessageDigest.getInstance("SHA-256")
            clientProvider().prepareGet("$ApiBase/repository/files/${manifest.fileName}/raw?ref=${manifest.commit}") {
                timeout {
                    requestTimeoutMillis = 600_000
                    connectTimeoutMillis = 20_000
                    socketTimeoutMillis = 60_000
                }
            }.execute { response ->
                check(response.status.isSuccess()) { "内核下载失败（HTTP ${response.status.value}）" }
                val channel = response.bodyAsChannel()
                FileOutputStream(partial).use { output ->
                    val buffer = ByteArray(64 * 1024)
                    var received = 0L
                    var lastProgress = 0L
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val count = channel.readAvailable(buffer, 0, buffer.size)
                        if (count < 0) break
                        if (count == 0) continue
                        received += count
                        check(received <= manifest.size) { "内核文件大小不匹配" }
                        output.write(buffer, 0, count)
                        digest.update(buffer, 0, count)
                        val now = System.nanoTime()
                        if (now - lastProgress >= 350_000_000L) {
                            _core.value = _core.value.copy(progress = received.toFloat() / manifest.size)
                            lastProgress = now
                        }
                    }
                    check(received == manifest.size) { "内核文件下载不完整" }
                    output.fd.sync()
                }
            }
            check(digest.digest().toHex() == manifest.sha256) { "内核 SHA-256 校验失败，请重新下载" }
            validateElf(partial)
            check(partial.setReadOnly()) { "无法保护已下载的内核文件" }
            val target = fileFor(manifest)
            check(partial.renameTo(target)) { "无法保存内核文件" }
            temporary = null
            val output = manifestFile.startWrite()
            try {
                output.write(manifest.json.toString().toByteArray())
                manifestFile.finishWrite(output)
            } catch (error: Throwable) {
                manifestFile.failWrite(output)
                throw error
            }
            refreshLocal()
            _core.value = _core.value.copy(progress = 1f, updateAvailable = false, error = "")
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            _core.value = _core.value.copy(error = error.message ?: "内核下载失败")
        } finally {
            temporary?.delete()
            _core.value = _core.value.copy(downloading = false)
            mutex.unlock()
        }
    }

    suspend fun uninstall() = withContext(Dispatchers.IO) {
        mutex.withLock {
            try {
                manifestFile.delete()
                check(!manifestFile.baseFile.exists()) { "无法卸载内核，请重试" }
                val files = directory.listFiles() ?: throw MarketException("无法读取内核目录，请重试")
                files.forEach { file ->
                    check(file.delete()) { "无法删除内核文件，请重试" }
                }
                _core.value = _core.value.copy(progress = 0f, error = "")
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                _core.value = _core.value.copy(error = error.message ?: "卸载内核失败，请重试")
                throw error
            } finally {
                refreshLocal()
            }
        }
    }

    suspend fun load() = withContext(Dispatchers.IO) {
        mutex.withLock {
            val manifest = installedManifest() ?: throw MarketException("内核未安装，请先在右上角下载内核")
            if (MihomoNative.loadedVersion.isNotEmpty()) return@withLock
            val file = fileFor(manifest)
            check(file.isFile && file.length() == manifest.size) { "内核文件缺失，请重新下载" }
            val digest = MessageDigest.getInstance("SHA-256")
            file.inputStream().use { input ->
                val buffer = ByteArray(64 * 1024)
                while (true) {
                    val count = input.read(buffer)
                    if (count < 0) break
                    digest.update(buffer, 0, count)
                }
            }
            check(digest.digest().toHex() == manifest.sha256) { "内核文件已损坏，请重新下载" }
            validateElf(file)
            check(file.setReadOnly()) { "无法保护内核文件" }
            MihomoNative.load(file.absolutePath, manifest.version)
            refreshLocal()
        }
    }

    private fun installedManifest(): Manifest? = runCatching {
        manifestFile.openRead().bufferedReader().use { Manifest(JSONObject(it.readText())) }
    }.getOrNull()

    private fun refreshLocal() {
        val manifest = installedManifest()
        val installed = manifest != null && fileFor(manifest).let { it.isFile && it.length() == manifest.size }
        val version = if (installed) manifest!!.version else ""
        _core.value = _core.value.copy(
            installed = installed,
            localVersion = version,
            updateAvailable = installed && _core.value.latestVersion.isNotBlank() && _core.value.latestVersion != version,
            restartRequired = MihomoNative.loadedVersion.isNotEmpty() && MihomoNative.loadedVersion != version,
        )
    }

    private suspend fun latestManifest(): Manifest {
        val response = clientProvider().get(
            "$ApiBase/repository/tree?ref=$CoreBranch&per_page=100",
        ) { timeout { requestTimeoutMillis = 30_000 } }
        if (response.status == HttpStatusCode.NotFound) {
            throw MarketException("内核暂时无法下载，请稍后重试")
        }
        check(response.status.isSuccess()) { "查询内核失败（HTTP ${response.status.value}）" }
        val entries = JSONArray(response.bodyAsText())
        val files = (0 until entries.length()).asSequence()
            .map { entries.getJSONObject(it) }
            .filter { it.optString("type") == "blob" && CoreFilePattern.matches(it.optString("name")) }
            .toList()
        if (files.isEmpty()) throw MarketException("内核暂时无法下载，请稍后重试")
        check(files.size == 1) { "内核服务暂时不可用，请稍后重试" }
        val entry = files.single()
        val fileName = entry.getString("name")
        val version = CoreFilePattern.matchEntire(fileName)!!.groupValues[1]
        val metadata = clientProvider().head("$ApiBase/repository/files/$fileName?ref=$CoreBranch") {
            timeout { requestTimeoutMillis = 30_000 }
        }
        check(metadata.status.isSuccess()) { "获取内核信息失败（HTTP ${metadata.status.value}）" }
        check(metadata.headers["X-Gitlab-Blob-Id"] == entry.getString("id")) { "内核刚刚更新，请重新检查" }
        return Manifest(JSONObject().apply {
            put("version", version)
            put("file", fileName)
            put("abi", "arm64-v8a")
            put("api", 1)
            put("size", metadata.headers["X-Gitlab-Size"]?.toLongOrNull() ?: 0L)
            put("sha256", metadata.headers["X-Gitlab-Content-Sha256"].orEmpty())
            put("commit", metadata.headers["X-Gitlab-Commit-Id"].orEmpty())
        })
    }

    private fun fileFor(manifest: Manifest) = File(directory, "${manifest.sha256}.so")

    private class Manifest(val json: JSONObject) {
        val version: String = json.getString("version")
        val sha256: String = json.getString("sha256").lowercase()
        val size: Long = json.getLong("size")
        val fileName: String = json.getString("file")
        val commit: String = json.getString("commit")

        init {
            check(VersionPattern.matches(version)) { "内核版本号无效" }
            check(json.getInt("api") == 1) { "内核接口版本不兼容" }
            check(json.getString("abi") == "arm64-v8a") { "内核架构不匹配" }
            check(CoreFilePattern.matchEntire(fileName)?.groupValues?.get(1) == version) { "内核文件名无效" }
            check(commit.matches(Regex("[0-9a-f]{40}"))) { "内核更新信息无效，请稍后重试" }
            check(sha256.matches(Regex("[0-9a-f]{64}"))) { "内核校验信息无效" }
            check(size in 1..128L * 1024 * 1024) { "内核文件大小无效" }
        }
    }

    private fun validateElf(file: File) {
        RandomAccessFile(file, "r").use { input ->
            val header = ByteArray(64)
            input.readFully(header)
            check(header[0] == 0x7f.toByte() && header[1] == 'E'.code.toByte() &&
                header[2] == 'L'.code.toByte() && header[3] == 'F'.code.toByte() &&
                header[4] == 2.toByte() && header[5] == 1.toByte() &&
                header[16] == 3.toByte() && header[17] == 0.toByte() &&
                header[18] == 0xb7.toByte() && header[19] == 0.toByte()) {
                "下载的文件不是 arm64 共享库"
            }
            val view = java.nio.ByteBuffer.wrap(header).order(java.nio.ByteOrder.LITTLE_ENDIAN)
            val offset = view.getLong(32)
            val entrySize = view.getShort(54).toInt() and 0xffff
            val count = view.getShort(56).toInt() and 0xffff
            check(offset >= 64 && entrySize >= 56 && offset + entrySize.toLong() * count <= input.length()) {
                "内核 ELF 文件无效"
            }
            repeat(count) { index ->
                input.seek(offset + index.toLong() * entrySize)
                // PT_INTERP identifies a PIE executable renamed to .so, which System.load cannot use.
                check(Integer.reverseBytes(input.readInt()) != 3) { "内核文件格式不受支持，请稍后重新下载" }
            }
        }
    }

    private fun ByteArray.toHex() = joinToString("") { "%02x".format(it.toInt() and 0xff) }

    private companion object {
        const val ApiBase = "https://gitlab.com/api/v4/projects/88215952"
        const val CoreBranch = "mihomo-core"
        val VersionPattern = Regex("[A-Za-z0-9][A-Za-z0-9._-]{0,79}")
        val CoreFilePattern = Regex("libmihomo-([A-Za-z0-9][A-Za-z0-9._-]{0,79})-arm64-v8a\\.so")
    }
}
