package com.example.memeplayer.library

import android.view.LayoutInflater
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.memeplayer.R
import com.example.memeplayer.adapters.PlaylistEditorItemAdapter
import com.example.memeplayer.core_lib.playlist.PlaylistRepository
import com.example.memeplayer.models.PlaylistItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

object LibraryPlaylistEditorHelper {
    fun showPlaylistEditorDialog(
        fragment: Fragment,
        playlistId: String,
        playlistRepository: PlaylistRepository,
        onLibraryDataChanged: () -> Unit
    ) {
        fragment.viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            val playlist = playlistRepository.getPlaylist(playlistId)
            withContext(Dispatchers.Main) {
                if (playlist == null) {
                    Toast.makeText(
                        fragment.context,
                        fragment.getString(R.string.library_playlist_not_found),
                        Toast.LENGTH_SHORT
                    ).show()
                    return@withContext
                }

                val dialogView = LayoutInflater.from(fragment.requireContext())
                    .inflate(R.layout.dialog_playlist_editor, null)
                val recyclerView = dialogView.findViewById<RecyclerView>(R.id.recycler_playlist_editor_items)
                val emptyStateText = dialogView.findViewById<TextView>(R.id.text_playlist_editor_empty)
                lateinit var adapter: PlaylistEditorItemAdapter
                adapter = PlaylistEditorItemAdapter(playlist.items) { position ->
                    adapter.removeItem(position)
                    updateEmptyState(emptyStateText, adapter.getItems())
                }

                recyclerView.layoutManager = LinearLayoutManager(fragment.requireContext())
                recyclerView.adapter = adapter
                recyclerView.itemAnimator = null
                attachItemTouchHelper(recyclerView, adapter)
                updateEmptyState(emptyStateText, adapter.getItems())

                AlertDialog.Builder(fragment.requireContext())
                    .setTitle(fragment.getString(R.string.library_edit_playlist_title, playlist.name))
                    .setView(dialogView)
                    .setPositiveButton(R.string.library_save_playlist_changes) { _, _ ->
                        saveEditedPlaylist(
                            fragment = fragment,
                            playlistId = playlist.id,
                            playlistName = playlist.name,
                            originalCreatedAt = playlist.createdAt,
                            items = adapter.getItems(),
                            playlistRepository = playlistRepository,
                            onLibraryDataChanged = onLibraryDataChanged
                        )
                    }
                    .setNegativeButton(android.R.string.cancel, null)
                    .show()
            }
        }
    }

    private fun attachItemTouchHelper(
        recyclerView: RecyclerView,
        adapter: PlaylistEditorItemAdapter
    ) {
        val callback = object : ItemTouchHelper.SimpleCallback(
            ItemTouchHelper.UP or ItemTouchHelper.DOWN,
            0
        ) {
            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean {
                adapter.moveItem(viewHolder.bindingAdapterPosition, target.bindingAdapterPosition)
                return true
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit

            override fun isLongPressDragEnabled(): Boolean = true
        }
        ItemTouchHelper(callback).attachToRecyclerView(recyclerView)
    }

    private fun saveEditedPlaylist(
        fragment: Fragment,
        playlistId: String,
        playlistName: String,
        originalCreatedAt: Long,
        items: List<PlaylistItem>,
        playlistRepository: PlaylistRepository,
        onLibraryDataChanged: () -> Unit
    ) {
        fragment.viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            val updatedItems = items.mapIndexed { index, item ->
                item.copy(sortOrder = index)
            }
            val existingPlaylist = playlistRepository.getPlaylist(playlistId)
            if (existingPlaylist == null) {
                withContext(Dispatchers.Main) {
                    Toast.makeText(
                        fragment.context,
                        fragment.getString(R.string.library_playlist_not_found),
                        Toast.LENGTH_SHORT
                    ).show()
                }
                return@launch
            }

            playlistRepository.savePlaylist(
                existingPlaylist.copy(
                    name = playlistName,
                    createdAt = originalCreatedAt,
                    items = updatedItems
                )
            )

            withContext(Dispatchers.Main) {
                onLibraryDataChanged()
                Toast.makeText(
                    fragment.context,
                    fragment.getString(R.string.library_playlist_updated),
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    private fun updateEmptyState(
        emptyStateText: TextView,
        items: List<PlaylistItem>
    ) {
        emptyStateText.visibility = if (items.isEmpty()) android.view.View.VISIBLE else android.view.View.GONE
    }
}
