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
    val parents: List<String> = emptyList(),
    val trashed: Boolean = false,
    val shortcutDetails: ShortcutDetailsDto? = null,
)

@Serializable
internal data class ShortcutDetailsDto(
    @SerialName("targetId") val targetId: String? = null,
    @SerialName("targetMimeType") val targetMimeType: String? = null,
)

@Serializable
internal data class StartPageTokenDto(
    val startPageToken: String,
)

@Serializable
internal data class ChangeListDto(
    val nextPageToken: String? = null,
    val newStartPageToken: String? = null,
    val changes: List<ChangeDto> = emptyList(),
)

@Serializable
internal data class ChangeDto(
    val fileId: String? = null,
    val removed: Boolean = false,
    val file: FileDto? = null,
)
