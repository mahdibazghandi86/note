package ir.vandad.note.data.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PersianTextTest {

    @Test
    fun normalizesArabicLettersDiacriticsHalfSpaceAndDigits() {
        val input = "\u0643\u0650\u062A\u0627\u0628\u200C\u0647\u0627  \u06F1\u06F2 \u0663"
        assertEquals("\u06A9\u062A\u0627\u0628 \u0647\u0627 12 3", normalizePersian(input))
    }

    @Test
    fun halfSpaceAndSpaceProduceTheSameTokens() {
        val arabicYehHalfSpace = "\u0645\u064A\u200C\u0634\u0648\u062F"
        val persianYehSpace = "\u0645\u06CC \u0634\u0648\u062F"
        val persianYehHalfSpace = "\u0645\u06CC\u200C\u0634\u0648\u062F"
        val expected = listOf("\u0645\u06CC", "\u0634\u0648\u062F")
        assertEquals(expected, searchTokens(arabicYehHalfSpace))
        assertEquals(expected, searchTokens(persianYehSpace))
        assertEquals(expected, searchTokens(persianYehHalfSpace))
    }

    @Test
    fun englishQueryIsLowerCasedAndSplitIntoWords() {
        assertEquals(listOf("derivative", "rules"), searchTokens("Derivative, RULES!"))
        assertEquals(emptyList<String>(), searchTokens("   ...  "))
    }

    @Test
    fun highlightCoversHalfSpacePhraseInOriginalText() {
        val text = "در این جزوه می‌شود مشتق گرفت"
        val ranges = highlightRanges(text, searchTokens("مي‌شود"))
        assertTrue(ranges.size >= 2)
        val highlighted = ranges.joinToString("|") { text.substring(it.start, it.end) }
        assertEquals("می|شود", highlighted)
        assertFalse(ranges.any { text[it.start] == '\u200C' })
    }

    @Test
    fun highlightIsCaseInsensitiveForEnglish() {
        val text = "The Derivative of x is simple"
        val ranges = highlightRanges(text, searchTokens("derivative"))
        assertEquals(1, ranges.size)
        assertEquals("Derivative", text.substring(ranges[0].start, ranges[0].end))
    }

    @Test
    fun snippetCentersOnTheFirstMatchAndKeepsOffsetsUsable() {
        val text = "مقدمه " + "متن طولانی برای پر کردن فاصله ".repeat(8) + "مشتق تابع در اینجا آمده است " + "ادامه ".repeat(20)
        val tokens = searchTokens("مشتق")
        val snippet = makeSearchSnippet(text, tokens)
        assertTrue(snippet.contains("مشتق"))
        assertTrue(snippet.startsWith("…"))
        assertTrue(snippet.endsWith("…"))
        val ranges = highlightRanges(snippet, tokens)
        assertTrue(ranges.any { snippet.substring(it.start, it.end) == "مشتق" })
    }

    @Test
    fun blankBodyGivesEmptySnippet() {
        assertEquals("", makeSearchSnippet("   \n  ", searchTokens("مطلب")))
    }
}
