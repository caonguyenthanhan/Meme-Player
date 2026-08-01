package com.example.memeplayer.library

import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.memeplayer.R
import com.example.memeplayer.core_lib.playlist.PlaylistRepository
import com.example.memeplayer.core_lib.playlist.PlaylistSummary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object LibraryPlaylistActionHelper {
    fun showPlaylistActionsDialog(
        fragment: Fragment,
        summary: PlaylistSummary,
        playlistRepository: PlaylistRepository,
        onLibraryDataChanged: () -> Unit
    ) {
        AlertDialog.Builder(fragment.requireContext())
            .setTitle(summary.name)
            .setItems(
                arrayOf(
                    fragment.getString(R.string.library_edit_playlist),
                    fragment.getString(R.string.library_rename_playlist),
                    fragment.getString(R.string.library_delete_playlist)
                )
            ) { _, which ->
                if (which == 0) {
                    LibraryPlaylistEditorHelper.showPlaylistEditorDialog(
                        fragment = fragment,
                        playlistId = summary.id,
                        playlistRepository = playlistRepository,
                        onLibraryDataChanged = onLibraryDataChanged
                    )
                } else if (which == 1) {
                    showRenamePlaylistDialog(fragment, summary, playlistRepository, onLibraryDataChanged)
                } else {
                    showDeletePlaylistDialog(fragment, summary, playlistRepository, onLibraryDataChanged)
                }
            }
            .show()
    }

    private fun showRenamePlaylistDialog(
        fragment: Fragment,
        summary: PlaylistSummary,
        playlistRepository: PlaylistRepository,
        onLibraryDataChanged: () -> Unit
    ) {
        LibraryPlaylistDialogHelper.showRenamePlaylistDialog(
            fragment = fragment,
            currentName = summary.name
        ) { renamedName ->
            if (renamedName.isBlank()) {
                Toast.makeText(
                    fragment.context,
                    fragment.getString(R.string.library_playlist_name_required),
                    Toast.LENGTH_SHORT
                ).show()
                return@showRenamePlaylistDialog
            }
            fragment.viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
                val playlist = playlistRepository.getPlaylist(summary.id)
                if (playlist == null) {
                    withContext(Dispatchers.Main) {
                        Toast.makeText(
                            fragment.context,
                            fragment.getString(R.string.library_playlist_not_found),
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    return@launch
                }
                playlistRepository.savePlaylist(playlist.copy(name = renamedName))
                withContext(Dispatchers.Main) {
                    onLibraryDataChanged()
                    Toast.makeText(
                        fragment.context,
                        fragment.getString(R.string.library_playlist_renamed),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    private fun showDeletePlaylistDialog(
        fragment: Fragment,
        summary: PlaylistSummary,
        playlistRepository: PlaylistRepository,
        onLibraryDataChanged: () -> Unit
    ) {
        LibraryPlaylistDialogHelper.showDeletePlaylistDialog(
            fragment = fragment,
            playlistName = summary.name
        ) {
            fragment.viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
                playlistRepository.deletePlaylist(summary.id)
                withContext(Dispatchers.Main) {
                    onLibraryDataChanged()
                    Toast.makeText(
                        fragment.context,
                        fragment.getString(R.string.library_playlist_deleted),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }
}
