package app.kurumi.ui.library

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import org.jetbrains.compose.resources.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.kurumi.ui.res.Res
import app.kurumi.ui.res.px_tv
import app.kurumi.ui.res.px_video
import app.kurumi.core.model.ContinueWatchingEntry
import app.kurumi.core.model.MediaItemWithSeasons
import app.kurumi.ui.PixelIcon
import app.kurumi.ui.theme.ClockDial
import app.kurumi.ui.theme.GradientProgress
import app.kurumi.ui.theme.KurumiBg
import app.kurumi.ui.theme.KurumiDisplay
import app.kurumi.ui.theme.KurumiEdge
import app.kurumi.ui.theme.KurumiSurface
import app.kurumi.ui.theme.KurumiText
import app.kurumi.ui.theme.KurumiTextDim
import app.kurumi.ui.theme.OsdText
import app.kurumi.ui.theme.SealStamp
import app.kurumi.ui.theme.SectionTitle
import app.kurumi.ui.theme.ShimmerImage
import app.kurumi.ui.theme.TapeLabel
import app.kurumi.ui.theme.VhsBox
import app.kurumi.ui.theme.catalogNo
import app.kurumi.ui.theme.entrance
import app.kurumi.ui.theme.hardShadow
import app.kurumi.ui.theme.pressScale
import app.kurumi.ui.theme.sharedPoster
import app.kurumi.ui.theme.spineColorFor
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun ContinueWatchingRow(
    modifier: Modifier = Modifier,
    entries: List<ContinueWatchingEntry>,
    seen: MutableSet<String>? = null,
    onPlay: (ContinueWatchingEntry) -> Unit,
    onOpenDetails: (ContinueWatchingEntry) -> Unit,
    onRemove: (ContinueWatchingEntry) -> Unit,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        SectionTitle("Continue watching")
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            itemsIndexed(entries.distinctBy { "${it.item.id}:${it.playFileId}" }, key = { _, it -> "${it.item.id}:${it.playFileId}" }) { index, cw ->
                val first = remember { seen?.add("cw:${cw.item.id}:${cw.playFileId}") ?: false }
                ContinueWatchingCard(
                    entry = cw,
                    modifier = Modifier.entrance(first, delayMs = index * 70, dx = 40.dp, dy = 0.dp, scaleFrom = 1f),
                    onPlay = { onPlay(cw) },
                    onOpenDetails = { onOpenDetails(cw) },
                    onRemove = { onRemove(cw) },
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ContinueWatchingCard(
    entry: ContinueWatchingEntry,
    modifier: Modifier = Modifier,
    onPlay: () -> Unit,
    onOpenDetails: () -> Unit,
    onRemove: () -> Unit,
) {
    val thumbUrl = entry.episode?.stillUrl ?: entry.item.backdropUrl ?: entry.item.posterUrl
    val shape = RoundedCornerShape(2.dp)
    val leftMin = ((entry.progress.durationMs - entry.progress.positionMs).coerceAtLeast(0L) / 60_000L).toInt()
    val left = if (entry.progress.durationMs <= 0L) null else if (leftMin >= 60) "${leftMin / 60}H ${leftMin % 60}M" else "${leftMin}M"
    val osd = listOfNotNull(
        entry.episode?.let { "S${it.seasonNumber}E${it.episodeNumber}" },
        left?.let { "$it LEFT" },
    ).joinToString(" · ")

    val source = remember { MutableInteractionSource() }
    var menu by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    Box(
        modifier = modifier
            .pressScale(source)
            .hardShadow(3.dp, 2.dp)
            .width(250.dp)
            .height(150.dp)
            .clip(shape)
            .background(KurumiSurface)
            .border(1.dp, KurumiEdge, shape)
            .combinedClickable(interactionSource = source, indication = LocalIndication.current, onClick = onPlay, onLongClick = {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                menu = true
            }),
    ) {
        DropdownMenu(menu, { menu = false }) {
            DropdownMenuItem(text = { Text("Details") }, onClick = { menu = false; onOpenDetails() })
            DropdownMenuItem(text = { Text("Remove from Continue watching") }, onClick = { menu = false; onRemove() })
        }
        if (thumbUrl != null) {
            ShimmerImage(
                model = thumbUrl,
                contentDescription = entry.item.title,
                contentScale = ContentScale.Crop,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .background(KurumiBg.copy(alpha = 0.85f))
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            TapeLabel(entry.item.title)
            OsdText(if (osd.isNotEmpty()) "▶ $osd" else "▶")
        }
        ClockDial(entry.progress.fraction, 34.dp, Modifier.align(Alignment.TopEnd).padding(6.dp))
    }
}

/** A VHS box on the shelf: washed poster, hanko rating, title and catalogue line underneath. */
@Composable
fun PosterCard(
    entry: MediaItemWithSeasons,
    progressFraction: Float = 0f,
    modifier: Modifier = Modifier,
    sharedElement: Boolean = true,
    seen: MutableSet<String>? = null,
    index: Int = 0,
    onClick: () -> Unit,
) {
    val item = entry.item
    // true only the first time this id shows up in [seen]; a null set means no entrance at all
    val first = remember { seen?.add(item.id) ?: false }
    // stagger only the first screenful; posters scrolled into view later appear without waiting
    val delay = if (index < 10) index * 35 else 0
    val source = remember { MutableInteractionSource() }
    Column(
        modifier = modifier
            .entrance(first, delayMs = delay)
            .pressScale(source)
            .clickable(interactionSource = source, indication = LocalIndication.current, onClick = onClick),
    ) {
        VhsBox(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
                .then(if (sharedElement) Modifier.sharedPoster(item.id) else Modifier),
            spineColor = spineColorFor(item.id),
        ) {
            if (item.posterUrl != null) {
                ShimmerImage(
                    model = item.posterUrl,
                    contentDescription = item.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp),
                    verticalArrangement = Arrangement.Center,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    PixelIcon(
                        painter = painterResource(if (item.isSeries) Res.drawable.px_tv else Res.drawable.px_video),
                        contentDescription = null,
                        modifier = Modifier.size(40.dp),
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = item.title,
                        style = MaterialTheme.typography.labelSmall,
                        color = KurumiTextDim,
                        maxLines = 3,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            item.rating?.let { rating ->
                SealStamp(
                    oneDecimal(rating), 30.dp, Modifier.align(Alignment.TopEnd).padding(5.dp),
                    animate = first, delayMs = delay + 180,
                )
            }

            if (progressFraction > 0.02f && progressFraction < 0.99f) {
                GradientProgress(
                    fraction = progressFraction,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Text(
            text = item.title,
            fontFamily = KurumiDisplay,
            fontSize = 13.sp,
            color = KurumiText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        OsdText(
            listOfNotNull(
                catalogNo(item.id),
                item.year?.toString(),
                if (item.isSeries) "${entry.episodeCount} EP" else null,
            ).joinToString(" · "),
            KurumiTextDim,
        )
    }
}

/** "%.1f" without platform formatters: 7.25 -> "7.3", 8.0 -> "8.0". */
internal fun oneDecimal(v: Double): String {
    val t = (v * 10).roundToInt()
    return (if (t < 0) "-" else "") + "${abs(t) / 10}.${abs(t) % 10}"
}
