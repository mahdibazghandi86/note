package ir.vandad.note.dictation

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue

/**
 * Pure editor state machine for live dictation.
 *
 * The streaming engine returns the whole current segment on every update.
 * This class keeps only the not-yet-frozen part as a tentative range in the
 * editor and replaces that range as the words grow. Any manual edit, caret
 * move away, language change or endpoint freezes the text already produced.
 * Later updates can then only append new words at the caret, so earlier words
 * are never rewritten and never appear twice.
 */
class DictationSession(
    initialText: String,
    initialSelection: TextRange,
    initialLanguage: DictationLanguage = DictationLanguage.AUTO,
) {
    var language: DictationLanguage = initialLanguage
        private set
    var detectedLanguage: DetectedLanguage? = null
        private set
    var lastRawText: String = ""
        private set
    var isFinished: Boolean = false
        private set

    private var lastKnownText: String = initialText
    private var lastKnownSelection: TextRange = clamp(initialSelection, initialText.length)
    private var segmentRaw: String = ""
    private var committedRaw: String = ""
    private var tentativeRange: TextRange? = null
    private var anchor: Int = insertionPoint(lastKnownSelection, initialText.length)
    private var lastFinalizedRaw: String = ""
    private var lastFinalizedAt: Int = -1

    /** Freezes the current tentative text so a language change cannot rewrite it. */
    fun setLanguage(mode: DictationLanguage) {
        if (mode == language || isFinished) return
        val selection = lastKnownSelection
        freezeTentative()
        anchor = insertionPoint(selection, lastKnownText.length)
        language = mode
        updateDetected()
    }

    /** Called for every text or selection change that came from the user or editor. */
    fun onManualEditorChange(newText: String, newSelection: TextRange) {
        if (isFinished) return
        val selection = clamp(newSelection, newText.length)
        if (newText != lastKnownText) {
            freezeTentative()
            lastKnownText = newText
            lastKnownSelection = selection
            anchor = insertionPoint(selection, newText.length)
        } else if (selection != lastKnownSelection) {
            val tentative = tentativeRange
            if (tentative != null && selection.collapsed && selection.start == tentative.max) {
                // Caret only moved to the end of the live words; keep updating them in place.
                lastKnownSelection = selection
            } else {
                freezeTentative()
                lastKnownSelection = selection
                anchor = insertionPoint(selection, newText.length)
            }
        }
        updateDetected()
    }

    /**
     * Applies one engine update to [editorValue].
     * Returns the new editor value when the text or caret changed.
     */
    fun onSpeechUpdate(update: SpeechUpdate, editorValue: TextFieldValue): TextFieldValue? {
        if (isFinished) return null
        val current = editorValue
        val currentSelection = clamp(current.selection, current.text.length)
        if (current.text != lastKnownText || currentSelection != lastKnownSelection) {
            onManualEditorChange(current.text, currentSelection)
        }

        val raw = normalizeSpeechText(update.text)
        segmentRaw = raw
        lastRawText = raw
        updateDetected()

        // Some engines flush the same final endpoint text twice; do not insert it again.
        if (update.isEndpoint && tentativeRange == null && anchor == lastFinalizedAt && raw == lastFinalizedRaw) {
            lastFinalizedRaw = ""
            lastFinalizedAt = -1
            finalizeSegment(lastKnownSelection, lastKnownText.length)
            return null
        }

        val remaining = remainingRaw(raw)
        val resolved = PersianSpellCorrector.resolveLanguage(language, raw)
        val corrected = if (remaining.isEmpty()) "" else PersianSpellCorrector.correct(remaining, resolved)

        val baseText = current.text
        val start: Int
        val end: Int
        val tentative = tentativeRange
        if (tentative != null) {
            start = tentative.min.coerceIn(0, baseText.length)
            end = tentative.max.coerceIn(start, baseText.length)
        } else {
            start = anchor.coerceIn(0, baseText.length)
            end = start
        }
        val prefix = baseText.substring(0, start)
        val suffix = baseText.substring(end)
        val rendered = if (corrected.isEmpty()) "" else renderDelta(prefix, corrected)

        if (rendered.isEmpty()) {
            if (update.isEndpoint) finalizeSegment(currentSelection, baseText.length, raw)
            return null
        }

        // Inserting at a caret in the middle of existing words must not glue them together.
        val needsSuffixSpace = suffix.isNotEmpty() &&
            suffix.first().isLetterOrDigit() &&
            rendered.last().isLetterOrDigit()
        val inserted = if (needsSuffixSpace) "$rendered " else rendered
        val newText = prefix + inserted + suffix
        val newRange = TextRange(start, start + inserted.length)
        val newSelection = TextRange(newRange.max)
        tentativeRange = newRange
        lastKnownText = newText
        lastKnownSelection = newSelection

        if (update.isEndpoint) {
            finalizeSegment(newSelection, newText.length, raw)
        }
        return if (newText != baseText || newSelection != currentSelection) {
            TextFieldValue(text = newText, selection = newSelection)
        } else {
            null
        }
    }

    /** Called after the engine sent its final update and the audio session closed. */
    fun finish() {
        if (isFinished) return
        freezeTentative()
        committedRaw = ""
        segmentRaw = ""
        tentativeRange = null
        lastFinalizedRaw = ""
        lastFinalizedAt = -1
        lastRawText = ""
        detectedLanguage = null
        isFinished = true
    }

    private fun freezeTentative() {
        if (tentativeRange != null || segmentRaw.isNotEmpty()) {
            committedRaw = segmentRaw
        }
        tentativeRange = null
        lastFinalizedRaw = ""
        lastFinalizedAt = -1
    }

    private fun finalizeSegment(selection: TextRange, textLength: Int, raw: String = "") {
        segmentRaw = ""
        committedRaw = ""
        tentativeRange = null
        anchor = insertionPoint(selection, textLength)
        lastFinalizedRaw = raw
        lastFinalizedAt = anchor
        updateDetected()
    }

    private fun remainingRaw(raw: String): String {
        if (committedRaw.isEmpty()) return raw
        if (raw.startsWith(committedRaw)) {
            return raw.substring(committedRaw.length).trim()
        }
        val committedWords = committedRaw.split(' ').count { it.isNotEmpty() }
        val rawWords = raw.split(' ').filter { it.isNotEmpty() }
        return if (rawWords.size > committedWords) {
            rawWords.drop(committedWords).joinToString(" ")
        } else {
            ""
        }
    }

    private fun renderDelta(prefix: String, core: String): String {
        if (core.isEmpty()) return ""
        if (prefix.isEmpty()) return core
        val last = prefix.last()
        val first = core.first()
        return when {
            last.isWhitespace() -> core
            first in ATTACH_TO_PREVIOUS -> core
            last in OPENING_BRACKETS -> core
            else -> " $core"
        }
    }

    private fun updateDetected() {
        detectedLanguage = PersianSpellCorrector.detectLanguage(segmentRaw)
    }

    private fun insertionPoint(selection: TextRange, textLength: Int): Int =
        (if (selection.collapsed) selection.start else selection.max).coerceIn(0, textLength)

    private fun clamp(selection: TextRange, textLength: Int): TextRange {
        val min = selection.min.coerceIn(0, textLength)
        val max = selection.max.coerceIn(0, textLength)
        return TextRange(min, max)
    }

    companion object {
        private val ATTACH_TO_PREVIOUS = setOf(
            '.', ',', '!', '?', ':', ';', '،', '؛', '؟', '…', ')', ']', '}', '»', '"', '\'', '٪', '%',
        )
        private val OPENING_BRACKETS = setOf('(', '[', '{', '«', '"', '\'')

        fun normalizeSpeechText(text: String): String =
            text.replace('\u2581', ' ')
                .replace(Regex("\\s+"), " ")
                .trim()
    }
}
