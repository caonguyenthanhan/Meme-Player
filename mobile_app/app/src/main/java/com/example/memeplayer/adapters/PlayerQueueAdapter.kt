package com.example.memeplayer.adapters

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.recyclerview.widget.RecyclerView
import com.example.memeplayer.R
import com.example.memeplayer.core_lib.playlist.PlayerPlaylistEntry

class PlayerQueueAdapter(
    private var items: List<PlayerPlaylistEntry>,
    private var currentUriString: String?,
    private val onItemClick: (PlayerPlaylistEntry) -> Unit
) : RecyclerView.Adapter<PlayerQueueAdapter.PlayerQueueViewHolder>() {

    class PlayerQueueViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val titleTextView: TextView = itemView.findViewById(R.id.text_queue_title)
        val subtitleTextView: TextView = itemView.findViewById(R.id.text_queue_subtitle)
        val currentBadge: View = itemView.findViewById(R.id.view_queue_current)
    }

    fun updateData(newItems: List<PlayerPlaylistEntry>, newCurrentUriString: String?) {
        val diffCallback = object : androidx.recyclerview.widget.DiffUtil.Callback() {
            override fun getOldListSize() = items.size
            override fun getNewListSize() = newItems.size
            
            override fun areItemsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean {
                return items[oldItemPosition].uriString == newItems[newItemPosition].uriString
            }
            
            override fun areContentsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean {
                val oldItem = items[oldItemPosition]
                val newItem = newItems[newItemPosition]
                val oldIsCurrent = oldItem.uriString == currentUriString
                val newIsCurrent = newItem.uriString == newCurrentUriString
                return oldItem == newItem && oldIsCurrent == newIsCurrent
            }
        }
        val diffResult = androidx.recyclerview.widget.DiffUtil.calculateDiff(diffCallback)
        items = newItems
        currentUriString = newCurrentUriString
        diffResult.dispatchUpdatesTo(this)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): PlayerQueueViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_player_queue, parent, false)
        return PlayerQueueViewHolder(view)
    }

    override fun onBindViewHolder(holder: PlayerQueueViewHolder, position: Int) {
        val entry = items[position]
        val isCurrent = entry.uriString == currentUriString
        holder.titleTextView.text = entry.title
        holder.subtitleTextView.text = entry.subtitle.ifBlank { if (isCurrent) "Đang phát" else "" }
        holder.subtitleTextView.isVisible = holder.subtitleTextView.text.isNotBlank()
        holder.currentBadge.isVisible = isCurrent
        holder.itemView.alpha = if (isCurrent) 1f else 0.9f
        holder.itemView.setOnClickListener { onItemClick(entry) }
    }

    override fun getItemCount(): Int = items.size
}
