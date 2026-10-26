package app.kurumi.data.db

import app.kurumi.core.data.LibraryLocalDataSource
import app.kurumi.core.model.CastMember
import app.kurumi.core.model.EpisodeItem
import app.kurumi.core.model.LibrarySection
import app.kurumi.core.model.MediaItem
import app.kurumi.core.model.MediaItemWithSeasons
import app.kurumi.core.model.MediaType
import app.kurumi.core.model.SeasonGroup
import app.kurumi.core.model.SubtitleTrackRef
import app.kurumi.core.model.WatchProgress
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class RoomLibraryLocalDataSource(
    private val dao: LibraryDao,
) : LibraryLocalDataSource {

    private val json = Json { ignoreUnknownKeys = true }

    override fun observeSections(): Flow<List<LibrarySection>> =
        dao.observeSections().map { list -> list.map { it.toDomain() } }

    override fun observeItemsWithSeasons(sectionFolderId: String?): Flow<List<MediaItemWithSeasons>> {
        val itemsFlow = if (sectionFolderId == null) {
            dao.observeAllItems()
        } else {
            dao.observeSectionItems(sectionFolderId)
        }
        return combine(itemsFlow, dao.observeAllEpisodes()) { items, episodes ->
            val episodesByItem = episodes.groupBy { it.mediaItemId }
            items.map { entity ->
                val item = entity.toDomain()
                val itemEps = episodesByItem[item.id].orEmpty().map { it.toDomain() }
                MediaItemWithSeasons(
                    item = item,
                    seasons = groupSeasons(itemEps),
                )
            }
        }
    }

    override fun observeItemWithSeasons(itemId: String): Flow<MediaItemWithSeasons?> =
        combine(dao.observeItemById(itemId), dao.observeEpisodesForItem(itemId)) { entity, episodes ->
            entity?.let {
                MediaItemWithSeasons(
                    item = it.toDomain(),
                    seasons = groupSeasons(episodes.map { ep -> ep.toDomain() }),
                )
            }
        }

    override fun observeWatchProgress(): Flow<Map<String, WatchProgress>> =
        dao.observeWatchProgress().map { list ->
            list.associate { it.driveFileId to it.toDomain() }
        }

    override suspend fun getSections(): List<LibrarySection> =
        dao.getSections().map { it.toDomain() }

    override suspend fun upsertSection(section: LibrarySection) {
        dao.upsertSection(section.toEntity())
    }

    override suspend fun updateSectionChangesToken(folderId: String, changesToken: String?, scannedAt: Long) {
        dao.updateSectionScannedAt(folderId, scannedAt, changesToken)
    }

    override suspend fun removeSection(folderId: String) {
        dao.removeSectionAndContent(folderId)
    }

    override suspend fun getItemWithSeasons(itemId: String): MediaItemWithSeasons? {
        val entity = dao.getItemById(itemId) ?: return null
        val episodes = dao.getEpisodesForItem(itemId).map { it.toDomain() }
        return MediaItemWithSeasons(
            item = entity.toDomain(),
            seasons = groupSeasons(episodes),
        )
    }

    override suspend fun findItemByDriveFileId(driveFileId: String): MediaItemWithSeasons? {
        dao.getItemByDriveFileId(driveFileId)?.let { itemEntity ->
            val episodes = dao.getEpisodesForItem(itemEntity.id).map { it.toDomain() }
            return MediaItemWithSeasons(
                item = itemEntity.toDomain(),
                seasons = groupSeasons(episodes),
            )
        }
        val epEntity = dao.getEpisodeByDriveFileId(driveFileId) ?: return null
        return getItemWithSeasons(epEntity.mediaItemId)
    }

    override suspend fun getUnmatchedItems(): List<MediaItemWithSeasons> =
        dao.getUnmatchedItems().map { entity ->
            val episodes = dao.getEpisodesForItem(entity.id).map { it.toDomain() }
            MediaItemWithSeasons(
                item = entity.toDomain(),
                seasons = groupSeasons(episodes),
            )
        }

    override suspend fun updateItemAndEpisodes(item: MediaItem, episodes: List<EpisodeItem>) {
        dao.updateItemAndEpisodes(
            item = item.toEntity(),
            episodes = episodes.map { it.toEntity() },
        )
    }

    override suspend fun replaceSectionContent(
        sectionFolderId: String,
        items: List<MediaItem>,
        episodes: List<EpisodeItem>,
        scannedAt: Long,
        changesStartPageToken: String?,
    ) {
        dao.replaceSectionContent(
            sectionFolderId = sectionFolderId,
            items = items.map { it.toEntity() },
            episodes = episodes.map { it.toEntity() },
            scannedAt = scannedAt,
            changesStartPageToken = changesStartPageToken,
        )
    }

    override suspend fun getWatchProgress(driveFileId: String): WatchProgress? =
        dao.getWatchProgress(driveFileId)?.toDomain()

    override suspend fun upsertWatchProgress(progress: WatchProgress) {
        dao.upsertWatchProgress(progress.toEntity())
    }

    override suspend fun deleteWatchProgressForItem(mediaItemId: String) {
        dao.deleteWatchProgressForItem(mediaItemId)
    }

    private fun groupSeasons(episodes: List<EpisodeItem>): List<SeasonGroup> =
        episodes.groupBy { it.seasonNumber }
            .toSortedMap()
            .map { (seasonNum, seasonEps) ->
                SeasonGroup(
                    seasonNumber = seasonNum,
                    name = if (seasonNum == 0) "Specials" else "Season $seasonNum",
                    episodes = seasonEps.sortedWith(compareBy({ it.episodeNumber }, { it.fileName.lowercase() })),
                )
            }

    private fun SectionEntity.toDomain() = LibrarySection(
        folderId = folderId,
        name = name,
        type = runCatching { MediaType.valueOf(type) }.getOrDefault(MediaType.MOVIE),
        lastScannedAt = lastScannedAt,
        changesStartPageToken = changesStartPageToken,
    )

    private fun LibrarySection.toEntity() = SectionEntity(
        folderId = folderId,
        name = name,
        type = type.name,
        lastScannedAt = lastScannedAt,
        changesStartPageToken = changesStartPageToken,
    )

    private fun MediaItemEntity.toDomain() = MediaItem(
        id = id,
        sectionFolderId = sectionFolderId,
        type = runCatching { MediaType.valueOf(type) }.getOrDefault(MediaType.MOVIE),
        isSeries = isSeries,
        title = title,
        parsedTitle = parsedTitle,
        year = year,
        driveFileId = driveFileId,
        fileName = fileName,
        fileSize = fileSize,
        modifiedTime = modifiedTime,
        resolution = resolution,
        releaseGroup = releaseGroup,
        sidecarSubtitles = runCatching { json.decodeFromString<List<SubtitleTrackRef>>(sidecarSubtitlesJson) }.getOrDefault(emptyList()),
        addedAt = addedAt,
        tmdbId = tmdbId,
        anilistId = anilistId,
        posterUrl = posterUrl,
        backdropUrl = backdropUrl,
        overview = overview,
        rating = rating,
        genres = runCatching { json.decodeFromString<List<String>>(genresJson) }.getOrDefault(emptyList()),
        runtimeMinutes = runtimeMinutes,
        cast = runCatching { json.decodeFromString<List<CastMember>>(castJson) }.getOrDefault(emptyList()),
        matchLocked = matchLocked,
    )

    private fun MediaItem.toEntity() = MediaItemEntity(
        id = id,
        sectionFolderId = sectionFolderId,
        type = type.name,
        isSeries = isSeries,
        title = title,
        parsedTitle = parsedTitle,
        year = year,
        driveFileId = driveFileId,
        fileName = fileName,
        fileSize = fileSize,
        modifiedTime = modifiedTime,
        resolution = resolution,
        releaseGroup = releaseGroup,
        sidecarSubtitlesJson = json.encodeToString(sidecarSubtitles),
        addedAt = addedAt,
        tmdbId = tmdbId,
        anilistId = anilistId,
        posterUrl = posterUrl,
        backdropUrl = backdropUrl,
        overview = overview,
        rating = rating,
        genresJson = json.encodeToString(genres),
        runtimeMinutes = runtimeMinutes,
        castJson = json.encodeToString(cast),
        matchLocked = matchLocked,
    )

    private fun EpisodeEntity.toDomain() = EpisodeItem(
        driveFileId = driveFileId,
        mediaItemId = mediaItemId,
        sectionFolderId = sectionFolderId,
        seasonNumber = seasonNumber,
        episodeNumber = episodeNumber,
        endEpisodeNumber = endEpisodeNumber,
        absoluteEpisodeNumber = absoluteEpisodeNumber,
        title = title,
        fileName = fileName,
        fileSize = fileSize,
        modifiedTime = modifiedTime,
        resolution = resolution,
        releaseGroup = releaseGroup,
        sidecarSubtitles = runCatching { json.decodeFromString<List<SubtitleTrackRef>>(sidecarSubtitlesJson) }.getOrDefault(emptyList()),
        stillUrl = stillUrl,
        overview = overview,
        runtimeMinutes = runtimeMinutes,
    )

    private fun EpisodeItem.toEntity() = EpisodeEntity(
        driveFileId = driveFileId,
        mediaItemId = mediaItemId,
        sectionFolderId = sectionFolderId,
        seasonNumber = seasonNumber,
        episodeNumber = episodeNumber,
        endEpisodeNumber = endEpisodeNumber,
        absoluteEpisodeNumber = absoluteEpisodeNumber,
        title = title,
        fileName = fileName,
        fileSize = fileSize,
        modifiedTime = modifiedTime,
        resolution = resolution,
        releaseGroup = releaseGroup,
        sidecarSubtitlesJson = json.encodeToString(sidecarSubtitles),
        stillUrl = stillUrl,
        overview = overview,
        runtimeMinutes = runtimeMinutes,
    )

    private fun WatchProgressEntity.toDomain() = WatchProgress(
        driveFileId = driveFileId,
        mediaItemId = mediaItemId,
        positionMs = positionMs,
        durationMs = durationMs,
        completed = completed,
        updatedAt = updatedAt,
    )

    private fun WatchProgress.toEntity() = WatchProgressEntity(
        driveFileId = driveFileId,
        mediaItemId = mediaItemId,
        positionMs = positionMs,
        durationMs = durationMs,
        completed = completed,
        updatedAt = updatedAt,
    )
}
