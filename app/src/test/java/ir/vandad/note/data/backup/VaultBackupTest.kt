package ir.vandad.note.data.backup

import ir.vandad.note.util.JalaliDate
import ir.vandad.note.util.toJalali
import ir.vandad.note.util.toPersianDigits
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.ZoneId
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class VaultBackupTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val zone: ZoneId = ZoneId.of("UTC")
    private val now: Long = LocalDate.of(2026, 12, 25).atStartOfDay(zone).toInstant().toEpochMilli()

    private fun newVault(): File = File(temp.root, "vault").apply { mkdirs() }

    private fun seedVault(vault: File) {
        val course = File(vault, "courses/riazi")
        File(course, "notes").mkdirs()
        File(course, "assets").mkdirs()
        File(course, "course.json").writeText("""{"name":"ریاضی ۱","color":"blue","createdAt":1700000000000}""")
        File(course, "notes/فصل ۱.md").writeText("---\ncreated: 1700000000000\nupdated: 1700000001000\n---\n# مشتق\nمتن جزوه")
        File(course, "notes/فصل ۲.md").writeText("---\ncreated: 1700000000000\nupdated: 1700000002000\n---\nانتگرال")
        File(course, "assets/img-1.jpg").writeBytes(byteArrayOf(1, 2, 3, 4, 5))
        File(course, "assets/voice-1.m4a").writeBytes(byteArrayOf(9, 8, 7))
        File(course, "assets/voice-1.json").writeText("""{"durationMs":1200,"path":"assets/voice-1.m4a"}""")

        val second = File(vault, "courses/physic")
        File(second, "notes").mkdirs()
        File(second, "assets").mkdirs()
        File(second, "course.json").writeText("""{"name":"فیزیک","color":"green","createdAt":1700000000000}""")
        File(second, "notes/حرکت.md").writeText("---\ncreated: 1\nupdated: 2\n---\nسرعت")
    }

    private fun zipEntries(file: File): Map<String, ByteArray> {
        val result = LinkedHashMap<String, ByteArray>()
        ZipInputStream(file.inputStream()).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                result[entry.name] = if (entry.isDirectory) ByteArray(0) else zip.readBytes()
            }
        }
        return result
    }

    private fun writeZip(file: File, entries: List<Pair<String, ByteArray>>) {
        ZipOutputStream(FileOutputStream(file)).use { zip ->
            for ((name, bytes) in entries) {
                zip.putNextEntry(ZipEntry(name))
                if (!name.endsWith("/")) zip.write(bytes)
                zip.closeEntry()
            }
        }
    }

    @Test
    fun backupFileNameUsesJalaliDateWithPersianDigits() {
        val backup = VaultBackup(newVault(), File(temp.root, "cache"))
        val jalali = LocalDate.of(2026, 12, 25).toJalali()
        val expected = "note-backup-${toPersianDigits(jalali.format().replace('/', '-'))}.zip"
        assertEquals(expected, backup.suggestedFileName(now, zone))
        assertTrue(backup.suggestedFileName(now, zone).matches(Regex("note-backup-[۰-۹]{4}-[۰-۹]{2}-[۰-۹]{2}\\.zip")))
        // 25 December 2026 is in the Persian month of Dey 1405.
        assertEquals(JalaliDate(1405, 10, 4), jalali)
    }

    @Test
    fun backupZipContainsManifestWholeVaultAndSummaryCounts() {
        val vault = newVault()
        seedVault(vault)
        val cache = File(temp.root, "cache")
        val backup = VaultBackup(vault, cache)

        val draft = backup.createBackupZip(now, zone)
        assertTrue(draft.file.isFile)
        assertEquals(draft.fileName, draft.file.name)
        assertEquals(draft.file.length(), draft.sizeBytes)
        assertEquals(2, draft.summary.courseCount)
        assertEquals(3, draft.summary.noteCount)
        assertEquals(8, draft.summary.fileCount)
        assertEquals(now, draft.summary.createdAt)
        assertEquals(toPersianDigits("1405/10/04"), draft.summary.date)

        val entries = zipEntries(draft.file)
        assertTrue(entries.containsKey("backup-info.json"))
        assertTrue(entries.containsKey("vault/"))
        assertTrue(entries.containsKey("vault/courses/"))
        assertTrue(entries.containsKey("vault/courses/riazi/notes/فصل ۱.md"))
        assertTrue(entries.containsKey("vault/courses/riazi/assets/img-1.jpg"))
        assertTrue(entries.containsKey("vault/courses/riazi/assets/voice-1.m4a"))
        assertTrue(entries.containsKey("vault/courses/riazi/assets/voice-1.json"))
        assertTrue(entries.containsKey("vault/courses/physic/course.json"))
        assertEquals(
            File(vault, "courses/riazi/notes/فصل ۱.md").readText(),
            String(entries.getValue("vault/courses/riazi/notes/فصل ۱.md"), Charsets.UTF_8),
        )
        assertTrue(entries.getValue("vault/courses/riazi/assets/img-1.jpg").contentEquals(byteArrayOf(1, 2, 3, 4, 5)))

        val info = JSONObject(String(entries.getValue("backup-info.json"), Charsets.UTF_8))
        assertEquals("Note", info.getString("app"))
        assertEquals(1, info.getInt("format"))
        assertEquals(now, info.getLong("createdAt"))
        assertEquals(toPersianDigits("1405/10/04"), info.getString("date"))

        val inspected = backup.inspect(draft.file)
        assertEquals(draft.summary, inspected)
    }

    @Test
    fun restoreReplacesCurrentVaultWithBackupContent() {
        val vault = newVault()
        seedVault(vault)
        val cache = File(temp.root, "cache")
        val backup = VaultBackup(vault, cache)
        val draft = backup.createBackupZip(now, zone)

        // Change the vault after the backup: delete a note, add a new course and file.
        File(vault, "courses/riazi/notes/فصل ۱.md").delete()
        val extra = File(vault, "courses/extra/notes").apply { mkdirs() }
        File(extra.parentFile, "course.json").writeText("""{"name":"اضافه","color":"rose","createdAt":1}""")
        File(extra, "تازه.md").writeText("---\ncreated: 1\nupdated: 2\n---\nمحتوای تازه")

        val summary = backup.restore(draft.file)
        assertEquals(2, summary.courseCount)
        assertEquals(3, summary.noteCount)
        assertFalse("extra course must be removed", File(vault, "courses/extra").exists())
        assertTrue(File(vault, "courses/riazi/notes/فصل ۱.md").isFile)
        assertEquals(
            File(vault, "courses/riazi/notes/فصل ۱.md").readText(),
            "---\ncreated: 1700000000000\nupdated: 1700000001000\n---\n# مشتق\nمتن جزوه",
        )
        assertTrue(File(vault, "courses/riazi/assets/img-1.jpg").isFile)
        assertTrue(File(vault, "courses/physic/notes/حرکت.md").isFile)
        val leftovers = temp.root.listFiles()!!.map { it.name }.filter { it.startsWith(".vault-") }
        assertTrue("temporary restore folders must be cleaned: $leftovers", leftovers.isEmpty())
    }

    @Test
    fun emptyVaultBackupRestoresAnEmptyCoursesFolder() {
        val vault = newVault()
        val backup = VaultBackup(vault, File(temp.root, "cache"))
        val draft = backup.createBackupZip(now, zone)
        val entries = zipEntries(draft.file)
        assertTrue(entries.containsKey("vault/courses/"))
        assertEquals(0, draft.summary.courseCount)

        val course = File(vault, "courses/old/notes").apply { mkdirs() }
        File(course.parentFile, "course.json").writeText("""{"name":"قدیمی","color":"blue","createdAt":1}""")
        File(course, "قدیمی.md").writeText("---\ncreated: 1\nupdated: 2\n---\nمتن")

        backup.restore(draft.file)
        assertTrue(File(vault, "courses").isDirectory)
        assertEquals(0, File(vault, "courses").listFiles()!!.size)
    }

    @Test
    fun inspectRejectsInvalidAndUnsafeZips() {
        val vault = newVault()
        val backup = VaultBackup(vault, File(temp.root, "cache"))
        val dir = temp.newFolder("invalid")

        val notZip = File(dir, "not.zip").apply { writeText("hello") }
        assertInvalid { backup.inspect(notZip) }

        val noVault = File(dir, "novault.zip")
        writeZip(noVault, listOf("backup-info.json" to "{}".toByteArray(), "vault/" to ByteArray(0)))
        assertInvalid { backup.inspect(noVault) }

        val zipSlip = File(dir, "slip.zip")
        writeZip(
            zipSlip,
            listOf(
                "vault/courses/" to ByteArray(0),
                "vault/courses/../../evil.txt" to "x".toByteArray(),
            ),
        )
        assertInvalid { backup.inspect(zipSlip) }

        val absolute = File(dir, "absolute.zip")
        writeZip(absolute, listOf("vault/courses/" to ByteArray(0), "/evil.txt" to "x".toByteArray()))
        assertInvalid { backup.inspect(absolute) }

        val backslash = File(dir, "backslash.zip")
        writeZip(backslash, listOf("vault/courses/" to ByteArray(0), "vault\\courses\\a.md" to "x".toByteArray()))
        assertInvalid { backup.inspect(backslash) }

        val unexpected = File(dir, "unexpected.zip")
        writeZip(unexpected, listOf("vault/courses/" to ByteArray(0), "vault/other.txt" to "x".toByteArray()))
        assertInvalid { backup.inspect(unexpected) }

        val badFormat = File(dir, "format.zip")
        writeZip(
            badFormat,
            listOf(
                "backup-info.json" to """{"app":"Note","format":2}""".toByteArray(),
                "vault/courses/" to ByteArray(0),
            ),
        )
        assertInvalid { backup.inspect(badFormat) }

        // Names differ only by a trailing slash; ZipOutputStream would reject
        // two identical names, while the backup validator treats them as one entry.
        val duplicate = File(dir, "duplicate.zip")
        writeZip(
            duplicate,
            listOf(
                "vault/courses/" to ByteArray(0),
                "vault/courses/c1/course.json" to "{}".toByteArray(),
                "vault/courses/c1/course.json/" to ByteArray(0),
            ),
        )
        assertInvalid { backup.inspect(duplicate) }
    }

    @Test
    fun failedRestoreKeepsCurrentVaultAndCleansStaging() {
        val vault = newVault()
        seedVault(vault)
        val cache = File(temp.root, "cache")
        val draft = VaultBackup(vault, cache).createBackupZip(now, zone)
        val before = File(vault, "courses/riazi/notes/فصل ۱.md").readText()

        val tinyLimit = VaultBackup(vault, cache, maxTotalBytes = 10)
        assertEquals(2, tinyLimit.inspect(draft.file).courseCount)
        try {
            tinyLimit.restore(draft.file)
            fail("restore must fail when the backup is larger than the limit")
        } catch (error: BackupException) {
            assertEquals(VaultBackup.TOO_LARGE_MESSAGE, error.message)
        }
        assertEquals(before, File(vault, "courses/riazi/notes/فصل ۱.md").readText())
        assertTrue(File(vault, "courses/physic/notes/حرکت.md").isFile)
        val leftovers = temp.root.listFiles()!!.map { it.name }.filter { it.startsWith(".vault-") }
        assertTrue("staging must be cleaned after failure: $leftovers", leftovers.isEmpty())
    }

    @Test
    fun restoreCacheFileIsUniqueAndInsideCache() {
        val cache = File(temp.root, "cache")
        val backup = VaultBackup(newVault(), cache)
        val first = backup.newRestoreCacheFile()
        val second = backup.newRestoreCacheFile()
        assertNotNull(first.parentFile)
        assertTrue(first.parentFile!!.canonicalPath.startsWith(cache.canonicalPath))
        assertTrue(first.name.endsWith(".zip"))
        assertTrue(first != second)
    }

    private fun assertInvalid(block: () -> Unit) {
        try {
            block()
            fail("Expected BackupException")
        } catch (error: BackupException) {
            assertEquals(VaultBackup.INVALID_BACKUP_MESSAGE, error.message)
        }
    }
}
