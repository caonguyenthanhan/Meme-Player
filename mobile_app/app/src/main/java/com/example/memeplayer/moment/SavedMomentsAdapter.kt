package com.example.memeplayer.moment

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.example.memeplayer.R

class SavedMomentsAdapter(
    private val onMomentClick: (SavedMoment) -> Unit,
    private val onMomentDeleteClick: (SavedMoment) -> Unit,
    private val formatTime: (Long) -> String
) : RecyclerView.Adapter<SavedMomentsAdapter.MomentViewHolder>() {

    private var items: List<SavedMoment> = emptyList()

    fun submitList(newItems: List<SavedMoment>) {
        items = newItems
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): MomentViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_saved_moment, parent, false)
        return MomentViewHolder(view)
    }

    override fun onBindViewHolder(holder: MomentViewHolder, position: Int) {
        holder.bind(items[position])
    }

    override fun getItemCount(): Int = items.size

    inner class MomentViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val container: View = itemView.findViewById(R.id.item_moment_container)
        private val txtRange: TextView = itemView.findViewById(R.id.txt_moment_range)
        private val txtName: TextView = itemView.findViewById(R.id.txt_moment_name)
        private val btnDelete: ImageButton = itemView.findViewById(R.id.btn_delete_moment)

        fun bind(moment: SavedMoment) {
            txtRange.text = "${formatTime(moment.startMs)} ➔ ${formatTime(moment.endMs)}"
            txtName.text = moment.name

            container.setOnClickListener { onMomentClick(moment) }
            btnDelete.setOnClickListener { onMomentDeleteClick(moment) }
        }
    }
}
