package com.example.memeplayer.library

import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.memeplayer.R
import com.example.memeplayer.core_lib.playlist.PlaylistRepository
import com.example.memeplayer.core_lib.playlist.PlaylistSummary
import com.example.memeplayer.models.PlaylistItem
import com.example.memeplayer.models.Video
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object LibraryVideoActionHelper {
    fun showVideoActionsDialog(
        fragment: Fragment,
        video: Video,
        playlistRepository: PlaylistRepository,
        onLibraryDataChanged: () -> Unit,
        onDeleteVideo: ((Video) -> Unit)? = null
    ) {
        val options = buildList {
            add(fragment.getString(R.string.library_add_to_playlist))
            add(fragment.getString(R.string.library_edit_tags))
            if (onDeleteVideo != null) {
                add(fragment.getString(R.string.library_delete_video))
            }
        }.toTypedArray()

        com.google.android.material.dialog.MaterialAlertDialogBuilder(
            fragment.requireContext(),
            R.style.ThemeOverlay_MemePlayer_DarkAlertDialog
        )
            .setTitle(video.name)
            .setItems(options) { _, which ->
                when (which) {
                    0 -> showAddToPlaylistDialog(fragment, video, playlistRepository, onLibraryDataChanged)
                    1 -> showEditTagsDialog(fragment, video, playlistRepository, onLibraryDataChanged)
                    2 -> onDeleteVideo?.invoke(video)
                }
            }
            .show()
    }

    private fun showAddToPlaylistDialog(
        fragment: Fragment,
        video: Video,
        playlistRepository: PlaylistRepository,
        onLibraryDataChanged: () -> Unit
    ) {
        fragment.viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            val summaries = playlistRepository.getPlaylistSummaries()
            withContext(Dispatchers.Main) {
                if (summaries.isEmpty()) {
                    Toast.makeText(
                        fragment.context,
                        fragment.getString(R.string.library_create_playlist_first),
                        Toast.LENGTH_SHORT
                    ).show()
                    return@withContext
                }

                AlertDialog.Builder(fragment.requireContext())
                    .setTitle(R.string.library_add_to_playlist)
                    .setItems(summaries.map { it.name }.toTypedArray()) { _, which ->
                        addVideoToPlaylist(
                            fragment = fragment,
                            summary = summaries[which],
                            video = video,
                            playlistRepository = playlistRepository,
                            onLibraryDataChanged = onLibraryDataChanged
                        )
                    }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
            }
        }
    }

    private fun showEditTagsDialog(
        fragment: Fragment,
        video: Video,
        playlistRepository: PlaylistRepository,
        onLibraryDataChanged: () -> Unit
    ) {
        fragment.viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            val existingTags = playlistRepository.getTagsForVideo(video.uri.toString())
            val suggestedTags = playlistRepository.getAllTags()
                .filterNot { existingTags.contains(it) }
                .take(6)
            withContext(Dispatchers.Main) {
                LibraryTagDialogHelper.showEditTagsDialog(
                    fragment = fragment,
                    initialTags = existingTags,
                    suggestedTags = suggestedTags
                ) { tags ->
                    saveVideoTags(fragment, video, tags, playlistRepository, onLibraryDataChanged)
                }
            }
        }
    }

    private fun saveVideoTags(
        fragment: Fragment,
        video: Video,
        tags: List<String>,
        playlistRepository: PlaylistRepository,
        onLibraryDataChanged: () -> Unit
    ) {
        fragment.viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            playlistRepository.saveTags(video.uri.toString(), tags)
            withContext(Dispatchers.Main) {
                onLibraryDataChanged()
                Toast.makeText(
                    fragment.context,
                    fragment.getString(R.string.library_tags_saved),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun addVideoToPlaylist(
        fragment: Fragment,
        summary: PlaylistSummary,
        video: Video,
        playlistRepository: PlaylistRepository,
        onLibraryDataChanged: () -> Unit
    ) {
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

            val alreadyExists = playlist.items.any { it.videoUri == video.uri.toString() }
            val updatedPlaylist = if (alreadyExists) {
                playlist
            } else {
                playlist.copy(
                    items = playlist.items + PlaylistItem(
                        videoUri = video.uri.toString(),
                        displayName = video.name,
                        filePath = video.path,
                        addedAt = System.currentTimeMillis(),
                        sortOrder = playlist.items.size
                    )
                )
            }
            playlistRepository.savePlaylist(updatedPlaylist)
            withContext(Dispatchers.Main) {
                onLibraryDataChanged()
                val message = if (alreadyExists) {
                    fragment.getString(R.string.library_video_already_in_playlist)
                } else {
                    fragment.getString(R.string.library_video_added_to_playlist)
                }
                Toast.makeText(fragment.context, message, Toast.LENGTH_SHORT).show()
            }
        }
    }
}
