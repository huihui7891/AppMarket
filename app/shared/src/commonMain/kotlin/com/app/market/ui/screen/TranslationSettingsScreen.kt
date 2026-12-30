package com.app.market.ui.screen

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.market.domain.model.translation.TranslationProvider
import com.app.market.resources.translation
import com.app.market.resources.translation_google
import com.app.market.resources.translation_microsoft
import com.app.market.resources.translation_ai
import com.app.market.resources.translation_engine
import com.app.market.resources.translation_engine_summary
import com.app.market.resources.api_endpoint
import com.app.market.resources.api_key
import com.app.market.resources.model_id
import com.app.market.resources.fetching_models
import com.app.market.resources.fetch_models
import com.app.market.resources.fetch_models_failed
import com.app.market.resources.select_model
import com.app.market.resources.translation_prompt
import com.app.market.resources.testing
import com.app.market.resources.test_connection
import com.app.market.resources.available_result
import com.app.market.resources.test_failed
import com.app.market.resources.Res
import com.app.market.i18n.appGetString
import com.app.market.i18n.appStringResource as stringResource
import com.app.market.domain.repository.TranslationRepository
import com.app.market.ui.util.translationMessage
import com.app.market.ui.util.translationTarget
import com.app.market.ui.component.AppSpinnerPreference
import com.app.market.ui.component.AppTextButton
import com.app.market.ui.component.AppTextField
import com.app.market.ui.component.MarketScaffold
import com.app.market.ui.component.PageVerticalPadding
import kotlinx.coroutines.launch
import org.koin.compose.koinInject
import com.app.market.ui.component.BackgroundAwareCard as Card
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.utils.overScrollVertical
import top.yukonga.miuix.kmp.utils.scrollEndHaptic

/** 设置 → 通用 → 翻译：选引擎 + AI 端点配置（详情页右上角翻译按钮用这套配置）。 */
@Composable
fun TranslationSettingsScreen(onBack: () -> Unit) {
    val translations = koinInject<TranslationRepository>()
    val target = translationTarget()
    val provider by translations.provider.collectAsStateWithLifecycle()
    val aiBaseUrl by translations.aiBaseUrl.collectAsStateWithLifecycle()
    val aiApiKey by translations.aiApiKey.collectAsStateWithLifecycle()
    val aiModel by translations.aiModel.collectAsStateWithLifecycle()
    val aiPrompt by translations.aiPrompt.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    val testScope = key(target) { rememberCoroutineScope() }
    var baseUrlDraft by remember(aiBaseUrl) { mutableStateOf(aiBaseUrl) }
    var apiKeyDraft by remember(aiApiKey) { mutableStateOf(aiApiKey) }
    var modelDraft by remember(aiModel) { mutableStateOf(aiModel) }
    // 翻译提示词展示生效中的提示词（默认提示词原文），用户直接在此修改；
    // 只在未编辑过时跟随 aiPrompt（异步加载的已存值），编辑后不被回写覆盖。
    var promptDraft by remember(target) { mutableStateOf(aiPrompt.ifBlank { target.defaultPrompt }) }
    var promptEdited by remember(target) { mutableStateOf(false) }
    LaunchedEffect(aiPrompt, target) {
        if (!promptEdited) promptDraft = aiPrompt.ifBlank { target.defaultPrompt }
    }
    var models by remember { mutableStateOf<List<String>>(emptyList()) }
    var testResult by remember(target) { mutableStateOf("") }
    var testFailed by remember(target) { mutableStateOf(false) }
    var busy by remember(target) { mutableStateOf(false) }

    MarketScaffold(title = stringResource(Res.string.translation), onBack = onBack) { innerPadding, scrollBehavior ->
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Card(modifier = Modifier.fillMaxWidth()) {
                    AppSpinnerPreference(
                        items = listOf(
                            stringResource(Res.string.translation_google),
                            stringResource(Res.string.translation_microsoft),
                            stringResource(Res.string.translation_ai),
                        ),
                        selectedIndex = provider.ordinal,
                        title = stringResource(Res.string.translation_engine),
                        summary = stringResource(Res.string.translation_engine_summary),
                        onSelectedIndexChange = { index ->
                            val selected = TranslationProvider.entries.getOrNull(index) ?: return@AppSpinnerPreference
                            scope.launch { translations.setProvider(selected) }
                        },
                    )
                }
            }
            item(key = "ai-settings") {
                AnimatedVisibility(
                    visible = provider == TranslationProvider.AI,
                    enter = expandVertically(tween(200)) + fadeIn(tween(200)),
                    exit = shrinkVertically(tween(150)) + fadeOut(tween(150)),
                ) {
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            AppTextField(
                                value = baseUrlDraft,
                                onValueChange = {
                                    baseUrlDraft = it
                                    scope.launch { translations.setAiBaseUrl(it) }
                                },
                                label = stringResource(Res.string.api_endpoint),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            AppTextField(
                                value = apiKeyDraft,
                                onValueChange = {
                                    apiKeyDraft = it
                                    scope.launch { translations.setAiApiKey(it) }
                                },
                                label = stringResource(Res.string.api_key),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
                            ) {
                                AppTextField(
                                    value = modelDraft,
                                    onValueChange = {
                                        modelDraft = it
                                        scope.launch { translations.setAiModel(it) }
                                    },
                                    label = stringResource(Res.string.model_id),
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )
                                AppTextButton(
                                    text = if (busy) stringResource(Res.string.fetching_models) else stringResource(Res.string.fetch_models),
                                    enabled = !busy,
                                    glassCapsule = true,
                                    glassCornerRadius = 50.dp,
                                    onClick = {
                                        busy = true
                                        testResult = ""
                                        testScope.launch {
                                            runCatching { translations.fetchModels() }
                                                .onSuccess { models = it }
                                                .onFailure {
                                                    testFailed = true
                                                    testResult = it.translationMessage(Res.string.fetch_models_failed)
                                                }
                                            busy = false
                                        }
                                    },
                                )
                            }
                            if (models.isNotEmpty()) {
                                AppSpinnerPreference(
                                    items = models,
                                    selectedIndex = models.indexOf(modelDraft).coerceAtLeast(0),
                                    title = stringResource(Res.string.select_model),
                                    showValue = true,
                                    onSelectedIndexChange = { index ->
                                        val picked = models.getOrNull(index) ?: return@AppSpinnerPreference
                                        modelDraft = picked
                                        scope.launch { translations.setAiModel(picked) }
                                    },
                                )
                            }
                            AppTextField(
                                value = promptDraft,
                                onValueChange = {
                                    promptEdited = true
                                    promptDraft = it
                                    scope.launch { translations.setAiPrompt(it) }
                                },
                                label = stringResource(Res.string.translation_prompt),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            // 只有 AI 需要「测试连接」：URL/Key/模型都可能填错
                            AppTextButton(
                                 text = if (busy) stringResource(Res.string.testing) else stringResource(Res.string.test_connection),
                                 enabled = !busy,
                                 colors = ButtonDefaults.textButtonColorsPrimary(),
                                 glassCapsule = true,
                                 glassCornerRadius = 50.dp,
                                 onClick = {
                                    busy = true
                                    testResult = ""
                                    testFailed = false
                                    testScope.launch {
                                        runCatching { translations.testConnection(target) }
                                            .onSuccess { testResult = appGetString(Res.string.available_result, it.take(60)) }
                                            .onFailure {
                                                testFailed = true
                                                testResult = it.translationMessage(Res.string.test_failed)
                                            }
                                        busy = false
                                    }
                                },
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (testResult.isNotBlank()) {
                                Text(
                                    text = testResult,
                                    style = MiuixTheme.textStyles.body2,
                                    color = if (testFailed) MiuixTheme.colorScheme.error else MiuixTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}