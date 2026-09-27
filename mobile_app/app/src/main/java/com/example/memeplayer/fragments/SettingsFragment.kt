package com.example.memeplayer.fragments

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Switch
import android.widget.Toast
import androidx.appcompat.app.AppCompatDelegate
import androidx.fragment.app.Fragment
import com.bumptech.glide.Glide
import com.example.memeplayer.PlaybackHistoryService
import com.example.memeplayer.R
import com.example.memeplayer.browser.DocumentDirectoryTreeScanner
import com.example.memeplayer.browser.LocalDirectoryTreeScanner
import com.example.memeplayer.core_lib.playback.PlaybackModePreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SettingsFragment : Fragment() {

    private lateinit var darkModeSwitch: Switch
    private lateinit var autoSubtitleSwitch: Switch
    private lateinit var videoEnhancerSwitch: Switch
    private lateinit var audioEnhancerSwitch: Switch
    private lateinit var audioOnlySwitch: Switch
    private lateinit var clearCacheRow: View
    private lateinit var userGuideRow: View
    private lateinit var playbackModePreferences: PlaybackModePreferences

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.fragment_settings, container, false)
        
        darkModeSwitch = view.findViewById(R.id.switch_dark_mode)
        autoSubtitleSwitch = view.findViewById(R.id.switch_auto_subtitle)
        videoEnhancerSwitch = view.findViewById(R.id.switch_video_enhancer)
        audioEnhancerSwitch = view.findViewById(R.id.switch_audio_enhancer)
        audioOnlySwitch = view.findViewById(R.id.switch_audio_only)
        clearCacheRow = view.findViewById(R.id.row_clear_cache)
        userGuideRow = view.findViewById(R.id.row_user_guide)
        playbackModePreferences = PlaybackModePreferences(requireContext())
        
        clearCacheRow.setOnClickListener {
            val ctx = requireContext().applicationContext
            try {
                // 1. Xóa toàn bộ lịch sử phát và vị trí thời gian của video
                PlaybackHistoryService(ctx).clearHistory()

                // 2. Xóa cache cây thư mục scanner
                LocalDirectoryTreeScanner.invalidateAll()
                DocumentDirectoryTreeScanner.invalidateAll()

                // 3. Xóa cache ảnh Glide (Memory trên UI thread, Disk trên IO thread)
                Glide.get(ctx).clearMemory()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        Glide.get(ctx).clearDiskCache()
                    } catch (_: Exception) {
                    }
                }

                Toast.makeText(context, "Đã xóa toàn bộ cache và lịch sử xem video", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(context, "Lỗi khi xóa cache: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }

        userGuideRow.setOnClickListener {
            androidx.appcompat.app.AlertDialog.Builder(requireContext())
                .setTitle(R.string.user_guide_title)
                .setMessage(R.string.user_guide_text)
                .setPositiveButton(android.R.string.ok, null)
                .show()
        }

        val prefs = requireContext().getSharedPreferences("settings", Context.MODE_PRIVATE)
        darkModeSwitch.isChecked = prefs.getBoolean("darkMode", false)
        autoSubtitleSwitch.isChecked = prefs.getBoolean("autoSubtitle", true)
        videoEnhancerSwitch.isChecked = prefs.getBoolean("videoEnhancer", true)
        audioEnhancerSwitch.isChecked = prefs.getBoolean("audioEnhancer", true)
        audioOnlySwitch.isChecked = playbackModePreferences.isAudioOnlyEnabled()
        
        // Thiết lập sự kiện thay đổi cho các switch
        setupSwitchListeners()
        
        return view
    }
    
    private fun setupSwitchListeners() {
        darkModeSwitch.setOnCheckedChangeListener { _, isChecked ->
            val prefs = requireContext().getSharedPreferences("settings", Context.MODE_PRIVATE)
            prefs.edit().putBoolean("darkMode", isChecked).apply()
            AppCompatDelegate.setDefaultNightMode(
                if (isChecked) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
            )
            val message = if (isChecked) "Đã bật chế độ tối" else "Đã tắt chế độ tối"
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
        
        autoSubtitleSwitch.setOnCheckedChangeListener { _, isChecked ->
            val prefs = requireContext().getSharedPreferences("settings", Context.MODE_PRIVATE)
            prefs.edit().putBoolean("autoSubtitle", isChecked).apply()
            val message = if (isChecked) "Đã bật tự động hiển thị phụ đề" else "Đã tắt tự động hiển thị phụ đề"
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
        
        videoEnhancerSwitch.setOnCheckedChangeListener { _, isChecked ->
            val prefs = requireContext().getSharedPreferences("settings", Context.MODE_PRIVATE)
            prefs.edit().putBoolean("videoEnhancer", isChecked).apply()
            val message = if (isChecked) "Đã bật cử chỉ chỉnh sáng video" else "Đã tắt cử chỉ chỉnh sáng video"
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
        
        audioEnhancerSwitch.setOnCheckedChangeListener { _, isChecked ->
            val prefs = requireContext().getSharedPreferences("settings", Context.MODE_PRIVATE)
            prefs.edit().putBoolean("audioEnhancer", isChecked).apply()
            val message = if (isChecked) "Đã bật cử chỉ chỉnh âm lượng" else "Đã tắt cử chỉ chỉnh âm lượng"
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }

        audioOnlySwitch.setOnCheckedChangeListener { _, isChecked ->
            playbackModePreferences.setAudioOnlyEnabled(isChecked)
            val message = if (isChecked) {
                "Audio-only sẽ ẩn hình và giữ phần âm thanh khi mở player"
            } else {
                "Audio-only đã tắt, player sẽ hiển thị hình bình thường"
            }
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }
}
