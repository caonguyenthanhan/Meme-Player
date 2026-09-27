package com.example.memeplayer.transcript

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.memeplayer.R

class TranscriptAdapter(
    private val onCueClick: (Triple<Long, Long, String>) -> Unit,
    private val onCueLoopClick: (Triple<Long, Long, String>) -> Unit,
    private val formatTime: (Long) -> String
) : RecyclerView.Adapter<TranscriptAdapter.CueViewHolder>() {

    private var items: List<Triple<Long, Long, String>> = emptyList()
    private var activePositionMs: Long = -1L

    fun submitList(newItems: List<Triple<Long, Long, String>>) {
        items = newItems
        notifyDataSetChanged()
    }

    fun updateActivePosition(positionMs: Long) {
        val oldIndex = TranscriptHelper.findActiveCueIndex(items, activePositionMs)
        val newIndex = TranscriptHelper.findActiveCueIndex(items, positionMs)
        activePositionMs = positionMs
        if (oldIndex != newIndex) {
            if (oldIndex in items.indices) notifyItemChanged(oldIndex)
            if (newIndex in items.indices) notifyItemChanged(newIndex)
        }
    }

    fun getActiveCueIndex(): Int {
        return TranscriptHelper.findActiveCueIndex(items, activePositionMs)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): CueViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_transcript_cue, parent, false)
        return CueViewHolder(view)
    }

    override fun onBindViewHolder(holder: CueViewHolder, position: Int) {
        val item = items[position]
        holder.bind(item, activePositionMs in item.first..item.second)
    }

    override fun getItemCount(): Int = items.size

    inner class CueViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val container: View = itemView.findViewById(R.id.item_cue_container)
        private val txtTimestamp: TextView = itemView.findViewById(R.id.txt_cue_timestamp)
        private val txtText: TextView = itemView.findViewById(R.id.txt_cue_text)
        private val btnLoop: ImageButton = itemView.findViewById(R.id.btn_cue_loop)

        fun bind(cue: Triple<Long, Long, String>, isActive: Boolean) {
            val (start, _, text) = cue
            txtTimestamp.text = formatTime(start)
            txtText.text = text

            if (isActive) {
                container.setBackgroundColor(Color.parseColor("#3300E471")) // Subtle primary accent
                txtText.setTextColor(Color.WHITE)
            } else {
                container.setBackgroundColor(Color.TRANSPARENT)
                txtText.setTextColor(Color.parseColor("#E5E2E1"))
            }

            container.setOnClickListener { onCueClick(cue) }
            btnLoop.setOnClickListener { onCueLoopClick(cue) }
        }
    }
}
