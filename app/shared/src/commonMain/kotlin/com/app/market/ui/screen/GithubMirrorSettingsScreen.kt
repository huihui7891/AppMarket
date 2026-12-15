package com.app.market.ui.screen

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.market.domain.repository.ProxySettingsRepository
import com.app.market.resources.Res
import com.app.market.resources.proxy_github_mirror
import com.app.market.resources.proxy_github_mirror_enable
import com.app.market.resources.proxy_github_mirror_enable_summary
import com.app.market.ui.component.AppSwitchPreference as SwitchPreference
import com.app.market.ui.component.MarketScaffold
import com.app.market.ui.component.PageVerticalPadding
import com.app.market.ui.component.backgroundAwareTextFieldColors
import com.app.market.ui.component.textFieldCapsuleMaterial
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import org.koin.compose.koinInject
import com.app.market.ui.component.BackgroundAwareCard as Card
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

/** 设置 → 通用 → GitHub 镜像，控制应用内的 GitHub 公开请求。 */
@Composable
fun GithubMirrorSettingsScreen(onBack: () -> Unit) {
    val repository = koinInject<ProxySettingsRepository>()
    val enabled by repository.githubMirrorEnabled.collectAsStateWithLifecycle()
    val savedMirror by repository.githubMirror.collectAsStateWithLifecycle()
    var mirrorInput by remember(savedMirror) { mutableStateOf(savedMirror) }
    val scope = rememberCoroutineScope()

    MarketScaffold(title = stringResource(Res.string.proxy_github_mirror), onBack = onBack) { innerPadding, backdropModifier, scrollBehavior ->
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
            item {
                Card(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp)) {
                    SwitchPreference(
                        title = stringResource(Res.string.proxy_github_mirror_enable),
                        summary = stringResource(Res.string.proxy_github_mirror_enable_summary),
                        checked = enabled,
                        onCheckedChange = { scope.launch { repository.setGithubMirrorEnabled(it) } },
                    )
                    TextField(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).textFieldCapsuleMaterial(),
                        value = mirrorInput,
                        label = stringResource(Res.string.proxy_github_mirror),
                        singleLine = true,
                        onValueChange = {
                            mirrorInput = it
                            scope.launch { repository.setGithubMirror(it) }
                        },
                        colors = backgroundAwareTextFieldColors(),
                    )
                }
            }
        }
    }
}
