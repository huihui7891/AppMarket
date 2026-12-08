package com.app.market.domain.model.download

/** 下载引擎：内置多线程引擎或系统 DownloadManager。 */
enum class DownloadEngine {
    /** 内置下载器：分片并发、断点续传、增量更新，安装链一体。 */
    INTERNAL,
    /** 系统下载器：android.app.DownloadManager，不支持分片与增量更新。 */
    SYSTEM,
}
