package ir.vandad.note.ui.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

/** One image line in the note: `![alt](assets/<file>)`. Only local course assets are accepted. */
data class NoteImageBlock(
    val alt: String,
    val path: String,
)

private val IMAGE_LINE = Regex("^!\\[([^\\]]*)]\\(([^)\\s]+)\\)$")

/** True for a safe image reference inside the course assets folder. */
fun isLocalAssetImagePath(path: String): Boolean {
    if (!path.startsWith("assets/")) return false
    val name = path.removePrefix("assets/")
    if (name.isEmpty() || name.contains('/') || name.contains('\\') || name.startsWith('.')) return false
    if (name.contains("..")) return false
    val ext = name.substringAfterLast('.', "").lowercase()
    return ext == "jpg" || ext == "jpeg" || ext == "png" || ext == "webp"
}

/**
 * Parses a block that contains exactly one local image line. Any other markdown
 * stays with the normal renderer, so source text is never changed.
 */
fun parseNoteImageBlock(raw: String): NoteImageBlock? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty() || trimmed.contains('\n')) return null
    val match = IMAGE_LINE.matchEntire(trimmed) ?: return null
    val alt = match.groupValues[1].trim()
    val path = match.groupValues[2].trim()
    if (!isLocalAssetImagePath(path)) return null
    return NoteImageBlock(alt = alt, path = path)
}

/**
 * Inserts an image as its own markdown block at the cursor (or replaces the
 * selection). Blank lines are added around it when missing, so the text before
 * and after stays intact and the image renders between two sentences.
 * The returned selection sits right after the image line.
 */
fun insertImageMarkdown(
    text: String,
    selection: TextRange,
    relativePath: String,
    alt: String,
): TextFieldValue {
    require(isLocalAssetImagePath(relativePath)) { "Unsupported image path: $relativePath" }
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
    val safeAlt = alt.replace("]", "").replace("[", "").trim()
    val line = "![$safeAlt]($relativePath)"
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
