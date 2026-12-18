package com.app.market.data.clash

/** JNI entry points supplied by the separately downloaded mihomo shared library. */
internal object MihomoNative {
    @Volatile
    var loadedVersion: String = ""
        private set
    private var loadError: Throwable? = null

    @Synchronized
    fun load(path: String, version: String) {
        loadError?.let { throw it }
        if (loadedVersion.isNotEmpty()) return
        System.load(path)
        try {
            check(nativeApiVersion() == 1) { "内核接口版本不兼容，请更新内核" }
            check(nativeVersion() == version) { "内核版本与下载信息不一致" }
            loadedVersion = version
        } catch (error: Throwable) {
            loadError = IllegalStateException("内核加载失败，重新下载后请重启应用", error)
            throw loadError!!
        }
    }

    external fun nativeApiVersion(): Int
    external fun nativeVersion(): String
    external fun nativeStart(directory: String, configPath: String): String
    external fun nativeStop(): String
}
