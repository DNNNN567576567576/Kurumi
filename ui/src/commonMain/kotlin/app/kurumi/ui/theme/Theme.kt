package app.kurumi.ui.theme

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import app.kurumi.ui.res.Res
import app.kurumi.ui.res.dela_gothic_one
import app.kurumi.ui.res.space_mono_bold
import app.kurumi.ui.res.space_mono_regular
import app.kurumi.ui.res.zen_kaku_bold
import app.kurumi.ui.res.zen_kaku_regular
import org.jetbrains.compose.resources.Font

// Midnight Video palette: ink background, lavender keys, magenta seals.
val KurumiRed = Color(0xFFB69AFF)
val KurumiViolet = Color(0xFF7540B8)
val KurumiAccentSoft = KurumiRed
val KurumiOnAccent = Color(0xFF1A0B2E)
val KurumiBg = Color(0xFF0B0716)
val KurumiSurface = Color(0xFF1E1233)
val KurumiSurfaceHigh = Color(0xFF2A1846)
val KurumiPanel = Color(0xFF140B26)
val KurumiEdge = Color(0xFF3A1E66)
val KurumiText = Color(0xFFEDE3FF)
val KurumiTextDim = Color(0xFF8E7BB5)
val KurumiInactive = KurumiTextDim
val KurumiError = Color(0xFFF2A5A5)
val KurumiChipSelected = KurumiSurfaceHigh
val KurumiPink = Color(0xFFE78AE0)
val KurumiCream = Color(0xFFEDE3FF)
val KurumiKeyShadow = Color(0xFF5B3A9E)
val KurumiAuroraViolet = Color(0xFF7B3FE4)
val KurumiAuroraPink = Color(0xFFD6409F)

private fun duotoneMatrix(): FloatArray {
    // L = .299r+.587g+.114b; Lc = 1.2*(L-.5)+.5; out = S + Lc*(H-S). Offset folds in the -0.1 (1.2*-.5+.5).
    val s = floatArrayOf(0x12 / 255f, 0x07 / 255f, 0x26 / 255f)
    val h = floatArrayOf(0xCF / 255f, 0xC0 / 255f, 0xEE / 255f)
    val m = FloatArray(20)
    for (c in 0..2) {
        val d = h[c] - s[c]
        val k = 1.2f * d
        m[c * 5] = k * 0.299f; m[c * 5 + 1] = k * 0.587f; m[c * 5 + 2] = k * 0.114f
        m[c * 5 + 4] = (s[c] + d * -0.1f) * 255f
    }
    m[18] = 1f
    return m
}

/** Violet wash: out = 0.35*original + 0.65*duotone(#120726 -> #CFC0EE, contrast 1.2), so artwork keeps some colour. */
val KurumiDuotone: ColorFilter = ColorFilter.colorMatrix(
    ColorMatrix(duotoneMatrix().also { m ->
        for (i in m.indices) m[i] *= 0.65f
        for (c in 0..2) m[c * 6] += 0.35f
        m[18] = 1f
    }),
)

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

// Compose Multiplatform resource fonts are loaded in composition, hence the @Composable getters.

/** Dela Gothic One, display/headline/title styles; the face has a single weight. */
val KurumiDisplay: FontFamily
    @Composable get() = FontFamily(Font(Res.font.dela_gothic_one, FontWeight.Normal))

/** Space Mono, labels and on-screen-display text. */
val KurumiMono: FontFamily
    @Composable get() = FontFamily(
        Font(Res.font.space_mono_regular, FontWeight.Normal),
        Font(Res.font.space_mono_bold, FontWeight.Bold),
    )

/** Zen Kaku Gothic New, body copy. */
private val Zen: FontFamily
    @Composable get() = FontFamily(
        Font(Res.font.zen_kaku_regular, FontWeight.Normal),
        Font(Res.font.zen_kaku_bold, FontWeight.Bold),
    )

private val Base = Typography()
private val HardShadow = Shadow(Color(0xFF3A1E66), Offset(4f, 4f), blurRadius = 0f)
private fun TextStyle.display(f: FontFamily, shadow: Boolean = true) =
    copy(fontFamily = f, fontWeight = FontWeight.Normal, letterSpacing = 0.sp, shadow = if (shadow) HardShadow else null)
private fun TextStyle.zen(f: FontFamily) = copy(fontFamily = f)
private fun TextStyle.mono(f: FontFamily) = copy(fontFamily = f, letterSpacing = 0.5.sp)

@Composable
private fun kurumiTypography(): Typography {
    val d = KurumiDisplay
    val z = Zen
    val m = KurumiMono
    return remember(d, z, m) {
        Typography(
            displayLarge = Base.displayLarge.display(d),
            displayMedium = Base.displayMedium.display(d),
            displaySmall = Base.displaySmall.display(d),
            headlineLarge = Base.headlineLarge.display(d),
            headlineMedium = Base.headlineMedium.display(d),
            headlineSmall = Base.headlineSmall.display(d),
            titleLarge = Base.titleLarge.display(d, shadow = false),
            titleMedium = Base.titleMedium.display(d, shadow = false),
            titleSmall = Base.titleSmall.zen(z),
            bodyLarge = Base.bodyLarge.zen(z),
            bodyMedium = Base.bodyMedium.zen(z),
            bodySmall = Base.bodySmall.zen(z),
            labelLarge = Base.labelLarge.mono(m),
            labelMedium = Base.labelMedium.mono(m),
            labelSmall = Base.labelSmall.mono(m),
        )
    }
}

@Composable
fun KurumiTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = KurumiColors,
        typography = kurumiTypography(),
        content = { CompositionLocalProvider(LocalContentColor provides KurumiText, content = content) },
    )
}
