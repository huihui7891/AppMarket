package com.app.market.data.platform

import android.os.Debug
import com.app.market.domain.diagnostic.AppLog
import java.util.concurrent.atomic.AtomicLong

/** 只包裹同一线程上的同步工作，挂起等待和其他线程的时间不能算作本阶段 CPU。 */
enum class DownloadCpu {
    SINGLE_WRITE, RANGE_WRITE, CHECKSUM, PATCH, APK_PARSE, SESSION_COPY,
    PART_SNAPSHOT, RESUME_SAVE, PUBLISH, NOTIFICATION_BUILD, NOTIFICATION_POST;

    private val calls = AtomicLong()
    private val nanos = AtomicLong()

    internal inline fun <T> measure(block: () -> T): T {
        val start = start()
        try {
            return block()
        } finally {
            finish(start)
        }
    }

    fun start(): Long = if (AppLog.performanceSink != null) Debug.threadCpuTimeNanos() else -1L

    fun finish(start: Long) {
        if (start >= 0) record(Debug.threadCpuTimeNanos() - start)
    }

    private fun record(cpuNs: Long) {
        nanos.addAndGet(cpuNs)
        calls.incrementAndGet()
    }

    fun drain(): Pair<Long, Long> = nanos.getAndSet(0L) / 1000 to calls.getAndSet(0L)
}
