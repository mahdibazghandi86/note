package ir.vandad.note.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import ir.vandad.note.data.vault.CourseColor

/** GitHub-style palette chosen for the app. */
object NoteColors {
    // Dark theme (default)
    val DarkBackground = Color(0xFF0D1117)
    val DarkSurface = Color(0xFF161B22)
    val DarkSurfaceLow = Color(0xFF10151C)
    val DarkSurfaceHigh = Color(0xFF1C232D)
    val DarkSurfaceHighest = Color(0xFF232C38)
    val DarkBorder = Color(0xFF30363D)
    val DarkText = Color(0xFFE6EDF3)
    val DarkMuted = Color(0xFF8B949E)
    val DarkBlue = Color(0xFF58A6FF)
    val DarkGreen = Color(0xFF3FB950)
    val DarkAmber = Color(0xFFD29922)
    val DarkRed = Color(0xFFF85149)

    // Light theme
    val LightBackground = Color(0xFFFFFFFF)
    val LightSurface = Color(0xFFF6F8FA)
    val LightSurfaceHigh = Color(0xFFEEF1F4)
    val LightSurfaceHighest = Color(0xFFE6EAEF)
    val LightBorder = Color(0xFFD0D7DE)
    val LightText = Color(0xFF1F2328)
    val LightMuted = Color(0xFF656D76)
    val LightBlue = Color(0xFF0969DA)
    val LightGreen = Color(0xFF1A7F37)
    val LightAmber = Color(0xFF9A6700)
    val LightRed = Color(0xFFCF222E)

    // Course colors that stay readable on both themes
    val CourseBlueDark = Color(0xFF58A6FF)
    val CourseGreenDark = Color(0xFF3FB950)
    val CourseAmberDark = Color(0xFFD29922)
    val CourseVioletDark = Color(0xFFA371F7)
    val CourseRoseDark = Color(0xFFF778BA)
    val CourseTealDark = Color(0xFF39C5CF)

    val CourseBlueLight = Color(0xFF0969DA)
    val CourseGreenLight = Color(0xFF1A7F37)
    val CourseAmberLight = Color(0xFF9A6700)
    val CourseVioletLight = Color(0xFF8250DF)
    val CourseRoseLight = Color(0xFFBF3989)
    val CourseTealLight = Color(0xFF1B7C83)
}

/** Extended color tokens that Material 3 roles do not cover. */
@Immutable
data class ExtendedColors(
    val isDark: Boolean,
    val border: Color,
    val muted: Color,
    val success: Color,
    val warning: Color,
    val codeSurface: Color,
    val courseBlue: Color,
    val courseGreen: Color,
    val courseAmber: Color,
    val courseViolet: Color,
    val courseRose: Color,
    val courseTeal: Color,
)

val DarkExtendedColors = ExtendedColors(
    isDark = true,
    border = NoteColors.DarkBorder,
    muted = NoteColors.DarkMuted,
    success = NoteColors.DarkGreen,
    warning = NoteColors.DarkAmber,
    codeSurface = NoteColors.DarkSurfaceLow,
    courseBlue = NoteColors.CourseBlueDark,
    courseGreen = NoteColors.CourseGreenDark,
    courseAmber = NoteColors.CourseAmberDark,
    courseViolet = NoteColors.CourseVioletDark,
    courseRose = NoteColors.CourseRoseDark,
    courseTeal = NoteColors.CourseTealDark,
)

val LightExtendedColors = ExtendedColors(
    isDark = false,
    border = NoteColors.LightBorder,
    muted = NoteColors.LightMuted,
    success = NoteColors.LightGreen,
    warning = NoteColors.LightAmber,
    codeSurface = NoteColors.LightSurface,
    courseBlue = NoteColors.CourseBlueLight,
    courseGreen = NoteColors.CourseGreenLight,
    courseAmber = NoteColors.CourseAmberLight,
    courseViolet = NoteColors.CourseVioletLight,
    courseRose = NoteColors.CourseRoseLight,
    courseTeal = NoteColors.CourseTealLight,
)

/** The accent color of a course in the current theme. */
fun ExtendedColors.colorFor(color: CourseColor): Color = when (color) {
    CourseColor.BLUE -> courseBlue
    CourseColor.GREEN -> courseGreen
    CourseColor.AMBER -> courseAmber
    CourseColor.VIOLET -> courseViolet
    CourseColor.ROSE -> courseRose
    CourseColor.TEAL -> courseTeal
}
