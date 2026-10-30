package com.app.market.viewmodel

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.app.market.domain.model.install.InstallArtifact
import com.app.market.domain.model.install.InstallEvent
import com.app.market.domain.model.install.InstallRequest
import com.app.market.domain.model.install.InstallSource
import com.app.market.domain.model.update.SelfUpdate
import com.app.market.domain.repository.InstallerPreferencesRepository
import com.app.market.domain.repository.InstallRepository
import com.app.market.domain.repository.PackageRepository
import com.app.market.domain.repository.SelfUpdateRepository
import com.app.market.platform.UiPlatform
import com.app.market.resources.Res
import com.app.market.resources.check_update_current
import com.app.market.resources.check_update_failed
import com.app.market.resources.update_download_failed
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import misc.VersionInfo
import org.jetbrains.compose.resources.getString

/** 当前构建对应的发布 tag；随每次发版同步更新。 */
private const val CURRENT_RELEASE_TAG = "v2.3.5"

@Immutable
data class SelfUpdateUiState(
    val checking: Boolean = false,
    val update: SelfUpdate? = null,
    val dialogVisible: Boolean = false,
    val downloading: Boolean = false,
    val progressPercent: Int? = null,
    /** 关于页「自动检查更新」开关状态。 */
    val autoCheck: Boolean = true,
)

class SelfUpdateViewModel(
    private val repository: SelfUpdateRepository,
    private val installRepository: InstallRepository,
    private val packages: PackageRepository,
    private val uiPlatform: UiPlatform,
    private val preferences: InstallerPreferencesRepository,
) : ViewModel() {
    private val _uiState = MutableStateFlow(SelfUpdateUiState())
    val uiState: StateFlow<SelfUpdateUiState> = _uiState.asStateFlow()
    private var installJob: Job? = null

    init {
        viewModelScope.launch {
            val enabled = preferences.autoCheckUpdatesEnabled()
            _uiState.update { it.copy(autoCheck = enabled) }
        }
    }

    /** 关于页开关：保存并立即生效（关闭后启动不再自动检查，手动检查仍可用）。 */
    fun setAutoCheckUpdates(enabled: Boolean) {
        _uiState.update { it.copy(autoCheck = enabled) }
        viewModelScope.launch { preferences.setAutoCheckUpdatesEnabled(enabled) }
    }

    fun check(userInitiated: Boolean) {
        if (_uiState.value.checking || installJob?.isActive == true) return
        viewModelScope.launch {
            if (!userInitiated && !preferences.autoCheckUpdatesEnabled()) return@launch
            _uiState.update { it.copy(checking = true) }
            val latest = try {
                repository.latestRelease()
            } catch (error: CancellationException) {
                throw error
            } catch (_: Throwable) {
                if (userInitiated) uiPlatform.showToast(getString(Res.string.check_update_failed))
                _uiState.update { it.copy(checking = false) }
                return@launch
            }
            val update = latest?.takeIf { isNewer(it.tag) }
            _uiState.update { state ->
                state.copy(
                    checking = false,
                    update = update,
                    dialogVisible = state.dialogVisible || update != null,
                )
            }
            if (userInitiated && update == null) {
                uiPlatform.showToast(getString(Res.string.check_update_current))
            }
        }
    }

    fun consumeDialog() {
        _uiState.update { it.copy(dialogVisible = false) }
    }

    fun downloadAndInstall() {
        val update = _uiState.value.update ?: return
        val packageName = packages.selfPackageName
        if (packageName.isBlank()) return
        if (installJob?.isActive == true) return
        _uiState.update { it.copy(downloading = true, progressPercent = null) }
        val request = InstallRequest(
            id = SELF_UPDATE_TASK_ID,
            packageName = packageName,
            displayName = "AppMarket",
            versionName = VersionInfo.VERSION_NAME,
            versionCode = VersionInfo.VERSION_CODE.toLong(),
            artifacts = listOf(
                InstallArtifact(
                    name = "base.apk",
                    source = InstallSource.Remote(update.apkUrl, repository.authHeaders),
                ),
            ),
            saveToDownloads = true,
        )
        installJob = viewModelScope.launch {
            try {
                installRepository.install(request).collect { event ->
                    when (event) {
                        is InstallEvent.Progress -> _uiState.update { state ->
                            state.copy(
                                progressPercent = if (event.total > 0L) {
                                    ((event.completed.coerceAtMost(event.total) * 100L) / event.total).toInt()
                                } else {
                                    null
                                },
                            )
                        }

                        is InstallEvent.Downloaded, is InstallEvent.SessionReady, is InstallEvent.Committed -> {
                            _uiState.update { it.copy(downloading = false, dialogVisible = false) }
                        }

                        is InstallEvent.Failed -> {
                            _uiState.update { it.copy(downloading = false, dialogVisible = false) }
                            uiPlatform.showToast(getString(Res.string.update_download_failed, event.message))
                        }

                        else -> Unit
                    }
                }
                _uiState.update { it.copy(downloading = false) }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Throwable) {
                _uiState.update { it.copy(downloading = false, dialogVisible = false) }
                uiPlatform.showToast(getString(Res.string.update_download_failed, error.message.orEmpty()))
            }
        }
    }

    private fun isNewer(tag: String): Boolean {
        val remote = parseTag(tag) ?: return false
        val current = parseTag(CURRENT_RELEASE_TAG) ?: return false
        for (index in remote.indices) {
            if (remote[index] != current[index]) return remote[index] > current[index]
        }
        return false
    }

    private fun parseTag(tag: String): List<Int>? {
        val body = tag.trim().removePrefix("v")
        val numbers = body.substringBefore('-').split('.').map { it.toIntOrNull() ?: return null }
        if (numbers.size != 3) return null
        val suffix = body.substringAfter('-', "").removePrefix("mt").toIntOrNull() ?: 0
        return numbers + suffix
    }

    private companion object {
        const val SELF_UPDATE_TASK_ID = "self-update"
    }
}