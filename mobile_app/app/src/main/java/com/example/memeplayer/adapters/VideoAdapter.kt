package com.example.memeplayer.adapters

import android.content.Intent
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.ImageButton
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import com.example.memeplayer.R
import com.example.memeplayer.VideoPlayerActivity
import com.example.memeplayer.core_lib.playlist.PlayerPlaylistEntry
import com.example.memeplayer.core_lib.playlist.PlayerPlaylistResolver
import com.example.memeplayer.models.Video
import java.util.concurrent.TimeUnit

class VideoAdapter(
    private var videoList: List<Video>,
    private val onVideoMoreClick: ((Video) -> Unit)? = null
) :
    RecyclerView.Adapter<VideoAdapter.VideoViewHolder>() {

    fun updateData(newList: List<Video>) {
        val diffCallback = object : androidx.recyclerview.widget.DiffUtil.Callback() {
            override fun getOldListSize() = videoList.size
            override fun getNewListSize() = newList.size
            override fun areItemsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean {
                return videoList[oldItemPosition].uri == newList[newItemPosition].uri
            }
            override fun areContentsTheSame(oldItemPosition: Int, newItemPosition: Int): Boolean {
                return videoList[oldItemPosition] == newList[newItemPosition]
            }
        }
        val diffResult = androidx.recyclerview.widget.DiffUtil.calculateDiff(diffCallback)
        videoList = newList
        diffResult.dispatchUpdatesTo(this)
    }

    class VideoViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        val titleTextView: TextView = itemView.findViewById(R.id.text_video_title)
        val durationTextView: TextView = itemView.findViewById(R.id.text_video_duration)
        val thumbnailImageView: ImageView = itemView.findViewById(R.id.image_video_thumbnail)
        val sizeTextView: TextView? = itemView.findViewById(R.id.text_video_size)
        val moreButton: ImageButton? = itemView.findViewById(R.id.btn_more)
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VideoViewHolder {
        val view = LayoutInflater.from(parent.context)
            .inflate(R.layout.item_video, parent, false)
        return VideoViewHolder(view)
    }

    override fun onBindViewHolder(holder: VideoViewHolder, position: Int) {
        val video = videoList[position]
        holder.titleTextView.text = video.name // Model dùng name thay vì title
        holder.durationTextView.text = formatDuration(video.duration)
        
        holder.sizeTextView?.text = formatSize(video.size)
        
        // Load thumbnail bằng Glide từ Uri (MediaStore Uri)
        Glide.with(holder.itemView.context)
            .load(video.uri)
            .diskCacheStrategy(DiskCacheStrategy.ALL)
            .centerCrop()
            .placeholder(R.color.surface_container)
            .error(R.color.surface_container)
            .into(holder.thumbnailImageView)
        
        // Sự kiện click để phát video
        holder.itemView.setOnClickListener {
            val context = holder.itemView.context
            val intent = Intent(context, VideoPlayerActivity::class.java)
            intent.data = video.uri
            val playlistEntries = videoList.map { listVideo ->
                PlayerPlaylistEntry(
                    uriString = listVideo.uri.toString(),
                    title = listVideo.name.substringBeforeLast('.'),
                    subtitle = formatDuration(listVideo.duration)
                )
            }
            PlayerPlaylistResolver.attachPlaylist(
                intent = intent,
                playlistTitle = "Library Queue",
                entries = playlistEntries
            )
            context.startActivity(intent)
        }

        if (onVideoMoreClick == null) {
            holder.moreButton?.visibility = View.GONE
            holder.moreButton?.setOnClickListener(null)
        } else {
            holder.moreButton?.visibility = View.VISIBLE
            holder.moreButton?.setOnClickListener {
                onVideoMoreClick.invoke(video)
            }
        }
    }
    
    private fun formatDuration(durationMs: Long): String {
        val hours = TimeUnit.MILLISECONDS.toHours(durationMs)
        val minutes = TimeUnit.MILLISECONDS.toMinutes(durationMs) % 60
        val seconds = TimeUnit.MILLISECONDS.toSeconds(durationMs) % 60
        return if (hours > 0) {
            String.format("%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format("%02d:%02d", minutes, seconds)
        }
    }
    
    private fun formatSize(sizeBytes: Long): String {
        if (sizeBytes <= 0) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        val digitGroups = (Math.log10(sizeBytes.toDouble()) / Math.log10(1024.0)).toInt()
        return String.format("%.1f %s", sizeBytes / Math.pow(1024.0, digitGroups.toDouble()), units[digitGroups])
    }

    override fun getItemCount(): Int = videoList.size
}
