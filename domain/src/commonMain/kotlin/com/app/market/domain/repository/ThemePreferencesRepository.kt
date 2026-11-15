package com.app.market.domain.repository

import com.app.market.domain.model.theme.DownloadSourceBadge
import com.app.market.domain.model.theme.ThemeColorMode
import com.app.market.domain.model.theme.ThemeColorSource
import com.app.market.domain.model.theme.ThemeColorSpec
import com.app.market.domain.model.theme.ThemePaletteStyle
import kotlinx.coroutines.flow.StateFlow

/** Persisted appearance and navigation preferences shared by all UI targets. */
interface ThemePreferencesRepository {
    val initialized: StateFlow<Boolean>
    val enableBlur: StateFlow<Boolean>
    val enableFloatingBottomBar: StateFlow<Boolean>
    val enableFloatingBottomBarBlur: StateFlow<Boolean>
    val enableNavigationBadge: StateFlow<Boolean>
    val navRailExpanded: StateFlow<Boolean>
    val enablePredictiveBack: StateFlow<Boolean>
    val pageScale: StateFlow<Float>
    val colorMode: StateFlow<ThemeColorMode>
    val colorSource: StateFlow<ThemeColorSource>
    val seedColor: StateFlow<Long?>
    val paletteStyle: StateFlow<ThemePaletteStyle>
    val colorSpec: StateFlow<ThemeColorSpec>
    val amoledDark: StateFlow<Boolean>

    /** 更新 / 下载安装历史里的来源标记样式。 */
    val downloadSourceBadge: StateFlow<DownloadSourceBadge>

    /** 处于隐藏状态的底栏标签 key（见 BottomBarTab）。 */
    val hiddenTabs: StateFlow<Set<String>>
    suspend fun setEnableBlur(value: Boolean)
    suspend fun setEnableFloatingBottomBar(value: Boolean)
    suspend fun setEnableFloatingBottomBarBlur(value: Boolean)
    suspend fun setEnableNavigationBadge(value: Boolean)
    suspend fun setNavRailExpanded(value: Boolean)
    suspend fun setEnablePredictiveBack(value: Boolean)
    suspend fun setPageScale(value: Float)
    suspend fun setColorMode(value: ThemeColorMode)
    suspend fun setColorSource(value: ThemeColorSource)
    suspend fun setSeedColor(value: Long?)
    suspend fun setPaletteStyle(value: ThemePaletteStyle)
    suspend fun setColorSpec(value: ThemeColorSpec)
    suspend fun setAmoledDark(value: Boolean)
    suspend fun setDownloadSourceBadge(value: DownloadSourceBadge)
    suspend fun setTabHidden(key: String, hidden: Boolean)
}
