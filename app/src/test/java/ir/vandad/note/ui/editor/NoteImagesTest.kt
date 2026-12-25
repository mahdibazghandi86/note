package ir.vandad.note.ui.editor

import androidx.compose.ui.text.TextRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteImagesTest {

    @Test
    fun parsesOnlySingleLocalAssetImageLines() {
        val parsed = parseNoteImageBlock("![عکس](assets/img-123.jpg)")
        assertEquals(NoteImageBlock("عکس", "assets/img-123.jpg"), parsed)
        assertEquals(NoteImageBlock("", "assets/x.png"), parseNoteImageBlock("  ![](assets/x.png)  "))

        assertNull(parseNoteImageBlock("متن ![عکس](assets/img-1.jpg)"))
        assertNull(parseNoteImageBlock("![عکس](https://example.com/a.jpg)"))
        assertNull(parseNoteImageBlock("![عکس](assets/../course.json)"))
        assertNull(parseNoteImageBlock("![عکس](assets/sub/img.jpg)"))
        assertNull(parseNoteImageBlock("![عکس](assets/img-1.gif)"))
        assertNull(parseNoteImageBlock("![a](assets/a.jpg)\n![b](assets/b.jpg)"))
    }

    @Test
    fun localAssetPathRulesRejectTraversalAndOtherFolders() {
        assertTrue(isLocalAssetImagePath("assets/img-1.jpg"))
        assertTrue(isLocalAssetImagePath("assets/IMG_1.PNG"))
        assertTrue(isLocalAssetImagePath("assets/img-1.webp"))
        assertTrue(isLocalAssetImagePath("assets/img-1.jpeg"))
        assertTrue(!isLocalAssetImagePath("../assets/img-1.jpg"))
        assertTrue(!isLocalAssetImagePath("assets/../img-1.jpg"))
        assertTrue(!isLocalAssetImagePath("assets/.hidden.jpg"))
        assertTrue(!isLocalAssetImagePath("assets/img-1.jpg/"))
        assertTrue(!isLocalAssetImagePath("other/img-1.jpg"))
    }

    @Test
    fun insertReplacesSelectionAndReturnsCaretAfterTheImageLine() {
        val text = "جملهٔ اول. جملهٔ دوم."
        val start = text.indexOf("جملهٔ دوم")
        val result = insertImageMarkdown(text, TextRange(start, start + "جملهٔ دوم.".length), "assets/img-1.jpg", "عکس")

        assertEquals("جملهٔ اول. \n\n![عکس](assets/img-1.jpg)", result.text)
        assertEquals(result.text.length, result.selection.min)
        assertEquals(result.selection.min, result.selection.max)
    }

    @Test
    fun insertAddsBlankLinesAroundTheImageAndKeepsBothSentences() {
        val text = "جملهٔ اول. جملهٔ دوم."
        val caret = text.indexOf("جملهٔ دوم")
        val result = insertImageMarkdown(text, TextRange(caret), "assets/img-1.jpg", "عکس")

        assertEquals("جملهٔ اول. \n\n![عکس](assets/img-1.jpg)\n\nجملهٔ دوم.", result.text)
        assertEquals("جملهٔ اول. ", result.text.substringBefore("\n\n"))
        assertTrue(result.text.endsWith("\n\nجملهٔ دوم."))
        val imageIndex = result.text.indexOf("![عکس](assets/img-1.jpg)")
        assertTrue(imageIndex > 0)
        assertTrue(result.selection.min in imageIndex..(imageIndex + "![عکس](assets/img-1.jpg)".length))
        val blocks = splitMarkdownBlocks(result.text)
        assertEquals(3, blocks.size)
        assertEquals("assets/img-1.jpg", parseNoteImageBlock(blocks[1].raw)?.path)
    }

    @Test
    fun insertIntoEmptyNoteHasNoExtraBlankLines() {
        val result = insertImageMarkdown("", TextRange(0), "assets/img-1.jpg", "عکس")
        assertEquals("![عکس](assets/img-1.jpg)", result.text)
        val block = parseNoteImageBlock(result.text)
        assertEquals("assets/img-1.jpg", block?.path)
        assertEquals(result.text.length, result.selection.min)
    }

    @Test
    fun insertBetweenParagraphsDoesNotAddExtraNewlines() {
        val text = "پاراگراف اول.\n\nپاراگراف دوم."
        val caret = text.indexOf("پاراگراف دوم")
        val result = insertImageMarkdown(text, TextRange(caret), "assets/img-1.jpg", "عکس")
        assertEquals("پاراگراف اول.\n\n![عکس](assets/img-1.jpg)\n\nپاراگراف دوم.", result.text)
    }

    @Test
    fun insertAfterExistingNewlineAddsOnlyTheMissingBlankLine() {
        val text = "خط اول\nخط دوم"
        val result = insertImageMarkdown(text, TextRange(text.length), "assets/img-1.jpg", "عکس")
        assertEquals("خط اول\nخط دوم\n\n![عکس](assets/img-1.jpg)", result.text)
    }

    @Test
    fun altBracketsAreRemovedFromTheGeneratedMarkdown() {
        val result = insertImageMarkdown("", TextRange(0), "assets/img-1.jpg", "عکس [اصلی]")
        assertEquals("![عکس اصلی](assets/img-1.jpg)", result.text)
    }
}
