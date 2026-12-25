package ir.vandad.note.ui.editor

import androidx.compose.ui.text.TextRange
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NoteVoicesTest {

    private val path = "assets/voice-1735.m4a"

    @Test
    fun parsesPlainAndLabeledVoiceLines() {
        val plain = parseNoteVoiceBlock("![[$path]]")
        assertNotNull(plain)
        assertEquals(path, plain?.path)
        assertEquals("", plain?.label)

        val labeled = parseNoteVoiceBlock("  ![[$path|توضیح استاد]]  ")
        assertNotNull(labeled)
        assertEquals(path, labeled?.path)
        assertEquals("توضیح استاد", labeled?.label)
    }

    @Test
    fun rejectsUnsafeOrNonVoiceReferences() {
        assertNull(parseNoteVoiceBlock("![عکس](assets/img-1.jpg)"))
        assertNull(parseNoteVoiceBlock("![](assets/voice-1735.m4a)"))
        assertNull(parseNoteVoiceBlock("![[assets/voice-1735.wav]]"))
        assertNull(parseNoteVoiceBlock("![[assets/img-1.jpg]]"))
        assertNull(parseNoteVoiceBlock("![[voice-1735.m4a]]"))
        assertNull(parseNoteVoiceBlock("![[../assets/voice-1735.m4a]]"))
        assertNull(parseNoteVoiceBlock("![[assets/../voice-1735.m4a]]"))
        assertNull(parseNoteVoiceBlock("![[assets/sub/voice-1735.m4a]]"))
        assertNull(parseNoteVoiceBlock("![[assets/.voice-1735.m4a]]"))
        assertNull(parseNoteVoiceBlock("![[https://example.com/voice.m4a]]"))
        assertNull(parseNoteVoiceBlock("![[$path|bad]label]]"))
        assertNull(parseNoteVoiceBlock("![[$path]]\nمتن"))
        assertNull(parseNoteVoiceBlock("متن معمولی"))
        assertTrue(isLocalAssetVoicePath(path))
        assertFalse(isLocalAssetVoicePath("assets/../x.m4a"))
        assertFalse(isLocalAssetVoicePath("assets/voice-1.mp3"))
    }

    @Test
    fun insertsIntoEmptyNoteAndPlacesCaretAfterLine() {
        val updated = insertVoiceMarkdown("", TextRange(0), path)
        assertEquals("![[$path]]", updated.text)
        assertEquals(updated.text.length, updated.selection.min)
        assertEquals(updated.text.length, updated.selection.max)
    }

    @Test
    fun insertsBetweenTwoSentencesWithBlankLines() {
        val original = "جملهٔ اول.\n\nجملهٔ دوم."
        val offset = original.indexOf("جملهٔ دوم")
        val updated = insertVoiceMarkdown(original, TextRange(offset), path)
        assertEquals(
            "جملهٔ اول.\n\n![[$path]]\n\nجملهٔ دوم.",
            updated.text,
        )
        val lineEnd = updated.text.indexOf("![[$path]]") + "![[$path]]".length
        assertEquals(lineEnd, updated.selection.min)
    }

    @Test
    fun insertsAtParagraphMiddleAndReplacesSelection() {
        val inline = insertVoiceMarkdown("قبلبعد", TextRange(3), path)
        assertEquals("قبل\n\n![[$path]]\n\nبعد", inline.text)

        val replaced = insertVoiceMarkdown("قبل جایگزین بعد", TextRange(4, 12), path)
        assertEquals("قبل \n\n![[$path]]\n\nبعد", replaced.text)
        val lineEnd = replaced.text.indexOf("]]") + 2
        assertEquals(lineEnd, replaced.selection.min)
    }

    @Test
    fun insertsLabeledVoiceAndSanitizesLabel() {
        val updated = insertVoiceMarkdown("", TextRange(0), path, "  [جلسهٔ] \n اول  ")
        assertEquals("![[$path|جلسهٔ اول]]", updated.text)
        assertEquals("جلسهٔ اول", parseNoteVoiceBlock(updated.text)?.label)

        val emptyLabel = insertVoiceMarkdown("", TextRange(0), path, "   ")
        assertEquals("![[$path]]", emptyLabel.text)
        assertEquals("![[$path]]", voiceMarkdownLine(path, " [] \n "))
    }

    @Test
    fun insertRejectsUnsafePath() {
        var failed = false
        try {
            insertVoiceMarkdown("", TextRange(0), "../assets/voice.m4a")
        } catch (error: IllegalArgumentException) {
            failed = true
        }
        assertTrue(failed)
    }

    @Test
    fun replaceKeepsPositionAndLabel() {
        val original = "قبل\n\n![[$path|جلسهٔ اول]]\n\nبعد"
        val replaced = replaceVoiceMarkdown(original, path, "assets/voice-99.m4a")
        assertEquals("قبل\n\n![[assets/voice-99.m4a|جلسهٔ اول]]\n\nبعد", replaced)
        assertNull(replaceVoiceMarkdown(original, "assets/voice-missing.m4a", "assets/voice-99.m4a"))
        assertEquals(
            "assets/voice-99.m4a",
            parseNoteVoiceBlock(splitMarkdownBlocks(replaced!!)[1].raw)?.path,
        )
    }

    @Test
    fun setsAndClearsLabelWithoutTouchingSurroundingText() {
        val original = "قبل\n\n![[$path]]\n\nبعد"
        val renamed = setVoiceLabelMarkdown(original, path, "توضیح استاد")
        assertEquals("قبل\n\n![[$path|توضیح استاد]]\n\nبعد", renamed)
        assertEquals("توضیح استاد", parseNoteVoiceBlock(splitMarkdownBlocks(renamed!!)[1].raw)?.label)

        val cleared = setVoiceLabelMarkdown(renamed!!, path, "   ")
        assertEquals(original, cleared)
        assertNull(setVoiceLabelMarkdown(original, "assets/voice-other.m4a", "نام"))
    }

    @Test
    fun removesVoiceLineAndTidiesBlankLines() {
        assertEquals(
            "قبل\n\nبعد",
            removeVoiceMarkdown("قبل\n\n![[$path]]\n\nبعد", path),
        )
        assertEquals(
            "قبل\n\nبعد",
            removeVoiceMarkdown("قبل\n\n![[$path|جلسهٔ اول]]\n\nبعد", path),
        )
        assertEquals("بعد", removeVoiceMarkdown("![[$path]]\n\nبعد", path))
        assertEquals("قبل", removeVoiceMarkdown("قبل\n\n![[$path]]", path))
        assertEquals("", removeVoiceMarkdown("![[$path]]", path))
        val inline = "قبل متن ![[$path]] بعد"
        assertEquals(inline, removeVoiceMarkdown(inline, path))
        val untouched = "قبل\n\nمتن دیگر"
        assertEquals(untouched, removeVoiceMarkdown(untouched, path))
    }

    @Test
    fun detectsReferencesAndCaretOffsetExactly() {
        val labeled = "قبل\n\n![[$path|نام]]\n\nبعد"
        assertTrue(containsVoiceReference(labeled, path))
        assertFalse(containsVoiceReference(labeled, "assets/voice-other.m4a"))
        assertFalse(
            containsVoiceReference("![[assets/voice-1735.m4a-2.m4a]]", path),
        )
        val end = voiceLineEndOffset(labeled, path)
        assertEquals("]]", labeled.substring(end - 2, end))
        assertEquals(labeled.length, voiceLineEndOffset(labeled, "assets/voice-missing.m4a"))
    }

    @Test
    fun markerSurvivesReopenThroughBlockParser() {
        val note = insertVoiceMarkdown(
            "جملهٔ اول.\n\nجملهٔ دوم.",
            TextRange(11),
            path,
            "ویس کلاس",
        ).text
        val blocks = splitMarkdownBlocks(note)
        val voiceBlock = blocks.firstNotNullOfOrNull { parseNoteVoiceBlock(it.raw) }
        assertNotNull(voiceBlock)
        assertEquals(path, voiceBlock?.path)
        assertEquals("ویس کلاس", voiceBlock?.label)
        assertEquals(3, blocks.size)
    }

    @Test
    fun formatsVoiceTimeInPersianDigits() {
        assertEquals("۰:۰۰", formatVoiceTime(0L))
        assertEquals("۰:۰۰", formatVoiceTime(999L))
        assertEquals("۰:۰۵", formatVoiceTime(5_000L))
        assertEquals("۱:۰۵", formatVoiceTime(65_000L))
        assertEquals("۱:۰۱:۰۵", formatVoiceTime(3_665_000L))
        assertEquals("۰:۰۰", formatVoiceTime(-500L))
    }
}
