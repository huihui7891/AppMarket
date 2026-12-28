package com.app.market.ui.component

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.app.market.domain.model.download.DownloadPhase
import com.app.market.viewmodel.SELF_UPDATE_APP_ID
import com.app.market.domain.model.download.DownloadState
import com.app.market.i18n.appStringResource as stringResource
import com.app.market.resources.Res
import com.app.market.resources.download
import com.app.market.resources.multi_select_all
import com.app.market.resources.nav_search
import top.yukonga.miuix.kmp.basic.Icon
import top.yukonga.miuix.kmp.basic.Text
import com.app.market.ui.theme.isGlassMode
import top.yukonga.miuix.kmp.glass.GlassIconButton
import top.yukonga.miuix.kmp.glass.GlassTopAppBarDefaults
import top.yukonga.miuix.kmp.theme.MiuixTheme
import com.app.market.ui.component.AppIcons

/**
 * 顶栏右上角的下载入口：
 * - 无下载：普通下载图标
 * - 有下载时显示应用图标与进度环，并在有速度时显示总下载速度。
 */
@Composable
fun DownloadStatusButton(
    states: Collection<DownloadState>,
    iconOverrides: Map<String, String> = emptyMap(),
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 只显示一个图标：优先正在下载的那个，其次按相位优先级。
    // 暂停（PAUSED）不算「正在下载」——没有真正在跑的任务时回到普通下载图标，
    // 避免右上角一直挂着某个应用的图标（哪怕它早就暂停/放进队列了）。
    val active = remember(states) {
        states.filter { it.phase in RunningPhases }
            .sortedBy { RunningPhases.indexOf(it.phase) }
            .firstOrNull()
    }
    val totalSpeed = remember(states) {
        states.filter { it.phase == DownloadPhase.DOWNLOADING }.sumOf { it.speedBps }
    }
    // 进度环统一用主题色，不再按应用图标取色
    val ringColor = MiuixTheme.colorScheme.primary
    // 外框保持顶栏按钮尺寸；速度作为独立一行显示在 28dp 图标下方。
    val buttonSize = GlassTopAppBarDefaults.ButtonSize

    TopRightActionShell(onClick = onClick, modifier = modifier.size(buttonSize)) {
        if (active == null) {
            Icon(
                imageVector = AppIcons.Download,
                contentDescription = stringResource(Res.string.download),
                tint = MiuixTheme.colorScheme.onSurface,
                modifier = Modifier.size(28.dp),
            )
        } else {
            val progress = animatedDownloadProgress(active)
            Box(modifier = Modifier.size(28.dp), contentAlignment = Alignment.Center) {
                val icon = if (active.appId == SELF_UPDATE_APP_ID) SelfAppIconMarker
                    else iconOverrides[active.packageName] ?: active.icon
                AppIcon(
                    url = icon,
                    contentDescription = active.displayName,
                    size = 20.dp,
                    modifier = Modifier.size(20.dp),
                    circular = true,
                )
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokePx = 2.5.dp.toPx()
                    val inset = strokePx / 2f
                    val fraction = progress.value
                    if (fraction > 0f) {
                        drawArc(
                            color = ringColor,
                            startAngle = -90f,
                            sweepAngle = 360f * fraction,
                            useCenter = false,
                            topLeft = Offset(inset, inset),
                            size = Size(size.width - strokePx, size.height - strokePx),
                            style = Stroke(width = strokePx, cap = StrokeCap.Round),
                        )
                    }
                }
            }
            if (totalSpeed > 0L) {
                Text(
                    text = formatSpeed(totalSpeed),
                    modifier = Modifier.fillMaxWidth(),
                    color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                    fontSize = 9.sp,
                    lineHeight = 10.sp,
                    maxLines = 1,
                    softWrap = false,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

/** 计入「正在下载」的相位：暂停不算，没有在跑的任务就不显示应用图标。 */
private val RunningPhases = listOf(
    DownloadPhase.DOWNLOADING,
    DownloadPhase.QUEUED,
    DownloadPhase.INSTALLING,
    DownloadPhase.AWAITING_USER_ACTION,
)

/**
 * 顶栏右上角的搜索入口：与下载入口同尺寸的无水波纹图标按钮。
 */
@Composable
fun TopRightSearchButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    TopRightActionShell(onClick = onClick, modifier = modifier) {
        Icon(
            imageVector = AppIcons.Search,
            contentDescription = stringResource(Res.string.nav_search),
            tint = MiuixTheme.colorScheme.onSurface,
            modifier = Modifier.size(28.dp),
        )
    }
}


/**
 * 多选模式右上角的「全选」图标按钮：与搜索入口同规格的无水波纹图标按钮。
 */
@Composable
fun TopRightSelectAllButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
) {
    TopRightActionShell(onClick = onClick, modifier = modifier) {
        Icon(
            imageVector = AppIcons.SelectAll,
            contentDescription = stringResource(Res.string.multi_select_all),
            // 未全选用普通色，全部选中后才变主题蓝
            tint = if (active) MiuixTheme.colorScheme.primary else MiuixTheme.colorScheme.onSurfaceVariantActions,
            modifier = Modifier.size(28.dp),
        )
    }
}
/** Shared top-bar touch target; callers own their icon and status content. */
@Composable
private fun TopRightActionShell(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    if (LocalMainTabActions.current == null) {
        // 已忽略应用等子页仍使用原来的无水波纹按钮。
        Column(
            modifier = modifier
                .clickable(interactionSource = null, indication = null, onClick = onClick)
                .width(48.dp)
                .padding(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            content = content,
        )
    } else if (isGlassMode()) {
        // 圆形玻璃由 MainTabScaffold 绘制，按钮本身不再添加材质和阴影。
        GlassIconButton(
            onClick = onClick,
            modifier = modifier,
            surfaceAlpha = 0f,
            fill = androidx.compose.ui.graphics.Color.Transparent,
            stroke = null,
            shadow = null,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, content = content)
        }
    } else {
        GlassIconButton(onClick = onClick, modifier = modifier) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, content = content)
        }
    }
}
