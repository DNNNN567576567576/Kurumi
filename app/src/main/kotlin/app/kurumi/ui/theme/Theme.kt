package app.kurumi.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily

// Kurumi Pixel-Goth Violet / Neon Magenta Palette
val KurumiRed = Color(0xFFE040FB) // Primary neon magenta-violet accent
val KurumiViolet = Color(0xFF9C27B0) // Deep violet glow
val KurumiPink = Color(0xFFF48FB1) // Pastel lavender-pink highlight
val KurumiBg = Color(0xFF0E0918) // Midnight purple-black background
val KurumiSurface = Color(0xFF1A112B) // Deep violet-plum card surface
val KurumiSurfaceHigh = Color(0xFF271940) // Elevated purple container

private val KurumiColors = darkColorScheme(
    primary = KurumiRed,
    onPrimary = Color(0xFF12071F),
    primaryContainer = Color(0xFF4A148C),
    onPrimaryContainer = Color(0xFFFCE4EC),
    secondary = KurumiPink,
    onSecondary = Color(0xFF1A0E29),
    secondaryContainer = KurumiSurfaceHigh,
    onSecondaryContainer = Color(0xFFF3E5F5),
    background = KurumiBg,
    onBackground = Color(0xFFF5EEFF),
    surface = Color(0xFF140D22),
    onSurface = Color(0xFFF5EEFF),
    surfaceVariant = KurumiSurface,
    onSurfaceVariant = Color(0xFFCBB6E2),
    surfaceContainer = KurumiSurface,
    surfaceContainerHigh = KurumiSurfaceHigh,
    outline = Color(0xFF5E3B8C),
    error = Color(0xFFFF5252),
)

private val BaseTypography = Typography()
private val KurumiPixelTypography = Typography(
    displayLarge = BaseTypography.displayLarge.copy(fontFamily = FontFamily.Monospace),
    displayMedium = BaseTypography.displayMedium.copy(fontFamily = FontFamily.Monospace),
    displaySmall = BaseTypography.displaySmall.copy(fontFamily = FontFamily.Monospace),
    headlineLarge = BaseTypography.headlineLarge.copy(fontFamily = FontFamily.Monospace),
    headlineMedium = BaseTypography.headlineMedium.copy(fontFamily = FontFamily.Monospace),
    headlineSmall = BaseTypography.headlineSmall.copy(fontFamily = FontFamily.Monospace),
    titleLarge = BaseTypography.titleLarge.copy(fontFamily = FontFamily.Monospace),
    titleMedium = BaseTypography.titleMedium.copy(fontFamily = FontFamily.Monospace),
    titleSmall = BaseTypography.titleSmall.copy(fontFamily = FontFamily.Monospace),
    labelLarge = BaseTypography.labelLarge.copy(fontFamily = FontFamily.Monospace),
    labelMedium = BaseTypography.labelMedium.copy(fontFamily = FontFamily.Monospace),
    labelSmall = BaseTypography.labelSmall.copy(fontFamily = FontFamily.Monospace),
)

@Composable
fun KurumiTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = KurumiColors,
        typography = KurumiPixelTypography,
        content = content,
    )
}
