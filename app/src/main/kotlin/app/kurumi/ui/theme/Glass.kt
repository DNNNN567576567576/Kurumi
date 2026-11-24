package app.kurumi.ui.theme

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.kurumi.ui.PixelIcon

/** Frosted glass card; [solid] = strong variant (dialogs, sheets, settings) for legibility. */
fun Modifier.glass(shape: Shape = RoundedCornerShape(18.dp), solid: Boolean = false): Modifier =
    this
        .clip(shape)
        .background(if (solid) KurumiPanel.copy(alpha = 0.78f) else KurumiGlassFill)
        .border(1.dp, KurumiEdge, shape)

/** Round glass icon button; [accent] tints the icon-less ring lavender. */
@Composable
fun GlassCircle(
    size: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(KurumiGlassButton)
            .border(1.dp, if (accent) KurumiRed else KurumiGlassButtonEdge, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** Glass pill button for secondary actions. */
@Composable
fun GlassPill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    val shape = RoundedCornerShape(999.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .background(KurumiGlassButton)
            .border(1.dp, KurumiGlassButtonEdge, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** Primary action: solid lavender pill. */
@Composable
fun GradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    enabled: Boolean = true,
    glow: Boolean = false,
) {
    val shape = RoundedCornerShape(999.dp)
    Row(
        modifier = modifier
            .then(if (glow && enabled) Modifier.shadow(16.dp, shape, spotColor = KurumiGlowViolet, ambientColor = KurumiGlowViolet) else Modifier)
            .clip(shape)
            .then(
                if (enabled) Modifier.background(Brush.horizontalGradient(listOf(KurumiButton, KurumiPink)))
                else Modifier.background(KurumiGlassButton),
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 22.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = androidx.compose.foundation.layout.Arrangement.Center,
    ) {
        if (icon != null) {
            PixelIcon(
                painter = painterResource(icon),
                contentDescription = null,
                modifier = Modifier.size(20.dp),
                tint = KurumiOnAccent,
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            color = KurumiOnAccent,
            fontWeight = FontWeight.SemiBold,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

/** Selectable filter chip: tinted when selected, panel when not. */
@Composable
fun KurumiChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
) {
    val shape = RoundedCornerShape(999.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .background(if (selected) KurumiChipSelected else KurumiGlassFill)
            .border(1.dp, if (selected) KurumiViolet else KurumiEdge, shape)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            PixelIcon(painter = painterResource(icon), contentDescription = null, modifier = Modifier.size(18.dp), tint = if (selected) KurumiRed else KurumiInactive)
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) KurumiAccentSoft else KurumiTextDim,
        )
    }
}

/** Flat accent progress line. */
@Composable
fun GradientProgress(
    fraction: Float,
    modifier: Modifier = Modifier,
    height: Dp = 3.dp,
    fill: Color = Color.Unspecified, // Unspecified = violet-to-pink gradient
    track: Color = KurumiGlassButtonEdge,
) {
    val shape = RoundedCornerShape(2.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(track),
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .then(
                    if (fill == Color.Unspecified) Modifier.background(Brush.horizontalGradient(listOf(KurumiProgressStart, KurumiPink)))
                    else Modifier.background(fill),
                ),
        )
    }
}

/** Section heading. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        modifier = modifier,
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold,
        color = KurumiText,
    )
}

/** Small badge (rating, resolution, type...). */
@Composable
fun GlassBadge(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(999.dp))
            .background(KurumiPanel.copy(alpha = 0.55f))
            .border(1.dp, KurumiEdge, RoundedCornerShape(999.dp))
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
