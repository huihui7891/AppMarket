package com.app.market.install

import android.annotation.SuppressLint
import android.app.ActivityManager
import android.app.Notification
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.os.SystemClock
import androidx.core.app.NotificationManagerCompat
import com.app.market.data.platform.DownloadCpu
import com.app.market.R
import com.app.market.i18n.appString
import com.app.market.data.install.HyperOsFocusCapability
import com.app.market.domain.model.download.DownloadPhase
import com.app.market.domain.model.download.DownloadState
import com.app.market.domain.model.market.AppSource
import com.app.market.domain.repository.DownloadRepository
import com.app.market.domain.repository.InstallerPreferencesRepository
import com.app.market.domain.repository.UpdatePreferencesRepository
import com.app.market.ui.util.splitAppDisplayName
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.launch
import java.util.concurrent.ConcurrentHashMap

// 安装通知的唯一出口。进程级单例、生命周期长于 InstallForegroundService，
// 以便提交安装后才到达的终态（成功 / 失败）在后台仍能通知到用户。
@SuppressLint("MissingPermission")
internal class InstallNotificationCoordinator(
    private val context: Context,
    private val downloads: DownloadRepository,
    private val preferences: InstallerPreferencesRepository,
    private val updatePrefs: UpdatePreferencesRepository,
    private val firewall: XmsfFirewallGate,
    private val icons: NotificationIconLoader,
) {
    private data class TrackedTask(
        val displayName: String,
        val phase: DownloadPhase,
        val icon: String,
        val rawDisplayName: String,
        val source: AppSource?,
        val stripSubtitle: Boolean,
    )

    private data class FocusDecision(val mode: HyperOsFocusCapability.FocusMode, val needsBypass: Boolean)

    private sealed interface Event {
        data class States(val states: Map<String, DownloadState>) : Event
        data class Installed(val packageName: String) : Event
    }

    private val notificationManager = NotificationManagerCompat.from(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val tracked = HashMap<String, TrackedTask>()
    private val confirmIntents = ConcurrentHashMap<String, Intent>()
    private val userAborted = ConcurrentHashMap.newKeySet<String>()

    @Volatile
    private var foregroundActive = false

    // 焦点通知能力（协议版本/岛支持/权限）快照，耗时探测结果按会话缓存
    @Volatile
    private var capabilitySnapshot: HyperOsFocusCapability.Snapshot? = null

    @Volatile
    private var lastCapabilityProbe = 0L
    private var lastSignature: List<String>? = null
    private var lastPhaseSignature: List<String>? = null
    private var lastOngoingTime = 0L

    init {
        InstallNotifications.createChannels(context)
        scope.launch { firewall.sweepLeakedRule() }
        watchNotificationStyle()
        scope.launch {
            merge(
                downloads.states.map { Event.States(it) },
                downloads.installedPackages.map { Event.Installed(it) },
            ).collect { event ->
                when (event) {
                    is Event.States -> onStates(event.states)
                    is Event.Installed -> onInstalled(event.packageName)
                }
            }
        }
    }

    fun foregroundNotification(): Notification {
        val active = downloads.states.value.values.filter { it.phase in ActivePhases }
        if (active.isEmpty()) return InstallNotifications.preparing(context)
        return InstallNotifications.ongoing(context, InstallNotifications.ongoingContent(context, active) {
            tracked[it.packageName]?.displayName ?: it.displayName
        }).build()
    }

    /** 通知显示名：开关「获取真实应用名」开时优先本地真实 label；否则就地裁剪商店名宣传语。 */
    private suspend fun realName(packageName: String, raw: String, source: AppSource?): String {
        val label = if (updatePrefs.stripAppNameSubtitle.value) {
            runCatching { com.app.market.data.platform.installedAppLabel(packageName) }.getOrNull()?.ifBlank { null }
        } else {
            null
        }
        return label ?: raw.splitAppDisplayName(source).appName
    }

    fun onForegroundChanged(active: Boolean) {
        foregroundActive = active
        if (active) {
            lastSignature = null
            lastPhaseSignature = null
            lastOngoingTime = 0L
            // 重探能力，用户可能刚授予焦点通知权限；探测跨 Binder，故限一个时间窗
            if (SystemClock.elapsedRealtime() - lastCapabilityProbe > CAPABILITY_PROBE_INTERVAL_MS) {
                capabilitySnapshot = null
            }
        } else {
            notificationManager.cancel(InstallNotifications.ONGOING_ID)
        }
    }

    /** 前台直接拉起系统确认页；后台或拉起失败时改发通知让用户点回，返回是否已拉起。 */
    suspend fun handleUserConfirmation(packageName: String, displayName: String, confirmIntent: Intent?): Boolean {
        confirmIntent?.let { confirmIntents[packageName] = it }
        if (confirmIntent != null && appInForeground()) {
            val launched = runCatching {
                context.startActivity(Intent(confirmIntent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.isSuccess
            if (launched) return true
        }
        val icon = downloads.states.value[packageName]?.icon?.let { icons.remoteIcon(it) }
        notificationManager.notify(
            InstallNotifications.alertId(packageName),
            InstallNotifications.awaitingConfirm(
                context,
                realName(packageName, displayName, downloads.states.value[packageName]?.source),
                confirmIntent,
                icon,
            ),
        )
        return false
    }

    /** 用户在系统确认页主动取消：抑制紧随其后的失败态通知。 */
    fun onUserAborted(packageName: String) {
        userAborted.add(packageName)
    }

    private suspend fun onStates(states: Map<String, DownloadState>) {
        states.forEach { (packageName, state) ->
            val previous = tracked[packageName]
            val stripSubtitle = updatePrefs.stripAppNameSubtitle.value
            val phaseChanged = previous?.phase != state.phase
            val nameChanged = previous == null ||
                previous.rawDisplayName != state.displayName ||
                previous.source != state.source ||
                previous.stripSubtitle != stripSubtitle
            if (!phaseChanged && previous?.icon == state.icon && !nameChanged) return@forEach
            val displayName = if (nameChanged) {
                realName(packageName, state.displayName, state.source)
            } else {
                previous!!.displayName
            }
            tracked[packageName] = TrackedTask(
                displayName = displayName,
                phase = state.phase,
                icon = state.icon,
                rawDisplayName = state.displayName,
                source = state.source,
                stripSubtitle = stripSubtitle,
            )
            if (phaseChanged) {
                onPhaseTransition(packageName, previous?.phase, state)
            }
        }
        // 已从状态表消失且不再等待系统安装结果的条目直接清理
        tracked.entries.removeAll { (packageName, task) ->
            packageName !in states && task.phase !in PendingResultPhases
        }
        updateOngoing(states.values.filter { it.phase in ActivePhases }.sortedBy { it.packageName })
    }

    private suspend fun onPhaseTransition(packageName: String, previous: DownloadPhase?, state: DownloadState) {
        when (state.phase) {
            DownloadPhase.QUEUED, DownloadPhase.DOWNLOADING, DownloadPhase.INSTALLING -> {
                // 重试 / 新任务：清掉遗留的确认或失败通知
                cancelAlert(packageName)
                userAborted.remove(packageName)
            }

            DownloadPhase.FAILED -> postFailure(state)

            DownloadPhase.DOWNLOADED -> when {
                state.errorMessage.isNotBlank() -> postFailure(state)
                previous == DownloadPhase.QUEUED || previous == DownloadPhase.DOWNLOADING -> {
                    val icon = icons.remoteIcon(state.icon)
                    val name = tracked[packageName]?.displayName ?: state.displayName
                    postAlert(
                        packageName = packageName,
                        notification = InstallNotifications.downloadComplete(context, name, icon),
                        islandTitle = name,
                        islandContent = context.appString(R.string.notif_download_complete),
                        icon = icon,
                        dismissAfterSeconds = InstallNotifications.AUTO_HIDE_SECONDS,
                    )
                }

                // 用户从等待确认态取消：只撤掉确认通知
                else -> cancelAlert(packageName)
            }

            DownloadPhase.PAUSED -> cancelAlert(packageName)
            DownloadPhase.AWAITING_USER_ACTION -> Unit // 确认通知由 handleUserConfirmation 负责
        }
    }

    private suspend fun onInstalled(packageName: String) {
        val task = tracked.remove(packageName) ?: return
        confirmIntents.remove(packageName)
        userAborted.remove(packageName)
        cancelAlert(packageName)
        if (appInForeground()) return
        val icon = icons.installedIcon(packageName) ?: icons.remoteIcon(task.icon)
        postAlert(
            packageName = packageName,
            notification = InstallNotifications.installSuccess(context, packageName, task.displayName, icon),
            islandTitle = task.displayName,
            islandContent = context.appString(R.string.notif_install_success),
            icon = icon,
            dismissAfterSeconds = InstallNotifications.AUTO_HIDE_SECONDS,
        )
    }

    private suspend fun postFailure(state: DownloadState) {
        confirmIntents.remove(state.packageName)
        if (userAborted.remove(state.packageName)) {
            cancelAlert(state.packageName)
            return
        }
        if (appInForeground()) {
            cancelAlert(state.packageName)
            return
        }
        val icon = icons.remoteIcon(state.icon)
        val name = tracked[state.packageName]?.displayName ?: state.displayName
        postAlert(
            packageName = state.packageName,
            notification = InstallNotifications.installFailed(context, name, state.errorMessage, icon),
            islandTitle = name,
            islandContent = state.errorMessage.ifBlank { context.appString(R.string.notif_install_failed) },
            icon = icon,
        )
    }

    /**
     * 盯着「下载通知」档位：切完立刻按新档位重发一次，不用等下一次进度回调，
     * 也不用重启应用。（旧版只在有状态变化时才刷新，所以会出现「切了没反应」。）
     */
    private fun watchNotificationStyle() {
        scope.launch {
            var last = notificationStyle()
            while (true) {
                delay(STYLE_WATCH_INTERVAL_MS)
                val next = runCatching { notificationStyle() }.getOrDefault(last)
                if (next == last) continue
                last = next
                lastSignature = null
                lastPhaseSignature = null
                lastOngoingTime = 0L
                updateOngoing(
                    downloads.states.value.values
                        .filter { it.phase in ActivePhases }
                        .sortedBy { it.packageName },
                )
            }
        }
    }

    /** 设置里的「下载通知」四档：off / normal / live / island。 */
    private suspend fun notificationStyle(): String =
        runCatching { preferences.downloadNotificationStyle() }.getOrDefault("island")

    private suspend fun updateOngoing(active: List<DownloadState>) {
        if (!foregroundActive || active.isEmpty()) return
        val style = notificationStyle()
        if (style == "off") {
            notificationManager.cancel(InstallNotifications.ONGOING_ID)
            return
        }
        val signature = active.map { "${it.packageName}:${it.phase}:${it.progress}" }
        if (signature == lastSignature) return
        val phaseSignature = active.map { "${it.packageName}:${it.phase}" }
        val now = SystemClock.elapsedRealtime()
        if (phaseSignature == lastPhaseSignature && now - lastOngoingTime < ONGOING_MIN_INTERVAL_MS) return
        lastSignature = signature
        lastPhaseSignature = phaseSignature
        lastOngoingTime = now

        val content = InstallNotifications.ongoingContent(context, active) {
            tracked[it.packageName]?.displayName ?: it.displayName
        }
        val appIcon = content.iconUrl.takeIf { it.isNotBlank() }?.let { icons.remoteIcon(it) }
        val focus = if (style == "island") resolveFocus() else null
        // 只有「实时通知」档才申请 Live Update 晋升；挂岛载荷时二者互斥
        val started = DownloadCpu.NOTIFICATION_BUILD.start()
        val builder = InstallNotifications.ongoing(context, content, appIcon, promoteLiveUpdate = style == "live")
        if (focus != null) {
            builder.addExtras(
                MiIslandExtras.build(
                    context = context,
                    mode = focus.mode,
                    title = content.title,
                    content = content.text,
                    percent = content.percent,
                    float = false,
                    appIcon = appIcon,
                    capsuleStatus = content.capsuleStatus,
                    installing = content.installing,
                    actions = content.cancelablePackage?.let { packageName ->
                        listOf(
                            MiIslandExtras.Action(
                                key = "miui_action_pause",
                                title = context.appString(R.string.notif_action_pause),
                                pendingIntent = InstallNotifications.pauseIntent(context, packageName),
                            ),
                            MiIslandExtras.Action(
                                key = "miui_action_cancel",
                                title = context.appString(R.string.notif_action_cancel),
                                pendingIntent = InstallNotifications.cancelIntent(context, packageName),
                            ),
                        )
                    } ?: emptyList(),
                )
            )
        }
        val notification = builder.build()
        DownloadCpu.NOTIFICATION_BUILD.finish(started)
        notify(InstallNotifications.ONGOING_ID, notification, focus?.needsBypass == true)
    }

    private suspend fun postAlert(
        packageName: String,
        notification: Notification,
        islandTitle: String,
        islandContent: String,
        icon: Bitmap? = null,
        dismissAfterSeconds: Int? = null,
    ) {
        val focus = resolveFocus()
        if (focus != null) {
            notification.extras.putAll(
                MiIslandExtras.build(
                    context = context,
                    mode = focus.mode,
                    title = islandTitle,
                    content = islandContent,
                    percent = null,
                    float = true,
                    appIcon = icon,
                    dismissAfterSeconds = dismissAfterSeconds,
                )
            )
        }
        notify(InstallNotifications.alertId(packageName), notification, focus?.needsBypass == true)
    }

    private suspend fun notify(id: Int, notification: Notification, needsBypass: Boolean) {
        if (!notificationManager.areNotificationsEnabled()) return
        fun post() {
            val started = DownloadCpu.NOTIFICATION_POST.start()
            notificationManager.notify(id, notification)
            DownloadCpu.NOTIFICATION_POST.finish(started)
        }
        if (needsBypass && firewall.available()) firewall.blockDuring { post() } else post()
    }

    // 协议支持即挂载荷（xmsf 不接受会自动忽略、降级普通通知，故 Xposed 解限也能渲染）；
    // needsBypass 仅决定是否触发断网旁路：已授权不需要，未授权时才在有旁路时强制放行。
    private suspend fun resolveFocus(): FocusDecision? {
        // 档位为「小米超级岛」时才探测并挂载荷；其它档一律走普通/实时通知
        if (notificationStyle() != "island") return null
        if (!runCatching { preferences.xiaomiIslandOptimizationEnabled() }.getOrDefault(false)) return null
        val snapshot = capabilitySnapshot ?: HyperOsFocusCapability.probe(context).also {
            capabilitySnapshot = it
            lastCapabilityProbe = SystemClock.elapsedRealtime()
        }
        val mode = snapshot.mode ?: return null
        return FocusDecision(mode, needsBypass = !snapshot.hasPermission)
    }

    private fun cancelAlert(packageName: String) {
        notificationManager.cancel(InstallNotifications.alertId(packageName))
    }

    private fun appInForeground(): Boolean {
        val info = ActivityManager.RunningAppProcessInfo()
        ActivityManager.getMyMemoryState(info)
        return info.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND
    }

    private companion object {
        const val ONGOING_MIN_INTERVAL_MS = 500L
        /** 档位轮询间隔：只读一次小体积偏好，2 秒足够灵敏也不费电。 */
        const val STYLE_WATCH_INTERVAL_MS = 2_000L
        const val CAPABILITY_PROBE_INTERVAL_MS = 60_000L
        val ActivePhases = setOf(DownloadPhase.QUEUED, DownloadPhase.DOWNLOADING, DownloadPhase.INSTALLING)
        val PendingResultPhases = setOf(DownloadPhase.INSTALLING, DownloadPhase.AWAITING_USER_ACTION)
    }
}