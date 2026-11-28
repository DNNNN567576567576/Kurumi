package app.kurumi.data.db

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.Transaction
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "library_sections")
data class SectionEntity(
    @PrimaryKey val folderId: String,
    val name: String,
    val type: String,
    val lastScannedAt: Long?,
    val changesStartPageToken: String?,
)

@Entity(
    tableName = "media_items",
    indices = [Index("sectionFolderId"), Index("type"), Index("title")],
)
data class MediaItemEntity(
    @PrimaryKey val id: String,
    val sectionFolderId: String,
    val type: String,
    val isSeries: Boolean,
    val title: String,
    val parsedTitle: String,
    val year: Int?,
    val driveFileId: String?,
    val fileName: String?,
    val fileSize: Long?,
    val modifiedTime: String?,
    val resolution: String?,
    val releaseGroup: String?,
    val sidecarSubtitlesJson: String,
    val addedAt: Long,
    // Metadata & override columns (Phase 3+)
    val tmdbId: Int?,
    val anilistId: Int?,
    val posterUrl: String?,
    val backdropUrl: String?,
    val overview: String?,
    val rating: Double?,
    val genresJson: String,
    val runtimeMinutes: Int?,
    val castJson: String,
    val matchLocked: Boolean,
)

@Entity(
    tableName = "episodes",
    indices = [Index("mediaItemId"), Index("sectionFolderId")],
)
data class EpisodeEntity(
    @PrimaryKey val driveFileId: String,
    val mediaItemId: String,
    val sectionFolderId: String,
    val seasonNumber: Int,
    val episodeNumber: Int,
    val endEpisodeNumber: Int?,
    val absoluteEpisodeNumber: Int?,
    val title: String,
    val fileName: String,
    val fileSize: Long?,
    val modifiedTime: String?,
    val resolution: String?,
    val releaseGroup: String?,
    val sidecarSubtitlesJson: String,
    val stillUrl: String?,
    val overview: String?,
    val runtimeMinutes: Int?,
)

@Entity(
    tableName = "watch_progress",
    indices = [Index("mediaItemId"), Index("updatedAt")],
)
data class WatchProgressEntity(
    @PrimaryKey val driveFileId: String,
    val mediaItemId: String,
    val positionMs: Long,
    val durationMs: Long,
    val completed: Boolean,
    val updatedAt: Long,
    /** Unwatched tombstone kept for sync (added in schema v3). */
    @ColumnInfo(defaultValue = "0") val removed: Boolean = false,
)

@Dao
interface LibraryDao {
    @Query("SELECT * FROM library_sections ORDER BY name COLLATE NOCASE ASC")
    fun observeSections(): Flow<List<SectionEntity>>

    @Query("SELECT * FROM library_sections ORDER BY name COLLATE NOCASE ASC")
    suspend fun getSections(): List<SectionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSection(section: SectionEntity)

    @Query("UPDATE library_sections SET lastScannedAt = :scannedAt, changesStartPageToken = COALESCE(:changesStartPageToken, changesStartPageToken) WHERE folderId = :folderId")
    suspend fun updateSectionScannedAt(folderId: String, scannedAt: Long, changesStartPageToken: String? = null)

    @Query("UPDATE library_sections SET changesStartPageToken = :changesStartPageToken WHERE folderId = :folderId")
    suspend fun updateSectionChangesToken(folderId: String, changesStartPageToken: String?)

    @Query("DELETE FROM library_sections WHERE folderId = :folderId")
    suspend fun deleteSection(folderId: String)

    @Query("SELECT * FROM media_items ORDER BY title COLLATE NOCASE ASC")
    fun observeAllItems(): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE sectionFolderId = :sectionFolderId ORDER BY title COLLATE NOCASE ASC")
    fun observeSectionItems(sectionFolderId: String): Flow<List<MediaItemEntity>>

    @Query("SELECT * FROM media_items WHERE id = :itemId LIMIT 1")
    fun observeItemById(itemId: String): Flow<MediaItemEntity?>

    @Query("SELECT * FROM media_items WHERE id = :itemId LIMIT 1")
    suspend fun getItemById(itemId: String): MediaItemEntity?

    @Query("SELECT * FROM media_items WHERE driveFileId = :driveFileId LIMIT 1")
    suspend fun getItemByDriveFileId(driveFileId: String): MediaItemEntity?

    @Query("SELECT * FROM episodes WHERE driveFileId = :driveFileId LIMIT 1")
    suspend fun getEpisodeByDriveFileId(driveFileId: String): EpisodeEntity?

    @Query("SELECT * FROM watch_progress ORDER BY updatedAt DESC")
    fun observeWatchProgress(): Flow<List<WatchProgressEntity>>

    @Query("SELECT * FROM watch_progress WHERE driveFileId = :driveFileId LIMIT 1")
    suspend fun getWatchProgress(driveFileId: String): WatchProgressEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWatchProgress(progress: WatchProgressEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWatchProgressList(progress: List<WatchProgressEntity>)

    @Query("SELECT * FROM media_items WHERE posterUrl IS NULL AND matchLocked = 0")
    suspend fun getUnmatchedItems(): List<MediaItemEntity>

    @Query("SELECT * FROM media_items WHERE sectionFolderId = :sectionFolderId")
    suspend fun getItemsForSection(sectionFolderId: String): List<MediaItemEntity>

    @Query("SELECT * FROM episodes ORDER BY seasonNumber ASC, episodeNumber ASC")
    fun observeAllEpisodes(): Flow<List<EpisodeEntity>>

    @Query("SELECT * FROM episodes WHERE mediaItemId = :mediaItemId ORDER BY seasonNumber ASC, episodeNumber ASC")
    fun observeEpisodesForItem(mediaItemId: String): Flow<List<EpisodeEntity>>

    @Query("SELECT * FROM episodes WHERE mediaItemId = :mediaItemId ORDER BY seasonNumber ASC, episodeNumber ASC")
    suspend fun getEpisodesForItem(mediaItemId: String): List<EpisodeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItem(item: MediaItemEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertItems(items: List<MediaItemEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEpisodes(episodes: List<EpisodeEntity>)

    @Query("DELETE FROM media_items WHERE sectionFolderId = :sectionFolderId")
    suspend fun deleteItemsForSection(sectionFolderId: String)

    @Query("DELETE FROM episodes WHERE sectionFolderId = :sectionFolderId")
    suspend fun deleteEpisodesForSection(sectionFolderId: String)

    @Transaction
    suspend fun updateItemAndEpisodes(item: MediaItemEntity, episodes: List<EpisodeEntity>) {
        insertItem(item)
        if (episodes.isNotEmpty()) {
            insertEpisodes(episodes)
        }
    }

    @Transaction
    suspend fun replaceSectionContent(
        sectionFolderId: String,
        items: List<MediaItemEntity>,
        episodes: List<EpisodeEntity>,
        scannedAt: Long,
        changesStartPageToken: String? = null,
    ) {
        val existingById = getItemsForSection(sectionFolderId).associateBy { it.id }
        val existingEpisodesById = existingById.keys.flatMap { getEpisodesForItem(it) }.associateBy { it.driveFileId }

        val mergedItems = items.map { incoming ->
            val prev = existingById[incoming.id]
            if (prev != null && (prev.matchLocked || prev.posterUrl != null || prev.tmdbId != null || prev.anilistId != null)) {
                incoming.copy(
                    title = if (prev.matchLocked || prev.posterUrl != null) prev.title else incoming.title,
                    year = prev.year ?: incoming.year,
                    addedAt = prev.addedAt,
                    tmdbId = prev.tmdbId,
                    anilistId = prev.anilistId,
                    posterUrl = prev.posterUrl,
                    backdropUrl = prev.backdropUrl,
                    overview = prev.overview,
                    rating = prev.rating,
                    genresJson = prev.genresJson,
                    runtimeMinutes = prev.runtimeMinutes,
                    castJson = prev.castJson,
                    matchLocked = prev.matchLocked,
                )
            } else {
                incoming.copy(addedAt = prev?.addedAt ?: incoming.addedAt)
            }
        }

        val mergedEpisodes = episodes.map { incoming ->
            val prev = existingEpisodesById[incoming.driveFileId]
            if (prev != null && (prev.stillUrl != null || prev.overview != null)) {
                incoming.copy(
                    title = if (!prev.title.startsWith("Episode")) prev.title else incoming.title,
                    stillUrl = prev.stillUrl,
                    overview = prev.overview,
                    runtimeMinutes = prev.runtimeMinutes,
                )
            } else {
                incoming
            }
        }

        deleteEpisodesForSection(sectionFolderId)
        deleteItemsForSection(sectionFolderId)
        insertItems(mergedItems)
        insertEpisodes(mergedEpisodes)
        updateSectionScannedAt(sectionFolderId, scannedAt, changesStartPageToken)
    }

    @Transaction
    suspend fun removeSectionAndContent(folderId: String) {
        deleteEpisodesForSection(folderId)
        deleteItemsForSection(folderId)
        deleteSection(folderId)
    }
}

@Database(
    entities = [
        SectionEntity::class,
        MediaItemEntity::class,
        EpisodeEntity::class,
        WatchProgressEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class KurumiDatabase : RoomDatabase() {
    abstract fun libraryDao(): LibraryDao

    companion object {
        /** v3 adds the watch-progress tombstone; existing rows stay live. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(MIGRATION_2_3_SQL)
            }
        }
        const val MIGRATION_2_3_SQL = "ALTER TABLE watch_progress ADD COLUMN removed INTEGER NOT NULL DEFAULT 0"
    }
}
