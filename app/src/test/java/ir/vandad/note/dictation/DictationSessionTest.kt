package ir.vandad.note.dictation

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DictationSessionTest {

    private fun value(text: String, cursor: Int = text.length) = TextFieldValue(text, TextRange(cursor))

    private fun apply(
        session: DictationSession,
        current: TextFieldValue,
        text: String,
        endpoint: Boolean = false,
    ): TextFieldValue = session.onSpeechUpdate(SpeechUpdate(text, endpoint), current) ?: current

    @Test
    fun growsTentativeWordsInPlaceAtCaretWithoutDuplicates() {
        val session = DictationSession("مقدمه: ", TextRange(7))
        var current = value("مقدمه: ")

        current = apply(session, current, "سلام")
        assertEquals("مقدمه: سلام", current.text)
        assertEquals(TextRange(current.text.length), current.selection)

        current = apply(session, current, "سلام دنیا")
        assertEquals("مقدمه: سلام دنیا", current.text)
        assertEquals(current.text.length, current.selection.max)

        current = apply(session, current, "سلام دنیا خوبی")
        assertEquals("مقدمه: سلام دنیا خوبی", current.text)
        assertFalse(current.text.contains("سلام سلام"))
    }

    @Test
    fun insertsAtCaretInTheMiddleOfExistingText() {
        val session = DictationSession("یک دو", TextRange(3))
        var current = value("یک دو", 3)

        current = apply(session, current, "سه")
        assertEquals("یک سه دو", current.text)
        assertEquals(6, current.selection.max)

        current = apply(session, current, "سه چهار")
        assertEquals("یک سه چهار دو", current.text)
    }

    @Test
    fun manualPunctuationFreezesPreviousWordsAndContinuesAfterIt() {
        val session = DictationSession("", TextRange(0))
        var current = value("")
        current = apply(session, current, "سلام دنیا")
        assertEquals("سلام دنیا", current.text)

        // The user types a Persian comma with the keyboard during dictation.
        current = value("سلام دنیا،")
        session.onManualEditorChange(current.text, current.selection)

        current = apply(session, current, "سلام دنیا خوبی")
        assertEquals("سلام دنیا، خوبی", current.text)
        assertEquals(1, Regex("سلام").findAll(current.text).count())
    }

    @Test
    fun manualEnterStartsANewLineAndDoesNotRepeatEarlierWords() {
        val session = DictationSession("", TextRange(0))
        var current = value("")
        current = apply(session, current, "سلام")
        assertEquals("سلام", current.text)

        current = value("سلام\n")
        session.onManualEditorChange(current.text, current.selection)

        current = apply(session, current, "سلام دنیا")
        assertEquals("سلام\nدنیا", current.text)
        assertEquals(1, Regex("سلام").findAll(current.text).count())
    }

    @Test
    fun manualSpaceDoesNotAddAnotherSpace() {
        val session = DictationSession("", TextRange(0))
        var current = value("")
        current = apply(session, current, "سلام")

        current = value("سلام ")
        session.onManualEditorChange(current.text, current.selection)

        current = apply(session, current, "سلام دنیا")
        assertEquals("سلام دنیا", current.text)
    }

    @Test
    fun endpointFinalizesWordsAndNextSegmentContinuesAtCaret() {
        val session = DictationSession("", TextRange(0))
        var current = value("")

        current = apply(session, current, "سلام", endpoint = true)
        assertEquals("سلام", current.text)

        current = apply(session, current, "خوبی")
        assertEquals("سلام خوبی", current.text)

        // A new line typed between live and new words stays intact.
        current = value("سلام خوبی\n", 10)
        session.onManualEditorChange(current.text, current.selection)
        current = apply(session, current, "خوبی ادامه", endpoint = true)
        assertEquals("سلام خوبی\nادامه", current.text)
        assertEquals(1, Regex("خوبی").findAll(current.text).count())
    }

    @Test
    fun manualEditInsideTentativeTextKeepsTheEditAndAppendsOnlyNewWords() {
        val session = DictationSession("", TextRange(0))
        var current = value("")
        current = apply(session, current, "سلام دنیا")

        // The user edits the still-live last word by hand.
        current = value("سلام دنی")
        session.onManualEditorChange(current.text, current.selection)

        current = apply(session, current, "سلام دنیا خوبی")
        assertEquals("سلام دنی خوبی", current.text)
        assertFalse(current.text.contains("دنیا"))
        assertEquals(1, Regex("سلام").findAll(current.text).count())
    }

    @Test
    fun manualEditBeforeTentativeTextDoesNotBreakOrDuplicateIt() {
        val session = DictationSession("", TextRange(0))
        var current = value("")
        current = apply(session, current, "سلام دنیا")

        current = value("مقدمه: سلام دنیا")
        session.onManualEditorChange(current.text, current.selection)

        current = apply(session, current, "سلام دنیا خوبی")
        assertEquals("مقدمه: سلام دنیا خوبی", current.text)
        assertEquals(1, Regex("سلام").findAll(current.text).count())
    }

    @Test
    fun movingCaretAwayFreezesTentativeTextAndNextWordsInsertAtCaret() {
        val session = DictationSession("", TextRange(0))
        var current = value("")
        current = apply(session, current, "سلام دنیا")
        assertEquals("سلام دنیا", current.text)

        // Caret moves to just after "سلام".
        session.onManualEditorChange(current.text, TextRange(4))
        current = TextFieldValue(current.text, TextRange(4))

        current = apply(session, current, "سلام دنیا")
        assertEquals("سلام دنیا", current.text)

        current = apply(session, current, "سلام دنیا خوب")
        assertEquals("سلام خوب دنیا", current.text)
        assertEquals(1, Regex("سلام").findAll(current.text).count())
    }

    @Test
    fun autoLanguageAppliesPersianCorrectionWhileTyping() {
        val session = DictationSession("", TextRange(0))
        var current = value("")

        current = apply(session, current, "میشود")
        assertEquals("می‌شود", current.text)
        assertEquals(DetectedLanguage.PERSIAN, session.detectedLanguage)
    }

    @Test
    fun englishAutoAndManualModesKeepEnglishText() {
        val autoSession = DictationSession("", TextRange(0), DictationLanguage.AUTO)
        var current = value("")
        current = apply(autoSession, current, "The derivative of x squared is 2x.")
        assertEquals("The derivative of x squared is 2x.", current.text)
        assertEquals(DetectedLanguage.ENGLISH, autoSession.detectedLanguage)

        // Manual mode controls correction; detectedLanguage still reports the spoken script.
        val englishSession = DictationSession("", TextRange(0), DictationLanguage.ENGLISH)
        var english = value("")
        english = apply(englishSession, english, "میشود")
        assertEquals("میشود", english.text)
        assertEquals(DetectedLanguage.PERSIAN, englishSession.detectedLanguage)

        val persianSession = DictationSession("", TextRange(0), DictationLanguage.PERSIAN)
        var persian = value("")
        persian = apply(persianSession, persian, "hello world")
        assertEquals("hello world", persian.text)
        assertEquals(DetectedLanguage.ENGLISH, persianSession.detectedLanguage)
    }

    @Test
    fun switchingLanguageMidSpeechFreezesOldWordsAndContinuesWithoutRewriting() {
        val session = DictationSession("", TextRange(0))
        var current = value("")
        current = apply(session, current, "سلام")
        assertEquals("سلام", current.text)

        session.setLanguage(DictationLanguage.ENGLISH)
        current = apply(session, current, "سلام hello world")
        assertEquals("سلام hello world", current.text)
        assertEquals(1, Regex("سلام").findAll(current.text).count())
        assertEquals(DetectedLanguage.ENGLISH, session.detectedLanguage)

        session.setLanguage(DictationLanguage.PERSIAN)
        current = apply(session, current, "سلام hello world میشه")
        assertEquals("سلام hello world می‌شه", current.text)
        assertEquals(1, Regex("hello").findAll(current.text).count())
    }

    @Test
    fun spellCorrectionNeverRewritesFrozenOrExistingText() {
        val session = DictationSession("میشود ", TextRange(7))
        var current = value("میشود ", 7)

        current = apply(session, current, "میشود", endpoint = true)
        assertEquals("میشود می‌شود", current.text)
        assertTrue(current.text.startsWith("میشود "))
    }

    @Test
    fun repeatedEndpointWithoutNewWordsIsIgnored() {
        val session = DictationSession("", TextRange(0))
        var current = value("")
        current = apply(session, current, "سلام", endpoint = true)
        current = apply(session, current, "سلام", endpoint = true)
        assertEquals("سلام", current.text)
        assertEquals(1, Regex("سلام").findAll(current.text).count())

        // A new utterance with the same word is accepted and inserted once more.
        current = apply(session, current, "سلام", endpoint = false)
        assertEquals("سلام سلام", current.text)
        current = apply(session, current, "سلام", endpoint = true)
        assertEquals("سلام سلام", current.text)
    }

    @Test
    fun finishStopsFurtherUpdates() {
        val session = DictationSession("", TextRange(0))
        var current = value("")
        current = apply(session, current, "سلام")
        session.finish()
        assertTrue(session.isFinished)
        assertNull(session.onSpeechUpdate(SpeechUpdate("سلام دنیا"), current))
        assertEquals("سلام", current.text)
        assertNull(session.detectedLanguage)
    }

    @Test
    fun speechWhitespaceIsNormalizedBeforeInsertion() {
        val session = DictationSession("", TextRange(0))
        var current = value("")
        current = apply(session, current, "  سلام   دنیا\u2581خوب  ")
        assertEquals("سلام دنیا خوب", current.text)
        assertNotNull(session.lastRawText)
        assertEquals("سلام دنیا خوب", session.lastRawText)
    }
}
