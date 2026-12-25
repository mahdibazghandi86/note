package ir.vandad.note.ui.editor

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MarkdownBlocksTest {

    private val d = "$"

    @Test
    fun inlineFormulaStaysInsideItsParagraph() {
        val text = "فرمول ${d}x^2${d} در یک پاراگراف است\nو خط دوم هم ادامه دارد."
        val blocks = splitMarkdownBlocks(text)
        assertEquals(1, blocks.size)
        assertEquals(MarkdownBlockKind.PARAGRAPH, blocks.single().kind)
        assertEquals(text, blocks.single().raw)
    }

    @Test
    fun singleLineBlockFormulaIsItsOwnBlock() {
        val text = "قبل\n\n${d}${d}x^2 + y^2${d}${d}\n\nبعد"
        val blocks = splitMarkdownBlocks(text)
        assertEquals(listOf(MarkdownBlockKind.PARAGRAPH, MarkdownBlockKind.MATH, MarkdownBlockKind.PARAGRAPH), blocks.map { it.kind })
        assertEquals("${d}${d}x^2 + y^2${d}${d}", blocks[1].raw)
    }

    @Test
    fun multiLineBlockFormulaKeepsEveryLine() {
        val formula = "${d}${d}\n\\frac{a}{b} = c\n${d}${d}"
        val text = "متن\n\n$formula\n\nپایان"
        val blocks = splitMarkdownBlocks(text)
        assertEquals(3, blocks.size)
        assertEquals(MarkdownBlockKind.MATH, blocks[1].kind)
        assertEquals(formula, blocks[1].raw)
    }

    @Test
    fun tableIsRecognizedWithHeaderDelimiterAndRows() {
        val table = "| نام | مقدار |\n| --- | :---: |\n| سرعت | ۱۰ |\n| زمان | ۲ |"
        val text = "متن\n\n$table\n\nپایان"
        val blocks = splitMarkdownBlocks(text)
        assertEquals(3, blocks.size)
        assertEquals(MarkdownBlockKind.TABLE, blocks[1].kind)
        assertEquals(table, blocks[1].raw)
    }

    @Test
    fun tableDirectlyAfterParagraphIsStillSeparate() {
        val table = "| a | b |\n| --- | --- |\n| 1 | 2 |"
        val text = "متن بدون خط خالی\n$table"
        val blocks = splitMarkdownBlocks(text)
        assertEquals(listOf(MarkdownBlockKind.PARAGRAPH, MarkdownBlockKind.TABLE), blocks.map { it.kind })
        assertEquals("متن بدون خط خالی", blocks[0].raw)
        assertEquals(table, blocks[1].raw)
    }

    @Test
    fun tableStopsAtTheFirstLineWithoutPipe() {
        val text = "| a | b |\n| --- | --- |\n| 1 | 2 |\nبعد از جدول"
        val blocks = splitMarkdownBlocks(text)
        assertEquals(listOf(MarkdownBlockKind.TABLE, MarkdownBlockKind.PARAGRAPH), blocks.map { it.kind })
        assertEquals("| a | b |\n| --- | --- |\n| 1 | 2 |", blocks[0].raw)
        assertEquals("بعد از جدول", blocks[1].raw)
    }

    @Test
    fun escapedPipeAndPersianCellsStayInTheTable() {
        val table = "| عبارت | معنی |\n| --- | --- |\n| a \\| b | یا |"
        val blocks = splitMarkdownBlocks(table)
        assertEquals(1, blocks.size)
        assertEquals(MarkdownBlockKind.TABLE, blocks.single().kind)
        assertEquals(table, blocks.single().raw)
    }

    @Test
    fun codeFenceHidesFormulasAndTables() {
        val text = "```latex\n${d}${d}x^2${d}${d}\n| a | b |\n| --- | --- |\n```"
        val blocks = splitMarkdownBlocks(text)
        assertEquals(1, blocks.size)
        assertEquals(MarkdownBlockKind.CODE, blocks.single().kind)
        assertEquals(text, blocks.single().raw)
    }

    @Test
    fun headingListTaskQuoteAndRuleHaveTheirOwnKinds() {
        val text = """
            ## تیتر
            - مورد اول
            - [x] کار انجام‌شده
            > نکته مهم
            ---
        """.trimIndent()
        val blocks = splitMarkdownBlocks(text)
        assertEquals(
            listOf(MarkdownBlockKind.HEADING, MarkdownBlockKind.LIST, MarkdownBlockKind.QUOTE, MarkdownBlockKind.RULE),
            blocks.map { it.kind },
        )
        assertEquals("## تیتر", blocks[0].raw)
        assertTrue(blocks[1].raw.contains("- [x] کار انجام‌شده"))
    }

    @Test
    fun unclosedBlockFormulaDoesNotSwallowTheNextParagraph() {
        val text = "${d}${d}\nx = 1\n\nمتن بعدی"
        val blocks = splitMarkdownBlocks(text)
        assertEquals(listOf(MarkdownBlockKind.MATH, MarkdownBlockKind.PARAGRAPH), blocks.map { it.kind })
        assertEquals("${d}${d}\nx = 1", blocks[0].raw)
        assertEquals("متن بعدی", blocks[1].raw)
    }

    @Test
    fun blocksCoverEveryNonBlankLineWithoutEditingTheSource() {
        val text = """
            # عنوان

            متن با ${d}a+b${d} درون‌خطی

            ${d}${d}
            a^2 + b^2 = c^2
            ${d}${d}

            | ستون ۱ | ستون ۲ |
            | --- | --- |
            | یک | دو |

            - فهرست
            - [ ] کار

            > [!NOTE]
            > کال‌اوت

            ```kotlin
            val x = 1
            ```

            ---
        """.trimIndent()
        val blocks = splitMarkdownBlocks(text)
        assertTrue(blocks.size >= 8)
        var cursor = 0
        for (block in blocks) {
            assertTrue("Blocks must be ordered", block.start >= cursor)
            assertTrue("Only blank text may sit between blocks", text.substring(cursor, block.start).isBlank())
            assertEquals("Block offsets must match its raw source", block.raw, text.substring(block.start, block.end))
            cursor = block.end
        }
        assertTrue("Only blank text may follow the last block", text.substring(cursor).isBlank())

        val table = blocks.first { it.kind == MarkdownBlockKind.TABLE }
        val replacement = "| الف | ب |\n| --- | --- |\n| ۱ | ۲ |"
        val updated = replaceMarkdownBlock(text, table, replacement)
        assertEquals(text.substring(0, table.start) + replacement + text.substring(table.end), updated.text)
        assertEquals(table.start + replacement.length, updated.selection.start)
    }

    @Test
    fun blockIndexForOffsetFindsContainingBlockAndNearestInGap() {
        val text = "اول\n\nدوم"
        val blocks = splitMarkdownBlocks(text)
        assertEquals(2, blocks.size)
        assertEquals(0, blockIndexForOffset(blocks, 0, text.length))
        assertEquals(0, blockIndexForOffset(blocks, blocks[0].end, text.length))
        assertEquals(0, blockIndexForOffset(blocks, blocks[0].end + 1, text.length))
        assertEquals(1, blockIndexForOffset(blocks, blocks[1].start, text.length))
        assertEquals(1, blockIndexForOffset(blocks, text.length, text.length))
        assertEquals(-1, blockIndexForOffset(emptyList(), 0, 0))
    }

    @Test
    fun emptyDocumentHasNoBlocks() {
        assertTrue(splitMarkdownBlocks("").isEmpty())
        assertTrue(splitMarkdownBlocks("  \n\n  ").isEmpty())
    }
}
