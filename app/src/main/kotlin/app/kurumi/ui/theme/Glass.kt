package app.kurumi.ui.theme

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurumi.ui.PixelIcon

/** Flat card surface: solid Surface fill, 3dp corners, 1dp Edge border. No blur, no translucency. */
fun Modifier.glass(shape: Shape = RoundedCornerShape(3.dp)): Modifier =
    this
        .clip(shape)
        .background(KurumiSurface)
        .border(1.dp, KurumiEdge, shape)

/** Square icon key; [accent] outlines it in lavender. */
@Composable
fun GlassCircle(
    size: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
    content: @Composable () -> Unit,
) {
    val shape = RoundedCornerShape(3.dp)
    Box(
        modifier = modifier
            .hardShadow(2.dp, 3.dp)
            .size(size)
            .clip(shape)
            .background(KurumiSurface)
            .border(1.dp, if (accent) KurumiRed else KurumiEdge, shape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** Secondary VCR key. */
@Composable
fun GlassPill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) = KeyBody(onClick, modifier, primary = false, enabled = true, content = content)

/** Primary VCR key. */
@Composable
fun GradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    enabled: Boolean = true,
    glow: Boolean = false,
) {
    VcrKey(
        label = text,
        onClick = onClick,
        modifier = modifier,
        icon = icon?.let { painterResource(it) },
        enabled = enabled,
    )
}

/** Selectable filter chip: lavender fill when selected, outlined when not. */
@Composable
fun KurumiChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
) {
    val shape = RoundedCornerShape(2.dp)
    val fill by animateColorAsState(if (selected) KurumiRed else KurumiRed.copy(alpha = 0f), tween(180), label = "chipFill")
    val ink by animateColorAsState(if (selected) KurumiOnAccent else KurumiTextDim, tween(180), label = "chipInk")
    Row(
        modifier = modifier
            .clip(shape)
            .drawBehind { drawRect(fill) }
            .then(if (selected) Modifier else Modifier.border(1.dp, KurumiEdge, shape))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            PixelIcon(
                painter = painterResource(icon),
                contentDescription = null,
                modifier = Modifier.size(16.dp),
                tint = ink,
            )
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text = label.uppercase(),
            fontFamily = KurumiMono,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            fontSize = 11.sp,
            maxLines = 1,
            color = ink,
        )
    }
}

/** Flat 3dp progress bar: Edge track, magenta fill. */
@Composable
fun GradientProgress(
    fraction: Float,
    modifier: Modifier = Modifier,
    height: Dp = 3.dp,
    fill: Color = Color.Unspecified, // Unspecified = magenta
    track: Color = KurumiEdge,
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .background(track),
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .background(if (fill == Color.Unspecified) KurumiPink else fill),
        )
    }
}

/** Section heading. */
@Composable
fun SectionTitle(title: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(
            text = title,
            style = androidx.compose.material3.MaterialTheme.typography.titleLarge,
            color = KurumiText,
        )
    }
}

/** Small mono badge (type, year, resolution...). */
@Composable
fun GlassBadge(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    val shape = RoundedCornerShape(2.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .background(KurumiBg)
            .border(1.dp, KurumiEdge, shape)
            .padding(horizontal = 8.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** Transparent host; the aurora is drawn once at the root. */
@Composable
fun AppBackdrop(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier = modifier.fillMaxSize()) { content() }
}
