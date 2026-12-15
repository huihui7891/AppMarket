package com.app.market.data.install.platform

interface PackageChangeHandler {
    /** 仅返回此次安装开始后实际变更过的包版本，避免把原有安装当成本次成功。 */
    suspend fun installedVersionSince(packageName: String, since: Long): Long?
    /** Returns false when an install signal arrived before PackageManager could resolve the package. */
    suspend fun onPackageChanged(packageName: String, installed: Boolean): Boolean
}
