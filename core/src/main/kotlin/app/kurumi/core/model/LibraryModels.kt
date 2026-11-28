package app.kurumi.core.model

import kotlinx.serialization.Serializable
import java.util.Locale

/** Sidecar subtitle (.srt/.ass/.ssa/.vtt) living in the same Drive folder as a video file. */
@Serializable
data class SubtitleTrackRef(
    val driveFileId: String,
    val fileName: String,
    val language: String? = null,
)

@Serializable
data class CastMember(
    val name: String,
    val character: String? = null,
    val photoUrl: String? = null,
)

/**
 * A library entry: either a standalone movie ([isSeries] == false, [driveFileId] != null)
 * or a show/series container ([isSeries] == true, episodes stored as [EpisodeItem]).
 */
@Serializable
data class MediaItem(
    val id: String,
    val sectionFolderId: String,
    val type: MediaType,
    val isSeries: Boolean,
    val title: String,
    val parsedTitle: String,
    val year: Int? = null,
    val driveFileId: String? = null,
    val fileName: String? = null,
    val fileSize: Long? = null,
    val modifiedTime: String? = null,
    val resolution: String? = null,
    val releaseGroup: String? = null,
    val sidecarSubtitles: List<SubtitleTrackRef> = emptyList(),
    val addedAt: Long = 0L,
    // Metadata fields populated in Phase 3 (TMDB / AniList / Fallbacks)
    val tmdbId: Int? = null,
    val anilistId: Int? = null,
    val posterUrl: String? = null,
    val backdropUrl: String? = null,
    val overview: String? = null,
    val rating: Double? = null,
    val genres: List<String> = emptyList(),
    val runtimeMinutes: Int? = null,
    val cast: List<CastMember> = emptyList(),
    val matchLocked: Boolean = false,
)

@Serializable
data class EpisodeItem(
    val driveFileId: String,
    val mediaItemId: String,
    val sectionFolderId: String,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val endEpisodeNumber: Int? = null,
    val absoluteEpisodeNumber: Int? = null,
    val title: String,
    val fileName: String,
    val fileSize: Long? = null,
    val modifiedTime: String? = null,
    val resolution: String? = null,
    val releaseGroup: String? = null,
    val sidecarSubtitles: List<SubtitleTrackRef> = emptyList(),
    val stillUrl: String? = null,
    val overview: String? = null,
    val runtimeMinutes: Int? = null,
)

@Serializable
data class SeasonGroup(
    val seasonNumber: Int,
    val name: String,
    val episodes: List<EpisodeItem>,
)

data class MediaItemWithSeasons(
    val item: MediaItem,
    val seasons: List<SeasonGroup> = emptyList(),
) {
    val seasonCount: Int get() = seasons.size
    val episodeCount: Int get() = seasons.sumOf { it.episodes.size }
    val allEpisodes: List<EpisodeItem> get() = seasons.flatMap { it.episodes }
}

/**
 * Local watch progress per Drive video file.
 * [removed] is a tombstone (unwatched) kept so cross-device sync can merge by last-write-wins;
 * [LibraryRepository] hides tombstones from every UI-facing read.
 */
@Serializable
data class WatchProgress(
    val driveFileId: String,
    val mediaItemId: String,
    val positionMs: Long,
    val durationMs: Long,
    val completed: Boolean,
    val updatedAt: Long,
    val removed: Boolean = false,
) {
    val fraction: Float
        get() = if (durationMs > 0) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
}

/** Resolved entry for the Home "Continue Watching" row. */
data class ContinueWatchingEntry(
    val item: MediaItem,
    val episode: EpisodeItem?,
    val progress: WatchProgress,
) {
    val playFileId: String
        get() = episode?.driveFileId ?: item.driveFileId.orEmpty()

    val playTitle: String
        get() = if (episode != null) {
            "${item.title} · S%02dE%02d · %s".format(
                Locale.US,
                episode.seasonNumber,
                episode.episodeNumber,
                episode.title,
            )
        } else {
            buildString {
                append(item.title)
                item.year?.let { append(" ($it)") }
            }
        }

    val cardSubtitle: String
        get() = if (episode != null) {
            "S%02dE%02d · %s".format(Locale.US, episode.seasonNumber, episode.episodeNumber, episode.title)
        } else {
            val remainingMin = ((progress.durationMs - progress.positionMs).coerceAtLeast(0L) / 60_000L).toInt()
            if (remainingMin > 0) "${remainingMin}m left" else (item.year?.toString().orEmpty())
        }

    val imageUrl: String?
        get() = episode?.stillUrl ?: item.backdropUrl ?: item.posterUrl
}

/** Context passed to the video player for resume, sidecar subtitles, and next-episode auto-play. */
data class PlaybackContext(
    val driveFileId: String,
    val mediaItemId: String,
    val displayTitle: String,
    val resumePositionMs: Long,
    val sidecarSubtitles: List<SubtitleTrackRef>,
    val nextEpisode: EpisodeItem?,
    val nextEpisodeDisplayTitle: String?,
)
