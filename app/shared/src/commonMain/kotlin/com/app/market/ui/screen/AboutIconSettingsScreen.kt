package com.app.market.ui.screen

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import com.app.market.platform.AboutIconPreferences
import com.app.market.resources.Res
import com.app.market.resources.about_icon_settings
import com.app.market.ui.component.BackgroundAwareCard
import com.app.market.ui.component.MarketScaffold
import com.app.market.ui.component.PageVerticalPadding
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

@Composable
internal fun AboutIconSettingsScreen(onBack: () -> Unit) {
    MarketScaffold(title = stringResource(Res.string.about_icon_settings), onBack = onBack) { innerPadding, backdropModifier, scrollBehavior ->
        LazyColumn(
            modifier = Modifier.fillMaxSize()
                .then(backdropModifier)
                .scrollEndHaptic()
                .overScrollVertical()
                .nestedScroll(scrollBehavior.nestedScrollConnection),
            contentPadding = PaddingValues(
                top = innerPadding.calculateTopPadding() + PageVerticalPadding,
                bottom = innerPadding.calculateBottomPadding() + PageVerticalPadding,
            ),
        ) {
            item {
                BackgroundAwareCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    AboutIconPreferences()
                }
            }
        }
    }
}
