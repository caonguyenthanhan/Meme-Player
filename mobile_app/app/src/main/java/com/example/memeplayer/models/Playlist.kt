package com.example.memeplayer.models

data class Playlist(
    val id: String = java.util.UUID.randomUUID().toString(),
    val name: String,
    val createdAt: Long = System.currentTimeMillis(),
    val items: List<PlaylistItem> = emptyList(),
    val tags: List<String> = emptyList()
)

data class PlaylistItem(
    val videoUri: String,
    val displayName: String,
    val filePath: String = "",
    val addedAt: Long = System.currentTimeMillis(),
    val sortOrder: Int = 0
)
