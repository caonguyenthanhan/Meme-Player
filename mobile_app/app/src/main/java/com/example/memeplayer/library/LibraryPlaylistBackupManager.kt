package com.example.memeplayer.library

import android.content.ContentResolver
import android.net.Uri
import com.example.memeplayer.core_lib.playlist.PlaylistRepository

class LibraryPlaylistBackupManager(
    private val contentResolver: ContentResolver,
    private val playlistRepository: PlaylistRepository
) {
    suspend fun exportToUri(uri: Uri) {
        val payload = playlistRepository.exportJson()
        contentResolver.openOutputStream(uri)?.bufferedWriter()?.use { writer ->
            writer.write(payload)
        } ?: error("Unable to open export destination.")
    }

    suspend fun importFromUri(uri: Uri) {
        val json = contentResolver.openInputStream(uri)?.bufferedReader()?.use { reader ->
            reader.readText()
        } ?: error("Unable to open import source.")
        playlistRepository.importJson(json)
    }
}
