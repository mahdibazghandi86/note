package ir.vandad.note.data.vault

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class FrontmatterTest {

    private val created = Instant.parse("2026-12-25T10:00:00Z").toEpochMilli()
    private val updated = Instant.parse("2026-12-25T10:05:00Z").toEpochMilli()

    @Test
    fun roundTripKeepsBodyAndTimes() {
        val meta = NoteMeta(createdAt = created, updatedAt = updated)
        val body = "# فصل ۳\n\nمتن فارسی و English text.\n\n---\n\nپایان"
        val file = Frontmatter.render(meta, body)

        assertEquals("---", file.lineSequence().first())
        val (parsed, parsedBody) = Frontmatter.split(file)
        assertEquals(meta, parsed)
        assertEquals(body, parsedBody)
    }

    @Test
    fun emptyBodyRoundTrip() {
        val meta = NoteMeta(createdAt = 1_000L, updatedAt = 2_000L)
        val (parsed, body) = Frontmatter.split(Frontmatter.render(meta, ""))
        assertEquals(meta, parsed)
        assertEquals("", body)
    }

    @Test
    fun fileWithoutFrontmatterIsAllBody() {
        val content = "# عنوان\n\nمتن"
        val (meta, body) = Frontmatter.split(content)
        assertNull(meta)
        assertEquals(content, body)
    }

    @Test
    fun windowsLineEndingsAreNormalized() {
        val content = "---\r\ncreated: 2026-12-25T10:00:00Z\r\nupdated: 2026-12-25T10:05:00Z\r\n---\r\n\r\nسلام"
        val (meta, body) = Frontmatter.split(content)
        assertEquals(created, meta?.createdAt)
        assertEquals(updated, meta?.updatedAt)
        assertEquals("سلام", body)
    }

    @Test
    fun unclosedFrontmatterIsNotParsed() {
        val content = "---\ncreated: 2026-12-25T10:00:00Z\n\nمتن"
        val (meta, body) = Frontmatter.split(content)
        assertNull(meta)
        assertEquals(content, body)
    }

    @Test
    fun quotedValuesAndOnlyCreatedAreAccepted() {
        val content = "---\ncreated: \"2026-12-25T10:00:00Z\"\n---\nمتن"
        val (meta, body) = Frontmatter.split(content)
        assertEquals(created, meta?.createdAt)
        assertEquals(created, meta?.updatedAt)
        assertEquals("متن", body)
    }

    @Test
    fun bodyWithoutBlankLineAfterFrontmatterIsKept() {
        val content = "---\ncreated: 2026-12-25T10:00:00Z\nupdated: 2026-12-25T10:00:00Z\n---\nمتن بدون خط خالی"
        val (meta, body) = Frontmatter.split(content)
        assertEquals(created, meta?.createdAt)
        assertEquals("متن بدون خط خالی", body)
    }
}
