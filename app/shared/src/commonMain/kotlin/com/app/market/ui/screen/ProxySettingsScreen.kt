package com.app.market.ui.screen

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.ColorFilter
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.basic.ArrowRight
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Column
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
import com.app.market.resources.proxy_clash_core
import com.app.market.resources.proxy_clash_core_summary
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
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.DropdownArrowEndAction
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.preference.SwitchPreference
import top.yukonga.miuix.kmp.preference.WindowDropdownPreference
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

/**
 * 代理设置二级页 —— 内置 Clash 内核的前端。
 *
 * 结构：总开关（= 内核启停 + 接管系统代理）→ Clash（订阅 / 端口 / 测速 / 节点）
 * → 生效模式 + 可折叠来源。白名单与黑名单各存一份，互不覆盖。
 */
@Composable
fun ProxySettingsScreen(onBack: () -> Unit) {
    val repository = koinInject<ProxySettingsRepository>()
    val mode by repository.mode.collectAsStateWithLifecycle()
    val whitelist by repository.whitelist.collectAsStateWithLifecycle()
    val blacklist by repository.blacklist.collectAsStateWithLifecycle()
    val subscriptionUrl by repository.subscriptionUrl.collectAsStateWithLifecycle()
    val savedPort by repository.mixedPort.collectAsStateWithLifecycle()

    val clash = koinInject<ClashCoreController>()
    val clashState by clash.state.collectAsStateWithLifecycle()
    val clashPort by clash.mixedPort.collectAsStateWithLifecycle()
    val clashError by clash.lastError.collectAsStateWithLifecycle()
    val clashNodes by clash.nodes.collectAsStateWithLifecycle()
    val currentNode by clash.selectedNode.collectAsStateWithLifecycle()
    val delays by clash.delays.collectAsStateWithLifecycle()
    val testing by clash.testing.collectAsStateWithLifecycle()

    val scope = rememberCoroutineScope()
    var subscriptionInput by remember(subscriptionUrl) { mutableStateOf(subscriptionUrl) }
    var portInput by remember { mutableStateOf(savedPort) }
    // 只有用户真的改过端口才自动重启内核。否则页面首次打开时，
    // 设置里保存的旧端口与内核随机分配的端口不一致，会误触发一次重启 —— 重启期间代理是断的。
    var portEdited by remember { mutableStateOf(false) }
    var switchError by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var sourcesExpanded by remember { mutableStateOf(false) }

    // 设置异步加载完成后回填输入框（用户已经开始编辑就不再覆盖）
    LaunchedEffect(savedPort) {
        if (!portEdited && portInput != savedPort) portInput = savedPort
    }

    val running = clashState == ClashState.RUNNING
    // 当前生效模式对应的那份名单
    val activeSources = if (mode == ProxyMode.WHITELIST) whitelist else blacklist
    // 已选中的排在最前，其余按来源顺序
    // 已下架的来源（F-Droid / IzzyOnDroid / 清华镜像 / 360）不再出现在代理来源列表
    val availableSources = AppSource.entries.filterNot { it in AppSource.Disabled }
    val orderedSources = availableSources.sortedByDescending { it in activeSources }

    /** 起内核并把系统代理指向它（端口由内核决定，可能随机）。 */
    suspend fun startCore() {
        switchError = ""
        busy = true
        try {
            clash.setMixedPort(portInput.toIntOrNull() ?: 0)
            clash.start(subscriptionInput.ifBlank { subscriptionUrl })
            // 端口留空时内核会随机分配，把实际端口写回输入框和设置，否则界面上永远是空的
            val actualPort = clash.mixedPort.value
            if (actualPort > 0) {
                portInput = actualPort.toString()
                repository.setMixedPort(actualPort.toString())
            }
            repository.setType("http")
            repository.setHost("127.0.0.1")
            repository.setPort(actualPort.toString())
            repository.setEnabled(true)
            val saved = repository.selectedNode.value
            if (saved.isNotBlank() && clash.nodes.value.contains(saved)) clash.selectNode(saved)
        } catch (e: Throwable) {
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

    // 端口改动后重启内核生效（防抖：还在输入时不打断）
    LaunchedEffect(portInput, running, portEdited) {
        if (!portEdited || !running) return@LaunchedEffect
        val target = portInput.toIntOrNull() ?: return@LaunchedEffect
        if (target == clashPort) return@LaunchedEffect
        delay(900)
        if (portInput.toIntOrNull() != target) return@LaunchedEffect
        if (clash.mixedPort.value == target) return@LaunchedEffect
        startCore()
    }

    MarketScaffold(
        title = stringResource(Res.string.proxy_title),
        onBack = onBack,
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
            // 1) 总开关：内核启停 + 系统代理接管合二为一
            item {
                Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    SwitchPreference(
                        title = stringResource(Res.string.proxy_enable),
                        summary = if (running) {
                            "内核运行中 · 端口 $clashPort"
                        } else {
                            stringResource(Res.string.proxy_enable_summary)
                        },
                        checked = running,
                        enabled = !busy && clashState != ClashState.STARTING,
                        onCheckedChange = { on ->
                            scope.launch { if (on) startCore() else stopCore() }
                        },
                    )
                }
            }

            // 2) 内置 Clash 内核
            item {
                Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp)) {
                    SectionHeader(
                        title = stringResource(Res.string.proxy_clash_core),
                        summary = stringResource(Res.string.proxy_clash_core_summary),
                    )
                    TextField(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                        value = subscriptionInput,
                        label = stringResource(Res.string.proxy_subscription_url),
                        singleLine = true,
                        onValueChange = {
                            subscriptionInput = it.trim()
                            scope.launch { repository.setSubscriptionUrl(subscriptionInput) }
                        },
                    )
                    TextField(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                        value = portInput,
                        label = stringResource(Res.string.proxy_mixed_port),
                        singleLine = true,
                        onValueChange = {
                            portInput = it.filter { ch -> ch.isDigit() }.take(5)
                            portEdited = true
                            scope.launch { repository.setMixedPort(portInput) }
                        },
                    )
                    if (running && clashNodes.isNotEmpty()) {
                        // 测速：布局与同页其它行一致（左对齐），进度文本平滑撑开
                        BasicComponent(
                            modifier = Modifier.fillMaxWidth(),
                            onClick = {
                                if (!testing) {
                                    scope.launch { runCatching { clash.testDelays() } }
                                }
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
                                visible = delays.isNotEmpty(),
                                enter = expandVertically(
                                    animationSpec = tween(240, easing = FastOutSlowInEasing),
                                ) + fadeIn(animationSpec = tween(180)),
                                exit = shrinkVertically(
                                    animationSpec = tween(200, easing = FastOutSlowInEasing),
                                ) + fadeOut(animationSpec = tween(120)),
                            ) {
                                Text(
                                    text = delaySummary(delays, clashNodes.size),
                                    fontSize = MiuixTheme.textStyles.body2.fontSize,
                                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                                )
                            }
                        }
                        // 节点切换：下拉里带延迟；「自动选择」是内核里的 url-test 组
                        val items = clashNodes.map { name ->
                            val ms = delays[name]
                            if (ms != null) "$name  ·  $ms ms" else name
                        }
                        val selectedIndex = clashNodes.indexOf(currentNode).coerceAtLeast(0)
                        WindowDropdownPreference(
                            title = stringResource(Res.string.proxy_node),
                            summary = currentNode,
                            items = items,
                            selectedIndex = selectedIndex,
                            maxHeight = 380.dp,
                            onSelectedIndexChange = { index ->
                                val target = clashNodes.getOrNull(index)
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
                        Text(
                            text = errorText.lineSequence().firstOrNull().orEmpty().take(120),
                            style = MiuixTheme.textStyles.footnote1,
                            color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 12.dp),
                        )
                    }
                }
            }

            // 3) 生效模式 + 可折叠来源
            item {
                Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    WindowDropdownPreference(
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
}

/** 「12/87 · 最快 96 · 平均 143 ms」；只测到一半也照样显示。 */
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
                imageVector = MiuixIcons.Basic.ArrowRight,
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
