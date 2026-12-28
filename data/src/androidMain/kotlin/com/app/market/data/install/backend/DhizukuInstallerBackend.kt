package com.app.market.data.install.backend

import android.content.Context
import android.content.pm.PackageManager
import com.app.market.data.install.InstallPipelineException
import com.app.market.domain.model.install.InstallFailureCode
import com.app.market.domain.model.installer.InstallerMode
import com.rosan.dhizuku.api.Dhizuku
import com.rosan.dhizuku.api.DhizukuRequestPermissionListener
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.withTimeout
import kotlin.time.Duration.Companion.milliseconds

/**
 * Dhizuku installer backend.
 *
 * Dhizuku lends the device-owner permission to this app so PackageInstaller can install silently.
 * The package session must be attributed to Dhizuku, the actual caller.
 */
internal class DhizukuInstallerBackend(
    private val context: Context,
    private val factory: PrivilegedPackageInstallerFactory,
) : InstallerBackend {
    override val mode: InstallerMode = InstallerMode.DHIZUKU

    override suspend fun open(installerPackageName: String?): PackageInstallerAccess {
        ensureDhizukuPermission(context)
        val owner = runCatching { Dhizuku.getOwnerPackageName() }
            .getOrNull()
            .orEmpty()
            .ifBlank { DHIZUKU_PACKAGE }
        return factory.create(
            wrapBinder = { binder -> Dhizuku.binderWrapper(binder) },
            callerPackageName = owner,
        )
    }
}

internal suspend fun ensureDhizukuPermission(context: Context) {
    val ready = runCatching { Dhizuku.init(context) }.getOrDefault(false)
    if (!ready) {
        throw InstallPipelineException(
            InstallFailureCode.DHIZUKU_UNAVAILABLE,
            "Dhizuku 未安装或未激活（需要把设备所有者权限交给 Dhizuku）",
        )
    }
    if (runCatching { Dhizuku.isPermissionGranted() }.getOrDefault(false)) return

    val result = CompletableDeferred<Int>()
    val listener = object : DhizukuRequestPermissionListener() {
        override fun onRequestPermission(grantResult: Int) {
            result.complete(grantResult)
        }
    }
    val requested = runCatching { Dhizuku.requestPermission(listener) }.isSuccess
    if (!requested) {
        throw InstallPipelineException(
            InstallFailureCode.DHIZUKU_UNAVAILABLE,
            "无法向 Dhizuku 申请权限",
        )
    }
    val grantResult = try {
        withTimeout(60_000L.milliseconds) { result.await() }
    } catch (error: TimeoutCancellationException) {
        throw InstallPipelineException(
            InstallFailureCode.DHIZUKU_PERMISSION_DENIED,
            "Dhizuku 授权超时",
            error,
        )
    }
    if (grantResult != PackageManager.PERMISSION_GRANTED) {
        throw InstallPipelineException(
            InstallFailureCode.DHIZUKU_PERMISSION_DENIED,
            "Dhizuku 授权被拒绝",
        )
    }
}

private const val DHIZUKU_PACKAGE = "com.rosan.dhizuku"
