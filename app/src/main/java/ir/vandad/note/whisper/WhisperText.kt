package ir.vandad.note.whisper

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

/** Joins chunk transcripts into one clean paragraph. */
fun joinWhisperTranscripts(parts: List<String>): String =
    parts.map { it.trim() }
        .filter { it.isNotEmpty() }
        .joinToString(" ")
        .replace(Regex("\\s+"), " ")
        .trim()

/**
 * Inserts a transcript into the note at the caret (or replaces the selection),
 * adding a separating space only where two words would otherwise touch.
 */
fun insertWhisperText(current: TextFieldValue, transcript: String): TextFieldValue {
    val clean = transcript.trim().replace(Regex("[ \\t]+"), " ").replace(Regex(" *\\n *"), "\n")
    if (clean.isEmpty()) return current
    val text = current.text
    val start = current.selection.min.coerceIn(0, text.length)
    val end = current.selection.max.coerceIn(start, text.length)
    val prefix = text.substring(0, start)
    val suffix = text.substring(end)

    val before = if (
        prefix.isNotEmpty() &&
        !prefix.last().isWhitespace() &&
        prefix.last() !in OPENING &&
        clean.first() !in ATTACHING_PUNCTUATION
    ) {
        " "
    } else {
        ""
    }
    val after = if (
        suffix.isNotEmpty() &&
        !suffix.first().isWhitespace() &&
        suffix.first().isLetterOrDigit() &&
        (clean.last().isLetterOrDigit() || clean.last() in SENTENCE_PUNCTUATION)
    ) {
        " "
    } else {
        ""
    }
    val inserted = before + clean + after
    val newText = prefix + inserted + suffix
    return TextFieldValue(newText, TextRange(start + inserted.length))
}

private val ATTACHING_PUNCTUATION = setOf('.', ',', '!', '?', ':', ';', '،', '؛', '؟', '…', ')', ']', '}', '»')
private val SENTENCE_PUNCTUATION = setOf('.', '!', '?', ':', '،', '؛', '؟', '…')
private val OPENING = setOf('(', '[', '{', '«')
