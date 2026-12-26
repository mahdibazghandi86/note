package ir.vandad.note.data.vault

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.text.Collator
import java.util.Locale

/**
 * File based note vault:
 *
 * ```
 * vault/
 *   courses/
 *     <course folder>/
 *       course.json        name, color, createdAt
 *       notes/
 *         <title>.md       frontmatter (created, updated) + markdown body
 *       assets/            images and voice files of this course (later steps)
 * ```
 *
 * The markdown files are the source of truth. Everything is inside the private app
 * folder, so no storage permission is needed. Writes are atomic: a temporary file is
 * written, synced, and then renamed over the real file.
 */
class VaultStore(private val root: File) {
    private val coursesDir = File(root, "courses")
    private val mutex = Mutex()
    private val _revision = MutableStateFlow(0)

    /** Increases after a backup restore so course lists reload from disk. */
    val revision: StateFlow<Int> = _revision.asStateFlow()
    private val collator: Collator = Collator.getInstance(Locale("fa")).apply {
        strength = Collator.PRIMARY
    }

    fun ensureVault() {
        coursesDir.mkdirs()
    }

    /** Called after the vault folder is replaced from a backup zip. */
    fun notifyVaultRestored() {
        _revision.update { it + 1 }
    }

    suspend fun listCourses(): List<Course> = locked {
        courseDirectories()
            .mapNotNull { readCourse(it) }
            .sortedWith(Comparator { a, b -> collator.compare(a.name, b.name) })
    }

    suspend fun createCourse(
        name: String,
        color: CourseColor,
        now: Long = System.currentTimeMillis(),
    ): Course = locked {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "Course name is empty" }
        coursesDir.mkdirs()
        val folder = uniqueName(coursesDir, VaultNames.sanitize(trimmed, fallback = "درس"))
        val dir = File(coursesDir, folder)
        if (!dir.mkdirs()) error("Could not create course folder: $folder")
        notesDir(dir).mkdirs()
        assetsDir(dir).mkdirs()
        val json = JSONObject()
            .put("name", trimmed)
            .put("color", color.key)
            .put("createdAt", now)
        writeAtomic(File(dir, COURSE_FILE), json.toString(2))
        readCourse(dir) ?: error("Could not read the new course: $folder")
    }

    suspend fun deleteCourse(courseId: String): Boolean = locked {
        val dir = findCourseDirectory(courseId) ?: return@locked false
        dir.deleteRecursively()
    }

    suspend fun listNotes(courseId: String): List<NoteSummary> = locked {
        val dir = findCourseDirectory(courseId) ?: return@locked emptyList()
        readNoteSummaries(dir)
    }

    suspend fun createNote(
        courseId: String,
        title: String,
        now: Long = System.currentTimeMillis(),
    ): Note = locked {
        val courseDir = findCourseDirectory(courseId)
            ?: throw IllegalArgumentException("Unknown course: $courseId")
        val trimmed = title.trim()
        require(trimmed.isNotEmpty()) { "Note title is empty" }
        notesDir(courseDir).mkdirs()
        val base = VaultNames.sanitize(trimmed, fallback = "جزوه")
        val fileName = uniqueName(notesDir(courseDir), base, VaultNames.NOTE_EXTENSION)
        val file = File(notesDir(courseDir), fileName)
        val meta = NoteMeta(createdAt = now, updatedAt = now)
        writeAtomic(file, Frontmatter.render(meta, ""))
        Note(
            id = fileName,
            title = VaultNames.titleFromNoteFile(fileName),
            body = "",
            createdAt = now,
            updatedAt = now,
        )
    }

    suspend fun readNote(courseId: String, noteId: String): Note? = locked {
        val courseDir = findCourseDirectory(courseId) ?: return@locked null
        val file = safeNoteFile(courseDir, noteId) ?: return@locked null
        if (!file.isFile) return@locked null
        val content = file.readText(Charsets.UTF_8)
        val (meta, body) = Frontmatter.split(content)
        val fallbackTime = file.lastModified()
        Note(
            id = file.name,
            title = VaultNames.titleFromNoteFile(file.name),
            body = body,
            createdAt = meta?.createdAt ?: fallbackTime,
            updatedAt = meta?.updatedAt ?: fallbackTime,
        )
    }

    suspend fun writeNote(
        courseId: String,
        noteId: String,
        body: String,
        now: Long = System.currentTimeMillis(),
    ): Note? = locked {
        val courseDir = findCourseDirectory(courseId) ?: return@locked null
        val file = safeNoteFile(courseDir, noteId) ?: return@locked null
        if (!file.isFile) return@locked null
        val existing = runCatching {
            Frontmatter.split(file.readText(Charsets.UTF_8)).first
        }.getOrNull()
        val created = existing?.createdAt ?: file.lastModified()
        val meta = NoteMeta(createdAt = created, updatedAt = maxOf(now, created))
        writeAtomic(file, Frontmatter.render(meta, body))
        Note(
            id = file.name,
            title = VaultNames.titleFromNoteFile(file.name),
            body = body,
            createdAt = meta.createdAt,
            updatedAt = meta.updatedAt,
        )
    }

    suspend fun deleteNote(courseId: String, noteId: String): Boolean = locked {
        val courseDir = findCourseDirectory(courseId) ?: return@locked false
        val file = safeNoteFile(courseDir, noteId) ?: return@locked false
        file.isFile && file.delete()
    }

    /**
     * Reads every note of every course for rebuilding the derived search index.
     * Markdown files stay the source of truth; the index can always be rebuilt from these.
     */
    suspend fun allNotes(): List<VaultNoteEntry> = locked {
        courseDirectories().flatMap { dir ->
            val json = runCatching {
                JSONObject(File(dir, COURSE_FILE).readText(Charsets.UTF_8))
            }.getOrNull()
            val courseName = json?.optString("name")?.takeIf { it.isNotBlank() } ?: dir.name
            val courseColor = CourseColor.fromKey(json?.optString("color"))
            val files = notesDir(dir).listFiles { file ->
                file.isFile && file.name.endsWith(VaultNames.NOTE_EXTENSION)
            }?.toList().orEmpty()
            files.mapNotNull { file ->
                runCatching {
                    val (meta, body) = Frontmatter.split(file.readText(Charsets.UTF_8))
                    val fallbackTime = file.lastModified()
                    VaultNoteEntry(
                        courseId = dir.name,
                        courseName = courseName,
                        courseColor = courseColor,
                        noteId = file.name,
                        title = VaultNames.titleFromNoteFile(file.name),
                        body = body,
                        updatedAt = meta?.updatedAt ?: fallbackTime,
                    )
                }.getOrNull()
            }
        }
    }

    /** Returns the assets folder of a course, creating it when it is missing. */
    suspend fun assetsDirectory(courseId: String): File? = locked {
        val dir = findCourseDirectory(courseId) ?: return@locked null
        assetsDir(dir).also { it.mkdirs() }
    }

    /**
     * Saves an image in the course assets folder and returns the relative markdown
     * path (`assets/img-<time>.jpg`). The file name is unique, so existing images are
     * never overwritten. Only jpg/jpeg/png/webp extensions are accepted.
     */
    suspend fun writeImageAsset(
        courseId: String,
        bytes: ByteArray,
        now: Long = System.currentTimeMillis(),
        extension: String = "jpg",
    ): String? = locked {
        if (bytes.isEmpty()) return@locked null
        val ext = extension.lowercase()
        if (ext !in IMAGE_EXTENSIONS) return@locked null
        val courseDir = findCourseDirectory(courseId) ?: return@locked null
        val dir = assetsDir(courseDir).also { it.mkdirs() }
        val fileName = uniqueName(dir, "img-$now", ".$ext")
        val file = safeChild(dir, fileName) ?: return@locked null
        writeBytesAtomic(file, bytes)
        "$ASSETS_DIR/$fileName"
    }

    /**
     * Saves a voice recording (AAC in an .m4a container) in the course assets folder
     * and returns its relative markdown path (`assets/voice-<time>.m4a`). The length
     * is kept in a small sidecar json next to the audio, so the markdown stays clean
     * and Obsidian-compatible (`![[assets/voice-....m4a]]`).
     */
    suspend fun writeVoiceAsset(
        courseId: String,
        bytes: ByteArray,
        durationMs: Long,
        now: Long = System.currentTimeMillis(),
    ): String? = locked {
        if (bytes.isEmpty()) return@locked null
        val courseDir = findCourseDirectory(courseId) ?: return@locked null
        val dir = assetsDir(courseDir).also { it.mkdirs() }
        val fileName = uniqueName(dir, "voice-$now", ".m4a")
        val file = safeChild(dir, fileName) ?: return@locked null
        writeBytesAtomic(file, bytes)
        val metaName = fileName.removeSuffix(".m4a") + ".json"
        val metaFile = safeChild(dir, metaName)
        if (metaFile != null) {
            val json = JSONObject()
                .put("durationMs", durationMs.coerceAtLeast(0L))
                .put("path", "$ASSETS_DIR/$fileName")
            runCatching { writeAtomic(metaFile, json.toString()) }
        }
        "$ASSETS_DIR/$fileName"
    }

    /** Reads an image from the course assets folder. Unsafe or missing paths return null. */
    suspend fun readAsset(courseId: String, relativePath: String): ByteArray? = locked {
        val courseDir = findCourseDirectory(courseId) ?: return@locked null
        val file = safeAssetFile(courseDir, relativePath) ?: return@locked null
        runCatching { file.readBytes() }.getOrNull()
    }

    /** Returns the file for an image reference like `assets/img-1.jpg`, or null. */
    suspend fun assetFile(courseId: String, relativePath: String): File? = locked {
        val courseDir = findCourseDirectory(courseId) ?: return@locked null
        safeAssetFile(courseDir, relativePath)
    }

    /** Returns the file for a voice reference like `assets/voice-1.m4a`, or null. */
    suspend fun voiceFile(courseId: String, relativePath: String): File? = locked {
        val courseDir = findCourseDirectory(courseId) ?: return@locked null
        safeAssetFile(courseDir, relativePath, AUDIO_EXTENSIONS)
    }

    /** Reads the saved voice length from its sidecar json; null when missing. */
    suspend fun readVoiceDurationMs(courseId: String, relativePath: String): Long? = locked {
        val courseDir = findCourseDirectory(courseId) ?: return@locked null
        val name = safeAssetName(relativePath, AUDIO_EXTENSIONS) ?: return@locked null
        val metaName = name.removeSuffix(".m4a") + ".json"
        val metaFile = safeChild(assetsDir(courseDir), metaName) ?: return@locked null
        if (!metaFile.isFile) return@locked null
        val json = runCatching { JSONObject(metaFile.readText(Charsets.UTF_8)) }.getOrNull()
            ?: return@locked null
        json.optLong("durationMs", 0L).takeIf { it > 0L }
    }

    /** Deletes a voice file and its sidecar json. Only safe audio paths in assets are accepted. */
    suspend fun deleteVoiceAsset(courseId: String, relativePath: String): Boolean = locked {
        val courseDir = findCourseDirectory(courseId) ?: return@locked false
        val dir = assetsDir(courseDir)
        val name = safeAssetName(relativePath, AUDIO_EXTENSIONS) ?: return@locked false
        val file = safeChild(dir, name) ?: return@locked false
        val deleted = file.isFile && file.delete()
        val meta = safeChild(dir, name.removeSuffix(".m4a") + ".json")
        if (meta != null && meta.isFile) meta.delete()
        deleted
    }

    private suspend fun <T> locked(block: () -> T): T =
        mutex.withLock { withContext(Dispatchers.IO) { block() } }

    private fun courseDirectories(): List<File> =
        coursesDir.listFiles { file -> file.isDirectory }?.toList().orEmpty()

    private fun findCourseDirectory(courseId: String): File? =
        safeChild(coursesDir, courseId)?.takeIf { it.isDirectory }

    private fun notesDir(courseDir: File) = File(courseDir, NOTES_DIR)

    private fun assetsDir(courseDir: File) = File(courseDir, ASSETS_DIR)

    /** Only plain child names are accepted; path separators and ".." are rejected. */
    private fun safeChild(dir: File, name: String): File? {
        if (name.isBlank() || name == "." || name == "..") return null
        if (name.contains('/') || name.contains('\\') || name.contains('\u0000')) return null
        val file = File(dir, name)
        if (file.name != name) return null
        val base = runCatching { dir.canonicalFile }.getOrNull() ?: return null
        val target = runCatching { file.canonicalFile }.getOrNull() ?: return null
        return if (target.parentFile == base) target else null
    }

    private fun safeNoteFile(courseDir: File, noteId: String): File? {
        val file = safeChild(notesDir(courseDir), noteId) ?: return null
        return file.takeIf { it.name.endsWith(VaultNames.NOTE_EXTENSION) }
    }

    private fun safeAssetFile(
        courseDir: File,
        relativePath: String,
        extensions: Set<String> = IMAGE_EXTENSIONS,
    ): File? {
        val name = safeAssetName(relativePath, extensions) ?: return null
        val file = safeChild(assetsDir(courseDir), name) ?: return null
        return file.takeIf { it.isFile }
    }

    /** Returns the plain file name of a safe `assets/<name>` reference with an allowed extension. */
    private fun safeAssetName(relativePath: String, extensions: Set<String>): String? {
        val prefix = "$ASSETS_DIR/"
        if (!relativePath.startsWith(prefix)) return null
        val name = relativePath.removePrefix(prefix)
        if (name.isEmpty() || name.contains('/') || name.contains('\\') || name.startsWith('.')) return null
        if (name.contains("..")) return null
        if (name.substringAfterLast('.', "").lowercase() !in extensions) return null
        return name
    }

    private fun readCourse(dir: File): Course? {
        if (!dir.isDirectory) return null
        val json = runCatching {
            JSONObject(File(dir, COURSE_FILE).readText(Charsets.UTF_8))
        }.getOrNull()
        val notes = readNoteSummaries(dir)
        return Course(
            id = dir.name,
            name = json?.optString("name")?.takeIf { it.isNotBlank() } ?: dir.name,
            color = CourseColor.fromKey(json?.optString("color")),
            createdAt = json?.optLong("createdAt")?.takeIf { it > 0L } ?: dir.lastModified(),
            noteCount = notes.size,
            lastEditedAt = notes.maxOfOrNull { it.updatedAt },
        )
    }

    private fun readNoteSummaries(courseDir: File): List<NoteSummary> {
        val dir = notesDir(courseDir)
        val files = dir.listFiles { file -> file.isFile && file.name.endsWith(VaultNames.NOTE_EXTENSION) }
            ?.toList()
            .orEmpty()
        return files.mapNotNull { file ->
            runCatching {
                val (meta, body) = Frontmatter.split(file.readText(Charsets.UTF_8))
                val fallbackTime = file.lastModified()
                NoteSummary(
                    id = file.name,
                    title = VaultNames.titleFromNoteFile(file.name),
                    createdAt = meta?.createdAt ?: fallbackTime,
                    updatedAt = meta?.updatedAt ?: fallbackTime,
                    snippet = snippetOf(body),
                )
            }.getOrNull()
        }.sortedWith(Comparator { a, b ->
            val byTime = b.updatedAt.compareTo(a.updatedAt)
            if (byTime != 0) byTime else collator.compare(a.title, b.title)
        })
    }

    private fun snippetOf(body: String): String =
        body.lineSequence()
            .map { line -> line.trim() }
            .filter { line ->
                line.isNotEmpty() && !line.startsWith("#") &&
                    !line.startsWith("```") && !line.startsWith("|") &&
                    !line.startsWith("![") && !line.startsWith("![[") && !line.startsWith("$$")
            }
            .map { line -> line.trimStart('>', '-', '*', '+', ' ').trim() }
            .firstOrNull { line -> line.isNotEmpty() }
            ?.replace(Regex("\\s+"), " ")
            ?.take(SNIPPET_LENGTH)
            .orEmpty()

    private fun uniqueName(dir: File, base: String, extension: String = ""): String {
        fun candidate(index: Int) = if (index == 1) "$base$extension" else "$base-$index$extension"
        var index = 1
        while (File(dir, candidate(index)).exists() && index < 10_000) index++
        return candidate(index)
    }

    /** Writes a temp file in the same folder, syncs it, and renames it over [target]. */
    private fun writeAtomic(target: File, text: String) =
        writeBytesAtomic(target, text.toByteArray(Charsets.UTF_8))

    private fun writeBytesAtomic(target: File, bytes: ByteArray) {
        val parent = target.parentFile ?: return
        if (!parent.exists()) parent.mkdirs()
        val tmp = File(parent, ".${target.name}.tmp")
        FileOutputStream(tmp).use { out ->
            out.write(bytes)
            out.flush()
            runCatching { out.fd.sync() }
        }
        if (!tmp.renameTo(target)) {
            FileOutputStream(target).use { it.write(bytes) }
            tmp.delete()
        }
    }

    companion object {
        const val COURSE_FILE = "course.json"
        const val NOTES_DIR = "notes"
        const val ASSETS_DIR = "assets"
        private const val SNIPPET_LENGTH = 96
        private val IMAGE_EXTENSIONS = setOf("jpg", "jpeg", "png", "webp")
        private val AUDIO_EXTENSIONS = setOf("m4a")
    }
}
