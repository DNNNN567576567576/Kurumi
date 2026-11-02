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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.kurumi.ui.PixelIcon

/** Dark-violet glass surface with a thin violet edge. */
fun Modifier.glass(shape: Shape = RoundedCornerShape(18.dp), solid: Boolean = false): Modifier =
    this
        .clip(shape)
        .background(if (solid) KurumiPanelSolid else KurumiPanel)
        .border(1.dp, KurumiEdge, shape)

/** Round glass button; [accent] adds the gradient ring and glow used for the main action. */
@Composable
fun GlassCircle(
    size: Dp,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Boolean = false,
    content: @Composable () -> Unit,
) {
    val ring = if (accent) Brush.linearGradient(KurumiGradient) else Brush.linearGradient(listOf(KurumiEdge, KurumiEdge))
    Box(
        modifier = modifier
            .size(size)
            .drawBehind {
                if (accent) {
                    drawCircle(
                        brush = Brush.radialGradient(
                            listOf(Color(0x55E040FB), Color.Transparent),
                            radius = this.size.minDimension * 0.85f,
                        ),
                        radius = this.size.minDimension * 0.85f,
                    )
                }
            }
            .clip(CircleShape)
            .background(KurumiPanel)
            .border(if (accent) 2.dp else 1.dp, ring, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

/** Dark-violet pill with a thin edge, for secondary actions. */
@Composable
fun GlassPill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable RowScope.() -> Unit,
) {
    Row(
        modifier = modifier
            .glass(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** Primary action: violet-to-magenta gradient pill. */
@Composable
fun GradientButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(50))
            .background(
                if (enabled) Brush.horizontalGradient(KurumiGradient)
                else Brush.horizontalGradient(listOf(KurumiEdge, KurumiEdge)),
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
                tint = Color.White,
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = text,
            color = Color.White,
            fontWeight = FontWeight.Bold,
            style = MaterialTheme.typography.labelLarge,
        )
    }
}

/** Selectable filter pill: gradient when selected, glass when not. */
@Composable
fun KurumiChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes icon: Int? = null,
) {
    val shape = RoundedCornerShape(50)
    Row(
        modifier = modifier
            .clip(shape)
            .then(
                if (selected) Modifier.background(Brush.horizontalGradient(KurumiGradient))
                else Modifier.background(KurumiPanel).border(1.dp, KurumiEdge, shape),
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            PixelIcon(painter = painterResource(icon), contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) Color.White else KurumiTextDim,
        )
    }
}

/** Violet-to-magenta progress line, the same look as the player's seek bar. */
@Composable
fun GradientProgress(fraction: Float, modifier: Modifier = Modifier, height: Dp = 4.dp) {
    val shape = RoundedCornerShape(50)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(shape)
            .background(Color(0xCC1A112B)),
    ) {
        Box(
            Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction.coerceIn(0f, 1f))
                .background(Brush.horizontalGradient(KurumiGradient)),
        )
    }
}

/** Section heading: gradient tick + pixel-font title. */
@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        Box(
            Modifier
                .width(4.dp)
                .height(18.dp)
                .clip(RoundedCornerShape(50))
                .background(Brush.verticalGradient(listOf(KurumiGradient[2], KurumiGradient[0]))),
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.titleLarge,
            fontFamily = PixelFont,
            fontWeight = FontWeight.Medium,
            color = KurumiText,
        )
    }
}

/** Small translucent badge (rating, resolution, type...). */
@Composable
fun GlassBadge(modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xB30B0714))
            .border(1.dp, KurumiEdge, RoundedCornerShape(8.dp))
            .padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        content = content,
    )
}

/** App-wide background: deep violet with a soft glow in the top corner. */
@Composable
fun AppBackdrop(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Color(0xFF160D29), KurumiBg, KurumiBg)))
            .drawBehind {
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(Color(0x33A62DE8), Color.Transparent),
                        center = Offset(size.width * 0.9f, 0f),
                        radius = size.width * 0.9f,
                    ),
                    center = Offset(size.width * 0.9f, 0f),
                    radius = size.width * 0.9f,
                )
            },
    ) { content() }
}
