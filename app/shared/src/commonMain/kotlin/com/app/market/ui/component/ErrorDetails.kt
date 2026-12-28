package com.app.market.ui.component

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.app.market.i18n.appStringResource as stringResource
import com.app.market.resources.Res
import com.app.market.resources.error_abi
import com.app.market.resources.error_auth
import com.app.market.resources.error_connect
import com.app.market.resources.error_forbidden
import com.app.market.resources.error_not_found
import com.app.market.resources.error_parse
import com.app.market.resources.error_rate_limit
import com.app.market.resources.error_server
import com.app.market.resources.error_signature
import com.app.market.resources.error_ssl
import com.app.market.resources.error_storage
import com.app.market.resources.error_timeout
import com.app.market.resources.error_unknown_host
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Never infer a specific cause when the diagnostic does not establish one. */
@Composable
internal fun friendlyError(raw: String): String {
    val text = raw.lowercase()
    fun has(vararg words: String) = words.any(text::contains)
    fun httpStatus(vararg codes: Int): Boolean = codes.any { code ->
        Regex("(?:http(?:/\\d(?:\\.\\d)?)?\\s*(?:status|error|code)?\\s*[:=]?\\s*|status(?:\\s+code)?\\s*[:=]?\\s*|response\\s*[:=]?\\s*)$code\\b").containsMatchIn(text)
    }
    return when {
        has("unknownhost", "unable to resolve host", "nodename nor servname", "name or service not known") -> stringResource(Res.string.error_unknown_host)
        has("timeout", "timed out", "超时") -> stringResource(Res.string.error_timeout)
        has("connection refused", "failed to connect", "connectexception", "connection reset", "unreachable") -> stringResource(Res.string.error_connect)
        has("ssl", "tls", "certificate", "handshake") -> stringResource(Res.string.error_ssl)
        httpStatus(401) || has("unauthorized", "bad credentials") -> stringResource(Res.string.error_auth)
        httpStatus(403) || has("forbidden", "permission denied", "securityexception") -> stringResource(Res.string.error_forbidden)
        httpStatus(404) -> stringResource(Res.string.error_not_found)
        httpStatus(429) || has("rate limit", "too many requests") -> stringResource(Res.string.error_rate_limit)
        httpStatus(500, 502, 503, 504) -> stringResource(Res.string.error_server)
        has("no space left", "enospc", "insufficient storage") -> stringResource(Res.string.error_storage)
        has("no_matching_abis", "failed to extract native libraries") ->
            stringResource(Res.string.error_abi)
        has("signature", "signatures", "incompatible_update") -> stringResource(Res.string.error_signature)
        has("parseexception", "malformed", "unexpected json", "serializationexception") -> stringResource(Res.string.error_parse)
        else -> raw
    }
}

/** Same height animation and instant collapse as the updates page. Raw details are selectable. */
@Composable
internal fun ErrorDetails(raw: String, modifier: Modifier = Modifier, color: Color = MiuixTheme.colorScheme.onSurfaceVariantSummary) {
    val friendly = friendlyError(raw)
    Column(modifier.fillMaxWidth()) {
        if (friendly.isNotBlank()) {
            Text(text = friendly, color = color, style = MiuixTheme.textStyles.body2)
        }
        if (raw.isNotBlank() && raw != friendly) {
            SelectionContainer {
                Text(
                    text = raw,
                    modifier = Modifier.padding(top = 4.dp),
                    color = color,
                    style = MiuixTheme.textStyles.footnote1,
                )
            }
        }
    }
}