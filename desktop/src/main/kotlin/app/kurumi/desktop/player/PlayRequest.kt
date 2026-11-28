package app.kurumi.desktop.player

data class PlayRequest(val itemId: String, val fileId: String, val title: String, val episodeLabel: String? = null)
