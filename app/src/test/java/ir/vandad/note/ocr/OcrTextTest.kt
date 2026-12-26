package ir.vandad.note.ocr

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OcrTextTest {

    @Test
    fun ctcGreedyDecodeCollapsesRepeatsAndUsesBlanksAndTrailingSpace() {
        val dict = listOf("A", "B", "C")
        val classes = dict.size + 2 // blank + dict + space
        val timesteps = 6
        val probs = FloatArray(timesteps * classes) { 0.01f }
        fun set(t: Int, c: Int, value: Float) {
            probs[t * classes + c] = value
        }
        set(0, 0, 0.9f) // blank
        set(1, 1, 0.8f) // A
        set(2, 1, 0.7f) // repeated A without blank: collapses
        set(3, 0, 0.9f) // blank separates the next A
        set(4, 1, 0.8f) // A again
        set(5, dict.size + 1, 0.9f) // space char

        val decoded = ctcGreedyDecode(probs, timesteps, classes, dict)
        assertEquals("AA", decoded.text)
        // Emitted symbols: A (0.8), A (0.8), trailing space (0.9) before trimming.
        assertEquals((0.8f + 0.8f + 0.9f) / 3f, decoded.confidence, 0.0001f)
    }

    @Test
    fun ctcGreedyDecodeHandlesEmptyAndInvalidBuffers() {
        assertEquals(DecodedCtc("", 0f), ctcGreedyDecode(FloatArray(0), 0, 5, listOf("A")))
        assertEquals(DecodedCtc("", 0f), ctcGreedyDecode(FloatArray(3), 2, 5, listOf("A")))
        val blankOnly = FloatArray(4 * 5) { 0.01f }
        for (t in 0 until 4) blankOnly[t * 5] = 0.9f
        assertEquals(DecodedCtc("", 0f), ctcGreedyDecode(blankOnly, 4, 5, listOf("A", "B", "C")))
    }

    @Test
    fun arabicVisualOrderIsReversedButDigitsAndLatinIslandsStayIntact() {
        assertEquals("سلام 123 است", reverseArabicVisualOrder("تسا 123 مالس"))
        assertEquals("سلام 1405/10/04 Hello است", reverseArabicVisualOrder("تسا Hello 1405/10/04 مالس"))
        assertEquals("سال ۱۴۰۵ خوب است", reverseArabicVisualOrder("تسا بوخ ۱۴۰۵ لاس"))
        assertEquals("", reverseArabicVisualOrder(""))
        assertEquals("Hello 123", reverseArabicVisualOrder("Hello 123"))
    }

    @Test
    fun scriptDetectionAndReadingDirection() {
        assertEquals(OcrScript.PERSIAN, detectOcrScript("سلام دنیا"))
        assertEquals(OcrScript.ENGLISH, detectOcrScript("Hello world"))
        assertEquals(OcrScript.MIXED, detectOcrScript("سلام Hello دنیا"))
        assertEquals(OcrScript.UNKNOWN, detectOcrScript("12345 - !"))
        assertTrue(containsArabicLetter("جزوهٔ ریاضی"))
        assertFalse(containsArabicLetter("Math 101"))
        assertTrue(isRtlText("سلام Hello", OcrLanguage.AUTO))
        assertFalse(isRtlText("Hello 123", OcrLanguage.AUTO))
        assertTrue(isRtlText("Hello", OcrLanguage.PERSIAN))
        assertFalse(isRtlText("سلام", OcrLanguage.ENGLISH))
    }

    @Test
    fun recognitionWidthFitsNaturalLineWidthAndIsRoundedTo32() {
        assertEquals(320, recognitionInputWidth(1))
        assertEquals(320, recognitionInputWidth(200))
        val long = recognitionInputWidth(905)
        assertEquals(992, long)
        assertEquals(0, long % 32)
        assertTrue(long >= 905 * 1.06 + 32)
        assertEquals(3200, recognitionInputWidth(4000))
        assertEquals(480, naturalRecognitionWidth(1000, 100))
        assertEquals(48, naturalRecognitionWidth(100, 100))
        assertEquals(1, naturalRecognitionWidth(0, 100))
    }

    @Test
    fun ocrTextAfterImageBlockStartsOnANewParagraphAndKeepsImageLine() {
        val imageLine = "![عکس](assets/img-1.jpg)"
        val atEnd = TextFieldValue(imageLine, TextRange(imageLine.length))
        val result = insertOcrTextIntoNote(atEnd, "  متن استخراج‌شده  ")
        assertEquals("$imageLine\n\nمتن استخراج‌شده", result.text)
        assertEquals(result.text.length, result.selection.max)

        val withNext = "$imageLine\n\nجملهٔ بعدی"
        val middle = insertOcrTextIntoNote(TextFieldValue(withNext, TextRange(imageLine.length)), "متن")
        assertEquals("$imageLine\n\nمتن\n\nجملهٔ بعدی", middle.text)

        val plain = TextFieldValue("متن اول", TextRange(8))
        assertEquals("متن اول جدید", insertOcrTextIntoNote(plain, "جدید").text)
        assertEquals(plain, insertOcrTextIntoNote(plain, "   "))
    }

    @Test
    fun ocrTextAfterAPhotoParagraphWithTextBeforeReplacesSelectionNormally() {
        val note = "متن اول"
        val current = TextFieldValue(note, TextRange(0, 4))
        val result = insertOcrTextIntoNote(current, "جدید")
        assertEquals("جدید اول", result.text)
    }
}
