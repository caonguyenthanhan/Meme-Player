package com.example.memeplayer.core_lib.playlist

data class PlayerPlaylistEntry(
    val uriString: String,
    val title: String,
    val subtitle: String = "",
    val id: String = uriString
)

data class PlayerPlaylistSession(
    val title: String,
    val items: List<PlayerPlaylistEntry>,
    val currentIndex: Int,
    val autoplayEnabled: Boolean
) {
    val currentEntry: PlayerPlaylistEntry?
        get() = items.getOrNull(currentIndex)
}
