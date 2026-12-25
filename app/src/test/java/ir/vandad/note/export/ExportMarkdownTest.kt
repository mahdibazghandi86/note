package ir.vandad.note.export

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ExportMarkdownTest {

    @Test
    fun parsesInlineStylesFormulaCodeAndLinks() {
        val inlines = parseExportInlines("سلام **پررنگ** و *مورب* و `کد` و ~~حذف~~ و \$x^2\$ و [پیوند](https://example.com)")
        assertTrue(inlines.any { it is ExportInline.Text && it.text == "پررنگ" && it.bold })
        assertTrue(inlines.any { it is ExportInline.Text && it.text == "مورب" && it.italic })
        assertTrue(inlines.any { it is ExportInline.Text && it.text == "کد" && it.code })
        assertTrue(inlines.any { it is ExportInline.Text && it.text == "حذف" && it.strike })
        assertTrue(inlines.any { it is ExportInline.Text && it.text == "پیوند" && it.link })
        assertTrue(inlines.any { it is ExportInline.Math && it.latex == "x^2" })
        val plain = inlines.plainText()
        assertFalse(plain.contains("**"))
        assertFalse(plain.contains("`"))
        assertFalse(plain.contains("\$x^2\$"))
        assertFalse(plain.contains("https://example.com"))
    }

    @Test
    fun nestedBoldItalicAndEscapedMarkers() {
        val inlines = parseExportInlines("***هر دو*** و \\*ستاره\\* و **پررنگ با *مورب* داخل**")
        assertTrue(inlines.any { it is ExportInline.Text && it.text == "هر دو" && it.bold && it.italic })
        assertTrue(inlines.any { it is ExportInline.Text && it.text.contains("*ستاره*") })
        assertTrue(inlines.any { it is ExportInline.Text && it.text.contains("پررنگ با") && it.bold })
        assertTrue(inlines.any { it is ExportInline.Text && it.text == "مورب" && it.bold && it.italic })
    }

    @Test
    fun parsesHeadingsParagraphQuoteCodeMathRule() {
        val blocks = parseExportBlocks(
            """
            # تیتر یک

            متن ساده
            خط دوم

            > نقل‌قول اول
            > ادامهٔ نقل‌قول

            ```kotlin
            val x = 1
            ```

            $$
            a^2 + b^2 = c^2
            $$

            ---
            """.trimIndent(),
        )
        assertEquals(ExportBlock.Heading::class, blocks[0]::class)
        assertEquals(1, (blocks[0] as ExportBlock.Heading).level)
        val paragraph = blocks[1] as ExportBlock.Paragraph
        assertEquals("متن ساده خط دوم", paragraph.inlines.plainText())
        val quote = blocks[2] as ExportBlock.Quote
        assertEquals(1, quote.paragraphs.size)
        assertEquals("نقل‌قول اول ادامهٔ نقل‌قول", quote.paragraphs.first().plainText())
        val code = blocks[3] as ExportBlock.Code
        assertEquals("kotlin", code.language)
        assertEquals("val x = 1", code.code)
        val math = blocks[4] as ExportBlock.Math
        assertEquals("a^2 + b^2 = c^2", math.latex)
        assertTrue(blocks[5] is ExportBlock.Rule)
    }

    @Test
    fun parsesListsChecklistAndTable() {
        val blocks = parseExportBlocks(
            """
            - یکی
            - [x] انجام شد
            - [ ] مانده
            1. اول
            2. دوم

            | ستون ۱ | ستون ۲ |
            | --- | --- |
            | الف | ب |
            | ج | د |
            """.trimIndent(),
        )
        val list = blocks.filterIsInstance<ExportBlock.ListBlock>().first()
        assertEquals(5, list.items.size)
        assertEquals(ListMarkerKind.BULLET, list.items[0].marker)
        assertEquals("یکی", list.items[0].inlines.plainText())
        assertEquals(ListMarkerKind.CHECKED, list.items[1].marker)
        assertEquals(ListMarkerKind.UNCHECKED, list.items[2].marker)
        assertEquals(ListMarkerKind.NUMBER, list.items[3].marker)
        assertEquals(1, list.items[3].number)
        assertEquals(2, list.items[4].number)

        val table = blocks.filterIsInstance<ExportBlock.Table>().first()
        assertEquals(2, table.header.size)
        assertEquals("ستون ۱", table.header[0].plainText())
        assertEquals("ب", table.rows[0][1].plainText())
        assertEquals("د", table.rows[1][1].plainText())
    }

    @Test
    fun voiceBecomesPlaceholderWordAndImageKeepsLocalPath() {
        val blocks = parseExportBlocks(
            """
            متن اول

            ![[assets/voice-123.m4a|توضیح استاد]]

            ![نمودار](assets/img-1.png)

            متن آخر
            """.trimIndent(),
        )
        assertEquals(4, blocks.size)
        assertTrue(blocks[0] is ExportBlock.Paragraph)
        assertTrue(blocks[1] is ExportBlock.Voice)
        val image = blocks[2] as ExportBlock.Image
        assertEquals("assets/img-1.png", image.path)
        assertEquals("نمودار", image.alt)
        assertTrue(blocks[3] is ExportBlock.Paragraph)
        assertFalse(blocks.joinToString(" ") { it.toString() }.contains("voice-123"))
    }

    @Test
    fun inlineMathInsideTableAndCalloutPrefix() {
        val blocks = parseExportBlocks(
            """
            > [!TIP]
            > نکتهٔ مهم

            | فرمول |
            | --- |
            | ${'$'}x^2${'$'} |
            """.trimIndent(),
        )
        val quote = blocks.filterIsInstance<ExportBlock.Quote>().first()
        assertTrue(quote.paragraphs.first().plainText().startsWith("نکته:"))
        val table = blocks.filterIsInstance<ExportBlock.Table>().first()
        val cell = table.rows.first().first()
        assertTrue(cell.single() is ExportInline.Math)
        assertEquals("x^2", (cell.single() as ExportInline.Math).latex)
    }

    @Test
    fun emptyBodyProducesNoBlocks() {
        assertTrue(parseExportBlocks("   \n\n  ").isEmpty())
        assertNotNull(parseExportBlocks("# تیتر").firstOrNull())
    }
}
