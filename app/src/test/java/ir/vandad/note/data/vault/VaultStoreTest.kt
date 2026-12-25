package ir.vandad.note.data.vault

import kotlinx.coroutines.test.runTest
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class VaultStoreTest {

    @get:Rule
    val temp = TemporaryFolder()

    private lateinit var vaultDir: File
    private lateinit var vault: VaultStore

    @Before
    fun setUp() {
        vaultDir = File(temp.root, "vault")
        vault = VaultStore(vaultDir)
        vault.ensureVault()
    }

    @Test
    fun emptyVaultHasNoCourses() = runTest {
        assertTrue(vault.listCourses().isEmpty())
    }

    @Test
    fun createCourseCreatesFoldersAndMetadata() = runTest {
        val course = vault.createCourse("ریاضی ۱", CourseColor.VIOLET, now = 1_000L)

        assertEquals("ریاضی ۱", course.name)
        assertEquals("ریاضی ۱", course.id)
        assertEquals(CourseColor.VIOLET, course.color)
        assertEquals(0, course.noteCount)

        val dir = File(vaultDir, "courses/ریاضی ۱")
        assertTrue(File(dir, "course.json").isFile)
        assertTrue(File(dir, "notes").isDirectory)
        assertTrue(File(dir, "assets").isDirectory)

        val json = JSONObject(File(dir, "course.json").readText(Charsets.UTF_8))
        assertEquals("ریاضی ۱", json.getString("name"))
        assertEquals("violet", json.getString("color"))
        assertEquals(1_000L, json.getLong("createdAt"))

        val listed = vault.listCourses()
        assertEquals(1, listed.size)
        assertEquals("ریاضی ۱", listed[0].name)
        assertEquals(CourseColor.VIOLET, listed[0].color)
        assertEquals(0, listed[0].noteCount)
        assertNull(listed[0].lastEditedAt)
    }

    @Test
    fun coursesAreSortedByPersianName() = runTest {
        vault.createCourse("فیزیک", CourseColor.GREEN)
        vault.createCourse("آمار", CourseColor.BLUE)
        vault.createCourse("ریاضی", CourseColor.AMBER)

        val names = vault.listCourses().map { it.name }
        assertEquals(listOf("آمار", "ریاضی", "فیزیک"), names)
    }

    @Test
    fun duplicateCourseNameGetsUniqueFolder() = runTest {
        val first = vault.createCourse("ریاضی ۱", CourseColor.BLUE)
        val second = vault.createCourse("ریاضی ۱", CourseColor.GREEN)

        assertEquals("ریاضی ۱", first.id)
        assertEquals("ریاضی ۱-2", second.id)
        assertEquals(2, vault.listCourses().size)
        assertTrue(File(vaultDir, "courses/ریاضی ۱-2").isDirectory)
    }

    @Test
    fun courseFolderNameIsSafe() = runTest {
        val course = vault.createCourse("آمار / فصل: ۱", CourseColor.TEAL)

        assertFalse(course.id.contains('/'))
        assertFalse(course.id.contains(':'))
        assertTrue(File(vaultDir, "courses/${course.id}").isDirectory)
        assertEquals("آمار / فصل: ۱", course.name)
    }

    @Test
    fun createNoteWritesMarkdownWithFrontmatter() = runTest {
        val course = vault.createCourse("ریاضی ۱", CourseColor.BLUE)
        val moment = java.time.Instant.parse("2026-12-25T10:00:00Z").toEpochMilli()
        val note = vault.createNote(course.id, "فصل ۳: مشتق", now = moment)

        assertEquals("فصل ۳- مشتق.md", note.id)
        assertEquals("فصل ۳- مشتق", note.title)
        assertEquals("", note.body)
        assertEquals(moment, note.createdAt)
        assertEquals(moment, note.updatedAt)

        val file = File(vaultDir, "courses/${course.id}/notes/${note.id}")
        assertTrue(file.isFile)
        val content = file.readText(Charsets.UTF_8)
        assertTrue(content.startsWith("---\n"))
        assertTrue(content.contains("created: 2026-12-25T10:00:00Z"))
        assertTrue(content.contains("updated: 2026-12-25T10:00:00Z"))

        val loaded = vault.readNote(course.id, note.id)
        assertNotNull(loaded)
        assertEquals("", loaded?.body)
        assertEquals(moment, loaded?.createdAt)

        val listed = vault.listCourses().single()
        assertEquals(1, listed.noteCount)
        assertEquals(moment, listed.lastEditedAt)
    }

    @Test
    fun writeNoteKeepsCreatedTimeAndUpdatesBody() = runTest {
        val course = vault.createCourse("ریاضی ۱", CourseColor.BLUE)
        val note = vault.createNote(course.id, "فصل ۳", now = 1_000L)

        val body = "# فصل ۳\n\nمتن **پررنگ** و \$x^2\$."
        val saved = vault.writeNote(course.id, note.id, body, now = 2_500L)

        assertNotNull(saved)
        assertEquals(body, saved?.body)
        assertEquals(1_000L, saved?.createdAt)
        assertEquals(2_500L, saved?.updatedAt)

        val loaded = vault.readNote(course.id, note.id)
        assertEquals(body, loaded?.body)
        assertEquals(1_000L, loaded?.createdAt)
        assertEquals(2_500L, loaded?.updatedAt)

        // No temporary files are left behind.
        val files = File(vaultDir, "courses/${course.id}/notes").listFiles().orEmpty().map { it.name }
        assertEquals(listOf("فصل ۳.md"), files)
    }

    @Test
    fun unicodeBodySurvivesSaveAndReload() = runTest {
        val course = vault.createCourse("ادبیات", CourseColor.ROSE)
        val note = vault.createNote(course.id, "شعر حافظ", now = 10L)
        val body = "دوش دیدم که ملائک در میخانه زدند 🌙\n\nEnglish line: Hello, world!\n\n\$\$\na^2 + b^2 = c^2\n\$\$"
        vault.writeNote(course.id, note.id, body, now = 20L)

        val freshStore = VaultStore(vaultDir)
        assertEquals(body, freshStore.readNote(course.id, note.id)?.body)
    }

    @Test
    fun duplicateNoteTitleGetsUniqueFileName() = runTest {
        val course = vault.createCourse("ریاضی ۱", CourseColor.BLUE)
        val first = vault.createNote(course.id, "تمرین‌ها")
        val second = vault.createNote(course.id, "تمرین‌ها")

        assertEquals("تمرین‌ها.md", first.id)
        assertEquals("تمرین‌ها-2.md", second.id)
        assertEquals(2, vault.listNotes(course.id).size)
    }

    @Test
    fun listNotesIsSortedByLastEditAndShowsSnippet() = runTest {
        val course = vault.createCourse("ریاضی ۱", CourseColor.BLUE)
        val older = vault.createNote(course.id, "قدیمی", now = 1_000L)
        val newer = vault.createNote(course.id, "جدید", now = 2_000L)
        vault.writeNote(
            course.id,
            newer.id,
            "# عنوان تکراری\n\nخط اول **جزوه**\nخط دوم",
            now = 3_000L,
        )
        vault.writeNote(course.id, older.id, "متن ساده", now = 1_500L)

        val notes = vault.listNotes(course.id)
        assertEquals(listOf("جدید.md", "قدیمی.md"), notes.map { it.id })
        assertEquals("خط اول **جزوه**", notes[0].snippet)
        assertEquals("متن ساده", notes[1].snippet)
        assertEquals(3_000L, notes[0].updatedAt)
        assertEquals(1_500L, notes[1].updatedAt)
    }

    @Test
    fun fileWithoutFrontmatterStillLoads() = runTest {
        val course = vault.createCourse("ریاضی ۱", CourseColor.BLUE)
        val notesDir = File(vaultDir, "courses/${course.id}/notes").apply { mkdirs() }
        val file = File(notesDir, "دستی.md")
        file.writeText("# دستی\n\nمتن از ابسیدین", Charsets.UTF_8)

        val loaded = vault.readNote(course.id, "دستی.md")
        assertEquals("# دستی\n\nمتن از ابسیدین", loaded?.body)
        assertEquals(file.lastModified(), loaded?.updatedAt)
        assertEquals("متن از ابسیدین", vault.listNotes(course.id).single().snippet)
    }

    @Test
    fun deleteNoteAndCourseRemoveFiles() = runTest {
        val course = vault.createCourse("ریاضی ۱", CourseColor.BLUE)
        val note = vault.createNote(course.id, "فصل ۱")
        val other = vault.createCourse("فیزیک", CourseColor.GREEN)
        vault.createNote(other.id, "فصل ۱")

        assertTrue(vault.deleteNote(course.id, note.id))
        assertFalse(vault.deleteNote(course.id, note.id))
        assertNull(vault.readNote(course.id, note.id))
        assertTrue(vault.listNotes(course.id).isEmpty())

        assertTrue(vault.deleteCourse(other.id))
        assertFalse(vault.deleteCourse(other.id))
        assertFalse(File(vaultDir, "courses/${other.id}").exists())
        assertEquals(listOf("ریاضی ۱"), vault.listCourses().map { it.name })
    }

    @Test
    fun pathTraversalIsRejected() = runTest {
        val course = vault.createCourse("ریاضی ۱", CourseColor.BLUE)
        vault.createNote(course.id, "فصل ۱")

        assertNull(vault.readNote(course.id, "../${VaultStore.COURSE_FILE}"))
        assertNull(vault.readNote(course.id, "notes/../x.md"))
        assertNull(vault.readNote(course.id, "course.json"))
        assertNull(vault.readNote("..", "x.md"))
        assertNull(vault.readNote(course.id, ".."))
        assertNull(vault.writeNote(course.id, "../course.json", "hack"))
        assertFalse(vault.deleteNote(course.id, "../course.json"))
        assertFalse(vault.deleteCourse(".."))
        assertFalse(vault.deleteCourse("courses"))
        assertNull(vault.assetsDirectory("../.."))

        // Writing a normal note still works after the rejected attempts.
        assertNotNull(vault.writeNote(course.id, "فصل ۱.md", "سالم"))
        assertEquals("سالم", vault.readNote(course.id, "فصل ۱.md")?.body)
        assertTrue(vault.assetsDirectory(course.id)?.isDirectory == true)
    }

    @Test
    fun missingCourseReturnsEmptyOrNull() = runTest {
        assertTrue(vault.listNotes("ناموجود").isEmpty())
        assertNull(vault.readNote("ناموجود", "x.md"))
        assertNull(vault.writeNote("ناموجود", "x.md", "متن"))
        assertFalse(vault.deleteCourse("ناموجود"))
    }

    @Test
    fun allNotesReturnsEveryNoteWithItsCourse() = runTest {
        val math = vault.createCourse("ریاضی ۱", CourseColor.BLUE)
        vault.createCourse("فیزیک ۲", CourseColor.GREEN, now = 1_000L)
        val derivative = vault.createNote(math.id, "مشتق", now = 2_000L)
        val integral = vault.createNote(math.id, "انتگرال", now = 3_000L)
        vault.writeNote(math.id, derivative.id, "متن مشتق", now = 4_000L)
        vault.writeNote(math.id, integral.id, "متن انتگرال", now = 5_000L)

        val all = vault.allNotes()
        assertEquals(2, all.size)
        val first = all.first { it.noteId == derivative.id }
        assertEquals(math.id, first.courseId)
        assertEquals("ریاضی ۱", first.courseName)
        assertEquals(CourseColor.BLUE, first.courseColor)
        assertEquals("مشتق", first.title)
        assertEquals("متن مشتق", first.body)
        assertEquals(4_000L, first.updatedAt)
        assertTrue(all.any { it.noteId == integral.id && it.body == "متن انتگرال" })
    }

    @Test
    fun writeImageAssetStoresBytesInCourseAssetsWithUniqueNames() = runTest {
        val course = vault.createCourse("ریاضی ۱", CourseColor.BLUE)
        val bytes = byteArrayOf(1, 2, 3, 4)
        val path = vault.writeImageAsset(course.id, bytes, now = 1_234L)
        assertEquals("assets/img-1234.jpg", path)
        assertTrue(File(vaultDir, "courses/${course.id}/assets/img-1234.jpg").isFile)
        assertTrue(vault.readAsset(course.id, path!!)!!.contentEquals(bytes))
        assertNotNull(vault.assetFile(course.id, path))

        val second = vault.writeImageAsset(course.id, byteArrayOf(9), now = 1_234L)
        assertEquals("assets/img-1234-2.jpg", second)
        assertTrue(vault.readAsset(course.id, second!!)!!.contentEquals(byteArrayOf(9)))
        assertTrue(vault.readAsset(course.id, path)!!.contentEquals(bytes))
    }

    @Test
    fun imageAssetPathsAndExtensionsAreValidated() = runTest {
        val course = vault.createCourse("ریاضی ۱", CourseColor.BLUE)
        assertNull(vault.writeImageAsset(course.id, ByteArray(0)))
        assertNull(vault.writeImageAsset(course.id, byteArrayOf(1), extension = "gif"))
        assertNull(vault.writeImageAsset("ناموجود", byteArrayOf(1)))
        val path = vault.writeImageAsset(course.id, byteArrayOf(1))!!

        assertNull(vault.readAsset(course.id, "../course.json"))
        assertNull(vault.readAsset(course.id, "assets/../course.json"))
        assertNull(vault.readAsset(course.id, "assets/"))
        assertNull(vault.readAsset(course.id, "img-1.jpg"))
        assertNull(vault.readAsset(course.id, "assets/sub/img.jpg"))
        assertNull(vault.readAsset(course.id, "assets/img.gif"))
        assertNull(vault.assetFile(course.id, "assets/../course.json"))
        assertNull(vault.readAsset("ناموجود", path))
        assertNotNull(vault.readAsset(course.id, path))
    }

    @Test
    fun noteSnippetSkipsImageAndMathLines() = runTest {
        val course = vault.createCourse("ریاضی ۱", CourseColor.BLUE)
        val note = vault.createNote(course.id, "جزوه")
        vault.writeNote(course.id, note.id, "![عکس](assets/img-1.jpg)\n\n\$\$x^2\$\$\n\nمتن اصلی جزوه")
        val summary = vault.listNotes(course.id).single()
        assertEquals("متن اصلی جزوه", summary.snippet)
    }

    @Test
    fun writeVoiceAssetStoresAudioAndLengthMetadata() = runTest {
        val course = vault.createCourse("ریاضی ۱", CourseColor.BLUE)
        val bytes = byteArrayOf(10, 20, 30, 40, 50)
        val path = vault.writeVoiceAsset(course.id, bytes, durationMs = 12_345L, now = 1_234L)
        assertEquals("assets/voice-1234.m4a", path)
        val assetsDir = File(vaultDir, "courses/${course.id}/assets")
        assertTrue(File(assetsDir, "voice-1234.m4a").isFile)
        assertTrue(File(assetsDir, "voice-1234.json").isFile)
        assertTrue(vault.voiceFile(course.id, path!!)?.readBytes()?.contentEquals(bytes) == true)
        assertEquals(12_345L, vault.readVoiceDurationMs(course.id, path))

        val meta = JSONObject(File(assetsDir, "voice-1234.json").readText(Charsets.UTF_8))
        assertEquals(12_345L, meta.getLong("durationMs"))
        assertEquals(path, meta.getString("path"))

        val second = vault.writeVoiceAsset(course.id, byteArrayOf(7), durationMs = 2_000L, now = 1_234L)
        assertEquals("assets/voice-1234-2.m4a", second)
        assertTrue(File(assetsDir, "voice-1234-2.json").isFile)
        assertEquals(2_000L, vault.readVoiceDurationMs(course.id, second!!))
        assertTrue(vault.voiceFile(course.id, path)?.readBytes()?.contentEquals(bytes) == true)
    }

    @Test
    fun voiceAssetPathsAreValidatedAndDeletedSafely() = runTest {
        val course = vault.createCourse("ریاضی ۱", CourseColor.BLUE)
        assertNull(vault.writeVoiceAsset(course.id, ByteArray(0), 1_000L))
        assertNull(vault.writeVoiceAsset("ناموجود", byteArrayOf(1), 1_000L))
        val voice = vault.writeVoiceAsset(course.id, byteArrayOf(1, 2), 1_000L, now = 55L)!!
        val image = vault.writeImageAsset(course.id, byteArrayOf(3, 4), now = 55L)!!

        assertNull(vault.voiceFile(course.id, "../course.json"))
        assertNull(vault.voiceFile(course.id, "assets/../voice-55.m4a"))
        assertNull(vault.voiceFile(course.id, "assets/sub/voice-55.m4a"))
        assertNull(vault.voiceFile(course.id, "./voice-55.m4a"))
        assertNull(vault.voiceFile(course.id, "assets/voice-55.mp3"))
        assertNull(vault.voiceFile(course.id, image))
        assertNull(vault.readVoiceDurationMs(course.id, image))
        assertNull(vault.readVoiceDurationMs(course.id, "assets/voice-missing.m4a"))
        assertNull(vault.readVoiceDurationMs("ناموجود", voice))
        assertNull(vault.voiceFile("ناموجود", voice))

        // The voice helpers never delete or read an image asset.
        assertNull(vault.voiceFile(course.id, image))
        assertFalse(vault.deleteVoiceAsset(course.id, image))
        assertNotNull(vault.assetFile(course.id, image))
        assertFalse(vault.deleteVoiceAsset(course.id, "assets/../voice-55.m4a"))
        assertFalse(vault.deleteVoiceAsset(course.id, "assets/voice-missing.m4a"))

        assertTrue(vault.deleteVoiceAsset(course.id, voice))
        val assetsDir = File(vaultDir, "courses/${course.id}/assets")
        assertFalse(File(assetsDir, "voice-55.m4a").exists())
        assertFalse(File(assetsDir, "voice-55.json").exists())
        assertNull(vault.voiceFile(course.id, voice))
        assertFalse(vault.deleteVoiceAsset(course.id, voice))
        // The image asset is still there.
        assertNotNull(vault.assetFile(course.id, image))
    }

    @Test
    fun noteSnippetSkipsVoiceLines() = runTest {
        val course = vault.createCourse("ریاضی ۱", CourseColor.BLUE)
        val note = vault.createNote(course.id, "جزوه")
        vault.writeNote(course.id, note.id, "![[assets/voice-1.m4a|جلسهٔ اول]]\n\nمتن اصلی جزوه")
        val summary = vault.listNotes(course.id).single()
        assertEquals("متن اصلی جزوه", summary.snippet)
    }

    @Test
    fun voiceMarkerInNoteReopensWithSameAsset() = runTest {
        val course = vault.createCourse("ریاضی ۱", CourseColor.BLUE)
        val note = vault.createNote(course.id, "جزوه")
        val bytes = byteArrayOf(1, 2, 3)
        val path = vault.writeVoiceAsset(course.id, bytes, durationMs = 3_000L)!!
        val body = "قبل\n\n![[$path|نام ویس]]\n\nبعد"
        vault.writeNote(course.id, note.id, body)

        val freshStore = VaultStore(vaultDir)
        val reloaded = freshStore.readNote(course.id, note.id)
        assertEquals(body, reloaded?.body)
        val voiceLine = reloaded!!.body.lineSequence().first { it.startsWith("![[") }
        assertEquals("![[$path|نام ویس]]", voiceLine)
        val reopenedPath = voiceLine.removePrefix("![[").substringBefore('|').substringBefore(']')
        assertEquals(path, reopenedPath)
        assertNotNull(freshStore.voiceFile(course.id, reopenedPath))
        assertTrue(freshStore.voiceFile(course.id, reopenedPath)!!.readBytes().contentEquals(bytes))
        assertEquals(3_000L, freshStore.readVoiceDurationMs(course.id, reopenedPath))
    }

    @Test
    fun emptyCourseNameIsRejected() = runTest {
        var failed = false
        try {
            vault.createCourse("   ", CourseColor.BLUE)
        } catch (error: IllegalArgumentException) {
            failed = true
        }
        assertTrue(failed)
    }
}
