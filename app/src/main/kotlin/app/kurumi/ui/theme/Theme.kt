package app.kurumi.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val KurumiRed = Color(0xFFE50914)
val KurumiBg = Color(0xFF0B0B0F)
val KurumiSurface = Color(0xFF16161D)

private val KurumiColors = darkColorScheme(
    primary = KurumiRed,
    onPrimary = Color.White,
    secondary = Color(0xFFB3B3B3),
    background = KurumiBg,
    onBackground = Color(0xFFEDEDED),
    surface = KurumiBg,
    onSurface = Color(0xFFEDEDED),
    surfaceVariant = KurumiSurface,
    onSurfaceVariant = Color(0xFFB3B3B3),
    surfaceContainer = KurumiSurface,
    error = Color(0xFFFF5252),
)

@Composable
fun KurumiTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = KurumiColors, typography = Typography(), content = content)
}
