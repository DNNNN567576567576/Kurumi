package app.kurumi.ui.theme

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

private val SpineColors = listOf(KurumiViolet, KurumiRed, KurumiPink, KurumiCream, KurumiEdge)
private val ShadowInk = Color(0xFF07030B)

/** Stable spine colour per title. */
fun spineColorFor(key: String): Color = SpineColors[key.hashCode().mod(SpineColors.size)]

/** Fake catalogue number, e.g. No.017. */
fun catalogNo(key: String): String = "No." + (abs(key.hashCode().toLong()) % 1000).toString().padStart(3, '0')

/** Hard (unblurred) offset shadow: a solid rect [offset] right and down, drawn behind the content. */
fun Modifier.hardShadow(offset: Dp = 3.dp, radius: Dp = 2.dp, color: Color = ShadowInk): Modifier = drawBehind {
    val o = offset.toPx()
    drawRoundRect(color, Offset(o, o), size, CornerRadius(radius.toPx()))
}

/** VHS cassette box: coloured spine on the left, cover content on the right. */
@Composable
fun VhsBox(
    modifier: Modifier = Modifier,
    spineColor: Color,
    spineText: String? = null,
    content: @Composable BoxScope.() -> Unit,
) {
    val shape = RoundedCornerShape(2.dp)
    BoxWithConstraints(modifier.hardShadow(3.dp, 2.dp).clip(shape).border(1.dp, KurumiEdge, shape)) {
        val labelled = spineText != null && maxHeight > 120.dp
        Row(Modifier.fillMaxSize()) {
            Box(
                Modifier
                    .width(if (labelled) 20.dp else 10.dp)
                    .fillMaxHeight()
                    .background(spineColor)
                    .clipToBounds(),
                contentAlignment = Alignment.Center,
            ) {
                if (labelled) {
                    Text(
                        text = spineText.orEmpty(),
                        fontFamily = KurumiMono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = if (spineColor.luminance() > 0.4f) KurumiOnAccent else KurumiCream,
                        maxLines = 1,
                        softWrap = false,
                        modifier = Modifier.wrapContentSize(unbounded = true).rotate(-90f),
                    )
                }
            }
            Box(Modifier.weight(1f).fillMaxHeight().background(KurumiSurface), content = content)
        }
    }
}

/** Magenta hanko seal with a rating inside; stamps down (scale, tilt, fade) [delayMs] after first composing when [animate]. */
@Composable
fun SealStamp(text: String, size: Dp = 36.dp, modifier: Modifier = Modifier, animate: Boolean = true, delayMs: Int = 180) {
    val skip = !animate || rememberReducedMotion()
    val p = remember { Animatable(if (skip) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (p.value < 1f) {
            delay(delayMs.toLong())
            p.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = 500f))
        }
    }
    Box(
        modifier
            .graphicsLayer {
                val v = p.value
                alpha = v.coerceIn(0f, 1f)
                scaleX = 1.6f - 0.6f * v
                scaleY = scaleX
                rotationZ = -18f * (1f - v) // text itself sits at -10, so -28 total at the start
            }
            .size(size)
            .clip(CircleShape)
            .background(KurumiBg)
            .border(2.dp, KurumiPink, CircleShape)
            .drawBehind {
                drawCircle(KurumiPink.copy(alpha = 0.5f), radius = size.toPx() / 2f - 3.dp.toPx(), style = Stroke(1.dp.toPx()))
            },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            fontFamily = KurumiDisplay,
            fontSize = (size.value * 0.3f).sp,
            color = KurumiPink,
            maxLines = 1,
            softWrap = false,
            modifier = Modifier.rotate(-10f),
        )
    }
}

/** Shared key body: lavender (primary) or outlined (secondary); pressing pushes it down 3dp and hides the shadow. */
@Composable
internal fun KeyBody(
    onClick: () -> Unit,
    modifier: Modifier,
    primary: Boolean,
    enabled: Boolean,
    content: @Composable RowScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val pressed by source.collectIsPressedAsState()
    val dip by animateFloatAsState(if (pressed) 1f else 0f, spring(dampingRatio = 0.6f, stiffness = 1500f), label = "keyDip")
    val shape = RoundedCornerShape(3.dp)
    val textColor = if (!enabled) KurumiTextDim else if (primary) KurumiOnAccent else KurumiRed
    Row(
        modifier = modifier
            .padding(bottom = 3.dp)
            .graphicsLayer { translationY = dip * 3.dp.toPx() }
            .drawBehind {
                if (primary && enabled && !pressed) {
                    drawRoundRect(KurumiKeyShadow, Offset(0f, 3.dp.toPx()), size, CornerRadius(3.dp.toPx()))
                }
            }
            .clip(shape)
            .background(if (primary) (if (enabled) KurumiRed else KurumiSurfaceHigh) else KurumiBg)
            .then(if (primary) Modifier else Modifier.border(2.dp, KurumiViolet, shape))
            .clickable(interactionSource = source, indication = null, enabled = enabled, onClick = onClick)
            .heightIn(min = 44.dp)
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        CompositionLocalProvider(LocalContentColor provides textColor) { content() }
    }
}

/** Primary/secondary VCR transport key with a hard bottom shadow. */
@Composable
fun VcrKey(
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: Painter? = null,
    primary: Boolean = true,
    enabled: Boolean = true,
) {
    val tone = if (!enabled) KurumiTextDim else if (primary) KurumiOnAccent else KurumiRed
    KeyBody(onClick, modifier, primary, enabled) {
        if (icon != null) {
            Image(icon, null, Modifier.size(18.dp), colorFilter = ColorFilter.tint(tone))
            Spacer(Modifier.width(8.dp))
        }
        KeyLabel(label, color = tone)
    }
}

/** Uppercase Mono bold key label shared by every button in the app. */
@Composable
fun KeyLabel(text: String, modifier: Modifier = Modifier, color: Color = LocalContentColor.current) {
    Text(
        text = text.uppercase(),
        modifier = modifier,
        fontFamily = KurumiMono,
        fontWeight = FontWeight.Bold,
        fontSize = 12.sp,
        letterSpacing = 1.sp,
        color = color,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
    )
}

/** Watch-progress clock: ring, 12 tick dots, magenta sweep from 12 o'clock and a hand. */
@Composable
fun ClockDial(progress: Float, size: Dp = 40.dp, modifier: Modifier = Modifier) {
    val target = progress.coerceIn(0f, 1f)
    val reduced = rememberReducedMotion()
    val sweep = remember { Animatable(if (reduced) target else 0f) }
    LaunchedEffect(target) {
        if (reduced) sweep.snapTo(target) else sweep.animateTo(target, tween(700, easing = FastOutSlowInEasing))
    }
    Canvas(modifier.size(size)) {
        val p = sweep.value
        val c = center
        val ringR = this.size.minDimension / 2f - 1.dp.toPx()
        drawCircle(KurumiBg.copy(alpha = 0.85f), ringR)
        drawCircle(KurumiRed, ringR, style = Stroke(2.dp.toPx()))
        for (i in 0 until 12) {
            val a = i * PI.toFloat() / 6f
            drawCircle(KurumiRed.copy(alpha = 0.6f), 0.7.dp.toPx(), Offset(c.x + sin(a) * ringR * 0.8f, c.y - cos(a) * ringR * 0.8f))
        }
        val arcR = ringR * 0.55f
        drawArc(
            KurumiPink, -90f, p * 360f, useCenter = false,
            topLeft = Offset(c.x - arcR, c.y - arcR), size = Size(arcR * 2, arcR * 2), style = Stroke(3.dp.toPx()),
        )
        val ang = p * 2f * PI.toFloat()
        drawLine(
            KurumiRed, c, Offset(c.x + sin(ang) * ringR * 0.7f, c.y - cos(ang) * ringR * 0.7f),
            strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round,
        )
        drawCircle(KurumiRed, 1.5.dp.toPx(), c)
    }
}

/** Cream tape label with ink mono text. */
@Composable
fun TapeLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        fontFamily = KurumiMono,
        fontWeight = FontWeight.Bold,
        fontSize = 11.sp,
        color = KurumiOnAccent,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier.background(KurumiCream).padding(horizontal = 4.dp, vertical = 2.dp),
    )
}

/** VCR on-screen-display text. */
@Composable
fun OsdText(text: String, color: Color = KurumiRed, modifier: Modifier = Modifier, shadow: Shadow? = null) {
    Text(
        text, modifier, color = color, fontFamily = KurumiMono, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis,
        style = androidx.compose.ui.text.TextStyle(shadow = shadow),
    )
}
