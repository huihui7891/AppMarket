package com.app.market.ui.util

import com.app.market.domain.model.market.AppDetail
import com.app.market.domain.model.market.AppSource
import com.app.market.domain.model.market.ModuleRelease

/** HTML → 纯文本：翻译接口只吃文本，标签/脚本先清掉。 */
fun htmlToPlainText(html: String): String {
    if (html.isBlank()) return ""
    var text = html
    text = text.replace(Regex("(?is)<(script|style)[^>]*>.*?</\\1>"), " ")
    text = text.replace(Regex("(?i)<br\\s*/?>"), "\n")
    // 保留结构标记：标题用 #，列表用 -，段落空行。
    // 翻译只改文字，符号留着，译文再用 markdownToHtml 渲染回原来的层级/列表。
    for (level in 1..6) {
        text = text.replace(
            Regex("(?is)<h$level[^>]*>\\s*(.*?)\\s*</h$level>"),
            "\n\n" + "#".repeat(level) + " $1\n\n",
        )
    }
    text = text.replace(Regex("(?i)<li[^>]*>\\s*"), "\n- ")
    text = text.replace(Regex("(?i)</li>"), "")
    text = text.replace(Regex("(?i)</(p|div|tr)>"), "\n\n")
    text = text.replace(Regex("(?s)<[^>]+>"), " ")
    text = text
        .replace("&nbsp;", " ")
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&amp;quot;", "\u0022")
        .replace("&#39;", "'")
    text = text.replace(Regex("[ \\t]+"), " ")
    text = text.replace(Regex(" *\n *"), "\n")
    text = text.replace(Regex("\n{3,}"), "\n\n")
    return text.trim()
}

/**
 * 详情页要翻译的内容：
 * - 仓库来源（GitHub / LSPosed）：Releases 页签翻版本说明，其余翻 README
 * - 普通来源：简介 + 详情 + 更新日志
 */
fun detailTranslationSource(
    detail: AppDetail,
    releases: List<ModuleRelease>,
): String {
    if (detail.app.source in AppSource.RepositorySources) {
        // README 与 Releases 一起翻：详情页两个页签的内容一次拿到，用户不用来回切
        val builder = StringBuilder()
        val readme = htmlToPlainText(detail.introductionHtml)
        if (readme.isNotBlank()) builder.append(readme)
        val releaseText = releases.take(6).joinToString("\n\n") { release ->
            buildString {
                append(release.tagName.ifBlank { release.name })
                val log = htmlToPlainText(release.changeLog)
                if (log.isNotBlank()) {
                    append('\n')
                    append(log)
                }
            }
        }
        if (releaseText.isNotBlank()) {
            if (builder.isNotEmpty()) builder.append("\n\n")
            builder.append(releaseText)
        }
        if (builder.isNotBlank()) return builder.toString()
    }
    return listOf(detail.brief, detail.introduction, detail.changeLog)
        .map { htmlToPlainText(it) }
        .filter { it.isNotBlank() }
        .joinToString("\n\n")
}
