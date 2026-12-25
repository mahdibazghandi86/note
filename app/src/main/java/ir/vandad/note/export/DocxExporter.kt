package ir.vandad.note.export

import ir.vandad.note.ui.editor.hasPersianLetters
import java.io.ByteArrayOutputStream
import java.util.Locale
import java.util.UUID
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlin.math.roundToLong

private const val W_NS = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
private const val R_NS = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
private const val WP_NS = "http://schemas.openxmlformats.org/drawingml/2006/wordprocessingDrawing"
private const val A_NS = "http://schemas.openxmlformats.org/drawingml/2006/main"
private const val PIC_NS = "http://schemas.openxmlformats.org/drawingml/2006/picture"
private const val REL_NS = "http://schemas.openxmlformats.org/package/2006/relationships"
private const val OFFICE_REL_NS = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"

private const val EMU_PER_POINT = 12_700L
private const val EMU_PER_PIXEL_96DPI = 9_525L
private const val DOCX_PAGE_WIDTH_TWIPS = 11_906
private const val DOCX_PAGE_HEIGHT_TWIPS = 16_838
private const val DOCX_MARGIN_TWIPS = 1_134
private const val DOCX_CONTENT_TWIPS = DOCX_PAGE_WIDTH_TWIPS - DOCX_MARGIN_TWIPS * 2
private const val DOCX_MAX_IMAGE_WIDTH_EMU = 5_900_000L
private const val DOCX_MAX_IMAGE_HEIGHT_EMU = 6_700_000L
private const val DOCX_MAX_FORMULA_WIDTH_EMU = 5_800_000L
private const val DOCX_MAX_FORMULA_HEIGHT_EMU = 4_000_000L

private data class RunStyle(
    val faceAscii: String = "Vazirmatn",
    val faceCs: String = "Vazirmatn",
    val bold: Boolean = false,
    val italic: Boolean = false,
    val strike: Boolean = false,
    val underline: Boolean = false,
    val color: String = "171717",
    val sizeHalf: Int = 22,
    val rtl: Boolean = true,
    val shading: String? = null,
)

private data class MediaRef(val relId: String, val fileName: String)

private data class DocxMedia(val relId: String, val target: String, val bytes: ByteArray)

/** Builds a real OOXML .docx package with RTL Vazirmatn text, images and formulas. */
class DocxExporter(
    private val fonts: ExportFonts,
    private val formulaRenderer: FormulaRenderer,
) {
    fun build(document: ExportDocument, assets: Map<String, ByteArray>): ByteArray =
        DocxBuilder(fonts, formulaRenderer, assets).build(document)
}

private class DocxBuilder(
    private val fonts: ExportFonts,
    private val formulaRenderer: FormulaRenderer,
    private val assets: Map<String, ByteArray>,
) {
    private val body = StringBuilder()
    private val media = mutableListOf<DocxMedia>()
    private var mediaCounter = 0
    private var docPrCounter = 0

    fun build(document: ExportDocument): ByteArray {
        for ((index, note) in document.notes.withIndex()) {
            if (index > 0) appendPageBreak()
            emitNote(document.courseName, note)
        }
        val documentXml = buildDocumentXml()
        val stylesXml = buildStylesXml()
        val settingsXml = buildSettingsXml()
        val coreXml = buildCoreXml(document.courseName)
        val appXml = buildAppXml()
        val fontRegularKey = guidKey()
        val fontBoldKey = guidKey()
        val fontRegularBytes = obfuscateFont(fonts.regularBytes, fontRegularKey)
        val fontBoldBytes = obfuscateFont(fonts.boldBytes, fontBoldKey)
        val fontTableXml = buildFontTableXml(fontRegularKey, fontBoldKey)
        val fontTableRels = buildRelationships(
            listOf(
                Triple("rId1", "$OFFICE_REL_NS/font", "fonts/font1.odttf"),
                Triple("rId2", "$OFFICE_REL_NS/font", "fonts/font2.odttf"),
            ),
        )
        val documentRels = buildString {
            append("<Relationships xmlns=\"$REL_NS\">")
            append(relXml("rIdStyles", "$OFFICE_REL_NS/styles", "styles.xml"))
            append(relXml("rIdSettings", "$OFFICE_REL_NS/settings", "settings.xml"))
            append(relXml("rIdFontTable", "$OFFICE_REL_NS/fontTable", "fontTable.xml"))
            for (item in media) {
                append(relXml(item.relId, "$OFFICE_REL_NS/image", item.target))
            }
            append("</Relationships>")
        }
        val rootRels = buildString {
            append("<Relationships xmlns=\"$REL_NS\">")
            append(relXml("rId1", "$OFFICE_REL_NS/officeDocument", "word/document.xml"))
            append(relXml("rId2", "http://schemas.openxmlformats.org/package/2006/relationships/metadata/core-properties", "docProps/core.xml"))
            append(relXml("rId3", "$OFFICE_REL_NS/extended-properties", "docProps/app.xml"))
            append("</Relationships>")
        }
        val contentTypes = buildContentTypesXml()

        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            fun put(name: String, bytes: ByteArray) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(bytes)
                zip.closeEntry()
            }
            fun put(name: String, xml: String) = put(name, xml.toByteArray(Charsets.UTF_8))
            put("[Content_Types].xml", contentTypes)
            put("_rels/.rels", rootRels)
            put("docProps/core.xml", coreXml)
            put("docProps/app.xml", appXml)
            put("word/document.xml", documentXml)
            put("word/styles.xml", stylesXml)
            put("word/settings.xml", settingsXml)
            put("word/fontTable.xml", fontTableXml)
            put("word/_rels/document.xml.rels", documentRels)
            put("word/_rels/fontTable.xml.rels", fontTableRels)
            put("word/fonts/font1.odttf", fontRegularBytes)
            put("word/fonts/font2.odttf", fontBoldBytes)
            for (item in media) {
                put("word/${item.target}", item.bytes)
            }
        }
        return out.toByteArray()
    }

    private fun appendPageBreak() {
        body.append("<w:p><w:pPr><w:spacing w:before=\"0\" w:after=\"0\"/></w:pPr><w:r><w:br w:type=\"page\"/></w:r></w:p>")
    }

    private fun emitNote(courseName: String, note: ExportNote) {
        if (courseName.isNotBlank()) {
            val rtl = hasPersianLetters(courseName)
            val runs = runXml(
                courseName.trim(),
                RunStyle(
                    faceAscii = "Vazirmatn",
                    faceCs = "Vazirmatn",
                    color = "57606A",
                    sizeHalf = 18,
                    rtl = rtl,
                ),
            )
            body.append(
                paragraphXml(
                    content = runs,
                    align = if (rtl) "right" else "left",
                    bidi = rtl,
                    spacingBefore = 0,
                    spacingAfter = 40,
                    line = 240,
                ),
            )
        }
        if (note.title.isNotBlank()) {
            val title = note.title.trim()
            val rtl = hasPersianLetters(title)
            val runs = runXml(
                title,
                RunStyle(
                    bold = true,
                    color = "171717",
                    sizeHalf = 36,
                    rtl = rtl,
                ),
            )
            body.append(
                paragraphXml(
                    content = runs,
                    styleId = "Heading1",
                    align = if (rtl) "right" else "left",
                    bidi = rtl,
                    spacingBefore = 120,
                    spacingAfter = 160,
                    line = 420,
                    keepNext = true,
                ),
            )
        }
        if (note.blocks.isEmpty()) {
            val runs = runXml("این جزوه خالی است.", RunStyle(color = "6B7280", sizeHalf = 22, rtl = true))
            body.append(paragraphXml(runs, align = "right", bidi = true))
            return
        }
        for (block in note.blocks) emitBlock(block)
    }

    private fun emitBlock(block: ExportBlock) {
        when (block) {
            is ExportBlock.Heading -> emitHeading(block)
            is ExportBlock.Paragraph -> emitParagraph(block.inlines)
            is ExportBlock.Quote -> emitQuote(block)
            is ExportBlock.Code -> emitCode(block)
            is ExportBlock.Math -> emitMathBlock(block.latex)
            is ExportBlock.Table -> emitTable(block)
            is ExportBlock.ListBlock -> emitList(block)
            is ExportBlock.Image -> emitImage(block)
            is ExportBlock.Voice -> emitVoice()
            is ExportBlock.Rule -> emitRule()
        }
    }

    private fun emitHeading(block: ExportBlock.Heading) {
        val level = block.level.coerceIn(1, 6)
        val sizeHalf = when (level) {
            1 -> 36
            2 -> 32
            3 -> 28
            4 -> 25
            5 -> 23
            else -> 22
        }
        val base = RunStyle(
            bold = true,
            color = if (level >= 5) "57606A" else "171717",
            sizeHalf = sizeHalf,
            rtl = true,
        )
        val runs = emitInlineRuns(block.inlines, base)
        val plain = block.inlines.plainText()
        val rtl = hasPersianLetters(plain)
        body.append(
            paragraphXml(
                content = runs,
                styleId = "Heading$level",
                align = if (rtl) "right" else "left",
                bidi = rtl,
                spacingBefore = if (level <= 2) 260 else 180,
                spacingAfter = if (level <= 2) 100 else 70,
                line = when (level) {
                    1 -> 460
                    2 -> 420
                    3 -> 380
                    else -> 340
                },
                keepNext = true,
            ),
        )
    }

    private fun emitParagraph(inlines: List<ExportInline>) {
        if (inlines.plainText().isBlank()) return
        val plain = inlines.plainText()
        val rtl = hasPersianLetters(plain) || detectMostlyRtl(plain)
        val runs = emitInlineRuns(inlines, RunStyle(rtl = rtl))
        body.append(paragraphXml(runs, align = if (rtl) "right" else "left", bidi = rtl))
    }

    private fun emitQuote(block: ExportBlock.Quote) {
        for (paragraph in block.paragraphs) {
            if (paragraph.plainText().isBlank()) continue
            val runs = emitInlineRuns(
                paragraph,
                RunStyle(color = "404040", sizeHalf = 22, rtl = true),
            )
            body.append(
                paragraphXml(
                    content = runs,
                    styleId = "Quote",
                    align = "right",
                    bidi = true,
                    spacingBefore = 60,
                    spacingAfter = 60,
                    indentXml = "<w:ind w:right=\"300\" w:left=\"0\"/>",
                    shading = "F6F8FA",
                    borderXml = "<w:pBdr><w:right w:val=\"single\" w:sz=\"18\" w:space=\"8\" w:color=\"94A3B8\"/></w:pBdr>",
                ),
            )
        }
    }

    private fun emitCode(block: ExportBlock.Code) {
        val lines = block.code.replace("\t", "    ").trim('\n').split("\n")
        if (lines.isEmpty() || lines.all { it.isEmpty() }) return
        for ((index, line) in lines.withIndex()) {
            val first = index == 0
            val last = index == lines.lastIndex
            val runs = if (line.isEmpty()) {
                runXml(" ", RunStyle(faceAscii = "Consolas", faceCs = "Vazirmatn", sizeHalf = 19, color = "24292F", rtl = false))
            } else {
                runXml(
                    line,
                    RunStyle(
                        faceAscii = "Consolas",
                        faceCs = "Vazirmatn",
                        sizeHalf = 19,
                        color = "24292F",
                        rtl = hasPersianLetters(line),
                    ),
                )
            }
            body.append(
                paragraphXml(
                    content = runs,
                    styleId = "CodeBlock",
                    align = "left",
                    bidi = false,
                    spacingBefore = if (first) 100 else 0,
                    spacingAfter = if (last) 140 else 0,
                    line = 250,
                    indentXml = "<w:ind w:left=\"160\" w:right=\"160\"/>",
                    shading = "F6F8FA",
                ),
            )
        }
    }

    private fun emitMathBlock(latex: String) {
        val formula = formulaRenderer.render(latex, displayMode = true)
        if (formula == null) {
            val runs = runXml(latex, RunStyle(faceAscii = "Consolas", faceCs = "Vazirmatn", sizeHalf = 20, rtl = false))
            body.append(paragraphXml(runs, align = "center", bidi = false, spacingBefore = 100, spacingAfter = 120))
            return
        }
        var cx = (formula.naturalWidthDp * EMU_PER_POINT).roundToLong().coerceAtLeast(1L)
        var cy = (formula.naturalHeightDp * EMU_PER_POINT).roundToLong().coerceAtLeast(1L)
        if (cx > DOCX_MAX_FORMULA_WIDTH_EMU) {
            val scale = DOCX_MAX_FORMULA_WIDTH_EMU.toDouble() / cx
            cx = (cx * scale).roundToLong()
            cy = (cy * scale).roundToLong()
        }
        if (cy > DOCX_MAX_FORMULA_HEIGHT_EMU) {
            val scale = DOCX_MAX_FORMULA_HEIGHT_EMU.toDouble() / cy
            cx = (cx * scale).roundToLong()
            cy = (cy * scale).roundToLong()
        }
        val ref = addMedia(formula.png, "png")
        val drawing = inlineDrawingXml(
            relId = ref.relId,
            cx = cx,
            cy = cy,
            docPrId = nextDocPrId(),
            name = "Formula",
            description = latex,
        )
        val runs = "<w:r>$drawing</w:r>"
        body.append(
            paragraphXml(
                content = runs,
                align = "center",
                bidi = false,
                spacingBefore = 100,
                spacingAfter = 120,
                line = 240,
            ),
        )
    }

    private fun emitTable(block: ExportBlock.Table) {
        val columns = maxOf(block.header.size, block.rows.maxOfOrNull { it.size } ?: 0)
        if (columns <= 0) return
        val columnWidth = DOCX_CONTENT_TWIPS / columns
        val table = StringBuilder()
        table.append("<w:tbl><w:tblPr>")
        table.append("<w:tblW w:w=\"$DOCX_CONTENT_TWIPS\" w:type=\"dxa\"/>")
        table.append("<w:bidiVisual/>")
        table.append("<w:tblBorders>")
        for (edge in listOf("top", "left", "bottom", "right", "insideH", "insideV")) {
            table.append("<w:$edge w:val=\"single\" w:sz=\"4\" w:space=\"0\" w:color=\"CBD5E1\"/>")
        }
        table.append("</w:tblBorders>")
        table.append("<w:tblLayout w:type=\"fixed\"/>")
        table.append("<w:tblCellMar><w:top w:w=\"80\" w:type=\"dxa\"/><w:left w:w=\"100\" w:type=\"dxa\"/><w:bottom w:w=\"80\" w:type=\"dxa\"/><w:right w:w=\"100\" w:type=\"dxa\"/></w:tblCellMar>")
        table.append("</w:tblPr>")
        table.append("<w:tblGrid>")
        repeat(columns) { table.append("<w:gridCol w:w=\"$columnWidth\"/>") }
        table.append("</w:tblGrid>")
        table.append(tableRowXml(padCells(block.header, columns), isHeader = true, columnWidth = columnWidth, rowIndex = 0))
        for ((index, row) in block.rows.withIndex()) {
            table.append(tableRowXml(padCells(row, columns), isHeader = false, columnWidth = columnWidth, rowIndex = index))
        }
        table.append("</w:tbl>")
        body.append(table)
        body.append("<w:p><w:pPr><w:spacing w:before=\"0\" w:after=\"80\" w:line=\"120\" w:lineRule=\"auto\"/></w:pPr></w:p>")
    }

    private fun padCells(row: List<List<ExportInline>>, columns: Int): List<List<ExportInline>> =
        if (row.size >= columns) row.take(columns) else row + List(columns - row.size) { emptyList() }

    private fun tableRowXml(
        cells: List<List<ExportInline>>,
        isHeader: Boolean,
        columnWidth: Int,
        rowIndex: Int,
    ): String = buildString {
        append("<w:tr>")
        if (isHeader) append("<w:trPr><w:tblHeader/></w:trPr>")
        val fill = when {
            isHeader -> "EEF2F7"
            rowIndex % 2 == 1 -> "F8FAFC"
            else -> "FFFFFF"
        }
        val baseStyle = RunStyle(
            bold = isHeader,
            color = "171717",
            sizeHalf = 20,
            rtl = true,
        )
        for (cell in cells) {
            val runs = emitInlineRuns(cell, baseStyle).ifBlank {
                "<w:r><w:rPr><w:rFonts w:ascii=\"Vazirmatn\" w:hAnsi=\"Vazirmatn\" w:cs=\"Vazirmatn\"/><w:sz w:val=\"20\"/><w:szCs w:val=\"20\"/></w:rPr><w:t xml:space=\"preserve\"> </w:t></w:r>"
            }
            append("<w:tc><w:tcPr><w:tcW w:w=\"$columnWidth\" w:type=\"dxa\"/>")
            append("<w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"$fill\"/>")
            append("<w:vAlign w:val=\"top\"/></w:tcPr>")
            append("<w:p><w:pPr><w:bidi/><w:spacing w:before=\"20\" w:after=\"20\" w:line=\"260\" w:lineRule=\"auto\"/><w:jc w:val=\"right\"/></w:pPr>")
            append(runs)
            append("</w:p></w:tc>")
        }
        append("</w:tr>")
    }

    private fun emitList(block: ExportBlock.ListBlock) {
        for (item in block.items) {
            val marker = buildString {
                when (item.marker) {
                    ListMarkerKind.BULLET -> append(
                        runXml(
                            "• ",
                            RunStyle(faceAscii = "Vazirmatn", faceCs = "Vazirmatn", sizeHalf = 22, color = "57606A", rtl = true),
                        ),
                    )
                    ListMarkerKind.NUMBER -> append(
                        runXml(
                            persianDigits(item.number.coerceAtLeast(1)) + ". ",
                            RunStyle(faceAscii = "Vazirmatn", faceCs = "Vazirmatn", sizeHalf = 22, color = "57606A", rtl = true),
                        ),
                    )
                    ListMarkerKind.CHECKED, ListMarkerKind.UNCHECKED -> {
                        val symbol = if (item.marker == ListMarkerKind.CHECKED) "☑" else "☐"
                        append(
                            runXml(
                                symbol,
                                RunStyle(
                                    faceAscii = "Segoe UI Symbol",
                                    faceCs = "Segoe UI Symbol",
                                    sizeHalf = 24,
                                    color = "171717",
                                    rtl = false,
                                ),
                            ),
                        )
                        append(
                            runXml(
                                " ",
                                RunStyle(faceAscii = "Vazirmatn", faceCs = "Vazirmatn", sizeHalf = 22, rtl = true),
                            ),
                        )
                    }
                }
            }
            val runs = marker + emitInlineRuns(item.inlines, RunStyle(rtl = true))
            body.append(
                paragraphXml(
                    content = runs,
                    align = "right",
                    bidi = true,
                    spacingBefore = 0,
                    spacingAfter = 50,
                    line = 340,
                    indentXml = "<w:ind w:right=\"360\" w:hanging=\"240\"/>",
                ),
            )
        }
        body.append("<w:p><w:pPr><w:spacing w:before=\"0\" w:after=\"60\" w:line=\"120\" w:lineRule=\"auto\"/></w:pPr></w:p>")
    }

    private fun emitImage(block: ExportBlock.Image) {
        val bytes = assets[block.path]
        val prepared = bytes?.let { prepareDocxImage(it, block.path) }
        if (prepared == null) {
            val runs = runXml("عکس پیدا نشد", RunStyle(color = "6B7280", sizeHalf = 21, rtl = true))
            body.append(paragraphXml(runs, align = "right", bidi = true, spacingBefore = 60, spacingAfter = 100))
            return
        }
        val naturalWidth = prepared.widthPx * EMU_PER_PIXEL_96DPI.toDouble()
        val naturalHeight = prepared.heightPx * EMU_PER_PIXEL_96DPI.toDouble()
        val scale = minOf(
            1.0,
            DOCX_MAX_IMAGE_WIDTH_EMU / naturalWidth,
            DOCX_MAX_IMAGE_HEIGHT_EMU / naturalHeight,
        )
        val cx = (naturalWidth * scale).roundToLong().coerceAtLeast(1L)
        val cy = (naturalHeight * scale).roundToLong().coerceAtLeast(1L)
        val ref = addMedia(prepared.bytes, prepared.extension)
        val drawing = inlineDrawingXml(
            relId = ref.relId,
            cx = cx,
            cy = cy,
            docPrId = nextDocPrId(),
            name = "Picture",
            description = block.alt,
        )
        body.append(
            paragraphXml(
                content = "<w:r>$drawing</w:r>",
                align = "center",
                bidi = false,
                spacingBefore = 80,
                spacingAfter = 100,
                line = 240,
            ),
        )
    }

    private fun emitVoice() {
        val runs = runXml("ویس", RunStyle(color = "6B7280", sizeHalf = 22, rtl = true))
        body.append(paragraphXml(runs, align = "right", bidi = true, spacingBefore = 0, spacingAfter = 120))
    }

    private fun emitRule() {
        body.append(
            paragraphXml(
                content = "",
                align = "left",
                bidi = false,
                spacingBefore = 100,
                spacingAfter = 140,
                line = 60,
                borderXml = "<w:pBdr><w:bottom w:val=\"single\" w:sz=\"6\" w:space=\"1\" w:color=\"D4D4D4\"/></w:pBdr>",
            ),
        )
    }

    private fun emitInlineRuns(inlines: List<ExportInline>, base: RunStyle): String = buildString {
        for (inline in inlines) {
            when (inline) {
                is ExportInline.Text -> {
                    if (inline.text.isEmpty()) continue
                    val faceAscii = if (inline.code) "Consolas" else base.faceAscii
                    val faceCs = if (inline.code) "Vazirmatn" else base.faceCs
                    val sizeHalf = if (inline.code) (base.sizeHalf - 2).coerceAtLeast(18) else base.sizeHalf
                    val color = when {
                        inline.link -> "0969DA"
                        inline.code -> "0F172A"
                        else -> base.color
                    }
                    val shading = if (inline.code) "EEF2F7" else base.shading
                    val rtl = hasPersianLetters(inline.text) ||
                        (base.rtl && inline.text.any { it in '\u0600'..'\u06FF' })
                    append(
                        runXml(
                            inline.text,
                            RunStyle(
                                faceAscii = faceAscii,
                                faceCs = faceCs,
                                bold = base.bold || inline.bold,
                                italic = base.italic || inline.italic,
                                strike = base.strike || inline.strike,
                                underline = base.underline || inline.link,
                                color = color,
                                sizeHalf = sizeHalf,
                                rtl = rtl,
                                shading = shading,
                            ),
                        ),
                    )
                }
                is ExportInline.Math -> {
                    val formula = formulaRenderer.render(inline.latex, displayMode = false)
                    if (formula == null) {
                        append(runXml(inline.latex, base.copy(faceAscii = "Consolas", faceCs = "Vazirmatn", rtl = false)))
                    } else {
                        var cx = (formula.naturalWidthDp * EMU_PER_POINT).roundToLong().coerceAtLeast(1L)
                        var cy = (formula.naturalHeightDp * EMU_PER_POINT).roundToLong().coerceAtLeast(1L)
                        if (cx > DOCX_MAX_FORMULA_WIDTH_EMU) {
                            val scale = DOCX_MAX_FORMULA_WIDTH_EMU.toDouble() / cx
                            cx = (cx * scale).roundToLong()
                            cy = (cy * scale).roundToLong()
                        }
                        if (cy > DOCX_MAX_FORMULA_HEIGHT_EMU) {
                            val scale = DOCX_MAX_FORMULA_HEIGHT_EMU.toDouble() / cy
                            cx = (cx * scale).roundToLong()
                            cy = (cy * scale).roundToLong()
                        }
                        val ref = addMedia(formula.png, "png")
                        val drawing = inlineDrawingXml(
                            relId = ref.relId,
                            cx = cx,
                            cy = cy,
                            docPrId = nextDocPrId(),
                            name = "Formula",
                            description = inline.latex,
                        )
                        append("<w:r>$drawing</w:r>")
                    }
                }
            }
        }
    }

    private fun paragraphXml(
        content: String,
        styleId: String? = null,
        align: String = "right",
        bidi: Boolean = true,
        spacingBefore: Int? = null,
        spacingAfter: Int? = null,
        line: Int? = null,
        indentXml: String? = null,
        shading: String? = null,
        borderXml: String? = null,
        keepNext: Boolean = false,
    ): String = buildString {
        append("<w:p><w:pPr>")
        if (styleId != null) append("<w:pStyle w:val=\"$styleId\"/>")
        if (keepNext) append("<w:keepNext/>")
        if (borderXml != null) append(borderXml)
        if (shading != null) append("<w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"$shading\"/>")
        if (bidi) append("<w:bidi/>")
        if (spacingBefore != null || spacingAfter != null || line != null) {
            append("<w:spacing")
            if (spacingBefore != null) append(" w:before=\"$spacingBefore\"")
            if (spacingAfter != null) append(" w:after=\"$spacingAfter\"")
            if (line != null) {
                append(" w:line=\"$line\" w:lineRule=\"auto\"")
            }
            append("/>")
        }
        if (indentXml != null) append(indentXml)
        append("<w:jc w:val=\"$align\"/>")
        append("</w:pPr>")
        append(content)
        append("</w:p>")
    }

    private fun runXml(text: String, style: RunStyle): String {
        if (text.isEmpty()) return ""
        val props = runPropsXml(style)
        val out = StringBuilder()
        val parts = text.split("\n")
        for ((index, part) in parts.withIndex()) {
            if (index > 0) out.append("<w:r><w:br/></w:r>")
            if (part.isNotEmpty() || parts.size == 1) {
                out.append("<w:r>").append(props).append("<w:t xml:space=\"preserve\">")
                    .append(escapeXml(part)).append("</w:t></w:r>")
            }
        }
        return out.toString()
    }

    private fun runPropsXml(style: RunStyle): String = buildString {
        append("<w:rPr>")
        append("<w:rFonts w:ascii=\"${style.faceAscii}\" w:hAnsi=\"${style.faceAscii}\" w:eastAsia=\"${style.faceCs}\" w:cs=\"${style.faceCs}\"/>")
        if (style.bold) append("<w:b/><w:bCs/>")
        if (style.italic) append("<w:i/><w:iCs/>")
        if (style.strike) append("<w:strike/>")
        append("<w:color w:val=\"${style.color}\"/>")
        append("<w:sz w:val=\"${style.sizeHalf}\"/><w:szCs w:val=\"${style.sizeHalf}\"/>")
        if (style.underline) append("<w:u w:val=\"single\"/>")
        if (style.shading != null) append("<w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"${style.shading}\"/>")
        if (style.rtl) append("<w:rtl/>")
        append("</w:rPr>")
    }

    private fun inlineDrawingXml(
        relId: String,
        cx: Long,
        cy: Long,
        docPrId: Int,
        name: String,
        description: String,
    ): String = buildString {
        val safeDescription = escapeXml(description)
        val safeName = escapeXml(name)
        append("<w:drawing><wp:inline distT=\"0\" distB=\"0\" distL=\"0\" distR=\"0\">")
        append("<wp:extent cx=\"$cx\" cy=\"$cy\"/>")
        append("<wp:effectExtent l=\"0\" t=\"0\" r=\"0\" b=\"0\"/>")
        append("<wp:docPr id=\"$docPrId\" name=\"$safeName $docPrId\" descr=\"$safeDescription\"/>")
        append("<wp:cNvGraphicFramePr><a:graphicFrameLocks noChangeAspect=\"1\"/></wp:cNvGraphicFramePr>")
        append("<a:graphic><a:graphicData uri=\"$PIC_NS\"><pic:pic>")
        append("<pic:nvPicPr><pic:cNvPr id=\"$docPrId\" name=\"$safeName $docPrId\" descr=\"$safeDescription\"/><pic:cNvPicPr/></pic:nvPicPr>")
        append("<pic:blipFill><a:blip r:embed=\"$relId\"/><a:stretch><a:fillRect/></a:stretch></pic:blipFill>")
        append("<pic:spPr><a:xfrm><a:off x=\"0\" y=\"0\"/><a:ext cx=\"$cx\" cy=\"$cy\"/></a:xfrm>")
        append("<a:prstGeom prst=\"rect\"><a:avLst/></a:prstGeom></pic:spPr>")
        append("</pic:pic></a:graphicData></a:graphic>")
        append("</wp:inline></w:drawing>")
    }

    private fun addMedia(bytes: ByteArray, extension: String): MediaRef {
        mediaCounter++
        val ext = extension.lowercase(Locale.ROOT).let { if (it == "jpeg") "jpg" else it }
        val fileName = "image$mediaCounter.$ext"
        val relId = "rIdMedia$mediaCounter"
        media += DocxMedia(relId = relId, target = "media/$fileName", bytes = bytes)
        return MediaRef(relId, fileName)
    }

    private fun nextDocPrId(): Int = ++docPrCounter

    private fun buildDocumentXml(): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
        append("<w:document xmlns:w=\"$W_NS\" xmlns:r=\"$R_NS\" xmlns:wp=\"$WP_NS\" xmlns:a=\"$A_NS\" xmlns:pic=\"$PIC_NS\">")
        append("<w:body>")
        append(body)
        append("<w:sectPr>")
        append("<w:pgSz w:w=\"$DOCX_PAGE_WIDTH_TWIPS\" w:h=\"$DOCX_PAGE_HEIGHT_TWIPS\"/>")
        append("<w:pgMar w:top=\"$DOCX_MARGIN_TWIPS\" w:right=\"$DOCX_MARGIN_TWIPS\" w:bottom=\"$DOCX_MARGIN_TWIPS\" w:left=\"$DOCX_MARGIN_TWIPS\" w:header=\"708\" w:footer=\"708\" w:gutter=\"0\"/>")
        append("<w:bidi/>")
        append("</w:sectPr></w:body></w:document>")
    }

    private fun buildStylesXml(): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
        append("<w:styles xmlns:w=\"$W_NS\">")
        append("<w:docDefaults><w:rPrDefault><w:rPr>")
        append("<w:rFonts w:ascii=\"Vazirmatn\" w:hAnsi=\"Vazirmatn\" w:eastAsia=\"Vazirmatn\" w:cs=\"Vazirmatn\"/>")
        append("<w:color w:val=\"171717\"/><w:sz w:val=\"22\"/><w:szCs w:val=\"22\"/>")
        append("<w:lang w:val=\"fa-IR\" w:eastAsia=\"fa-IR\" w:bidi=\"fa-IR\"/>")
        append("</w:rPr></w:rPrDefault><w:pPrDefault><w:pPr>")
        append("<w:spacing w:after=\"120\" w:line=\"340\" w:lineRule=\"auto\"/>")
        append("</w:pPr></w:pPrDefault></w:docDefaults>")
        append("<w:style w:type=\"paragraph\" w:default=\"1\" w:styleId=\"Normal\"><w:name w:val=\"Normal\"/><w:qFormat/></w:style>")
        append("<w:style w:type=\"character\" w:default=\"1\" w:styleId=\"DefaultParagraphFont\"><w:name w:val=\"Default Paragraph Font\"/><w:uiPriority w:val=\"1\"/><w:semiHidden/><w:unhideWhenUsed/></w:style>")
        val headings = listOf(1 to 36, 2 to 32, 3 to 28, 4 to 25, 5 to 23, 6 to 22)
        for ((level, size) in headings) {
            append("<w:style w:type=\"paragraph\" w:styleId=\"Heading$level\">")
            append("<w:name w:val=\"heading $level\"/><w:basedOn w:val=\"Normal\"/><w:next w:val=\"Normal\"/><w:qFormat/>")
            append("<w:pPr><w:keepNext/><w:keepLines/><w:outlineLvl w:val=\"${level - 1}\"/></w:pPr>")
            append("<w:rPr><w:b/><w:bCs/><w:color w:val=\"171717\"/><w:sz w:val=\"$size\"/><w:szCs w:val=\"$size\"/></w:rPr>")
            append("</w:style>")
        }
        append("<w:style w:type=\"paragraph\" w:styleId=\"Quote\"><w:name w:val=\"Quote\"/><w:basedOn w:val=\"Normal\"/><w:next w:val=\"Normal\"/>")
        append("<w:pPr><w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"F6F8FA\"/><w:spacing w:before=\"60\" w:after=\"60\"/></w:pPr>")
        append("<w:rPr><w:color w:val=\"404040\"/></w:rPr></w:style>")
        append("<w:style w:type=\"paragraph\" w:styleId=\"CodeBlock\"><w:name w:val=\"Code Block\"/><w:basedOn w:val=\"Normal\"/><w:next w:val=\"Normal\"/>")
        append("<w:pPr><w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"F6F8FA\"/><w:spacing w:after=\"0\"/></w:pPr>")
        append("<w:rPr><w:rFonts w:ascii=\"Consolas\" w:hAnsi=\"Consolas\" w:eastAsia=\"Vazirmatn\" w:cs=\"Vazirmatn\"/><w:color w:val=\"24292F\"/><w:sz w:val=\"19\"/><w:szCs w:val=\"19\"/></w:rPr>")
        append("</w:style>")
        append("</w:styles>")
    }

    private fun buildSettingsXml(): String =
        "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<w:settings xmlns:w=\"$W_NS\">" +
            "<w:embedTrueTypeFonts/>" +
            "<w:themeFontLang w:val=\"fa-IR\" w:bidi=\"fa-IR\"/>" +
            "</w:settings>"

    private fun buildFontTableXml(regularKey: String, boldKey: String): String =
        "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<w:fonts xmlns:w=\"$W_NS\" xmlns:r=\"$R_NS\">" +
            "<w:font w:name=\"Vazirmatn\">" +
            "<w:charset w:val=\"00\"/><w:family w:val=\"swiss\"/><w:pitch w:val=\"variable\"/>" +
            "<w:embedRegular r:id=\"rId1\" w:fontKey=\"$regularKey\"/>" +
            "<w:embedBold r:id=\"rId2\" w:fontKey=\"$boldKey\"/>" +
            "</w:font>" +
            "<w:font w:name=\"Consolas\"><w:charset w:val=\"00\"/><w:family w:val=\"modern\"/><w:pitch w:val=\"fixed\"/></w:font>" +
            "<w:font w:name=\"Segoe UI Symbol\"><w:charset w:val=\"00\"/><w:family w:val=\"roman\"/><w:pitch w:val=\"variable\"/></w:font>" +
            "</w:fonts>"

    private fun buildContentTypesXml(): String = buildString {
        append("<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>")
        append("<Types xmlns=\"http://schemas.openxmlformats.org/package/2006/content-types\">")
        append("<Default Extension=\"rels\" ContentType=\"application/vnd.openxmlformats-package.relationships+xml\"/>")
        append("<Default Extension=\"xml\" ContentType=\"application/xml\"/>")
        append("<Default Extension=\"png\" ContentType=\"image/png\"/>")
        append("<Default Extension=\"jpg\" ContentType=\"image/jpeg\"/>")
        append("<Default Extension=\"jpeg\" ContentType=\"image/jpeg\"/>")
        append("<Default Extension=\"odttf\" ContentType=\"application/vnd.openxmlformats-officedocument.obfuscatedFont\"/>")
        append("<Override PartName=\"/word/document.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml\"/>")
        append("<Override PartName=\"/word/styles.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml\"/>")
        append("<Override PartName=\"/word/settings.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.settings+xml\"/>")
        append("<Override PartName=\"/word/fontTable.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.wordprocessingml.fontTable+xml\"/>")
        append("<Override PartName=\"/docProps/core.xml\" ContentType=\"application/vnd.openxmlformats-package.core-properties+xml\"/>")
        append("<Override PartName=\"/docProps/app.xml\" ContentType=\"application/vnd.openxmlformats-officedocument.extended-properties+xml\"/>")
        append("</Types>")
    }

    private fun buildCoreXml(title: String): String {
        val now = java.time.Instant.now().toString().replace(Regex("\\.\\d+Z$"), "Z")
        return "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<cp:coreProperties xmlns:cp=\"http://schemas.openxmlformats.org/package/2006/metadata/core-properties\" " +
            "xmlns:dc=\"http://purl.org/dc/elements/1.1/\" xmlns:dcterms=\"http://purl.org/dc/terms/\" " +
            "xmlns:dcmitype=\"http://purl.org/dc/dcmitype/\" xmlns:xsi=\"http://www.w3.org/2001/XMLSchema-instance\">" +
            "<dc:title>${escapeXml(title)}</dc:title><dc:creator>Note</dc:creator>" +
            "<cp:lastModifiedBy>Note</cp:lastModifiedBy>" +
            "<dcterms:created xsi:type=\"dcterms:W3CDTF\">$now</dcterms:created>" +
            "<dcterms:modified xsi:type=\"dcterms:W3CDTF\">$now</dcterms:modified>" +
            "</cp:coreProperties>"
    }

    private fun buildAppXml(): String =
        "<?xml version=\"1.0\" encoding=\"UTF-8\" standalone=\"yes\"?>" +
            "<Properties xmlns=\"http://schemas.openxmlformats.org/officeDocument/2006/extended-properties\" " +
            "xmlns:vt=\"http://schemas.openxmlformats.org/officeDocument/2006/docPropsVTypes\">" +
            "<Application>Note</Application>" +
            "</Properties>"

    private fun relXml(id: String, type: String, target: String): String =
        "<Relationship Id=\"$id\" Type=\"$type\" Target=\"$target\"/>"

    private fun buildRelationships(items: List<Triple<String, String, String>>): String = buildString {
        append("<Relationships xmlns=\"$REL_NS\">")
        for ((id, type, target) in items) append(relXml(id, type, target))
        append("</Relationships>")
    }

    private fun guidKey(): String {
        val raw = UUID.randomUUID().toString().uppercase(Locale.ROOT)
        return "{$raw}"
    }

    private fun obfuscateFont(bytes: ByteArray, key: String): ByteArray {
        val hex = key.trim('{', '}').replace("-", "")
        val parsed = ByteArray(16) { index ->
            hex.substring(index * 2, index * 2 + 2).toInt(16).toByte()
        }
        val reversed = parsed.reversedArray()
        val out = bytes.copyOf()
        for (i in 0 until minOf(32, out.size)) {
            out[i] = (out[i].toInt() xor reversed[i % 16].toInt()).toByte()
        }
        return out
    }

    private fun escapeXml(text: String): String = buildString(text.length) {
        for (ch in text) {
            when (ch) {
                '&' -> append("&amp;")
                '<' -> append("&lt;")
                '>' -> append("&gt;")
                '"' -> append("&quot;")
                '\'' -> append("&apos;")
                else -> {
                    if (ch == '\t' || ch == '\n' || ch == '\r' || ch.code >= 0x20) append(ch)
                }
            }
        }
    }
}

private fun detectMostlyRtl(text: String): Boolean {
    for (ch in text) {
        if (ch in 'A'..'Z' || ch in 'a'..'z') return false
        if (ch in '\u0600'..'\u06FF') return true
    }
    return false
}

private fun persianDigits(value: Int): String =
    value.toString().map { ch -> if (ch in '0'..'9') '۰' + (ch - '0') else ch }.joinToString("")
