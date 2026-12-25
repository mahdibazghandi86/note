package ir.vandad.note.ui.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import ir.vandad.note.util.toPersianDigits
import java.io.File

/**
 * One voice line in the note: `![[assets/voice-<time>.m4a]]` or with a label
 * `![[assets/voice-<time>.m4a|توضیح استاد]]` (Obsidian embed syntax).
 */
data class NoteVoiceBlock(
    val path: String,
    val label: String = "",
)

/** A loaded voice file and its saved length. */
data class NoteVoiceData(
    val file: File,
    val durationMs: Long,
)

private data class VoiceLineRange(
    val start: Int,
    val endExclusive: Int,
)

private val EXTRA_NEWLINES = Regex("\n{3,}")

/** True for a safe audio reference inside the course assets folder. */
fun isLocalAssetVoicePath(path: String): Boolean {
    if (!path.startsWith("assets/")) return false
    val name = path.removePrefix("assets/")
    if (name.isEmpty() || name.contains('/') || name.contains('\\') || name.startsWith('.')) return false
    if (name.contains("..")) return false
    return name.substringAfterLast('.', "").lowercase() == "m4a"
}

/** Removes brackets and newlines from a user-entered label; keeps Persian text intact. */
fun sanitizeVoiceLabel(label: String): String =
    label.replace("[", "")
        .replace("]", "")
        .replace(Regex("\\s+"), " ")
        .trim()

private fun parseVoiceLine(line: String): NoteVoiceBlock? {
    val trimmed = line.trim()
    if (trimmed.length < 6 || !trimmed.startsWith("![[") || !trimmed.endsWith("]]")) return null
    val inner = trimmed.substring(3, trimmed.length - 2)
    if (inner.isEmpty() || inner.contains('\n') || inner.contains('\r')) return null
    val pipe = inner.indexOf('|')
    val rawPath = if (pipe >= 0) inner.substring(0, pipe) else inner
    val rawLabel = if (pipe >= 0) inner.substring(pipe + 1) else ""
    val path = rawPath.trim()
    if (!isLocalAssetVoicePath(path)) return null
    val label = sanitizeVoiceLabel(rawLabel)
    // Reject nested brackets so the embed cannot swallow later text.
    if (rawLabel.contains('[') || rawLabel.contains(']')) return null
    return NoteVoiceBlock(path = path, label = label)
}

/**
 * Parses a block that contains exactly one local voice embed line. Any other
 * markdown stays with the normal renderer, so source text is never changed.
 */
fun parseNoteVoiceBlock(raw: String): NoteVoiceBlock? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty() || trimmed.contains('\n')) return null
    return parseVoiceLine(trimmed)
}

/** Markdown line that the editor stores for one voice asset (with an optional label). */
fun voiceMarkdownLine(relativePath: String, label: String = ""): String {
    val clean = sanitizeVoiceLabel(label)
    return if (clean.isEmpty()) "![[$relativePath]]" else "![[$relativePath|$clean]]"
}

/** True when [text] still contains a voice line that references [relativePath]. */
fun containsVoiceReference(text: String, relativePath: String): Boolean =
    findVoiceLineRange(text, relativePath) != null

/** Caret offset right after the `]]` of the voice line, or text length when not found. */
fun voiceLineEndOffset(text: String, relativePath: String): Int {
    val range = findVoiceLineRange(text, relativePath) ?: return text.length
    return range.endExclusive.coerceIn(0, text.length)
}

private fun findVoiceLineRange(text: String, relativePath: String): VoiceLineRange? {
    var lineStart = 0
    while (lineStart <= text.length) {
        val newline = text.indexOf('\n', lineStart)
        val lineEnd = if (newline < 0) text.length else newline
        val block = parseVoiceLine(text.substring(lineStart, lineEnd))
        if (block != null && block.path == relativePath) {
            return VoiceLineRange(start = lineStart, endExclusive = lineEnd)
        }
        if (newline < 0) break
        lineStart = newline + 1
    }
    return null
}

/**
 * Inserts a voice block as its own line at the cursor (or replaces the selection).
 * Blank lines are added around it when missing, so the text before and after stays
 * intact and the player appears between the surrounding paragraphs. The caret sits
 * right after the voice line.
 */
fun insertVoiceMarkdown(
    text: String,
    selection: TextRange,
    relativePath: String,
    label: String = "",
): TextFieldValue {
    require(isLocalAssetVoicePath(relativePath)) { "Unsupported voice path: $relativePath" }
    val start = selection.min.coerceIn(0, text.length)
    val end = selection.max.coerceIn(start, text.length)
    val before = text.substring(0, start)
    val after = text.substring(end)

    val prefix = when {
        before.isEmpty() -> ""
        before.endsWith("\n\n") -> ""
        before.endsWith("\n") -> "\n"
        else -> "\n\n"
    }
    val suffix = when {
        after.isEmpty() -> ""
        after.startsWith("\n\n") -> ""
        after.startsWith("\n") -> "\n"
        else -> "\n\n"
    }
    val line = voiceMarkdownLine(relativePath, label)
    val inserted = buildString {
        append(before)
        append(prefix)
        append(line)
        append(suffix)
        append(after)
    }
    val caret = (before.length + prefix.length + line.length).coerceIn(0, inserted.length)
    return TextFieldValue(inserted, TextRange(caret))
}

/**
 * Replaces one voice embed line with another path, keeping its position, its
 * label and the surrounding text untouched. Returns null when the old reference
 * is not found.
 */
fun replaceVoiceMarkdown(text: String, oldPath: String, newPath: String): String? {
    require(isLocalAssetVoicePath(newPath)) { "Unsupported voice path: $newPath" }
    val range = findVoiceLineRange(text, oldPath) ?: return null
    val oldBlock = parseVoiceLine(text.substring(range.start, range.endExclusive)) ?: return null
    return text.replaceRange(
        range.start,
        range.endExclusive,
        voiceMarkdownLine(newPath, oldBlock.label),
    )
}

/**
 * Changes only the label (name) of a voice line. An empty label removes the alias
 * and the player shows the default title again.
 */
fun setVoiceLabelMarkdown(text: String, path: String, label: String): String? {
    val range = findVoiceLineRange(text, path) ?: return null
    return text.replaceRange(range.start, range.endExclusive, voiceMarkdownLine(path, label))
}

/**
 * Removes one voice embed line from the note text and tidies up the blank lines
 * that were added around it. Surrounding text is preserved.
 */
fun removeVoiceMarkdown(text: String, path: String): String {
    val range = findVoiceLineRange(text, path) ?: return text
    val endExclusive = if (range.endExclusive < text.length) range.endExclusive + 1 else range.endExclusive
    val atEnd = range.endExclusive >= text.length
    var result = text.removeRange(range.start, endExclusive)
    result = result.replace(EXTRA_NEWLINES, "\n\n")
    if (range.start == 0) result = result.trimStart('\n')
    if (atEnd && range.start > 0) result = result.trimEnd('\n')
    return result
}

/** "۰:۰۵" style label for the player; hours are added only when needed. */
fun formatVoiceTime(millis: Long): String {
    val totalSeconds = millis.coerceAtLeast(0L) / 1000L
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    val raw = if (minutes >= 60) {
        val hours = minutes / 60
        "%d:%02d:%02d".format(hours, minutes % 60, seconds)
    } else {
        "%d:%02d".format(minutes, seconds)
    }
    return toPersianDigits(raw)
}
