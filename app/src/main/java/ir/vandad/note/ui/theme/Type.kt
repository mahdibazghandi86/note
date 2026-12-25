package ir.vandad.note.ui.theme

import android.content.res.AssetManager
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Loads Vazirmatn from assets/fonts. Falls back to the system font if missing. */
@Composable
fun rememberVazirmatnFontFamily(): FontFamily? {
    val assets: AssetManager = LocalContext.current.assets
    return remember(assets) {
        val available = listOf(
            "fonts/Vazirmatn-Regular.ttf",
            "fonts/Vazirmatn-Medium.ttf",
            "fonts/Vazirmatn-SemiBold.ttf",
            "fonts/Vazirmatn-Bold.ttf",
        ).all { path ->
            runCatching { assets.open(path).close() }.isSuccess
        }
        if (!available) return@remember null

        FontFamily(
            Font("fonts/Vazirmatn-Regular.ttf", assets, FontWeight.Normal),
            Font("fonts/Vazirmatn-Medium.ttf", assets, FontWeight.Medium),
            Font("fonts/Vazirmatn-SemiBold.ttf", assets, FontWeight.SemiBold),
            Font("fonts/Vazirmatn-Bold.ttf", assets, FontWeight.Bold),
        )
    }
}

/**
 * A real hierarchy for a reading and writing app: big confident page titles,
 * clearly separated section titles, and a roomy body size for Persian text.
 */
fun noteTypography(family: FontFamily?): Typography {
    val font = family ?: FontFamily.Default

    fun style(
        size: Int,
        lineHeight: Int,
        weight: FontWeight,
        letterSpacing: Double = 0.0,
    ) = TextStyle(
        fontFamily = font,
        fontSize = size.sp,
        lineHeight = lineHeight.sp,
        fontWeight = weight,
        letterSpacing = letterSpacing.sp,
    )

    return Typography(
        displayLarge = style(42, 52, FontWeight.Bold),
        displayMedium = style(36, 46, FontWeight.Bold),
        displaySmall = style(30, 40, FontWeight.Bold),
        headlineLarge = style(28, 38, FontWeight.Bold),
        headlineMedium = style(24, 34, FontWeight.Bold),
        headlineSmall = style(20, 30, FontWeight.SemiBold),
        titleLarge = style(19, 28, FontWeight.SemiBold),
        titleMedium = style(16, 24, FontWeight.Medium),
        titleSmall = style(14, 22, FontWeight.Medium),
        bodyLarge = style(16, 28, FontWeight.Normal),
        bodyMedium = style(14, 24, FontWeight.Normal),
        bodySmall = style(13, 22, FontWeight.Normal),
        labelLarge = style(14, 20, FontWeight.SemiBold),
        labelMedium = style(12, 18, FontWeight.Medium, 0.2),
        labelSmall = style(11, 16, FontWeight.Medium, 0.3),
    )
}

/** For numbers that sit next to each other, so digits do not jump. */
val TabularNumbers = TextStyle(fontFeatureSettings = "tnum")
