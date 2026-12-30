package com.app.market.platform

import android.os.Process
import android.os.SystemClock
import android.system.Os
import android.system.OsConstants
import com.app.market.data.platform.DownloadCpu
import com.app.market.domain.diagnostic.AppLog
import com.app.market.domain.model.download.DownloadPhase
import com.app.market.domain.repository.DownloadRepository
import java.io.File
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** CPU 时间按单核计，多个核同时工作时可超过 100%。主线程与各阶段可能重叠。 */
internal suspend fun monitorDownloads(downloads: DownloadRepository) {
    downloads.taskStates.map { tasks ->
        tasks.values.any { it.phase == DownloadPhase.DOWNLOADING }
    }.distinctUntilChanged().collectLatest { active ->
        if (!active) return@collectLatest
        DownloadCpu.entries.forEach { it.drain() }
        val ticksPerSecond = Os.sysconf(OsConstants._SC_CLK_TCK).coerceAtLeast(1L)
        var previous = threadCpu()
        var start = SystemClock.elapsedRealtime()
        var cpu = Process.getElapsedCpuTime()
        var tasks = downloads.taskStates.value.values.filter { it.phase == DownloadPhase.DOWNLOADING }
        fun report() {
            val threads = threadCpu()
            val now = SystemClock.elapsedRealtime()
            val elapsed = (now - start).coerceAtLeast(1L)
            val current = Process.getElapsedCpuTime()
            val used = current - cpu
            val groups = mutableMapOf<String, Long>()
            for ((id, sample) in threads) {
                val (group, ticks) = sample
                val delta = (ticks - (previous[id]?.second ?: 0L)).coerceAtLeast(0L)
                if (delta > 0) groups[group] = (groups[group] ?: 0L) + delta
            }
            val threadMs = groups.entries.sortedByDescending { it.value }
                .joinToString { "${it.key}=${it.value * 1000 / ticksPerSecond}" }
            val stages = DownloadCpu.entries.map { it.name to it.drain() }
                .filter { it.second.second > 0 }.sortedByDescending { it.second.first }
                .joinToString { (name, sample) -> "$name=${sample.first}/${sample.second}" }
            AppLog.performanceSink?.invoke(
                "download windowMs=$elapsed tasks=${tasks.size} activeParts=${tasks.sumOf { it.parts.count { part -> part.active } }} " +
                    "speedBps=${tasks.sumOf { it.speedBps }} screen=${AppLog.screen} cpuMs=$used cpuPct=${used * 100 / elapsed} " +
                    "threadMs=[$threadMs] stageCpuUs/calls=[$stages]",
            )
            previous = threads
            start = now
            cpu = current
        }
        try {
            while (true) {
                delay(5_000)
                tasks = downloads.taskStates.value.values.filter { it.phase == DownloadPhase.DOWNLOADING }
                report()
            }
        } finally {
            if (SystemClock.elapsedRealtime() > start) report()
        }
    }
}

// 只读本进程，线程可能在采样中退出。原始线程名可能含 URL，日志只输出固定分组。
private fun threadCpu(): Map<String, Pair<String, Long>> {
    val tasks = runCatching { File("/proc/self/task").listFiles() }.getOrNull() ?: return emptyMap()
    return buildMap {
        for (task in tasks) {
            val stat = runCatching { File(task, "stat").bufferedReader(bufferSize = 1024).use { it.readLine() } }.getOrNull() ?: continue
            val name = stat.substringAfter('(').substringBeforeLast(')')
            val fields = stat.substringAfterLast(") ").split(' ', limit = 14)
            val user = fields.getOrNull(11)?.toLongOrNull() ?: continue
            val system = fields.getOrNull(12)?.toLongOrNull() ?: continue
            val group = when {
                task.name == Process.myPid().toString() -> "main"
                name.startsWith("RenderThread") -> "render"
                name.startsWith("OkHttp") -> "okhttp"
                name.startsWith("DefaultDispatch") -> "workers"
                name.startsWith("HeapTaskDaemon") -> "gc"
                name.startsWith("log-io") -> "log"
                else -> "other"
            }
            put(task.name, group to (user + system))
        }
    }
}
