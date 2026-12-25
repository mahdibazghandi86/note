package ir.vandad.note.export

import android.content.ClipData
import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import ir.vandad.note.R
import ir.vandad.note.data.vault.VaultStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** A finished export file in the app cache, ready to share or save with SAF. */
data class ExportedFile(
    val file: File,
    val displayName: String,
    val format: ExportFormat,
    val sizeBytes: Long,
    val noteCount: Int,
    val noteTitles: List<String>,
)

/** Reads selected notes, builds their PDF or DOCX fully offline and stores it in cache. */
class NoteExportService(
    context: Context,
    private val vault: VaultStore,
    private val formulaRenderer: FormulaRenderer = RaTeXFormulaRenderer(context),
    private val fontsProvider: (Context) -> ExportFonts = { ExportFonts(it) },
) {
    private val appContext = context.applicationContext

    suspend fun export(
        courseId: String,
        courseName: String,
        noteIds: List<String>,
        format: ExportFormat,
    ): ExportedFile = withContext(Dispatchers.IO) {
        require(noteIds.isNotEmpty()) { "No notes selected" }
        val notes = noteIds.mapNotNull { noteId -> vault.readNote(courseId, noteId) }
        require(notes.isNotEmpty()) { "Selected notes were not found" }
        val exportNotes = notes.map { note ->
            ExportNote(
                id = note.id,
                title = note.title,
                blocks = parseExportBlocks(note.body),
            )
        }
        val assets = mutableMapOf<String, ByteArray>()
        val paths = exportNotes.flatMap { note ->
            note.blocks.filterIsInstance<ExportBlock.Image>().map { it.path }
        }.distinct()
        for (path in paths) {
            vault.readAsset(courseId, path)?.let { bytes -> assets[path] = bytes }
        }
        val document = ExportDocument(courseName = courseName, notes = exportNotes)
        val fonts = fontsProvider(appContext)
        val bytes = when (format) {
            ExportFormat.PDF -> PdfExporter(fonts, formulaRenderer).build(document, assets)
            ExportFormat.DOCX -> DocxExporter(fonts, formulaRenderer).build(document, assets)
        }
        val exportsRoot = File(appContext.cacheDir, EXPORTS_DIR)
        exportsRoot.listFiles()?.forEach { old -> runCatching { old.deleteRecursively() } }
        val workDir = File(exportsRoot, System.currentTimeMillis().toString()).apply { mkdirs() }
        val displayName = buildDisplayName(courseName, exportNotes, format)
        val file = File(workDir, displayName)
        file.writeBytes(bytes)
        ExportedFile(
            file = file,
            displayName = displayName,
            format = format,
            sizeBytes = bytes.size.toLong(),
            noteCount = exportNotes.size,
            noteTitles = exportNotes.map { it.title },
        )
    }

    /** Copies the finished file into the Uri returned by the system file picker (SAF). */
    suspend fun saveTo(exported: ExportedFile, uri: android.net.Uri): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            val out = appContext.contentResolver.openOutputStream(uri, "w")
                ?: error("Could not open the selected file")
            out.use { output ->
                exported.file.inputStream().use { input -> input.copyTo(output) }
                output.flush()
            }
        }.isSuccess
    }

    private fun buildDisplayName(courseName: String, notes: List<ExportNote>, format: ExportFormat): String {
        val base = if (notes.size == 1) {
            "${courseName.trim()} - ${notes.first().title.trim()}"
        } else {
            "${courseName.trim()} - جزوه‌ها"
        }
        val safe = sanitizeFileName(base).ifBlank { "جزوه" }
        return "$safe.${format.extension}"
    }

    private fun sanitizeFileName(value: String): String {
        val cleaned = value.map { ch ->
            when {
                ch in "\\/:*?\"<>|" -> ' '
                ch.code < 0x20 -> ' '
                else -> ch
            }
        }.joinToString("")
        return cleaned.trim().trimEnd('.').replace(Regex("\\s+"), " ").take(80).trim()
    }

    companion object {
        const val EXPORTS_DIR = "exports"
        const val FILE_PROVIDER_SUFFIX = ".fileprovider"
    }
}

/** Shares an exported file through the system share sheet using a FileProvider URI. */
fun shareExportedFile(context: Context, exported: ExportedFile) {
    val uri = FileProvider.getUriForFile(
        context,
        context.packageName + NoteExportService.FILE_PROVIDER_SUFFIX,
        exported.file,
    )
    val send = Intent(Intent.ACTION_SEND).apply {
        type = exported.format.mimeType
        putExtra(Intent.EXTRA_STREAM, uri)
        putExtra(Intent.EXTRA_SUBJECT, exported.displayName)
        clipData = ClipData.newRawUri(exported.displayName, uri)
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    val chooser = Intent.createChooser(send, context.getString(R.string.export_share_title)).apply {
        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }
    if (context !is android.app.Activity) {
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    context.startActivity(chooser)
}
