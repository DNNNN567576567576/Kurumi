package app.kurumi.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import app.kurumi.R

// Kurumi dark-violet palette. Surfaces are near-black violet; accents run violet -> magenta.
val KurumiRed = Color(0xFFE040FB) // Primary neon magenta-violet accent
val KurumiViolet = Color(0xFF9C27B0) // Deep violet glow
val KurumiPink = Color(0xFFF48FB1) // Pastel lavender-pink highlight
val KurumiBg = Color(0xFF0B0714) // App background
val KurumiSurface = Color(0xFF1A112B) // Card surface
val KurumiSurfaceHigh = Color(0xFF271940) // Elevated container

/** Glass surface used by bars, buttons, dialogs and cards (translucent dark violet). */
val KurumiPanel = Color(0xE61A112B)
val KurumiPanelSolid = Color(0xFF171027)
val KurumiEdge = Color(0xFF3B2563)
val KurumiEdgeSoft = Color(0x663B2563)
val KurumiText = Color(0xFFF5EEFF)
val KurumiTextDim = Color(0xFFB9A6D6)

/** Violet -> magenta gradient shared by progress bars, primary buttons and selected chips. */
val KurumiGradient = listOf(Color(0xFF5E1D9E), Color(0xFFA62DE8), Color(0xFFE040FB))

private val KurumiColors = darkColorScheme(
    primary = KurumiRed,
    onPrimary = Color(0xFF12071F),
    primaryContainer = Color(0xFF3A1A66),
    onPrimaryContainer = Color(0xFFF3E5FF),
    secondary = KurumiPink,
    onSecondary = Color(0xFF1A0E29),
    secondaryContainer = KurumiSurfaceHigh,
    onSecondaryContainer = Color(0xFFF3E5F5),
    background = KurumiBg,
    onBackground = KurumiText,
    surface = Color(0xFF120B1F),
    onSurface = KurumiText,
    surfaceVariant = KurumiSurface,
    onSurfaceVariant = KurumiTextDim,
    surfaceContainer = KurumiSurface,
    surfaceContainerHigh = KurumiSurfaceHigh,
    outline = KurumiEdge,
    outlineVariant = Color(0xFF2A1A47),
    error = Color(0xFFFF5252),
)

@OptIn(ExperimentalTextApi::class)
private fun variable(res: Int, weight: Int) =
    Font(res, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))

/** Pixel display face for titles and section headers. */
val PixelFont = FontFamily(
    variable(R.font.pixelify_sans, 400),
    variable(R.font.pixelify_sans, 500),
    variable(R.font.pixelify_sans, 600),
    variable(R.font.pixelify_sans, 700),
)

/** Clean UI face for everything you read. */
val BodyFont = FontFamily(
    variable(R.font.inter, 400),
    variable(R.font.inter, 500),
    variable(R.font.inter, 600),
    variable(R.font.inter, 700),
    variable(R.font.inter, 800),
)

private val Base = Typography()
private val KurumiTypography = Typography(
    displayLarge = Base.displayLarge.copy(fontFamily = PixelFont),
    displayMedium = Base.displayMedium.copy(fontFamily = PixelFont),
    displaySmall = Base.displaySmall.copy(fontFamily = PixelFont),
    headlineLarge = Base.headlineLarge.copy(fontFamily = PixelFont),
    headlineMedium = Base.headlineMedium.copy(fontFamily = PixelFont),
    headlineSmall = Base.headlineSmall.copy(fontFamily = PixelFont),
    titleLarge = Base.titleLarge.copy(fontFamily = PixelFont),
    titleMedium = Base.titleMedium.copy(fontFamily = BodyFont),
    titleSmall = Base.titleSmall.copy(fontFamily = BodyFont),
    bodyLarge = Base.bodyLarge.copy(fontFamily = BodyFont),
    bodyMedium = Base.bodyMedium.copy(fontFamily = BodyFont),
    bodySmall = Base.bodySmall.copy(fontFamily = BodyFont),
    labelLarge = Base.labelLarge.copy(fontFamily = BodyFont),
    labelMedium = Base.labelMedium.copy(fontFamily = BodyFont),
    labelSmall = Base.labelSmall.copy(fontFamily = BodyFont),
)

@Composable
fun KurumiTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = KurumiColors,
        typography = KurumiTypography,
        content = content,
    )
}
