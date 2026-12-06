package com.example.memeplayer.core_lib.playlist

import android.content.Context
import androidx.room.withTransaction
import com.example.memeplayer.models.Playlist
import com.example.memeplayer.models.PlaylistItem
import com.google.gson.Gson
import java.text.Normalizer

class PlaylistRepository private constructor(
    private val database: PlaylistDatabase,
    private val dao: PlaylistDao = database.playlistDao()
) {
    suspend fun savePlaylist(playlist: Playlist) {
        dao.upsertPlaylist(
            PlaylistEntity(
                id = playlist.id,
                name = playlist.name,
                normalizedName = normalizeForSearch(playlist.name),
                createdAt = playlist.createdAt
            )
        )
        dao.deletePlaylistItems(playlist.id)
        dao.upsertPlaylistItems(
            playlist.items.mapIndexed { index, item ->
                PlaylistItemEntity(
                    playlistId = playlist.id,
                    videoUri = item.videoUri,
                    displayName = item.displayName,
                    normalizedDisplayName = normalizeForSearch(item.displayName),
                    filePath = item.filePath,
                    addedAt = item.addedAt,
                    sortOrder = item.sortOrder.takeIf { it != 0 } ?: index
                )
            }
        )
        rebuildPlaylistSearch(playlist)
    }

    suspend fun saveTags(videoUri: String, tags: List<String>) {
        dao.deleteVideoTags(videoUri)
        dao.upsertVideoTags(
            tags.distinct().map { tag ->
                VideoTagEntity(
                    videoUri = videoUri,
                    tag = tag,
                    normalizedTag = normalizeForSearch(tag)
                )
            }
        )

        dao.getPlaylistIdsByVideoUri(videoUri).forEach { playlistId ->
            val playlist = getPlaylist(playlistId)
            if (playlist != null) {
                rebuildPlaylistSearch(playlist)
            }
        }
    }

    suspend fun getTagsForVideo(videoUri: String): List<String> {
        return dao.getTagsForVideo(videoUri).map(VideoTagEntity::tag)
    }

    suspend fun getAllTags(): List<String> {
        return dao.getAllTags()
    }

    suspend fun getVideoUrisByTag(tag: String): Set<String> {
        return dao.getVideoUrisByTag(normalizeForSearch(tag)).toSet()
    }

    suspend fun getPlaylistSummaries(
        query: String? = null,
        selectedTag: String? = null
    ): List<PlaylistSummary> {
        val normalizedTag = selectedTag?.takeIf { it.isNotBlank() }?.let(::normalizeForSearch)
        val ftsQuery = query?.takeIf { it.isNotBlank() }?.let(::buildFtsQuery)

        return when {
            ftsQuery == null && normalizedTag == null -> dao.getPlaylistSummaries()
            ftsQuery == null && normalizedTag != null -> dao.getPlaylistSummariesByTag(normalizedTag)
            ftsQuery != null && normalizedTag == null -> {
                val playlistIds = dao.searchPlaylistIdsByQuery(ftsQuery)
                if (playlistIds.isEmpty()) emptyList() else dao.getPlaylistSummariesByIds(playlistIds)
            }

            else -> {
                val playlistIds = dao.searchPlaylistIdsByQuery(ftsQuery!!)
                if (playlistIds.isEmpty()) {
                    emptyList()
                } else {
                    dao.getPlaylistSummariesByIdsAndTag(playlistIds, normalizedTag!!)
                }
            }
        }
    }

    suspend fun getPlaylist(playlistId: String): Playlist? {
        val playlist = dao.getPlaylist(playlistId) ?: return null
        val items = dao.getPlaylistItems(playlistId).map {
            PlaylistItem(
                videoUri = it.videoUri,
                displayName = it.displayName,
                filePath = it.filePath,
                addedAt = it.addedAt,
                sortOrder = it.sortOrder
            )
        }
        val tags = items
            .flatMap { dao.getTagsForVideo(it.videoUri).map(VideoTagEntity::tag) }
            .distinct()
            .sorted()
        return Playlist(
            id = playlist.id,
            name = playlist.name,
            createdAt = playlist.createdAt,
            items = items,
            tags = tags
        )
    }

    suspend fun deletePlaylist(playlistId: String) {
        dao.deletePlaylistItems(playlistId)
        dao.deletePlaylistSearch(playlistId)
        dao.deletePlaylist(playlistId)
    }

    suspend fun removeVideoReferences(videoUri: String) {
        if (videoUri.isBlank()) return
        val targets = buildReferenceKeys(videoUri)
        val affectedPlaylistIds = targets
            .flatMap { key -> dao.getPlaylistIdsByUriOrPath(key) }
            .distinct()
        targets.forEach { key ->
            dao.deletePlaylistItemsByUriOrPath(key)
            dao.deleteVideoTags(key)
        }
        affectedPlaylistIds.forEach { playlistId ->
            val playlist = getPlaylist(playlistId)
            if (playlist != null) {
                rebuildPlaylistSearch(playlist)
            }
        }
    }

    private fun buildReferenceKeys(value: String): List<String> {
        val keys = linkedSetOf(value)
        if (value.startsWith("file://", ignoreCase = true)) {
            runCatching { android.net.Uri.parse(value).path }
                .getOrNull()
                ?.takeIf { it.isNotBlank() }
                ?.let { path ->
                    keys.add(path)
                    keys.add(android.net.Uri.fromFile(java.io.File(path)).toString())
                }
        } else if (value.startsWith("/")) {
            keys.add(android.net.Uri.fromFile(java.io.File(value)).toString())
        }
        return keys.toList()
    }

    suspend fun exportJson(): String {
        val playlists = dao.getPlaylistSummaries().mapNotNull { getPlaylist(it.id) }
        val allTagEntities = dao.getAllVideoTags()
        val tags = allTagEntities
            .groupBy { it.videoUri }
            .mapValues { (_, entities) -> entities.map(VideoTagEntity::tag).distinct().sorted() }
        return Gson().toJson(PlaylistBackupPayload(playlists, tags))
    }

    suspend fun importJson(json: String) {
        val payload = Gson().fromJson(json, PlaylistBackupPayload::class.java)
            ?: throw IllegalArgumentException("Empty or invalid backup JSON")
        @Suppress("SENSELESS_COMPARISON")
        if (payload.playlists == null || payload.tagsByVideo == null) {
            throw IllegalArgumentException("Backup JSON missing playlists or tagsByVideo")
        }
        database.withTransaction {
            dao.deleteAllPlaylistItems()
            dao.deleteAllVideoTags()
            dao.deleteAllPlaylistSearch()
            dao.deleteAllPlaylists()

            payload.playlists.forEach { playlist ->
                @Suppress("SENSELESS_COMPARISON")
                if (playlist == null || playlist.id == null || playlist.name == null || playlist.items == null) {
                    throw IllegalArgumentException("Backup JSON contains malformed playlist entry")
                }
                savePlaylist(playlist)
            }
            payload.tagsByVideo.forEach { (videoUri, tags) ->
                @Suppress("SENSELESS_COMPARISON")
                if (videoUri == null || tags == null) {
                    throw IllegalArgumentException("Backup JSON contains malformed tag entry")
                }
                saveTags(videoUri, tags)
            }
        }
    }

    private suspend fun rebuildPlaylistSearch(playlist: Playlist) {
        dao.deletePlaylistSearch(playlist.id)
        val itemTexts = playlist.items.flatMap { item ->
            listOf(
                item.displayName,
                normalizeForSearch(item.displayName),
                item.filePath,
                normalizeForSearch(item.filePath)
            )
        }
        val tagTexts = playlist.items
            .flatMap { item -> dao.getTagsForVideo(item.videoUri).map(VideoTagEntity::tag) }
            .distinct()
            .flatMap { tag -> listOf(tag, normalizeForSearch(tag)) }

        dao.upsertPlaylistSearch(
            PlaylistSearchEntity(
                playlistId = playlist.id,
                searchableText = buildList {
                    add(playlist.name)
                    add(normalizeForSearch(playlist.name))
                    addAll(itemTexts)
                    addAll(tagTexts)
                }.filter { it.isNotBlank() }
                    .joinToString(" ")
            )
        )
    }

    companion object {
        @Volatile
        private var instance: PlaylistRepository? = null

        fun getInstance(context: Context): PlaylistRepository {
            return instance ?: synchronized(this) {
                instance ?: PlaylistRepository(
                    PlaylistDatabase.getInstance(context)
                ).also { instance = it }
            }
        }

        internal fun resetInstanceForTest() {
            synchronized(this) {
                instance = null
                PlaylistDatabase.resetInstanceForTest()
            }
        }

        fun normalizeForSearch(value: String): String {
            val normalized = Normalizer.normalize(value.lowercase(), Normalizer.Form.NFD)
            return normalized.replace("\\p{Mn}+".toRegex(), "")
        }

        private fun buildFtsQuery(value: String): String {
            return normalizeForSearch(value)
                .split(Regex("[^\\p{L}\\p{N}]+"))
                .filter { it.isNotBlank() }
                .joinToString(" AND ") { "$it*" }
        }
    }
}
