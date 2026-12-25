package ir.vandad.note.export

import android.content.Context
import android.graphics.Typeface
import com.conamobile.pdfkmp.style.PdfFont
import java.io.ByteArrayOutputStream

/** Font faces used by the exporters. All come from app assets or the system. */
enum class ExportFace {
    REGULAR, MEDIUM, SEMIBOLD, BOLD, MONO;

    fun pdfFont(fonts: ExportFonts, containsPersian: Boolean): PdfFont = when (this) {
        REGULAR -> fonts.pdfRegular
        MEDIUM -> fonts.pdfMedium
        SEMIBOLD -> fonts.pdfSemibold
        BOLD -> fonts.pdfBold
        MONO -> if (containsPersian) fonts.pdfRegular else PdfFont.System("monospace")
    }
}

/** Loads Vazirmatn from assets for PDF embedding, Word embedding and text measuring. */
class ExportFonts(context: Context) {
    private val appContext = context.applicationContext

    val regularBytes: ByteArray = readAsset("fonts/Vazirmatn-Regular.ttf")
    val mediumBytes: ByteArray = readAsset("fonts/Vazirmatn-Medium.ttf")
    val semiboldBytes: ByteArray = readAsset("fonts/Vazirmatn-SemiBold.ttf")
    val boldBytes: ByteArray = readAsset("fonts/Vazirmatn-Bold.ttf")

    val pdfRegular = PdfFont.Custom("NoteVazirmatnRegular", regularBytes)
    val pdfMedium = PdfFont.Custom("NoteVazirmatnMedium", mediumBytes)
    val pdfSemibold = PdfFont.Custom("NoteVazirmatnSemiBold", semiboldBytes)
    val pdfBold = PdfFont.Custom("NoteVazirmatnBold", boldBytes)

    private val typefaces: Map<ExportFace, Typeface> by lazy {
        mapOf(
            ExportFace.REGULAR to loadTypeface("fonts/Vazirmatn-Regular.ttf"),
            ExportFace.MEDIUM to loadTypeface("fonts/Vazirmatn-Medium.ttf"),
            ExportFace.SEMIBOLD to loadTypeface("fonts/Vazirmatn-SemiBold.ttf"),
            ExportFace.BOLD to loadTypeface("fonts/Vazirmatn-Bold.ttf"),
            ExportFace.MONO to runCatching { Typeface.create("monospace", Typeface.NORMAL) }
                .getOrElse { Typeface.MONOSPACE },
        )
    }

    fun typeface(face: ExportFace): Typeface = typefaces.getValue(face)

    private fun loadTypeface(path: String): Typeface =
        runCatching { Typeface.createFromAsset(appContext.assets, path) }
            .getOrElse { Typeface.DEFAULT }

    private fun readAsset(path: String): ByteArray {
        val bytes = appContext.assets.open(path).use { input ->
            val out = ByteArrayOutputStream()
            input.copyTo(out)
            out.toByteArray()
        }
        require(bytes.isNotEmpty()) { "Font asset is empty: $path" }
        return bytes
    }
}
