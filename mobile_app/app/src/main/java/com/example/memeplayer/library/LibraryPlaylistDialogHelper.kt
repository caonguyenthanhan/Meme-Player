package com.example.memeplayer.library

import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.widget.EditText
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import androidx.fragment.app.Fragment
import com.example.memeplayer.R
import com.google.android.material.dialog.MaterialAlertDialogBuilder

object LibraryPlaylistDialogHelper {
    fun showCreatePlaylistDialog(
        fragment: Fragment,
        onCreate: (String) -> Unit
    ) {
        val ctx = fragment.requireContext()
        val input = EditText(ctx).apply {
            hint = fragment.getString(R.string.library_playlist_name_hint)
            setTextColor(ContextCompat.getColor(ctx, R.color.on_surface))
            setHintTextColor(ContextCompat.getColor(ctx, R.color.on_surface_variant))
        }
        MaterialAlertDialogBuilder(ctx, R.style.ThemeOverlay_MemePlayer_DarkAlertDialog)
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
        val ctx = fragment.requireContext()
        val dialog = MaterialAlertDialogBuilder(ctx, R.style.ThemeOverlay_MemePlayer_DarkAlertDialog)
            .setTitle(R.string.library_delete_playlist)
            .setMessage(fragment.getString(R.string.library_delete_playlist_message, playlistName))
            .setPositiveButton(R.string.library_delete) { _, _ -> onDelete() }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
        dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.apply {
            setTextColor(ContextCompat.getColor(ctx, R.color.error_action))
            backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(ctx, R.color.error_surface))
            typeface = Typeface.DEFAULT_BOLD
        }
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE)?.apply {
            setTextColor(ContextCompat.getColor(ctx, R.color.on_surface_variant))
            backgroundTintList = ColorStateList.valueOf(Color.TRANSPARENT)
        }
    }

    fun showRenamePlaylistDialog(
        fragment: Fragment,
        currentName: String,
        onRename: (String) -> Unit
    ) {
        val ctx = fragment.requireContext()
        val input = EditText(ctx).apply {
            hint = fragment.getString(R.string.library_playlist_name_hint)
            setTextColor(ContextCompat.getColor(ctx, R.color.on_surface))
            setHintTextColor(ContextCompat.getColor(ctx, R.color.on_surface_variant))
            setText(currentName)
            setSelection(currentName.length)
        }
        MaterialAlertDialogBuilder(ctx, R.style.ThemeOverlay_MemePlayer_DarkAlertDialog)
            .setTitle(R.string.library_rename_playlist)
            .setView(input)
            .setPositiveButton(R.string.library_rename) { _, _ ->
                onRename(input.text?.toString().orEmpty().trim())
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}
