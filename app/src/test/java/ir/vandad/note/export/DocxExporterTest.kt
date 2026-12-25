package ir.vandad.note.export

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.w3c.dom.Document
import org.w3c.dom.Element
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.util.zip.ZipInputStream
import javax.imageio.ImageIO
import javax.xml.parsers.DocumentBuilderFactory

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class DocxExporterTest {
    private lateinit var fonts: ExportFonts
    private lateinit var exporter: DocxExporter

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        fonts = ExportFonts(context)
        exporter = DocxExporter(fonts, fakeFormulaRenderer())
    }

    @Test
    fun buildsValidOoxmlWithRtlStylesImagesFormulasAndEmbeddedVazirmatn() {
        val (document, assets) = richExportFixture()
        val bytes = exporter.build(document, assets)
        assertTrue("DOCX is too small: ${bytes.size}", bytes.size > 10_000)
        assertTrue(bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte())

        val entries = unzip(bytes)
        for (required in listOf(
            "[Content_Types].xml",
            "_rels/.rels",
            "docProps/core.xml",
            "docProps/app.xml",
            "word/document.xml",
            "word/styles.xml",
            "word/settings.xml",
            "word/fontTable.xml",
            "word/_rels/document.xml.rels",
            "word/_rels/fontTable.xml.rels",
            "word/fonts/font1.odttf",
            "word/fonts/font2.odttf",
        )) {
            assertTrue("Missing entry $required", entries.containsKey(required))
        }
        // Every XML/rels part must be well-formed.
        val xmlDocs = mutableMapOf<String, Document>()
        for ((name, data) in entries) {
            if (name.endsWith(".xml") || name.endsWith(".rels")) {
                xmlDocs[name] = parseXml(data)
            }
        }
        assertNotNull(xmlDocs["word/document.xml"])

        val documentXml = String(entries.getValue("word/document.xml"), Charsets.UTF_8)
        val documentDoc = xmlDocs.getValue("word/document.xml")
        val allText = collectText(documentDoc, TEST_W_NS, "t")
        val runTexts = collectElements(documentDoc, TEST_W_NS, "t").map { it.textContent }

        // Real RTL structure and Vazirmatn on runs.
        assertTrue(documentXml.contains("<w:bidi/>"))
        assertTrue(documentXml.contains("<w:rtl/>"))
        assertTrue(documentXml.contains("w:cs=\"Vazirmatn\""))
        assertTrue(documentXml.contains("w:ascii=\"Vazirmatn\""))
        assertTrue(documentXml.contains("w:pStyle w:val=\"Heading1\""))
        assertTrue(documentXml.contains("<w:b/>"))
        assertTrue(documentXml.contains("<w:i/>"))
        assertTrue(documentXml.contains("<w:tbl>"))
        assertTrue(documentXml.contains("<w:bidiVisual/>"))
        assertTrue(documentXml.contains("<w:tblHeader/>"))
        assertTrue(documentXml.contains("<w:drawing>"))
        assertTrue(documentXml.contains("<wp:inline"))
        assertTrue(documentXml.contains("<a:blip"))
        assertTrue(documentXml.contains("<w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"F6F8FA\"/>"))
        assertTrue(documentXml.contains("w:right=\"360\" w:hanging=\"240\""))

        // Content and formatting preserved as text.
        assertTrue(allText.contains("مشتق و کاربردها"))
        assertTrue(allText.contains("جزوهٔ ریاضی — فصل مشتق"))
        assertTrue(allText.contains("مفهوم مشتق با"))
        assertTrue(allText.contains("نرخ تغییر"))
        assertTrue(allText.contains("حد"))
        assertTrue(allText.contains("مشتق در یک نقطه، شیب خط مماس"))
        assertTrue(allText.contains("تعریف مشتق"))
        assertTrue(allText.contains("تمرین اول حل شد"))
        assertTrue(allText.contains("☑"))
        assertTrue(allText.contains("☐"))
        assertTrue(allText.contains("عنوان"))
        assertTrue(allText.contains("مقدار"))
        assertTrue(allText.contains("fun derivative(x: Double): Double = 2 * x"))
        assertTrue(allText.contains("متن پایانی جزوه."))
        // Voice is only "ویس"; no label, audio file or raw markdown.
        assertEquals(1, runTexts.count { it == "ویس" })
        assertFalse(allText.contains("برچسب ویس"))
        for (raw in listOf(".m4a", "voice-sample", "**", "`", "$", "![", "![[", "\\frac", "\\lim")) {
            assertFalse("Raw marker leaked: $raw", allText.contains(raw))
        }
        assertEquals(-1, allText.indexOf("$"))
        assertFalse(documentXml.contains("assets/img-chart"))

        // Text, list and table layout styles exist in styles.xml.
        val stylesXml = String(entries.getValue("word/styles.xml"), Charsets.UTF_8)
        for (styleId in listOf("Heading1", "Heading2", "Heading3", "Heading4", "Heading5", "Heading6", "Quote", "CodeBlock")) {
            assertTrue("Missing style $styleId", stylesXml.contains("w:styleId=\"$styleId\""))
        }
        assertTrue(stylesXml.contains("w:rFonts w:ascii=\"Vazirmatn\" w:hAnsi=\"Vazirmatn\" w:eastAsia=\"Vazirmatn\" w:cs=\"Vazirmatn\""))

        // Media: chart + inline formula + block formula + two formula table cells, all valid images and no audio.
        val mediaEntries = entries.filterKeys { it.startsWith("word/media/") }
        assertTrue("Expected media images, found ${mediaEntries.keys}", mediaEntries.size >= 4)
        for ((name, data) in mediaEntries) {
            assertTrue("Unexpected media type: $name", name.endsWith(".png") || name.endsWith(".jpg") || name.endsWith(".jpeg"))
            val image = ImageIO.read(ByteArrayInputStream(data))
            assertNotNull("Unreadable image $name", image)
            assertTrue(image.width > 0 && image.height > 0)
        }
        for (name in entries.keys) {
            assertFalse("Audio must never be embedded: $name", name.endsWith(".m4a") || name.endsWith(".mp3") || name.endsWith(".wav") || name.endsWith(".aac"))
        }

        // Embedded Vazirmatn fonts: de-obfuscate with each w:fontKey and compare with the assets.
        assertTrue(String(entries.getValue("word/settings.xml"), Charsets.UTF_8).contains("<w:embedTrueTypeFonts/>"))
        val fontTableDoc = xmlDocs.getValue("word/fontTable.xml")
        val fontTable = String(entries.getValue("word/fontTable.xml"), Charsets.UTF_8)
        assertTrue(fontTable.contains("w:name=\"Vazirmatn\""))
        val fontRels = xmlDocs.getValue("word/_rels/fontTable.xml.rels")
        val relTargets = relationshipTargets(fontRels)
        val embeds = collectElements(fontTableDoc, TEST_W_NS, "embedRegular") + collectElements(fontTableDoc, TEST_W_NS, "embedBold")
        assertEquals(2, embeds.size)
        val expectedFonts = listOf(fonts.regularBytes, fonts.boldBytes)
        embeds.forEachIndexed { index, element ->
            val relId = element.getAttributeNS(TEST_R_NS, "id")
            val fontKey = element.getAttributeNS(TEST_W_NS, "fontKey")
            assertTrue(relId.isNotBlank())
            assertTrue(fontKey.startsWith("{") && fontKey.endsWith("}"))
            val target = relTargets.getValue(relId)
            val obfuscated = entries["word/$target"]
            assertNotNull("Missing embedded font target $target", obfuscated)
            val decoded = deobfuscateFont(obfuscated!!, fontKey)
            assertTrue(decoded.contentEquals(expectedFonts[index]))
            assertTrue(decoded[0] == 0.toByte() && decoded[1] == 1.toByte() && decoded[2] == 0.toByte() && decoded[3] == 0.toByte())
        }

        // All document relationships point to existing parts, and every r:embed exists in rels.
        val docRels = xmlDocs.getValue("word/_rels/document.xml.rels")
        val targets = relationshipTargets(docRels)
        for ((_, target) in targets) {
            assertTrue("Broken relationship target $target", entries.containsKey("word/$target"))
        }
        val embedsInDoc = collectElements(documentDoc, TEST_A_NS, "blip")
            .map { it.getAttributeNS(TEST_R_NS, "embed") }
            .filter { it.isNotBlank() }
        assertTrue(embedsInDoc.size >= 4)
        for (relId in embedsInDoc) assertTrue("Missing image relationship $relId", targets.containsKey(relId))

        // Root package relationships exist.
        val rootRels = relationshipTargets(xmlDocs.getValue("_rels/.rels"))
        for ((_, target) in rootRels) assertTrue("Missing root part $target", entries.containsKey(target))
    }

    @Test
    fun docxOpensWithAnOoxmlReader() {
        val (document, assets) = richExportFixture()
        val bytes = exporter.build(document, assets)
        org.apache.poi.xwpf.usermodel.XWPFDocument(ByteArrayInputStream(bytes)).use { docx ->
            assertTrue("No paragraphs in DOCX", docx.paragraphs.isNotEmpty())
            assertTrue("No tables in DOCX", docx.tables.isNotEmpty())
            assertTrue("No pictures in DOCX", docx.allPictures.isNotEmpty())
            val text = docx.paragraphs.joinToString("\n") { it.text } + "\n" +
                docx.tables.joinToString("\n") { table ->
                    table.rows.joinToString("\n") { row -> row.tableCells.joinToString(" | ") { it.text } }
                }
            assertTrue(text.contains("مشتق و کاربردها"))
            assertTrue(text.contains("ویس"))
            assertTrue(text.contains("مقدار"))
            assertTrue(text.contains("☑"))
            assertTrue(text.contains("☐"))
        }
    }

    @Test
    fun multipleNotesGetAPageBreakAndMissingImagePlaceholder() {
        val document = ExportDocument(
            courseName = "درس",
            notes = listOf(
                ExportNote(
                    id = "a.md",
                    title = "جزوهٔ اول",
                    blocks = listOf(
                        ExportBlock.Paragraph(parseExportInlines("متن اول")),
                        ExportBlock.Image(alt = "عکس", path = "assets/missing.png"),
                    ),
                ),
                ExportNote(
                    id = "b.md",
                    title = "جزوهٔ دوم",
                    blocks = listOf(
                        ExportBlock.Voice,
                        ExportBlock.Paragraph(parseExportInlines("متن دوم")),
                    ),
                ),
            ),
        )
        val bytes = exporter.build(document, emptyMap())
        val entries = unzip(bytes)
        val doc = parseXml(entries.getValue("word/document.xml"))
        val documentXml = String(entries.getValue("word/document.xml"), Charsets.UTF_8)
        val text = collectText(doc, TEST_W_NS, "t")
        assertTrue(documentXml.contains("<w:br w:type=\"page\"/>"))
        assertTrue(text.contains("جزوهٔ اول"))
        assertTrue(text.contains("جزوهٔ دوم"))
        assertTrue(text.contains("عکس پیدا نشد"))
        assertTrue(text.contains("ویس"))
        assertTrue(text.contains("متن دوم"))
        assertTrue(entries.keys.none { it.startsWith("word/media/") })
    }

    private fun unzip(bytes: ByteArray): Map<String, ByteArray> {
        val out = linkedMapOf<String, ByteArray>()
        ZipInputStream(ByteArrayInputStream(bytes)).use { zip ->
            while (true) {
                val entry = zip.nextEntry ?: break
                if (!entry.isDirectory) {
                    val buffer = ByteArrayOutputStream()
                    zip.transferTo(buffer)
                    out[entry.name] = buffer.toByteArray()
                }
            }
        }
        return out
    }

    private fun parseXml(bytes: ByteArray): Document {
        val factory = DocumentBuilderFactory.newInstance().apply {
            isNamespaceAware = true
            setFeature("http://apache.org/xml/features/disallow-doctype-decl", true)
        }
        return factory.newDocumentBuilder().parse(ByteArrayInputStream(bytes))
    }

    private fun collectElements(doc: Document, namespace: String, localName: String): List<Element> {
        val nodes = doc.getElementsByTagNameNS(namespace, localName)
        return (0 until nodes.length).map { nodes.item(it) as Element }
    }

    private fun collectText(doc: Document, namespace: String, localName: String): String =
        collectElements(doc, namespace, localName).joinToString(separator = "") { it.textContent }

    private fun relationshipTargets(doc: Document): Map<String, String> {
        val nodes = doc.getElementsByTagNameNS("*", "Relationship")
        return (0 until nodes.length).associate { index ->
            val element = nodes.item(index) as Element
            element.getAttribute("Id") to element.getAttribute("Target")
        }
    }

    private fun deobfuscateFont(bytes: ByteArray, key: String): ByteArray {
        val hex = key.trim('{', '}').replace("-", "")
        val parsed = ByteArray(16) { index -> hex.substring(index * 2, index * 2 + 2).toInt(16).toByte() }
        val reversed = parsed.reversedArray()
        val out = bytes.copyOf()
        for (i in 0 until minOf(32, out.size)) {
            out[i] = (out[i].toInt() xor reversed[i % 16].toInt()).toByte()
        }
        return out
    }

    companion object {
        private const val TEST_W_NS = "http://schemas.openxmlformats.org/wordprocessingml/2006/main"
        private const val TEST_R_NS = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
        private const val TEST_A_NS = "http://schemas.openxmlformats.org/drawingml/2006/main"
    }
}
