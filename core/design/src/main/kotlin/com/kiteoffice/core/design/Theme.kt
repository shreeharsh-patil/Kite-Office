package com.kiteoffice.core.design

import android.app.Activity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import java.util.Locale

/*
 * Kite design tokens.
 *
 * The app is drawn in ink on neutral paper. Primary actions are solid ink, one signal colour is
 * reserved for the brand mark, the caret and things that need attention, and each document type
 * owns one muted pigment. There is deliberately no blue or purple in the interface.
 */

/** Holds the active appearance so tokens resolve correctly in composables and in draw code. */
private object KiteAppearance {
    var dark by mutableStateOf(false)
}

private fun tone(light: Long, dark: Long): Color = Color(if (KiteAppearance.dark) dark else light)

// Fixed pigments. These never change with the theme.
val Ink = Color(0xFF141413)
val Paper = Color(0xFFF4F4F2)

// Dark surfaces, also used by chrome that stays dark in both themes (presenting, immersive reading).
val DarkCanvas = Color(0xFF0C0C0C)
val DarkSurface = Color(0xFF161616)
val DarkElevated = Color(0xFF212121)
val DarkHairline = Color(0xFF2C2C2B)

/** Solid fill for the main action on a screen: ink on light, paper on dark. */
val KiteAction: Color get() = tone(0xFF141413, 0xFFF4F4F2)

/** Reserved for the brand mark, the text caret and items that need attention. */
val KiteSignal: Color get() = tone(0xFFE2461F, 0xFFFF6B47)

// Document pigments and their soft tints.
val DocInk: Color get() = tone(0xFF2B2B29, 0xFFE4E3DE)
val DocInkSoft: Color get() = tone(0xFFE7E7E3, 0xFF2A2A28)
val SheetGreen: Color get() = tone(0xFF1C6B49, 0xFF63BC90)
val SheetGreenSoft: Color get() = tone(0xFFDFECE5, 0xFF18291F)
val SlidesOrange: Color get() = tone(0xFFB0650A, 0xFFEFA94A)
val SlidesOrangeSoft: Color get() = tone(0xFFF6E9D3, 0xFF2E2313)
val PdfRed: Color get() = tone(0xFFB5341C, 0xFFF0785F)
val PdfRedSoft: Color get() = tone(0xFFF7E2DD, 0xFF311B16)
val ToolTone: Color get() = tone(0xFF6A665C, 0xFFB9B4A7)
val ToolToneSoft: Color get() = tone(0xFFEBE9E3, 0xFF252420)

/** Readable foreground for anything placed on a solid [container]. */
fun onTone(container: Color): Color = if (container.luminance() > 0.32f) Ink else Color.White

fun formatAccentColor(extension: String): Color = when (extension.trim().removePrefix(".").lowercase(Locale.ROOT)) {
    "doc", "docx", "odt", "rtf", "txt", "md", "markdown" -> DocInk
    "xls", "xlsx", "ods", "csv", "tsv" -> SheetGreen
    "ppt", "pptx", "odp" -> SlidesOrange
    "pdf" -> PdfRed
    else -> ToolTone
}

fun formatSoftColor(extension: String): Color = when (extension.trim().removePrefix(".").lowercase(Locale.ROOT)) {
    "doc", "docx", "odt", "rtf", "txt", "md", "markdown" -> DocInkSoft
    "xls", "xlsx", "ods", "csv", "tsv" -> SheetGreenSoft
    "ppt", "pptx", "odp" -> SlidesOrangeSoft
    "pdf" -> PdfRedSoft
    else -> ToolToneSoft
}

fun formatShortCode(extension: String): String = when (val ext = extension.trim().removePrefix(".").lowercase(Locale.ROOT)) {
    "markdown" -> "MD"
    "" -> "FILE"
    else -> ext.uppercase(Locale.ROOT).take(4)
}

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark"),
}

private val LightColors = lightColorScheme(
    primary = Color(0xFF141413),
    onPrimary = Color(0xFFFFFFFF),
    primaryContainer = Color(0xFFE6E6E2),
    onPrimaryContainer = Color(0xFF141413),
    secondary = Color(0xFFE2461F),
    onSecondary = Color(0xFFFFFFFF),
    secondaryContainer = Color(0xFFE6E6E2),
    onSecondaryContainer = Color(0xFF141413),
    tertiary = Color(0xFF1C6B49),
    onTertiary = Color(0xFFFFFFFF),
    tertiaryContainer = Color(0xFFDFECE5),
    onTertiaryContainer = Color(0xFF0E3524),
    background = Color(0xFFF4F4F2),
    onBackground = Color(0xFF141413),
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF141413),
    surfaceVariant = Color(0xFFEBEBE8),
    onSurfaceVariant = Color(0xFF66665F),
    surfaceTint = Color(0xFFFFFFFF),
    surfaceBright = Color(0xFFFFFFFF),
    surfaceDim = Color(0xFFE4E4E0),
    surfaceContainerLowest = Color(0xFFFFFFFF),
    surfaceContainerLow = Color(0xFFFBFBFA),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFFFFFFF),
    surfaceContainerHighest = Color(0xFFEBEBE8),
    inverseSurface = Color(0xFF1D1D1C),
    inverseOnSurface = Color(0xFFF4F4F2),
    inversePrimary = Color(0xFFF4F4F2),
    outline = Color(0xFFBDBDB7),
    outlineVariant = Color(0xFFDFDFDA),
    error = Color(0xFFB3261E),
    onError = Color(0xFFFFFFFF),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFF4F4F2),
    onPrimary = Color(0xFF141413),
    primaryContainer = Color(0xFF2E2E2D),
    onPrimaryContainer = Color(0xFFF4F4F2),
    secondary = Color(0xFFFF6B47),
    onSecondary = Color(0xFF141413),
    secondaryContainer = Color(0xFF2E2E2D),
    onSecondaryContainer = Color(0xFFF4F4F2),
    tertiary = Color(0xFF63BC90),
    onTertiary = Color(0xFF0B2117),
    tertiaryContainer = Color(0xFF18291F),
    onTertiaryContainer = Color(0xFFCBEBDB),
    background = DarkCanvas,
    onBackground = Color(0xFFF1F1EE),
    surface = DarkSurface,
    onSurface = Color(0xFFF1F1EE),
    surfaceVariant = DarkElevated,
    onSurfaceVariant = Color(0xFFA1A19B),
    surfaceTint = DarkSurface,
    surfaceBright = Color(0xFF2E2E2D),
    surfaceDim = DarkCanvas,
    surfaceContainerLowest = Color(0xFF080808),
    surfaceContainerLow = Color(0xFF131313),
    surfaceContainer = Color(0xFF1A1A1A),
    surfaceContainerHigh = Color(0xFF1E1E1E),
    surfaceContainerHighest = Color(0xFF262626),
    inverseSurface = Color(0xFFF4F4F2),
    inverseOnSurface = Color(0xFF141413),
    inversePrimary = Color(0xFF141413),
    outline = Color(0xFF474745),
    outlineVariant = DarkHairline,
    error = Color(0xFFFF8A7A),
    onError = Color(0xFF3B0A04),
)

/** Variable fonts fall back to their default axis (Manrope's is weight 200), so every weight must be requested explicitly. */
@OptIn(ExperimentalTextApi::class)
private fun variableFont(resId: Int, weight: FontWeight, style: FontStyle = FontStyle.Normal) =
    Font(resId, weight, style, variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)))

val Manrope = FontFamily(
    variableFont(R.font.manrope, FontWeight.Normal),
    variableFont(R.font.manrope, FontWeight.Medium),
    variableFont(R.font.manrope, FontWeight.SemiBold),
    variableFont(R.font.manrope, FontWeight.Bold),
    variableFont(R.font.manrope, FontWeight.ExtraBold),
)

val Newsreader = FontFamily(
    variableFont(R.font.newsreader, FontWeight.Normal),
    variableFont(R.font.newsreader, FontWeight.Medium),
    variableFont(R.font.newsreader, FontWeight.Bold),
    variableFont(R.font.newsreader_italic, FontWeight.Normal, FontStyle.Italic),
    variableFont(R.font.newsreader_italic, FontWeight.Medium, FontStyle.Italic),
)

object KiteType {
    val display = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 38.sp, lineHeight = 42.sp, letterSpacing = (-1.4).sp)
    val title = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 28.sp, lineHeight = 34.sp, letterSpacing = (-0.9).sp)
    val heading = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 19.sp, lineHeight = 25.sp, letterSpacing = (-0.4).sp)
    val body = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp, letterSpacing = 0.sp)
}

val KiteShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

private val KiteTypography = Typography(
    displayLarge = KiteType.display,
    displayMedium = KiteType.display.copy(fontSize = 34.sp, lineHeight = 38.sp),
    displaySmall = KiteType.display.copy(fontSize = 30.sp, lineHeight = 35.sp, letterSpacing = (-1).sp),
    headlineLarge = KiteType.title,
    headlineMedium = KiteType.title.copy(fontSize = 24.sp, lineHeight = 30.sp, letterSpacing = (-0.7).sp),
    headlineSmall = KiteType.title.copy(fontSize = 21.sp, lineHeight = 27.sp, letterSpacing = (-0.5).sp),
    titleLarge = KiteType.heading,
    titleMedium = KiteType.heading.copy(fontSize = 16.sp, lineHeight = 22.sp, letterSpacing = (-0.2).sp),
    titleSmall = KiteType.heading.copy(fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = (-0.1).sp),
    bodyLarge = KiteType.body.copy(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = KiteType.body,
    bodySmall = KiteType.body.copy(fontSize = 13.sp, lineHeight = 18.sp),
    labelLarge = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 18.sp, letterSpacing = 0.sp),
    labelMedium = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 12.5.sp, lineHeight = 16.sp, letterSpacing = 0.sp),
    labelSmall = TextStyle(fontFamily = Manrope, fontWeight = FontWeight.SemiBold, fontSize = 11.5.sp, lineHeight = 14.sp, letterSpacing = 0.sp),
)

@Composable
fun KiteTheme(darkTheme: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    if (KiteAppearance.dark != darkTheme) KiteAppearance.dark = darkTheme
    val colors = if (darkTheme) DarkColors else LightColors
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !darkTheme
                WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !darkTheme
            }
        }
    }
    MaterialTheme(
        colorScheme = colors,
        typography = KiteTypography,
        shapes = KiteShapes,
        content = content,
    )
}
