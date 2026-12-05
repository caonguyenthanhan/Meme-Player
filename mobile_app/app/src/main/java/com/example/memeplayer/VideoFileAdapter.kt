package com.example.memeplayer

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.ImageButton
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy

class VideoFileAdapter(
    private val onItemClick: (FileItem) -> Unit,
    private val onVideoActionClick: ((FileItem) -> Unit)? = null
) : RecyclerView.Adapter<VideoFileAdapter.ViewHolder>() {

    private var items = listOf<FileItem>()
    private var isGridMode = false

    fun updateItems(newItems: List<FileItem>) {
        items = newItems
        notifyDataSetChanged()
    }

    fun setGridMode(enabled: Boolean) {
        if (isGridMode == enabled) return
        isGridMode = enabled
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): ViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_file, parent, false)
        return ViewHolder(view)
    }

    override fun onBindViewHolder(holder: ViewHolder, position: Int) {
        val item = items[position]
        holder.bind(item)
    }
    
    fun getItemAt(position: Int): FileItem? {
        return if (position in 0 until items.size) items[position] else null
    }

    override fun getItemCount(): Int = items.size

    inner class ViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val thumbnailContainer: FrameLayout = itemView.findViewById(R.id.thumbnailContainer)
        private val iconImageView: ImageView = itemView.findViewById(R.id.iconImageView)
        private val nameTextView: TextView = itemView.findViewById(R.id.nameTextView)
        private val sizeTextView: TextView = itemView.findViewById(R.id.sizeTextView)
        private val durationTextView: TextView = itemView.findViewById(R.id.durationTextView)
        private val moreButton: ImageButton? = itemView.findViewById(R.id.btn_file_more)

        fun bind(item: FileItem) {
            nameTextView.text = item.displayName
            Glide.with(itemView).clear(iconImageView)
            applyIconMode()
            
            when {
                item.isParentDirectory -> {
                    iconImageView.setImageResource(R.drawable.ic_arrow_back)
                    iconImageView.imageTintList = defaultIconTint()
                    sizeTextView.text = item.secondaryText.ifBlank { "Quay lại" }
                    moreButton?.visibility = View.GONE
                    if (item.metaText.isBlank()) {
                        durationTextView.visibility = View.GONE
                    } else {
                        durationTextView.text = item.metaText
                        durationTextView.visibility = View.VISIBLE
                    }
                }
                item.isDirectory -> {
                    iconImageView.setImageResource(R.drawable.ic_folder)
                    iconImageView.imageTintList = defaultIconTint()
                    sizeTextView.text = item.secondaryText.ifBlank { "Thư mục" }
                    moreButton?.visibility = View.GONE
                    if (item.metaText.isBlank()) {
                        durationTextView.visibility = View.GONE
                    } else {
                        durationTextView.text = item.metaText
                        durationTextView.visibility = View.VISIBLE
                    }
                }
                else -> {
                    if (isGridMode) {
                        bindVideoThumbnail(item)
                    } else {
                        iconImageView.setImageResource(R.drawable.ic_video)
                        iconImageView.imageTintList = defaultIconTint()
                    }
                    sizeTextView.text = item.secondaryText.ifBlank { item.file?.length()?.let(::formatFileSize).orEmpty() }
                    durationTextView.text = item.metaText.ifBlank { "Video" }
                    durationTextView.visibility = View.VISIBLE
                    moreButton?.visibility = if (onVideoActionClick != null && item.kind == FileItemKind.VideoFile) {
                        View.VISIBLE
                    } else {
                        View.GONE
                    }
                    moreButton?.setOnClickListener {
                        onVideoActionClick?.invoke(item)
                    }
                }
            }
            
            itemView.setOnClickListener {
                onItemClick(item)
            }
            itemView.setOnLongClickListener {
                if (item.kind == FileItemKind.VideoFile && onVideoActionClick != null) {
                    onVideoActionClick.invoke(item)
                    true
                } else {
                    false
                }
            }
        }

        private fun bindVideoThumbnail(item: FileItem) {
            iconImageView.imageTintList = null
            iconImageView.scaleType = ImageView.ScaleType.CENTER_CROP
            iconImageView.layoutParams = iconImageView.layoutParams.apply {
                width = ViewGroup.LayoutParams.MATCH_PARENT
                height = ViewGroup.LayoutParams.MATCH_PARENT
            }

            val thumbnailSource = item.uri ?: item.file
            Glide.with(itemView)
                .load(thumbnailSource)
                .diskCacheStrategy(DiskCacheStrategy.ALL)
                .centerCrop()
                .placeholder(R.color.surface_container)
                .error(R.drawable.ic_video_placeholder)
                .into(iconImageView)
        }

        private fun applyIconMode() {
            thumbnailContainer.background = ContextCompat.getDrawable(itemView.context, R.drawable.icon_background)
            iconImageView.scaleType = ImageView.ScaleType.FIT_CENTER
            iconImageView.layoutParams = iconImageView.layoutParams.apply {
                width = dpToPx(32)
                height = dpToPx(32)
            }
        }

        private fun defaultIconTint(): ColorStateList {
            return ColorStateList.valueOf(
                ContextCompat.getColor(itemView.context, R.color.white)
            )
        }

        private fun formatFileSize(bytes: Long): String {
            val kb = bytes / 1024.0
            val mb = kb / 1024.0
            val gb = mb / 1024.0
            
            return when {
                gb >= 1 -> String.format("%.1f GB", gb)
                mb >= 1 -> String.format("%.1f MB", mb)
                kb >= 1 -> String.format("%.1f KB", kb)
                else -> "$bytes B"
            }
        }

        private fun dpToPx(dp: Int): Int {
            return (dp * itemView.resources.displayMetrics.density).toInt()
        }
    }
}
