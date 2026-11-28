package app.kurumi.core.data

import app.kurumi.core.model.EpisodeItem
import app.kurumi.core.model.MediaItem

/**
 * Ownership rule for a file reachable from several assigned sections: the section scanned
 * most recently owns it (enforced in each data source's replaceSectionContent). These helpers keep the stored library
 * free of duplicate item ids / episode file ids, which would crash keyed lazy lists.
 */
object LibraryDedupe {
    /** Collapses duplicate ids: prefer the matched (poster) row, then the newest [MediaItem.addedAt]. */
    fun items(items: List<MediaItem>): List<MediaItem> =
        items.groupBy { it.id }.values.map { dups ->
            dups.maxWithOrNull(compareBy<MediaItem>({ it.posterUrl != null }, { it.addedAt })) ?: dups.first()
        }

    /** Collapses duplicate file ids, keeping the last occurrence. */
    fun episodes(episodes: List<EpisodeItem>): List<EpisodeItem> =
        episodes.asReversed().distinctBy { it.driveFileId }.asReversed()

    /** Repairs a stored snapshot: unique items/episodes, no episodes without a parent, no empty series. */
    fun repair(items: List<MediaItem>, episodes: List<EpisodeItem>): Pair<List<MediaItem>, List<EpisodeItem>> {
        val uniqueItems = items(items)
        val ids = uniqueItems.mapTo(HashSet()) { it.id }
        val uniqueEps = episodes(episodes).filter { it.mediaItemId in ids }
        val withEps = uniqueEps.mapTo(HashSet()) { it.mediaItemId }
        return uniqueItems.filter { !it.isSeries || it.id in withEps } to uniqueEps
    }
}
