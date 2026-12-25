package ir.vandad.note.ui.editor

import androidx.compose.ui.text.style.TextDirection

/** Reading direction of one line of note text. */
enum class LineDirection { LTR, RTL }

/**
 * True for letters of the Persian/Arabic script.
 * Persian punctuation and Persian digits are not letters and do not set the direction alone.
 */
fun isRtlLetter(ch: Char): Boolean =
    Character.isLetter(ch) && (
        ch in '\u0600'..'\u06FF' ||
            ch in '\u0750'..'\u077F' ||
            ch in '\u08A0'..'\u08FF' ||
            ch in '\uFB50'..'\uFDFF' ||
            ch in '\uFE70'..'\uFEFF'
        )

fun isLatinLetter(ch: Char): Boolean = ch in 'A'..'Z' || ch in 'a'..'z'

/**
 * Direction of a line from its first strong letter, as the Unicode bidi
 * algorithm does:
 * - first Persian/Arabic letter makes the line right-to-left,
 * - first Latin letter makes the line left-to-right,
 * - a line without letters (numbers, punctuation, emoji) uses [fallback].
 */
fun detectLineDirection(
    text: String,
    fallback: LineDirection = LineDirection.RTL,
): LineDirection {
    for (ch in text) {
        if (isRtlLetter(ch)) return LineDirection.RTL
        if (isLatinLetter(ch)) return LineDirection.LTR
    }
    return fallback
}

/** Compose text direction of a line; code is always left-to-right. */
fun lineTextDirection(
    text: String,
    fallback: LineDirection = LineDirection.RTL,
): TextDirection = when (detectLineDirection(text, fallback)) {
    LineDirection.RTL -> TextDirection.Rtl
    LineDirection.LTR -> TextDirection.Ltr
}

/** True when the text has at least one Persian/Arabic letter. */
fun hasPersianLetters(text: String): Boolean = text.any(::isRtlLetter)

/** Splits a text block into lines and gives the direction of each line. */
fun blockLineDirections(
    text: String,
    fallback: LineDirection = LineDirection.RTL,
): List<Pair<String, LineDirection>> =
    text.split('\n').map { line -> line to detectLineDirection(line, fallback) }
