package com.example.memeplayer.core_lib.playlist

import androidx.room.Entity
import androidx.room.Fts4
import com.example.memeplayer.models.Playlist

@Entity(tableName = "playlists")
data class PlaylistEntity(
    @androidx.room.PrimaryKey val id: String,
    val name: String,
    val normalizedName: String,
    val createdAt: Long
)

@Entity(tableName = "playlist_items", primaryKeys = ["playlistId", "videoUri"])
data class PlaylistItemEntity(
    val playlistId: String,
    val videoUri: String,
    val displayName: String,
    val normalizedDisplayName: String,
    val filePath: String,
    val addedAt: Long,
    val sortOrder: Int
)

@Entity(tableName = "video_tags", primaryKeys = ["videoUri", "tag"])
data class VideoTagEntity(
    val videoUri: String,
    val tag: String,
    val normalizedTag: String
)

@Fts4
@Entity(tableName = "playlist_search")
data class PlaylistSearchEntity(
    val playlistId: String,
    val searchableText: String
)

data class PlaylistSummary(
    val id: String,
    val name: String,
    val createdAt: Long,
    val videoCount: Int
)

data class PlaylistBackupPayload(
    val playlists: List<Playlist>,
    val tagsByVideo: Map<String, List<String>>
)
