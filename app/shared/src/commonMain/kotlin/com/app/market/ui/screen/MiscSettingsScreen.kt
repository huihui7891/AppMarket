package com.app.market.ui.screen

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.market.resources.Res
import com.app.market.resources.oobe_reopen
import com.app.market.resources.oobe_reopen_summary
import com.app.market.resources.misc
import com.app.market.resources.page_cache
import com.app.market.resources.page_cache_summary
import com.app.market.resources.clear_cache
import com.app.market.resources.clear_cache_summary
import com.app.market.resources.logs
import com.app.market.resources.logs_summary
import com.app.market.resources.performance_stats
import com.app.market.resources.performance_stats_summary
import com.app.market.resources.log_limit
import com.app.market.resources.log_limit_summary
import com.app.market.resources.log_limit_unlimited
import com.app.market.resources.misc_share_log
import com.app.market.resources.misc_share_log_summary
import com.app.market.resources.strip_name_subtitle
import com.app.market.resources.strip_name_subtitle_summary
import com.app.market.ui.component.MarketScaffold
import com.app.market.ui.component.AppSpinnerPreference
import com.app.market.ui.component.PageVerticalPadding
import com.app.market.viewmodel.UpdatesViewModel
import com.app.market.i18n.appStringResource as stringResource
import com.app.market.ui.component.BackgroundAwareCard as Card
import com.app.market.ui.component.AppSwitchPreference as SwitchPreference
import com.app.market.ui.component.AppArrowPreference as ArrowPreference
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

/**
 * 杂项二级页 —— 「通用」分类里挪出来的开关：
 * 名称精简 / 日志（精确搜索在「搜索」分类）。
 */
@Composable
fun MiscSettingsScreen(
    onBack: () -> Unit,
    onOpenOobe: () -> Unit,
    updatesViewModel: UpdatesViewModel,
) {
    val stripAppNameSubtitle by updatesViewModel.stripAppNameSubtitle.collectAsStateWithLifecycle()
    val pageCacheEnabled by updatesViewModel.pageCacheEnabled.collectAsStateWithLifecycle()
    val logEnabled by updatesViewModel.logEnabled.collectAsStateWithLifecycle()

    MarketScaffold(title = stringResource(Res.string.misc), onBack = onBack) { innerPadding, scrollBehavior ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .scrollEndHaptic()
                .overScrollVertical()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(
                start = PageVerticalPadding,
                end = PageVerticalPadding,
                top = innerPadding.calculateTopPadding() + PageVerticalPadding,
                bottom = innerPadding.calculateBottomPadding() + PageVerticalPadding,
            ),
        ) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    SwitchPreference(
                        title = stringResource(Res.string.strip_name_subtitle),
                        summary = stringResource(Res.string.strip_name_subtitle_summary),
                        checked = stripAppNameSubtitle,
                        onCheckedChange = updatesViewModel::setStripAppNameSubtitle,
                    )
                    SwitchPreference(
                        title = stringResource(Res.string.page_cache),
                        summary = stringResource(Res.string.page_cache_summary),
                        checked = pageCacheEnabled,
                        onCheckedChange = updatesViewModel::setPageCacheEnabled,
                    )
                    ArrowPreference(
                        title = stringResource(Res.string.clear_cache),
                        summary = stringResource(Res.string.clear_cache_summary),
                        onClick = updatesViewModel::clearPageCaches,
                    )
                    SwitchPreference(
                        title = stringResource(Res.string.logs),
                        summary = stringResource(Res.string.logs_summary),
                        checked = logEnabled,
                        onCheckedChange = updatesViewModel::setLogEnabled,
                    )
                    AnimatedVisibility(
                        visible = logEnabled,
                        enter = expandVertically(tween(200)) + fadeIn(tween(200)),
                        exit = shrinkVertically(tween(150)) + fadeOut(tween(150)),
                    ) {
                        Column(Modifier.fillMaxWidth()) {
                            val performanceStats by updatesViewModel.performanceStats.collectAsStateWithLifecycle()
                            SwitchPreference(
                                title = stringResource(Res.string.performance_stats),
                                summary = stringResource(Res.string.performance_stats_summary),
                                checked = performanceStats,
                                onCheckedChange = updatesViewModel::setPerformanceStats,
                            )
                            val logMaxSize by updatesViewModel.logMaxSize.collectAsStateWithLifecycle()
                            // 日志限制档位：字节数 → 显示文案（0 = 不限制）
                            val logLimitValues = listOf(256 * 1024, 1024 * 1024, 4 * 1024 * 1024, 16 * 1024 * 1024, 0)
                            val logLimitLabels = listOf("256 KB", "1 MB", "4 MB", "16 MB", stringResource(Res.string.log_limit_unlimited))
                            AppSpinnerPreference(
                                items = logLimitLabels,
                                selectedIndex = logLimitValues.indexOf(logMaxSize).let { if (it >= 0) it else 1 },
                                title = stringResource(Res.string.log_limit),
                                summary = stringResource(Res.string.log_limit_summary),
                                onSelectedIndexChange = { updatesViewModel.setLogMaxSize(logLimitValues[it]) },
                            )
                            ArrowPreference(
                                title = stringResource(Res.string.misc_share_log),
                                summary = stringResource(Res.string.misc_share_log_summary),
                                onClick = { updatesViewModel.shareLogFile() },
                            )
                        }
                    }
                    ArrowPreference(
                        title = stringResource(Res.string.oobe_reopen),
                        summary = stringResource(Res.string.oobe_reopen_summary),
                        onClick = onOpenOobe,
                    )
                }
            }
        }
    }
}