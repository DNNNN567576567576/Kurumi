package app.kurumi.core.model

import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder

/**
 * Kind of content a library section holds. New kinds (MANGA, BOOK) can be added
 * later; [isVideo] lets the UI pick the right viewer without touching existing code.
 */
@Serializable(with = MediaTypeSerializer::class)
enum class MediaType(val displayName: String, val isVideo: Boolean, val defaultEpisodic: Boolean) {
    MOVIE("Movies", isVideo = true, defaultEpisodic = false),
    TV_SHOW("TV shows", isVideo = true, defaultEpisodic = true),
    // Future: MANGA("Manga", isVideo = false, defaultEpisodic = true), BOOK("Books", isVideo = false, defaultEpisodic = false)
    ;

    companion object {
        /** Parses a stored name; the removed ANIME/CARTOON kinds are now plain TV shows. */
        fun fromStoredName(name: String?): MediaType = when (name) {
            "TV_SHOW", "ANIME", "CARTOON" -> TV_SHOW
            else -> MOVIE
        }
    }
}

object MediaTypeSerializer : KSerializer<MediaType> {
    override val descriptor = PrimitiveSerialDescriptor("app.kurumi.core.model.MediaType", PrimitiveKind.STRING)
    override fun serialize(encoder: Encoder, value: MediaType) = encoder.encodeString(value.name)
    override fun deserialize(decoder: Decoder): MediaType = MediaType.fromStoredName(decoder.decodeString())
}

/** A user-chosen Drive folder that is treated as one library section. */
@Serializable
data class LibrarySection(
    val folderId: String,
    val name: String,
    val type: MediaType,
    val lastScannedAt: Long? = null,
    val changesStartPageToken: String? = null,
)
