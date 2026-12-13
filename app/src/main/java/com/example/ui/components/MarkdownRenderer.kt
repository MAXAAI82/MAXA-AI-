package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.ui.theme.CodeBlockBg
import com.example.ui.theme.CodeHeaderBg
import com.example.ui.theme.CyanBright
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.ElectricBlueBright
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassBorderSubtle
import com.example.ui.theme.InlineCodeBg
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ObsidianSurfaceElevated
import com.example.ui.theme.SpaceGroteskFontFamily
import com.example.ui.theme.StatusEmerald
import com.example.ui.theme.SyntaxAnnotation
import com.example.ui.theme.SyntaxComment
import com.example.ui.theme.SyntaxKeyword
import com.example.ui.theme.SyntaxNumber
import com.example.ui.theme.SyntaxPlain
import com.example.ui.theme.SyntaxString
import com.example.ui.theme.SyntaxType
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlinx.coroutines.delay

sealed class MarkdownBlock {
    data class Heading(val level: Int, val text: String) : MarkdownBlock()
    data class Paragraph(val text: String) : MarkdownBlock()
    data class CodeBlock(val language: String, val code: String) : MarkdownBlock()
    data class BulletList(val items: List<String>) : MarkdownBlock()
    data class OrderedList(val items: List<Pair<Int, String>>) : MarkdownBlock()
    data class BlockQuote(val text: String) : MarkdownBlock()
    data class Table(val headers: List<String>, val rows: List<List<String>>) : MarkdownBlock()
    data object Divider : MarkdownBlock()
}

@Composable
fun MarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
    isStreaming: Boolean = false
) {
    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }

    SelectionContainer(modifier = modifier) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            blocks.forEachIndexed { index, block ->
                val isLast = index == blocks.lastIndex
                when (block) {
                    is MarkdownBlock.Heading -> HeadingBlockView(block)
                    is MarkdownBlock.Paragraph -> ParagraphBlockView(
                        text = block.text,
                        appendCursor = isStreaming && isLast
                    )
                    is MarkdownBlock.CodeBlock -> CodeBlockCard(
                        language = block.language,
                        code = block.code
                    )
                    is MarkdownBlock.BulletList -> BulletListView(block.items)
                    is MarkdownBlock.OrderedList -> OrderedListView(block.items)
                    is MarkdownBlock.BlockQuote -> BlockQuoteView(block.text)
                    is MarkdownBlock.Table -> MarkdownTableView(block.headers, block.rows)
                    MarkdownBlock.Divider -> HorizontalDivider(
                        modifier = Modifier.padding(vertical = 4.dp),
                        color = GlassBorder
                    )
                }
            }
        }
    }
}

@Composable
private fun HeadingBlockView(block: MarkdownBlock.Heading) {
    val style = when (block.level) {
        1 -> MaterialTheme.typography.headlineSmall.copy(
            fontFamily = SpaceGroteskFontFamily,
            fontWeight = FontWeight.Bold,
            color = TextPrimary
        )
        2 -> MaterialTheme.typography.titleLarge.copy(
            fontFamily = SpaceGroteskFontFamily,
            fontWeight = FontWeight.Bold,
            color = TextPrimary
        )
        3 -> MaterialTheme.typography.titleMedium.copy(
            fontFamily = SpaceGroteskFontFamily,
            fontWeight = FontWeight.SemiBold,
            color = CyanBright
        )
        else -> MaterialTheme.typography.titleSmall.copy(
            fontWeight = FontWeight.SemiBold,
            color = ElectricBlueBright
        )
    }

    Text(
        text = buildInlineMarkdown(block.text),
        style = style,
        modifier = Modifier.padding(top = if (block.level <= 2) 6.dp else 2.dp)
    )
}

@Composable
private fun ParagraphBlockView(text: String, appendCursor: Boolean) {
    val formatted = remember(text, appendCursor) {
        buildAnnotatedString {
            append(buildInlineMarkdown(text))
            if (appendCursor) {
                withStyle(SpanStyle(color = CyanBright, fontWeight = FontWeight.Bold)) {
                    append(" ▍")
                }
            }
        }
    }
    Text(
        text = formatted,
        style = MaterialTheme.typography.bodyLarge,
        color = TextPrimary
    )
}

@Composable
private fun BulletListView(items: List<String>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEach { item ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = "•",
                    style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                    color = CyanBright,
                    modifier = Modifier.padding(start = 4.dp, end = 10.dp)
                )
                Text(
                    text = buildInlineMarkdown(item),
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun OrderedListView(items: List<Pair<Int, String>>) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        items.forEach { (number, item) ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Text(
                    text = "$number.",
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = JetBrainsMonoFontFamily
                    ),
                    color = ElectricBlueBright,
                    modifier = Modifier
                        .widthIn(min = 24.dp)
                        .padding(end = 8.dp, top = 2.dp)
                )
                Text(
                    text = buildInlineMarkdown(item),
                    style = MaterialTheme.typography.bodyLarge,
                    color = TextPrimary,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

@Composable
private fun BlockQuoteView(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(ObsidianSurfaceElevated.copy(alpha = 0.65f))
            .border(1.dp, GlassBorderSubtle, RoundedCornerShape(10.dp))
            .height(IntrinsicSize.Min)
    ) {
        Box(
            modifier = Modifier
                .width(3.dp)
                .background(ElectricBlue)
                .padding(vertical = 4.dp)
                .align(Alignment.CenterVertically)
                .height(40.dp)
        )
        Text(
            text = buildInlineMarkdown(text),
            style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
            color = TextSecondary,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
        )
    }
}

@Composable
private fun MarkdownTableView(
    headers: List<String>,
    rows: List<List<String>>
) {
    val scrollState = rememberScrollState()
    val columnCount = maxOf(headers.size, rows.maxOfOrNull { it.size } ?: 0)
    if (columnCount == 0) return

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = CodeBlockBg,
        border = BorderStroke(1.dp, GlassBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .horizontalScroll(scrollState)
                .padding(bottom = 2.dp)
        ) {
            // Header row
            Row(
                modifier = Modifier
                    .background(CodeHeaderBg)
                    .padding(vertical = 10.dp, horizontal = 8.dp)
            ) {
                for (col in 0 until columnCount) {
                    val cellText = headers.getOrElse(col) { "" }
                    Text(
                        text = buildInlineMarkdown(cellText),
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontFamily = SpaceGroteskFontFamily,
                            color = CyanBright
                        ),
                        modifier = Modifier
                            .widthIn(min = 120.dp, max = 240.dp)
                            .padding(horizontal = 8.dp)
                    )
                }
            }
            HorizontalDivider(color = GlassBorder)

            // Data rows
            rows.forEachIndexed { rowIndex, row ->
                val rowBg = if (rowIndex % 2 == 1) {
                    ObsidianSurfaceElevated.copy(alpha = 0.4f)
                } else {
                    Color.Transparent
                }
                Row(
                    modifier = Modifier
                        .background(rowBg)
                        .padding(vertical = 9.dp, horizontal = 8.dp)
                ) {
                    for (col in 0 until columnCount) {
                        val cellText = row.getOrElse(col) { "" }
                        Text(
                            text = buildInlineMarkdown(cellText),
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary,
                            modifier = Modifier
                                .widthIn(min = 120.dp, max = 240.dp)
                                .padding(horizontal = 8.dp)
                        )
                    }
                }
                if (rowIndex < rows.lastIndex) {
                    HorizontalDivider(color = GlassBorderSubtle)
                }
            }
        }
    }
}

@Composable
private fun CodeBlockCard(
    language: String,
    code: String
) {
    val clipboardManager = LocalClipboardManager.current
    var copied by remember { mutableStateOf(false) }

    LaunchedEffect(copied) {
        if (copied) {
            delay(2000)
            copied = false
        }
    }

    val highlighted = remember(code, language) { highlightSyntax(code) }
    val horizontalScroll = rememberScrollState()

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = CodeBlockBg,
        border = BorderStroke(1.dp, GlassBorder),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Code Header Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(CodeHeaderBg)
                    .padding(horizontal = 12.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = language.ifBlank { "code" }.lowercase(),
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        color = CyanBright
                    )
                )
                TextButton(
                    onClick = {
                        clipboardManager.setText(AnnotatedString(code))
                        copied = true
                    },
                    modifier = Modifier.testTag("copy_code_button")
                ) {
                    Icon(
                        imageVector = if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                        contentDescription = stringResource(R.string.action_copy_code),
                        tint = if (copied) StatusEmerald else TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = if (copied) {
                            stringResource(R.string.action_copied)
                        } else {
                            stringResource(R.string.action_copy_code)
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = if (copied) StatusEmerald else TextSecondary
                    )
                }
            }

            HorizontalDivider(color = GlassBorderSubtle)

            // Syntax-Highlighted Code Body
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(horizontalScroll)
                    .padding(14.dp)
            ) {
                Text(
                    text = highlighted,
                    style = MaterialTheme.typography.bodyMedium.copy(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 13.sp,
                        lineHeight = 20.sp
                    )
                )
            }
        }
    }
}

private val CODE_KEYWORDS = setOf(
    "fun", "val", "var", "class", "object", "interface", "enum", "sealed", "data",
    "return", "if", "else", "when", "for", "while", "do", "try", "catch", "finally",
    "import", "package", "private", "public", "internal", "protected", "override",
    "suspend", "async", "await", "function", "const", "let", "export", "default",
    "from", "def", "class", "True", "False", "None", "true", "false", "null", "nil",
    "SELECT", "FROM", "WHERE", "JOIN", "ON", "GROUP", "BY", "ORDER", "LIMIT", "INSERT",
    "UPDATE", "DELETE", "CREATE", "TABLE", "INDEX", "AND", "OR", "NOT", "IN", "AS",
    "struct", "impl", "fn", "mut", "pub", "match", "use", "new", "this", "super",
    "throw", "throws", "extends", "implements", "static", "final", "void", "type"
)

private fun highlightSyntax(code: String): AnnotatedString = buildAnnotatedString {
    val lines = code.lines()
    lines.forEachIndexed { lineIdx, line ->
        val trimmed = line.trimStart()
        when {
            trimmed.startsWith("//") || trimmed.startsWith("#") || trimmed.startsWith("--") -> {
                withStyle(SpanStyle(color = SyntaxComment, fontStyle = FontStyle.Italic)) {
                    append(line)
                }
            }
            else -> {
                var i = 0
                val n = line.length
                while (i < n) {
                    val ch = line[i]
                    when {
                        // Inline comment //
                        ch == '/' && i + 1 < n && line[i + 1] == '/' -> {
                            withStyle(SpanStyle(color = SyntaxComment, fontStyle = FontStyle.Italic)) {
                                append(line.substring(i))
                            }
                            i = n
                        }
                        // String literals
                        ch == '"' || ch == '\'' || ch == '`' -> {
                            val quote = ch
                            var j = i + 1
                            while (j < n) {
                                if (line[j] == '\\' && j + 1 < n) {
                                    j += 2
                                } else if (line[j] == quote) {
                                    j++
                                    break
                                } else {
                                    j++
                                }
                            }
                            withStyle(SpanStyle(color = SyntaxString)) {
                                append(line.substring(i, j))
                            }
                            i = j
                        }
                        // Annotations (@Composable, @Entity, etc.)
                        ch == '@' && i + 1 < n && line[i + 1].isLetter() -> {
                            var j = i + 1
                            while (j < n && (line[j].isLetterOrDigit() || line[j] == '_')) j++
                            withStyle(SpanStyle(color = SyntaxAnnotation)) {
                                append(line.substring(i, j))
                            }
                            i = j
                        }
                        // Numbers
                        ch.isDigit() -> {
                            var j = i
                            while (j < n && (line[j].isDigit() || line[j] == '.' || line[j] == '_')) j++
                            withStyle(SpanStyle(color = SyntaxNumber)) {
                                append(line.substring(i, j))
                            }
                            i = j
                        }
                        // Identifiers / Keywords / Types
                        ch.isLetter() || ch == '_' -> {
                            var j = i
                            while (j < n && (line[j].isLetterOrDigit() || line[j] == '_')) j++
                            val word = line.substring(i, j)
                            val color = when {
                                word in CODE_KEYWORDS -> SyntaxKeyword
                                word.first().isUpperCase() && word.any { it.isLowerCase() } -> SyntaxType
                                else -> SyntaxPlain
                            }
                            withStyle(
                                SpanStyle(
                                    color = color,
                                    fontWeight = if (word in CODE_KEYWORDS) FontWeight.SemiBold else FontWeight.Normal
                                )
                            ) {
                                append(word)
                            }
                            i = j
                        }
                        else -> {
                            withStyle(SpanStyle(color = SyntaxPlain)) {
                                append(ch)
                            }
                            i++
                        }
                    }
                }
            }
        }
        if (lineIdx < lines.lastIndex) {
            append('\n')
        }
    }
}

fun buildInlineMarkdown(text: String): AnnotatedString = buildAnnotatedString {
    var i = 0
    val n = text.length
    while (i < n) {
        when {
            // Inline code `...`
            text[i] == '`' -> {
                val end = text.indexOf('`', i + 1)
                if (end != -1) {
                    withStyle(
                        SpanStyle(
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 13.sp,
                            color = CyanBright,
                            background = InlineCodeBg
                        )
                    ) {
                        append(" ${text.substring(i + 1, end)} ")
                    }
                    i = end + 1
                } else {
                    append(text[i])
                    i++
                }
            }
            // Bold + Italic ***...***
            text.startsWith("***", i) -> {
                val end = text.indexOf("***", i + 3)
                if (end != -1) {
                    withStyle(
                        SpanStyle(
                            fontWeight = FontWeight.Bold,
                            fontStyle = FontStyle.Italic,
                            color = TextPrimary
                        )
                    ) {
                        append(text.substring(i + 3, end))
                    }
                    i = end + 3
                } else {
                    append("***")
                    i += 3
                }
            }
            // Bold **...**
            text.startsWith("**", i) -> {
                val end = text.indexOf("**", i + 2)
                if (end != -1) {
                    withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = Color.White)) {
                        append(text.substring(i + 2, end))
                    }
                    i = end + 2
                } else {
                    append("**")
                    i += 2
                }
            }
            // Strikethrough ~~...~~
            text.startsWith("~~", i) -> {
                val end = text.indexOf("~~", i + 2)
                if (end != -1) {
                    withStyle(
                        SpanStyle(
                            textDecoration = TextDecoration.LineThrough,
                            color = TextSecondary
                        )
                    ) {
                        append(text.substring(i + 2, end))
                    }
                    i = end + 2
                } else {
                    append("~~")
                    i += 2
                }
            }
            // Markdown link [label](url)
            text[i] == '[' -> {
                val closeBracket = text.indexOf(']', i + 1)
                if (closeBracket != -1 && closeBracket + 1 < n && text[closeBracket + 1] == '(') {
                    val closeParen = text.indexOf(')', closeBracket + 2)
                    if (closeParen != -1) {
                        val label = text.substring(i + 1, closeBracket)
                        withStyle(
                            SpanStyle(
                                color = CyanBright,
                                textDecoration = TextDecoration.Underline,
                                fontWeight = FontWeight.Medium
                            )
                        ) {
                            append(label)
                        }
                        i = closeParen + 1
                    } else {
                        append(text[i])
                        i++
                    }
                } else {
                    append(text[i])
                    i++
                }
            }
            // Italic *...* (not followed by space)
            text[i] == '*' && i + 1 < n && text[i + 1] != ' ' && text[i + 1] != '*' -> {
                val end = text.indexOf('*', i + 1)
                if (end != -1 && end > i + 1) {
                    withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                        append(text.substring(i + 1, end))
                    }
                    i = end + 1
                } else {
                    append(text[i])
                    i++
                }
            }
            else -> {
                append(text[i])
                i++
            }
        }
    }
}

private val ORDERED_ITEM_REGEX = Regex("^(\\d+)\\.\\s+(.*)$")
private val HEADING_REGEX = Regex("^(#{1,6})\\s+(.*)$")
private val TABLE_SEP_REGEX = Regex("^\\|?\\s*:?-+:?\\s*(\\|\\s*:?-+:?\\s*)+\\|?$")

fun parseMarkdownBlocks(markdown: String): List<MarkdownBlock> {
    val lines = markdown.replace("\r\n", "\n").lines()
    val blocks = mutableListOf<MarkdownBlock>()
    var i = 0

    while (i < lines.size) {
        val rawLine = lines[i]
        val trimmed = rawLine.trim()

        if (trimmed.isEmpty()) {
            i++
            continue
        }

        // Fenced code block ```lang
        if (trimmed.startsWith("```")) {
            val lang = trimmed.removePrefix("```").trim()
            val codeLines = mutableListOf<String>()
            i++
            while (i < lines.size && !lines[i].trim().startsWith("```")) {
                codeLines.add(lines[i])
                i++
            }
            if (i < lines.size && lines[i].trim().startsWith("```")) {
                i++
            }
            blocks.add(MarkdownBlock.CodeBlock(lang, codeLines.joinToString("\n")))
            continue
        }

        // Horizontal divider
        if (trimmed == "---" || trimmed == "***" || trimmed == "___") {
            blocks.add(MarkdownBlock.Divider)
            i++
            continue
        }

        // Heading
        val headingMatch = HEADING_REGEX.matchEntire(trimmed)
        if (headingMatch != null) {
            val level = headingMatch.groupValues[1].length
            val title = headingMatch.groupValues[2].trim()
            blocks.add(MarkdownBlock.Heading(level, title))
            i++
            continue
        }

        // Table detection (header line with | followed by separator row)
        if (trimmed.contains("|") && i + 1 < lines.size && TABLE_SEP_REGEX.matches(lines[i + 1].trim())) {
            val headers = splitTableRow(trimmed)
            i += 2
            val rows = mutableListOf<List<String>>()
            while (i < lines.size) {
                val rowLine = lines[i].trim()
                if (rowLine.isEmpty() || !rowLine.contains("|")) break
                rows.add(splitTableRow(rowLine))
                i++
            }
            blocks.add(MarkdownBlock.Table(headers, rows))
            continue
        }

        // Blockquote
        if (trimmed.startsWith(">")) {
            val quoteLines = mutableListOf<String>()
            while (i < lines.size && lines[i].trim().startsWith(">")) {
                quoteLines.add(lines[i].trim().removePrefix(">").trim())
                i++
            }
            blocks.add(MarkdownBlock.BlockQuote(quoteLines.joinToString("\n")))
            continue
        }

        // Unordered Bullet List
        if (trimmed.startsWith("- ") || trimmed.startsWith("* ") || trimmed.startsWith("• ")) {
            val items = mutableListOf<String>()
            while (i < lines.size) {
                val t = lines[i].trim()
                when {
                    t.startsWith("- ") -> items.add(t.removePrefix("- ").trim())
                    t.startsWith("* ") -> items.add(t.removePrefix("* ").trim())
                    t.startsWith("• ") -> items.add(t.removePrefix("• ").trim())
                    else -> break
                }
                i++
            }
            blocks.add(MarkdownBlock.BulletList(items))
            continue
        }

        // Ordered List
        if (ORDERED_ITEM_REGEX.matches(trimmed)) {
            val items = mutableListOf<Pair<Int, String>>()
            while (i < lines.size) {
                val match = ORDERED_ITEM_REGEX.matchEntire(lines[i].trim()) ?: break
                val num = match.groupValues[1].toIntOrNull() ?: (items.size + 1)
                items.add(num to match.groupValues[2].trim())
                i++
            }
            blocks.add(MarkdownBlock.OrderedList(items))
            continue
        }

        // Paragraph (accumulate lines until blank line or another block marker)
        val paraLines = mutableListOf<String>()
        while (i < lines.size) {
            val cur = lines[i].trim()
            if (cur.isEmpty() ||
                cur.startsWith("```") ||
                cur.startsWith(">") ||
                cur.startsWith("- ") ||
                cur.startsWith("* ") ||
                cur.startsWith("• ") ||
                cur == "---" ||
                cur == "***" ||
                HEADING_REGEX.matches(cur) ||
                ORDERED_ITEM_REGEX.matches(cur) ||
                (cur.contains("|") && i + 1 < lines.size && TABLE_SEP_REGEX.matches(lines[i + 1].trim()))
            ) {
                break
            }
            paraLines.add(lines[i])
            i++
        }
        if (paraLines.isNotEmpty()) {
            blocks.add(MarkdownBlock.Paragraph(paraLines.joinToString("\n")))
        }
    }
    return blocks
}

private fun splitTableRow(line: String): List<String> {
    return line
        .trim()
        .removePrefix("|")
        .removeSuffix("|")
        .split("|")
        .map { it.trim() }
}
