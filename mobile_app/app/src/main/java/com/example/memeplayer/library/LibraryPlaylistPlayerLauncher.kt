package com.example.memeplayer.library

import android.content.Context
import android.content.Intent
import android.net.Uri
import com.example.memeplayer.VideoPlayerActivity
import com.example.memeplayer.core_lib.playlist.PlayerPlaylistEntry
import com.example.memeplayer.core_lib.playlist.PlayerPlaylistResolver
import com.example.memeplayer.models.Playlist

object LibraryPlaylistPlayerLauncher {
    fun buildIntent(context: Context, playlist: Playlist): Intent {
        val firstItem = playlist.items.first()
        return Intent(context, VideoPlayerActivity::class.java).apply {
            data = Uri.parse(firstItem.videoUri)
            PlayerPlaylistResolver.attachPlaylist(
                intent = this,
                playlistTitle = playlist.name,
                entries = playlist.items.map { item ->
                    PlayerPlaylistEntry(
                        uriString = item.videoUri,
                        title = item.displayName.substringBeforeLast('.'),
                        subtitle = item.filePath
                    )
                }
            )
        }
    }
}
