package app.kurumi.ui.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.kurumi.R

// Reson and Vesper share these night, violet, and lavender tones.
val KurumiRed = Color(0xFFB69AFF)
val KurumiViolet = Color(0xFF7540B8)
val KurumiAccentSoft = KurumiRed
val KurumiOnAccent = Color(0xFF07030B)
val KurumiButton = KurumiRed
val KurumiBg = Color(0xFF100817)
val KurumiSurface = Color(0xFF1E1030)
val KurumiSurfaceHigh = Color(0xFF2A1642)
val KurumiPanel = Color(0xFF140B1C)
val KurumiPanelSolid = KurumiPanel
val KurumiEdge = Color(0xFF33204A)
val KurumiEdgeSoft = Color(0xFF24163A)
val KurumiGlassFill = KurumiSurface.copy(alpha = 0.90f)
val KurumiGlassButton = KurumiSurfaceHigh.copy(alpha = 0.92f)
val KurumiGlassButtonEdge = Color(0xFF39234C)
val KurumiText = Color(0xFFF0E8FA)
val KurumiTextDim = Color(0xFFB9A6D3)
val KurumiInactive = Color(0xFFA99AB9)
val KurumiError = Color(0xFFF2A5A5)
val KurumiChipSelected = KurumiSurfaceHigh
val KurumiPink = Color(0xFFE78AE0)
val KurumiGlowViolet = Color(0xFFB69AFF)
val KurumiAuroraViolet = Color(0xFF7B3FE4)
val KurumiAuroraPink = Color(0xFFD6409F)
val KurumiProgressStart = Color(0xFF8F6BFF)

private val KurumiColors = darkColorScheme(
    primary = KurumiRed,
    onPrimary = KurumiOnAccent,
    primaryContainer = KurumiViolet,
    onPrimaryContainer = KurumiText,
    secondary = KurumiAccentSoft,
    onSecondary = KurumiOnAccent,
    secondaryContainer = KurumiSurfaceHigh,
    onSecondaryContainer = KurumiText,
    background = KurumiBg,
    tertiary = KurumiViolet,
    onTertiary = KurumiText,
    onBackground = KurumiText,
    surface = KurumiBg,
    onSurface = KurumiText,
    surfaceVariant = KurumiSurface,
    onSurfaceVariant = KurumiTextDim,
    surfaceContainer = KurumiPanel,
    surfaceContainerHigh = KurumiSurfaceHigh,
    outline = KurumiEdge,
    outlineVariant = KurumiEdge,
    error = KurumiError,
)

@OptIn(ExperimentalTextApi::class)
private fun variable(res: Int, weight: Int) =
    Font(res, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))

/** Inter, the only UI face. */
val BodyFont = FontFamily(
    variable(R.font.inter, 400),
    variable(R.font.inter, 500),
    variable(R.font.inter, 600),
    variable(R.font.inter, 700),
    variable(R.font.inter, 800),
)

/** Fraunces, display/headline/title styles only. */
val DisplayFont = FontFamily(variable(R.font.fraunces, 600))

private val Base = Typography()
private fun TextStyle.display() =
    copy(fontFamily = DisplayFont, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp)

private val KurumiTypography = Typography(
    displayLarge = Base.displayLarge.display(),
    displayMedium = Base.displayMedium.display(),
    displaySmall = Base.displaySmall.display(),
    headlineLarge = Base.headlineLarge.display(),
    headlineMedium = Base.headlineMedium.display(),
    headlineSmall = Base.headlineSmall.display(),
    titleLarge = Base.titleLarge.copy(fontFamily = DisplayFont, fontWeight = FontWeight.SemiBold),
    titleMedium = Base.titleMedium.copy(fontFamily = DisplayFont),
    titleSmall = Base.titleSmall.copy(fontFamily = DisplayFont),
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
        content = { CompositionLocalProvider(LocalContentColor provides KurumiText, content = content) },
    )
}
