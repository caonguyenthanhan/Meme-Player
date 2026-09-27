package com.example.memeplayer.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.memeplayer.R
import com.example.memeplayer.core_lib.playlist.PlaylistSummary

class PlaylistAdapter(
    private val onPlaylistClick: (PlaylistSummary) -> Unit,
    private val onPlaylistLongClick: (PlaylistSummary) -> Unit = {}
) :
    RecyclerView.Adapter<PlaylistAdapter.PlaylistViewHolder>() {
    private val playlistList = mutableListOf<PlaylistSummary>()

    fun updateData(items: List<PlaylistSummary>) {
        val diffCallback = object : androidx.recyclerview.widget.DiffUtil.Callback() {
            override fun getOldListSize() = playlistList.size
            override fun getNewListSize() = items.size
            override fun areItemsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean {
                return playlistList[oldItemPosition].id == items[newItemPosition].id
            }
            override fun areContentsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean {
                return playlistList[oldItemPosition] == items[newItemPosition]
            }
        }
        val diffResult = androidx.recyclerview.widget.DiffUtil.calculateDiff(diffCallback)
        playlistList.clear()
        playlistList.addAll(items)
        diffResult.dispatchUpdatesTo(this)
    }

    class PlaylistViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val nameTextView: TextView = itemView.findViewById(R.id.text_playlist_name)
        val countTextView: TextView = itemView.findViewById(R.id.text_video_count)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PlaylistViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_playlist, parent, false)
        return PlaylistViewHolder(view)
    }

    override fun onBindViewHolder(holder: PlaylistViewHolder, position: Int) {
        val playlist = playlistList[position]
        holder.nameTextView.text = playlist.name
        val itemCount = playlist.videoCount
        val itemLabel = if (itemCount == 1) "video" else "videos"
        holder.countTextView.text = "$itemCount $itemLabel"
        holder.itemView.setOnClickListener {
            onPlaylistClick(playlist)
        }
        holder.itemView.setOnLongClickListener {
            onPlaylistLongClick(playlist)
            true
        }
    }

    override fun getItemCount(): Int = playlistList.size
}
