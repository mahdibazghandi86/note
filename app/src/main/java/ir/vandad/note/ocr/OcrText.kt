package ir.vandad.note.ocr

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import ir.vandad.note.whisper.insertWhisperText
import kotlin.math.ceil
import kotlin.math.roundToInt

/** One recognized line of a CTC model output. */
data class DecodedCtc(
    val text: String,
    val confidence: Float,
)

/**
 * Greedy CTC decoding for PP-OCRv5 recognition outputs.
 *
 * The model output already contains softmax probabilities with shape [T, C]:
 * index 0 is blank, 1..dict.size are dictionary characters and the last index
 * is the space character (use_space_char). Repeats of the same class collapse,
 * and blanks separate repeated characters.
 */
fun ctcGreedyDecode(
    probabilities: FloatArray,
    timesteps: Int,
    classes: Int,
    dict: List<String>,
): DecodedCtc {
    if (timesteps <= 0 || classes <= 0) return DecodedCtc("", 0f)
    val expected = probabilities.size
    if (expected < timesteps * classes) return DecodedCtc("", 0f)
    val builder = StringBuilder()
    var previous = -1
    var scoreSum = 0f
    var scoreCount = 0
    for (t in 0 until timesteps) {
        val offset = t * classes
        var best = 0
        var bestProb = probabilities[offset]
        for (c in 1 until classes) {
            val value = probabilities[offset + c]
            if (value > bestProb) {
                bestProb = value
                best = c
            }
        }
        if (best != 0 && best != previous) {
            if (best <= dict.size) {
                builder.append(dict[best - 1])
            } else {
                builder.append(' ')
            }
            scoreSum += bestProb
            scoreCount += 1
        }
        previous = best
    }
    val text = builder.toString().trim()
    return DecodedCtc(
        text = text,
        confidence = if (scoreCount == 0) 0f else scoreSum / scoreCount,
    )
}

/**
 * The Arabic PP-OCRv5 recognizer was trained on visual-order labels, so its raw
 * left-to-right output is reversed for RTL lines. This converts visual order to
 * logical order: RTL characters reverse, while Latin words and digit groups stay
 * left-to-right as independent runs.
 */
fun reverseArabicVisualOrder(visual: String): String {
    if (visual.isEmpty() || !containsArabicLetter(visual)) return visual
    val tokens = mutableListOf<String>()
    val ltrRun = StringBuilder()
    fun flushLtr() {
        if (ltrRun.isNotEmpty()) {
            tokens.add(ltrRun.toString())
            ltrRun.setLength(0)
        }
    }
    for (ch in visual) {
        when {
            ch.isWhitespace() -> {
                flushLtr()
                tokens.add(ch.toString())
            }
            isLtrRunChar(ch) -> ltrRun.append(ch)
            else -> {
                flushLtr()
                tokens.add(ch.toString())
            }
        }
    }
    flushLtr()
    return tokens.asReversed().joinToString("")
}

private fun isLtrRunChar(ch: Char): Boolean =
    ch in 'a'..'z' || ch in 'A'..'Z' || ch in '0'..'9' ||
        ch in '\u0660'..'\u0669' || // Arabic-Indic digits
        ch in '\u06F0'..'\u06F9' || // Extended Arabic-Indic (Persian) digits
        ch in "\u066A\u066B\u066C\u2013.:/%+-,*=#_@&" || // separators kept inside LTR runs
        ch in "()[]{}"

/** True for Persian/Arabic letters; used for auto language detection and RTL ordering. */
fun isArabicLetter(ch: Char): Boolean {
    if (!ch.isLetter()) return false
    return ch in '\u0621'..'\u064A' ||
        ch in '\u066E'..'\u06D3' ||
        ch in '\u06FA'..'\u06FF' ||
        ch in '\uFB50'..'\uFDFF' ||
        ch in '\uFE70'..'\uFEFF'
}

fun containsArabicLetter(text: String): Boolean = text.any(::isArabicLetter)

fun containsLatinLetter(text: String): Boolean =
    text.any { it in 'a'..'z' || it in 'A'..'Z' }

/** Detects the dominant script of extracted text for display and reading direction. */
fun detectOcrScript(text: String): OcrScript {
    val arabic = text.count(::isArabicLetter)
    val latin = text.count { it in 'a'..'z' || it in 'A'..'Z' }
    return when {
        arabic > 0 && latin > 0 -> OcrScript.MIXED
        arabic > 0 -> OcrScript.PERSIAN
        latin > 0 -> OcrScript.ENGLISH
        else -> OcrScript.UNKNOWN
    }
}

/** True when the page should be read right-to-left (Persian/Arabic notes). */
fun isRtlText(text: String, language: OcrLanguage): Boolean = when (language) {
    OcrLanguage.PERSIAN -> true
    OcrLanguage.ENGLISH -> false
    OcrLanguage.AUTO -> containsArabicLetter(text)
}

/**
 * PP-OCRv5 recognition accepts a dynamic width [48, W] up to 3200. The model
 * needs a little room beyond the natural aspect width; shorter widths clip or
 * garble long lines. Widths are rounded up to a multiple of 32.
 */
fun recognitionInputWidth(naturalWidth: Int): Int {
    val natural = naturalWidth.coerceAtLeast(1)
    val padded = ceil(natural * 1.06 + 32.0).toInt()
    val rounded = ((padded + 31) / 32) * 32
    return rounded.coerceIn(320, 3200)
}

/** Natural width of a crop resized to height 48, before padding. */
fun naturalRecognitionWidth(cropWidth: Int, cropHeight: Int): Int {
    if (cropWidth <= 0 || cropHeight <= 0) return 1
    return ceil(cropWidth * 48.0 / cropHeight).toInt().coerceAtLeast(1)
}

/**
 * Inserts OCR text at the caret. When the caret sits right after an image line
 * (the gallery/scanner path inserts the image block first), the text starts on
 * a new paragraph so the image stays its own block.
 */
fun insertOcrTextIntoNote(current: TextFieldValue, extracted: String): TextFieldValue {
    val clean = extracted.trim()
    if (clean.isEmpty()) return current
    val text = current.text
    val start = current.selection.min.coerceIn(0, text.length)
    val end = current.selection.max.coerceIn(start, text.length)
    val prefix = text.substring(0, start)
    val suffix = text.substring(end)
    val lineStart = prefix.lastIndexOf('\n') + 1
    val lineBeforeCaret = prefix.substring(lineStart)
    val afterImageLine = IMAGE_LINE_AT_CARET.matches(lineBeforeCaret.trim())
    if (!afterImageLine) return insertWhisperText(current, clean)

    // Keep the image line as its own block: start the OCR text after a blank
    // line, and if other text already follows, keep a blank line before it too.
    val leading = when {
        prefix.endsWith("\n\n") -> ""
        prefix.endsWith("\n") -> "\n"
        else -> "\n\n"
    }
    val trailing = when {
        suffix.isEmpty() -> ""
        suffix.startsWith("\n") -> ""
        else -> "\n\n"
    }
    val inserted = leading + clean + trailing
    val newText = prefix + inserted + suffix
    return TextFieldValue(newText, TextRange((start + leading.length + clean.length).coerceIn(0, newText.length)))
}

private val IMAGE_LINE_AT_CARET = Regex("^!\\[[^\\]]*]\\(assets/[^)\\s]+\\)$")

/** Formats the confidence percent shown nowhere in the text; kept for tests/logs. */
fun confidencePercent(confidence: Float): Int = (confidence.coerceIn(0f, 1f) * 100f).roundToInt()
