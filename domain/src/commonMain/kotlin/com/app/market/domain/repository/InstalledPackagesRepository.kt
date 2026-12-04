package com.app.market.domain.repository

import com.app.market.domain.model.installed.InstalledPackage

/** Installed-app metadata for targeted detail lookups and full update checks. */
fun interface InstalledPackagesRepository {
    suspend fun installed(): List<InstalledPackage>

    /** Resolves one package without requiring implementations to enumerate the full installed set. */
    suspend fun installedPackage(packageName: String): InstalledPackage? =
        installed().firstOrNull { it.packageName == packageName }

    /** 已装集合发生变化（如安装成功）后主动丢弃缓存；默认空实现兼容其它平台。 */
    fun invalidate() = Unit
}