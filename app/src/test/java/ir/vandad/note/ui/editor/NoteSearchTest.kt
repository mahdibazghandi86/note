package ir.vandad.note.ui.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteSearchTest {

    @Test
    fun findsEveryNonOverlappingMatch() {
        val text = "سلام دنیا، سلام دوباره"
        val matches = findNoteMatches(text, "سلام")
        assertEquals(2, matches.size)
        assertEquals("سلام", text.substring(matches[0].start, matches[0].end))
        assertEquals("سلام", text.substring(matches[1].start, matches[1].end))
    }

    @Test
    fun matchingIgnoresCaseForEnglishText() {
        val text = "Derivative: derivative of X and x"
        assertEquals(2, findNoteMatches(text, "derivative").size)
        assertEquals(2, findNoteMatches(text, "X").size)
    }

    @Test
    fun matchesCanOverlapInStepsButNeverShareCharacters() {
        val matches = findNoteMatches("aaaa", "aa")
        assertEquals(listOf(NoteTextMatch(0, 2), NoteTextMatch(2, 4)), matches)
    }

    @Test
    fun blankQueryHasNoMatches() {
        assertTrue(findNoteMatches("متن", "").isEmpty())
        assertTrue(findNoteMatches("متن", "   ").isEmpty())
        assertTrue(findNoteMatches("", "متن").isEmpty())
    }
}
