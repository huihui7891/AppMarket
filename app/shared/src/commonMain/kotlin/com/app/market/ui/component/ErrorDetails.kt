package com.app.market.ui.component

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** Never infer a specific cause when the diagnostic does not establish one. */
internal fun friendlyError(raw: String): String {
    val text = raw.lowercase()
    fun has(vararg words: String) = words.any(text::contains)
    fun httpStatus(vararg codes: Int): Boolean = codes.any { code ->
        Regex("(?:http(?:/\\d(?:\\.\\d)?)?\\s*(?:status|error|code)?\\s*[:=]?\\s*|status(?:\\s+code)?\\s*[:=]?\\s*|response\\s*[:=]?\\s*)$code\\b").containsMatchIn(text)
    }
    return when {
        has("unknownhost", "unable to resolve host", "nodename nor servname", "name or service not known") -> "找不到服务器，请检查网络或 DNS 设置。"
        has("timeout", "timed out", "超时") -> "操作等待超时，请稍后重试。"
        has("connection refused", "failed to connect", "connectexception", "connection reset", "unreachable") -> "无法连接服务器，请检查网络或代理设置后重试。"
        has("ssl", "tls", "certificate", "handshake") -> "安全连接未能建立，请检查网络、代理和设备时间。"
        httpStatus(401) || has("unauthorized", "bad credentials") -> "身份验证失败，请检查登录信息或令牌。"
        httpStatus(403) || has("forbidden", "permission denied", "securityexception") -> "没有完成操作所需的权限，或服务器拒绝了请求。"
        httpStatus(404) -> "没有找到请求的内容，可能已被移除。"
        httpStatus(429) || has("rate limit", "too many requests") -> "请求过于频繁，请稍后再试。"
        httpStatus(500, 502, 503, 504) -> "服务器暂时无法处理请求，请稍后再试。"
        has("no space left", "enospc", "insufficient storage") -> "存储空间不足，请清理空间后重试。"
        has("no_matching_abis", "failed to extract native libraries") ->
            "安装包的原生库与本机 CPU 架构不匹配，无法安装；请换一个提供本机架构安装包的来源再试。"
        has("signature", "signatures", "incompatible_update") -> "安装包可能与已安装应用不兼容，请检查签名和版本。"
        has("parseexception", "malformed", "unexpected json", "serializationexception") -> "收到的数据无法解析，请稍后重试或更换来源。"
        else -> raw.ifBlank { "没有提供原始错误信息" }
    }
}

/** Same height animation and instant collapse as the updates page. Raw details are selectable. */
@Composable
internal fun ErrorDetails(raw: String, modifier: Modifier = Modifier, color: Color = MiuixTheme.colorScheme.onSurfaceVariantSummary) {
    var expanded by remember(raw) { mutableStateOf(false) }
    Column(modifier.fillMaxWidth().animateContentSize(animationSpec = tween(220, easing = FastOutSlowInEasing))) {
        Text(text = friendlyError(raw), color = color, style = MiuixTheme.textStyles.body2)
        Text(
            text = if (expanded) "收起" else "查看详细错误",
            modifier = Modifier.padding(top = 4.dp).clickable { expanded = !expanded },
            color = MiuixTheme.colorScheme.primary,
            style = MiuixTheme.textStyles.body2,
        )
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(220, easing = FastOutSlowInEasing)),
            exit = ExitTransition.None,
        ) {
            SelectionContainer {
                Text(text = raw.ifBlank { "没有提供原始错误信息" }, modifier = Modifier.padding(top = 4.dp).heightIn(max = 200.dp).verticalScroll(rememberScrollState()), color = color, style = MiuixTheme.textStyles.footnote1)
            }
        }
    }
}