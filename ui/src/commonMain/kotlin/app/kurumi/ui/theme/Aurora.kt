package app.kurumi.ui.theme

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import kotlin.random.Random
import androidx.compose.ui.platform.LocalDensity
import kotlin.math.roundToInt
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

private class Blob(
    val color: Color,
    val radiusFactor: Float,
    val periodMs: Int,
    val cx: Float, val cy: Float, // path centre (fraction of w/h)
    val ax: Float, val ay: Float, // path amplitude
    val fx: Int, val fy: Int, // Lissajous frequencies
    val phase: Float,
)

private class Star(val x: Float, val y: Float, val radiusDp: Float, val alpha: Float)

private val blobs = listOf(
    Blob(KurumiAuroraViolet.copy(alpha = 0.16f), 0.95f, 31000, 0.25f, 0.18f, 0.30f, 0.14f, 1, 2, 0f),
    Blob(KurumiAuroraPink.copy(alpha = 0.11f), 0.90f, 37000, 0.75f, 0.50f, 0.28f, 0.18f, 2, 1, 1.7f),
    Blob(Color(0xFF3B2A8F).copy(alpha = 0.06f), 0.90f, 40000, 0.40f, 0.82f, 0.35f, 0.12f, 1, 3, 3.1f),
    Blob(KurumiRed.copy(alpha = 0.012f), 0.45f, 22000, 0.60f, 0.35f, 0.30f, 0.25f, 3, 2, 4.4f),
)

/** Slow-moving soft purple light; one instance sits behind the whole NavHost. */
@Composable
fun AuroraBackground(modifier: Modifier = Modifier) {
    val animate = !rememberReducedMotion()
    val progress: List<State<Float>> = if (animate) {
        val t = rememberInfiniteTransition(label = "aurora")
        blobs.map { b ->
            t.animateFloat(0f, 1f, infiniteRepeatable(tween(b.periodMs, easing = LinearEasing), RepeatMode.Restart), label = "blob")
        }
    } else blobs.map { remember { mutableStateOf(0f) } }

    val stars = remember {
        val r = Random(7)
        List(70) { Star(r.nextFloat(), r.nextFloat(), 0.6f + r.nextFloat(), 0.12f + r.nextFloat() * 0.33f) }
    }
    Canvas(modifier) {
        drawRect(KurumiBg)
        blobs.forEachIndexed { i, b ->
            val a = progress[i].value * 2f * PI.toFloat()
            val center = Offset(
                size.width * (b.cx + b.ax * sin(b.fx * a + b.phase)),
                size.height * (b.cy + b.ay * cos(b.fy * a + b.phase)),
            )
            val r = size.width * b.radiusFactor
            drawCircle(Brush.radialGradient(listOf(b.color, Color.Transparent), center, r), r, center)
        }
        stars.forEach { drawCircle(KurumiRed.copy(alpha = it.alpha), it.radiusDp.dp.toPx(), Offset(it.x * size.width, it.y * size.height)) }
    }
}

/** Fades the content itself out toward the bottom so it melts into the aurora. */
fun Modifier.fadeIntoAurora(): Modifier = this
    .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
    .drawWithContent {
        drawContent()
        drawRect(
            Brush.verticalGradient(0f to Color.Black, 0.55f to Color.Black, 1f to Color.Transparent),
            blendMode = BlendMode.DstIn,
        )
    }

/** Bottom system navigation-bar inset, for scrollables under edge-to-edge. */
@Composable
fun navBarInset(): Dp = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()

/** Non-interactive VHS scanlines (1dp line every 3dp, 10% black) + vignette; draw above all content. Tile built once. */
@Composable
fun CinemaOverlay(modifier: Modifier = Modifier) {
    val density = LocalDensity.current.density
    val scanlines = remember(density) {
        val h = (3 * density).roundToInt().coerceAtLeast(3)
        val line = density.roundToInt().coerceAtLeast(1)
        val tile = ImageBitmap(1, h)
        // top [line] px of every [h] at alpha 26/255 = 0.10 black
        androidx.compose.ui.graphics.Canvas(tile).drawRect(0f, 0f, 1f, line.toFloat(), Paint().apply { color = Color.Black.copy(alpha = 26 / 255f) })
        ShaderBrush(ImageShader(tile, TileMode.Repeated, TileMode.Repeated))
    }
    Canvas(modifier.fillMaxSize()) {
        drawRect(
            Brush.radialGradient(
                0.4f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.45f),
                center = center, radius = 0.75f * maxOf(size.width, size.height),
            ),
        )
        drawRect(scanlines)
    }
}
