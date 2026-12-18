package com.app.market.ui.screen

import com.app.market.ui.component.backgroundAwareTextFieldColors
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.border
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import top.yukonga.miuix.kmp.window.WindowDialog
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.IconButton
import com.app.market.ui.component.GlassAwareDialog
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.sp
import com.app.market.ui.component.AppTextButton
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.market.domain.model.market.AppSource
import com.app.market.domain.repository.ClashCoreController
import com.app.market.domain.repository.ClashState
import com.app.market.domain.repository.ProxyMode
import com.app.market.domain.repository.ProxySettingsRepository
import com.app.market.resources.Res
import com.app.market.resources.proxy_clash_starting
import com.app.market.resources.proxy_clash_core
import com.app.market.resources.proxy_clash_nodes_empty
import com.app.market.resources.proxy_clash_test
import com.app.market.resources.proxy_clash_testing
import com.app.market.resources.proxy_enable
import com.app.market.resources.proxy_enable_summary
import com.app.market.resources.proxy_mixed_port
import com.app.market.resources.proxy_mixed_port_summary
import com.app.market.resources.proxy_mode
import com.app.market.resources.proxy_mode_blacklist
import com.app.market.resources.proxy_mode_whitelist
import com.app.market.resources.proxy_node
import com.app.market.resources.proxy_sources_pick
import com.app.market.resources.proxy_subscription_url
import com.app.market.resources.proxy_title
import com.app.market.ui.component.MarketScaffold
import com.app.market.ui.component.PageVerticalPadding
import com.app.market.ui.util.appSourceLabel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import top.yukonga.miuix.kmp.basic.BasicComponent
import com.app.market.ui.component.BackgroundAwareCard as Card
import top.yukonga.miuix.kmp.basic.DropdownArrowEndAction
import top.yukonga.miuix.kmp.basic.Text
import com.app.market.ui.component.textFieldCapsuleMaterial
import com.app.market.ui.theme.LocalAppBackgroundImage
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TextFieldDefaults
import com.app.market.ui.component.AppSwitch
import com.app.market.ui.component.AppSwitchPreference as SwitchPreference
import com.app.market.ui.component.AppSpinnerPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic
import com.app.market.ui.component.AppIcons

/**
 * 代理设置二级页。
 *
 * 总开关（= 连上远端节点）→ 订阅 / 测速 / 节点 → 生效模式 + 可折叠来源。
 * 通过单独下载的 mihomo 内核为 App 选中的来源提供本地混合端口代理。
 */
@Composable
fun ProxySettingsScreen(onBack: () -> Unit) {
    val repository = koinInject<ProxySettingsRepository>()
    val mode by repository.mode.collectAsStateWithLifecycle()
    val whitelist by repository.whitelist.collectAsStateWithLifecycle()
    val blacklist by repository.blacklist.collectAsStateWithLifecycle()
    val subscriptionUrl by repository.subscriptionUrl.collectAsStateWithLifecycle()
    val savedPort by repository.mixedPort.collectAsStateWithLifecycle()
    val randomPort by repository.randomPort.collectAsStateWithLifecycle()
    var portInput by remember(savedPort) { mutableStateOf(savedPort) }

    val clash = koinInject<ClashCoreController>()
    val clashState by clash.state.collectAsStateWithLifecycle()
    val coreInfo by clash.core.collectAsStateWithLifecycle()
    var showCoreDialog by remember { mutableStateOf(false) }
    var checkingCore by remember { mutableStateOf(false) }
    var uninstallingCore by remember { mutableStateOf(false) }
    LaunchedEffect(showCoreDialog) {
        if (showCoreDialog) {
            checkingCore = true
            try { clash.refreshCore() } finally { checkingCore = false }
        }
    }
    val clashError by clash.lastError.collectAsStateWithLifecycle()
    val clashNodes by clash.nodes.collectAsStateWithLifecycle()
    val currentNode by clash.selectedNode.collectAsStateWithLifecycle()
    val delays by clash.delays.collectAsStateWithLifecycle()
    val timeouts by clash.timeouts.collectAsStateWithLifecycle()
    val testing by clash.testing.collectAsStateWithLifecycle()
    val subscriptionInfo by clash.subscriptionInfo.collectAsStateWithLifecycle()

    val scope = rememberCoroutineScope()
    var subscriptionInput by remember(subscriptionUrl) { mutableStateOf(subscriptionUrl) }
    var switchError by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var sourcesExpanded by remember { mutableStateOf(false) }


    val running = clashState == ClashState.RUNNING
    // 上次选中的节点（持久化值）：连接后把保存的选择重新应用一次，
    // 页面这边在内核就绪后把保存的选择重新应用一次，否则重启 App 后节点总是回到第一个。
    val savedNode by repository.selectedNode.collectAsStateWithLifecycle()
    LaunchedEffect(running, clashNodes, savedNode) {
        if (!running) return@LaunchedEffect
        val target = savedNode.takeIf { it.isNotBlank() && it in clashNodes } ?: return@LaunchedEffect
        if (target == currentNode) return@LaunchedEffect
        runCatching { clash.selectNode(target) }
            .onFailure { switchError = it.message ?: it.toString() }
    }
    // 当前生效模式对应的那份名单
    val activeSources = if (mode == ProxyMode.WHITELIST) whitelist else blacklist
    // 已选中的排在最前，其余按来源顺序
    val availableSources = AppSource.orderLikeUpdateSources(AppSource.entries)
    val orderedSources = availableSources.sortedByDescending { it in activeSources }

    /** 启动应用专用的本地混合端口，不修改系统代理。 */
    suspend fun startCore() {
        switchError = ""
        busy = true
        try {
            val requestedPort = if (randomPort) 0 else {
                portInput.toIntOrNull()?.takeIf { it in 1024..65535 }
                    ?: throw IllegalArgumentException("端口必须在 1024 到 65535 之间")
            }
            repository.setEnabled(false)
            clash.setMixedPort(requestedPort)
            clash.start(subscriptionInput.ifBlank { subscriptionUrl })
            val actualPort = clash.mixedPort.value
            check(actualPort in 1..65535) { "内核端口无效" }
            repository.setMixedPort(actualPort.toString())
            repository.setType("http")
            repository.setHost("127.0.0.1")
            repository.setPort(actualPort.toString())
            val saved = repository.selectedNode.value
            if (saved.isNotBlank() && clash.nodes.value.contains(saved)) clash.selectNode(saved)
            repository.setBackend(com.app.market.domain.repository.ProxyBackend.SUBSCRIPTION)
            repository.setEnabled(true)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Throwable) {
            runCatching { clash.stop() }
            runCatching { repository.setEnabled(false) }
            switchError = e.message ?: e.toString()
        } finally {
            busy = false
        }
    }

    suspend fun stopCore() {
        busy = true
        try {
            runCatching { clash.stop() }
            repository.setEnabled(false)
        } finally {
            busy = false
        }
    }


    MarketScaffold(
        title = stringResource(Res.string.proxy_title),
        onBack = onBack,
        actions = {
            IconButton(
                onClick = { showCoreDialog = true },
                modifier = Modifier.size(40.dp),
            ) {
                Icon(
                    imageVector = AppIcons.Download,
                    contentDescription = "下载或更新内核",
                    tint = MiuixTheme.colorScheme.onSurface,
                    modifier = Modifier.size(28.dp),
                )
            }
        },
    ) { innerPadding, backdropModifier, scrollBehavior ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .then(backdropModifier)
                .scrollEndHaptic()
                .overScrollVertical()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + PageVerticalPadding,
                bottom = innerPadding.calculateBottomPadding() + PageVerticalPadding,
            ),
        ) {
            // 1) 总开关：启用/断开代理
            item {
                Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    SwitchPreference(
                        title = stringResource(Res.string.proxy_enable),
                        summary = when {
                            running -> "已连接 · " + currentNode
                            clashState == ClashState.STARTING -> stringResource(Res.string.proxy_clash_starting)
                            else -> stringResource(Res.string.proxy_enable_summary)
                        },
                        checked = running,
                        enabled = !busy && clashState != ClashState.STARTING,
                        keepColorsWhenDisabled = true,
                        onCheckedChange = { on ->
                            scope.launch { if (on) startCore() else stopCore() }
                        },
                    )
                }
            }

            // 2) 订阅信息（机场塞在节点列表里的剩余流量 / 到期时间）
            if (subscriptionInfo.isNotEmpty()) {
                item {
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp)
                            .padding(top = 12.dp),
                    ) {
                        SectionHeader(
                            title = "订阅信息",
                            summary = "",
                        )
                        subscriptionInfo.forEach { line ->
                            Text(
                                text = line,
                                style = MiuixTheme.textStyles.body2,
                                color = MiuixTheme.colorScheme.onSurface,
                                modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
                            )
                        }
                    }
                }
            }

            // 3) 订阅与节点
            item {
                Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp)) {
                    SectionHeader(
                        title = stringResource(Res.string.proxy_clash_core),
                        summary = when {
                            coreInfo.downloading -> "正在下载内核 · ${(coreInfo.progress * 100).toInt()}%"
                            coreInfo.restartRequired && !coreInfo.installed -> "内核已卸载，请重启应用"
                            coreInfo.restartRequired -> "新内核已下载，重启应用后生效"
                            coreInfo.installed -> "mihomo ${coreInfo.localVersion}"
                            else -> "未安装内核 · 点击右上角下载"
                        },
                    )
                    TextField(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).textFieldCapsuleMaterial(),
                        value = subscriptionInput,
                        label = stringResource(Res.string.proxy_subscription_url),
                        singleLine = true,
                        onValueChange = {
                            subscriptionInput = it
                            scope.launch { repository.setSubscriptionUrl(subscriptionInput) }
                        },
                        colors = backgroundAwareTextFieldColors(),
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        TextField(
                            modifier = Modifier.weight(1f).textFieldCapsuleMaterial(),
                            value = portInput,
                            label = stringResource(Res.string.proxy_mixed_port),
                            singleLine = true,
                            readOnly = randomPort || running || busy,
                            onValueChange = { portInput = it.filter(Char::isDigit).take(5) },
                            colors = backgroundAwareTextFieldColors(),
                        )
                        Text("随机端口", modifier = Modifier.padding(start = 12.dp, end = 6.dp))
                        AppSwitch(
                            checked = randomPort,
                            enabled = !running && !busy,
                            keepColorsWhenDisabled = true,
                            onCheckedChange = { value -> scope.launch { repository.setRandomPort(value) } },
                        )
                    }
                    if (running && clashNodes.isNotEmpty()) {
                        // 测速：布局与同页其它行一致（左对齐），进度文本平滑撑开
                        BasicComponent(
                            modifier = Modifier.fillMaxWidth(),
                            // 测速进行中整行不可点（之前只是 onClick 里判空，按下去仍有水波纹反馈）
                            enabled = !testing,
                            onClick = {
                                if (!testing) clash.startDelayTest()
                            },
                        ) {
                            Text(
                                text = if (testing) {
                                    stringResource(Res.string.proxy_clash_testing)
                                } else {
                                    stringResource(Res.string.proxy_clash_test)
                                },
                                fontSize = MiuixTheme.textStyles.headline1.fontSize,
                                fontWeight = FontWeight.Medium,
                                color = MiuixTheme.colorScheme.onSurface,
                            )
                            AnimatedVisibility(
                                visible = delays.isNotEmpty() || timeouts.isNotEmpty(),
                                enter = expandVertically(
                                    animationSpec = tween(240, easing = FastOutSlowInEasing),
                                ) + fadeIn(animationSpec = tween(180)),
                                exit = shrinkVertically(
                                    animationSpec = tween(200, easing = FastOutSlowInEasing),
                                ) + fadeOut(animationSpec = tween(120)),
                            ) {
                                Text(
                                    text = if (delays.isEmpty()) "测速失败 ${timeouts.size}/${clashNodes.size}" else delaySummary(delays, clashNodes.size),
                                    fontSize = MiuixTheme.textStyles.body2.fontSize,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                        // 节点切换：与「来源设置」等其它下拉完全同一套写法（AppSpinnerPreference →
                        // miuix GlassDropdownPreference），位置/动画/尺寸全由组件决定，不自绘弹层。
                        // 延迟与超时只作为选项文字的一部分（组件只接受纯字符串）。
                        val nodeNames = clashNodes.distinct()
                        // miuix 的选项行按 216dp 截断，整串超长时会把尾巴（延迟）吃掉。
                        // 所以先按「显示宽度」把名称收短（名称才允许被挤压），再拼延迟 / 超时。
                        val nodeItems = nodeNames.map { name ->
                            val ms = delays[name]
                            when {
                                ms != null -> "${nodeLabelBudget(name, 9.0)} · ${ms}ms"
                                name in timeouts -> "${nodeLabelBudget(name, 10.0)} · 失败"
                                else -> name
                            }
                        }
                        AppSpinnerPreference(
                            items = nodeItems,
                            selectedIndex = nodeNames.indexOf(currentNode).coerceAtLeast(0),
                            title = stringResource(Res.string.proxy_node),
                            onSelectedIndexChange = { index ->
                                val target = nodeNames.getOrNull(index)
                                if (target != null) {
                                    scope.launch {
                                        runCatching { clash.selectNode(target) }
                                            .onSuccess { repository.setSelectedNode(target) }
                                            .onFailure { switchError = it.message ?: it.toString() }
                                    }
                                }
                            },
                        )
                    } else if (running) {
                        Text(
                            text = stringResource(Res.string.proxy_clash_nodes_empty),
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 10.dp),
                        )
                    }
                    // 失败原因只显示短摘要，不把内核整段日志糊到界面上
                    val errorText = switchError.ifBlank { if (clashState == ClashState.FAILED) clashError else "" }
                    if (errorText.isNotBlank()) {
                        com.app.market.ui.component.ErrorDetails(
                            raw = errorText,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 12.dp),
                        )
                    }
                }
            }

            // 3) 生效模式 + 可折叠来源
            item {
                Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    AppSpinnerPreference(
                        title = stringResource(Res.string.proxy_mode),
                        // 传 null 而不是空串：miuix 在有 summary 时才把标题排到上方，
                        // 空串会让标题偏上、看起来没居中
                        summary = null,
                        items = listOf(
                            stringResource(Res.string.proxy_mode_whitelist),
                            stringResource(Res.string.proxy_mode_blacklist),
                        ),
                        selectedIndex = if (mode == ProxyMode.BLACKLIST) 1 else 0,
                        onSelectedIndexChange = {
                            scope.launch {
                                // 只切名单，不强制收起：展开状态保留，内容随模式平滑替换
                                repository.setMode(if (it == 1) ProxyMode.BLACKLIST else ProxyMode.WHITELIST)
                            }
                        },
                    )
                    ExpandableRow(
                        title = stringResource(Res.string.proxy_sources_pick),
                        value = "${activeSources.size}/${availableSources.size}",
                        expanded = sourcesExpanded,
                        onToggle = { sourcesExpanded = !sourcesExpanded },
                    ) {
                        orderedSources.forEach { source ->
                            SwitchPreference(
                                title = appSourceLabel(source),
                                summary = "",
                                checked = source in activeSources,
                                onCheckedChange = { checked ->
                                    scope.launch { repository.setSourceIncluded(source, checked) }
                                },
                            )
                        }
                    }
                }
            }
        }
    }

    GlassAwareDialog(
        show = showCoreDialog,
        title = "mihomo 内核",
        onDismissRequest = { showCoreDialog = false },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                text = when {
                    uninstallingCore -> "正在卸载内核…"
                    coreInfo.downloading -> "正在下载 · ${(coreInfo.progress * 100).toInt()}%"
                    checkingCore -> "正在检查内核更新…"
                    coreInfo.installed -> "已安装 ${coreInfo.localVersion}"
                    else -> "尚未安装内核"
                },
                style = MiuixTheme.textStyles.body1,
            )
            if (coreInfo.latestVersion.isNotBlank()) {
                Text("最新版本 ${coreInfo.latestVersion}", style = MiuixTheme.textStyles.body2)
            }
            if (coreInfo.restartRequired) {
                Text(
                    text = if (coreInfo.installed) "新内核已下载，重启应用后生效。" else "内核已卸载，请重启应用以完成卸载。",
                    style = MiuixTheme.textStyles.body2,
                )
            }
            if (coreInfo.error.isNotBlank()) {
                com.app.market.ui.component.ErrorDetails(
                    raw = coreInfo.error,
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                )
            }
            if (coreInfo.installed) {
                AppTextButton(
                    text = if (uninstallingCore) "卸载中…" else "卸载内核",
                    enabled = !checkingCore && !coreInfo.downloading && !busy,
                    onClick = {
                        scope.launch {
                            busy = true
                            uninstallingCore = true
                            switchError = ""
                            try {
                                repository.setEnabled(false)
                                clash.uninstallCore()
                            } catch (error: kotlinx.coroutines.CancellationException) {
                                throw error
                            } catch (error: Exception) {
                                switchError = error.message ?: "卸载内核失败，请重试"
                            } finally {
                                uninstallingCore = false
                                busy = false
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AppTextButton(
                    text = "关闭",
                    onClick = { showCoreDialog = false },
                    modifier = Modifier.weight(1f),
                )
                AppTextButton(
                    text = when {
                        coreInfo.downloading -> "下载中…"
                        coreInfo.updateAvailable -> "更新内核"
                        coreInfo.installed -> "重新下载"
                        else -> "下载内核"
                    },
                    enabled = !checkingCore && !coreInfo.downloading && !busy,
                    onClick = { scope.launch { clash.downloadCore() } },
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** 「12/87 · 最快 96 · 平均 143 ms」；只测到一半也照样显示。 */
/**
 * 按「显示宽度」截断节点名，给延迟腾出位置。
 *
 * 中日韩/全角字符算 1 个单位，ASCII 算 0.5 个单位（大致等于 body1 字号的宽度比）；
 * 超出 [budget] 就用省略号收尾，保证拼上「 · 1155ms」后整串不会被 miuix 的 216dp 上限截掉。
 */
private fun nodeLabelBudget(name: String, budget: Double): String {
    var units = 0.0
    val sb = StringBuilder()
    for (ch in name) {
        val w = if (ch.code < 0x2E80) 0.5 else 1.0
        if (units + w > budget) {
            sb.append('…')
            return sb.toString()
        }
        sb.append(ch)
        units += w
    }
    return name
}

private fun delaySummary(delays: Map<String, Int>, total: Int): String {
    if (delays.isEmpty()) return ""
    val sorted = delays.values.sorted()
    val avg = sorted.average().toInt()
    return "${sorted.size}/$total · 最快 ${sorted.first()} · 平均 $avg ms"
}

/**
 * 卡片内的分组标题。
 *
 * 字号与 miuix `BasicComponent` 的 title/summary 完全一致（headline1 / body2）——
 * 之前这里用了 body2 / footnote1，比卡片里其它行的标题小一大截，看起来像两套字体。
 */
@Composable
private fun SectionHeader(title: String, summary: String) {
    Text(
        text = title,
        fontSize = MiuixTheme.textStyles.headline1.fontSize,
        fontWeight = FontWeight.Medium,
        color = MiuixTheme.colorScheme.onSurface,
        modifier = Modifier.padding(
            start = 16.dp,
            end = 16.dp,
            top = 12.dp,
            bottom = if (summary.isBlank()) 6.dp else 2.dp,
        ),
    )
    if (summary.isNotBlank()) {
        Text(
            text = summary,
            fontSize = MiuixTheme.textStyles.body2.fontSize,
            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp),
        )
    }
}

/**
 * 扁平的可展开行。
 *
 * 底层用 miuix 的 [BasicComponent]，行高/内边距/标题字号与同页 [WindowDropdownPreference] 一致；
 * 右侧值与指示器逐字段照抄其内部实现（body2 字号、onSurfaceVariantActions 颜色、
 * 末尾 8dp 内缩、↕ 上下双箭头），保证整页视觉统一。
 */
@Composable
private fun ExpandableRow(
    title: String,
    value: String,
    expanded: Boolean,
    onToggle: () -> Unit,
    content: @Composable () -> Unit,
) {
    val actionColor = MiuixTheme.colorScheme.onSurfaceVariantActions
    val colorFilter = remember(actionColor) { ColorFilter.tint(actionColor) }
    // 收起时箭头指向下、展开时指向上（同一枚右箭头旋转实现，过渡带动画）
    val arrowRotation by animateFloatAsState(
        targetValue = if (expanded) 270f else 90f,
        animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        label = "expandArrow",
    )

    BasicComponent(
        title = title,
        endActions = {
            Text(
                text = value,
                modifier = Modifier
                    .padding(end = 8.dp)
                    .align(Alignment.CenterVertically)
                    .weight(1f, fill = false),
                fontSize = MiuixTheme.textStyles.body2.fontSize,
                color = actionColor,
                textAlign = TextAlign.End,
            )
            Image(
                modifier = Modifier
                    .padding(end = 8.dp)
                    .size(width = 10.dp, height = 16.dp)
                    .rotate(arrowRotation)
                    .align(Alignment.CenterVertically),
                imageVector = AppIcons.Basic.ArrowRight,
                colorFilter = colorFilter,
                contentDescription = null,
            )
        },
        onClick = onToggle,
    )

    AnimatedVisibility(
        visible = expanded,
        enter = expandVertically(
            animationSpec = tween(durationMillis = 240, easing = FastOutSlowInEasing),
        ) + fadeIn(animationSpec = tween(durationMillis = 180)),
        exit = shrinkVertically(
            animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
        ) + fadeOut(animationSpec = tween(durationMillis = 120)),
    ) {
        Column { content() }
    }
}