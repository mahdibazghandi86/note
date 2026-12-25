package ir.vandad.note.ui.editor

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import org.junit.Assert.assertEquals
import org.junit.Test

class MarkdownEditingTest {

    private fun value(text: String, start: Int = text.length, end: Int = start) =
        TextFieldValue(text, TextRange(start, end))

    @Test
    fun boldWrapsTheSelection() {
        val result = applyMarkup(value("سلام دنیا", start = 5, end = 9), MarkupAction.BOLD)
        assertEquals("سلام **دنیا**", result.text)
        assertEquals("دنیا", result.text.substring(result.selection.min, result.selection.max))
    }

    @Test
    fun boldWithoutSelectionInsertsPlaceholderAndSelectsIt() {
        val result = applyMarkup(value("سلام ", start = 5), MarkupAction.BOLD)
        assertEquals("سلام **متن پررنگ**", result.text)
        assertEquals("متن پررنگ", result.text.substring(result.selection.min, result.selection.max))
    }

    @Test
    fun italicAndCodeWrapSelection() {
        assertEquals("یک *دو* سه", applyMarkup(value("یک دو سه", 3, 5), MarkupAction.ITALIC).text)
        assertEquals("کد `x = 1` است", applyMarkup(value("کد x = 1 است", 3, 8), MarkupAction.CODE).text)
    }

    @Test
    fun formulaWrapsSelectionWithDollarSigns() {
        val result = applyMarkup(value("فرمول x^2 است", 6, 9), MarkupAction.FORMULA)
        assertEquals("فرمول \$x^2\$ است", result.text)
        assertEquals("x^2", result.text.substring(result.selection.min, result.selection.max))
    }

    @Test
    fun formulaWithoutSelectionSelectsPlaceholder() {
        val result = applyMarkup(value("", 0), MarkupAction.FORMULA)
        assertEquals("\$x^2\$", result.text)
        assertEquals("x^2", result.text.substring(result.selection.min, result.selection.max))
    }

    @Test
    fun headingPrefixesCurrentLineAndIsIdempotent() {
        val first = applyMarkup(value("متن", start = 0), MarkupAction.HEADING)
        assertEquals("## متن", first.text)
        assertEquals(TextRange(3, 3), first.selection)

        val second = applyMarkup(first, MarkupAction.HEADING)
        assertEquals("## متن", second.text)
    }

    @Test
    fun headingPrefixesOnlyTheCurrentLine() {
        val result = applyMarkup(value("خط اول\nخط دوم", start = 8), MarkupAction.HEADING)
        assertEquals("خط اول\n## خط دوم", result.text)
        assertEquals(TextRange(11, 11), result.selection)
    }

    @Test
    fun listPrefixesEverySelectedLine() {
        val result = applyMarkup(value("یک\nدو", start = 0, end = 5), MarkupAction.LIST)
        assertEquals("- یک\n- دو", result.text)
        assertEquals(TextRange(2, 9), result.selection)
    }

    @Test
    fun checkboxAndQuoteAddTheirPrefix() {
        assertEquals("- [ ] تمرین", applyMarkup(value("تمرین"), MarkupAction.CHECKBOX).text)
        assertEquals("> نکته مهم", applyMarkup(value("نکته مهم"), MarkupAction.QUOTE).text)
    }

    @Test
    fun listKeepsLinesThatAlreadyHaveThePrefix() {
        val result = applyMarkup(value("- یک\nدو", start = 0, end = 8), MarkupAction.LIST)
        assertEquals("- یک\n- دو", result.text)
    }

    @Test
    fun tableIsInsertedOnNewLinesAndFirstCellIsSelected() {
        val result = applyMarkup(value("متن", start = 3), MarkupAction.TABLE)
        assertEquals(
            "متن\n| ستون ۱ | ستون ۲ |\n| --- | --- |\n|  |  |",
            result.text,
        )
        assertEquals("ستون ۱", result.text.substring(result.selection.min, result.selection.max))
        assertEquals('|', result.text[result.selection.min - 2])
    }

    @Test
    fun tableInEmptyNoteHasNoLeadingNewLine() {
        val result = applyMarkup(value("", 0), MarkupAction.TABLE)
        assertEquals("| ستون ۱ | ستون ۲ |\n| --- | --- |\n|  |  |", result.text)
        assertEquals("ستون ۱", result.text.substring(result.selection.min, result.selection.max))
    }

    @Test
    fun tableInsideTextKeepsSurroundingText() {
        val result = applyMarkup(value("قبل بعد", start = 7, end = 7), MarkupAction.TABLE)
        assertEquals(
            "قبل بعد\n| ستون ۱ | ستون ۲ |\n| --- | --- |\n|  |  |",
            result.text,
        )
    }
}
