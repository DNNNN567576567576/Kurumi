package app.kurumi.core.model

import kotlinx.serialization.Serializable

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
}
