package com.example.memeplayer.library

import android.widget.EditText
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import com.example.memeplayer.R

object LibraryPlaylistDialogHelper {
    fun showCreatePlaylistDialog(
        fragment: Fragment,
        onCreate: (String) -> Unit
    ) {
        val input = EditText(fragment.requireContext()).apply {
            hint = fragment.getString(R.string.library_playlist_name_hint)
        }
        AlertDialog.Builder(fragment.requireContext())
            .setTitle(R.string.library_create_playlist_title)
            .setView(input)
            .setPositiveButton(R.string.library_create) { _, _ ->
                onCreate(input.text?.toString().orEmpty().trim())
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    fun showDeletePlaylistDialog(
        fragment: Fragment,
        playlistName: String,
        onDelete: () -> Unit
    ) {
        AlertDialog.Builder(fragment.requireContext())
            .setTitle(R.string.library_delete_playlist)
            .setMessage(fragment.getString(R.string.library_delete_playlist_message, playlistName))
            .setPositiveButton(R.string.library_delete) { _, _ -> onDelete() }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }

    fun showRenamePlaylistDialog(
        fragment: Fragment,
        currentName: String,
        onRename: (String) -> Unit
    ) {
        val input = EditText(fragment.requireContext()).apply {
            hint = fragment.getString(R.string.library_playlist_name_hint)
            setText(currentName)
            setSelection(currentName.length)
        }
        AlertDialog.Builder(fragment.requireContext())
            .setTitle(R.string.library_rename_playlist)
            .setView(input)
            .setPositiveButton(R.string.library_rename) { _, _ ->
                onRename(input.text?.toString().orEmpty().trim())
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}
