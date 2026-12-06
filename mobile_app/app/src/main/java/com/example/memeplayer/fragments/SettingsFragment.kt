package com.example.memeplayer.fragments

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Switch
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.bumptech.glide.Glide
import com.example.memeplayer.PlaybackHistoryService
import com.example.memeplayer.R
import com.example.memeplayer.browser.DocumentDirectoryTreeScanner
import com.example.memeplayer.browser.LocalDirectoryTreeScanner
import com.example.memeplayer.core_lib.playback.PlaybackModePreferences
import com.example.memeplayer.core_lib.update.AppUpdateDialogHelper
import com.example.memeplayer.core_lib.update.AppUpdateManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class SettingsFragment : Fragment() {

    private lateinit var autoSubtitleSwitch: Switch
    private lateinit var videoEnhancerSwitch: Switch
    private lateinit var audioEnhancerSwitch: Switch
    private lateinit var audioOnlySwitch: Switch
    private lateinit var preservePitchSwitch: Switch
    private lateinit var rememberSpeedSwitch: Switch
    private lateinit var randomStartPositionSwitch: Switch
    private lateinit var clearCacheRow: View
    private lateinit var userGuideRow: View
    private lateinit var checkUpdatesRow: View
    private lateinit var appVersionText: TextView
    private lateinit var playbackModePreferences: PlaybackModePreferences
    private lateinit var appUpdateDialogHelper: AppUpdateDialogHelper

    private val installApkPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (::appUpdateDialogHelper.isInitialized) {
            appUpdateDialogHelper.onInstallPermissionResult()
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.fragment_settings, container, false)

        autoSubtitleSwitch = view.findViewById(R.id.switch_auto_subtitle)
        videoEnhancerSwitch = view.findViewById(R.id.switch_video_enhancer)
        audioEnhancerSwitch = view.findViewById(R.id.switch_audio_enhancer)
        audioOnlySwitch = view.findViewById(R.id.switch_audio_only)
        preservePitchSwitch = view.findViewById(R.id.switch_preserve_pitch)
        rememberSpeedSwitch = view.findViewById(R.id.switch_remember_speed)
        randomStartPositionSwitch = view.findViewById(R.id.switch_random_start_position)
        clearCacheRow = view.findViewById(R.id.row_clear_cache)
        userGuideRow = view.findViewById(R.id.row_user_guide)
        checkUpdatesRow = view.findViewById(R.id.row_check_updates)
        appVersionText = view.findViewById(R.id.text_app_version)
        playbackModePreferences = PlaybackModePreferences(requireContext())
        appUpdateDialogHelper = AppUpdateDialogHelper(
            context = requireContext(),
            scope = viewLifecycleOwner.lifecycleScope,
            installPermissionLauncher = installApkPermissionLauncher,
            isUiAlive = { isAdded && activity != null && !requireActivity().isFinishing },
            lifecycle = viewLifecycleOwner.lifecycle
        )

        val currentVersion = AppUpdateManager(requireContext()).getCurrentVersionName()
        appVersionText.text = getString(R.string.settings_version_format, currentVersion)

        clearCacheRow.setOnClickListener {
            val ctx = requireContext().applicationContext
            try {
                PlaybackHistoryService(ctx).clearHistory()
                com.example.memeplayer.core_lib.streaming.StreamHistoryService(ctx).clear()
                LocalDirectoryTreeScanner.invalidateAll()
                DocumentDirectoryTreeScanner.invalidateAll()
                Glide.get(ctx).clearMemory()
                CoroutineScope(Dispatchers.IO).launch {
                    try {
                        java.io.File(ctx.cacheDir, "updates").listFiles()?.forEach { runCatching { it.delete() } }
                        Glide.get(ctx).clearDiskCache()
                    } catch (_: Exception) {
                    }
                }
                Toast.makeText(context, "Đã xóa cache, lịch sử xem và lịch sử stream", Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(context, "Lỗi khi xóa cache: ${e.message}", Toast.LENGTH_SHORT).show()
            }
        }

        userGuideRow.setOnClickListener {
            com.google.android.material.dialog.MaterialAlertDialogBuilder(
                requireContext(),
                R.style.ThemeOverlay_MemePlayer_DarkAlertDialog
            )
                .setTitle(R.string.user_guide_title)
                .setMessage(R.string.user_guide_text)
                .setPositiveButton(android.R.string.ok, null)
                .show()
        }

        checkUpdatesRow.setOnClickListener {
            appUpdateDialogHelper.checkInBackground(force = true, showNoUpdateFeedback = true)
        }

        val prefs = requireContext().getSharedPreferences("settings", Context.MODE_PRIVATE)
        autoSubtitleSwitch.isChecked = prefs.getBoolean("autoSubtitle", true)
        videoEnhancerSwitch.isChecked = prefs.getBoolean("videoEnhancer", true)
        audioEnhancerSwitch.isChecked = prefs.getBoolean("audioEnhancer", true)
        audioOnlySwitch.isChecked = playbackModePreferences.isAudioOnlyEnabled()
        preservePitchSwitch.isChecked = playbackModePreferences.isPreservePitchEnabled()
        rememberSpeedSwitch.isChecked = playbackModePreferences.isRememberSpeedEnabled()
        randomStartPositionSwitch.isChecked = playbackModePreferences.isRandomStartPositionEnabled()

        setupSwitchListeners()

        return view
    }

    private fun setupSwitchListeners() {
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

        preservePitchSwitch.setOnCheckedChangeListener { _, isChecked ->
            playbackModePreferences.setPreservePitchEnabled(isChecked)
            val message = if (isChecked) {
                "Preserve voice pitch: giữ nguyên tông giọng"
            } else {
                "Cao độ thay đổi theo tốc độ phát"
            }
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }

        rememberSpeedSwitch.setOnCheckedChangeListener { _, isChecked ->
            playbackModePreferences.setRememberSpeedEnabled(isChecked)
            val message = if (isChecked) "Sẽ ghi nhớ tốc độ khi chuyển video" else "Mỗi video mới bắt đầu ở 1x"
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }

        randomStartPositionSwitch.setOnCheckedChangeListener { _, isChecked ->
            playbackModePreferences.setRandomStartPositionEnabled(isChecked)
            val message = if (isChecked) "Random sẽ bắt đầu ở vị trí ngẫu nhiên" else "Random bắt đầu từ đầu video"
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }
}
