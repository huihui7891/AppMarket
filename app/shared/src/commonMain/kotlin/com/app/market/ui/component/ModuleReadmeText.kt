package com.app.market.ui.component

import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.center
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.util.lerp
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.NavigationBackHandler
import androidx.navigationevent.compose.rememberNavigationEventState
import top.yukonga.miuix.kmp.utils.MiuixPopupUtils
import top.yukonga.miuix.kmp.basic.Text
import top.yukonga.miuix.kmp.theme.MiuixTheme

/**
 * LSPosed 模块 README 渲染（对齐 GitHub 的显示方式）。
 *
 * 仓库返回的 `readmeHTML` 是 GitHub 从 README.md 渲染出的富文本，这里实现一个**面向 README 的
 * 极小 HTML→富文本** 渲染器：标题分级、正文、列表、引用、代码块、分隔线、**图片**、**表格（真网格）**，
 * 行内支持加粗/斜体/行内代码/链接；链接点击交给 [onOpenLink]，锚点（#xxx）就地忽略。
 */
@Composable
fun ModuleReadmeText(
    html: String,
    modifier: Modifier = Modifier,
    onOpenLink: (String) -> Unit = {},
    /**
     * 仓库的 raw 根地址，例如 https://raw.githubusercontent.com/tiann/KernelSU/main/
     * 用来补全 README 里的相对链接（GitHub 返回的 HTML 里相对链接没有前缀，
     * `/repos/../readme` 接口又不带 docBase，不补就整排语言链接都点不了）。
     */
    linkBaseUrl: String = "",
) {
    val blocks = remember(html, linkBaseUrl) { parseReadmeBlocks(html, linkBaseUrl) }
    ModuleReadmeText(blocks, modifier, onOpenLink)
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun ModuleReadmeText(
    blocks: List<ReadmeBlock>,
    modifier: Modifier = Modifier,
    onOpenLink: (String) -> Unit = {},
) {
    if (blocks.isEmpty()) return
    val linkColor = MiuixTheme.colorScheme.primary
    val codeSurface = MiuixTheme.colorScheme.surfaceContainerHigh
    val borderColor = MiuixTheme.colorScheme.onSurfaceVariantSummary
    val bodyStyle = MiuixTheme.textStyles.body2.copy(lineHeight = 22.sp)
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        blocks.forEach { block ->
            val text = remember(block, linkColor, onOpenLink) { block.toAnnotated(linkColor, onOpenLink) }
            when (block.kind) {
                ReadmeBlockKind.CODE -> Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(codeSurface)
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Text(
                        text = text,
                        style = bodyStyle.copy(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                        ),
                        color = MiuixTheme.colorScheme.onSurface,
                    )
                }

                ReadmeBlockKind.BULLET -> Row(modifier = Modifier.padding(start = 2.dp)) {
                    Text(
                        text = block.marker ?: "•",
                        style = bodyStyle,
                        color = MiuixTheme.colorScheme.onSurfaceVariantSummary,
                        modifier = Modifier.padding(end = 8.dp),
                    )
                    Text(
                        text = text,
                        style = bodyStyle,
                        color = MiuixTheme.colorScheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                }

                ReadmeBlockKind.QUOTE -> {
                    val accent = when (block.alert) {
                        "important" -> Color(0xFF8957E5)
                        "tip" -> Color(0xFF238636)
                        "warning" -> Color(0xFFBF8700)
                        "caution" -> Color(0xFFDA3633)
                        "note" -> Color(0xFF3178D4)
                        else -> borderColor
                    }
                    Column(Modifier.drawBehind {
                        drawRect(accent, size = Size(4.dp.toPx(), size.height))
                    }.padding(start = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        block.alert?.let {
                            Text("ⓘ " + it.replaceFirstChar { c -> c.uppercase() }, color = accent,
                                style = bodyStyle.copy(fontWeight = FontWeight.SemiBold))
                        }
                        ModuleReadmeText(block.children, onOpenLink = onOpenLink)
                    }
                }

                ReadmeBlockKind.BADGES -> FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    block.badges.forEach { badge ->
                        val link = badge.link
                        AppAsyncImage(
                            url = badge.url,
                            contentDescription = badge.alt,
                            contentScale = ContentScale.Fit,
                            modifier = Modifier.height(20.dp).then(
                                if (link == null) Modifier else Modifier.clickable { onOpenLink(link) }
                            ),
                        )
                    }
                }

                ReadmeBlockKind.TITLE, ReadmeBlockKind.HEADING1 -> Column {
                    Text(
                        text = text,
                        style = bodyStyle.copy(fontSize = 28.sp, fontWeight = FontWeight.SemiBold, lineHeight = 36.sp),
                        color = MiuixTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                    Box(Modifier.fillMaxWidth().height(1.dp).background(codeSurface))
                }

                ReadmeBlockKind.HEADING2 -> Column {
                    Text(
                        text = text,
                        style = bodyStyle.copy(fontSize = 21.sp, fontWeight = FontWeight.SemiBold, lineHeight = 28.sp),
                        color = MiuixTheme.colorScheme.onSurface,
                        modifier = Modifier.padding(top = 2.dp, bottom = 4.dp),
                    )
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(codeSurface),
                    )
                }

                ReadmeBlockKind.HEADING3 -> Text(
                    text = text,
                    style = bodyStyle.copy(fontSize = 17.sp, fontWeight = FontWeight.SemiBold, lineHeight = 24.sp),
                    color = MiuixTheme.colorScheme.onSurface,
                )

                ReadmeBlockKind.PARAGRAPH -> Text(
                    text = text,
                    style = bodyStyle,
                    color = MiuixTheme.colorScheme.onSurface,
                )

                // <hr>：README 里常用的分节线
                ReadmeBlockKind.DIVIDER -> Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .height(1.dp)
                        .background(codeSurface),
                )

                ReadmeBlockKind.IMAGE -> block.image?.let { ReadmePicture(it) }

                // 表格：真网格（等宽列 + 表头底色 + 行分隔线），和 GitHub 一致
                ReadmeBlockKind.TABLE -> {
                    val table = block.table ?: return@forEach
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(codeSurface.copy(alpha = 0.35f)),
                    ) {
                        table.rows.forEachIndexed { rowIndex, row ->
                            val isHeader = table.headerRows.contains(rowIndex)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(if (isHeader) codeSurface else Color.Transparent),
                                verticalAlignment = Alignment.Top,
                            ) {
                                row.forEach { cell ->
                                    Column(Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 8.dp)) {
                                        cell.forEach { part ->
                                            if (part.image != null) {
                                                ReadmePicture(part.image)
                                            } else {
                                                Text(
                                                    text = remember(part, linkColor, onOpenLink) { part.toAnnotated(linkColor, onOpenLink) },
                                                    style = bodyStyle.copy(
                                                        fontSize = 13.sp,
                                                        lineHeight = 18.sp,
                                                        fontWeight = if (isHeader) FontWeight.SemiBold else FontWeight.Normal,
                                                    ),
                                                    color = MiuixTheme.colorScheme.onSurface,
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                            if (rowIndex != table.rows.lastIndex) {
                                Box(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(1.dp)
                                        .background(borderColor.copy(alpha = 0.35f)),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

internal enum class ReadmeBlockKind {
    TITLE, HEADING1, HEADING2, HEADING3, PARAGRAPH, BULLET, CODE, QUOTE, DIVIDER, TABLE, IMAGE, BADGES,
}

internal data class ReadmeImage(
    val url: String,
    val alt: String?,
    val width: Float?,
    val widthFraction: Float?,
    val height: Float?,
    val align: String?,
    val link: String?,
)

@Composable
private fun ReadmePicture(image: ReadmeImage) {
    val preview = remember(image.url) { mutableStateOf(false) }
    val progress = if (preview.value) remember(image.url) { Animatable(0f) } else null
    var source by remember(image.url) { mutableStateOf(Rect.Zero) }
    var imageSize by remember(image.url) { mutableStateOf(Size.Zero) }
    val contentScale = if (image.width == null && image.widthFraction == null && image.height == null) {
        ContentScale.Inside
    } else ContentScale.Fit
    val fileName = "readme_${image.url.hashCode().toUInt()}"
    val alignment = when (image.align) {
        "center" -> Alignment.Center
        "right" -> Alignment.CenterEnd
        else -> Alignment.CenterStart
    }
    Box(Modifier.fillMaxWidth(), contentAlignment = alignment) {
        var bounds = when {
            image.widthFraction != null -> Modifier.fillMaxWidth(image.widthFraction)
            image.width != null -> Modifier.width(image.width.dp)
            else -> Modifier
        }
        if (image.width != null && image.height != null) {
            bounds = bounds.aspectRatio(image.width / image.height)
        } else if (image.height != null) {
            bounds = bounds.height(image.height.dp)
        }
        // 保留原图的透明通道。未指定尺寸的小图标和徽章只缩小，不放大。
        SaveableImageBox(image.url, fileName, onClick = { preview.value = true }) {
            AppAsyncImage(
                url = image.url,
                contentDescription = image.alt,
                modifier = bounds
                    .onGloballyPositioned { source = Rect(it.positionInRoot(), it.size.toSize()) }
                    .drawWithContent { if (progress == null || progress.value == 0f) drawContent() },
                contentScale = contentScale,
                onLoaded = { imageSize = Size(it.width.toFloat(), it.height.toFloat()) },
            )
        }
    }
    if (progress == null) return
    // 与长按菜单共用根宿主，点击和系统返回都等图片收回后再移除弹层。
    MiuixPopupUtils.PopupLayout(
        visible = preview,
        enableWindowDim = false,
        enableBackHandler = false,
        enterTransition = EnterTransition.None,
        exitTransition = ExitTransition.None,
    ) {
        var closing by remember { mutableStateOf(false) }
        LaunchedEffect(closing) {
            progress.animateTo(if (closing) 0f else 1f, tween(400))
            if (closing) preview.value = false
        }
        NavigationBackHandler(
            state = rememberNavigationEventState(NavigationEventInfo.None),
            onBackCompleted = { closing = true },
        )
        var origin by remember { mutableStateOf(Offset.Zero) }
        SaveableImageBox(image.url, fileName, onClick = { closing = true }) {
            AppAsyncImage(
                url = image.url,
                contentDescription = image.alt,
                contentScale = ContentScale.Fit,
                placeholderMemoryCacheUrl = image.url,
                modifier = Modifier.fillMaxSize()
                    .onGloballyPositioned { origin = it.positionInRoot() }
                    .drawBehind { drawRect(Color.Black, alpha = progress.value) }
                    // 始终按全屏尺寸解码，缩放绘制层而不逐帧重新测量图片。
                    .graphicsLayer {
                        val fraction = progress.value
                        val intrinsic = if (imageSize.isEmpty()) source.size else imageSize
                        if (intrinsic.isEmpty() || size.isEmpty()) return@graphicsLayer
                        val start = contentScale.computeScaleFactor(intrinsic, source.size).scaleX
                        val end = ContentScale.Fit.computeScaleFactor(intrinsic, size).scaleX
                        scaleX = lerp(start / end, 1f, fraction)
                        scaleY = scaleX
                        val offset = (source.center - origin - size.center) * (1f - fraction)
                        translationX = offset.x
                        translationY = offset.y
                        alpha = if (fraction == 0f) 0f else 1f
                    },
            )
        }
    }
}

internal data class ReadmeSpan(
    val text: String,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val mono: Boolean = false,
    val link: String? = null,
)

internal data class ReadmeTable(
    val rows: List<List<List<ReadmeBlock>>>,
    val headerRows: Set<Int>,
)

internal data class ReadmeBlock(
    val kind: ReadmeBlockKind,
    val spans: List<ReadmeSpan> = emptyList(),
    val table: ReadmeTable? = null,
    val image: ReadmeImage? = null,
    val badges: List<ReadmeImage> = emptyList(),
    val marker: String? = null,
    val alert: String? = null,
    val children: List<ReadmeBlock> = emptyList(),
) {
    fun toAnnotated(linkColor: Color, onOpenLink: (String) -> Unit): AnnotatedString =
        spans.toAnnotated(linkColor, onOpenLink)
}

internal fun List<ReadmeSpan>.toAnnotated(
    linkColor: Color,
    onOpenLink: (String) -> Unit = {},
): AnnotatedString = buildAnnotatedString {
    forEach { span ->
        val start = length
        append(span.text)
        if (span.text.isEmpty()) return@forEach
        if (span.bold) addStyle(SpanStyle(fontWeight = FontWeight.SemiBold), start, length)
        if (span.italic) addStyle(SpanStyle(fontStyle = FontStyle.Italic), start, length)
        if (span.mono) addStyle(SpanStyle(fontFamily = FontFamily.Monospace), start, length)
        val href = span.link
        if (href != null) {
            addStyle(SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline), start, length)
            addLink(
                LinkAnnotation.Clickable(
                    tag = href,
                    styles = TextLinkStyles(
                        style = SpanStyle(color = linkColor, textDecoration = TextDecoration.Underline),
                    ),
                    linkInteractionListener = { onOpenLink(href) },
                ),
                start,
                length,
            )
        }
    }
}

private val TagRegex = Regex("(?s)<[^>]*>")
private val BlockNoiseRegex = Regex("(?is)<(script|style|svg|head|template)[^>]*>.*?</\\1>")
private val AnchorPermalinkRegex = Regex("(?is)<a[^>]*class=\"anchor\"[^>]*>.*?</a>")
private val AttributeRegex = Regex("""\s([\w:-]+)\s*=\s*("[^"]*"|'[^']*'|[^\s>]+)""")
private fun String.attribute(name: String): String? = AttributeRegex.findAll(removeSuffix("/>"))
    .firstOrNull { it.groupValues[1].equals(name, ignoreCase = true) }
    ?.groupValues?.get(2)?.trim('"', '\'')?.trim()

private fun String?.imageLength(): Float? = this?.lowercase()?.removeSuffix("px")
    ?.toFloatOrNull()?.takeIf { it.isFinite() && it > 0f }
private val WhitespaceRegex = Regex("[ \t\r\n\u00a0]+")
private val TableRegex = Regex("(?is)<table[^>]*>(.*?)</table>")
private val RowRegex = Regex("(?is)<tr[^>]*>(.*?)</tr>")
private val CellRegex = Regex("(?is)<t([hd])[^>]*>(.*?)</t\\1>")
private val CheckedInputRegex = Regex("(?is)<input[^>]*checked[^>]*>")
private val InputRegex = Regex("(?is)<input[^>]*>")
/** assets.lsposed.org 的仓库根（含 commit sha），用来把 README 里的相对链接补全。 */
private val DocBaseRegex = Regex("(https://[^/\"']+/raw/[^/\"']+/[^/\"']+/[0-9a-fA-F]{7,}/)")

/** HTML 实体还原（README 里 &amp; &lt; 很常见，不还原会显示成乱码）。 */
private fun unescapeEntities(text: String): String = text
    .replace("&nbsp;", " ")
    .replace("&lt;", "<")
    .replace("&gt;", ">")
    .replace("&quot;", "\"")
    .replace("&#39;", "'")
    .replace("&apos;", "'")
    .replace("&amp;", "&")

/** HTML → 块列表。只为 README 设计。 */
private val DataPathRegex = Regex("(?is)data-path=\"([^\"]+)\"")

internal fun parseReadmeBlocks(html: String, linkBaseUrl: String = ""): List<ReadmeBlock> {
    if (html.isBlank()) return emptyList()
    val docBase = DocBaseRegex.find(html)?.groupValues?.get(1)
    // README 在子目录里（如 docs/README.md）时，相对链接要带上这个目录
    val docDir = DataPathRegex.find(html)?.groupValues?.get(1)
        ?.let { path -> path.substringBeforeLast('/', "").let { if (it.isBlank()) "" else "$it/" } }
        .orEmpty()
    val repoBase = linkBaseUrl.takeIf { it.isNotBlank() }?.let { base ->
        if (base.endsWith("/")) base + docDir else "$base/$docDir"
    }

    fun resolve(url: String): String? {
        val raw = unescapeEntities(url).trim()
        if (raw.isEmpty()) return null
        if (raw.startsWith("#")) return null // 页内锚点：不跳转
        // assets.lsposed.org/raw/<owner>/<repo>/<sha>/ 对文档请求返回 403，
        // 换成 raw.githubusercontent.com 的同路径才能真的取到正文。
        if (raw.startsWith("https://assets.lsposed.org/raw/")) {
            return "https://raw.githubusercontent.com/" +
                raw.removePrefix("https://assets.lsposed.org/raw/")
        }
        if (raw.startsWith("http://") || raw.startsWith("https://")) return raw
        if (raw.startsWith("//")) return "https:$raw"
        if (raw.startsWith("mailto:") || raw.startsWith("tel:")) return raw
        val base = docBase ?: repoBase ?: return null
        if (raw.startsWith("/") && base.startsWith("https://raw.githubusercontent.com/")) {
            val parts = base.removePrefix("https://raw.githubusercontent.com/").split('/')
            if (parts.size >= 3) return "https://raw.githubusercontent.com/${parts[0]}/${parts[1]}/${parts[2]}/" + raw.trimStart('/')
        }
        return base + raw.trimStart('/')
    }

    val source = html.replace(BlockNoiseRegex, "")
        .replace(AnchorPermalinkRegex, "")
        .replace(CheckedInputRegex, "\u2611 ")
        .replace(InputRegex, "\u2610 ")

    // 表格和正文使用相同的图文解析，单元格中的图片、说明和链接按原顺序保留。
    val tables = ArrayList<ReadmeTable>()
    val body = TableRegex.replace(source) { table ->
        val rows = ArrayList<List<List<ReadmeBlock>>>()
        val headerRows = HashSet<Int>()
        RowRegex.findAll(table.groupValues[1]).forEach { row ->
            val cells = ArrayList<List<ReadmeBlock>>()
            CellRegex.findAll(row.groupValues[1]).forEach { cell ->
                if (cell.groupValues[1].equals("h", ignoreCase = true)) headerRows += rows.size
                cells += parseReadmeContent(cell.groupValues[2], ::resolve)
            }
            if (cells.isNotEmpty()) rows += cells
        }
        if (rows.isEmpty()) "" else {
            tables += ReadmeTable(rows, headerRows)
            "<readmetable index=\"${tables.lastIndex}\">"
        }
    }
    return parseReadmeContent(body, ::resolve, tables)
}

private fun parseReadmeContent(
    html: String,
    resolve: (String) -> String?,
    tables: List<ReadmeTable> = emptyList(),
): List<ReadmeBlock> {
    val alignments = mutableListOf<String?>()
    val blocks = ArrayList<ReadmeBlock>()
    var spans = ArrayList<ReadmeSpan>()
    var badges = mutableListOf<ReadmeImage>()
    var headingLevel = 0
    val lists = mutableListOf<Int?>()
    var marker: String? = null
    val quotes = mutableListOf<Pair<Int, String?>>()
    val divs = mutableListOf<Boolean>()
    var inCode = false
    var bold = 0
    var italic = 0
    var mono = false
    var link: String? = null

    fun flush() {
        val merged = ArrayList<ReadmeSpan>()
        spans.forEach { span ->
            if (span.text.isEmpty()) return@forEach
            val last = merged.lastOrNull()
            if (last != null && last.bold == span.bold && last.italic == span.italic &&
                last.mono == span.mono && last.link == span.link
            ) {
                merged[merged.lastIndex] = last.copy(text = last.text + span.text)
            } else {
                merged += span
            }
        }
        spans = ArrayList()
        val raw = merged.joinToString("") { it.text }
        if (raw.isBlank()) return
        val trimmedText = raw.trim()

        val kind = when {
            !inCode && trimmedText.all { it == '-' } && trimmedText.length >= 3 -> ReadmeBlockKind.DIVIDER
            inCode -> ReadmeBlockKind.CODE
            headingLevel == 1 -> ReadmeBlockKind.TITLE
            headingLevel == 2 -> ReadmeBlockKind.HEADING2
            headingLevel >= 3 -> ReadmeBlockKind.HEADING3
            marker != null -> ReadmeBlockKind.BULLET
            else -> ReadmeBlockKind.PARAGRAPH
        }
        // 只去掉段落两端的空白，保留行内样式之间的空格和代码缩进。
        if (!inCode) {
            merged[0] = merged.first().copy(text = merged.first().text.trimStart())
            merged[merged.lastIndex] = merged.last().copy(text = merged.last().text.trimEnd())
        }
        blocks += ReadmeBlock(kind, merged, marker = marker)
        marker = null
    }

    fun addText(raw: String) {
        val text = if (inCode) unescapeEntities(raw) else unescapeEntities(raw).replace(WhitespaceRegex, " ")
        if (text.isEmpty()) return
        spans += ReadmeSpan(text = text, bold = bold > 0, italic = italic > 0, mono = mono || inCode, link = link)
    }

    var index = 0
    TagRegex.findAll(html).forEach { match ->
        if (match.range.first > index) addText(html.substring(index, match.range.first))
        index = match.range.last + 1
        val tag = match.value
        val name = Regex("<\\s*/?\\s*([a-zA-Z][a-zA-Z0-9]*)").find(tag)
            ?.groupValues?.get(1)?.lowercase() ?: return@forEach
        val closing = tag.startsWith("</")
        val alertDiv = name == "div" && if (closing) divs.removeLastOrNull() == true else {
            val isAlert = "markdown-alert" in tag.attribute("class").orEmpty().split(' ')
            divs.add(isAlert)
            isAlert
        }
        when (if (alertDiv) "blockquote" else name) {
            "p", "div", "center", "h1", "h2", "h3", "h4", "h5", "h6" -> {
                flush()
                if (closing) {
                    if (alignments.isNotEmpty()) alignments.removeAt(alignments.lastIndex)
                } else {
                    val align = if (name == "center") "center" else tag.attribute("align")
                    alignments.add(align ?: alignments.lastOrNull())
                }
                if (name.startsWith('h')) headingLevel = if (closing) 0 else name.drop(1).toInt()
            }
            "img" -> {
                val original = tag.attribute("data-canonical-src")
                val url = (original?.takeIf { it.startsWith("https://img.shields.io/") } ?: tag.attribute("src"))
                    ?.let(resolve) ?: return@forEach
                flush()
                val width = tag.attribute("width")
                val fraction = width?.takeIf { it.endsWith('%') }?.dropLast(1).imageLength()
                    ?.let { (it / 100f).coerceAtMost(1f) }
                val image = ReadmeImage(
                    url = url,
                    alt = tag.attribute("alt")?.let(::unescapeEntities),
                    width = width.imageLength(),
                    widthFraction = fraction,
                    height = tag.attribute("height").imageLength(),
                    align = (tag.attribute("align") ?: alignments.lastOrNull())?.lowercase(),
                    link = link,
                )
                if (url.startsWith("https://img.shields.io/") || url.startsWith("https://badgen.net/")) {
                    if (blocks.lastOrNull()?.badges !== badges || quotes.lastOrNull()?.first == blocks.size) {
                        badges = mutableListOf()
                        blocks += ReadmeBlock(ReadmeBlockKind.BADGES, badges = badges)
                    }
                    badges.add(image)
                } else blocks += ReadmeBlock(ReadmeBlockKind.IMAGE, image = image)
            }
            "readmetable" -> {
                val table = tag.attribute("index")?.toIntOrNull()?.let { tables.getOrNull(it) } ?: return@forEach
                flush()
                blocks += ReadmeBlock(ReadmeBlockKind.TABLE, table = table)
            }
            "section", "article", "table", "tr", "tbody", "details", "summary" -> flush()
            "ol", "ul" -> {
                flush()
                if (closing) lists.removeLastOrNull()
                else lists.add(if (name == "ol") tag.attribute("start")?.toIntOrNull() ?: 1 else null)
            }
            "li" -> {
                flush()
                marker = null
                if (!closing) {
                    val number = lists.lastOrNull()?.let { tag.attribute("value")?.toIntOrNull() ?: it }
                    marker = if (number == null) "•" else "$number."
                    if (number != null) lists[lists.lastIndex] = number + 1
                }
            }
            "blockquote" -> {
                flush()
                if (!closing) {
                    val alert = tag.attribute("class")?.split(' ')?.firstOrNull { it.startsWith("markdown-alert-") }
                        ?.removePrefix("markdown-alert-")
                    quotes.add(blocks.size to alert)
                } else if (quotes.isNotEmpty()) {
                    val (quoteStart, alert) = quotes.removeLast()
                    if (quotes.size >= 16) return@forEach
                    val content = blocks.subList(quoteStart, blocks.size)
                    val title = content.firstOrNull()?.spans?.joinToString("") { it.text }?.trim()
                    val children = content.drop(if (alert != null && title.equals(alert, true)) 1 else 0)
                    content.clear()
                    blocks += ReadmeBlock(ReadmeBlockKind.QUOTE, alert = alert, children = children)
                }
            }

            "pre" -> {
                flush()
                inCode = !closing
                mono = !closing
            }

            "code" -> mono = if (inCode) true else !closing
            "strong", "b" -> bold += if (closing) -1 else 1
            "em", "i" -> italic += if (closing) -1 else 1
            "a" -> link = if (closing) null else tag.attribute("href")?.let(resolve)
            "br" -> spans += ReadmeSpan("\n")
            "hr" -> {
                flush()
                blocks += ReadmeBlock(ReadmeBlockKind.DIVIDER)
            }
            else -> Unit
        }
    }
    if (index < html.length) addText(html.substring(index))
    flush()
    return blocks
}
