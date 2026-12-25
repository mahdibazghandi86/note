package ir.vandad.note.export

/** File formats the app can create. Both are made fully on the device. */
enum class ExportFormat(val extension: String, val mimeType: String) {
    PDF("pdf", "application/pdf"),
    DOCX(
        "docx",
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document",
    ),
}

/** A styled piece of text inside one paragraph, heading, list item or table cell. */
sealed interface ExportInline {
    data class Text(
        val text: String,
        val bold: Boolean = false,
        val italic: Boolean = false,
        val code: Boolean = false,
        val strike: Boolean = false,
        val link: Boolean = false,
    ) : ExportInline

    data class Math(val latex: String) : ExportInline
}

/** Marker of a list item. */
enum class ListMarkerKind { BULLET, NUMBER, CHECKED, UNCHECKED }

data class ExportListItem(
    val marker: ListMarkerKind,
    val inlines: List<ExportInline>,
    val number: Int = 0,
)

/** One top-level block of a note in the shared export model. */
sealed interface ExportBlock {
    data class Heading(val level: Int, val inlines: List<ExportInline>) : ExportBlock
    data class Paragraph(val inlines: List<ExportInline>) : ExportBlock
    data class Quote(val paragraphs: List<List<ExportInline>>) : ExportBlock
    data class Code(val code: String, val language: String? = null) : ExportBlock
    data class Math(val latex: String) : ExportBlock
    data class Table(
        val header: List<List<ExportInline>>,
        val rows: List<List<List<ExportInline>>>,
    ) : ExportBlock
    data class ListBlock(val items: List<ExportListItem>) : ExportBlock
    data class Image(val alt: String, val path: String) : ExportBlock

    /** A voice recording placeholder. The export only shows the word "ویس". */
    data object Voice : ExportBlock
    data object Rule : ExportBlock
}

/** One note ready to export. */
data class ExportNote(
    val id: String,
    val title: String,
    val blocks: List<ExportBlock>,
)

/** One export job: a course and the selected notes in display order. */
data class ExportDocument(
    val courseName: String,
    val notes: List<ExportNote>,
)

/** Plain text of one inline list, used for headings, titles and simple paragraphs. */
fun List<ExportInline>.plainText(): String = joinToString(separator = "") { inline ->
    when (inline) {
        is ExportInline.Text -> inline.text
        is ExportInline.Math -> inline.latex
    }
}

/** True when the inlines carry any style or formula that needs rich rendering. */
fun List<ExportInline>.hasRichContent(): Boolean = any { inline ->
    when (inline) {
        is ExportInline.Math -> true
        is ExportInline.Text -> inline.bold || inline.italic || inline.code || inline.strike || inline.link
    }
}

/** True when the inlines contain at least one inline formula. */
fun List<ExportInline>.hasMath(): Boolean = any { it is ExportInline.Math }
