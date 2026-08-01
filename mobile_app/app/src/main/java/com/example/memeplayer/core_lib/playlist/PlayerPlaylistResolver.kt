package com.example.memeplayer.core_lib.playlist

import android.content.ContentUris
import android.content.ContentResolver
import android.content.Context
import android.content.Intent
import android.database.Cursor
import android.net.Uri
import android.provider.MediaStore
import com.example.memeplayer.RandomVideoPicker
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import java.io.File
import java.util.Locale

class PlayerPlaylistResolver(
    private val context: Context
) {
    private val contentResolver: ContentResolver = context.contentResolver
    private val gson = Gson()

    fun resolve(intent: Intent?, currentUri: Uri, autoplayEnabled: Boolean): PlayerPlaylistSession? {
        val explicit = parseExplicitSession(intent, currentUri, autoplayEnabled)
        return explicit ?: buildFallbackSession(currentUri, autoplayEnabled)
    }

    private fun parseExplicitSession(
        intent: Intent?,
        currentUri: Uri,
        autoplayEnabled: Boolean
    ): PlayerPlaylistSession? {
        val rawJson = intent?.getStringExtra(EXTRA_PLAYLIST_JSON) ?: return null
        val type = object : TypeToken<List<PlayerPlaylistEntry>>() {}.type
        val items = runCatching { gson.fromJson<List<PlayerPlaylistEntry>>(rawJson, type) }.getOrNull()
            ?.filter { it.uriString.isNotBlank() }
            ?.distinctBy { it.uriString }
            ?: return null
        if (items.isEmpty()) return null

        val currentIndex = items.indexOfFirst { it.uriString == currentUri.toString() }
            .takeIf { it >= 0 }
            ?: 0
        val title = intent.getStringExtra(EXTRA_PLAYLIST_TITLE)
            ?.takeIf { it.isNotBlank() }
            ?: "Current Playlist"
        return PlayerPlaylistSession(
            title = title,
            items = items,
            currentIndex = currentIndex,
            autoplayEnabled = autoplayEnabled
        )
    }

    private fun buildFallbackSession(currentUri: Uri, autoplayEnabled: Boolean): PlayerPlaylistSession? {
        val entries = when (currentUri.scheme?.lowercase(Locale.ROOT)) {
            "file" -> buildFromFileUri(currentUri)
            "content" -> buildFromMediaStore(currentUri)
            else -> emptyList()
        }
        if (entries.isEmpty()) return null

        val currentIndex = entries.indexOfFirst { it.uriString == currentUri.toString() }
            .takeIf { it >= 0 }
            ?: 0
        return PlayerPlaylistSession(
            title = "Current Folder",
            items = entries,
            currentIndex = currentIndex,
            autoplayEnabled = autoplayEnabled
        )
    }

    private fun buildFromFileUri(currentUri: Uri): List<PlayerPlaylistEntry> {
        val currentFile = currentUri.path?.let(::File) ?: return emptyList()
        val parent = currentFile.parentFile ?: return emptyList()
        return parent.listFiles()
            ?.filter { RandomVideoPicker.isVideoFile(it) }
            ?.sortedBy { it.name.lowercase(Locale.ROOT) }
            ?.map {
                PlayerPlaylistEntry(
                    uriString = Uri.fromFile(it).toString(),
                    title = it.nameWithoutExtension,
                    subtitle = parent.name
                )
            }
            ?: emptyList()
    }

    private fun buildFromMediaStore(currentUri: Uri): List<PlayerPlaylistEntry> {
        val currentInfo = queryMediaStoreVideoInfo(currentUri) ?: return emptyList()

        val selection: String
        val selectionArgs: Array<String>

        val bucketId = currentInfo.bucketId?.takeIf { it.isNotBlank() }
        val relativePath = currentInfo.relativePath?.takeIf { it.isNotBlank() }
        val parentDir = currentInfo.dataPath?.substringBeforeLast('/', missingDelimiterValue = "")
            ?.takeIf { it.isNotBlank() }

        if (bucketId != null) {
            selection = "${MediaStore.Video.Media.BUCKET_ID} = ?"
            selectionArgs = arrayOf(bucketId)
        } else if (relativePath != null) {
            selection = "${MediaStore.Video.Media.RELATIVE_PATH} = ?"
            selectionArgs = arrayOf(relativePath)
        } else if (parentDir != null) {
            selection = "${MediaStore.Video.Media.DATA} LIKE ? AND ${MediaStore.Video.Media.DATA} NOT LIKE ?"
            selectionArgs = arrayOf("$parentDir/%", "$parentDir/%/%")
        } else {
            return emptyList()
        }

        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME
        )
        val cursor = runCatching {
            contentResolver.query(
                currentInfo.collection,
                projection,
                selection,
                selectionArgs,
                "${MediaStore.Video.Media.DISPLAY_NAME} ASC"
            )
        }.getOrNull() ?: return emptyList()

        cursor.use {
            val idIndex = it.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val nameIndex = it.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
            val subtitle = relativePath?.trimEnd('/', '\\').orEmpty()

            val entries = mutableListOf<PlayerPlaylistEntry>()
            while (it.moveToNext()) {
                val id = it.getLong(idIndex)
                val name = it.getString(nameIndex).orEmpty()
                entries.add(
                    PlayerPlaylistEntry(
                        uriString = ContentUris.withAppendedId(currentInfo.collection, id).toString(),
                        title = name.substringBeforeLast('.'),
                        subtitle = subtitle
                    )
                )
            }
            return entries
        }
    }

    private data class MediaStoreVideoInfo(
        val id: Long,
        val dataPath: String?,
        val relativePath: String?,
        val bucketId: String?,
        val collection: Uri
    )

    private fun queryMediaStoreVideoInfo(uri: Uri): MediaStoreVideoInfo? {
        val collection = if (uri.toString().contains("/internal/", ignoreCase = true)) {
            MediaStore.Video.Media.INTERNAL_CONTENT_URI
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }

        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DATA,
            MediaStore.Video.Media.RELATIVE_PATH,
            MediaStore.Video.Media.BUCKET_ID
        )

        val cursor: Cursor = runCatching {
            contentResolver.query(uri, projection, null, null, null)
        }.getOrNull() ?: return null

        cursor.use {
            if (!it.moveToFirst()) return null
            val idIndex = it.getColumnIndex(MediaStore.Video.Media._ID)
            val dataIndex = it.getColumnIndex(MediaStore.Video.Media.DATA)
            val relIndex = it.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
            val bucketIdIndex = it.getColumnIndex(MediaStore.Video.Media.BUCKET_ID)
            return MediaStoreVideoInfo(
                id = if (idIndex >= 0) it.getLong(idIndex) else return null,
                dataPath = if (dataIndex >= 0) it.getString(dataIndex) else null,
                relativePath = if (relIndex >= 0) it.getString(relIndex) else null,
                bucketId = if (bucketIdIndex >= 0) it.getString(bucketIdIndex) else null,
                collection = collection
            )
        }
    }

    companion object {
        const val EXTRA_PLAYLIST_JSON = "com.example.memeplayer.extra.PLAYLIST_JSON"
        const val EXTRA_PLAYLIST_TITLE = "com.example.memeplayer.extra.PLAYLIST_TITLE"

        fun attachPlaylist(
            intent: Intent,
            playlistTitle: String,
            entries: List<PlayerPlaylistEntry>
        ) {
            if (entries.isEmpty()) return
            val json = Gson().toJson(entries.distinctBy { it.uriString })
            intent.putExtra(EXTRA_PLAYLIST_JSON, json)
            intent.putExtra(EXTRA_PLAYLIST_TITLE, playlistTitle)
        }
    }
}
