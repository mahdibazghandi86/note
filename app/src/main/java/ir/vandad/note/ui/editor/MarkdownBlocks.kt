package ir.vandad.note.ui.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

/** Kinds of top-level blocks in the live editor. */
enum class MarkdownBlockKind {
    PARAGRAPH, HEADING, CODE, MATH, TABLE, QUOTE, LIST, RULE,
}

/** One top-level block of the note. [raw] is the exact source stored in the markdown file. */
data class MarkdownBlock(
    val start: Int,
    val end: Int,
    val raw: String,
    val kind: MarkdownBlockKind,
)

/** Asks the editor to focus the block or line containing [offset]. */
data class EditorFocusRequest(val offset: Int, val token: Int)

/** The two ways to edit a note: Obsidian-like live preview, or the raw markdown source. */
enum class EditorMode { LIVE, SOURCE }

private data class SourceLine(val start: Int, val end: Int, val text: String)

private val FENCE_START = Regex("^\\s*(`{3,}|~{3,})")
private val HEADING = Regex("^ {0,3}#{1,6}(?:[ \\t]+|$)")
private val RULE = Regex("^ {0,3}([-*_])(?:[ \\t]*\\1){2,}[ \\t]*$")
private val LIST_START = Regex("^ {0,3}(?:[-+*]|\\d{1,9}[.)])[ \\t]+")
private val QUOTE_START = Regex("^ {0,3}>")
private val TABLE_DELIMITER_CELL = Regex("^:?-+:?$")

private fun sourceLines(text: String): List<SourceLine> {
    val lines = mutableListOf<SourceLine>()
    var start = 0
    while (start <= text.length) {
        val newline = text.indexOf('\n', start)
        val end = if (newline == -1) text.length else newline
        val rawLine = text.substring(start, end)
        lines.add(SourceLine(start, end, rawLine.trimEnd('\r')))
        if (newline == -1) break
        start = newline + 1
    }
    return lines
}

private fun fenceMarker(line: String): String? = FENCE_START.find(line)?.groupValues?.get(1)

private fun isFenceClose(line: String, marker: String): Boolean {
    val trimmed = line.trim()
    if (trimmed.length < marker.length) return false
    val char = marker.first()
    return trimmed.all { it == char } && trimmed.first() == char
}

private fun startsBlockMath(line: String): Boolean = line.trimStart().startsWith("$$")

/** True when a `$$...$$` block opens and closes on the same line. */
private fun closesMathOnSameLine(line: String): Boolean {
    val trimmed = line.trim()
    if (!trimmed.startsWith("$$")) return false
    val rest = trimmed.substring(2)
    if (rest.isEmpty()) return false
    val close = rest.indexOf("$$")
    return close != -1 && rest.substring(close + 2).isBlank()
}

private fun splitTableCells(row: String): List<String> {
    var text = row.trim()
    if (text.startsWith("|")) text = text.substring(1)
    if (text.endsWith("|") && !text.endsWith("\\|")) text = text.dropLast(1)
    val cells = mutableListOf<String>()
    val current = StringBuilder()
    for (index in text.indices) {
        val ch = text[index]
        val escaped = ch == '|' && index > 0 && text[index - 1] == '\\'
        if (ch == '|' && !escaped) {
            cells.add(current.toString())
            current.clear()
        } else {
            current.append(ch)
        }
    }
    cells.add(current.toString())
    return cells
}

private fun hasTablePipe(line: String): Boolean {
    for (index in line.indices) {
        if (line[index] == '|' && (index == 0 || line[index - 1] != '\\')) return true
    }
    return false
}

private fun isTableDelimiter(line: String): Boolean {
    if (!hasTablePipe(line)) return false
    val cells = splitTableCells(line)
    return cells.isNotEmpty() && cells.all { TABLE_DELIMITER_CELL.matches(it.trim()) }
}

private fun isTableStart(lines: List<SourceLine>, index: Int): Boolean {
    if (index + 1 >= lines.size) return false
    val header = lines[index].text
    val delimiter = lines[index + 1].text
    if (!hasTablePipe(header) || !isTableDelimiter(delimiter)) return false
    return splitTableCells(header).size == splitTableCells(delimiter).size
}

private fun startsNewBlock(lines: List<SourceLine>, index: Int): Boolean {
    val line = lines[index].text
    return fenceMarker(line) != null ||
        startsBlockMath(line) ||
        HEADING.containsMatchIn(line) ||
        RULE.matches(line) ||
        QUOTE_START.containsMatchIn(line) ||
        LIST_START.containsMatchIn(line) ||
        isTableStart(lines, index)
}

/** Block starts that end a list. Another list item does not end the list. */
private fun interruptsList(lines: List<SourceLine>, index: Int): Boolean {
    val line = lines[index].text
    return fenceMarker(line) != null ||
        startsBlockMath(line) ||
        HEADING.containsMatchIn(line) ||
        RULE.matches(line) ||
        QUOTE_START.containsMatchIn(line) ||
        isTableStart(lines, index)
}

/**
 * Splits markdown into top-level blocks that the live editor shows one by one.
 *
 * The splitter never edits the source. A block is either a paragraph, heading,
 * fenced code, display math, GFM table, quote/callout, list/task list, or a
 * horizontal rule. Blank lines between blocks stay in the source and are not
 * part of any block. Inline formulas stay inside their paragraph or list block,
 * so they are edited as raw text and rendered with the block around them.
 */
fun splitMarkdownBlocks(text: String): List<MarkdownBlock> {
    val lines = sourceLines(text)
    val blocks = mutableListOf<MarkdownBlock>()
    var index = 0

    fun addBlock(firstLine: Int, lastLine: Int, kind: MarkdownBlockKind) {
        val start = lines[firstLine].start
        val end = lines[lastLine].end
        blocks.add(MarkdownBlock(start = start, end = end, raw = text.substring(start, end), kind = kind))
    }

    while (index < lines.size) {
        val line = lines[index].text
        if (line.isBlank()) {
            index++
            continue
        }

        val fence = fenceMarker(line)
        if (fence != null) {
            var last = index
            var next = index + 1
            while (next < lines.size) {
                last = next
                if (isFenceClose(lines[next].text, fence)) break
                next++
            }
            addBlock(index, last, MarkdownBlockKind.CODE)
            index = last + 1
            continue
        }

        if (startsBlockMath(line)) {
            if (closesMathOnSameLine(line)) {
                addBlock(index, index, MarkdownBlockKind.MATH)
                index++
                continue
            }
            var last = index
            var next = index + 1
            while (next < lines.size && lines[next].text.isNotBlank()) {
                last = next
                if (lines[next].text.trimEnd().endsWith("$$")) break
                next++
            }
            addBlock(index, last, MarkdownBlockKind.MATH)
            index = last + 1
            continue
        }

        if (HEADING.containsMatchIn(line)) {
            addBlock(index, index, MarkdownBlockKind.HEADING)
            index++
            continue
        }

        if (isTableStart(lines, index)) {
            var last = index + 1
            var next = index + 2
            while (next < lines.size && lines[next].text.isNotBlank() && hasTablePipe(lines[next].text)) {
                last = next
                next++
            }
            addBlock(index, last, MarkdownBlockKind.TABLE)
            index = last + 1
            continue
        }

        if (RULE.matches(line)) {
            addBlock(index, index, MarkdownBlockKind.RULE)
            index++
            continue
        }

        if (QUOTE_START.containsMatchIn(line)) {
            var last = index
            var next = index + 1
            while (next < lines.size && lines[next].text.isNotBlank() && QUOTE_START.containsMatchIn(lines[next].text)) {
                last = next
                next++
            }
            addBlock(index, last, MarkdownBlockKind.QUOTE)
            index = last + 1
            continue
        }

        if (LIST_START.containsMatchIn(line)) {
            var last = index
            var next = index + 1
            while (next < lines.size && lines[next].text.isNotBlank() && !interruptsList(lines, next)) {
                last = next
                next++
            }
            addBlock(index, last, MarkdownBlockKind.LIST)
            index = last + 1
            continue
        }

        var last = index
        var next = index + 1
        while (next < lines.size && lines[next].text.isNotBlank() && !startsNewBlock(lines, next)) {
            last = next
            next++
        }
        addBlock(index, last, MarkdownBlockKind.PARAGRAPH)
        index = last + 1
    }
    return blocks
}

/** Index of the block that contains [offset]; the nearest earlier block wins in a gap. */
fun blockIndexForOffset(blocks: List<MarkdownBlock>, offset: Int, textLength: Int): Int {
    if (blocks.isEmpty()) return -1
    val safe = offset.coerceIn(0, textLength)
    val index = blocks.indexOfLast { it.start <= safe }
    return if (index >= 0) index else 0
}

/** Replaces [block] with [replacement] and keeps the source outside the block unchanged. */
fun replaceMarkdownBlock(text: String, block: MarkdownBlock, replacement: String): TextFieldValue {
    val newText = text.substring(0, block.start) + replacement + text.substring(block.end)
    val cursor = (block.start + replacement.length).coerceIn(0, newText.length)
    return TextFieldValue(newText, TextRange(cursor))
}
