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

// "Aurora glass" palette: purple light behind frosted white-alpha glass.
val KurumiRed = Color(0xFFD8B4FE) // Accent (lavender): progress, active icons, links
val KurumiAccentSoft = Color(0xFFE9D5FF) // Selected chip text
val KurumiOnAccent = Color(0xFF1E1229) // Text/icon on lavender button
val KurumiButton = Color(0xFFE9D5FF) // Primary button fill
val KurumiBg = Color(0xFF0D0716) // Aurora base / window tint
val KurumiSurface = Color(0xFF24172F) // Poster placeholder
val KurumiSurfaceHigh = Color(0xFF2B1B3A) // Elevated container
val KurumiPanel = Color(0xFF160C22) // Strong glass fill (used at 78%)
val KurumiPanelSolid = KurumiPanel
val KurumiEdge = Color.White.copy(alpha = 0.14f) // Glass hairline
val KurumiEdgeSoft = Color.White.copy(alpha = 0.12f)
val KurumiGlassFill = Color.White.copy(alpha = 0.07f)
val KurumiGlassButton = Color.White.copy(alpha = 0.10f)
val KurumiGlassButtonEdge = Color.White.copy(alpha = 0.18f)
val KurumiText = Color(0xFFF3ECFF)
val KurumiTextDim = Color(0xFFB9A6D6)
val KurumiInactive = Color(0xFFB9A6D6)
val KurumiError = Color(0xFFF2A5A5)
val KurumiChipSelected = Color.White.copy(alpha = 0.18f)

private val KurumiColors = darkColorScheme(
    primary = KurumiRed,
    onPrimary = KurumiOnAccent,
    primaryContainer = KurumiSurfaceHigh,
    onPrimaryContainer = KurumiText,
    secondary = KurumiAccentSoft,
    onSecondary = KurumiOnAccent,
    secondaryContainer = KurumiSurfaceHigh,
    onSecondaryContainer = KurumiText,
    background = Color.Transparent,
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

private val Base = Typography()
private fun TextStyle.display() =
    copy(fontFamily = BodyFont, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.2).sp)

private val KurumiTypography = Typography(
    displayLarge = Base.displayLarge.display(),
    displayMedium = Base.displayMedium.display(),
    displaySmall = Base.displaySmall.display(),
    headlineLarge = Base.headlineLarge.display(),
    headlineMedium = Base.headlineMedium.display(),
    headlineSmall = Base.headlineSmall.display(),
    titleLarge = Base.titleLarge.copy(fontFamily = BodyFont, fontWeight = FontWeight.SemiBold),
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
        content = { CompositionLocalProvider(LocalContentColor provides KurumiText, content = content) },
    )
}
