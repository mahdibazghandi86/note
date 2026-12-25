package ir.vandad.note.export

import ir.vandad.note.ui.editor.MarkdownBlockKind
import ir.vandad.note.ui.editor.parseNoteImageBlock
import ir.vandad.note.ui.editor.parseNoteVoiceBlock
import ir.vandad.note.ui.editor.splitMarkdownBlocks

private const val ESCAPABLE = "\\`*_{}[]()#+-.!|$~>"

/** Parses inline markdown (bold, italic, code, strike, links and `$...$` math). */
fun parseExportInlines(source: String): List<ExportInline> =
    mergeTextRuns(parseInline(source, bold = false, italic = false, strike = false, code = false, link = false))

private fun parseInline(
    source: String,
    bold: Boolean,
    italic: Boolean,
    strike: Boolean,
    code: Boolean,
    link: Boolean,
): List<ExportInline> {
    val out = mutableListOf<ExportInline>()
    val plain = StringBuilder()
    fun flush() {
        if (plain.isNotEmpty()) {
            out += ExportInline.Text(
                text = plain.toString(),
                bold = bold,
                italic = italic,
                code = code,
                strike = strike,
                link = link,
            )
            plain.clear()
        }
    }

    var i = 0
    while (i < source.length) {
        val ch = source[i]

        if (ch == '\\' && i + 1 < source.length && source[i + 1] in ESCAPABLE) {
            plain.append(source[i + 1])
            i += 2
            continue
        }

        if (ch == '`' && !code) {
            var run = 1
            while (i + run < source.length && source[i + run] == '`') run++
            val close = source.indexOf("`".repeat(run), i + run)
            if (close > i + run - 1) {
                flush()
                val content = source.substring(i + run, close)
                if (content.isNotEmpty()) {
                    out += ExportInline.Text(content, bold = bold, italic = italic, code = true, strike = strike, link = link)
                }
                i = close + run
                continue
            }
        }

        if (ch == '$' && !code) {
            if (source.startsWith("$$", i)) {
                val close = source.indexOf("$$", i + 2)
                if (close > i + 1) {
                    val latex = source.substring(i + 2, close).trim()
                    if (latex.isNotEmpty()) {
                        flush()
                        out += ExportInline.Math(latex)
                        i = close + 2
                        continue
                    }
                }
            } else {
                val close = findClosingDollar(source, i + 1)
                if (close > i + 1) {
                    val latex = source.substring(i + 1, close)
                    if (latex.isNotBlank() && '\n' !in latex && !latex.first().isWhitespace() && !latex.last().isWhitespace()) {
                        flush()
                        out += ExportInline.Math(latex.trim())
                        i = close + 1
                        continue
                    }
                }
            }
        }

        if (!code) {
            if (source.startsWith("***", i) || source.startsWith("___", i)) {
                val marker = source.substring(i, i + 3)
                val close = findClosing(source, i + 3, marker)
                if (close != -1) {
                    flush()
                    out += parseInline(source.substring(i + 3, close), bold = true, italic = true, strike = strike, code = false, link = link)
                    i = close + 3
                    continue
                }
            }
            if (source.startsWith("**", i) || source.startsWith("__", i)) {
                val marker = source.substring(i, i + 2)
                val close = findClosing(source, i + 2, marker)
                if (close != -1) {
                    flush()
                    out += parseInline(source.substring(i + 2, close), bold = true, italic = italic, strike = strike, code = false, link = link)
                    i = close + 2
                    continue
                }
            }
            if (source.startsWith("~~", i)) {
                val close = source.indexOf("~~", i + 2)
                if (close > i + 1 && !isEscaped(source, close)) {
                    flush()
                    out += parseInline(source.substring(i + 2, close), bold = bold, italic = italic, strike = true, code = false, link = link)
                    i = close + 2
                    continue
                }
            }
            if (ch == '*' || ch == '_') {
                val canOpen = i + 1 < source.length && !source[i + 1].isWhitespace() &&
                    !(ch == '_' && i > 0 && source[i - 1].isLetterOrDigit())
                if (canOpen) {
                    val close = findClosingSingle(source, i + 1, ch)
                    if (close != -1) {
                        flush()
                        out += parseInline(source.substring(i + 1, close), bold = bold, italic = true, strike = strike, code = false, link = link)
                        i = close + 1
                        continue
                    }
                }
            }
            if (ch == '[') {
                val closeBracket = findClosingBracket(source, i)
                if (closeBracket != -1 && closeBracket + 1 < source.length && source[closeBracket + 1] == '(') {
                    val closeParen = source.indexOf(')', closeBracket + 2)
                    if (closeParen != -1) {
                        flush()
                        out += parseInline(
                            source = source.substring(i + 1, closeBracket),
                            bold = bold,
                            italic = italic,
                            strike = strike,
                            code = false,
                            link = true,
                        )
                        i = closeParen + 1
                        continue
                    }
                }
            }
            if (ch == '<') {
                val close = source.indexOf('>', i + 1)
                if (close != -1) {
                    val url = source.substring(i + 1, close)
                    if (url.startsWith("http://") || url.startsWith("https://")) {
                        flush()
                        out += ExportInline.Text(url, bold = bold, italic = italic, strike = strike, link = true)
                        i = close + 1
                        continue
                    }
                }
            }
        }

        plain.append(ch)
        i++
    }
    flush()
    return mergeTextRuns(out)
}

private fun mergeTextRuns(items: List<ExportInline>): List<ExportInline> {
    val out = mutableListOf<ExportInline>()
    for (item in items) {
        val last = out.lastOrNull()
        if (item is ExportInline.Text && last is ExportInline.Text &&
            last.bold == item.bold && last.italic == item.italic && last.code == item.code &&
            last.strike == item.strike && last.link == item.link
        ) {
            out[out.lastIndex] = last.copy(text = last.text + item.text)
        } else if (item is ExportInline.Text && item.text.isEmpty()) {
            continue
        } else {
            out += item
        }
    }
    return out
}

private fun isEscaped(source: String, index: Int): Boolean {
    var backslashes = 0
    var i = index - 1
    while (i >= 0 && source[i] == '\\') {
        backslashes++
        i--
    }
    return backslashes % 2 == 1
}

private fun findClosing(source: String, from: Int, marker: String): Int {
    var index = source.indexOf(marker, from)
    while (index != -1) {
        if (!isEscaped(source, index) && index > from) return index
        index = source.indexOf(marker, index + marker.length)
    }
    return -1
}

private fun findClosingSingle(source: String, from: Int, marker: Char): Int {
    var i = from
    while (i < source.length) {
        if (source[i] == '\\') {
            i += 2
            continue
        }
        if (source[i] == marker) {
            val prev = source[i - 1]
            val next = source.getOrNull(i + 1)
            val okBoundary = !prev.isWhitespace() && (marker != '_' || next == null || !next.isLetterOrDigit())
            if (okBoundary) return i
        }
        i++
    }
    return -1
}

private fun findClosingDollar(source: String, from: Int): Int {
    var i = from
    while (i < source.length) {
        val ch = source[i]
        if (ch == '\n') return -1
        if (ch == '\\') {
            i += 2
            continue
        }
        if (ch == '$') return i
        i++
    }
    return -1
}

private fun findClosingBracket(source: String, open: Int): Int {
    var depth = 0
    var i = open
    while (i < source.length) {
        when (source[i]) {
            '\\' -> {
                i += 2
                continue
            }
            '[' -> depth++
            ']' -> {
                depth--
                if (depth == 0) return i
            }
        }
        i++
    }
    return -1
}

private val FENCE = Regex("^\\s*(`{3,}|~{3,})\\s*([^\\s`]*).*$")
private val LIST_LINE = Regex("^ {0,3}(?:([-+*])|(\\d{1,9})[.)])[ \\t]+(.*)$")
private val TASK_MARK = Regex("^\\[([ xX])][ \\t]+(.*)$")
private val HEADING_MARK = Regex("^ {0,3}(#{1,6})[ \\t]*(.*)$")
private val CALLOUT = Regex("^\\[!([A-Za-z]+)]\\s*(.*)$")

/** Parses the markdown body of one note into the shared export blocks. */
fun parseExportBlocks(body: String): List<ExportBlock> {
    val normalized = body.replace("\r\n", "\n").replace('\r', '\n')
    val out = mutableListOf<ExportBlock>()
    for (block in splitMarkdownBlocks(normalized)) {
        when (block.kind) {
            MarkdownBlockKind.HEADING -> parseHeadingBlock(block.raw)?.let(out::add)
            MarkdownBlockKind.PARAGRAPH -> parseParagraphBlock(block.raw, out)
            MarkdownBlockKind.CODE -> parseCodeBlock(block.raw)?.let(out::add)
            MarkdownBlockKind.MATH -> parseMathBlock(block.raw)?.let { out += ExportBlock.Math(it) }
            MarkdownBlockKind.TABLE -> parseTableBlock(block.raw)?.let(out::add)
            MarkdownBlockKind.QUOTE -> parseQuoteBlock(block.raw)?.let(out::add)
            MarkdownBlockKind.LIST -> parseListBlock(block.raw)?.let(out::add)
            MarkdownBlockKind.RULE -> out += ExportBlock.Rule
        }
    }
    return out
}

private fun parseHeadingBlock(raw: String): ExportBlock.Heading? {
    val trimmed = raw.trim()
    val match = HEADING_MARK.find(trimmed) ?: return null
    val level = match.groupValues[1].length
    val text = match.groupValues[2].trim().trimEnd('#').trim()
    val inlines = parseExportInlines(text)
    if (inlines.isEmpty()) return ExportBlock.Heading(level, listOf(ExportInline.Text("")))
    return ExportBlock.Heading(level, inlines)
}

private fun parseParagraphBlock(raw: String, out: MutableList<ExportBlock>) {
    val paragraphLines = mutableListOf<String>()
    fun flush() {
        if (paragraphLines.isEmpty()) return
        val text = paragraphLines.joinToString(separator = " ").trim()
        paragraphLines.clear()
        if (text.isEmpty()) return
        val inlines = parseExportInlines(text)
        if (inlines.isNotEmpty()) out += ExportBlock.Paragraph(inlines)
    }
    for (rawLine in raw.lines()) {
        val line = rawLine.trim()
        if (line.isEmpty()) {
            flush()
            continue
        }
        if (parseNoteVoiceBlock(line) != null) {
            flush()
            out += ExportBlock.Voice
            continue
        }
        val image = parseNoteImageBlock(line)
        if (image != null) {
            flush()
            out += ExportBlock.Image(alt = image.alt, path = image.path)
            continue
        }
        paragraphLines += line
    }
    flush()
}

private fun parseCodeBlock(raw: String): ExportBlock.Code? {
    val lines = raw.replace("\r\n", "\n").lines()
    if (lines.isEmpty()) return null
    val first = lines.first()
    val marker = FENCE.find(first)?.groupValues?.get(1) ?: return null
    val language = FENCE.find(first)?.groupValues?.get(2)?.takeIf { it.isNotBlank() }
    val content = lines.drop(1).toMutableList()
    if (content.isNotEmpty()) {
        val last = content.last().trim()
        if (last.length >= marker.length && last.all { it == marker.first() }) {
            content.removeAt(content.lastIndex)
        }
    }
    return ExportBlock.Code(content.joinToString("\n").trimEnd(), language)
}

private fun parseMathBlock(raw: String): String? {
    var text = raw.trim()
    if (!text.startsWith("$$")) return null
    text = text.removePrefix("$$")
    if (text.endsWith("$$")) text = text.dropLast(2)
    val latex = text.trim()
    return latex.takeIf { it.isNotEmpty() }
}

private fun parseQuoteBlock(raw: String): ExportBlock.Quote? {
    val paragraphs = mutableListOf<List<ExportInline>>()
    val current = mutableListOf<String>()
    fun flush() {
        if (current.isEmpty()) return
        val text = current.joinToString(separator = " ").trim()
        current.clear()
        if (text.isNotEmpty()) {
            val inlines = parseExportInlines(text)
            if (inlines.isNotEmpty()) paragraphs += inlines
        }
    }
    var first = true
    for (rawLine in raw.lines()) {
        val line = rawLine.trimStart().removePrefix(">").let { if (it.startsWith(" ")) it.drop(1) else it }.trimEnd()
        if (line.isBlank()) {
            flush()
            first = false
            continue
        }
        var content = line
        if (first) {
            val callout = CALLOUT.find(content)
            if (callout != null) {
                val label = when (callout.groupValues[1].uppercase()) {
                    "WARNING", "CAUTION" -> "هشدار:"
                    "IMPORTANT" -> "مهم:"
                    "TIP", "HINT" -> "نکته:"
                    "QUESTION" -> "پرسش:"
                    "EXAMPLE" -> "مثال:"
                    "QUOTE" -> "نقل‌قول:"
                    else -> "یادداشت:"
                }
                val rest = callout.groupValues[2].trim()
                content = if (rest.isEmpty()) label else "$label $rest"
            }
        }
        first = false
        current += content
    }
    flush()
    return if (paragraphs.isEmpty()) null else ExportBlock.Quote(paragraphs)
}

private fun parseListBlock(raw: String): ExportBlock.ListBlock? {
    val items = mutableListOf<ExportListItem>()
    var numberCounter = 0
    var lastWasNumber = false
    for (rawLine in raw.lines()) {
        val line = rawLine.trimEnd()
        if (line.isBlank()) continue
        val match = LIST_LINE.matchEntire(line)
        if (match != null) {
            val bullet = match.groupValues[1]
            val numberRaw = match.groupValues[2]
            var text = match.groupValues[3].trim()
            val task = TASK_MARK.find(text)
            if (task != null) {
                val checked = task.groupValues[1].equals("x", ignoreCase = true)
                text = task.groupValues[2].trim()
                items += ExportListItem(
                    marker = if (checked) ListMarkerKind.CHECKED else ListMarkerKind.UNCHECKED,
                    inlines = parseExportInlines(text),
                )
                lastWasNumber = false
            } else if (numberRaw.isNotEmpty()) {
                numberCounter = if (lastWasNumber) numberCounter + 1 else numberRaw.toIntOrNull()?.coerceAtLeast(1) ?: 1
                lastWasNumber = true
                items += ExportListItem(
                    marker = ListMarkerKind.NUMBER,
                    inlines = parseExportInlines(text),
                    number = numberCounter,
                )
            } else if (bullet.isNotEmpty()) {
                lastWasNumber = false
                items += ExportListItem(
                    marker = ListMarkerKind.BULLET,
                    inlines = parseExportInlines(text),
                )
            }
        } else if (items.isNotEmpty()) {
            val last = items.last()
            val continuation = line.trim()
            if (continuation.isNotEmpty()) {
                val merged = (last.inlines.plainText() + " " + continuation).trim()
                items[items.lastIndex] = last.copy(inlines = parseExportInlines(merged))
            }
        }
    }
    return if (items.isEmpty()) null else ExportBlock.ListBlock(items)
}

private fun parseTableBlock(raw: String): ExportBlock.Table? {
    val lines = raw.lines().filter { it.isNotBlank() }
    if (lines.size < 2) return null
    val header = splitTableRow(lines[0])
    val rows = lines.drop(2).map(::splitTableRow)
    val columnCount = maxOf(header.size, rows.maxOfOrNull { it.size } ?: 0)
    if (columnCount == 0) return null
    fun pad(cells: List<String>): List<String> =
        if (cells.size >= columnCount) cells.take(columnCount) else cells + List(columnCount - cells.size) { "" }
    return ExportBlock.Table(
        header = pad(header).map { parseExportInlines(it.trim()) },
        rows = rows.map { row -> pad(row).map { parseExportInlines(it.trim()) } },
    )
}

private fun splitTableRow(row: String): List<String> {
    var text = row.trim()
    if (text.startsWith("|")) text = text.substring(1)
    if (text.endsWith("|") && !text.endsWith("\\|")) text = text.dropLast(1)
    val cells = mutableListOf<String>()
    val current = StringBuilder()
    var i = 0
    while (i < text.length) {
        val ch = text[i]
        if (ch == '\\' && i + 1 < text.length && text[i + 1] == '|') {
            current.append('|')
            i += 2
            continue
        }
        if (ch == '|') {
            cells += current.toString()
            current.clear()
        } else {
            current.append(ch)
        }
        i++
    }
    cells += current.toString()
    return cells
}
