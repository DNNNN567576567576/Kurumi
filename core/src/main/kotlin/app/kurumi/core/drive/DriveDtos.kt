package app.kurumi.core.drive

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
internal data class FileListDto(
    val nextPageToken: String? = null,
    val files: List<FileDto> = emptyList(),
)

@Serializable
internal data class FileDto(
    val id: String,
    val name: String,
    val mimeType: String,
    val size: String? = null,
    val modifiedTime: String? = null,
    val shortcutDetails: ShortcutDetailsDto? = null,
)

@Serializable
internal data class ShortcutDetailsDto(
    @SerialName("targetId") val targetId: String? = null,
    @SerialName("targetMimeType") val targetMimeType: String? = null,
)
