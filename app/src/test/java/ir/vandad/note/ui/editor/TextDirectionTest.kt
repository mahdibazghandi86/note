package ir.vandad.note.ui.editor

import androidx.compose.ui.text.style.TextDirection
import org.junit.Assert.assertEquals
import org.junit.Test

class TextDirectionTest {

    @Test
    fun persianLineIsRtl() {
        assertEquals(LineDirection.RTL, detectLineDirection("سلام دنیا"))
        assertEquals(TextDirection.Rtl, lineTextDirection("سلام"))
    }

    @Test
    fun englishLineIsLtr() {
        assertEquals(LineDirection.LTR, detectLineDirection("Hello world"))
        assertEquals(TextDirection.Ltr, lineTextDirection("Hello"))
    }

    @Test
    fun firstStrongLetterWins() {
        assertEquals(LineDirection.RTL, detectLineDirection("سلام hello"))
        assertEquals(LineDirection.LTR, detectLineDirection("Hello سلام"))
    }

    @Test
    fun digitsAndPunctuationUseFallback() {
        assertEquals(LineDirection.RTL, detectLineDirection("۱۲۳ - ۴۵"))
        assertEquals(LineDirection.LTR, detectLineDirection("123", fallback = LineDirection.LTR))
    }

    @Test
    fun codeLineIsLtr() {
        assertEquals(TextDirection.Ltr, lineTextDirection("fun main() = println(1)"))
    }
}
