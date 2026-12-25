package ir.vandad.note.export

import android.graphics.Paint
import com.conamobile.pdfkmp.PdfDocument
import com.conamobile.pdfkmp.dsl.ContainerScope
import com.conamobile.pdfkmp.geometry.ContentScale
import com.conamobile.pdfkmp.geometry.PageSize
import com.conamobile.pdfkmp.geometry.Padding
import com.conamobile.pdfkmp.layout.HorizontalAlignment
import com.conamobile.pdfkmp.layout.PageBreakStrategy
import com.conamobile.pdfkmp.layout.VerticalAlignment
import com.conamobile.pdfkmp.pdf
import com.conamobile.pdfkmp.style.PdfColor
import com.conamobile.pdfkmp.style.TableBorder
import com.conamobile.pdfkmp.style.TableColumn
import com.conamobile.pdfkmp.style.TextAlign
import com.conamobile.pdfkmp.style.TextDirection
import com.conamobile.pdfkmp.style.TextStyle
import com.conamobile.pdfkmp.unit.dp
import com.conamobile.pdfkmp.unit.sp
import ir.vandad.note.ui.editor.LineDirection
import ir.vandad.note.ui.editor.detectLineDirection
import ir.vandad.note.ui.editor.hasPersianLetters
import ir.vandad.note.ui.editor.isRtlLetter
import kotlin.math.roundToInt

private val PdfInk = PdfColor.fromRgb(0x171717L)
private val PdfMuted = PdfColor.fromRgb(0x57606AL)
private val PdfAccent = PdfColor.fromRgb(0x0969DAL)
private val PdfQuoteSurface = PdfColor.fromRgb(0xF6F8FAL)
private val PdfCodeSurface = PdfColor.fromRgb(0xF6F8FAL)
private val PdfTableHeader = PdfColor.fromRgb(0xEEF2F7L)
private val PdfTableAlt = PdfColor.fromRgb(0xF8FAFCL)
private val PdfBorder = PdfColor.fromRgb(0xD0D7DEL)

private const val PdfPagePadding = 42f
private const val PdfContentWidth = 595f - PdfPagePadding * 2f

private data class BlockTextStyle(
    val fontSize: Float,
    val lineHeight: Float,
    val face: ExportFace,
    val color: PdfColor = PdfInk,
    val baseBold: Boolean = false,
    val baseDir: LineDirection = LineDirection.RTL,
)

private enum class UnitKind { TEXT, LABEL, FORMULA }

private data class FlowToken(
    val text: String,
    val kind: UnitKind,
    val face: ExportFace,
    val sizeSp: Float,
    val lineHeightSp: Float,
    val color: PdfColor,
    val colorArgb: Int,
    val strike: Boolean,
    val underline: Boolean,
    val direction: LineDirection,
    val widthDp: Float,
    val imagePng: ByteArray? = null,
    val imageHeightDp: Float = 0f,
    val styleKey: String,
)

private data class FlowSegment(
    val text: String,
    val kind: UnitKind,
    val face: ExportFace,
    val sizeSp: Float,
    val lineHeightSp: Float,
    val color: PdfColor,
    val strike: Boolean,
    val underline: Boolean,
    val direction: LineDirection,
    val imagePng: ByteArray? = null,
    val imageWidthDp: Float = 0f,
    val imageHeightDp: Float = 0f,
    val styleKey: String,
)

/** Builds a vector PDF (PdfKmp) for the selected notes. Fully offline. */
class PdfExporter(
    private val fonts: ExportFonts,
    private val formulaRenderer: FormulaRenderer,
) {
    fun build(document: ExportDocument, assets: Map<String, ByteArray>): ByteArray =
        buildDocument(document, assets).toByteArray()

    fun buildDocument(document: ExportDocument, assets: Map<String, ByteArray>): PdfDocument {
        val ctx = PdfBuildContext(fonts, formulaRenderer, assets)
        return pdf {
            defaultPagePadding = Padding.all(PdfPagePadding.dp)
            defaultPageBreakStrategy = PageBreakStrategy.Slice
            defaultTextStyle = TextStyle(
                font = fonts.pdfRegular,
                fontSize = 11.5.sp,
                color = PdfInk,
                direction = TextDirection.Rtl,
            )
            registerFont(fonts.pdfRegular)
            registerFont(fonts.pdfMedium)
            registerFont(fonts.pdfSemibold)
            registerFont(fonts.pdfBold)
            metadata {
                title = document.courseName
                author = "Note"
                creator = "Note"
                language = "fa"
            }
            for (note in document.notes) {
                page(PageSize.A4) {
                    pageBreakStrategy = PageBreakStrategy.Slice
                    spacing = 0.dp
                    emitNote(document.courseName, note, ctx)
                }
            }
        }
    }
}

private class PdfBuildContext(
    val fonts: ExportFonts,
    val formulaRenderer: FormulaRenderer,
    val assets: Map<String, ByteArray>,
) {
    val raster = RasterLabelFactory(fonts)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val formulaCache = mutableMapOf<Pair<String, Boolean>, FormulaBitmap?>()
    private var taskCounter = 0

    fun nextTaskName(): String = "note-task-${++taskCounter}"

    fun measure(text: String, face: ExportFace, sizeSp: Float): Float {
        paint.typeface = fonts.typeface(face)
        paint.textSize = sizeSp
        paint.letterSpacing = 0f
        return paint.measureText(text).coerceAtLeast(0f)
    }

    fun formula(latex: String, displayMode: Boolean): FormulaBitmap? {
        val key = latex to displayMode
        if (formulaCache.containsKey(key)) return formulaCache[key]
        val value = formulaRenderer.render(latex, displayMode)
        formulaCache[key] = value
        return value
    }
}

private fun directionForText(text: String, fallback: LineDirection = LineDirection.RTL): TextDirection =
    when (detectLineDirection(text, fallback)) {
        LineDirection.RTL -> TextDirection.Rtl
        LineDirection.LTR -> TextDirection.Ltr
    }

private fun tokenDirection(token: String, base: LineDirection): LineDirection = when {
    token.any(::isRtlLetter) -> LineDirection.RTL
    token.any { it.isLetter() || it.isDigit() } -> LineDirection.LTR
    else -> base
}

private fun baseDirection(text: String): LineDirection =
    if (hasPersianLetters(text)) LineDirection.RTL else detectLineDirection(text, LineDirection.RTL)

private fun PdfColor.argbInt(): Int {
    val a = (alpha * 255f).roundToInt().coerceIn(0, 255)
    val r = (red * 255f).roundToInt().coerceIn(0, 255)
    val g = (green * 255f).roundToInt().coerceIn(0, 255)
    val b = (blue * 255f).roundToInt().coerceIn(0, 255)
    return (a shl 24) or (r shl 16) or (g shl 8) or b
}

private fun persianDigits(value: Int): String =
    value.toString().map { ch -> if (ch in '0'..'9') '۰' + (ch - '0') else ch }.joinToString("")

private fun ContainerScope.emitNote(courseName: String, note: ExportNote, ctx: PdfBuildContext) {
    if (courseName.isNotBlank()) {
        text(courseName, {
            font = ctx.fonts.pdfMedium
            fontSize = 9.sp
            color = PdfMuted
            lineHeight = 13.sp
            direction = directionForText(courseName)
            align = TextAlign.Start
        })
        spacer(height = 3.dp)
    }
    if (note.title.isNotBlank()) {
        val title = note.title.trim()
        text(title, {
            font = ctx.fonts.pdfBold
            fontSize = 20.sp
            color = PdfInk
            lineHeight = 29.sp
            direction = directionForText(title)
            align = TextAlign.Start
        })
        spacer(height = 8.dp)
    }
    if (note.blocks.isEmpty()) {
        text("این جزوه خالی است.", {
            font = ctx.fonts.pdfRegular
            fontSize = 11.sp
            color = PdfMuted
            lineHeight = 17.sp
            direction = TextDirection.Rtl
            align = TextAlign.Start
        })
        return
    }
    for (block in note.blocks) emitBlock(block, ctx)
}

private fun ContainerScope.emitBlock(block: ExportBlock, ctx: PdfBuildContext) {
    when (block) {
        is ExportBlock.Heading -> emitHeading(block, ctx)
        is ExportBlock.Paragraph -> emitParagraph(block.inlines, ctx)
        is ExportBlock.Quote -> emitQuote(block, ctx)
        is ExportBlock.Code -> emitCode(block, ctx)
        is ExportBlock.Math -> emitMathBlock(block.latex, ctx)
        is ExportBlock.Table -> emitTable(block, ctx)
        is ExportBlock.ListBlock -> emitList(block, ctx)
        is ExportBlock.Image -> emitImage(block, ctx)
        is ExportBlock.Voice -> emitVoice(ctx)
        is ExportBlock.Rule -> emitRule()
    }
}

private fun ContainerScope.emitHeading(block: ExportBlock.Heading, ctx: PdfBuildContext) {
    val level = block.level.coerceIn(1, 6)
    val size = when (level) {
        1 -> 18f
        2 -> 15.5f
        3 -> 13.5f
        4 -> 12.5f
        5 -> 12f
        else -> 11.5f
    }
    val style = BlockTextStyle(
        fontSize = size,
        lineHeight = size * 1.45f,
        face = if (level <= 3) ExportFace.BOLD else ExportFace.SEMIBOLD,
        color = PdfInk,
        baseBold = true,
    )
    spacer(height = (if (level <= 2) 9 else 6).dp)
    val plain = block.inlines.plainText().trim()
    if (plain.isEmpty()) return
    if (block.inlines.hasMath()) {
        emitFlow(block.inlines, style, ctx, maxWidth = PdfContentWidth - 6f, afterSpacing = 0f)
    } else {
        text(plain, {
            font = style.face.pdfFont(ctx.fonts, hasPersianLetters(plain))
            fontSize = style.fontSize.sp
            color = style.color
            lineHeight = style.lineHeight.sp
            direction = directionForText(plain)
            align = TextAlign.Start
        })
    }
    spacer(height = 4.dp)
}

private fun ContainerScope.emitParagraph(inlines: List<ExportInline>, ctx: PdfBuildContext) {
    val plain = inlines.plainText()
    if (plain.isBlank()) return
    val style = BlockTextStyle(fontSize = 11.5f, lineHeight = 18f, face = ExportFace.REGULAR)
    if (!inlines.hasRichContent()) {
        text(plain, {
            font = ctx.fonts.pdfRegular
            fontSize = style.fontSize.sp
            color = style.color
            lineHeight = style.lineHeight.sp
            direction = directionForText(plain)
            align = TextAlign.Start
        })
        spacer(height = 8.dp)
    } else {
        emitFlow(inlines, style, ctx, maxWidth = PdfContentWidth - 6f, afterSpacing = 8f)
    }
}

private fun ContainerScope.emitQuote(block: ExportBlock.Quote, ctx: PdfBuildContext) {
    if (block.paragraphs.isEmpty()) return
    val style = BlockTextStyle(
        fontSize = 11f,
        lineHeight = 17.5f,
        face = ExportFace.REGULAR,
        color = PdfMuted,
    )
    table(
        columns = listOf(TableColumn.Weight(1f)),
        border = TableBorder(
            color = PdfBorder,
            width = 0.5.dp,
            showOutline = true,
            showHorizontalLines = false,
            showVerticalLines = false,
        ),
        cornerRadius = 4.dp,
        cellPadding = Padding.all(9.dp),
        repeatHeader = false,
    ) {
        for (paragraph in block.paragraphs) {
            row(background = PdfQuoteSurface) {
                cell(horizontalAlignment = HorizontalAlignment.Start) {
                    if (!paragraph.hasRichContent()) {
                        val plain = paragraph.plainText()
                        text(plain, {
                            font = ctx.fonts.pdfRegular
                            fontSize = style.fontSize.sp
                            color = style.color
                            lineHeight = style.lineHeight.sp
                            direction = TextDirection.Rtl
                            align = TextAlign.Start
                        })
                    } else {
                        emitFlow(paragraph, style, ctx, maxWidth = PdfContentWidth - 26f, afterSpacing = 0f, baseDirOverride = LineDirection.RTL)
                    }
                }
            }
        }
    }
    spacer(height = 9.dp)
}

private fun ContainerScope.emitCode(block: ExportBlock.Code, ctx: PdfBuildContext) {
    val code = block.code.replace("\t", "    ").trim('\n')
    if (code.isBlank()) return
    val style = BlockTextStyle(
        fontSize = 9.5f,
        lineHeight = 14.5f,
        face = ExportFace.MONO,
        color = PdfInk,
        baseDir = LineDirection.LTR,
    )
    val lineCount = code.count { it == '\n' } + 1
    if (lineCount <= 22) {
        table(
            columns = listOf(TableColumn.Weight(1f)),
            border = TableBorder(color = PdfBorder, width = 0.5.dp),
            cornerRadius = 4.dp,
            cellPadding = Padding.all(9.dp),
            repeatHeader = false,
        ) {
            row(background = PdfCodeSurface) {
                cell(horizontalAlignment = HorizontalAlignment.Start) {
                    text(code, {
                        font = ExportFace.MONO.pdfFont(ctx.fonts, hasPersianLetters(code))
                        fontSize = style.fontSize.sp
                        color = style.color
                        lineHeight = style.lineHeight.sp
                        direction = TextDirection.Ltr
                        align = TextAlign.Start
                    })
                }
            }
        }
    } else {
        text(code, {
            font = ExportFace.MONO.pdfFont(ctx.fonts, hasPersianLetters(code))
            fontSize = style.fontSize.sp
            color = style.color
            lineHeight = style.lineHeight.sp
            direction = TextDirection.Ltr
            align = TextAlign.Start
        })
    }
    spacer(height = 9.dp)
}

private fun ContainerScope.emitMathBlock(latex: String, ctx: PdfBuildContext) {
    val formula = ctx.formula(latex, displayMode = true)
    if (formula == null) {
        text(latex, {
            font = ExportFace.MONO.pdfFont(ctx.fonts, hasPersianLetters(latex))
            fontSize = 10.5.sp
            color = PdfInk
            lineHeight = 16.sp
            direction = TextDirection.Ltr
            align = TextAlign.Start
        })
        spacer(height = 9.dp)
        return
    }
    var width = formula.naturalWidthDp
    var height = formula.naturalHeightDp
    val maxWidth = PdfContentWidth - 24f
    val maxHeight = 320f
    if (width > maxWidth) {
        val scale = maxWidth / width
        width *= scale
        height *= scale
    }
    if (height > maxHeight) {
        val scale = maxHeight / height
        width *= scale
        height *= scale
    }
    row(verticalAlignment = VerticalAlignment.Center) {
        weighted(1f) { }
        image(
            bytes = formula.png,
            width = width.coerceAtLeast(1f).dp,
            height = height.coerceAtLeast(1f).dp,
            contentScale = ContentScale.Fit,
            altText = latex,
        )
        weighted(1f) { }
    }
    spacer(height = 10.dp)
}

private fun ContainerScope.emitTable(block: ExportBlock.Table, ctx: PdfBuildContext) {
    val columns = block.header.size
    if (columns <= 0) return
    val innerWidth = (PdfContentWidth / columns) - 16f
    val headerStyle = BlockTextStyle(
        fontSize = 10f,
        lineHeight = 15.5f,
        face = ExportFace.BOLD,
        color = PdfInk,
        baseBold = true,
    )
    val cellStyle = BlockTextStyle(
        fontSize = 10f,
        lineHeight = 15.5f,
        face = ExportFace.REGULAR,
        color = PdfInk,
    )
    table(
        columns = List(columns) { TableColumn.Weight(1f) },
        border = TableBorder(color = PdfBorder, width = 0.5.dp),
        cornerRadius = 4.dp,
        cellPadding = Padding.all(5.dp),
        repeatHeader = true,
    ) {
        header(background = PdfTableHeader) {
            for (column in columns - 1 downTo 0) {
                cell(verticalAlignment = VerticalAlignment.Top, horizontalAlignment = HorizontalAlignment.Start) {
                    emitCellContent(block.header[column], headerStyle, ctx, innerWidth)
                }
            }
        }
        for ((rowIndex, rowCells) in block.rows.withIndex()) {
            row(background = if (rowIndex % 2 == 1) PdfTableAlt else null) {
                for (column in columns - 1 downTo 0) {
                    cell(verticalAlignment = VerticalAlignment.Top, horizontalAlignment = HorizontalAlignment.Start) {
                        emitCellContent(rowCells.getOrElse(column) { emptyList() }, cellStyle, ctx, innerWidth)
                    }
                }
            }
        }
    }
    spacer(height = 10.dp)
}

private fun ContainerScope.emitCellContent(
    inlines: List<ExportInline>,
    style: BlockTextStyle,
    ctx: PdfBuildContext,
    maxWidth: Float,
) {
    val plain = inlines.plainText()
    if (plain.isBlank()) {
        text(" ", {
            font = style.face.pdfFont(ctx.fonts, containsPersian = false)
            fontSize = style.fontSize.sp
            color = style.color
            lineHeight = style.lineHeight.sp
            direction = TextDirection.Rtl
            align = TextAlign.Start
        })
        return
    }
    if (!inlines.hasRichContent()) {
        text(plain, {
            font = style.face.pdfFont(ctx.fonts, hasPersianLetters(plain))
            fontSize = style.fontSize.sp
            color = style.color
            lineHeight = style.lineHeight.sp
            direction = TextDirection.Rtl
            align = TextAlign.Start
        })
    } else {
        emitFlow(inlines, style, ctx, maxWidth = maxWidth.coerceAtLeast(40f), afterSpacing = 0f, baseDirOverride = LineDirection.RTL)
    }
}

private fun ContainerScope.emitList(block: ExportBlock.ListBlock, ctx: PdfBuildContext) {
    if (block.items.isEmpty()) return
    val itemStyle = BlockTextStyle(fontSize = 11.5f, lineHeight = 18f, face = ExportFace.REGULAR)
    val flowMaxWidth = PdfContentWidth - 28f
    for (item in block.items) {
        row(verticalAlignment = VerticalAlignment.Top, spacing = 6.dp) {
            weighted(1f) {
                if (item.inlines.hasRichContent()) {
                    column {
                        emitFlow(item.inlines, itemStyle, ctx, maxWidth = flowMaxWidth, afterSpacing = 0f)
                    }
                } else {
                    val plain = item.inlines.plainText()
                    text(plain, {
                        font = ctx.fonts.pdfRegular
                        fontSize = itemStyle.fontSize.sp
                        color = itemStyle.color
                        lineHeight = itemStyle.lineHeight.sp
                        direction = TextDirection.Rtl
                        align = TextAlign.Start
                    })
                }
            }
            when (item.marker) {
                ListMarkerKind.BULLET -> text("•", {
                    font = ctx.fonts.pdfMedium
                    fontSize = 12.sp
                    color = PdfAccent
                    lineHeight = 18.sp
                    direction = TextDirection.Rtl
                    align = TextAlign.End
                })
                ListMarkerKind.NUMBER -> text(persianDigits(item.number.coerceAtLeast(1)) + ".", {
                    font = ctx.fonts.pdfMedium
                    fontSize = 11.5.sp
                    color = PdfMuted
                    lineHeight = 18.sp
                    direction = TextDirection.Rtl
                    align = TextAlign.End
                })
                ListMarkerKind.CHECKED, ListMarkerKind.UNCHECKED -> column(padding = Padding(top = 3.dp)) {
                    checkBox(
                        name = ctx.nextTaskName(),
                        size = 11.dp,
                        checked = item.marker == ListMarkerKind.CHECKED,
                    )
                }
            }
        }
        spacer(height = 4.dp)
    }
    spacer(height = 4.dp)
}

private fun ContainerScope.emitImage(block: ExportBlock.Image, ctx: PdfBuildContext) {
    val bytes = ctx.assets[block.path]
    val bounds = bytes?.let(::readImageBounds)
    if (bytes == null || bounds == null) {
        text("عکس پیدا نشد", {
            font = ctx.fonts.pdfRegular
            fontSize = 10.5.sp
            color = PdfMuted
            lineHeight = 16.sp
            direction = TextDirection.Rtl
            align = TextAlign.Start
        })
        spacer(height = 8.dp)
        return
    }
    val naturalWidth = (bounds.first * 0.75f).coerceIn(48f, PdfContentWidth - 20f)
    val fitted = fitImageSize(bounds.first, bounds.second, maxWidth = naturalWidth, maxHeight = 480f)
    if (fitted == null) {
        spacer(height = 8.dp)
        return
    }
    row(verticalAlignment = VerticalAlignment.Center) {
        weighted(1f) { }
        image(
            bytes = bytes,
            width = fitted.width.dp,
            height = fitted.height.dp,
            contentScale = ContentScale.Fit,
            altText = block.alt.ifBlank { null },
        )
        weighted(1f) { }
    }
    spacer(height = 10.dp)
}

private fun ContainerScope.emitVoice(ctx: PdfBuildContext) {
    text("ویس", {
        font = ctx.fonts.pdfRegular
        fontSize = 11.5.sp
        color = PdfMuted
        lineHeight = 18.sp
        direction = TextDirection.Rtl
        align = TextAlign.Start
    })
    spacer(height = 8.dp)
}

private fun ContainerScope.emitRule() {
    divider(thickness = 0.6.dp, color = PdfBorder)
    spacer(height = 10.dp)
}

private fun ContainerScope.emitFlow(
    inlines: List<ExportInline>,
    style: BlockTextStyle,
    ctx: PdfBuildContext,
    maxWidth: Float,
    afterSpacing: Float,
    baseDirOverride: LineDirection? = null,
) {
    val plain = inlines.joinToString(separator = " ") { inline ->
        when (inline) {
            is ExportInline.Text -> inline.text
            is ExportInline.Math -> inline.latex
        }
    }
    if (plain.isBlank()) return
    val baseDir = baseDirOverride ?: baseDirection(plain)
    val tokens = buildFlowTokens(inlines, style, baseDir, ctx, maxWidth)
    if (tokens.isEmpty()) return
    val spaceWidth = ctx.measure(" ", style.face, style.fontSize).coerceAtLeast(2.5f)
    val wrapWidth = (maxWidth - 4f).coerceAtLeast(40f)

    val lines = mutableListOf<MutableList<FlowToken>>()
    var current = mutableListOf<FlowToken>()
    var currentWidth = 0f
    for (token in tokens) {
        if (current.isNotEmpty() && currentWidth + spaceWidth + token.widthDp > wrapWidth) {
            lines += current
            current = mutableListOf()
            currentWidth = 0f
        }
        if (current.isNotEmpty()) currentWidth += spaceWidth
        current += token
        currentWidth += token.widthDp
    }
    if (current.isNotEmpty()) lines += current

    for (line in lines) {
        emitFlowLine(line, baseDir, spaceWidth, ctx)
    }
    if (afterSpacing > 0f) spacer(height = afterSpacing.dp)
}

private fun buildFlowTokens(
    inlines: List<ExportInline>,
    style: BlockTextStyle,
    baseDir: LineDirection,
    ctx: PdfBuildContext,
    maxWidth: Float,
): List<FlowToken> {
    val tokens = mutableListOf<FlowToken>()
    for (inline in inlines) {
        when (inline) {
            is ExportInline.Text -> {
                if (inline.text.isEmpty()) continue
                val boldFace = inline.bold || style.baseBold
                val face = when {
                    inline.code -> ExportFace.MONO
                    boldFace -> ExportFace.BOLD
                    else -> style.face
                }
                val color = if (inline.link) PdfAccent else style.color
                val colorArgb = color.argbInt()
                if (inline.code) {
                    val label = ctx.raster.inlineCode(inline.text, style.fontSize, style.lineHeight)
                    val dir = tokenDirection(inline.text, baseDir)
                    tokens += FlowToken(
                        text = inline.text,
                        kind = UnitKind.LABEL,
                        face = face,
                        sizeSp = style.fontSize,
                        lineHeightSp = style.lineHeight,
                        color = color,
                        colorArgb = colorArgb,
                        strike = false,
                        underline = inline.link,
                        direction = dir,
                        widthDp = label.widthDp,
                        imagePng = label.png,
                        imageHeightDp = label.heightDp,
                        styleKey = "code|${style.fontSize}|$colorArgb",
                    )
                    continue
                }
                val words = inline.text.split(WHITESPACE).filter { it.isNotEmpty() }
                for (word in words) {
                    val dir = tokenDirection(word, baseDir)
                    if (inline.italic) {
                        val label = ctx.raster.italic(
                            text = word,
                            sizeSp = style.fontSize,
                            bold = face == ExportFace.BOLD,
                            lineHeightSp = style.lineHeight,
                            colorArgb = colorArgb,
                        )
                        tokens += FlowToken(
                            text = word,
                            kind = UnitKind.LABEL,
                            face = face,
                            sizeSp = style.fontSize,
                            lineHeightSp = style.lineHeight,
                            color = color,
                            colorArgb = colorArgb,
                            strike = false,
                            underline = inline.link,
                            direction = dir,
                            widthDp = label.widthDp,
                            imagePng = label.png,
                            imageHeightDp = label.heightDp,
                            styleKey = "italic|${face.name}|${style.fontSize}|$colorArgb|${inline.link}",
                        )
                    } else {
                        val key = "text|${face.name}|${style.fontSize}|$colorArgb|${inline.strike}|${inline.link}|${dir.name}"
                        val measured = ctx.measure(word, face, style.fontSize)
                        if (measured <= maxWidth || dir != LineDirection.LTR) {
                            tokens += textToken(word, face, style, color, colorArgb, inline.strike, inline.link, dir, measured, key)
                        } else {
                            for (chunk in splitLongWord(word, face, style.fontSize, maxWidth, ctx)) {
                                val chunkWidth = ctx.measure(chunk, face, style.fontSize)
                                tokens += textToken(chunk, face, style, color, colorArgb, inline.strike, inline.link, LineDirection.LTR, chunkWidth, key)
                            }
                        }
                    }
                }
            }
            is ExportInline.Math -> {
                val formula = ctx.formula(inline.latex, displayMode = false)
                if (formula != null) {
                    var width = formula.naturalWidthDp
                    var height = formula.naturalHeightDp
                    if (width > maxWidth) {
                        val scale = maxWidth / width
                        width *= scale
                        height *= scale
                    }
                    tokens += FlowToken(
                        text = inline.latex,
                        kind = UnitKind.FORMULA,
                        face = style.face,
                        sizeSp = style.fontSize,
                        lineHeightSp = style.lineHeight,
                        color = PdfInk,
                        colorArgb = PdfInk.argbInt(),
                        strike = false,
                        underline = false,
                        direction = baseDir,
                        widthDp = width,
                        imagePng = formula.png,
                        imageHeightDp = height,
                        styleKey = "math|${inline.latex}",
                    )
                } else {
                    val source = inline.latex
                    val dir = tokenDirection(source, baseDir)
                    val width = ctx.measure(source, style.face, style.fontSize)
                    tokens += textToken(
                        source, style.face, style, style.color, style.color.argbInt(),
                        false, false, dir, width,
                        "text|${style.face.name}|${style.fontSize}|${style.color.argbInt()}|false|false|${dir.name}",
                    )
                }
            }
        }
    }
    return tokens
}

private fun textToken(
    text: String,
    face: ExportFace,
    style: BlockTextStyle,
    color: PdfColor,
    colorArgb: Int,
    strike: Boolean,
    underline: Boolean,
    direction: LineDirection,
    width: Float,
    styleKey: String,
): FlowToken = FlowToken(
    text = text,
    kind = UnitKind.TEXT,
    face = face,
    sizeSp = style.fontSize,
    lineHeightSp = style.lineHeight,
    color = color,
    colorArgb = colorArgb,
    strike = strike,
    underline = underline,
    direction = direction,
    widthDp = width,
    styleKey = styleKey,
)

private fun splitLongWord(
    word: String,
    face: ExportFace,
    sizeSp: Float,
    maxWidth: Float,
    ctx: PdfBuildContext,
): List<String> {
    val chunks = mutableListOf<String>()
    val current = StringBuilder()
    for (ch in word) {
        val candidate = current.toString() + ch
        if (current.isNotEmpty() && ctx.measure(candidate, face, sizeSp) > maxWidth) {
            chunks += current.toString()
            current.clear()
        }
        current.append(ch)
    }
    if (current.isNotEmpty()) chunks += current.toString()
    return if (chunks.isEmpty()) listOf(word) else chunks
}

private fun ContainerScope.emitFlowLine(
    line: List<FlowToken>,
    baseDir: LineDirection,
    spaceWidth: Float,
    ctx: PdfBuildContext,
) {
    if (line.isEmpty()) return
    // Group into directional runs, then style segments, keeping logical word order inside each segment.
    val runs = mutableListOf<Pair<LineDirection, MutableList<FlowToken>>>()
    for (token in line) {
        val last = runs.lastOrNull()
        if (last != null && last.first == token.direction) {
            last.second += token
        } else {
            runs += token.direction to mutableListOf(token)
        }
    }
    val orderedRuns = if (baseDir == LineDirection.RTL) runs.reversed() else runs
    val segments = mutableListOf<FlowSegment>()
    for ((runDir, runTokens) in orderedRuns) {
        val styleGroups = mutableListOf<MutableList<FlowToken>>()
        for (token in runTokens) {
            val last = styleGroups.lastOrNull()
            if (last != null && last.first().styleKey == token.styleKey && last.first().kind == UnitKind.TEXT && token.kind == UnitKind.TEXT) {
                last += token
            } else {
                styleGroups += mutableListOf(token)
            }
        }
        val orderedGroups = if (runDir == LineDirection.RTL) styleGroups.reversed() else styleGroups
        for (group in orderedGroups) {
            val first = group.first()
            if (first.kind == UnitKind.TEXT) {
                segments += FlowSegment(
                    text = group.joinToString(separator = " ") { it.text },
                    kind = UnitKind.TEXT,
                    face = first.face,
                    sizeSp = first.sizeSp,
                    lineHeightSp = first.lineHeightSp,
                    color = first.color,
                    strike = first.strike,
                    underline = first.underline,
                    direction = runDir,
                    styleKey = first.styleKey,
                )
            } else {
                val widths = group.sumOf { it.widthDp.toDouble() }.toFloat() +
                    spaceWidth.coerceAtLeast(0f) * (group.size - 1)
                segments += FlowSegment(
                    text = group.joinToString(separator = " ") { it.text },
                    kind = if (first.kind == UnitKind.FORMULA) UnitKind.FORMULA else UnitKind.LABEL,
                    face = first.face,
                    sizeSp = first.sizeSp,
                    lineHeightSp = first.lineHeightSp,
                    color = first.color,
                    strike = first.strike,
                    underline = first.underline,
                    direction = runDir,
                    imagePng = first.imagePng,
                    imageWidthDp = widths,
                    imageHeightDp = first.imageHeightDp,
                    styleKey = first.styleKey,
                )
            }
        }
    }
    if (segments.isEmpty()) return

    row(verticalAlignment = VerticalAlignment.Center) {
        if (baseDir == LineDirection.RTL) weighted(1f) { }
        for ((index, segment) in segments.withIndex()) {
            if (index > 0) spacer(width = spaceWidth.dp)
            when (segment.kind) {
                UnitKind.TEXT -> {
                    text(segment.text, {
                        font = segment.face.pdfFont(ctx.fonts, hasPersianLetters(segment.text))
                        fontSize = segment.sizeSp.sp
                        color = segment.color
                        lineHeight = segment.lineHeightSp.sp
                        direction = if (segment.direction == LineDirection.RTL) TextDirection.Rtl else TextDirection.Ltr
                        // Inside a row, PdfKmp measures text with the full row width; End keeps RTL glyphs at the node's own left edge.
                        align = if (segment.direction == LineDirection.RTL) TextAlign.End else TextAlign.Start
                        underline = segment.underline
                        strikethrough = segment.strike
                    })
                }
                UnitKind.LABEL, UnitKind.FORMULA -> {
                    val png = segment.imagePng
                    if (png != null) {
                        image(
                            bytes = png,
                            width = segment.imageWidthDp.coerceAtLeast(1f).dp,
                            height = segment.imageHeightDp.coerceAtLeast(1f).dp,
                            contentScale = ContentScale.Fit,
                            altText = segment.text,
                        )
                    }
                }
            }
        }
        if (baseDir == LineDirection.LTR) weighted(1f) { }
    }
}

private val WHITESPACE = Regex("\\s+")
