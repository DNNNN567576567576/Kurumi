package app.kurumi.ui.theme

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.sin
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter

/** KurumiSurface with a lighter band sliding across it every 1200ms. */
fun Modifier.shimmer(): Modifier = composed {
    val t = rememberInfiniteTransition(label = "shimmer")
    val x by t.animateFloat(
        initialValue = -0.6f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1200, easing = LinearEasing), RepeatMode.Restart),
        label = "shimmerX",
    )
    background(KurumiSurface).drawWithContent {
        drawContent()
        val start = x * size.width
        drawRect(
            Brush.horizontalGradient(
                listOf(Color.Transparent, Color.White.copy(alpha = 0.06f), Color.Transparent),
                startX = start,
                endX = start + size.width * 0.6f,
            ),
        )
    }
}

/** AsyncImage that shimmers until the image has loaded. */
@Composable
fun ShimmerImage(
    model: Any?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    contentScale: ContentScale = ContentScale.Crop,
    colorFilter: ColorFilter? = KurumiDuotone,
) {
    var loading by remember(model) { mutableStateOf(true) }
    AsyncImage(
        model = model,
        contentDescription = contentDescription,
        contentScale = contentScale,
        colorFilter = colorFilter,
        modifier = if (loading) modifier.shimmer() else modifier,
        onState = { loading = it is AsyncImagePainter.State.Loading || it is AsyncImagePainter.State.Empty },
    )
}

/** Squishes to 0.95 while [source] is pressed, springing back on release. */
fun Modifier.pressScale(source: InteractionSource): Modifier = composed {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.95f else 1f,
        animationSpec = spring(dampingRatio = 0.5f, stiffness = 600f),
        label = "pressScale",
    )
    graphicsLayer { scaleX = scale; scaleY = scale }
}

@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedTransitionScope = compositionLocalOf<SharedTransitionScope?> { null }
val LocalNavAnimatedVisibilityScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** Poster shared element between grid/row cards and the Details header; no-op outside a nav scope. */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedPoster(itemId: String): Modifier {
    val transition = LocalSharedTransitionScope.current
    val visibility = LocalNavAnimatedVisibilityScope.current
    if (transition == null || visibility == null) return this
    return with(transition) { sharedElement(rememberSharedContentState("poster-$itemId"), visibility) }
}

/** True when the system animator duration scale is 0 (reduced motion): skip entrances, show final state. */
@Composable
fun rememberReducedMotion(): Boolean {
    val resolver = LocalContext.current.contentResolver
    return remember { Settings.Global.getFloat(resolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
}

/**
 * Fade + slide + scale in after [delayMs]; with [play] false (or reduced motion) it shows the final state.
 * Only graphicsLayer reads the progress, so no recomposition per frame.
 */
fun Modifier.entrance(
    play: Boolean,
    delayMs: Int = 0,
    dx: Dp = 0.dp,
    dy: Dp = 16.dp,
    scaleFrom: Float = 0.96f,
): Modifier = composed {
    val skip = !play || rememberReducedMotion()
    val p = remember { Animatable(if (skip) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (p.value < 1f) {
            delay(delayMs.toLong())
            p.animateTo(1f, tween(320, easing = FastOutSlowInEasing))
        }
    }
    graphicsLayer {
        val v = p.value
        alpha = v
        translationX = (1f - v) * dx.toPx()
        translationY = (1f - v) * dy.toPx()
        scaleX = scaleFrom + (1f - scaleFrom) * v
        scaleY = scaleX
    }
}

private var glitchPlayed = false

/** Title with a one-time (per app launch) VHS tracking glitch: magenta ghost plus a few jitters, then clean. */
@Composable
fun GlitchTitle(text: String, style: TextStyle, color: Color, ghost: Color = KurumiPink, modifier: Modifier = Modifier) {
    val reduced = rememberReducedMotion()
    val play = remember { (!reduced && !glitchPlayed).also { glitchPlayed = true } }
    val t = remember { Animatable(if (play) 0f else 1f) }
    LaunchedEffect(Unit) { if (play) t.animateTo(1f, tween(350, easing = LinearEasing)) }
    Box(modifier) {
        if (play) {
            Text(
                text, style = style, color = ghost,
                modifier = Modifier.graphicsLayer {
                    val v = t.value
                    translationX = 4.dp.toPx() * (1f - v)
                    alpha = if (v < 1f) 0.8f * (1f - v) else 0f
                },
            )
        }
        Text(
            text, style = style, color = color,
            modifier = Modifier.graphicsLayer {
                val v = t.value
                translationX = if (v < 1f) sin(v * 22f) * (1f - v) * 3.dp.toPx() else 0f
            },
        )
    }
}
