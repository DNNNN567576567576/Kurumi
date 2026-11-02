package app.kurumi.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.unit.dp

/**
 * Full-colour pixel-art icon: the baked-in violet/magenta shading is kept unless [tint] is given.
 * A caller-supplied size wins; otherwise it is 24dp.
 */
@Composable
fun PixelIcon(
    painter: Painter,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    tint: Color = Color.Unspecified,
) {
    Image(
        painter = painter,
        contentDescription = contentDescription,
        modifier = modifier.then(Modifier.size(24.dp)),
        colorFilter = if (tint == Color.Unspecified) null else ColorFilter.tint(tint),
    )
}
