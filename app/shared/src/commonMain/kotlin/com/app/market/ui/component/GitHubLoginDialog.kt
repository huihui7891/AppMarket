package com.app.market.ui.component

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.app.market.domain.repository.ReleaseTokenRepository
import com.app.market.resources.Res
import com.app.market.resources.cancel
import com.app.market.resources.confirm
import com.app.market.resources.github_login
import com.app.market.resources.github_login_signed_in
import com.app.market.resources.github_token_hint
import com.app.market.resources.github_token_placeholder
import com.app.market.resources.github_token_remaining
import com.app.market.ui.theme.glassAccentFill
import com.app.market.ui.theme.glassNeutralSolid
import com.app.market.ui.theme.isGlassMode
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Display-only masking: never replace the editable or saved token with the mask. */
private object TokenMask : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        val length = text.length
        if (length == 0) return TransformedText(text, OffsetMapping.Identity)
        val edge = if (length <= 8) 0 else minOf(4, (length - 1) / 2)
        val masked = text.text.take(edge) + "***" + text.text.takeLast(edge)
        val hiddenEnd = length - edge
        val mapping = object : OffsetMapping {
            override fun originalToTransformed(offset: Int): Int = when {
                offset <= edge -> offset
                offset < hiddenEnd -> edge + 1
                else -> edge + 3 + (offset - hiddenEnd)
            }.coerceIn(0, masked.length)
            override fun transformedToOriginal(offset: Int): Int = when {
                offset <= edge -> offset
                offset < edge + 3 -> edge
                else -> hiddenEnd + (offset - edge - 3)
            }.coerceIn(0, length)
        }
        return TransformedText(AnnotatedString(masked), mapping)
    }
}

@Composable
fun GitHubLoginDialog(
    show: Boolean,
    repository: ReleaseTokenRepository,
    onDismissRequest: () -> Unit,
) {
    val state by repository.state.collectAsStateWithLifecycle()
    var text by remember { mutableStateOf("") }
    var loaded by remember { mutableStateOf(false) }
    var focused by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var quota by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(show) {
        if (show) {
            text = ""
            loaded = false
            focused = false
            busy = false
            error = ""
            quota = null
        } else {
            focused = false
            kotlinx.coroutines.delay(700)
            text = ""
            loaded = false
        }
    }
    LaunchedEffect(show, state.initialized) {
        if (show && state.initialized && !loaded) {
            text = state.token
            loaded = true
        }
    }
    LaunchedEffect(show, state.loggedIn) {
        quota = if (show) repository.quota() else null
    }

    GlassAwareDialog(
        show = show,
        title = stringResource(Res.string.github_login),
        summary = stringResource(Res.string.github_token_hint),
        onDismissRequest = { if (!busy) onDismissRequest() },
        ) {
            Column {
                TextField(
                    value = text,
                    onValueChange = { text = it.trim(); error = "" },
                    label = stringResource(Res.string.github_token_placeholder),
                    useLabelAsPlaceholder = true,
                    modifier = Modifier.fillMaxWidth().padding(bottom = 12.dp)
                        .textFieldCapsuleMaterial()
                        .onFocusChanged { focused = it.isFocused },
                    enabled = loaded && !busy,
                    singleLine = true,
                    textStyle = MiuixTheme.textStyles.body1.copy(color = MiuixTheme.colorScheme.onSurface),
                    cursorBrush = SolidColor(MiuixTheme.colorScheme.primary),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                    visualTransformation = if (focused) VisualTransformation.None else TokenMask,
                    colors = backgroundAwareTextFieldColors(),
                )
                if (state.loggedIn) {
                    Text(
                        text = stringResource(Res.string.github_login_signed_in, state.login.ifBlank { "-" }),
                        modifier = Modifier.padding(bottom = 8.dp),
                        color = MiuixTheme.colorScheme.primary,
                        style = MiuixTheme.textStyles.footnote1,
                    )
                }
                quota?.let { (remaining, limit) ->
                    Text(
                        text = stringResource(Res.string.github_token_remaining, remaining, limit),
                        modifier = Modifier.padding(bottom = 8.dp),
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        style = MiuixTheme.textStyles.footnote1,
                    )
                }
                if (error.isNotBlank()) {
                    ErrorDetails(raw = error, modifier = Modifier.padding(bottom = 8.dp), color = MiuixTheme.colorScheme.error)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    val glass = isGlassMode()
                    AppButton(
                        text = stringResource(Res.string.cancel),
                        modifier = Modifier.weight(1f),
                        enabled = !busy,
                        cornerRadius = 100.dp,
                        minHeight = 40.dp,
                        insideMargin = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
                        colors = if (glass) ButtonDefaults.buttonColors(
                            color = glassNeutralSolid(),
                            contentColor = ButtonDefaults.buttonColors().contentColor,
                        ) else ButtonDefaults.buttonColors(),
                        glassCapsule = true,
                        glassPreserveContainer = true,
                        glassCornerRadius = 50.dp,
                        glassShowShadow = false,
                        onClick = onDismissRequest,
                    )
                    Spacer(Modifier.width(16.dp))
                    AppButton(
                        text = stringResource(Res.string.confirm),
                        modifier = Modifier.weight(1f),
                        enabled = loaded && !busy,
                        cornerRadius = 100.dp,
                        minHeight = 40.dp,
                        insideMargin = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
                        colors = if (glass) ButtonDefaults.buttonColors(
                            color = glassAccentFill(),
                            contentColor = ButtonDefaults.buttonColorsPrimary().contentColor,
                        ) else ButtonDefaults.buttonColorsPrimary(),
                        glassCapsule = true,
                        glassPreserveContainer = true,
                        glassCornerRadius = 50.dp,
                        glassShowShadow = false,
                        onClick = {
                            busy = true
                            error = ""
                            val candidate = text.trim()
                            scope.launch {
                                val result = runCatching {
                                    when {
                                        candidate.isEmpty() && state.loggedIn -> repository.logout()
                                        candidate.isNotEmpty() && candidate != state.token -> repository.login(candidate)
                                        else -> Unit
                                    }
                                }
                                busy = false
                                result.onSuccess { onDismissRequest() }
                                    .onFailure { error = it.message ?: it.toString() }
                            }
                        },
                    )
                }
        }
}
}