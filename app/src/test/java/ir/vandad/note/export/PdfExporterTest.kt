package ir.vandad.note.export

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.apache.pdfbox.Loader
import org.apache.pdfbox.pdmodel.graphics.image.PDImageXObject
import org.apache.pdfbox.rendering.PDFRenderer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import javax.imageio.ImageIO

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class PdfExporterTest {
    private lateinit var fonts: ExportFonts
    private lateinit var exporter: PdfExporter

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        fonts = ExportFonts(context)
        exporter = PdfExporter(fonts, fakeFormulaRenderer())
    }

    @Test
    fun buildsVectorPdfWithTextTablesImagesAndNoRawMarkdown() {
        val (document, assets) = richExportFixture()
        val pdf = exporter.buildDocument(document, assets)
        val bytes = pdf.toByteArray()
        assertTrue("PDF is too small: ${bytes.size}", bytes.size > 5_000)
        assertEquals("%PDF-", String(bytes, 0, 5, Charsets.US_ASCII))

        val runs = pdf.textRuns
        val allText = runs.joinToString("\n") { it.text }
        assertTrue(allText.contains("مشتق و کاربردها"))
        assertTrue(allText.contains("مفهوم مشتق با"))
        assertTrue(allText.contains("حد"))
        assertTrue(allText.contains("توضیح داده می‌شود"))
        assertTrue(allText.contains("مشتق در یک نقطه، شیب خط مماس"))
        assertTrue(allText.contains("عنوان"))
        assertTrue(allText.contains("مقدار"))
        assertTrue(allText.contains("تعریف مشتق"))
        assertTrue(allText.contains("قاعدهٔ توان"))
        assertTrue(allText.contains("تمرین اول حل شد"))
        assertTrue(allText.contains("تمرین دوم مانده"))
        assertTrue(allText.contains("fun derivative(x: Double): Double = 2 * x"))
        assertTrue(allText.contains("متن پایانی جزوه."))
        // Voice is only the word "ویس" in the exact place; no label, path or audio reference.
        assertEquals(1, runs.count { it.text == "ویس" })
        assertFalse(allText.contains("برچسب ویس"))
        assertFalse(allText.contains("voice-sample"))
        assertFalse(allText.contains(".m4a"))
        // No raw markdown or raw LaTeX leaks.
        for (raw in listOf("**", "`", "$", "![[", "![", "- [x]", "- [ ]", "```", "assets/img-chart")) {
            assertFalse("Raw marker leaked: $raw", allText.contains(raw))
        }
        assertFalse(allText.contains("\\frac"))
        assertFalse(allText.contains("\\lim"))

        // Formula block, inline formula, italic text, inline code and the photo are raster images.
        Loader.loadPDF(bytes).use { pd ->
            assertTrue(pd.numberOfPages >= 1)
            var imageCount = 0
            var embeddedFonts = 0
            for (page in pd.pages) {
                val resources = page.resources
                for (name in resources.xObjectNames) {
                    val xObject = resources.getXObject(name)
                    if (xObject is PDImageXObject) imageCount++
                }
                for (fontName in resources.fontNames) {
                    val font = resources.getFont(fontName)
                    if (runCatching { font.isEmbedded }.getOrDefault(false) ||
                        runCatching { font.fontDescriptor?.fontFile != null || font.fontDescriptor?.fontFile2 != null || font.fontDescriptor?.fontFile3 != null }.getOrDefault(false)
                    ) {
                        embeddedFonts++
                    }
                }
            }
            assertTrue("Expected embedded images, found $imageCount", imageCount >= 4)
            assertTrue("Expected embedded Vazirmatn font, found $embeddedFonts", embeddedFonts >= 1)

            // First page preview for visual review.
            val dir = File(System.getProperty("screenshot.dir") ?: "screenshots").apply { mkdirs() }
            val renderer = PDFRenderer(pd)
            ImageIO.write(renderer.renderImageWithDPI(0, 110f), "png", File(dir, "export_pdf_preview.png"))
            if (pd.numberOfPages > 1) {
                val buildDir = File("build/export-preview").apply { mkdirs() }
                for (index in 1 until pd.numberOfPages) {
                    ImageIO.write(
                        renderer.renderImageWithDPI(index, 110f),
                        "png",
                        File(buildDir, "page-${index + 1}.png"),
                    )
                }
            }
        }
    }

    @Test
    fun mixedRtlParagraphPlacesFirstWordOnTheRight() {
        val document = ExportDocument(
            courseName = "درس",
            notes = listOf(
                ExportNote(
                    id = "n.md",
                    title = "عنوان",
                    blocks = listOf(ExportBlock.Paragraph(parseExportInlines("کلمه اول **پررنگ** کلمه آخر"))),
                ),
            ),
        )
        val pdf = exporter.buildDocument(document, emptyMap())
        val runs = pdf.textRuns
        val first = runs.first { it.text.contains("کلمه اول") }
        val bold = runs.first { it.text == "پررنگ" }
        val last = runs.first { it.text.contains("کلمه آخر") }
        assertTrue("first=${first.xPoints} bold=${bold.xPoints} last=${last.xPoints}", first.xPoints > bold.xPoints)
        assertTrue("bold=${bold.xPoints} last=${last.xPoints}", bold.xPoints > last.xPoints)
        assertTrue(
            "right=${first.xPoints + first.widthPoints} first=${first.xPoints}/${first.widthPoints}",
            first.xPoints + first.widthPoints <= 595f - 42f + 1.5f,
        )
    }

    @Test
    fun longNoteSlicesAcrossSeveralPages() {
        val paragraph = "این یک پاراگراف طولانی برای آزمایش شکستن خودکار صفحه‌ها در خروجی PDF است. " +
            "متن باید بدون بریدگی و با ترتیب درست در صفحه‌های بعدی ادامه پیدا کند."
        val blocks = buildList {
            add(ExportBlock.Heading(1, parseExportInlines("جزوهٔ بلند")))
            repeat(70) { add(ExportBlock.Paragraph(parseExportInlines(paragraph))) }
        }
        val document = ExportDocument(
            courseName = "درس بلند",
            notes = listOf(ExportNote("long.md", "جزوهٔ بلند", blocks)),
        )
        val bytes = exporter.build(document, emptyMap())
        Loader.loadPDF(bytes).use { pd ->
            assertTrue("Expected multiple pages, got ${pd.numberOfPages}", pd.numberOfPages >= 2)
        }
    }

    @Test
    fun missingImageShowsPersianPlaceholderInsteadOfRawMarkdown() {
        val document = ExportDocument(
            courseName = "درس",
            notes = listOf(
                ExportNote(
                    id = "n.md",
                    title = "عنوان",
                    blocks = listOf(ExportBlock.Image(alt = "عکس", path = "assets/missing.png")),
                ),
            ),
        )
        val text = exporter.buildDocument(document, emptyMap()).textRuns.joinToString("\n") { it.text }
        assertTrue(text.contains("عکس پیدا نشد"))
        assertFalse(text.contains("assets/missing"))
    }
}
