package com.example.memeplayer.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.memeplayer.R
import com.example.memeplayer.models.PlaylistItem
import com.google.android.material.button.MaterialButton
import java.util.Collections

class PlaylistEditorItemAdapter(
    items: List<PlaylistItem>,
    private val onRemoveClick: (Int) -> Unit
) : RecyclerView.Adapter<PlaylistEditorItemAdapter.PlaylistEditorItemViewHolder>() {
    private val playlistItems = items.toMutableList()

    fun getItems(): List<PlaylistItem> = playlistItems.toList()

    fun moveItem(fromPosition: Int, toPosition: Int) {
        if (fromPosition == toPosition) {
            return
        }
        Collections.swap(playlistItems, fromPosition, toPosition)
        notifyItemMoved(fromPosition, toPosition)
    }

    fun removeItem(position: Int) {
        if (position !in playlistItems.indices) {
            return
        }
        playlistItems.removeAt(position)
        notifyItemRemoved(position)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PlaylistEditorItemViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_playlist_editor_video, parent, false)
        return PlaylistEditorItemViewHolder(view)
    }

    override fun onBindViewHolder(holder: PlaylistEditorItemViewHolder, position: Int) {
        val item = playlistItems[position]
        holder.titleTextView.text = item.displayName
        holder.subtitleTextView.text = item.filePath.ifBlank { item.videoUri }
        holder.removeButton.setOnClickListener {
            onRemoveClick(holder.bindingAdapterPosition)
        }
    }

    override fun getItemCount(): Int = playlistItems.size

    class PlaylistEditorItemViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val titleTextView: TextView = itemView.findViewById(R.id.text_playlist_editor_title)
        val subtitleTextView: TextView = itemView.findViewById(R.id.text_playlist_editor_subtitle)
        val removeButton: MaterialButton = itemView.findViewById(R.id.btn_remove_playlist_item)
    }
}
