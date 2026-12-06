package com.example.memeplayer.core_lib.playlist

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query

@Dao
interface PlaylistDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylist(playlist: PlaylistEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylistItems(items: List<PlaylistItemEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertVideoTags(tags: List<VideoTagEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertPlaylistSearch(entry: PlaylistSearchEntity)

    @Query("DELETE FROM playlist_items WHERE playlistId = :playlistId")
    suspend fun deletePlaylistItems(playlistId: String)

    @Query("DELETE FROM playlist_items WHERE videoUri = :videoUri")
    suspend fun deletePlaylistItemsByVideoUri(videoUri: String)

    @Query("DELETE FROM playlist_items WHERE videoUri = :target OR filePath = :target")
    suspend fun deletePlaylistItemsByUriOrPath(target: String)

    @Query("DELETE FROM video_tags WHERE videoUri = :videoUri")
    suspend fun deleteVideoTags(videoUri: String)

    @Query("DELETE FROM playlists WHERE id = :playlistId")
    suspend fun deletePlaylist(playlistId: String)

    @Query("DELETE FROM playlist_search WHERE playlistId = :playlistId")
    suspend fun deletePlaylistSearch(playlistId: String)

    @Query("DELETE FROM playlist_items")
    suspend fun deleteAllPlaylistItems()

    @Query("DELETE FROM video_tags")
    suspend fun deleteAllVideoTags()

    @Query("DELETE FROM playlists")
    suspend fun deleteAllPlaylists()

    @Query("DELETE FROM playlist_search")
    suspend fun deleteAllPlaylistSearch()

    @Query(
        """
        SELECT p.id, p.name, p.createdAt, COUNT(pi.videoUri) AS videoCount
        FROM playlists p
        LEFT JOIN playlist_items pi ON p.id = pi.playlistId
        GROUP BY p.id, p.name, p.createdAt
        ORDER BY p.createdAt DESC
        """
    )
    suspend fun getPlaylistSummaries(): List<PlaylistSummary>

    @Query(
        """
        SELECT p.id, p.name, p.createdAt, COUNT(pi.videoUri) AS videoCount
        FROM playlists p
        LEFT JOIN playlist_items pi ON p.id = pi.playlistId
        WHERE p.id IN (:playlistIds)
        GROUP BY p.id, p.name, p.createdAt
        ORDER BY p.createdAt DESC
        """
    )
    suspend fun getPlaylistSummariesByIds(playlistIds: List<String>): List<PlaylistSummary>

    @Query(
        """
        SELECT DISTINCT p.id, p.name, p.createdAt, COUNT(DISTINCT pi.videoUri) AS videoCount
        FROM playlists p
        INNER JOIN playlist_items pi ON p.id = pi.playlistId
        INNER JOIN video_tags vt ON vt.videoUri = pi.videoUri
        WHERE vt.normalizedTag = :normalizedTag
        GROUP BY p.id, p.name, p.createdAt
        ORDER BY p.createdAt DESC
        """
    )
    suspend fun getPlaylistSummariesByTag(normalizedTag: String): List<PlaylistSummary>

    @Query(
        """
        SELECT DISTINCT p.id, p.name, p.createdAt, COUNT(DISTINCT pi.videoUri) AS videoCount
        FROM playlists p
        INNER JOIN playlist_items pi ON p.id = pi.playlistId
        INNER JOIN video_tags vt ON vt.videoUri = pi.videoUri
        WHERE vt.normalizedTag = :normalizedTag
          AND p.id IN (:playlistIds)
        GROUP BY p.id, p.name, p.createdAt
        ORDER BY p.createdAt DESC
        """
    )
    suspend fun getPlaylistSummariesByIdsAndTag(
        playlistIds: List<String>,
        normalizedTag: String
    ): List<PlaylistSummary>

    @Query("SELECT * FROM playlists WHERE id = :playlistId LIMIT 1")
    suspend fun getPlaylist(playlistId: String): PlaylistEntity?

    @Query("SELECT * FROM playlist_items WHERE playlistId = :playlistId ORDER BY sortOrder ASC, addedAt ASC")
    suspend fun getPlaylistItems(playlistId: String): List<PlaylistItemEntity>

    @Query("SELECT * FROM video_tags WHERE videoUri = :videoUri ORDER BY tag ASC")
    suspend fun getTagsForVideo(videoUri: String): List<VideoTagEntity>

    @Query("SELECT * FROM video_tags ORDER BY videoUri ASC, tag ASC")
    suspend fun getAllVideoTags(): List<VideoTagEntity>

    @Query("SELECT DISTINCT tag FROM video_tags ORDER BY tag ASC")
    suspend fun getAllTags(): List<String>

    @Query(
        """
        SELECT DISTINCT videoUri FROM video_tags
        WHERE normalizedTag = :normalizedTag
        ORDER BY tag ASC
        """
    )
    suspend fun getVideoUrisByTag(normalizedTag: String): List<String>

    @Query("SELECT DISTINCT playlistId FROM playlist_search WHERE playlist_search MATCH :ftsQuery")
    suspend fun searchPlaylistIdsByQuery(ftsQuery: String): List<String>

    @Query("SELECT DISTINCT playlistId FROM playlist_items WHERE videoUri = :videoUri")
    suspend fun getPlaylistIdsByVideoUri(videoUri: String): List<String>

    @Query("SELECT DISTINCT playlistId FROM playlist_items WHERE videoUri = :target OR filePath = :target")
    suspend fun getPlaylistIdsByUriOrPath(target: String): List<String>
}
