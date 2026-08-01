package com.example.memeplayer

import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.widget.*
import androidx.appcompat.app.AppCompatActivity
import android.widget.AdapterView
import android.widget.EditText
import androidx.appcompat.app.AlertDialog
import android.view.inputmethod.InputMethodManager
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.ui.PlayerView
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.datasource.HttpDataSource
import com.google.android.material.bottomsheet.BottomSheetDialog
import com.google.android.material.switchmaterial.SwitchMaterial
import android.os.Handler
import android.os.Looper
import android.content.ContentUris
import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.activity.result.contract.ActivityResultContracts
import android.database.Cursor
import android.provider.MediaStore
import java.io.BufferedReader
import java.io.InputStreamReader
import java.util.Locale
import android.view.View
import android.view.ViewGroup
import android.content.pm.ActivityInfo
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.ScaleGestureDetector
import android.media.AudioManager
import android.provider.Settings
import android.app.PictureInPictureParams
import android.app.RemoteAction
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.graphics.drawable.Icon
import android.util.Rational
import android.view.WindowManager
import androidx.media3.common.Player
import androidx.core.content.ContextCompat
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.google.android.material.floatingactionbutton.FloatingActionButton
import com.example.memeplayer.DefaultSubtitlePreferencesService.DefaultSubtitleSettings
import androidx.appcompat.widget.PopupMenu
import com.example.memeplayer.core_lib.preview.PreviewBitmapResult
import com.example.memeplayer.core_lib.preview.TimelinePreviewController
import com.example.memeplayer.adapters.PlayerQueueAdapter
import com.example.memeplayer.core_lib.playlist.PlayerPlaylistEntry
import com.example.memeplayer.core_lib.playlist.PlayerPlaylistResolver
import com.example.memeplayer.core_lib.playlist.PlayerPlaylistSession
import com.example.memeplayer.core_lib.playback.PlaybackModePreferences
import com.example.memeplayer.playback.BackgroundPlaybackSnapshot
import com.example.memeplayer.playback.PlaybackService
import com.example.memeplayer.player.PlaybackSpeedBottomSheetController
import com.example.memeplayer.core_lib.streaming.StreamCacheFactory
import com.example.memeplayer.core_lib.streaming.StreamHistoryService
import com.example.memeplayer.core_lib.streaming.StreamUrlValidator
import com.example.memeplayer.core_lib.subtitle.StrokeSubtitleTextView
import com.example.memeplayer.core_lib.subtitle.SubtitleTranslationController
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.util.Log

class VideoPlayerActivity : AppCompatActivity() {
    private var playbackStartTimeMs: Long = 0L
    private var player: ExoPlayer? = null
    private lateinit var playerView: PlayerView
    private val uiHandler = Handler(Looper.getMainLooper())
    private var subtitleMap: List<Triple<Long, Long, String>> = emptyList()
    private lateinit var historyService: PlaybackHistoryService
    private lateinit var streamHistoryService: StreamHistoryService
    private lateinit var subtitlePrefsService: SubtitlePreferencesService
    private lateinit var defaultSubtitlePrefsService: DefaultSubtitlePreferencesService
    private lateinit var playbackModePreferences: PlaybackModePreferences
    private var currentVideoUri: Uri? = null
    private var currentVideoName: String = ""
    private var currentSubtitleIndex: Int = -1
    private var speed: Float = 1.0f
    private var subtitlesEnabled: Boolean = true
    private var autoSubtitleEnabled: Boolean = true
    private var videoEnhancerEnabled: Boolean = true
    private var audioEnhancerEnabled: Boolean = true
    
    // Subtitle styling properties
    private var subtitleTextSize: Float = 18f
    private var subtitleTextColor: Int = android.graphics.Color.WHITE
    private var subtitleBackgroundColor: Int = android.graphics.Color.BLACK
    private var subtitleBackgroundOpacity: Float = 0.7f
    private var subtitleFontFamily: String = "default"
    private var subtitleStrokeColor: Int = android.graphics.Color.BLACK
    private var subtitleStrokeWidth: Float = 0f
    private var subtitleDelayMs: Long = 0L
    private var subtitleTranslationEnabled: Boolean = false
    private var subtitleTranslationLanguageTag: String = SubtitleTranslationController.DEFAULT_TARGET_LANGUAGE
    private var subtitleTranslationStatusMessage: String =
        "Translation shows the original subtitle until the first model is ready."
    
    // Video zoom properties
    private var videoScaleFactor: Float = 1.0f
    private val minZoom = 0.1f
    private val maxZoom = 5.0f
    private lateinit var scaleGestureDetector: ScaleGestureDetector
    
    // Auto-hide controls properties
    private var autoHideRunnable: Runnable? = null
    private val AUTO_HIDE_DELAY = 7000L // 5 seconds
    private var timelinePreviewController: TimelinePreviewController? = null
    private var isTimelineScrubbing: Boolean = false
    private var pendingSeekPositionMs: Long? = null
    private var currentPlaylistSession: PlayerPlaylistSession? = null
    private var playlistAutoplayEnabled: Boolean = true
    private lateinit var playerQueueAdapter: PlayerQueueAdapter
    private lateinit var playbackSpeedController: PlaybackSpeedBottomSheetController
    private lateinit var subtitleTranslationController: SubtitleTranslationController
    private lateinit var screenLockOverlay: View
    private lateinit var screenLockButton: ImageButton
    private lateinit var screenLockHint: TextView
    private var shouldResumePlaybackOnSwitch: Boolean = true
    private var isScreenLocked: Boolean = false
    private var lastScreenLockTapAt: Long = 0L
    private var audioOnlyModeEnabled: Boolean = false
    private var pendingRestorePositionMs: Long? = null
    
    // PiP mode constants
    companion object {
        private const val ACTION_REWIND = "com.example.memeplayer.REWIND"
        private const val ACTION_PLAY_PAUSE = "com.example.memeplayer.PLAY_PAUSE"
        private const val ACTION_FORWARD = "com.example.memeplayer.FORWARD"
        private const val PLAYLIST_PREFS_NAME = "player_playlist"
        private const val PLAYLIST_AUTOPLAY_KEY = "playlist_autoplay"
    }
    
    // PiP broadcast receiver
    private val pipReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_REWIND -> seekBy(-10_000)
                ACTION_PLAY_PAUSE -> {
                    player?.let { p ->
                        if (p.isPlaying) p.pause() else p.play()
                    }
                }
                ACTION_FORWARD -> seekBy(10_000)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_video_player)
        supportActionBar?.hide()
        window.setFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN, WindowManager.LayoutParams.FLAG_FULLSCREEN)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val action = intent?.action
        val type = intent?.type
        var data: Uri? = intent?.data

        if (Intent.ACTION_SEND == action && type != null) {
            if (type.startsWith("text/")) {
                val sharedText = intent?.getStringExtra(Intent.EXTRA_TEXT)
                if (!sharedText.isNullOrBlank()) {
                    val candidate = Regex("https?://\\S+").find(sharedText)?.value ?: sharedText.trim()
                    val uri = try {
                        Uri.parse(candidate)
                    } catch (e: Exception) {
                        null
                    }
                    if (uri != null) {
                        val validation = StreamUrlValidator.validate(candidate)
                        AlertDialog.Builder(this)
                            .setTitle("Liên kết được chia sẻ")
                            .setMessage(candidate)
                            .setPositiveButton("Phát trong Meme Player") { _, _ ->
                                if (!validation.isValid) {
                                    Toast.makeText(this, validation.errorMessage ?: getString(R.string.stream_error_open_failed), Toast.LENGTH_SHORT).show()
                                    finish()
                                    return@setPositiveButton
                                }
                                val playIntent = Intent(this@VideoPlayerActivity, VideoPlayerActivity::class.java)
                                playIntent.action = Intent.ACTION_VIEW
                                playIntent.data = uri
                                startActivity(playIntent)
                                finish()
                            }
                            .setNeutralButton("Lưu vào Meme Player") { _, _ ->
                                saveSharedLink(candidate)
                                Toast.makeText(this, "Đã lưu link vào Meme Player", Toast.LENGTH_SHORT).show()
                                finish()
                            }
                            .setNegativeButton("Mở bằng trình duyệt") { _, _ ->
                                val viewIntent = Intent(Intent.ACTION_VIEW, uri)
                                if (viewIntent.resolveActivity(packageManager) != null) {
                                    startActivity(viewIntent)
                                } else {
                                    Toast.makeText(this, "Không thể mở liên kết chia sẻ", Toast.LENGTH_SHORT).show()
                                }
                                finish()
                            }
                            .setOnCancelListener { finish() }
                            .show()
                    } else {
                        Toast.makeText(this, "Liên kết chia sẻ không hợp lệ", Toast.LENGTH_SHORT).show()
                        finish()
                    }
                } else {
                    Toast.makeText(this, "Không có nội dung để chia sẻ", Toast.LENGTH_SHORT).show()
                    finish()
                }
                return
            } else if (type.startsWith("video/") || type.startsWith("audio/") || type == "image/gif") {
                val streamUri = intent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                if (streamUri != null) {
                    data = streamUri
                } else {
                    val clip = intent.clipData
                    if (clip != null && clip.itemCount > 0) {
                        data = clip.getItemAt(0).uri
                    }
                }
            }
        }

        if (data == null) {
            val homeIntent = Intent(this, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(homeIntent)
            finish()
            return
        }

        val mimeType = type ?: contentResolver.getType(data)
        val isGif = mimeType == "image/gif" || data.toString().lowercase(Locale.ROOT).endsWith(".gif")
        if (isGif) {
            showGif(data)
            return
        }

        val prefs = getSharedPreferences("settings", Context.MODE_PRIVATE)
        autoSubtitleEnabled = prefs.getBoolean("autoSubtitle", true)
        videoEnhancerEnabled = prefs.getBoolean("videoEnhancer", true)
        audioEnhancerEnabled = prefs.getBoolean("audioEnhancer", true)

        // Initialize services
        historyService = PlaybackHistoryService(this)
        streamHistoryService = StreamHistoryService(this)
        subtitlePrefsService = SubtitlePreferencesService(this)
        defaultSubtitlePrefsService = DefaultSubtitlePreferencesService(this)
        playbackModePreferences = PlaybackModePreferences(this)
        audioOnlyModeEnabled = playbackModePreferences.isAudioOnlyEnabled()
        subtitleTranslationController = SubtitleTranslationController(this) { status ->
            subtitleTranslationStatusMessage = status
            if (status == "Translation ready" && subtitleTranslationEnabled) {
                currentSubtitleIndex = -1
            }
        }
        playlistAutoplayEnabled = loadPlaylistAutoplayPreference()
        currentVideoUri = data
        currentVideoName = data.lastPathSegment?.substringAfterLast('/') ?: "Video"
        if (StreamUrlValidator.isNetworkUri(data)) {
            val validation = StreamUrlValidator.validate(data.toString())
            if (!validation.isValid) {
                Toast.makeText(this, validation.errorMessage ?: getString(R.string.stream_error_open_failed), Toast.LENGTH_SHORT).show()
                finish()
                return
            }
            currentVideoName = data.lastPathSegment?.substringAfterLast('/') ?: getString(R.string.stream_label_default)
            streamHistoryService.save(data.toString(), currentVideoName)
        }
        // Load saved subtitle settings for this video
        loadSavedSubtitleSettings()
        
        // Display video title - will sync with controls visibility
        val videoTitle = findViewById<TextView>(R.id.video_title)
        val displayName = currentVideoName.substringBeforeLast('.').replace('_', ' ')
        videoTitle.text = displayName
        
        // Long press on video title to rename
        videoTitle.setOnLongClickListener {
            showRenameDialog()
            true
        }

        playbackStartTimeMs = System.currentTimeMillis()
        initializePlayer(data)

        lifecycleScope.launch(Dispatchers.IO) {
            val session = PlayerPlaylistResolver(this@VideoPlayerActivity).resolve(intent, data, playlistAutoplayEnabled)
            withContext(Dispatchers.Main) {
                currentPlaylistSession = session
                if (::playerQueueAdapter.isInitialized) {
                    playerQueueAdapter.updateData(session?.items.orEmpty(), currentVideoUri?.toString())
                    bindPlaylistPanel()
                }
            }
        }

        // New UI: back button
        findViewById<ImageButton>(R.id.btn_back).setOnClickListener { finish() }

        // New UI: video meta (resolution)
        val videoMeta = findViewById<TextView>(R.id.video_meta)
        videoMeta.text = ""

        // Controls - btn_play_pause is now a FloatingActionButton
        val controlsContainer = findViewById<View>(R.id.controls_container)
        val timeline = findViewById<SeekBar>(R.id.seek_timeline)
        val txtCurrent = findViewById<TextView>(R.id.txt_current)
        val txtDuration = findViewById<TextView>(R.id.txt_duration)
        val volumeIndicator = findViewById<LinearLayout>(R.id.volume_indicator)
        val brightnessIndicator = findViewById<LinearLayout>(R.id.brightness_indicator)
        val volumeText = findViewById<TextView>(R.id.volume_text)
        val brightnessText = findViewById<TextView>(R.id.brightness_text)
        val previewContainer = findViewById<FrameLayout>(R.id.preview_container)
        val previewThumbnail = findViewById<ImageView>(R.id.preview_thumbnail)
        val previewTimestamp = findViewById<TextView>(R.id.preview_timestamp)
        val playlistPanel = findViewById<LinearLayout>(R.id.playlist_panel)
        val playlistTitleText = findViewById<TextView>(R.id.text_playlist_title)
        val playlistSummaryText = findViewById<TextView>(R.id.text_playlist_summary)
        val playlistAutoplaySwitch = findViewById<SwitchMaterial>(R.id.switch_playlist_autoplay)
        val playlistRecycler = findViewById<androidx.recyclerview.widget.RecyclerView>(R.id.recycler_playlist)
        val btnPlaylist = findViewById<ImageButton>(R.id.btn_playlist)
        val btnMore = findViewById<ImageButton>(R.id.btn_more)
        screenLockOverlay = findViewById(R.id.screen_lock_overlay)
        screenLockButton = findViewById(R.id.btn_screen_lock)
        screenLockHint = findViewById(R.id.text_screen_lock_hint)

        playerQueueAdapter = PlayerQueueAdapter(
            items = currentPlaylistSession?.items.orEmpty(),
            currentUriString = currentVideoUri?.toString(),
            onItemClick = { entry ->
                if (entry.uriString != currentVideoUri?.toString()) {
                    switchToVideo(Uri.parse(entry.uriString))
                }
                if (playlistPanel.visibility == View.VISIBLE) {
                    togglePlaylistPanel()
                }
            }
        )
        playlistRecycler.layoutManager = LinearLayoutManager(this)
        playlistRecycler.adapter = playerQueueAdapter
        playlistAutoplaySwitch.isChecked = playlistAutoplayEnabled
        playlistAutoplaySwitch.setOnCheckedChangeListener { _, isChecked ->
            playlistAutoplayEnabled = isChecked
            persistPlaylistAutoplayPreference(isChecked)
            currentPlaylistSession = currentPlaylistSession?.copy(autoplayEnabled = isChecked)
            bindPlaylistPanel(playlistTitleText, playlistSummaryText, btnPlaylist)
        }
        btnPlaylist.setOnClickListener {
            togglePlaylistPanel()
            resetAutoHideTimer()
        }
        bindPlaylistPanel(playlistTitleText, playlistSummaryText, btnPlaylist)

        screenLockOverlay.setOnTouchListener { _, _ -> isScreenLocked }
        screenLockButton.setOnClickListener {
            if (isScreenLocked) {
                val now = System.currentTimeMillis()
                if (now - lastScreenLockTapAt <= 350L) {
                    unlockScreen()
                } else {
                    lastScreenLockTapAt = now
                    pulseScreenLockButton()
                }
            } else {
                lockScreen()
            }
        }

        val subtitleText = findViewById<TextView>(R.id.subtitle_text)
        subtitleText.setOnLongClickListener {
            subtitlesEnabled = !subtitlesEnabled
            if (!subtitlesEnabled) subtitleText.text = ""
            Toast.makeText(this, if (subtitlesEnabled) "Bật phụ đề" else "Tắt phụ đề", Toast.LENGTH_SHORT).show()
            true
        }
        
        controlsContainer.post {
            updateSubtitlePosition(controlsContainer.visibility == View.VISIBLE)
        }
        
        // Register PiP broadcast receiver
        val filter = IntentFilter().apply {
            addAction(ACTION_REWIND)
            addAction(ACTION_PLAY_PAUSE)
            addAction(ACTION_FORWARD)
        }
        ContextCompat.registerReceiver(this, pipReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        
        // Initialize zoom gesture detector and custom listener
        val audioManager = getSystemService(AUDIO_SERVICE) as AudioManager
        val customGestureListener = PlayerGestureListener(
            activity = this,
            playerView = playerView,
            audioManager = audioManager,
            onSeek = { ms -> seekBy(ms) },
            onToggleControls = { toggleControlsVisibility() },
            onBrightnessChanged = { percentage ->
                val brightnessIndicator = findViewById<LinearLayout>(R.id.brightness_indicator)
                val brightnessText = findViewById<TextView>(R.id.brightness_text)
                brightnessText.text = "$percentage%"
                brightnessIndicator.visibility = View.VISIBLE
                uiHandler.removeCallbacksAndMessages("brightness")
                uiHandler.postDelayed({ brightnessIndicator.visibility = View.GONE }, 1000)
            },
            onVolumeChanged = { percentage ->
                val volumeIndicator = findViewById<LinearLayout>(R.id.volume_indicator)
                val volumeText = findViewById<TextView>(R.id.volume_text)
                volumeText.text = "$percentage%"
                volumeIndicator.visibility = View.VISIBLE
                uiHandler.removeCallbacksAndMessages("volume")
                uiHandler.postDelayed({ volumeIndicator.visibility = View.GONE }, 1000)
            }
        )
        
        scaleGestureDetector = ScaleGestureDetector(this, customGestureListener)
        val gestureDetector = GestureDetector(this, customGestureListener)

        var longPressActive = false
        var longPressDir = 0
        val longPressRunnable = object : Runnable {
            override fun run() {
                if (longPressActive) {
                    seekBy((longPressDir * 3_000).toLong())
                    uiHandler.postDelayed(this, 150)
                }
            }
        }

        playerView.setOnTouchListener { _, event ->
            if (isScreenLocked) {
                return@setOnTouchListener true
            }
            scaleGestureDetector.onTouchEvent(event)
            
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    customGestureListener.onTouchDown(event)
                    longPressActive = true
                    longPressDir = if (event.x < playerView.width / 2) -1 else 1
                    uiHandler.postDelayed(longPressRunnable, 600)
                }
                MotionEvent.ACTION_MOVE -> {
                    customGestureListener.onTouchMove(event)
                    longPressActive = false // Cancel long press if moving
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    longPressActive = false
                }
            }
            
            gestureDetector.onTouchEvent(event)
            true
        }

        // Play/Pause toggle
        val btnPlayPause = findViewById<com.google.android.material.floatingactionbutton.FloatingActionButton>(R.id.btn_play_pause)
        val btnPrevious = findViewById<ImageButton>(R.id.btn_previous)
        val btnNext = findViewById<ImageButton>(R.id.btn_next)
        btnPlayPause.setOnClickListener {
            player?.let { p ->
                if (p.isPlaying) {
                    p.pause()
                    btnPlayPause.setImageDrawable(androidx.core.content.ContextCompat.getDrawable(this, android.R.drawable.ic_media_play))
                } else {
                    p.play()
                    btnPlayPause.setImageDrawable(androidx.core.content.ContextCompat.getDrawable(this, android.R.drawable.ic_media_pause))
                }
            }
            resetAutoHideTimer()
        }
        btnPrevious.setOnClickListener {
            playPreviousVideo()
            resetAutoHideTimer()
        }
        btnNext.setOnClickListener {
            playNextVideo()
            resetAutoHideTimer()
        }

        // Primary quick seek controls
        findViewById<View>(R.id.btn_back_10s).setOnClickListener { seekBy(-10_000); resetAutoHideTimer() }
        findViewById<View>(R.id.btn_back_1m).setOnClickListener { seekBy(-60_000); resetAutoHideTimer() }
        findViewById<View>(R.id.btn_back_10m).setOnClickListener { seekBy(-600_000); resetAutoHideTimer() }
        findViewById<View>(R.id.btn_forward_10s).setOnClickListener { seekBy(10_000); resetAutoHideTimer() }
        findViewById<View>(R.id.btn_forward_1m).setOnClickListener { seekBy(60_000); resetAutoHideTimer() }
        findViewById<View>(R.id.btn_forward_10m).setOnClickListener { seekBy(600_000); resetAutoHideTimer() }

        playbackSpeedController = PlaybackSpeedBottomSheetController(
            activity = this,
            triggerButton = findViewById(R.id.btn_speed_trigger),
            initialSpeed = speed,
            onApplySpeed = { newSpeed ->
                speed = newSpeed.coerceIn(0.5f, 16.0f)
                player?.let { p ->
                    p.playbackParameters = PlaybackParameters(speed, 1.0f)
                }
            },
            onUserInteraction = { resetAutoHideTimer() },
        )
        playbackSpeedController.bind()
        playbackSpeedController.updateSpeed(speed)

        fun handlePickedSubtitle(uri: Uri) {
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: SecurityException) {
            }
            subtitleMap = loadSrt(uri)
            currentSubtitleUri = uri
            saveCurrentSubtitleSettings()
            Toast.makeText(this, "Đã tải phụ đề", Toast.LENGTH_SHORT).show()
        }

        val pickSubtitle = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) handlePickedSubtitle(uri)
        }

        val pickSubtitleFallback = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) handlePickedSubtitle(uri)
        }

        btnMore.setOnClickListener { anchor ->
            val popup = PopupMenu(this, anchor)
            popup.menuInflater.inflate(R.menu.player_more_menu, popup.menu)
            popup.setOnMenuItemClickListener { item ->
                when (item.itemId) {
                    R.id.action_subtitle_pick -> {
                        try {
                            pickSubtitle.launch(arrayOf("application/x-subrip", "text/*", "*/*"))
                        } catch (_: ActivityNotFoundException) {
                            pickSubtitleFallback.launch("*/*")
                        }
                        resetAutoHideTimer()
                        true
                    }
                    R.id.action_subtitle_style -> {
                        showSubtitleEditor()
                        resetAutoHideTimer()
                        true
                    }
                    R.id.action_subtitle_defaults -> {
                        startActivity(Intent(this, DefaultSubtitleSettingsActivity::class.java))
                        resetAutoHideTimer()
                        true
                    }
                    R.id.action_rotate -> {
                        toggleOrientation()
                        resetAutoHideTimer()
                        true
                    }
                    R.id.action_previous_video -> {
                        playPreviousVideo()
                        resetAutoHideTimer()
                        true
                    }
                    R.id.action_next_video -> {
                        playNextVideo()
                        resetAutoHideTimer()
                        true
                    }
                    R.id.action_pip -> {
                        enterPipMode()
                        true
                    }
                    else -> false
                }
            }
            popup.show()
            resetAutoHideTimer()
        }

        // Render loop for subtitles
        fun tick() {
            val p = player ?: return
            val positionMs = p.currentPosition // ExoPlayer already handles speed internally
            val adjustedPositionMs = (positionMs - subtitleDelayMs).coerceAtLeast(0L)
            val idx = subtitleMap.indexOfFirst { adjustedPositionMs in it.first..it.second }
            if (idx != currentSubtitleIndex) {
                currentSubtitleIndex = idx
                val sourceText = if (idx >= 0 && subtitlesEnabled) subtitleMap[idx].third else ""
                if (sourceText.isEmpty()) {
                    subtitleText.text = ""
                    subtitleText.visibility = View.GONE
                } else if (subtitleTranslationEnabled) {
                    val cachedText = subtitleTranslationController.getCachedTranslation(
                        subtitleTranslationLanguageTag,
                        sourceText
                    )
                    subtitleText.text = cachedText ?: sourceText
                    subtitleText.visibility = View.VISIBLE
                    subtitleTranslationController.requestTranslation(
                        text = sourceText,
                        targetLanguageTag = subtitleTranslationLanguageTag
                    ) { translatedText ->
                        if (currentSubtitleIndex == idx && subtitlesEnabled && subtitleTranslationEnabled) {
                            runOnUiThread {
                                subtitleText.text = translatedText
                                subtitleText.visibility = if (translatedText.isEmpty()) View.GONE else View.VISIBLE
                            }
                        }
                    }
                    subtitleTranslationController.prefetch(
                        texts = listOfNotNull(subtitleMap.getOrNull(idx + 1)?.third),
                        targetLanguageTag = subtitleTranslationLanguageTag
                    )
                } else {
                    subtitleText.text = sourceText
                    subtitleText.visibility = View.VISIBLE
                }
            }
            uiHandler.postDelayed({ tick() }, 200)
        }
        tick()

        // Keyboard shortcut: P to PiP (for devices with keyboard)
        controlsContainer.isFocusableInTouchMode = true
        controlsContainer.requestFocus()
        controlsContainer.setOnKeyListener { _, keyCode, event ->
            if (event.action == android.view.KeyEvent.ACTION_DOWN && keyCode == android.view.KeyEvent.KEYCODE_P) {
                enterPipMode()
                true
            } else false
        }

        // Timeline update loop
        uiHandler.post(object: Runnable {
            override fun run() {
                player?.let { p ->
                    val dur = if (p.duration > 0) p.duration else 0
                    val pos = p.currentPosition
                    txtDuration.text = formatDurationLabel(dur)
                    timelinePreviewController?.updateDuration(dur)
                    if (!isTimelineScrubbing) {
                        txtCurrent.text = formatDurationLabel(pos)
                    }
                    if (dur > 0 && !isTimelineScrubbing) {
                        timeline.progress = ((pos.toDouble() / dur) * 1000).toInt()
                    }
                }
                uiHandler.postDelayed(this, 250)
            }
        })

        timeline.setOnSeekBarChangeListener(object: SeekBar.OnSeekBarChangeListener{
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    player?.let { p ->
                        val dur = if (p.duration > 0) p.duration else 0
                        val newPos = dur * progress / 1000
                        pendingSeekPositionMs = newPos
                        txtCurrent.text = formatDurationLabel(newPos)
                        previewTimestamp.text = formatDurationLabel(newPos)
                        timelinePreviewController?.requestPreview(newPos) { result ->
                            if (isTimelineScrubbing) {
                                renderPreviewResult(result)
                            }
                        }
                    }
                    updatePreviewContainerPosition(seekBar, progress)
                    previewContainer.visibility = View.VISIBLE
                }
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {
                isTimelineScrubbing = true
                pendingSeekPositionMs = player?.currentPosition ?: 0L
                previewContainer.visibility = View.VISIBLE
                previewTimestamp.text = formatDurationLabel(pendingSeekPositionMs ?: 0L)
                pendingSeekPositionMs?.let { initialPosition ->
                    timelinePreviewController?.requestPreview(initialPosition) { result ->
                        if (isTimelineScrubbing) {
                            renderPreviewResult(result)
                        }
                    }
                }
                showControlsWithoutTimer()
            }
            override fun onStopTrackingTouch(seekBar: SeekBar?) {
                val targetPosition = pendingSeekPositionMs
                isTimelineScrubbing = false
                if (targetPosition != null) {
                    player?.seekTo(targetPosition)
                    txtCurrent.text = formatDurationLabel(targetPosition)
                }
                pendingSeekPositionMs = null
                previewContainer.visibility = View.GONE
                resetAutoHideTimer()
            }
        })

        // Show controls initially khi video bắt đầu
        showControls()

        // Setup long press cho tiêu đề để đổi tên
        videoTitle.setOnLongClickListener {
            showRenameDialog()
            true
        }
    }

    private fun seekBy(ms: Long) {
        player?.let { p ->
            val pos = p.currentPosition
            p.seekTo((pos + ms).coerceAtLeast(0))
        }
    }
    
    private fun toggleControlsVisibility() {
        if (isScreenLocked) return
        val controlsContainer = findViewById<View>(R.id.controls_container)
        val isVisible = controlsContainer.visibility == View.VISIBLE && controlsContainer.alpha >= 0.99f

        if (isVisible) {
            hideControls()
        } else {
            showControls()
        }
    }
    
    private fun showControls() {
        if (isScreenLocked) return
        val controlsContainer = findViewById<View>(R.id.controls_container)
        val dimmer = findViewById<View>(R.id.video_dimmer)

        controlsContainer.visibility = View.VISIBLE
        dimmer.visibility = View.VISIBLE
        controlsContainer.animate().cancel()
        dimmer.animate().cancel()
        controlsContainer.alpha = 0f
        dimmer.alpha = 0f
        controlsContainer.animate().alpha(1f).setDuration(300).start()
        dimmer.animate().alpha(1f).setDuration(300).start()
        updateSubtitlePosition(true)
        scheduleAutoHide()
    }
    
    private fun showControlsWithoutTimer() {
        if (isScreenLocked) return
        val controlsContainer = findViewById<View>(R.id.controls_container)
        val dimmer = findViewById<View>(R.id.video_dimmer)

        controlsContainer.visibility = View.VISIBLE
        dimmer.visibility = View.VISIBLE
        controlsContainer.animate().cancel()
        dimmer.animate().cancel()
        controlsContainer.alpha = 0f
        dimmer.alpha = 0f
        controlsContainer.animate().alpha(1f).setDuration(300).start()
        dimmer.animate().alpha(1f).setDuration(300).start()
        updateSubtitlePosition(true)
        // Don't schedule auto-hide yet - wait for user interaction
    }
    
    private fun hideControls() {
        val controlsContainer = findViewById<View>(R.id.controls_container)
        val dimmer = findViewById<View>(R.id.video_dimmer)

        controlsContainer.animate().cancel()
        dimmer.animate().cancel()
        controlsContainer.animate()
            .alpha(0f)
            .setDuration(500)
            .withEndAction { controlsContainer.visibility = View.GONE }
            .start()
        dimmer.animate()
            .alpha(0f)
            .setDuration(500)
            .start()
        updateSubtitlePosition(false)
        cancelAutoHide()
    }

    private fun toggleOrientation() {
        val isPortrait = resources.configuration.orientation == android.content.res.Configuration.ORIENTATION_PORTRAIT
        requestedOrientation = if (isPortrait) {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE
        } else {
            ActivityInfo.SCREEN_ORIENTATION_SENSOR_PORTRAIT
        }
    }
    
    private fun scheduleAutoHide() {
        if (isScreenLocked) return
        cancelAutoHide()
        autoHideRunnable = Runnable {
            hideControls()
        }
        uiHandler.postDelayed(autoHideRunnable!!, AUTO_HIDE_DELAY)
    }
    
    private fun cancelAutoHide() {
        autoHideRunnable?.let {
            uiHandler.removeCallbacks(it)
            autoHideRunnable = null
        }
    }
    
    private fun resetAutoHideTimer() {
        if (isScreenLocked) return
        val controlsContainer = findViewById<View>(R.id.controls_container)
        if (controlsContainer.visibility == View.VISIBLE) {
            scheduleAutoHide()
        }
    }

    private fun lockScreen() {
        isScreenLocked = true
        lastScreenLockTapAt = 0L
        hideControls()
        findViewById<View>(R.id.brightness_indicator).visibility = View.GONE
        findViewById<View>(R.id.volume_indicator).visibility = View.GONE
        findViewById<View>(R.id.playlist_panel).visibility = View.GONE
        screenLockButton.setImageResource(R.drawable.ic_lock)
        screenLockButton.contentDescription = getString(R.string.player_screen_unlock)
        screenLockHint.alpha = 0f
        screenLockHint.visibility = View.VISIBLE
        screenLockHint.animate().alpha(1f).setDuration(220).start()
        screenLockOverlay.visibility = View.VISIBLE
        screenLockOverlay.alpha = 0f
        screenLockOverlay.animate().alpha(1f).setDuration(220).start()
        pulseScreenLockButton()
        Toast.makeText(this, R.string.player_screen_locked, Toast.LENGTH_SHORT).show()
    }

    private fun unlockScreen() {
        isScreenLocked = false
        lastScreenLockTapAt = 0L
        screenLockButton.setImageResource(R.drawable.ic_lock_open)
        screenLockButton.contentDescription = getString(R.string.player_screen_lock)
        screenLockHint.animate()
            .alpha(0f)
            .setDuration(180)
            .withEndAction { screenLockHint.visibility = View.GONE }
            .start()
        screenLockOverlay.animate()
            .alpha(0f)
            .setDuration(180)
            .withEndAction { screenLockOverlay.visibility = View.GONE }
            .start()
        pulseScreenLockButton()
        showControls()
    }

    private fun pulseScreenLockButton() {
        screenLockButton.animate().cancel()
        screenLockButton.scaleX = 0.92f
        screenLockButton.scaleY = 0.92f
        screenLockButton.animate()
            .scaleX(1f)
            .scaleY(1f)
            .setDuration(180)
            .start()
    }
    
    private fun saveSharedLink(url: String) {
        if (!::streamHistoryService.isInitialized) {
            streamHistoryService = StreamHistoryService(this)
        }
        streamHistoryService.save(url, url)
    }

    private fun mapStreamPlaybackError(error: PlaybackException): String {
        val cause = error.cause
        if (cause is HttpDataSource.InvalidResponseCodeException) {
            return when (cause.responseCode) {
                401, 403 -> getString(R.string.stream_error_access_denied)
                else -> "${getString(R.string.stream_error_generic)} (HTTP ${cause.responseCode})"
            }
        }

        if (cause is HttpDataSource.HttpDataSourceException) {
            return getString(R.string.stream_error_timeout)
        }

        return when (error.errorCode) {
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_MANIFEST_MALFORMED,
            PlaybackException.ERROR_CODE_PARSING_CONTAINER_UNSUPPORTED,
            PlaybackException.ERROR_CODE_DECODING_FORMAT_UNSUPPORTED -> getString(R.string.stream_error_format)
            else -> getString(R.string.stream_error_generic)
        }
    }
    
    private fun showRenameDialog() {
        val builder = AlertDialog.Builder(this)
        builder.setTitle("Đổi tên video")
        
        val input = EditText(this)
        input.setText(currentVideoName)
        input.selectAll()
        builder.setView(input)
        
        builder.setPositiveButton("OK") { _, _ ->
            val newName = input.text.toString().trim()
            if (newName.isNotEmpty() && newName != currentVideoName) {
                currentVideoName = newName
                findViewById<TextView>(R.id.video_title).text = newName
                resetAutoHideTimer()
            }
        }
        
        builder.setNegativeButton("Hủy") { dialog, _ ->
            dialog.cancel()
        }
        
        val dialog = builder.create()
        dialog.show()
        
        // Focus on input and show keyboard
        input.requestFocus()
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT)
    }

    private fun formatDurationLabel(ms: Long): String {
        val totalSec = (ms / 1000).toInt()
        val hours = totalSec / 3600
        val minutes = (totalSec % 3600) / 60
        val seconds = totalSec % 60
        return if (hours > 0) {
            String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    private fun bindTimelinePreviewController(videoUri: Uri) {
        val previewContainer = findViewById<FrameLayout>(R.id.preview_container)
        val previewThumbnail = findViewById<ImageView>(R.id.preview_thumbnail)
        val previewTimestamp = findViewById<TextView>(R.id.preview_timestamp)

        previewContainer.visibility = View.GONE
        previewThumbnail.setImageDrawable(null)
        previewTimestamp.text = formatDurationLabel(0L)

        timelinePreviewController?.release()
        timelinePreviewController = TimelinePreviewController(this).also { controller ->
            val explicitStoryboardUri = intent?.getParcelableExtra<Uri>("storyboard_uri")
                ?.takeIf { videoUri == intent?.data }
            controller.attachMedia(
                mediaUri = videoUri,
                initialDurationMs = player?.duration ?: 0L,
                explicitStoryboardUri = explicitStoryboardUri,
                onWaveformReady = null
            )
        }
    }

    private fun renderPreviewResult(result: PreviewBitmapResult) {
        val previewContainer = findViewById<FrameLayout>(R.id.preview_container)
        val previewThumbnail = findViewById<ImageView>(R.id.preview_thumbnail)
        val previewTimestamp = findViewById<TextView>(R.id.preview_timestamp)

        previewThumbnail.setImageBitmap(result.bitmap)
        previewTimestamp.text = formatDurationLabel(result.requestedPositionMs)
        previewContainer.visibility = View.VISIBLE
    }

    private fun updatePreviewContainerPosition(seekBar: SeekBar?, progress: Int) {
        val previewContainer = findViewById<FrameLayout>(R.id.preview_container)
        val timeline = seekBar ?: return
        if (timeline.width <= 0 || previewContainer.width <= 0) {
            previewContainer.post { updatePreviewContainerPosition(timeline, progress) }
            return
        }

        val ratio = progress.toFloat() / timeline.max.coerceAtLeast(1)
        val availableWidth = (timeline.width - timeline.paddingLeft - timeline.paddingRight).coerceAtLeast(0)
        val timelineLocation = IntArray(2)
        val parentLocation = IntArray(2)
        timeline.getLocationOnScreen(timelineLocation)
        (previewContainer.parent as? View)?.getLocationOnScreen(parentLocation)
        val centerX = (timelineLocation[0] - parentLocation[0]) + timeline.paddingLeft + (availableWidth * ratio).toInt()
        val parentWidth = (previewContainer.parent as? View)?.width ?: return
        val desiredMargin = centerX - (previewContainer.width / 2)
        val maxMargin = (parentWidth - previewContainer.width).coerceAtLeast(0)
        val layoutParams = previewContainer.layoutParams as? FrameLayout.LayoutParams ?: return
        layoutParams.leftMargin = desiredMargin.coerceIn(0, maxMargin)
        previewContainer.layoutParams = layoutParams
    }
    
    private fun initializePlayer(videoUri: Uri) {
        playerView = findViewById<PlayerView>(R.id.player_view)
        val mediaSourceFactory = DefaultMediaSourceFactory(
            StreamCacheFactory.createCachingDataSourceFactory(this)
        )
        player = ExoPlayer.Builder(this)
            .setMediaSourceFactory(mediaSourceFactory)
            .build()
            .also { exoPlayer ->
            playerView.player = exoPlayer
            playerView.setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
            val item = MediaItem.fromUri(videoUri)
            exoPlayer.setMediaItem(item)
            exoPlayer.prepare()
            exoPlayer.playbackParameters = PlaybackParameters(speed, 1.0f)
            
            // Restore playback position from history
            val savedPosition = pendingRestorePositionMs ?: historyService.getPlaybackPosition(videoUri)
            if (savedPosition > 0) {
                exoPlayer.seekTo(savedPosition)
            }
            pendingRestorePositionMs = null
            
            exoPlayer.playWhenReady = shouldResumePlaybackOnSwitch
            if (shouldResumePlaybackOnSwitch) {
                exoPlayer.play()
            }
            applyAudioOnlyMode(exoPlayer)
            
            // Add listener for video completion and play state changes
            exoPlayer.addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_BUFFERING && StreamUrlValidator.isNetworkUri(videoUri)) {
                        Toast.makeText(this@VideoPlayerActivity, getString(R.string.stream_status_buffering), Toast.LENGTH_SHORT).show()
                    }
                    if (playbackState == Player.STATE_ENDED) {
                        showVideoEndDialog()
                    }
                }
                
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    val btnPlayPause = findViewById<FloatingActionButton>(R.id.btn_play_pause)
                    if (isPlaying) {
                        btnPlayPause.setImageDrawable(ContextCompat.getDrawable(this@VideoPlayerActivity, android.R.drawable.ic_media_pause))
                    } else {
                        btnPlayPause.setImageDrawable(ContextCompat.getDrawable(this@VideoPlayerActivity, android.R.drawable.ic_media_play))
                    }
                }

                override fun onRenderedFirstFrame() {
                    Log.d("Performance", "Time to first frame: ${System.currentTimeMillis() - playbackStartTimeMs} ms")
                    val currentUri = currentVideoUri
                    if (currentUri != null && timelinePreviewController == null) {
                        bindTimelinePreviewController(currentUri)
                    }
                }

                private var retryCount = 0
                override fun onPlayerError(error: PlaybackException) {
                    val cause = error.cause
                    if (cause is HttpDataSource.HttpDataSourceException && retryCount < 2) {
                        retryCount++
                        uiHandler.postDelayed({
                            exoPlayer.prepare()
                        }, 1000L * retryCount)
                        return
                    }
                    
                    Toast.makeText(
                        this@VideoPlayerActivity,
                        mapStreamPlaybackError(error),
                        Toast.LENGTH_LONG
                    ).show()
                }
            })
        }
    }

    override fun onPause() {
        super.onPause()
        
        // Save playback position to history when pausing
        currentVideoUri?.let { uri ->
            player?.let { player ->
                val currentPosition = player.currentPosition
                val duration = player.duration
                if (duration > 0) {
                    historyService.savePlaybackPosition(uri, currentVideoName, currentPosition, duration)
                }
            }
        }
    }
    
    override fun onResume() {
        super.onResume()
        audioOnlyModeEnabled = playbackModePreferences.isAudioOnlyEnabled()
        restorePlaybackFromServiceIfNeeded()
        
        // Restore player state if it was released
        if (player == null && currentVideoUri != null) {
            initializePlayer(currentVideoUri!!)
            bindTimelinePreviewController(currentVideoUri!!)
        }
        player?.let(::applyAudioOnlyMode)
        
        // Show controls when resuming the activity
        showControls()
    }

    override fun onStop() {
        super.onStop()
        
        // Save playback position to history
        currentVideoUri?.let { uri ->
            player?.let { player ->
                val currentPosition = player.currentPosition
                val duration = player.duration
                if (duration > 0) {
                    historyService.savePlaybackPosition(uri, currentVideoName, currentPosition, duration)
                }
            }
        }

        if (shouldHandOffPlaybackToService()) {
            handOffPlaybackToService()
        }
    }
    
    override fun onDestroy() {
        super.onDestroy()
        saveCurrentSubtitleSettings()
        unregisterReceiver(pipReceiver)
        player?.release()
        player = null
        subtitleTranslationController.close()
        timelinePreviewController?.release()
        timelinePreviewController = null
    }

    private fun showGif(uri: Uri) {
        currentVideoUri = uri
        currentVideoName = uri.lastPathSegment?.substringAfterLast('/') ?: "GIF"
        val videoTitle = findViewById<TextView>(R.id.video_title)
        videoTitle.text = currentVideoName
        playerView = findViewById(R.id.player_view)
        val gifView = findViewById<ImageView>(R.id.gif_view)
        val controlsContainer = findViewById<View>(R.id.controls_container)
        val dimmer = findViewById<View>(R.id.video_dimmer)
        val subtitleText = findViewById<TextView>(R.id.subtitle_text)
        val volumeIndicator = findViewById<View>(R.id.volume_indicator)
        val brightnessIndicator = findViewById<View>(R.id.brightness_indicator)
        playerView.visibility = View.GONE
        controlsContainer.visibility = View.GONE
        dimmer.visibility = View.GONE
        subtitleText.visibility = View.GONE
        volumeIndicator.visibility = View.GONE
        brightnessIndicator.visibility = View.GONE
        gifView.visibility = View.VISIBLE
        gifView.setImageURI(uri)
    }

    private fun applyAudioOnlyMode(activePlayer: ExoPlayer) {
        if (audioOnlyModeEnabled) {
            activePlayer.clearVideoSurface()
            playerView.visibility = View.INVISIBLE
        } else {
            playerView.visibility = View.VISIBLE
            if (playerView.player !== activePlayer) {
                playerView.player = activePlayer
            }
        }
    }

    private fun shouldHandOffPlaybackToService(): Boolean {
        return !isChangingConfigurations &&
            !isFinishing &&
            !isInPictureInPictureMode &&
            currentVideoUri != null &&
            player != null
    }

    private fun handOffPlaybackToService() {
        val activePlayer = player ?: return
        val activeUri = currentVideoUri ?: return
        val session = currentPlaylistSession
        val playlistUris = session?.items?.map { it.uriString } ?: listOf(activeUri.toString())
        val playlistTitles = session?.items?.map { it.title } ?: listOf(currentVideoName)
        val currentIndex = session?.currentIndex ?: 0
        val snapshot = BackgroundPlaybackSnapshot(
            uriString = activeUri.toString(),
            title = currentVideoName,
            positionMs = activePlayer.currentPosition,
            playbackSpeed = speed,
            playWhenReady = activePlayer.playWhenReady,
            playlistUriStrings = playlistUris,
            playlistTitles = playlistTitles,
            playlistCurrentIndex = currentIndex
        )
        startService(
            PlaybackService.buildStartIntent(this, snapshot)
        )
        activePlayer.pause()
        activePlayer.release()
        player = null
        playerView.player = null
        timelinePreviewController?.release()
        timelinePreviewController = null
    }

    private fun restorePlaybackFromServiceIfNeeded() {
        val snapshot = PlaybackService.getLatestSnapshot() ?: return
        val activeUri = currentVideoUri?.toString() ?: return
        if (snapshot.uriString != activeUri) return
        applyBackgroundSnapshot(snapshot)
        startService(PlaybackService.buildStopIntent(this))
    }

    private fun applyBackgroundSnapshot(snapshot: BackgroundPlaybackSnapshot) {
        pendingRestorePositionMs = snapshot.positionMs
        speed = snapshot.playbackSpeed
        shouldResumePlaybackOnSwitch = snapshot.playWhenReady
        playbackSpeedController.updateSpeed(speed)
    }
    
    private fun showVideoEndDialog() {
        if (playlistAutoplayEnabled && hasPlaylistNext()) {
            playNextVideo(autoTriggered = true)
            return
        }
        AlertDialog.Builder(this)
            .setTitle("Video đã kết thúc")
            .setMessage("Bạn muốn làm gì tiếp theo?")
            .setPositiveButton("Phát lại") { _, _ ->
                player?.seekTo(0)
                player?.play()
            }
            .setNeutralButton("Video tiếp theo") { _, _ ->
                playNextVideo()
            }
            .setNegativeButton("Thoát") { _, _ ->
                finish()
            }
            .setCancelable(false)
            .show()
    }

    private fun playPreviousVideo() {
        val previousUri = getPlaylistNeighborUri(-1)
        if (previousUri == null) {
            Toast.makeText(this, "Không tìm thấy video trước đó", Toast.LENGTH_SHORT).show()
            return
        }
        switchToVideo(previousUri)
    }

    private fun playNextVideo(autoTriggered: Boolean = false) {
        val nextUri = getPlaylistNeighborUri(1)
        if (nextUri == null) {
            if (!autoTriggered) {
                Toast.makeText(this, "Không tìm thấy video tiếp theo", Toast.LENGTH_SHORT).show()
            }
            return
        }
        switchToVideo(nextUri)
    }

    private fun switchToVideo(videoUri: Uri) {
        persistCurrentPlaybackState()
        shouldResumePlaybackOnSwitch = player?.playWhenReady ?: true
        player?.release()
        player = null
        timelinePreviewController?.release()
        timelinePreviewController = null

        currentVideoUri = videoUri
        
        // Fallback title temporarily
        currentVideoName = videoUri.lastPathSegment?.substringAfterLast('/') ?: "Video"
        subtitleMap = emptyList()
        currentSubtitleIndex = -1
        currentSubtitleUri = null
        loadSavedSubtitleSettings()

        val displayName = currentVideoName.substringBeforeLast('.').replace('_', ' ')
        findViewById<TextView>(R.id.video_title).text = displayName

        playbackStartTimeMs = System.currentTimeMillis()
        initializePlayer(videoUri)
        showControls()
        
        lifecycleScope.launch(Dispatchers.IO) {
            val session = resolvePlaylistSessionFor(videoUri)
            withContext(Dispatchers.Main) {
                currentPlaylistSession = session
                currentVideoName = resolveVideoDisplayName(videoUri)
                val newDisplayName = currentVideoName.substringBeforeLast('.').replace('_', ' ')
                findViewById<TextView>(R.id.video_title).text = newDisplayName
                bindPlaylistPanel()
            }
        }
    }

    private fun bindPlaylistPanel(
        titleView: TextView = findViewById(R.id.text_playlist_title),
        summaryView: TextView = findViewById(R.id.text_playlist_summary),
        toggleButton: View = findViewById(R.id.btn_playlist)
    ) {
        val session = currentPlaylistSession
        val itemCount = session?.items?.size ?: 0
        titleView.text = session?.title ?: "Current Playlist"
        summaryView.text = if (session != null) {
            "${session.currentIndex + 1} / ${session.items.size} videos"
        } else {
            "No playlist context"
        }
        toggleButton.visibility = if (itemCount > 1) View.VISIBLE else View.GONE
        if (itemCount <= 1) {
            findViewById<View>(R.id.playlist_panel).visibility = View.GONE
        }
        playerQueueAdapter.updateData(session?.items.orEmpty(), currentVideoUri?.toString())
        findViewById<SwitchMaterial>(R.id.switch_playlist_autoplay).isChecked = playlistAutoplayEnabled
    }

    private fun togglePlaylistPanel() {
        val playlistPanel = findViewById<View>(R.id.playlist_panel)
        val shouldShow = playlistPanel.visibility != View.VISIBLE
        playlistPanel.visibility = if (shouldShow) View.VISIBLE else View.GONE
    }

    private fun loadPlaylistAutoplayPreference(): Boolean {
        return getSharedPreferences(PLAYLIST_PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(PLAYLIST_AUTOPLAY_KEY, true)
    }

    private fun persistPlaylistAutoplayPreference(enabled: Boolean) {
        getSharedPreferences(PLAYLIST_PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(PLAYLIST_AUTOPLAY_KEY, enabled)
            .apply()
    }

    private fun resolvePlaylistSessionFor(videoUri: Uri): PlayerPlaylistSession? {
        val currentSession = currentPlaylistSession
        if (currentSession != null) {
            val currentIndex = currentSession.items.indexOfFirst { it.uriString == videoUri.toString() }
            if (currentIndex >= 0) {
                return currentSession.copy(
                    currentIndex = currentIndex,
                    autoplayEnabled = playlistAutoplayEnabled
                )
            }
        }
        return PlayerPlaylistResolver(this).resolve(intent, videoUri, playlistAutoplayEnabled)
    }

    private fun resolveVideoDisplayName(videoUri: Uri): String {
        val playlistTitle = currentPlaylistSession
            ?.items
            ?.firstOrNull { it.uriString == videoUri.toString() }
            ?.title
            ?.takeIf { it.isNotBlank() }
        return playlistTitle
            ?: queryDisplayName(videoUri)
            ?: (videoUri.lastPathSegment?.substringAfterLast('/') ?: "Video")
    }

    private fun persistCurrentPlaybackState() {
        currentVideoUri?.let { uri ->
            player?.let { currentPlayer ->
                val duration = currentPlayer.duration
                if (duration > 0) {
                    historyService.savePlaybackPosition(
                        uri = uri,
                        fileName = currentVideoName,
                        position = currentPlayer.currentPosition,
                        duration = duration
                    )
                }
            }
        }
    }

    private fun hasPlaylistNext(): Boolean {
        val session = currentPlaylistSession ?: return false
        return session.items.size > 1 && session.currentIndex in session.items.indices
    }

    private fun getPlaylistNeighborUri(offset: Int): Uri? {
        val session = currentPlaylistSession ?: currentVideoUri?.let {
            PlayerPlaylistResolver(this).resolve(intent, it, playlistAutoplayEnabled)
        } ?: return null

        if (session.items.size <= 1 || session.currentIndex !in session.items.indices) {
            return null
        }
        val targetIndex = (session.currentIndex + offset + session.items.size) % session.items.size
        if (targetIndex == session.currentIndex) {
            return null
        }
        return Uri.parse(session.items[targetIndex].uriString)
    }

    private fun queryDisplayName(uri: Uri): String? {
        return try {
            val cursor = contentResolver.query(
                uri,
                arrayOf(MediaStore.MediaColumns.DISPLAY_NAME),
                null,
                null,
                null
            ) ?: return null
            cursor.use {
                if (!it.moveToFirst()) return null
                val nameIndex = it.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                if (nameIndex < 0) return null
                it.getString(nameIndex)
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun findNextVideoUri(currentUri: Uri): Uri? {
        return when (currentUri.scheme?.lowercase(Locale.ROOT)) {
            "file" -> findNextFromFileUri(currentUri)
            "content" -> findNextFromMediaStore(currentUri)
            else -> null
        }
    }

    private fun findNextFromFileUri(currentUri: Uri): Uri? {
        val currentPath = currentUri.path ?: return null
        val currentFile = java.io.File(currentPath)
        val parent = currentFile.parentFile ?: return null
        val siblings = parent.listFiles()
            ?.filter { RandomVideoPicker.isVideoFile(it) }
            ?.sortedBy { it.name.lowercase(Locale.ROOT) }
            ?: return null

        if (siblings.size <= 1) return null

        val index = siblings.indexOfFirst { it.absolutePath == currentFile.absolutePath }
        if (index < 0) return null
        val next = siblings[(index + 1) % siblings.size]
        return Uri.fromFile(next)
    }

    private data class MediaStoreVideoInfo(
        val id: Long,
        val displayName: String?,
        val dataPath: String?,
        val relativePath: String?,
        val bucketId: String?,
        val collection: Uri
    )

    private fun findNextFromMediaStore(currentUri: Uri): Uri? {
        val currentInfo = queryMediaStoreVideoInfo(currentUri) ?: return null

        val selection: String
        val selectionArgs: Array<String>

        val bucketId = currentInfo.bucketId?.takeIf { it.isNotBlank() }
        val relativePath = currentInfo.relativePath?.takeIf { it.isNotBlank() }
        val parentDir = currentInfo.dataPath?.substringBeforeLast('/', missingDelimiterValue = "")
            ?.takeIf { it.isNotBlank() }

        if (bucketId != null) {
            selection = "${MediaStore.Video.Media.BUCKET_ID} = ?"
            selectionArgs = arrayOf(bucketId)
        } else if (relativePath != null) {
            selection = "${MediaStore.Video.Media.RELATIVE_PATH} = ?"
            selectionArgs = arrayOf(relativePath)
        } else if (parentDir != null) {
            selection = "${MediaStore.Video.Media.DATA} LIKE ? AND ${MediaStore.Video.Media.DATA} NOT LIKE ?"
            selectionArgs = arrayOf("$parentDir/%", "$parentDir/%/%")
        } else {
            return null
        }

        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME
        )

        val sortOrder = "${MediaStore.Video.Media.DISPLAY_NAME} ASC"

        val cursor = try {
            contentResolver.query(
                currentInfo.collection,
                projection,
                selection,
                selectionArgs,
                sortOrder
            )
        } catch (_: Exception) {
            null
        } ?: return null

        cursor.use {
            val idIndex = it.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val nameIndex = it.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)

            var firstUri: Uri? = null
            var foundCurrent = false

            while (it.moveToNext()) {
                val id = it.getLong(idIndex)
                val name = it.getString(nameIndex)
                val uri = ContentUris.withAppendedId(currentInfo.collection, id)

                if (firstUri == null) firstUri = uri

                if (foundCurrent) return uri

                if (id == currentInfo.id || (currentInfo.displayName != null && name == currentInfo.displayName)) {
                    foundCurrent = true
                }
            }

            return if (foundCurrent) firstUri else null
        }
    }

    private fun findPreviousVideoUri(currentUri: Uri): Uri? {
        return when (currentUri.scheme?.lowercase(Locale.ROOT)) {
            "file" -> findPreviousFromFileUri(currentUri)
            "content" -> findPreviousFromMediaStore(currentUri)
            else -> null
        }
    }

    private fun findPreviousFromFileUri(currentUri: Uri): Uri? {
        val currentPath = currentUri.path ?: return null
        val currentFile = java.io.File(currentPath)
        val parent = currentFile.parentFile ?: return null
        val siblings = parent.listFiles()
            ?.filter { RandomVideoPicker.isVideoFile(it) }
            ?.sortedBy { it.name.lowercase(Locale.ROOT) }
            ?: return null

        if (siblings.size <= 1) return null

        val index = siblings.indexOfFirst { it.absolutePath == currentFile.absolutePath }
        if (index < 0) return null

        val prev = siblings[(index - 1 + siblings.size) % siblings.size]
        return Uri.fromFile(prev)
    }

    private fun findPreviousFromMediaStore(currentUri: Uri): Uri? {
        val currentInfo = queryMediaStoreVideoInfo(currentUri) ?: return null

        val selection: String
        val selectionArgs: Array<String>

        val bucketId = currentInfo.bucketId?.takeIf { it.isNotBlank() }
        val relativePath = currentInfo.relativePath?.takeIf { it.isNotBlank() }
        val parentDir = currentInfo.dataPath?.substringBeforeLast('/', missingDelimiterValue = "")
            ?.takeIf { it.isNotBlank() }

        if (bucketId != null) {
            selection = "${MediaStore.Video.Media.BUCKET_ID} = ?"
            selectionArgs = arrayOf(bucketId)
        } else if (relativePath != null) {
            selection = "${MediaStore.Video.Media.RELATIVE_PATH} = ?"
            selectionArgs = arrayOf(relativePath)
        } else if (parentDir != null) {
            selection = "${MediaStore.Video.Media.DATA} LIKE ? AND ${MediaStore.Video.Media.DATA} NOT LIKE ?"
            selectionArgs = arrayOf("$parentDir/%", "$parentDir/%/%")
        } else {
            return null
        }

        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME
        )

        val sortOrder = "${MediaStore.Video.Media.DISPLAY_NAME} ASC"

        val cursor = try {
            contentResolver.query(
                currentInfo.collection,
                projection,
                selection,
                selectionArgs,
                sortOrder
            )
        } catch (_: Exception) {
            null
        } ?: return null

        cursor.use {
            val idIndex = it.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
            val nameIndex = it.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)

            var firstUri: Uri? = null
            var lastUri: Uri? = null
            var previousUri: Uri? = null
            var foundCurrent = false

            while (it.moveToNext()) {
                val id = it.getLong(idIndex)
                val name = it.getString(nameIndex)
                val uri = ContentUris.withAppendedId(currentInfo.collection, id)

                if (firstUri == null) firstUri = uri
                lastUri = uri

                val isCurrent = id == currentInfo.id || (currentInfo.displayName != null && name == currentInfo.displayName)
                if (isCurrent) {
                    foundCurrent = true
                    if (previousUri != null) return previousUri
                } else if (!foundCurrent) {
                    previousUri = uri
                }
            }

            return if (foundCurrent) lastUri else null
        }
    }

    private fun queryMediaStoreVideoInfo(uri: Uri): MediaStoreVideoInfo? {
        val collection = if (uri.toString().contains("/internal/", ignoreCase = true)) {
            MediaStore.Video.Media.INTERNAL_CONTENT_URI
        } else {
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        }

        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DATA,
            MediaStore.Video.Media.RELATIVE_PATH,
            MediaStore.Video.Media.BUCKET_ID
        )

        val cursor: Cursor = try {
            contentResolver.query(uri, projection, null, null, null)
        } catch (_: Exception) {
            null
        } ?: return null

        cursor.use {
            if (!it.moveToFirst()) return null
            val idIndex = it.getColumnIndex(MediaStore.Video.Media._ID)
            val nameIndex = it.getColumnIndex(MediaStore.Video.Media.DISPLAY_NAME)
            val dataIndex = it.getColumnIndex(MediaStore.Video.Media.DATA)
            val relIndex = it.getColumnIndex(MediaStore.Video.Media.RELATIVE_PATH)
            val bucketIdIndex = it.getColumnIndex(MediaStore.Video.Media.BUCKET_ID)

            val id = if (idIndex >= 0) it.getLong(idIndex) else return null
            val name = if (nameIndex >= 0) it.getString(nameIndex) else null
            val dataPath = if (dataIndex >= 0) it.getString(dataIndex) else null
            val relativePath = if (relIndex >= 0) it.getString(relIndex) else null
            val bucketId = if (bucketIdIndex >= 0) it.getString(bucketIdIndex) else null

            return MediaStoreVideoInfo(
                id = id,
                displayName = name,
                dataPath = dataPath,
                relativePath = relativePath,
                bucketId = bucketId,
                collection = collection
            )
        }
    }

    private fun loadSrt(uri: android.net.Uri): List<Triple<Long, Long, String>> {
        return try {
            val input = contentResolver.openInputStream(uri) ?: return emptyList()
            val reader = BufferedReader(InputStreamReader(input, "UTF-8"))
            val list = mutableListOf<Triple<Long, Long, String>>()
            var line: String?
            var start: Long = -1
            var end: Long = -1
            val textBuilder = StringBuilder()
            
            fun flush() {
                if (start >= 0 && end >= 0 && textBuilder.isNotEmpty()) {
                    list.add(Triple(start, end, textBuilder.toString().trim()))
                }
                start = -1; end = -1; textBuilder.setLength(0)
            }
            
            while (reader.readLine().also { line = it } != null) {
                val l = line?.trim() ?: continue
                if (l.matches(Regex("^\\d+$"))) continue
                if (l.contains("-->")) {
                    val parts = l.split("-->")
                    if (parts.size == 2) {
                        start = parseSrtTime(parts[0].trim())
                        end = parseSrtTime(parts[1].trim())
                    }
                } else if (l.isEmpty()) {
                    flush()
                } else {
                    if (textBuilder.isNotEmpty()) textBuilder.append('\n')
                    textBuilder.append(l)
                }
            }
            flush()
            reader.close()
            input.close()
            list
        } catch (e: Exception) {
            e.printStackTrace()
            Toast.makeText(this, "Lỗi đọc file phụ đề: ${e.message}", Toast.LENGTH_LONG).show()
            emptyList()
        }
    }

    private fun parseSrtTime(s: String): Long {
        return try {
            val parts = s.split(":", ",")
            if (parts.size != 4) return 0L
            
            val h = parts[0].toLong()
            val m = parts[1].toLong()
            val sec = parts[2].toLong()
            val ms = parts[3].toLong()
            ((h*3600 + m*60 + sec)*1000 + ms)
        } catch (e: Exception) {
            e.printStackTrace()
            0L
        }
    }
    
    private fun showSubtitleEditor() {
        val dialog = BottomSheetDialog(this, R.style.BottomSheetDialog)
        val dialogView = layoutInflater.inflate(R.layout.dialog_subtitle_editor, null)
        dialog.setContentView(dialogView)
        
        // Get UI elements
        val seekTextSize = dialogView.findViewById<SeekBar>(R.id.seekbar_font_size)
        val txtTextSizeValue = dialogView.findViewById<TextView>(R.id.txt_font_size)
        val seekBackgroundOpacity = dialogView.findViewById<SeekBar>(R.id.seekbar_bg_opacity)
        val txtOpacityValue = dialogView.findViewById<TextView>(R.id.txt_bg_opacity)
        val seekStrokeWidth = dialogView.findViewById<SeekBar>(R.id.seekbar_stroke_width)
        val txtStrokeWidthValue = dialogView.findViewById<TextView>(R.id.txt_stroke_width)
        val spinnerFontFamily = dialogView.findViewById<Spinner>(R.id.spinner_font_family)
        val txtPreview = dialogView.findViewById<StrokeSubtitleTextView>(R.id.txt_preview)
        
        val btnClose = dialogView.findViewById<ImageButton>(R.id.btn_close_subtitle)
        val btnCancel = dialogView.findViewById<Button>(R.id.btn_cancel)
        val btnApply = dialogView.findViewById<Button>(R.id.btn_apply)
        val switchSaveDefault = dialogView.findViewById<SwitchMaterial>(R.id.switch_save_default)
        val btnDelayMinus = dialogView.findViewById<Button>(R.id.btn_delay_minus)
        val btnDelayPlus = dialogView.findViewById<Button>(R.id.btn_delay_plus)
        val txtDelayValue = dialogView.findViewById<TextView>(R.id.txt_delay_value)
        val switchTranslationEnabled = dialogView.findViewById<SwitchMaterial>(R.id.switch_translation_enabled)
        val spinnerTranslationLanguage = dialogView.findViewById<Spinner>(R.id.spinner_translation_language)
        val txtTranslationStatus = dialogView.findViewById<TextView>(R.id.txt_translation_status)
        
        // Color buttons
        val btnColorWhite = dialogView.findViewById<View>(R.id.btn_color_white)
        val btnColorYellow = dialogView.findViewById<View>(R.id.btn_color_yellow)
        val btnColorRed = dialogView.findViewById<View>(R.id.btn_color_red)
        val btnColorGreen = dialogView.findViewById<View>(R.id.btn_color_green)
        val btnColorBlue = dialogView.findViewById<View>(R.id.btn_color_blue)
        val btnColorBlackText = dialogView.findViewById<View>(R.id.btn_color_black_text)
        val btnColorPicker = dialogView.findViewById<Button>(R.id.btn_color_picker)
        
        // Background color buttons
        val btnBgTransparent = dialogView.findViewById<Button>(R.id.btn_bg_transparent)
        val btnBgBlack = dialogView.findViewById<View>(R.id.btn_bg_black)
        val btnBgGray = dialogView.findViewById<View>(R.id.btn_bg_gray)
        val btnBgWhite = dialogView.findViewById<View>(R.id.btn_bg_white)
        val btnBgColorPicker = dialogView.findViewById<Button>(R.id.btn_bg_color_picker)
        val btnStrokeBlack = dialogView.findViewById<View>(R.id.btn_stroke_black)
        val btnStrokeWhite = dialogView.findViewById<View>(R.id.btn_stroke_white)
        val btnStrokeBlue = dialogView.findViewById<View>(R.id.btn_stroke_blue)
        val btnStrokeColorPicker = dialogView.findViewById<Button>(R.id.btn_stroke_color_picker)
        
        // Preview variables
        var previewTextSize = subtitleTextSize
        var previewTextColor = subtitleTextColor
        var previewBackgroundColor = subtitleBackgroundColor
        var previewBackgroundOpacity = subtitleBackgroundOpacity
        var previewFontFamily = subtitleFontFamily
        var previewStrokeColor = subtitleStrokeColor
        var previewStrokeWidth = subtitleStrokeWidth
        var previewDelayMs = subtitleDelayMs
        var previewTranslationEnabled = subtitleTranslationEnabled
        var previewTranslationLanguageTag = subtitleTranslationLanguageTag
        
        fun updatePreview() {
            applySubtitleStyleToView(
                subtitleView = txtPreview,
                textSize = previewTextSize,
                textColor = previewTextColor,
                backgroundColor = previewBackgroundColor,
                backgroundOpacity = previewBackgroundOpacity,
                fontFamily = previewFontFamily,
                strokeColor = previewStrokeColor,
                strokeWidth = previewStrokeWidth
            )
            
            // Cập nhật viền selected (giả lập đơn giản bằng cách setBackgroundResource)
            listOf(btnColorWhite, btnColorYellow, btnColorRed, btnColorGreen, btnColorBlue, btnColorBlackText).forEach {
                it.setBackgroundResource(R.drawable.bg_color_swatch)
            }
            when (previewTextColor) {
                android.graphics.Color.WHITE -> btnColorWhite.setBackgroundResource(R.drawable.bg_color_swatch_selected)
                android.graphics.Color.YELLOW, android.graphics.Color.parseColor("#ffe16d") -> btnColorYellow.setBackgroundResource(R.drawable.bg_color_swatch_selected)
                android.graphics.Color.RED, android.graphics.Color.parseColor("#ffb4ab") -> btnColorRed.setBackgroundResource(R.drawable.bg_color_swatch_selected)
                android.graphics.Color.GREEN, android.graphics.Color.parseColor("#00e471") -> btnColorGreen.setBackgroundResource(R.drawable.bg_color_swatch_selected)
                android.graphics.Color.BLUE, android.graphics.Color.parseColor("#9ecaff") -> btnColorBlue.setBackgroundResource(R.drawable.bg_color_swatch_selected)
                android.graphics.Color.BLACK -> btnColorBlackText.setBackgroundResource(R.drawable.bg_color_swatch_selected)
            }

            listOf(btnBgBlack, btnBgGray, btnBgWhite).forEach {
                it.setBackgroundResource(R.drawable.bg_color_swatch)
            }
            when (previewBackgroundColor) {
                android.graphics.Color.BLACK -> btnBgBlack.setBackgroundResource(R.drawable.bg_color_swatch_selected)
                android.graphics.Color.GRAY, android.graphics.Color.parseColor("#201f1f") -> btnBgGray.setBackgroundResource(R.drawable.bg_color_swatch_selected)
                android.graphics.Color.WHITE -> btnBgWhite.setBackgroundResource(R.drawable.bg_color_swatch_selected)
            }

            listOf(btnStrokeBlack, btnStrokeWhite, btnStrokeBlue).forEach {
                it.setBackgroundResource(R.drawable.bg_color_swatch)
            }
            when (previewStrokeColor) {
                android.graphics.Color.BLACK -> btnStrokeBlack.setBackgroundResource(R.drawable.bg_color_swatch_selected)
                android.graphics.Color.WHITE -> btnStrokeWhite.setBackgroundResource(R.drawable.bg_color_swatch_selected)
                android.graphics.Color.parseColor("#9ecaff") -> btnStrokeBlue.setBackgroundResource(R.drawable.bg_color_swatch_selected)
            }

            txtDelayValue.text = formatSubtitleDelay(previewDelayMs)
            txtTranslationStatus.text = formatTranslationStatus(
                enabled = previewTranslationEnabled,
                languageTag = previewTranslationLanguageTag,
                status = subtitleTranslationStatusMessage
            )
        }
        
        seekTextSize.progress = (subtitleTextSize - 10f).toInt()
        txtTextSizeValue.text = "${subtitleTextSize.toInt()}sp"
        seekBackgroundOpacity.progress = (subtitleBackgroundOpacity * 100).toInt()
        txtOpacityValue.text = "${(subtitleBackgroundOpacity * 100).toInt()}%"
        seekStrokeWidth.progress = (subtitleStrokeWidth * 10).toInt()
        txtStrokeWidthValue.text = String.format(java.util.Locale.US, "%.1fdp", subtitleStrokeWidth)
        
        val fontFamilies = arrayOf("Default", "Serif", "Sans Serif", "Monospace")
        val adapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, fontFamilies)
        adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinnerFontFamily.adapter = adapter
        
        val initialFontIndex = when (normalizeFontFamily(subtitleFontFamily)) {
            "serif" -> 1
            "sans_serif" -> 2
            "monospace" -> 3
            else -> 0
        }
        spinnerFontFamily.setSelection(initialFontIndex)

        val translationOptions = SubtitleTranslationController.SUPPORTED_LANGUAGES
        val translationLabels = translationOptions.map { it.label }
        val translationAdapter = ArrayAdapter(this, android.R.layout.simple_spinner_item, translationLabels)
        translationAdapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item)
        spinnerTranslationLanguage.adapter = translationAdapter
        switchTranslationEnabled.isChecked = subtitleTranslationEnabled
        val initialTranslationIndex = translationOptions.indexOfFirst {
            it.languageTag == subtitleTranslationLanguageTag
        }.takeIf { it >= 0 } ?: 0
        spinnerTranslationLanguage.setSelection(initialTranslationIndex)
        
        updatePreview()
        
        seekTextSize.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                previewTextSize = (progress + 10).toFloat()
                txtTextSizeValue.text = "${previewTextSize.toInt()}sp"
                updatePreview()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
        
        seekBackgroundOpacity.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                previewBackgroundOpacity = progress / 100f
                txtOpacityValue.text = "${progress}%"
                updatePreview()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })

        seekStrokeWidth.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                previewStrokeWidth = progress / 10f
                txtStrokeWidthValue.text = String.format(java.util.Locale.US, "%.1fdp", previewStrokeWidth)
                updatePreview()
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        })
        
        spinnerFontFamily.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                previewFontFamily = when (position) {
                    1 -> "serif"
                    2 -> "sans_serif"
                    3 -> "monospace"
                    else -> "default"
                }
                updatePreview()
            }
            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        spinnerTranslationLanguage.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(parent: AdapterView<*>?, view: View?, position: Int, id: Long) {
                previewTranslationLanguageTag = translationOptions[position].languageTag
                updatePreview()
            }

            override fun onNothingSelected(parent: AdapterView<*>?) {}
        }

        switchTranslationEnabled.setOnCheckedChangeListener { _, isChecked ->
            previewTranslationEnabled = isChecked
            updatePreview()
        }
        
        btnColorWhite.setOnClickListener { previewTextColor = android.graphics.Color.WHITE; updatePreview() }
        btnColorYellow.setOnClickListener { previewTextColor = android.graphics.Color.parseColor("#ffe16d"); updatePreview() }
        btnColorRed.setOnClickListener { previewTextColor = android.graphics.Color.parseColor("#ffb4ab"); updatePreview() }
        btnColorGreen.setOnClickListener { previewTextColor = android.graphics.Color.parseColor("#00e471"); updatePreview() }
        btnColorBlue.setOnClickListener { previewTextColor = android.graphics.Color.parseColor("#9ecaff"); updatePreview() }
        btnColorBlackText.setOnClickListener { previewTextColor = android.graphics.Color.BLACK; updatePreview() }
        
        btnBgTransparent.setOnClickListener { previewBackgroundColor = android.graphics.Color.TRANSPARENT; updatePreview() }
        btnBgBlack.setOnClickListener { previewBackgroundColor = android.graphics.Color.BLACK; updatePreview() }
        btnBgGray.setOnClickListener { previewBackgroundColor = android.graphics.Color.parseColor("#201f1f"); updatePreview() }
        btnBgWhite.setOnClickListener { previewBackgroundColor = android.graphics.Color.WHITE; updatePreview() }
        btnStrokeBlack.setOnClickListener { previewStrokeColor = android.graphics.Color.BLACK; updatePreview() }
        btnStrokeWhite.setOnClickListener { previewStrokeColor = android.graphics.Color.WHITE; updatePreview() }
        btnStrokeBlue.setOnClickListener { previewStrokeColor = android.graphics.Color.parseColor("#9ecaff"); updatePreview() }
        
        btnColorPicker.setOnClickListener {
            showColorPicker("Chọn màu chữ") { color ->
                previewTextColor = color
                updatePreview()
            }
        }
        btnBgColorPicker.setOnClickListener {
            showColorPicker("Chọn màu nền") { color ->
                previewBackgroundColor = color
                updatePreview()
            }
        }
        btnStrokeColorPicker.setOnClickListener {
            showColorPicker("Chọn màu viền chữ") { color ->
                previewStrokeColor = color
                updatePreview()
            }
        }

        btnDelayMinus.setOnClickListener {
            previewDelayMs = (previewDelayMs - 100L).coerceAtLeast(-5000L)
            updatePreview()
        }
        btnDelayPlus.setOnClickListener {
            previewDelayMs = (previewDelayMs + 100L).coerceAtMost(5000L)
            updatePreview()
        }
        
        btnClose.setOnClickListener { dialog.dismiss() }
        btnCancel.setOnClickListener { dialog.dismiss() }
        
        btnApply.setOnClickListener {
            subtitleTextSize = previewTextSize
            subtitleTextColor = previewTextColor
            subtitleBackgroundColor = previewBackgroundColor
            subtitleBackgroundOpacity = previewBackgroundOpacity
            subtitleFontFamily = normalizeFontFamily(previewFontFamily)
            subtitleStrokeColor = previewStrokeColor
            subtitleStrokeWidth = previewStrokeWidth
            subtitleDelayMs = previewDelayMs
            val shouldResetTranslationCache = subtitleTranslationEnabled != previewTranslationEnabled ||
                subtitleTranslationLanguageTag != previewTranslationLanguageTag
            subtitleTranslationEnabled = previewTranslationEnabled
            subtitleTranslationLanguageTag = previewTranslationLanguageTag
            subtitleTranslationStatusMessage = "Translation shows the original subtitle until the first model is ready."
            if (shouldResetTranslationCache) {
                subtitleTranslationController.clearSessionCache()
            }
            currentSubtitleIndex = -1
            
            updateSubtitleStyle()
            saveCurrentSubtitleSettings()
            
            if (switchSaveDefault.isChecked) {
                defaultSubtitlePrefsService.saveDefaultSettings(
                    DefaultSubtitleSettings(
                        enabled = true,
                        fontSize = subtitleTextSize,
                        textColor = subtitleTextColor,
                        backgroundColor = subtitleBackgroundColor,
                        backgroundOpacity = subtitleBackgroundOpacity,
                        fontFamily = normalizeFontFamily(subtitleFontFamily),
                        strokeColor = subtitleStrokeColor,
                        strokeWidth = subtitleStrokeWidth,
                        translationEnabled = subtitleTranslationEnabled,
                        translationLanguageTag = subtitleTranslationLanguageTag
                    )
                )
            }
            
            Toast.makeText(this, "Đã áp dụng cài đặt phụ đề", Toast.LENGTH_SHORT).show()
            dialog.dismiss()
        }
        
        dialog.show()
    }
    
    private fun updateSubtitleStyle() {
        val subtitleText = findViewById<StrokeSubtitleTextView>(R.id.subtitle_text)
        applySubtitleStyleToView(
            subtitleView = subtitleText,
            textSize = subtitleTextSize,
            textColor = subtitleTextColor,
            backgroundColor = subtitleBackgroundColor,
            backgroundOpacity = subtitleBackgroundOpacity,
            fontFamily = subtitleFontFamily,
            strokeColor = subtitleStrokeColor,
            strokeWidth = subtitleStrokeWidth
        )
    }

    private fun applySubtitleStyleToView(
        subtitleView: StrokeSubtitleTextView,
        textSize: Float,
        textColor: Int,
        backgroundColor: Int,
        backgroundOpacity: Float,
        fontFamily: String,
        strokeColor: Int,
        strokeWidth: Float
    ) {
        subtitleView.textSize = textSize
        subtitleView.setTextColor(textColor)
        subtitleView.typeface = when (normalizeFontFamily(fontFamily)) {
            "serif" -> android.graphics.Typeface.SERIF
            "sans_serif" -> android.graphics.Typeface.SANS_SERIF
            "monospace" -> android.graphics.Typeface.MONOSPACE
            else -> android.graphics.Typeface.DEFAULT
        }
        subtitleView.setStrokeColor(strokeColor)
        subtitleView.setStrokeWidthPx(strokeWidth * resources.displayMetrics.density)

        if (backgroundColor == android.graphics.Color.TRANSPARENT) {
            subtitleView.setBackgroundColor(android.graphics.Color.TRANSPARENT)
        } else {
            val resolvedBackgroundColor = android.graphics.Color.argb(
                (backgroundOpacity * 255).toInt(),
                android.graphics.Color.red(backgroundColor),
                android.graphics.Color.green(backgroundColor),
                android.graphics.Color.blue(backgroundColor)
            )
            subtitleView.setBackgroundColor(resolvedBackgroundColor)
        }
    }

    private fun formatSubtitleDelay(delayMs: Long): String {
        return when {
            delayMs > 0 -> "+${delayMs}ms"
            delayMs < 0 -> "${delayMs}ms"
            else -> "0ms"
        }
    }

    private fun formatTranslationStatus(enabled: Boolean, languageTag: String, status: String): String {
        val languageLabel = subtitleTranslationLanguageLabel(languageTag)
        return if (enabled) {
            "Target: $languageLabel\n$status"
        } else {
            "Translation is off. The player shows the original subtitle."
        }
    }

    private fun subtitleTranslationLanguageLabel(languageTag: String): String {
        return SubtitleTranslationController.SUPPORTED_LANGUAGES
            .firstOrNull { it.languageTag == languageTag }
            ?.label
            ?: languageTag
    }
    
    private fun updateSubtitlePosition(controlsVisible: Boolean) {
        val subtitleText = findViewById<TextView>(R.id.subtitle_text)
        val layoutParams = subtitleText.layoutParams as android.widget.FrameLayout.LayoutParams
        val marginPx = if (controlsVisible) {
            val bottomDeck = findViewById<View>(R.id.bottom_deck)
            val padding = dpToPx(12)
            val fallback = dpToPx(160)
            (bottomDeck.height + padding).takeIf { it > padding } ?: fallback
        } else {
            dpToPx(56)
        }
        layoutParams.bottomMargin = marginPx
        subtitleText.layoutParams = layoutParams
    }

    private fun dpToPx(dp: Int): Int {
        return (dp * resources.displayMetrics.density).toInt()
    }

    private fun normalizeFontFamily(value: String?): String {
        val raw = value?.trim().orEmpty()
        val key = raw.lowercase(Locale.ROOT).replace('-', '_').replace(' ', '_')
        return when (key) {
            "serif" -> "serif"
            "sans_serif" -> "sans_serif"
            "sansserif" -> "sans_serif"
            "monospace" -> "monospace"
            "default" -> "default"
            else -> "default"
        }
    }
    
    private fun setupPipMode() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            val actions = mutableListOf<RemoteAction>()
            
            // Rewind action
            val rewindIntent = Intent(ACTION_REWIND)
            val rewindPendingIntent = PendingIntent.getBroadcast(this, 0, rewindIntent, PendingIntent.FLAG_IMMUTABLE)
            val rewindIcon = Icon.createWithResource(this, android.R.drawable.ic_media_rew)
            actions.add(RemoteAction(rewindIcon, "Tua lùi", "Tua lùi 10 giây", rewindPendingIntent))
            
            // Play/Pause action
            val playPauseIntent = Intent(ACTION_PLAY_PAUSE)
            val playPausePendingIntent = PendingIntent.getBroadcast(this, 1, playPauseIntent, PendingIntent.FLAG_IMMUTABLE)
            val playPauseIcon = Icon.createWithResource(this, 
                if (player?.isPlaying == true) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play)
            actions.add(RemoteAction(playPauseIcon, "Phát/Tạm dừng", "Phát/Tạm dừng video", playPausePendingIntent))
            
            // Forward action
            val forwardIntent = Intent(ACTION_FORWARD)
            val forwardPendingIntent = PendingIntent.getBroadcast(this, 2, forwardIntent, PendingIntent.FLAG_IMMUTABLE)
            val forwardIcon = Icon.createWithResource(this, android.R.drawable.ic_media_ff)
            actions.add(RemoteAction(forwardIcon, "Tua tới", "Tua tới 10 giây", forwardPendingIntent))
            
            val params = PictureInPictureParams.Builder()
                .setActions(actions)
                .setAspectRatio(Rational(16, 9))
                .build()
            setPictureInPictureParams(params)
        }
    }

    private fun enterPipMode() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            setupPipMode()
            val aspect = if (playerView.width > 0 && playerView.height > 0) {
                Rational(playerView.width, playerView.height)
            } else {
                Rational(16, 9)
            }
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(aspect)
                .build()
            enterPictureInPictureMode(params)
        } else {
            Toast.makeText(this, "PiP mode không được hỗ trợ trên thiết bị này", Toast.LENGTH_SHORT).show()
        }
    }
    
    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode)
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            if (isInPictureInPictureMode) {
                // Hide all UI elements in PiP mode
                findViewById<View>(R.id.controls_container).visibility = View.GONE
                findViewById<TextView>(R.id.video_title).visibility = View.GONE
                screenLockOverlay.visibility = View.GONE
                screenLockHint.visibility = View.GONE
                screenLockButton.visibility = View.GONE
                setupPipMode()
            } else {
                // Show UI elements when exiting PiP mode
                if (!isScreenLocked) {
                    findViewById<View>(R.id.controls_container).visibility = View.VISIBLE
                }
                findViewById<TextView>(R.id.video_title).visibility = View.VISIBLE
                screenLockButton.visibility = View.VISIBLE
                if (isScreenLocked) {
                    screenLockOverlay.visibility = View.VISIBLE
                    screenLockOverlay.alpha = 1f
                    screenLockHint.visibility = View.VISIBLE
                    screenLockHint.alpha = 1f
                }
            }
        }
    }
    
    private fun loadSavedSubtitleSettings() {
        currentVideoUri?.let { uri ->
            if (subtitlePrefsService.hasSubtitleSettings(uri)) {
                val settings = subtitlePrefsService.getSubtitleSettings(uri)
                subtitleTextSize = settings.fontSize
                subtitleTextColor = settings.textColor
                subtitleBackgroundColor = settings.backgroundColor
                subtitleBackgroundOpacity = settings.opacity
                subtitleFontFamily = normalizeFontFamily(settings.fontStyle)
                subtitleStrokeColor = settings.strokeColor
                subtitleStrokeWidth = settings.strokeWidth
                subtitleDelayMs = settings.subtitleDelayMs
                subtitleTranslationEnabled = settings.translationEnabled
                subtitleTranslationLanguageTag = settings.translationLanguageTag
                subtitlesEnabled = settings.isEnabled
                settings.subtitlePath?.let { path ->
                    try {
                        val uri = Uri.parse(path)
                        subtitleMap = loadSrt(uri)
                        currentSubtitleUri = uri
                        Toast.makeText(this, "Đã tải phụ đề đã lưu", Toast.LENGTH_SHORT).show()
                    } catch (e: Exception) {
                        Toast.makeText(this, "Không thể tải phụ đề đã lưu", Toast.LENGTH_SHORT).show()
                    }
                }
                updateSubtitleStyle()
            } else {
                val defaultSettings = defaultSubtitlePrefsService.getDefaultSettings()
                if (defaultSettings.enabled) {
                    subtitleTextSize = defaultSettings.fontSize
                    subtitleTextColor = defaultSettings.textColor
                    subtitleBackgroundColor = defaultSettings.backgroundColor
                    subtitleBackgroundOpacity = defaultSettings.backgroundOpacity
                    subtitleFontFamily = normalizeFontFamily(defaultSettings.fontFamily)
                    subtitleStrokeColor = defaultSettings.strokeColor
                    subtitleStrokeWidth = defaultSettings.strokeWidth
                    subtitleDelayMs = 0L
                    subtitleTranslationEnabled = defaultSettings.translationEnabled
                    subtitleTranslationLanguageTag = defaultSettings.translationLanguageTag
                    subtitlesEnabled = true
                    updateSubtitleStyle()
                }
            }
            if (!autoSubtitleEnabled) {
                subtitlesEnabled = false
                findViewById<TextView>(R.id.subtitle_text).text = ""
            }
        }
    }
    
    private var currentSubtitleUri: Uri? = null
    
    private fun saveCurrentSubtitleSettings() {
        currentVideoUri?.let { uri ->
            val settings = SubtitleSettings(
                subtitlePath = currentSubtitleUri?.toString(),
                fontSize = subtitleTextSize,
                textColor = subtitleTextColor,
                backgroundColor = subtitleBackgroundColor,
                fontStyle = normalizeFontFamily(subtitleFontFamily),
                opacity = subtitleBackgroundOpacity,
                isEnabled = subtitlesEnabled,
                strokeColor = subtitleStrokeColor,
                strokeWidth = subtitleStrokeWidth,
                subtitleDelayMs = subtitleDelayMs,
                translationEnabled = subtitleTranslationEnabled,
                translationLanguageTag = subtitleTranslationLanguageTag
            )
            subtitlePrefsService.saveSubtitleSettings(uri, settings)
        }
    }
    
    private fun showColorPicker(title: String, onColorSelected: (Int) -> Unit) {
        val colors = arrayOf(
            android.graphics.Color.WHITE,
            android.graphics.Color.BLACK,
            android.graphics.Color.RED,
            android.graphics.Color.GREEN,
            android.graphics.Color.BLUE,
            android.graphics.Color.YELLOW,
            android.graphics.Color.CYAN,
            android.graphics.Color.MAGENTA,
            android.graphics.Color.GRAY,
            android.graphics.Color.LTGRAY,
            android.graphics.Color.DKGRAY,
            android.graphics.Color.parseColor("#FF6600"), // Orange
            android.graphics.Color.parseColor("#9900CC"), // Purple
            android.graphics.Color.parseColor("#FF1493"), // Deep Pink
            android.graphics.Color.parseColor("#00FF7F"), // Spring Green
            android.graphics.Color.parseColor("#FFD700")  // Gold
        )
        
        val colorNames = arrayOf(
            "Trắng", "Đen", "Đỏ", "Xanh lá", "Xanh dương", "Vàng",
            "Xanh lơ", "Tím hồng", "Xám", "Xám nhạt", "Xám đậm",
            "Cam", "Tím", "Hồng đậm", "Xanh lá nhạt", "Vàng kim"
        )
        
        AlertDialog.Builder(this)
            .setTitle(title)
            .setItems(colorNames) { _, which ->
                onColorSelected(colors[which])
            }
            .setNegativeButton("Hủy", null)
            .show()
    }
}


