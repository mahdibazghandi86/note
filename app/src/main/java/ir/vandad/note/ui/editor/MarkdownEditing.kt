package ir.vandad.note.ui.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

/** Shortcut buttons of the note editor toolbar. */
enum class MarkupAction {
    HEADING,
    BOLD,
    ITALIC,
    LIST,
    CHECKBOX,
    QUOTE,
    CODE,
    FORMULA,
    TABLE,
}

/**
 * Applies a toolbar shortcut at the cursor or around the selection and
 * returns the new text with a sensible selection.
 */
fun applyMarkup(value: TextFieldValue, action: MarkupAction): TextFieldValue {
    val text = value.text
    val start = value.selection.min.coerceIn(0, text.length)
    val end = value.selection.max.coerceIn(0, text.length)
    return when (action) {
        MarkupAction.HEADING -> prefixLines(text, start, end, "## ")
        MarkupAction.LIST -> prefixLines(text, start, end, "- ")
        MarkupAction.CHECKBOX -> prefixLines(text, start, end, "- [ ] ")
        MarkupAction.QUOTE -> prefixLines(text, start, end, "> ")
        MarkupAction.BOLD -> wrapSelection(text, start, end, "**", "**", "متن پررنگ")
        MarkupAction.ITALIC -> wrapSelection(text, start, end, "*", "*", "متن")
        MarkupAction.CODE -> wrapSelection(text, start, end, "`", "`", "کد")
        MarkupAction.FORMULA -> wrapSelection(text, start, end, "$", "$", "x^2")
        MarkupAction.TABLE -> insertTable(text, start, end)
    }
}

/**
 * Adds [prefix] to every line touched by the selection. Lines that already have
 * the prefix stay as they are. When every line already has it, nothing changes.
 */
private fun prefixLines(text: String, start: Int, end: Int, prefix: String): TextFieldValue {
    val blockStart = if (start == 0) 0 else text.lastIndexOf('\n', start - 1) + 1
    val probe = if (end > start) end - 1 else end
    val nextBreak = text.indexOf('\n', probe)
    val blockEnd = if (nextBreak == -1) text.length else nextBreak
    val lines = text.substring(blockStart, blockEnd).split('\n')

    if (lines.all { it.startsWith(prefix) }) {
        return TextFieldValue(text, TextRange(start, end))
    }
    var addedTotal = 0
    var firstLinePrefixed = false
    val newLines = lines.mapIndexed { index, line ->
        if (line.startsWith(prefix)) {
            line
        } else {
            if (index == 0) firstLinePrefixed = true
            addedTotal += prefix.length
            prefix + line
        }
    }
    if (addedTotal == 0) return TextFieldValue(text, TextRange(start, end))

    val newBlock = newLines.joinToString("\n")
    val newText = text.substring(0, blockStart) + newBlock + text.substring(blockEnd)
    val deltaStart = if (firstLinePrefixed) prefix.length else 0
    return TextFieldValue(
        text = newText,
        selection = TextRange(
            start = (start + deltaStart).coerceIn(0, newText.length),
            end = (end + addedTotal).coerceIn(0, newText.length),
        ),
    )
}

private fun wrapSelection(
    text: String,
    start: Int,
    end: Int,
    prefix: String,
    suffix: String,
    placeholder: String,
): TextFieldValue {
    val selected = text.substring(start, end)
    return if (selected.isEmpty()) {
        val inserted = prefix + placeholder + suffix
        val newText = text.substring(0, start) + inserted + text.substring(end)
        TextFieldValue(
            text = newText,
            selection = TextRange(start + prefix.length, start + prefix.length + placeholder.length),
        )
    } else {
        val newText = text.substring(0, start) + prefix + selected + suffix + text.substring(end)
        TextFieldValue(
            text = newText,
            selection = TextRange(start + prefix.length, end + prefix.length),
        )
    }
}

/** Inserts a 2x2 GitHub markdown table on its own lines and selects the first header cell. */
private fun insertTable(text: String, start: Int, end: Int): TextFieldValue {
    val firstHeader = "ستون ۱"
    val template = "| $firstHeader | ستون ۲ |\n| --- | --- |\n|  |  |"
    val needsLeadingBreak = start > 0 && text[start - 1] != '\n'
    val needsTrailingBreak = end < text.length && text[end] != '\n'
    val inserted = buildString {
        if (needsLeadingBreak) append('\n')
        append(template)
        if (needsTrailingBreak) append('\n')
    }
    val newText = text.substring(0, start) + inserted + text.substring(end)
    val prefixLength = if (needsLeadingBreak) 1 else 0
    val cellStart = start + prefixLength + 2 // right after "| "
    val cellEnd = cellStart + firstHeader.length
    return TextFieldValue(
        text = newText,
        selection = TextRange(cellStart.coerceIn(0, newText.length), cellEnd.coerceIn(0, newText.length)),
    )
}
