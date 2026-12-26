package ir.vandad.note.data.backup

import ir.vandad.note.util.toJalali
import ir.vandad.note.util.toPersianDigits
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.time.Instant
import java.time.ZoneId
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/** Short description of a backup zip, read before restoring to show confirmation. */
data class BackupSummary(
    val createdAt: Long?,
    val date: String?,
    val courseCount: Int,
    val noteCount: Int,
    val fileCount: Int,
)

/** A finished backup zip waiting in the cache for the SAF save dialog. */
data class BackupDraft(
    val file: File,
    val fileName: String,
    val sizeBytes: Long,
    val summary: BackupSummary,
)

/** A backup or restore problem with a user-readable message. */
class BackupException(message: String) : Exception(message)

/**
 * Offline vault backup and restore.
 *
 * The zip layout is:
 * ```
 * backup-info.json              app, format, createdAt, Jalali date
 * vault/                        whole vault folder
 *   courses/<course>/course.json
 *   courses/<course>/notes/     markdown note files
 *   courses/<course>/assets/    images, voice files and voice json
 * ```
 *
 * Restore validates every entry (zip-slip, absolute paths, unexpected paths,
 * entry count and uncompressed size), extracts next to the vault, then swaps
 * folders with rollback, so a failed restore leaves the current vault intact.
 */
class VaultBackup(
    private val vaultRoot: File,
    private val cacheDir: File,
    private val maxTotalBytes: Long = MAX_TOTAL_BYTES,
) {
    /** "note-backup-۱۴۰۵-۱۰-۰۴.zip" using the Jalali (Persian) date. */
    fun suggestedFileName(
        now: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): String {
        val jalali = Instant.ofEpochMilli(now).atZone(zone).toLocalDate().toJalali()
        return "note-backup-${toPersianDigits(jalali.format().replace('/', '-'))}.zip"
    }

    /** Builds a zip of the entire vault in the app cache; returns the draft for SAF saving. */
    fun createBackupZip(
        now: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): BackupDraft {
        val root = vaultRoot.absoluteFile
        File(root, "courses").mkdirs()
        val draftsDir = File(cacheDir, "drafts").apply { mkdirs() }
        val fileName = suggestedFileName(now, zone)
        val target = File(draftsDir, fileName)
        val temp = File(draftsDir, "$fileName.part")
        val jalaliText = toPersianDigits(
            Instant.ofEpochMilli(now).atZone(zone).toLocalDate().toJalali().format(),
        )

        var fileCount = 0
        var courseCount = 0
        var noteCount = 0
        try {
            temp.delete()
            ZipOutputStream(BufferedOutputStream(FileOutputStream(temp))).use { zip ->
                val info = JSONObject()
                    .put("app", "Note")
                    .put("format", FORMAT_VERSION)
                    .put("createdAt", now)
                    .put("date", jalaliText)
                zip.putNextEntry(ZipEntry(MANIFEST_NAME))
                zip.write(info.toString(2).toByteArray(Charsets.UTF_8))
                zip.closeEntry()

                zip.putNextEntry(ZipEntry("vault/"))
                zip.closeEntry()

                val rootCanonical = root.canonicalFile
                val rootPrefix = rootCanonical.path + File.separator

                fun walk(dir: File, relative: String) {
                    val children = dir.listFiles()?.sortedBy { it.name }.orEmpty()
                    for (child in children) {
                        val rel = if (relative.isEmpty()) child.name else "$relative/${child.name}"
                        val canonical = runCatching { child.canonicalFile }.getOrNull() ?: continue
                        if (canonical.path != rootCanonical.path && !canonical.path.startsWith(rootPrefix)) {
                            continue // never follow a link outside the vault
                        }
                        val entryName = "vault/$rel"
                        when {
                            child.isDirectory -> {
                                zip.putNextEntry(ZipEntry("$entryName/"))
                                zip.closeEntry()
                                walk(child, rel)
                            }
                            child.isFile -> {
                                zip.putNextEntry(ZipEntry(entryName))
                                child.inputStream().use { input ->
                                    input.copyTo(zip, COPY_BUFFER)
                                }
                                zip.closeEntry()
                                fileCount += 1
                                val parts = rel.split('/')
                                if (parts.size == 3 && parts[0] == "courses" &&
                                    parts[2] == "course.json" && parts[1].isNotEmpty()
                                ) {
                                    courseCount += 1
                                }
                                if (parts.size == 4 && parts[0] == "courses" &&
                                    parts[2] == "notes" && parts[3].endsWith(".md")
                                ) {
                                    noteCount += 1
                                }
                            }
                        }
                    }
                }
                walk(root, "")
            }
            if (target.exists() && !target.delete()) {
                throw BackupException(CREATE_FAILED_MESSAGE)
            }
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
            val summary = BackupSummary(
                createdAt = now,
                date = jalaliText,
                courseCount = courseCount,
                noteCount = noteCount,
                fileCount = fileCount,
            )
            return BackupDraft(
                file = target,
                fileName = fileName,
                sizeBytes = target.length(),
                summary = summary,
            )
        } catch (error: BackupException) {
            temp.delete()
            target.delete()
            throw error
        } catch (error: Throwable) {
            temp.delete()
            target.delete()
            throw BackupException(CREATE_FAILED_MESSAGE)
        }
    }

    /** Validates the zip structure and reads its manifest/counts without touching the vault. */
    fun inspect(zipFile: File): BackupSummary {
        if (!zipFile.isFile || zipFile.length() == 0L) throw BackupException(INVALID_BACKUP_MESSAGE)
        val seen = HashSet<String>()
        var entryCount = 0
        var fileCount = 0
        var courseCount = 0
        var noteCount = 0
        var hasCourses = false
        var manifest: JSONObject? = null
        try {
            openZip(zipFile).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    entryCount += 1
                    if (entryCount > MAX_ENTRIES) throw BackupException(INVALID_BACKUP_MESSAGE)
                    val name = entry.name
                    validateEntryName(name, seen)
                    if (name == MANIFEST_NAME) {
                        if (entry.isDirectory) throw BackupException(INVALID_BACKUP_MESSAGE)
                        val bytes = readLimited(zip, MANIFEST_MAX_BYTES)
                        manifest = runCatching { JSONObject(String(bytes, Charsets.UTF_8)) }.getOrNull()
                            ?: throw BackupException(INVALID_BACKUP_MESSAGE)
                        continue
                    }
                    if (name == "vault" || name == "vault/" ||
                        name == "vault/courses" || name == "vault/courses/"
                    ) {
                        if (name.startsWith("vault/courses")) hasCourses = true
                        continue
                    }
                    if (!name.startsWith("vault/courses/")) throw BackupException(INVALID_BACKUP_MESSAGE)
                    hasCourses = true
                    if (entry.isDirectory || name.endsWith("/")) continue
                    fileCount += 1
                    val parts = name.removePrefix("vault/").split('/')
                    if (parts.size == 3 && parts[0] == "courses" &&
                        parts[2] == "course.json" && parts[1].isNotEmpty()
                    ) {
                        courseCount += 1
                    }
                    if (parts.size == 4 && parts[0] == "courses" &&
                        parts[2] == "notes" && parts[3].endsWith(".md")
                    ) {
                        noteCount += 1
                    }
                }
            }
        } catch (error: BackupException) {
            throw error
        } catch (error: Throwable) {
            throw BackupException(INVALID_BACKUP_MESSAGE)
        }
        if (!hasCourses) throw BackupException(INVALID_BACKUP_MESSAGE)
        val info = manifest
        if (info != null && info.optInt("format", FORMAT_VERSION) != FORMAT_VERSION) {
            throw BackupException(INVALID_BACKUP_MESSAGE)
        }
        return BackupSummary(
            createdAt = info?.optLong("createdAt")?.takeIf { it > 0L },
            date = info?.optString("date")?.takeIf { it.isNotBlank() },
            courseCount = courseCount,
            noteCount = noteCount,
            fileCount = fileCount,
        )
    }

    /** Replaces the whole vault with the backup contents; caller must confirm first. */
    fun restore(zipFile: File): BackupSummary {
        val summary = inspect(zipFile)
        val parent = vaultRoot.absoluteFile.parentFile
            ?: throw BackupException(RESTORE_FAILED_MESSAGE)
        if (!parent.exists() && !parent.mkdirs()) throw BackupException(RESTORE_FAILED_MESSAGE)
        val nonce = "${System.currentTimeMillis()}-${System.nanoTime()}"
        val staging = File(parent, ".vault-restore-$nonce")
        val old = File(parent, ".vault-old-$nonce")
        try {
            if (!staging.mkdirs()) throw BackupException(RESTORE_FAILED_MESSAGE)
            val stagingCanonical = staging.canonicalFile
            val stagingPrefix = stagingCanonical.path + File.separator
            var entryCount = 0
            var totalBytes = 0L
            val seen = HashSet<String>()
            openZip(zipFile).use { zip ->
                while (true) {
                    val entry = zip.nextEntry ?: break
                    entryCount += 1
                    if (entryCount > MAX_ENTRIES) throw BackupException(INVALID_BACKUP_MESSAGE)
                    val name = entry.name
                    validateEntryName(name, seen)
                    if (name == MANIFEST_NAME) {
                        readLimited(zip, MANIFEST_MAX_BYTES)
                        continue
                    }
                    if (name == "vault" || name == "vault/") continue
                    if (name == "vault/courses" || name == "vault/courses/") {
                        if (!File(staging, "courses").mkdirs() && !File(staging, "courses").isDirectory) {
                            throw BackupException(RESTORE_FAILED_MESSAGE)
                        }
                        continue
                    }
                    val relative = name.removePrefix("vault/").trimEnd('/')
                    if (relative.isEmpty()) continue
                    val target = File(staging, relative).canonicalFile
                    if (target != stagingCanonical && !target.path.startsWith(stagingPrefix)) {
                        throw BackupException(INVALID_BACKUP_MESSAGE)
                    }
                    if (entry.isDirectory || name.endsWith("/")) {
                        if (!target.isDirectory && !target.mkdirs() && !target.isDirectory) {
                            throw BackupException(RESTORE_FAILED_MESSAGE)
                        }
                    } else {
                        val targetParent = target.parentFile
                            ?: throw BackupException(RESTORE_FAILED_MESSAGE)
                        if (!targetParent.isDirectory && !targetParent.mkdirs() && !targetParent.isDirectory) {
                            throw BackupException(RESTORE_FAILED_MESSAGE)
                        }
                        FileOutputStream(target).use { output ->
                            val buffer = ByteArray(COPY_BUFFER)
                            while (true) {
                                val read = zip.read(buffer)
                                if (read < 0) break
                                totalBytes += read
                                if (totalBytes > maxTotalBytes) throw BackupException(TOO_LARGE_MESSAGE)
                                output.write(buffer, 0, read)
                            }
                            output.flush()
                        }
                    }
                }
            }
            val stagedCourses = File(staging, "courses")
            if (!stagedCourses.exists() && !stagedCourses.mkdirs()) {
                throw BackupException(RESTORE_FAILED_MESSAGE)
            }

            // Swap folders in the same parent directory; rollback when the second move fails.
            if (vaultRoot.exists()) {
                if (!vaultRoot.renameTo(old)) throw BackupException(RESTORE_FAILED_MESSAGE)
            }
            if (!staging.renameTo(vaultRoot)) {
                if (old.exists()) runCatching { old.renameTo(vaultRoot) }
                throw BackupException(RESTORE_FAILED_MESSAGE)
            }
            File(vaultRoot, "courses").mkdirs()
            runCatching { old.deleteRecursively() }
            return summary
        } catch (error: BackupException) {
            throw error
        } catch (error: Throwable) {
            throw BackupException(RESTORE_FAILED_MESSAGE)
        } finally {
            if (staging.exists()) runCatching { staging.deleteRecursively() }
        }
    }

    /** Creates a unique temp file in the backup cache for an incoming SAF restore stream. */
    fun newRestoreCacheFile(): File {
        val dir = File(cacheDir, "restore").apply { mkdirs() }
        return File(dir, "selected-${System.currentTimeMillis()}-${System.nanoTime()}.zip")
    }

    private fun openZip(file: File): ZipInputStream =
        ZipInputStream(BufferedInputStream(FileInputStream(file)))

    private fun validateEntryName(name: String, seen: MutableSet<String>) {
        if (name.isEmpty() || name.length > MAX_ENTRY_NAME || name.contains('\u0000') || name.contains('\\')) {
            throw BackupException(INVALID_BACKUP_MESSAGE)
        }
        if (name.startsWith("/") || (name.length >= 2 && name[1] == ':')) {
            throw BackupException(INVALID_BACKUP_MESSAGE)
        }
        val trimmed = name.trimEnd('/')
        if (trimmed.isEmpty()) throw BackupException(INVALID_BACKUP_MESSAGE)
        val parts = trimmed.split('/')
        if (parts.any { it.isEmpty() || it == "." || it == ".." }) {
            throw BackupException(INVALID_BACKUP_MESSAGE)
        }
        if (!seen.add(trimmed)) throw BackupException(INVALID_BACKUP_MESSAGE)
        if (name == MANIFEST_NAME || name == "vault" || name == "vault/" ||
            name == "vault/courses" || name == "vault/courses/"
        ) {
            return
        }
        if (!name.startsWith("vault/courses/")) throw BackupException(INVALID_BACKUP_MESSAGE)
    }

    private fun readLimited(input: InputStream, limit: Int): ByteArray {
        val output = ByteArrayOutputStream()
        val buffer = ByteArray(4 * 1024)
        var total = 0
        while (true) {
            val read = input.read(buffer)
            if (read < 0) break
            total += read
            if (total > limit) throw BackupException(INVALID_BACKUP_MESSAGE)
            output.write(buffer, 0, read)
        }
        return output.toByteArray()
    }

    companion object {
        const val MANIFEST_NAME = "backup-info.json"
        const val FORMAT_VERSION = 1
        const val CREATE_FAILED_MESSAGE = "ساخت فایل پشتیبان ممکن نشد. دوباره تلاش کن."
        const val INVALID_BACKUP_MESSAGE = "این فایل پشتیبان معتبر نیست."
        const val RESTORE_FAILED_MESSAGE = "بازیابی پشتیبان ممکن نشد. دوباره تلاش کن."
        const val TOO_LARGE_MESSAGE = "حجم فایل پشتیبان بیشتر از حد مجاز است."
        private const val MAX_ENTRIES = 100_000
        private const val MAX_ENTRY_NAME = 512
        private const val MANIFEST_MAX_BYTES = 64 * 1024
        private const val COPY_BUFFER = 64 * 1024
        private const val MAX_TOTAL_BYTES = 2L * 1024L * 1024L * 1024L
    }
}
