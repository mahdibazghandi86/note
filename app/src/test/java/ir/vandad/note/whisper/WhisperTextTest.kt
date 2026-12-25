package ir.vandad.note.whisper

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
import org.junit.Test

class WhisperTextTest {

    @Test
    fun insertsAtCaretInTheMiddleWithNeededSpacesOnly() {
        val current = TextFieldValue("متن اول متن دوم", TextRange(8))
        val result = insertWhisperText(current, "افزوده")
        assertEquals("متن اول افزوده متن دوم", result.text)
        assertEquals(TextRange(15), result.selection)
    }

    @Test
    fun insertsAtTheStartAndEndOfTheNote() {
        val atStart = insertWhisperText(TextFieldValue("پایان", TextRange(0)), "شروع")
        assertEquals("شروع پایان", atStart.text)
        assertEquals(TextRange(5), atStart.selection)

        val atEnd = insertWhisperText(TextFieldValue("شروع", TextRange(4)), "پایان")
        assertEquals("شروع پایان", atEnd.text)
        assertEquals(TextRange(10), atEnd.selection)
    }

    @Test
    fun replacesSelectedTextAndPlacesCaretAfterInsertedText() {
        val current = TextFieldValue("متن قدیمی اینجا", TextRange(4, 10))
        val result = insertWhisperText(current, "جدید")
        assertEquals("متن جدید اینجا", result.text)
        assertEquals(TextRange(9), result.selection)
    }

    @Test
    fun doesNotAddExtraSpaceNextToWhitespaceOrPunctuation() {
        val afterNewline = insertWhisperText(TextFieldValue("خط اول\n", TextRange(8)), "خط دوم")
        assertEquals("خط اول\nخط دوم", afterNewline.text)

        val period = insertWhisperText(TextFieldValue("جمله", TextRange(0)), ". ادامه")
        assertEquals(". ادامه جمله", period.text)

        val beforePunctuation = insertWhisperText(TextFieldValue("سلام!", TextRange(4)), "دنیا")
        assertEquals("سلام دنیا!", beforePunctuation.text)

        val attachingPunctuation = insertWhisperText(TextFieldValue("سلام!", TextRange(4)), ". ادامه")
        assertEquals("سلام. ادامه!", attachingPunctuation.text)
    }

    @Test
    fun emptyTranscriptLeavesNoteUnchanged() {
        val current = TextFieldValue("متن", TextRange(2))
        assertEquals(current, insertWhisperText(current, "   \n  "))
    }

    @Test
    fun joinsChunkTranscriptsIntoOneCleanParagraph() {
        assertEquals("", joinWhisperTranscripts(listOf(" ", "\n")))
        assertEquals(
            "سلام دنیا. این یک تست است.",
            joinWhisperTranscripts(listOf("  سلام   دنیا. ", "این یک\nتست است.  ")),
        )
    }
}
