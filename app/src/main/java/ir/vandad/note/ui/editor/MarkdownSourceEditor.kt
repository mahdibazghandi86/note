package ir.vandad.note.ui.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp


internal enum class EditorLineKind {
    TEXT, HEADING, FENCE, CODE, QUOTE, BULLET, ORDERED, CHECKBOX,
}

/** One source line of the editor with its markdown prefix split from the editable content. */
internal data class ParsedEditorLine(
    val kind: EditorLineKind,
    val prefix: String,
    val content: String,
    val headingLevel: Int = 0,
    val marker: String = "",
    val checked: Boolean = false,
)

private val EDITOR_HEADING_REGEX = Regex("^(\\s*)(#{1,6})\\s+(.*)$")
private val EDITOR_CHECKBOX_REGEX = Regex("^(\\s*[-*+]\\s+\\[([ xX])]\\s+)(.*)$")
private val EDITOR_BULLET_REGEX = Regex("^(\\s*[-*+]\\s+)(.*)$")
private val EDITOR_ORDERED_REGEX = Regex("^(\\s*(\\d+)[.)]\\s+)(.*)$")
private val EDITOR_QUOTE_REGEX = Regex("^(\\s*>\\s?)(.*)$")

/** True for lines that are inside a fenced code block (fence lines are not code). */
internal fun codeLineFlags(lines: List<String>): List<Boolean> {
    var inCode = false
    return lines.map { line ->
        if (line.trimStart().startsWith("```")) {
            inCode = !inCode
            false
        } else {
            inCode
        }
    }
}

internal fun parseEditorLine(raw: String, inCode: Boolean): ParsedEditorLine {
    if (raw.trimStart().startsWith("```")) {
        return ParsedEditorLine(kind = EditorLineKind.FENCE, prefix = "", content = raw)
    }
    if (inCode) {
        return ParsedEditorLine(kind = EditorLineKind.CODE, prefix = "", content = raw)
    }
    EDITOR_HEADING_REGEX.matchEntire(raw)?.let { match ->
        val content = match.groupValues[3]
        val prefix = raw.substring(0, raw.length - content.length)
        return ParsedEditorLine(
            kind = EditorLineKind.HEADING,
            prefix = prefix,
            content = content,
            headingLevel = match.groupValues[2].length,
        )
    }
    EDITOR_CHECKBOX_REGEX.matchEntire(raw)?.let { match ->
        return ParsedEditorLine(
            kind = EditorLineKind.CHECKBOX,
            prefix = match.groupValues[1],
            content = match.groupValues[3],
            checked = match.groupValues[2] != " ",
        )
    }
    EDITOR_QUOTE_REGEX.matchEntire(raw)?.let { match ->
        return ParsedEditorLine(kind = EditorLineKind.QUOTE, prefix = match.groupValues[1], content = match.groupValues[2])
    }
    EDITOR_BULLET_REGEX.matchEntire(raw)?.let { match ->
        return ParsedEditorLine(
            kind = EditorLineKind.BULLET,
            prefix = match.groupValues[1],
            content = match.groupValues[2],
            marker = "•",
        )
    }
    EDITOR_ORDERED_REGEX.matchEntire(raw)?.let { match ->
        return ParsedEditorLine(
            kind = EditorLineKind.ORDERED,
            prefix = match.groupValues[1],
            content = match.groupValues[3],
            marker = "${match.groupValues[2]}.",
        )
    }
    return ParsedEditorLine(kind = EditorLineKind.TEXT, prefix = "", content = raw)
}

private fun lineStarts(text: String): List<Int> {
    val starts = mutableListOf(0)
    text.forEachIndexed { index, ch -> if (ch == '\n') starts.add(index + 1) }
    return starts
}

private fun lineIndexAt(starts: List<Int>, offset: Int): Int {
    var result = 0
    starts.forEachIndexed { index, start -> if (start <= offset) result = index }
    return result
}

/**
 * Raw markdown source editor: plain text with comfortable typography, larger
 * headings, code lines with a background, quotes with a side line, real
 * checkboxes and list markers on the correct side. Every line gets its own
 * reading direction, so Persian lines are right-to-left and English lines are
 * left-to-right, including the cursor and the selection.
 */
@Composable
fun MarkdownSourceEditor(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    focusRequest: EditorFocusRequest? = null,
) {
    val text = value.text
    val lines = remember(text) { text.split('\n') }
    val starts = remember(text) { lineStarts(text) }
    val codeFlags = remember(lines) { codeLineFlags(lines) }
    val activeLine = lineIndexAt(starts, value.selection.start)
    val focusRequesters = remember { mutableStateMapOf<Int, FocusRequester>() }
    var pendingFocusLine by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(pendingFocusLine, lines.size) {
        val line = pendingFocusLine ?: return@LaunchedEffect
        if (line in lines.indices) focusRequesters[line]?.requestFocus()
        pendingFocusLine = null
    }

    LaunchedEffect(focusRequest) {
        val request = focusRequest ?: return@LaunchedEffect
        val line = lineIndexAt(starts, request.offset.coerceIn(0, text.length))
        if (line in lines.indices) focusRequesters[line]?.requestFocus()
    }

    fun applyLineChange(
        index: Int,
        prefixLength: Int,
        newContent: TextFieldValue,
    ) {
        val lineStart = starts[index]
        val oldLine = lines[index]
        val fullText = prefixFor(index, oldLine, codeFlags[index]) + newContent.text
        val newText = text.substring(0, lineStart) + fullText + text.substring(lineStart + oldLine.length)
        val newStart = (lineStart + prefixLength + newContent.selection.start).coerceIn(0, newText.length)
        val newEnd = (lineStart + prefixLength + newContent.selection.end).coerceIn(0, newText.length)
        onValueChange(TextFieldValue(newText, TextRange(newStart, newEnd)))
        if (newContent.text.contains('\n')) {
            val lineBreaks = newContent.text.substring(0, newContent.selection.start).count { it == '\n' }
            pendingFocusLine = index + lineBreaks
        }
    }

    fun toggleCheckbox(index: Int, parsed: ParsedEditorLine) {
        val lineStart = starts[index]
        val oldLine = lines[index]
        val newPrefix = parsed.prefix.replace(Regex("\\[[ xX]]"), if (parsed.checked) "[ ]" else "[x]")
        val newLine = newPrefix + parsed.content
        val newText = text.substring(0, lineStart) + newLine + text.substring(lineStart + oldLine.length)
        val selection = value.selection.start.coerceIn(0, newText.length)
        onValueChange(TextFieldValue(newText, TextRange(selection, selection)))
    }

    fun mergeWithPreviousLine(index: Int) {
        if (index <= 0) return
        val lineStart = starts[index]
        val newText = text.substring(0, lineStart - 1) + text.substring(lineStart)
        val cursor = (lineStart - 1).coerceIn(0, newText.length)
        onValueChange(TextFieldValue(newText, TextRange(cursor, cursor)))
        pendingFocusLine = index - 1
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 220.dp)
            .testTag("editor-source-root"),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        lines.forEachIndexed { index, rawLine ->
            key(index) {
                val parsed = parseEditorLine(rawLine, codeFlags[index])
                val lineStart = starts[index]
                val prefixLength = parsed.prefix.length
                val isCode = parsed.kind == EditorLineKind.CODE || parsed.kind == EditorLineKind.FENCE
                val direction = when (parsed.kind) {
                    EditorLineKind.CODE, EditorLineKind.FENCE -> TextDirection.Ltr
                    else -> lineTextDirection(parsed.content, fallback = LineDirection.RTL)
                }
                // The field layout direction must match the line direction too, so a
                // short English line is placed at the left edge of the full-width field
                // and not at the right (start) edge of the RTL app.
                val lineLayoutDirection = when (direction) {
                    TextDirection.Ltr -> LayoutDirection.Ltr
                    else -> LayoutDirection.Rtl
                }
                val contentSelection = if (index == activeLine) {
                    val start = (value.selection.min - lineStart - prefixLength).coerceIn(0, parsed.content.length)
                    val end = (value.selection.max - lineStart - prefixLength).coerceIn(0, parsed.content.length)
                    TextRange(start, end)
                } else {
                    TextRange(parsed.content.length)
                }
                val requester = focusRequesters.getOrPut(index) { FocusRequester() }
                val onContentChange: (TextFieldValue) -> Unit = { newValue ->
                    applyLineChange(index, prefixLength, newValue)
                }
                val baseModifier = Modifier
                    .focusRequester(requester)
                    .onPreviewKeyEvent { event ->
                        if (event.type == KeyEventType.KeyDown &&
                            event.key == Key.Backspace &&
                            parsed.content.isEmpty() &&
                            value.selection.collapsed &&
                            value.selection.start == lineStart + prefixLength
                        ) {
                            mergeWithPreviousLine(index)
                            true
                        } else {
                            false
                        }
                    }

                CompositionLocalProvider(LocalLayoutDirection provides lineLayoutDirection) {
                when (parsed.kind) {
                    EditorLineKind.HEADING -> {
                        val style = when (parsed.headingLevel) {
                            1 -> TextStyle(fontSize = 24.sp, lineHeight = 34.sp, fontWeight = FontWeight.Bold)
                            2 -> TextStyle(fontSize = 20.sp, lineHeight = 30.sp, fontWeight = FontWeight.Bold)
                            3 -> TextStyle(fontSize = 17.sp, lineHeight = 27.sp, fontWeight = FontWeight.SemiBold)
                            else -> TextStyle(fontSize = 15.sp, lineHeight = 25.sp, fontWeight = FontWeight.SemiBold)
                        }
                        EditorField(
                            value = TextFieldValue(parsed.content, contentSelection),
                            onValueChange = onContentChange,
                            modifier = baseModifier.fillMaxWidth(),
                            textStyle = style.copy(
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Start,
                                textDirection = direction,
                            ),
                        )
                    }

                    EditorLineKind.FENCE -> {
                        EditorField(
                            value = TextFieldValue(parsed.content, contentSelection),
                            onValueChange = onContentChange,
                            modifier = baseModifier.fillMaxWidth(),
                            textStyle = MaterialTheme.typography.bodySmall.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                lineHeight = 20.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Start,
                                textDirection = TextDirection.Ltr,
                            ),
                        )
                    }

                    EditorLineKind.CODE -> {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerLow,
                            border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Box(modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)) {
                                EditorField(
                                    value = TextFieldValue(parsed.content, contentSelection),
                                    onValueChange = onContentChange,
                                    modifier = Modifier.fillMaxWidth(),
                                    textStyle = MaterialTheme.typography.bodySmall.copy(
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 13.sp,
                                        lineHeight = 21.sp,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        textAlign = TextAlign.Start,
                                        textDirection = TextDirection.Ltr,
                                    ),
                                )
                            }
                        }
                    }

                    EditorLineKind.QUOTE -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(3.dp)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(2.dp))
                                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.7f)),
                            )
                            Spacer(Modifier.width(10.dp))
                            EditorField(
                                value = TextFieldValue(parsed.content, contentSelection),
                                onValueChange = onContentChange,
                                modifier = baseModifier.weight(1f),
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = 15.sp,
                                    lineHeight = 27.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Start,
                                    textDirection = direction,
                                ),
                            )
                        }
                    }

                    EditorLineKind.CHECKBOX -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Checkbox(
                                checked = parsed.checked,
                                onCheckedChange = { toggleCheckbox(index, parsed) },
                                colors = CheckboxDefaults.colors(
                                    checkedColor = MaterialTheme.colorScheme.primary,
                                    checkmarkColor = MaterialTheme.colorScheme.background,
                                    uncheckedColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                ),
                                modifier = Modifier.semantics {
                                    contentDescription = if (parsed.checked) "انجام‌شده" else "انجام‌نشده"
                                },
                            )
                            EditorField(
                                value = TextFieldValue(parsed.content, contentSelection),
                                onValueChange = onContentChange,
                                modifier = baseModifier.weight(1f).padding(top = 10.dp),
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = 15.sp,
                                    lineHeight = 27.sp,
                                    color = if (parsed.checked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                                    textDecoration = if (parsed.checked) TextDecoration.LineThrough else null,
                                    textAlign = TextAlign.Start,
                                    textDirection = direction,
                                ),
                            )
                        }
                    }

                    EditorLineKind.BULLET, EditorLineKind.ORDERED -> {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Text(
                                text = parsed.marker,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = 15.sp,
                                    lineHeight = 27.sp,
                                ),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(start = 8.dp, end = 8.dp),
                            )
                            EditorField(
                                value = TextFieldValue(parsed.content, contentSelection),
                                onValueChange = onContentChange,
                                modifier = baseModifier.weight(1f),
                                textStyle = MaterialTheme.typography.bodyLarge.copy(
                                    fontSize = 15.sp,
                                    lineHeight = 27.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    textAlign = TextAlign.Start,
                                    textDirection = direction,
                                ),
                            )
                        }
                    }

                    EditorLineKind.TEXT -> {
                        val isOnlyLine = lines.size == 1
                        EditorField(
                            value = TextFieldValue(parsed.content, contentSelection),
                            onValueChange = onContentChange,
                            modifier = baseModifier.fillMaxWidth().then(
                                if (isOnlyLine) Modifier.heightIn(min = 220.dp) else Modifier,
                            ),
                            textStyle = MaterialTheme.typography.bodyLarge.copy(
                                fontSize = 15.sp,
                                lineHeight = 27.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                                textAlign = TextAlign.Start,
                                textDirection = direction,
                            ),
                            placeholder = if (isOnlyLine && parsed.content.isEmpty()) placeholder else null,
                        )
                    }
                }
                }
            }
        }
    }
}

/** Prefix hidden from the field for this line (heading marks, list marks, quote mark). */
private fun prefixFor(index: Int, rawLine: String, inCode: Boolean): String =
    parseEditorLine(rawLine, inCode).prefix

@Composable
private fun EditorField(
    value: TextFieldValue,
    onValueChange: (TextFieldValue) -> Unit,
    modifier: Modifier,
    textStyle: TextStyle,
    placeholder: String? = null,
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.defaultMinSize(minHeight = 28.dp),
        textStyle = textStyle,
        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
        decorationBox = { innerTextField ->
            Box {
                if (placeholder != null && value.text.isEmpty()) {
                    Text(
                        text = placeholder,
                        style = textStyle,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                innerTextField()
            }
        },
    )
}
