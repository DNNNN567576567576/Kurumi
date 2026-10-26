package app.kurumi.core.model

/** Platform-neutral view of a Drive file/folder (shortcuts already resolved). */
data class DriveItem(
    val id: String,
    val name: String,
    val mimeType: String,
    val size: Long?,
    val modifiedTime: String?,
    val isFolder: Boolean,
    /** Set when this item came from a shortcut; [id] is then the shortcut target id. */
    val viaShortcutId: String? = null,
) {
    val isVideo: Boolean
        get() = !isFolder && (mimeType.startsWith("video/") ||
            name.substringAfterLast('.', "").lowercase() in VIDEO_EXTENSIONS)

    val isSubtitle: Boolean
        get() = !isFolder && name.substringAfterLast('.', "").lowercase() in SUBTITLE_EXTENSIONS

    companion object {
        const val FOLDER_MIME = "application/vnd.google-apps.folder"
        const val SHORTCUT_MIME = "application/vnd.google-apps.shortcut"
        val VIDEO_EXTENSIONS = setOf("mkv", "mp4", "m4v", "avi", "mov", "webm", "ts", "m2ts", "wmv", "flv")
        val SUBTITLE_EXTENSIONS = setOf("srt", "ass", "ssa", "vtt")
    }
}
