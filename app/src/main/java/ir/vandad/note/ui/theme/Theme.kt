package ir.vandad.note.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import ir.vandad.note.data.settings.ThemeMode

private val DarkColorScheme = darkColorScheme(
    primary = NoteColors.DarkBlue,
    onPrimary = NoteColors.DarkBackground,
    primaryContainer = NoteColors.DarkBlue.copy(alpha = 0.16f),
    onPrimaryContainer = NoteColors.DarkBlue,
    secondary = NoteColors.DarkGreen,
    onSecondary = NoteColors.DarkBackground,
    secondaryContainer = NoteColors.DarkGreen.copy(alpha = 0.16f),
    onSecondaryContainer = NoteColors.DarkGreen,
    tertiary = NoteColors.DarkAmber,
    onTertiary = NoteColors.DarkBackground,
    tertiaryContainer = NoteColors.DarkAmber.copy(alpha = 0.16f),
    onTertiaryContainer = NoteColors.DarkAmber,
    background = NoteColors.DarkBackground,
    onBackground = NoteColors.DarkText,
    surface = NoteColors.DarkSurface,
    onSurface = NoteColors.DarkText,
    surfaceVariant = NoteColors.DarkSurface,
    onSurfaceVariant = NoteColors.DarkMuted,
    surfaceContainerLowest = NoteColors.DarkBackground,
    surfaceContainerLow = NoteColors.DarkSurfaceLow,
    surfaceContainer = NoteColors.DarkSurface,
    surfaceContainerHigh = NoteColors.DarkSurfaceHigh,
    surfaceContainerHighest = NoteColors.DarkSurfaceHighest,
    outline = NoteColors.DarkBorder,
    outlineVariant = NoteColors.DarkSurfaceHigh,
    error = NoteColors.DarkRed,
    onError = NoteColors.DarkBackground,
    scrim = Color.Black,
)

private val LightColorScheme = lightColorScheme(
    primary = NoteColors.LightBlue,
    onPrimary = Color.White,
    primaryContainer = NoteColors.LightBlue.copy(alpha = 0.12f),
    onPrimaryContainer = Color(0xFF0550AE),
    secondary = NoteColors.LightGreen,
    onSecondary = Color.White,
    secondaryContainer = NoteColors.LightGreen.copy(alpha = 0.12f),
    onSecondaryContainer = Color(0xFF116329),
    tertiary = NoteColors.LightAmber,
    onTertiary = Color.White,
    tertiaryContainer = NoteColors.LightAmber.copy(alpha = 0.12f),
    onTertiaryContainer = Color(0xFF7D4E00),
    background = NoteColors.LightBackground,
    onBackground = NoteColors.LightText,
    surface = NoteColors.LightSurface,
    onSurface = NoteColors.LightText,
    surfaceVariant = NoteColors.LightSurface,
    onSurfaceVariant = NoteColors.LightMuted,
    surfaceContainerLowest = NoteColors.LightBackground,
    surfaceContainerLow = NoteColors.LightBackground,
    surfaceContainer = NoteColors.LightSurface,
    surfaceContainerHigh = NoteColors.LightSurfaceHigh,
    surfaceContainerHighest = NoteColors.LightSurfaceHighest,
    outline = NoteColors.LightBorder,
    outlineVariant = NoteColors.LightSurfaceHigh,
    error = NoteColors.LightRed,
    onError = Color.White,
    scrim = Color.Black,
)

/** Varied corner radii: crisp toolbar pills, softer hero cards and sheets. */
val NoteShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

val LocalExtendedColors = staticCompositionLocalOf { DarkExtendedColors }

/** Convenience accessor for the extended color tokens. */
object NoteTheme {
    val colors: ExtendedColors
        @Composable
        @ReadOnlyComposable
        get() = LocalExtendedColors.current
}

@Composable
fun NoteTheme(
    mode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit,
) {
    val dark = when (mode) {
        ThemeMode.DARK -> true
        ThemeMode.LIGHT -> false
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
    }
    val colorScheme = if (dark) DarkColorScheme else LightColorScheme
    val extendedColors = if (dark) DarkExtendedColors else LightExtendedColors
    val fontFamily = rememberVazirmatnFontFamily()
    val typography = remember(fontFamily) { noteTypography(fontFamily) }

    CompositionLocalProvider(
        LocalExtendedColors provides extendedColors,
        LocalLayoutDirection provides LayoutDirection.Rtl,
    ) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = NoteShapes,
            content = content,
        )
    }
}
