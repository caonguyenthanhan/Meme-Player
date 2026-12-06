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
import android.content.ClipboardManager
import android.content.ClipData
import android.content.ContentUris
import android.content.ActivityNotFoundException
import android.content.Intent
import androidx.activity.result.contract.ActivityResultContracts
import android.database.Cursor
import android.provider.MediaStore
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
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.TextureView
import android.content.ContentValues
import androidx.media3.common.Player
import androidx.media3.exoplayer.SeekParameters
import androidx.core.content.ContextCompat
import com.example.memeplayer.ui.PlayerHudHelper
import com.example.memeplayer.transcript.TranscriptAdapter
import com.example.memeplayer.transcript.TranscriptHelper
import com.example.memeplayer.moment.SavedMoment
import com.example.memeplayer.moment.SavedMomentRepository
import com.example.memeplayer.moment.TimelineMarkersOverlay
import com.example.memeplayer.moment.SavedMomentsAdapter
import android.media.MediaMetadataRetriever
import com.example.memeplayer.memegrid.MemeGridHelper
import com.example.memeplayer.memegrid.MemeGridComposer
import com.example.memeplayer.memegrid.MemeGridLayout
import com.example.memeplayer.memegrid.MemeAnnotation
import com.example.memeplayer.memegrid.DrawingTool
import com.example.memeplayer.memegrid.MemeDrawingOverlayView
import java.util.UUID
import androidx.recyclerview.widget.RecyclerView
import android.text.Editable
import android.text.TextWatcher
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.google.android.material.floatingactionbutton.FloatingActionButton
import android.graphics.drawable.ColorDrawable
import android.widget.PopupWindow
import com.example.memeplayer.DefaultSubtitlePreferencesService.DefaultSubtitleSettings
import com.example.memeplayer.core_lib.preview.PreviewBitmapResult
import com.example.memeplayer.core_lib.preview.TimelinePreviewController
import com.example.memeplayer.adapters.PlayerQueueAdapter
import com.example.memeplayer.core_lib.playlist.PlayerPlaylistEntry
import com.example.memeplayer.core_lib.playlist.PlayerPlaylistResolver
import com.example.memeplayer.core_lib.playlist.PlayerPlaylistSession
import com.example.memeplayer.core_lib.playback.PlaybackModePreferences
import com.example.memeplayer.core_lib.media.VideoDeleteFlowController
import com.example.memeplayer.core_lib.media.VideoDeleteTarget
import com.example.memeplayer.playback.BackgroundPlaybackSnapshot
import com.example.memeplayer.playback.PlaybackService
import com.example.memeplayer.player.PlayerGestureRootLayout
import com.example.memeplayer.player.PlaybackSpeedBottomSheetController
import com.example.memeplayer.core_lib.streaming.StreamCacheFactory
import com.example.memeplayer.core_lib.streaming.StreamHistoryService
import com.example.memeplayer.core_lib.streaming.StreamUrlValidator
import com.example.memeplayer.core_lib.subtitle.StrokeSubtitleTextView
import com.example.memeplayer.core_lib.subtitle.SubtitleFileLoader
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import android.util.Log

class VideoPlayerActivity : AppCompatActivity() {
    private var playbackErrorRetryCount = 0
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
    
    private lateinit var scaleGestureDetector: ScaleGestureDetector
    private val holdSpeedController = com.example.memeplayer.player.HoldSpeedController()
    private val seekHistoryTracker = com.example.memeplayer.player.SeekHistoryTracker()
    private val discoverySessionManager by lazy { com.example.memeplayer.core_lib.discovery.DiscoverySessionManager(this) }
    private var discoverySourceKey: String? = null
    private var discoverySeenCount: Int = 0
    private var discoveryTotalCount: Int = 0
    private var pendingRandomStartPosition: Boolean = false
    private var isMinimalExplorerMode: Boolean = false
    private var isPrecisionToolsVisible: Boolean = false
    private var isHoldingCenterZone: Boolean = false
    private val centerHoldRunnable = Runnable {
        if (isHoldingCenterZone && !isScreenLocked && !isGifMode) {
            val p = player ?: return@Runnable
            val result = holdSpeedController.beginHold(speed) ?: return@Runnable
            applyPlaybackParameters(result.second, p)
            val label = when (result.first) {
                com.example.memeplayer.player.HoldSpeedController.HoldMode.HOLD_TO_SLOW ->
                    "🐢 Hold to Slow • 1x"
                com.example.memeplayer.player.HoldSpeedController.HoldMode.HOLD_TO_BOOST ->
                    "⚡ 2.5x Boost"
                else -> ""
            }
            if (label.isNotEmpty()) playerHudHelper?.show(label, 3000L)
        }
    }
    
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
    private lateinit var btnPinControls: ImageButton
    private lateinit var screenLockOverlay: View
    private lateinit var screenLockButton: ImageButton
    private lateinit var screenLockHint: TextView
    private var shouldResumePlaybackOnSwitch: Boolean = true
    private var isScreenLocked: Boolean = false
    private var isControlsPinned: Boolean = false
    private var preservePitchEnabled: Boolean = true
    private var isGifMode: Boolean = false
    private var isPlaybackPipelineInitialized: Boolean = false
    private var subtitleLoopRunnable: Runnable? = null
    private var timelineUpdateRunnable: Runnable? = null
    private var lastScreenLockTapAt: Long = 0L
    private var audioOnlyModeEnabled: Boolean = false
    private var pendingRestorePositionMs: Long? = null
    private var playlistResolveJob: kotlinx.coroutines.Job? = null
    private var subtitleLoadJob: kotlinx.coroutines.Job? = null
    private var currentAnnotationDialog: android.app.Dialog? = null
    private var isDeleteConsentPending: Boolean = false
    private var wasMultiTouch: Boolean = false
    private var activeMoreMenuPopup: PopupWindow? = null
    private lateinit var deleteFlowController: VideoDeleteFlowController
    private val deleteConsentLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (::deleteFlowController.isInitialized) {
            deleteFlowController.onConsentResult(result.resultCode)
        }
    }
    private val hideBrightnessRunnable = Runnable {
        findViewById<View>(R.id.brightness_indicator)?.visibility = View.GONE
    }
    private val hideVolumeRunnable = Runnable {
        findViewById<View>(R.id.volume_indicator)?.visibility = View.GONE
    }
    
    // Feature Infrastructure & State
    private var playerHudHelper: PlayerHudHelper? = null
    private var loopPointA: Long? = null
    private var loopPointB: Long? = null
    private var isLoopActive: Boolean = false
    private lateinit var momentRepository: SavedMomentRepository
    private var timelineMarkersOverlay: TimelineMarkersOverlay? = null
    private var currentMomentsDialog: BottomSheetDialog? = null
    private var currentMemeGridDialog: BottomSheetDialog? = null
    private var currentMemeGridLayout: MemeGridLayout = MemeGridLayout.HORIZONTAL_3
    private val rawFrameBitmaps: Array<Bitmap?> = arrayOfNulls(4)
    private val memeGridFrames: Array<Bitmap?> = arrayOfNulls(4)
    private val frameAnnotations: Array<List<MemeAnnotation>> = Array(4) { emptyList() }
    private var currentMemeGridPreviewBitmap: Bitmap? = null
    private var originalPlaybackSpeed: Float = 1.0f
    private var isSpeedBoosted: Boolean = false
    private var isHoldingBoostKey: Boolean = false
    private var isCapturingSnapshot: Boolean = false
    private val boostPendingRunnable = Runnable {
        if (isHoldingBoostKey && !holdSpeedController.isActive()) {
            val p = player
            if (p != null) {
                val result = holdSpeedController.beginHold(speed, forceBoost = true)
                if (result != null) {
                    originalPlaybackSpeed = holdSpeedController.savedSpeed ?: speed
                    applyPlaybackParameters(result.second, p)
                    isSpeedBoosted = true
                    playerHudHelper?.show("⚡ 2.5x Boost", 3000L)
                }
            }
        }
    }

    // PiP mode & Discovery constants
    companion object {
        private const val ACTION_REWIND = "com.example.memeplayer.REWIND"
        private const val ACTION_PLAY_PAUSE = "com.example.memeplayer.PLAY_PAUSE"
        private const val ACTION_FORWARD = "com.example.memeplayer.FORWARD"
        private const val PLAYLIST_PREFS_NAME = "player_playlist"
        private const val PLAYLIST_AUTOPLAY_KEY = "playlist_autoplay"
        const val EXTRA_DISCOVERY_SOURCE_KEY = "extra_discovery_source_key"
        const val EXTRA_DISCOVERY_TOTAL_COUNT = "extra_discovery_total_count"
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
                    setupPipMode()
                }
                ACTION_FORWARD -> seekBy(10_000)
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        playbackStartTimeMs = System.currentTimeMillis()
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
                                val playIntent = Intent(this@VideoPlayerActivity, VideoPlayerActivity::class.java).apply {
                                    this.action = Intent.ACTION_VIEW
                                    this.data = uri
                                }
                                setIntent(playIntent)
                                recreate()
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
            } else {
                data = extractIncomingMediaUri(intent)
            }
        }

        val coldRestoreSnapshot = if (data == null) PlaybackService.getLatestSnapshot() else null
        if (data == null && coldRestoreSnapshot != null) {
            data = Uri.parse(coldRestoreSnapshot.uriString)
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
        isControlsPinned = playbackModePreferences.isControlsPinned()
        preservePitchEnabled = playbackModePreferences.isPreservePitchEnabled()
        deleteFlowController = VideoDeleteFlowController(
            context = this,
            scope = lifecycleScope,
            consentLauncher = deleteConsentLauncher,
            onDeleted = { target ->
                isDeleteConsentPending = false
                handleCurrentVideoDeleted(target)
            },
            onCancelled = {
                isDeleteConsentPending = false
            }
        )
        deleteFlowController.restoreState(savedInstanceState)
        playlistAutoplayEnabled = loadPlaylistAutoplayPreference()
        currentVideoUri = data
        currentVideoName = coldRestoreSnapshot?.title?.takeIf { it.isNotBlank() }
            ?: (data.lastPathSegment?.substringAfterLast('/') ?: "Video")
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
        // Display video title - will sync with controls visibility
        val videoTitle = findViewById<TextView>(R.id.video_title)
        val displayName = currentVideoName.substringBeforeLast('.').replace('_', ' ')
        videoTitle.text = displayName

        discoverySourceKey = intent.getStringExtra(EXTRA_DISCOVERY_SOURCE_KEY)
        discoveryTotalCount = intent.getIntExtra(EXTRA_DISCOVERY_TOTAL_COUNT, 0)
        isMinimalExplorerMode = playbackModePreferences.isMinimalExplorerEnabled()
        if (coldRestoreSnapshot == null && playbackModePreferences.isRememberSpeedEnabled()) {
            speed = playbackModePreferences.getLastPlaybackSpeed()
        }
        if (!discoverySourceKey.isNullOrBlank()) {
            val prog = discoverySessionManager.markExplored(discoverySourceKey!!, data.toString(), discoveryTotalCount)
            discoverySeenCount = prog.seenCount
            discoveryTotalCount = prog.totalCount
            pendingRandomStartPosition = playbackModePreferences.isRandomStartPositionEnabled()
        }

        if (coldRestoreSnapshot != null) {
            PlaybackService.requestStop(this)
            applyBackgroundSnapshot(coldRestoreSnapshot)
        }

        initializePlayer(data)

        // Load saved subtitle settings for this video
        loadSavedSubtitleSettings()

        val initialUri = data
        val hasExplicitPlaylist = !intent.getStringExtra(PlayerPlaylistResolver.EXTRA_PLAYLIST_JSON).isNullOrBlank()
        playlistResolveJob?.cancel()
        playlistResolveJob = lifecycleScope.launch(Dispatchers.IO) {
            val resolvedSession = if (!hasExplicitPlaylist && coldRestoreSnapshot != null && coldRestoreSnapshot.playlistUriStrings.isNotEmpty()) {
                val entries = coldRestoreSnapshot.playlistUriStrings.mapIndexed { idx, uriStr ->
                    PlayerPlaylistEntry(
                        id = uriStr,
                        uriString = uriStr,
                        title = coldRestoreSnapshot.playlistTitles.getOrElse(idx) {
                            Uri.parse(uriStr).lastPathSegment?.substringAfterLast('/') ?: "Video"
                        }
                    )
                }
                val safeIdx = entries.indexOfFirst { it.uriString == initialUri.toString() }
                    .takeIf { it >= 0 }
                    ?: coldRestoreSnapshot.playlistCurrentIndex.coerceIn(0, entries.lastIndex)
                PlayerPlaylistSession(
                    title = coldRestoreSnapshot.title,
                    items = entries,
                    currentIndex = safeIdx,
                    autoplayEnabled = playlistAutoplayEnabled
                )
            } else {
                PlayerPlaylistResolver(this@VideoPlayerActivity).resolve(intent, initialUri, playlistAutoplayEnabled)
            }
            withContext(Dispatchers.Main) {
                if (isFinishing || isDestroyed || currentVideoUri != initialUri) return@withContext
                currentPlaylistSession = resolvedSession
                if (::playerQueueAdapter.isInitialized) {
                    playerQueueAdapter.updateData(resolvedSession?.items.orEmpty(), currentVideoUri?.toString())
                    bindPlaylistPanel()
                }
            }
        }

        // New UI: back button
        findViewById<ImageButton>(R.id.btn_back).setOnClickListener { finish() }

        // Video meta (resolution & discovery progress)
        updateVideoMetaLabel()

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
        btnPinControls = findViewById(R.id.btn_pin_controls)
        screenLockOverlay = findViewById(R.id.screen_lock_overlay)
        screenLockButton = findViewById(R.id.btn_screen_lock)
        screenLockHint = findViewById(R.id.text_screen_lock_hint)

        updatePinControlsButton()
        btnPinControls.setOnClickListener {
            togglePinControls()
        }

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

        // Initialize HUD Helper
        findViewById<TextView>(R.id.player_hud_text)?.let { hudTextView ->
            playerHudHelper = PlayerHudHelper(hudTextView)
        }

        momentRepository = SavedMomentRepository(this)
        timelineMarkersOverlay = findViewById(R.id.timeline_markers_overlay)
        timelineMarkersOverlay?.onMarkerClick = { moment ->
            restoreMomentLoop(moment)
        }
        timeline.post {
            timelineMarkersOverlay?.setPadding(timeline.paddingLeft, 0, timeline.paddingRight, 0)
        }
        reloadMomentsForCurrentVideo()

        val subtitleText = findViewById<TextView>(R.id.subtitle_text)
        subtitleText.setOnClickListener {
            val p = player ?: return@setOnClickListener
            val idx = currentSubtitleIndex
            if (idx in subtitleMap.indices) {
                val cue = subtitleMap[idx]
                val cueStart = (cue.first + subtitleDelayMs).coerceAtLeast(0L)
                p.seekTo(cueStart)
                playerHudHelper?.show("⏪ Phụ đề [${formatDurationLabel(cueStart)}]")
            }
        }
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
        
        // Initialize zoom gesture detector and full-height gesture root/surface
        val audioManager = getSystemService(AUDIO_SERVICE) as AudioManager
        val gestureLayer = findViewById<View>(R.id.player_gesture_layer)
        val playerRoot = findViewById<PlayerGestureRootLayout>(R.id.player_root)
        val customGestureListener = PlayerGestureListener(
            activity = this,
            gestureSurface = gestureLayer,
            zoomTargetView = playerView,
            audioManager = audioManager,
            isBrightnessEnabled = { videoEnhancerEnabled },
            isVolumeEnabled = { audioEnhancerEnabled },
            onSeek = { ms -> seekBy(ms) },
            onToggleControls = { toggleControlsVisibility() },
            onBrightnessChanged = { percentage ->
                brightnessText.text = "$percentage%"
                brightnessIndicator.visibility = View.VISIBLE
                uiHandler.removeCallbacks(hideBrightnessRunnable)
                uiHandler.postDelayed(hideBrightnessRunnable, 1000L)
            },
            onVolumeChanged = { percentage ->
                volumeText.text = "$percentage%"
                volumeIndicator.visibility = View.VISIBLE
                uiHandler.removeCallbacks(hideVolumeRunnable)
                uiHandler.postDelayed(hideVolumeRunnable, 1000L)
            }
        )

        scaleGestureDetector = ScaleGestureDetector(this, customGestureListener)
        val gestureDetector = GestureDetector(this, customGestureListener)

        var longPressActive = false
        var longPressDir = 0
        var longPressRecordedUndo = false
        val longPressRunnable = object : Runnable {
            override fun run() {
                if (longPressActive) {
                    if (!longPressRecordedUndo) {
                        val cur = player?.currentPosition ?: 0L
                        seekHistoryTracker.recordSeek(cur, cur + (longPressDir * 3_000L))
                        longPressRecordedUndo = true
                    }
                    seekBy((longPressDir * 3_000).toLong(), recordUndo = false)
                    uiHandler.postDelayed(this, 150)
                }
            }
        }

        playerRoot.isGestureEnabled = { !isScreenLocked && !isGifMode }
        playerRoot.isLeftVerticalEnabled = { videoEnhancerEnabled }
        playerRoot.isRightVerticalEnabled = { audioEnhancerEnabled }
        playerRoot.excludedViewIds = listOf(
            R.id.seek_timeline,
            R.id.timeline_markers_overlay,
            R.id.playlist_panel,
            R.id.snapshot_action_banner,
            R.id.screen_lock_container
        )
        playerRoot.onVerticalGestureStart = { ev ->
            customGestureListener.onTouchDown(ev)
        }
        playerRoot.onVerticalGestureMove = { ev ->
            longPressActive = false
            uiHandler.removeCallbacks(longPressRunnable)
            cancelHoldSpeedOverride(restoreSpeed = true)
            customGestureListener.onVerticalMove(ev)
        }
        playerRoot.onVerticalGestureEnd = {
            longPressActive = false
            uiHandler.removeCallbacks(longPressRunnable)
            cancelHoldSpeedOverride(restoreSpeed = true)
            customGestureListener.onTouchEnd()
        }
        playerRoot.onPointerReanchor = { rx, ry ->
            customGestureListener.onTouchDownAt(rx, ry)
        }

        val holdTouchSlop = android.view.ViewConfiguration.get(this).scaledTouchSlop
        var downGestureX = 0f
        var downGestureY = 0f

        gestureLayer.setOnTouchListener { _, event ->
            if (isScreenLocked || isGifMode) {
                return@setOnTouchListener false
            }
            scaleGestureDetector.onTouchEvent(event)

            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    wasMultiTouch = false
                    downGestureX = event.x
                    downGestureY = event.y
                    customGestureListener.onTouchDown(event)
                    if (com.example.memeplayer.player.HoldSpeedController.isCenterHoldZone(event.x, gestureLayer.width)) {
                        isHoldingCenterZone = true
                        longPressActive = false
                        uiHandler.removeCallbacks(longPressRunnable)
                        uiHandler.removeCallbacks(centerHoldRunnable)
                        uiHandler.postDelayed(centerHoldRunnable, 250L)
                    } else {
                        isHoldingCenterZone = false
                        longPressActive = true
                        longPressRecordedUndo = false
                        longPressDir = if (event.x < gestureLayer.width / 2f) -1 else 1
                        uiHandler.postDelayed(longPressRunnable, 600)
                    }
                }
                MotionEvent.ACTION_POINTER_DOWN -> {
                    wasMultiTouch = true
                    longPressActive = false
                    uiHandler.removeCallbacks(longPressRunnable)
                    cancelHoldSpeedOverride(restoreSpeed = true)
                    customGestureListener.onTouchEnd()
                }
                MotionEvent.ACTION_POINTER_UP -> {
                    if (event.pointerCount <= 2) {
                        val remaining = if (event.actionIndex == 0) 1 else 0
                        if (remaining < event.pointerCount) {
                            customGestureListener.onTouchDownAt(event.getX(remaining), event.getY(remaining))
                        }
                    }
                }
                MotionEvent.ACTION_MOVE -> {
                    val movedEnough = kotlin.math.abs(event.x - downGestureX) > holdTouchSlop ||
                        kotlin.math.abs(event.y - downGestureY) > holdTouchSlop
                    if (movedEnough) {
                        cancelHoldSpeedOverride(restoreSpeed = true)
                        longPressActive = false
                        uiHandler.removeCallbacks(longPressRunnable)
                    }
                    if (!scaleGestureDetector.isInProgress && !wasMultiTouch && event.pointerCount == 1 && !holdSpeedController.isActive()) {
                        customGestureListener.onTouchMove(event)
                    }
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                    val wasHoldActive = holdSpeedController.isActive()
                    wasMultiTouch = false
                    longPressActive = false
                    uiHandler.removeCallbacks(longPressRunnable)
                    cancelHoldSpeedOverride(restoreSpeed = true)
                    customGestureListener.onTouchEnd()
                    if (wasHoldActive) {
                        val cancelEv = MotionEvent.obtain(event).apply { setAction(MotionEvent.ACTION_CANCEL) }
                        gestureDetector.onTouchEvent(cancelEv)
                        cancelEv.recycle()
                        return@setOnTouchListener true
                    }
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
                    btnPlayPause.setImageDrawable(ContextCompat.getDrawable(this, R.drawable.ic_player_play))
                } else {
                    p.play()
                    btnPlayPause.setImageDrawable(ContextCompat.getDrawable(this, R.drawable.ic_player_pause))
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

        val speedTriggerBtn = findViewById<com.google.android.material.button.MaterialButton>(R.id.btn_speed_trigger)
        playbackSpeedController = PlaybackSpeedBottomSheetController(
            activity = this,
            triggerButton = speedTriggerBtn,
            initialSpeed = speed,
            initialPreservePitch = preservePitchEnabled,
            onApplySpeed = { newSpeed ->
                speed = newSpeed.coerceIn(0.5f, 16.0f)
                playbackModePreferences.setLastPlaybackSpeed(speed)
                if (kotlin.math.abs(speed - 1.0f) > 0.01f) {
                    playbackModePreferences.setQuickSpeedB(speed)
                }
                applyPlaybackParameters(speed)
            },
            onTogglePreservePitch = { enabled ->
                preservePitchEnabled = enabled
                playbackModePreferences.setPreservePitchEnabled(enabled)
                applyPlaybackParameters(if (isSpeedBoosted) 2.5f else speed)
            },
            onUserInteraction = { resetAutoHideTimer() },
        )
        playbackSpeedController.bind()
        playbackSpeedController.updateSpeed(speed)
        playbackSpeedController.updatePreservePitch(preservePitchEnabled)
        speedTriggerBtn.setOnLongClickListener {
            toggleQuickSpeed()
            resetAutoHideTimer()
            true
        }

        bindPrecisionToolsBar()
        bindMinimalExplorerBar()
        applyExplorerModeUi()

        fun handlePickedSubtitle(uri: Uri) {
            loadSubtitleAsync(uri, showToast = true)
        }

        val pickSubtitle = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) handlePickedSubtitle(uri)
        }

        val pickSubtitleFallback = registerForActivityResult(ActivityResultContracts.GetContent()) { uri ->
            if (uri != null) handlePickedSubtitle(uri)
        }

        btnMore.setOnClickListener { anchor ->
            showPlayerMoreMenu(anchor, pickSubtitle, pickSubtitleFallback)
            resetAutoHideTimer()
        }

        // Render & timeline loops are lifecycle-managed so background handoff or destroy never stops/leaks them
        startPlayerUiLoops()

        var scrubStartPosMs = 0L
        timeline.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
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
                scrubStartPosMs = player?.currentPosition ?: 0L
                pendingSeekPositionMs = scrubStartPosMs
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
                    seekHistoryTracker.recordSeek(scrubStartPosMs, targetPosition)
                    player?.setSeekParameters(SeekParameters.DEFAULT)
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

        isPlaybackPipelineInitialized = true
    }

    override fun dispatchKeyEvent(event: android.view.KeyEvent): Boolean {
        if (!isPlaybackPipelineInitialized || isGifMode || isScreenLocked) {
            return super.dispatchKeyEvent(event)
        }
        if (currentFocus is android.widget.EditText) {
            return super.dispatchKeyEvent(event)
        }
        val isActionDown = event.action == android.view.KeyEvent.ACTION_DOWN
        val isActionUp = event.action == android.view.KeyEvent.ACTION_UP
        val isFirstDown = isActionDown && event.repeatCount == 0

        when (event.keyCode) {
            android.view.KeyEvent.KEYCODE_P -> if (isFirstDown) { enterPipMode(); return true }
            android.view.KeyEvent.KEYCODE_SPACE -> if (isFirstDown) {
                player?.let { p -> if (p.isPlaying) p.pause() else p.play() }
                return true
            }
            android.view.KeyEvent.KEYCODE_PERIOD -> if (isFirstDown) { stepFrame(forward = true); return true }
            android.view.KeyEvent.KEYCODE_COMMA -> if (isFirstDown) { stepFrame(forward = false); return true }
            android.view.KeyEvent.KEYCODE_LEFT_BRACKET -> if (isFirstDown) {
                when {
                    event.isAltPressed -> adjustSubtitleDelay(-100L)
                    event.isCtrlPressed -> promptSaveActiveMoment()
                    else -> setLoopPointA()
                }
                return true
            }
            android.view.KeyEvent.KEYCODE_RIGHT_BRACKET -> if (isFirstDown) {
                if (event.isAltPressed) adjustSubtitleDelay(100L) else setLoopPointB()
                return true
            }
            android.view.KeyEvent.KEYCODE_BACKSLASH -> if (isFirstDown) { clearLoop(); return true }
            android.view.KeyEvent.KEYCODE_L -> {
                if (isFirstDown) {
                    isHoldingBoostKey = true
                    uiHandler.postDelayed(boostPendingRunnable, 250L)
                    return true
                } else if (isActionDown) {
                    return true
                } else if (isActionUp) {
                    isHoldingBoostKey = false
                    uiHandler.removeCallbacks(boostPendingRunnable)
                    cancelHoldSpeedOverride(restoreSpeed = true)
                    return true
                }
            }
            android.view.KeyEvent.KEYCODE_S -> if (isFirstDown) {
                if (event.isShiftPressed) showMemeGridComposerDialog() else captureFrameSnapshot()
                return true
            }
            android.view.KeyEvent.KEYCODE_T -> if (isFirstDown) { showTranscriptDrawer(); return true }
            android.view.KeyEvent.KEYCODE_M -> if (isFirstDown) { promptSaveActiveMoment(); return true }
            android.view.KeyEvent.KEYCODE_Q -> if (isFirstDown) { toggleQuickSpeed(); return true }
            android.view.KeyEvent.KEYCODE_Z -> if (isFirstDown) { undoLastSeek(); return true }
            android.view.KeyEvent.KEYCODE_R -> if (isFirstDown) { jumpToRandomPosition(); return true }
            android.view.KeyEvent.KEYCODE_E -> if (isFirstDown) { toggleMinimalExplorerMode(); return true }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun seekBy(ms: Long, recordUndo: Boolean = true) {
        player?.let { p ->
            val pos = p.currentPosition
            val dur = p.duration
            val target = if (dur > 0) (pos + ms).coerceIn(0L, dur) else (pos + ms).coerceAtLeast(0L)
            if (recordUndo) {
                seekHistoryTracker.recordSeek(pos, target)
            }
            p.setSeekParameters(SeekParameters.DEFAULT)
            p.seekTo(target)
        }
    }

    private fun undoLastSeek() {
        val p = player ?: return
        val prev = seekHistoryTracker.popUndoPosition()
        if (prev == null) {
            playerHudHelper?.show("Không có vị trí trước để hoàn tác")
            return
        }
        p.setSeekParameters(SeekParameters.DEFAULT)
        p.seekTo(prev)
        playerHudHelper?.show("↩ Seek Undo [${formatDurationLabel(prev)}]")
    }

    private fun jumpToRandomPosition(fromStart: Boolean = false) {
        val p = player ?: return
        val dur = p.duration
        val current = if (fromStart) 0L else p.currentPosition
        val target = com.example.memeplayer.core_lib.discovery.RandomPositionCalculator
            .computeRandomPosition(dur, current)
        if (target <= 0L) {
            if (!fromStart) playerHudHelper?.show("Video quá ngắn để nhảy ngẫu nhiên")
            return
        }
        seekHistoryTracker.recordSeek(current, target)
        p.setSeekParameters(SeekParameters.DEFAULT)
        p.seekTo(target)
        val prefix = if (fromStart) "🎲 Random Start" else "🎲 Random Jump"
        playerHudHelper?.show("$prefix [${formatDurationLabel(target)}]")
    }

    private fun toggleQuickSpeed() {
        val speedA = playbackModePreferences.getQuickSpeedA()
        val speedB = playbackModePreferences.getQuickSpeedB().takeIf { kotlin.math.abs(it - speedA) > 0.01f } ?: 2.0f
        val next = com.example.memeplayer.player.HoldSpeedController.toggleQuickSpeed(speed, speedA, speedB)
        speed = next
        playbackModePreferences.setLastPlaybackSpeed(speed)
        applyPlaybackParameters(speed)
        if (::playbackSpeedController.isInitialized) {
            playbackSpeedController.updateSpeed(speed)
        }
        val label = if (speed % 1f == 0f) String.format(Locale.US, "%.0fx", speed) else String.format(Locale.US, "%.2fx", speed)
        playerHudHelper?.show("⚡ Speed: $label")
    }

    private fun cancelHoldSpeedOverride(restoreSpeed: Boolean) {
        isHoldingCenterZone = false
        isHoldingBoostKey = false
        uiHandler.removeCallbacks(centerHoldRunnable)
        uiHandler.removeCallbacks(boostPendingRunnable)
        val restore = holdSpeedController.endHold()
        isSpeedBoosted = false
        if (restoreSpeed && restore != null) {
            speed = restore
            applyPlaybackParameters(restore)
            val label = if (restore % 1f == 0f) String.format(Locale.US, "%.0fx", restore) else String.format(Locale.US, "%.2fx", restore)
            playerHudHelper?.show("Speed: $label", 900L)
        }
    }

    private fun toggleMinimalExplorerMode() {
        isMinimalExplorerMode = !isMinimalExplorerMode
        playbackModePreferences.setMinimalExplorerEnabled(isMinimalExplorerMode)
        applyExplorerModeUi()
        playerHudHelper?.show(if (isMinimalExplorerMode) "Minimal Explorer Mode" else "Standard Controls")
    }

    private fun applyExplorerModeUi() {
        // Core capabilities (Play/Pause, 6 seek buttons ±10s/±1m/±10m, Timeline, Speed) stay VISIBLE in Minimal Explorer Mode.
        findViewById<View>(R.id.quick_seek_card)?.visibility = View.VISIBLE
        findViewById<View>(R.id.minimal_explorer_bar)?.visibility = if (isMinimalExplorerMode) View.VISIBLE else View.GONE

        val secondaryVis = if (isMinimalExplorerMode) View.GONE else View.VISIBLE
        findViewById<View>(R.id.btn_pin_controls)?.visibility = secondaryVis
        findViewById<View>(R.id.btn_playlist)?.visibility = secondaryVis
        findViewById<View>(R.id.btn_previous)?.visibility = secondaryVis
        findViewById<View>(R.id.btn_next)?.visibility = secondaryVis
        findViewById<View>(R.id.timeline_markers_overlay)?.visibility = secondaryVis
        if (!isScreenLocked) {
            findViewById<View>(R.id.screen_lock_container)?.visibility = secondaryVis
        }
        if (isMinimalExplorerMode) {
            findViewById<View>(R.id.playlist_panel)?.visibility = View.GONE
            if (isPrecisionToolsVisible) {
                togglePrecisionToolsBar(false)
            }
        }
    }

    private fun togglePrecisionToolsBar(show: Boolean = !isPrecisionToolsVisible) {
        isPrecisionToolsVisible = show
        findViewById<View>(R.id.precision_tools_bar)?.visibility = if (show) View.VISIBLE else View.GONE
    }

    private fun bindPrecisionToolsBar() {
        findViewById<View>(R.id.btn_tool_loop_a)?.setOnClickListener { setLoopPointA(); resetAutoHideTimer() }
        findViewById<View>(R.id.btn_tool_loop_b)?.setOnClickListener { setLoopPointB(); resetAutoHideTimer() }
        findViewById<View>(R.id.btn_tool_loop_clear)?.setOnClickListener { clearLoop(); resetAutoHideTimer() }
        findViewById<View>(R.id.btn_tool_frame_back)?.setOnClickListener { stepFrame(forward = false); resetAutoHideTimer() }
        findViewById<View>(R.id.btn_tool_frame_fwd)?.setOnClickListener { stepFrame(forward = true); resetAutoHideTimer() }
        findViewById<View>(R.id.btn_tool_snapshot)?.setOnClickListener { captureFrameSnapshot(); resetAutoHideTimer() }
        findViewById<View>(R.id.btn_tool_undo_seek)?.setOnClickListener { undoLastSeek(); resetAutoHideTimer() }
        findViewById<View>(R.id.btn_tool_close)?.setOnClickListener { togglePrecisionToolsBar(false); resetAutoHideTimer() }
        findViewById<View>(R.id.btn_tool_boost)?.setOnTouchListener { v, ev ->
            when (ev.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    cancelAutoHide()
                    val p = player
                    if (p != null) {
                        val res = holdSpeedController.beginHold(speed, forceBoost = true)
                        if (res != null) {
                            applyPlaybackParameters(res.second, p)
                            isSpeedBoosted = true
                            playerHudHelper?.show("⚡ 2.5x Boost", 3000L)
                        }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    cancelHoldSpeedOverride(restoreSpeed = true)
                    resetAutoHideTimer()
                    v.performClick()
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    cancelHoldSpeedOverride(restoreSpeed = true)
                    resetAutoHideTimer()
                    true
                }
                else -> false
            }
        }
    }

    private fun bindMinimalExplorerBar() {
        findViewById<View>(R.id.btn_min_random)?.setOnClickListener { playNextRandomDiscoveryVideo(); resetAutoHideTimer() }
        findViewById<View>(R.id.btn_min_random_pos)?.setOnClickListener { jumpToRandomPosition(); resetAutoHideTimer() }
        findViewById<View>(R.id.btn_min_undo)?.setOnClickListener { undoLastSeek(); resetAutoHideTimer() }
        findViewById<View>(R.id.btn_min_exit)?.setOnClickListener { toggleMinimalExplorerMode(); resetAutoHideTimer() }
    }

    private fun playNextRandomDiscoveryVideo() {
        val currentKey = discoverySourceKey
        if (!currentKey.isNullOrBlank() && !currentKey.startsWith("session:")) {
            playNextVideo()
            return
        }
        val session = currentPlaylistSession
        if (session != null && session.items.size > 1) {
            val pool = session.items.map { it.uriString }
            val key = currentKey?.takeIf { it.startsWith("session:") } ?: "session:${session.title}"
            val (queue, _) = discoverySessionManager.buildSmartRandomQueue(key, pool)
            val currentStr = currentVideoUri?.toString()
            val candidate = queue.firstOrNull { it != currentStr } ?: queue.firstOrNull()
            if (candidate != null) {
                discoverySourceKey = key
                discoveryTotalCount = pool.size
                switchToVideo(Uri.parse(candidate))
                return
            }
        }
        playNextVideo()
    }

    private fun updateVideoMetaLabel() {
        val videoMeta = findViewById<TextView>(R.id.video_meta) ?: return
        val parts = mutableListOf<String>()
        val vf = player?.videoFormat
        if (vf != null && vf.width > 0 && vf.height > 0) {
            parts.add("${vf.width}x${vf.height}")
        }
        val key = discoverySourceKey
        if (!key.isNullOrBlank() && discoveryTotalCount > 0) {
            val seen = discoverySeenCount.coerceIn(0, discoveryTotalCount)
            parts.add("Discovery $seen/$discoveryTotalCount")
        }
        videoMeta.text = parts.joinToString(" • ")
    }
    
    private fun toggleControlsVisibility() {
        if (isScreenLocked) return
        val controlsContainer = findViewById<View>(R.id.controls_container)
        if (isControlsPinned) {
            if (controlsContainer.visibility != View.VISIBLE || controlsContainer.alpha < 0.99f) {
                showControlsWithoutTimer()
            } else {
                playerHudHelper?.show(getString(R.string.player_panel_pinned), 900L)
            }
            return
        }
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
        if (isScreenLocked || isControlsPinned) {
            cancelAutoHide()
            return
        }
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
        if (isScreenLocked || isControlsPinned) {
            cancelAutoHide()
            return
        }
        val controlsContainer = findViewById<View>(R.id.controls_container)
        if (controlsContainer.visibility == View.VISIBLE) {
            scheduleAutoHide()
        }
    }

    private fun lockScreen() {
        isScreenLocked = true
        activeMoreMenuPopup?.dismiss()
        activeMoreMenuPopup = null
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
        val builder = ExoPlayer.Builder(this)
        if (StreamUrlValidator.isNetworkUri(videoUri)) {
            builder.setMediaSourceFactory(
                DefaultMediaSourceFactory(StreamCacheFactory.createCachingDataSourceFactory(this))
            )
        }
        player = builder.build()
            .also { exoPlayer ->
            playerView.player = exoPlayer
            playerView.setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING)
            val savedPosition = pendingRestorePositionMs ?: historyService.getPlaybackPosition(videoUri)
            pendingRestorePositionMs = null
            val item = MediaItem.fromUri(videoUri)
            
            if (savedPosition > 0) {
                exoPlayer.setMediaItem(item, savedPosition)
            } else {
                exoPlayer.setMediaItem(item)
            }
            
            applyPlaybackParameters(speed, exoPlayer)
            exoPlayer.prepare()
            
            exoPlayer.playWhenReady = shouldResumePlaybackOnSwitch
            if (shouldResumePlaybackOnSwitch) {
                exoPlayer.play()
            }
            applyAudioOnlyMode(exoPlayer)
            
            // Add listener for video completion and play state changes
            exoPlayer.addListener(object : Player.Listener {
                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_READY) {
                        Log.d("PlayerFormat", "video=${exoPlayer.videoFormat?.sampleMimeType} audio=${exoPlayer.audioFormat?.sampleMimeType}")
                        playbackErrorRetryCount = 0
                        bindPreviewIfNeeded()
                        updateVideoMetaLabel()
                        if (pendingRandomStartPosition) {
                            pendingRandomStartPosition = false
                            jumpToRandomPosition(fromStart = true)
                        }
                    }
                    if (playbackState == Player.STATE_ENDED) {
                        currentVideoUri?.let { uri ->
                            val dur = exoPlayer.duration
                            if (dur > 0) {
                                historyService.savePlaybackPosition(uri, currentVideoName, 0L, dur)
                            }
                        }
                        showVideoEndDialog()
                    }
                }
                
                override fun onIsPlayingChanged(isPlaying: Boolean) {
                    val btnPlayPause = findViewById<FloatingActionButton>(R.id.btn_play_pause)
                    val iconRes = if (isPlaying) R.drawable.ic_player_pause else R.drawable.ic_player_play
                    btnPlayPause.setImageDrawable(ContextCompat.getDrawable(this@VideoPlayerActivity, iconRes))
                    if (isPlaying) {
                        exoPlayer.setSeekParameters(SeekParameters.DEFAULT)
                    }
                }

                override fun onRenderedFirstFrame() {
                    Log.d("Performance", "Time to first frame: ${System.currentTimeMillis() - playbackStartTimeMs} ms")
                    bindPreviewIfNeeded()
                }

                override fun onPlayerError(error: PlaybackException) {
                    Log.e("PlayerError", "code=${error.errorCodeName}(${error.errorCode}) uri=$videoUri cause=${error.cause}", error)
                    val cause = error.cause
                    val retryable = cause is HttpDataSource.HttpDataSourceException && 
                        cause !is HttpDataSource.InvalidResponseCodeException
                    if (retryable && playbackErrorRetryCount < 2) {
                        playbackErrorRetryCount++
                        uiHandler.postDelayed({
                            exoPlayer.prepare()
                        }, 1000L * playbackErrorRetryCount)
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

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (::deleteFlowController.isInitialized) {
            deleteFlowController.saveState(outState)
        }
    }

    override fun onPause() {
        super.onPause()
        if (!isPlaybackPipelineInitialized || isGifMode) return

        stopPlayerUiLoops()
        hideSnapshotActionBanner()
        currentTranscriptDialog?.dismiss()
        currentMomentsDialog?.dismiss()
        currentAnnotationDialog?.dismiss()
        currentAnnotationDialog = null
        activeMoreMenuPopup?.dismiss()
        activeMoreMenuPopup = null
        currentMemeGridDialog?.dismiss()
        currentMemeGridDialog = null
        releaseMemeGridBitmaps()

        // Reset speed boost / hold-to-slow if activity loses focus or pauses
        cancelHoldSpeedOverride(restoreSpeed = true)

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
        if (!isPlaybackPipelineInitialized || isGifMode) return

        audioOnlyModeEnabled = playbackModePreferences.isAudioOnlyEnabled()
        isControlsPinned = playbackModePreferences.isControlsPinned()
        preservePitchEnabled = playbackModePreferences.isPreservePitchEnabled()
        if (::btnPinControls.isInitialized) {
            updatePinControlsButton()
        }
        if (::playbackSpeedController.isInitialized) {
            playbackSpeedController.updatePreservePitch(preservePitchEnabled)
        }

        restorePlaybackFromServiceIfNeeded()
        
        // Restore player state if it was released
        if (player == null && currentVideoUri != null) {
            initializePlayer(currentVideoUri!!)
            bindPreviewIfNeeded()
        }
        player?.let {
            applyAudioOnlyMode(it)
            applyPlaybackParameters(if (isSpeedBoosted) 2.5f else speed, it)
        }
        
        startPlayerUiLoops()
        reloadMomentsForCurrentVideo()

        // Show controls when resuming the activity
        showControls()
    }

    override fun onStop() {
        super.onStop()
        if (!isPlaybackPipelineInitialized || isGifMode) return

        stopPlayerUiLoops()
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
        stopPlayerUiLoops()
        uiHandler.removeCallbacksAndMessages(null)
        // onCreate has several early `return` paths (GIF, shared link, invalid stream URL) that
        // finish the Activity before these are initialized, so every teardown here must be guarded.
        if (isPlaybackPipelineInitialized && ::subtitlePrefsService.isInitialized) {
            saveCurrentSubtitleSettings()
        }
        try {
            unregisterReceiver(pipReceiver)
        } catch (_: IllegalArgumentException) {
        }
        currentTranscriptDialog?.dismiss()
        currentTranscriptDialog = null
        currentTranscriptAdapter = null
        currentMomentsDialog?.dismiss()
        currentMomentsDialog = null
        currentAnnotationDialog?.dismiss()
        currentAnnotationDialog = null
        activeMoreMenuPopup?.dismiss()
        activeMoreMenuPopup = null
        currentMemeGridDialog?.dismiss()
        currentMemeGridDialog = null
        releaseMemeGridBitmaps()
        player?.release()
        player = null
        timelinePreviewController?.release()
        timelinePreviewController = null
    }

    private fun bindPreviewIfNeeded() {
        val currentUri = currentVideoUri
        if (currentUri != null && timelinePreviewController == null) {
            bindTimelinePreviewController(currentUri)
        }
    }

    private fun showGif(uri: Uri) {
        isGifMode = true
        isPlaybackPipelineInitialized = false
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
        val screenLockContainer = findViewById<View>(R.id.screen_lock_container)
        playerView.visibility = View.GONE
        controlsContainer.visibility = View.GONE
        dimmer.visibility = View.GONE
        subtitleText.visibility = View.GONE
        volumeIndicator.visibility = View.GONE
        brightnessIndicator.visibility = View.GONE
        screenLockContainer?.visibility = View.GONE
        gifView.visibility = View.VISIBLE
        com.bumptech.glide.Glide.with(this)
            .load(uri)
            .error(R.drawable.ic_video_placeholder)
            .into(gifView)
    }

    private fun extractIncomingMediaUri(incomingIntent: Intent?): Uri? {
        if (incomingIntent == null) return null
        incomingIntent.data?.let { return it }
        if (incomingIntent.action == Intent.ACTION_SEND) {
            val type = incomingIntent.type.orEmpty()
            if (type.startsWith("video/") || type.startsWith("audio/") || type == "image/gif") {
                val streamUri = incomingIntent.getParcelableExtra<Uri>(Intent.EXTRA_STREAM)
                if (streamUri != null) return streamUri
                val clip = incomingIntent.clipData
                if (clip != null && clip.itemCount > 0) {
                    return clip.getItemAt(0).uri
                }
            }
        }
        return null
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        if (intent.action == Intent.ACTION_SEND && intent.type?.startsWith("text/") == true) {
            recreate()
            return
        }
        val newUri = extractIncomingMediaUri(intent) ?: return
        PlaybackService.requestStop(this)
        val incomingMime = intent.type ?: contentResolver.getType(newUri)
        val incomingIsGif = incomingMime == "image/gif" || newUri.toString().lowercase(Locale.ROOT).endsWith(".gif")
        if (!isPlaybackPipelineInitialized || isGifMode != incomingIsGif) {
            recreate()
            return
        }
        val incomingDiscoveryKey = intent.getStringExtra(EXTRA_DISCOVERY_SOURCE_KEY)
        val incomingDiscoveryTotal = intent.getIntExtra(EXTRA_DISCOVERY_TOTAL_COUNT, 0)
        discoverySourceKey = incomingDiscoveryKey
        discoveryTotalCount = incomingDiscoveryTotal
        discoverySeenCount = 0
        if (!intent.getStringExtra(PlayerPlaylistResolver.EXTRA_PLAYLIST_JSON).isNullOrBlank() || incomingDiscoveryKey != null) {
            currentPlaylistSession = null
        }
        if (newUri != currentVideoUri || incomingDiscoveryKey != null) {
            switchToVideo(newUri)
        }
    }

    override fun onConfigurationChanged(newConfig: android.content.res.Configuration) {
        super.onConfigurationChanged(newConfig)
        if (!isPlaybackPipelineInitialized || isGifMode) return
        val controlsContainer = findViewById<View>(R.id.controls_container)
        val timeline = findViewById<SeekBar>(R.id.seek_timeline)
        controlsContainer.post {
            updateSubtitlePosition(controlsContainer.visibility == View.VISIBLE)
        }
        timeline.post {
            timelineMarkersOverlay?.setPadding(timeline.paddingLeft, 0, timeline.paddingRight, 0)
        }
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
        val activePlayer = player ?: return false
        return !isChangingConfigurations &&
            !isFinishing &&
            !isInPictureInPictureMode &&
            !isGifMode &&
            !isDeleteConsentPending &&
            currentVideoUri != null &&
            (activePlayer.playWhenReady || audioOnlyModeEnabled)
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
            preservePitch = preservePitchEnabled,
            playlistUriStrings = playlistUris,
            playlistTitles = playlistTitles,
            playlistCurrentIndex = currentIndex
        )
        val startIntent = PlaybackService.buildStartIntent(this, snapshot)
        try {
            startService(startIntent)
        } catch (_: IllegalStateException) {
            runCatching { ContextCompat.startForegroundService(this, startIntent) }
        }
        activePlayer.pause()
        activePlayer.release()
        player = null
        playerView.player = null
        timelinePreviewController?.release()
        timelinePreviewController = null
    }

    private fun restorePlaybackFromServiceIfNeeded() {
        val snapshot = PlaybackService.getLatestSnapshot() ?: return
        PlaybackService.requestStop(this)

        val activeUri = currentVideoUri?.toString()
        val sameVideo = snapshot.uriString == activeUri
        val inSamePlaylist = activeUri != null && (
            snapshot.playlistUriStrings.contains(activeUri) ||
                currentPlaylistSession?.items?.any { it.uriString == snapshot.uriString } == true
            )

        if (sameVideo) {
            applyBackgroundSnapshot(snapshot)
            player?.let { p ->
                val restorePos = pendingRestorePositionMs
                if (restorePos != null && restorePos > 0L) {
                    p.seekTo(restorePos)
                }
                pendingRestorePositionMs = null
                p.playWhenReady = snapshot.playWhenReady
                if (snapshot.playWhenReady) p.play()
            }
        } else if (inSamePlaylist) {
            val nextUri = Uri.parse(snapshot.uriString)
            player?.release()
            player = null
            playerView.player = null
            timelinePreviewController?.release()
            timelinePreviewController = null

            currentVideoUri = nextUri
            currentVideoName = snapshot.title
            subtitleMap = emptyList()
            currentSubtitleIndex = -1
            currentSubtitleUri = null
            findViewById<TextView>(R.id.subtitle_text).apply {
                text = ""
                visibility = View.GONE
            }
            findViewById<TextView>(R.id.video_title).text =
                currentVideoName.substringBeforeLast('.').replace('_', ' ')
            loadSavedSubtitleSettings()
            applyBackgroundSnapshot(snapshot)

            val session = currentPlaylistSession
            if (session != null) {
                val matchedIdx = session.items.indexOfFirst { it.uriString == snapshot.uriString }
                if (matchedIdx >= 0) {
                    currentPlaylistSession = session.copy(currentIndex = matchedIdx)
                }
            }
            if (::playerQueueAdapter.isInitialized) {
                playerQueueAdapter.updateData(currentPlaylistSession?.items.orEmpty(), snapshot.uriString)
                bindPlaylistPanel()
            }
        }
    }

    private fun applyBackgroundSnapshot(snapshot: BackgroundPlaybackSnapshot) {
        pendingRestorePositionMs = snapshot.positionMs
        speed = snapshot.playbackSpeed
        preservePitchEnabled = snapshot.preservePitch
        shouldResumePlaybackOnSwitch = snapshot.playWhenReady
        if (::playbackSpeedController.isInitialized) {
            playbackSpeedController.updateSpeed(speed)
            playbackSpeedController.updatePreservePitch(preservePitchEnabled)
        }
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
        
        // Reset A-B Loop, Hold Speed, and Seek Undo stack for new media
        cancelHoldSpeedOverride(restoreSpeed = false)
        seekHistoryTracker.clear()
        loopPointA = null
        loopPointB = null
        isLoopActive = false
        if (!playbackModePreferences.isRememberSpeedEnabled()) {
            speed = 1.0f
            if (::playbackSpeedController.isInitialized) {
                playbackSpeedController.updateSpeed(speed)
            }
        }
        if (!discoverySourceKey.isNullOrBlank()) {
            val prog = discoverySessionManager.markExplored(discoverySourceKey!!, videoUri.toString(), discoveryTotalCount)
            discoverySeenCount = prog.seenCount
            discoveryTotalCount = prog.totalCount
            pendingRandomStartPosition = playbackModePreferences.isRandomStartPositionEnabled()
        } else {
            discoverySeenCount = 0
            pendingRandomStartPosition = false
        }
        updateVideoMetaLabel()

        currentTranscriptDialog?.dismiss()
        currentTranscriptDialog = null
        currentTranscriptAdapter = null

        currentMomentsDialog?.dismiss()
        currentMomentsDialog = null
        reloadMomentsForCurrentVideo()

        currentAnnotationDialog?.dismiss()
        currentAnnotationDialog = null
        activeMoreMenuPopup?.dismiss()
        activeMoreMenuPopup = null
        currentMemeGridDialog?.dismiss()
        currentMemeGridDialog = null
        releaseMemeGridBitmaps()

        // Fallback title temporarily
        currentVideoName = videoUri.lastPathSegment?.substringAfterLast('/') ?: "Video"
        subtitleMap = emptyList()
        currentSubtitleIndex = -1
        currentSubtitleUri = null
        findViewById<TextView>(R.id.subtitle_text).apply {
            text = ""
            visibility = View.GONE
        }
        loadSavedSubtitleSettings()

        val displayName = currentVideoName.substringBeforeLast('.').replace('_', ' ')
        findViewById<TextView>(R.id.video_title).text = displayName

        playbackStartTimeMs = System.currentTimeMillis()
        initializePlayer(videoUri)
        showControls()
        
        playlistResolveJob?.cancel()
        playlistResolveJob = lifecycleScope.launch(Dispatchers.IO) {
            val session = resolvePlaylistSessionFor(videoUri)
            withContext(Dispatchers.Main) {
                if (isFinishing || isDestroyed || currentVideoUri != videoUri) return@withContext
                currentPlaylistSession = session
                currentVideoName = resolveVideoDisplayName(videoUri)
                val newDisplayName = currentVideoName.substringBeforeLast('.').replace('_', ' ')
                findViewById<TextView>(R.id.video_title).text = newDisplayName
                if (::playerQueueAdapter.isInitialized) {
                    playerQueueAdapter.updateData(session?.items.orEmpty(), currentVideoUri?.toString())
                }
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
        toggleButton.visibility = if (itemCount > 1 && !isMinimalExplorerMode) View.VISIBLE else View.GONE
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
        spinnerFontFamily.setSelection(initialFontIndex)
        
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
                        fontFamily = subtitleFontFamily,
                        strokeColor = subtitleStrokeColor,
                        strokeWidth = subtitleStrokeWidth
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
            val rewindIntent = Intent(ACTION_REWIND).setPackage(packageName)
            val rewindPendingIntent = PendingIntent.getBroadcast(this, 0, rewindIntent, PendingIntent.FLAG_IMMUTABLE)
            val rewindIcon = Icon.createWithResource(this, android.R.drawable.ic_media_rew)
            actions.add(RemoteAction(rewindIcon, "Tua lùi", "Tua lùi 10 giây", rewindPendingIntent))
            
            // Play/Pause action
            val playPauseIntent = Intent(ACTION_PLAY_PAUSE).setPackage(packageName)
            val playPausePendingIntent = PendingIntent.getBroadcast(this, 1, playPauseIntent, PendingIntent.FLAG_IMMUTABLE)
            val playPauseIcon = Icon.createWithResource(this, 
                if (player?.isPlaying == true) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play)
            actions.add(RemoteAction(playPauseIcon, "Phát/Tạm dừng", "Phát/Tạm dừng video", playPausePendingIntent))
            
            // Forward action
            val forwardIntent = Intent(ACTION_FORWARD).setPackage(packageName)
            val forwardPendingIntent = PendingIntent.getBroadcast(this, 2, forwardIntent, PendingIntent.FLAG_IMMUTABLE)
            val forwardIcon = Icon.createWithResource(this, android.R.drawable.ic_media_ff)
            actions.add(RemoteAction(forwardIcon, "Tua tới", "Tua tới 10 giây", forwardPendingIntent))
            
            val params = buildPipParams(actions)
            setPictureInPictureParams(params)
        }
    }

    @androidx.annotation.RequiresApi(android.os.Build.VERSION_CODES.O)
    private fun buildPipParams(actions: List<RemoteAction>): PictureInPictureParams {
        val vf = player?.videoFormat
        val rawW = when {
            vf != null && vf.width > 0 && vf.height > 0 -> vf.width
            playerView.width > 0 && playerView.height > 0 -> playerView.width
            else -> 16
        }
        val rawH = when {
            vf != null && vf.width > 0 && vf.height > 0 -> vf.height
            playerView.width > 0 && playerView.height > 0 -> playerView.height
            else -> 9
        }
        val ratio = rawW.toFloat() / rawH.toFloat()
        val safeAspect = when {
            ratio < 0.42f -> Rational(42, 100)
            ratio > 2.39f -> Rational(239, 100)
            else -> Rational(rawW, rawH)
        }
        return PictureInPictureParams.Builder()
            .setActions(actions)
            .setAspectRatio(safeAspect)
            .build()
    }

    private fun enterPipMode() {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O &&
            packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)
        ) {
            activeMoreMenuPopup?.dismiss()
            activeMoreMenuPopup = null
            cancelHoldSpeedOverride(restoreSpeed = true)
            val actions = mutableListOf<RemoteAction>()
            val rewindPendingIntent = PendingIntent.getBroadcast(this, 0, Intent(ACTION_REWIND).setPackage(packageName), PendingIntent.FLAG_IMMUTABLE)
            actions.add(RemoteAction(Icon.createWithResource(this, android.R.drawable.ic_media_rew), "Tua lùi", "Tua lùi 10 giây", rewindPendingIntent))
            val playPausePendingIntent = PendingIntent.getBroadcast(this, 1, Intent(ACTION_PLAY_PAUSE).setPackage(packageName), PendingIntent.FLAG_IMMUTABLE)
            val playPauseIcon = Icon.createWithResource(
                this,
                if (player?.isPlaying == true) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play
            )
            actions.add(RemoteAction(playPauseIcon, "Phát/Tạm dừng", "Phát/Tạm dừng video", playPausePendingIntent))
            val forwardPendingIntent = PendingIntent.getBroadcast(this, 2, Intent(ACTION_FORWARD).setPackage(packageName), PendingIntent.FLAG_IMMUTABLE)
            actions.add(RemoteAction(Icon.createWithResource(this, android.R.drawable.ic_media_ff), "Tua tới", "Tua tới 10 giây", forwardPendingIntent))
            val params = buildPipParams(actions)
            runCatching {
                setPictureInPictureParams(params)
                enterPictureInPictureMode(params)
            }.onFailure {
                Toast.makeText(this, "Không thể bật PiP ở trạng thái hiện tại", Toast.LENGTH_SHORT).show()
            }
        } else {
            Toast.makeText(this, "PiP mode không được hỗ trợ trên thiết bị này", Toast.LENGTH_SHORT).show()
        }
    }
    
    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode)
        if (!isPlaybackPipelineInitialized || isGifMode) return
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
            if (isInPictureInPictureMode) {
                // Hide all UI elements & dimmer scrim in PiP mode
                cancelAutoHide()
                findViewById<View>(R.id.controls_container).visibility = View.GONE
                findViewById<View>(R.id.video_dimmer)?.visibility = View.GONE
                findViewById<TextView>(R.id.video_title).visibility = View.GONE
                screenLockOverlay.visibility = View.GONE
                screenLockHint.visibility = View.GONE
                screenLockButton.visibility = View.GONE
                setupPipMode()
            } else {
                // Show UI elements when exiting PiP mode
                findViewById<View>(R.id.video_dimmer)?.visibility = View.VISIBLE
                findViewById<TextView>(R.id.video_title).visibility = View.VISIBLE
                screenLockButton.visibility = View.VISIBLE
                if (isScreenLocked) {
                    screenLockOverlay.visibility = View.VISIBLE
                    screenLockOverlay.alpha = 1f
                    screenLockHint.visibility = View.VISIBLE
                    screenLockHint.alpha = 1f
                } else {
                    showControls()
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
                subtitlesEnabled = settings.isEnabled
                settings.subtitlePath?.let { path ->
                    runCatching { Uri.parse(path) }
                        .onSuccess { subUri -> loadSubtitleAsync(subUri, showToast = false) }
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
                subtitleDelayMs = subtitleDelayMs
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

    private fun stepFrame(forward: Boolean) {
        val p = player ?: return
        if (p.isPlaying) {
            p.pause()
        }
        val videoFormat = p.videoFormat
        val fps = if (videoFormat != null && videoFormat.frameRate > 0f) videoFormat.frameRate else 30.0f
        val frameDurationMs = (1000.0 / fps).toLong().coerceAtLeast(16L)

        // Use EXACT seek parameters during paused frame stepping
        p.setSeekParameters(SeekParameters.EXACT)
        val current = p.currentPosition
        val target = if (forward) {
            (current + frameDurationMs).coerceAtMost(p.duration.coerceAtLeast(0L))
        } else {
            (current - frameDurationMs).coerceAtLeast(0L)
        }
        p.seekTo(target)
        val dirSymbol = if (forward) "▶" else "◀"
        playerHudHelper?.show("$dirSymbol Frame Step [${formatDurationLabel(target)}]")
    }

    private fun setLoopPointA() {
        val p = player ?: return
        val pos = p.currentPosition
        loopPointA = pos
        isLoopActive = false
        playerHudHelper?.show("🔄 Điểm A: ${formatDurationLabel(pos)}")
    }

    private fun setLoopPointB() {
        val p = player ?: return
        val pos = p.currentPosition
        val start = loopPointA
        if (start == null) {
            playerHudHelper?.show("⚠️ Hãy đặt Điểm A trước ([)")
            return
        }
        if (pos <= start) {
            playerHudHelper?.show("⚠️ Điểm B phải lớn hơn Điểm A")
            return
        }
        loopPointB = pos
        isLoopActive = true
        playerHudHelper?.show("🔁 Loop A-B: ${formatDurationLabel(start)} ➔ ${formatDurationLabel(pos)}")
    }

    private fun clearLoop() {
        loopPointA = null
        loopPointB = null
        isLoopActive = false
        playerHudHelper?.show("⏹ Đã hủy Loop A-B")
    }

    private fun adjustSubtitleDelay(deltaMs: Long) {
        subtitleDelayMs += deltaMs
        saveCurrentSubtitleSettings()
        val sign = if (subtitleDelayMs > 0) "+" else ""
        playerHudHelper?.show("💬 Subtitle Offset: $sign${subtitleDelayMs}ms")
    }

    private var currentTranscriptDialog: BottomSheetDialog? = null
    private var currentTranscriptAdapter: TranscriptAdapter? = null

    private fun setLoopRange(startMs: Long, endMs: Long) {
        if (endMs <= startMs) return
        loopPointA = startMs
        loopPointB = endMs
        isLoopActive = true
        player?.seekTo(startMs)
        playerHudHelper?.show("🔁 Loop: ${formatDurationLabel(startMs)} ➔ ${formatDurationLabel(endMs)}")
    }

    private fun showTranscriptDrawer() {
        if (isFinishing || isDestroyed) return
        currentTranscriptDialog?.dismiss()

        val dialog = BottomSheetDialog(this)
        currentTranscriptDialog = dialog
        val view = layoutInflater.inflate(R.layout.dialog_transcript, null)
        dialog.setContentView(view)

        val txtEmpty = view.findViewById<TextView>(R.id.txt_transcript_empty)
        val recycler = view.findViewById<RecyclerView>(R.id.recycler_transcript_cues)
        val editSearch = view.findViewById<EditText>(R.id.edit_search_transcript)
        val btnClear = view.findViewById<View>(R.id.btn_clear_search)
        val btnClose = view.findViewById<View>(R.id.btn_close_transcript)

        btnClose?.setOnClickListener { dialog.dismiss() }

        val currentCues = subtitleMap
        if (currentCues.isEmpty()) {
            txtEmpty?.visibility = View.VISIBLE
            txtEmpty?.text = "Không có phụ đề khả dụng"
            recycler?.visibility = View.GONE
            editSearch?.isEnabled = false
        } else {
            txtEmpty?.visibility = View.GONE
            recycler?.visibility = View.VISIBLE
            editSearch?.isEnabled = true

            val adapter = TranscriptAdapter(
                onCueClick = { cue ->
                    player?.seekTo(cue.first)
                    playerHudHelper?.show("⏩ [${formatDurationLabel(cue.first)}]")
                },
                onCueLoopClick = { cue ->
                    if (TranscriptHelper.isValidLoopRange(cue.first, cue.second)) {
                        setLoopRange(cue.first, cue.second)
                    }
                },
                formatTime = { ms -> formatDurationLabel(ms) }
            )
            currentTranscriptAdapter = adapter

            val layoutManager = LinearLayoutManager(this)
            recycler?.layoutManager = layoutManager
            recycler?.adapter = adapter
            adapter.submitList(currentCues)

            val curPos = (player?.currentPosition ?: 0L) - subtitleDelayMs
            adapter.updateActivePosition(curPos)
            val activeIndex = adapter.getActiveCueIndex()
            if (activeIndex in currentCues.indices) {
                layoutManager.scrollToPositionWithOffset(activeIndex, 40)
            }

            editSearch?.addTextChangedListener(object : TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {
                    val query = s?.toString() ?: ""
                    btnClear?.visibility = if (query.isNotEmpty()) View.VISIBLE else View.GONE
                    val filtered = TranscriptHelper.filterCues(currentCues, query)
                    adapter.submitList(filtered)
                    if (filtered.isEmpty()) {
                        txtEmpty?.visibility = View.VISIBLE
                        txtEmpty?.text = "Không tìm thấy lời thoại phù hợp"
                        recycler?.visibility = View.GONE
                    } else {
                        txtEmpty?.visibility = View.GONE
                        recycler?.visibility = View.VISIBLE
                    }
                }
                override fun afterTextChanged(s: Editable?) {}
            })

            btnClear?.setOnClickListener {
                editSearch?.setText("")
            }
        }

        dialog.setOnDismissListener {
            currentTranscriptDialog = null
            currentTranscriptAdapter = null
        }

        dialog.show()
    }

    private fun reloadMomentsForCurrentVideo() {
        val videoUriStr = currentVideoUri?.toString()
        if (videoUriStr == null) {
            timelineMarkersOverlay?.moments = emptyList()
            return
        }
        val moments = momentRepository.getMoments(videoUriStr)
        timelineMarkersOverlay?.moments = moments
    }

    private fun restoreMomentLoop(moment: SavedMoment) {
        setLoopRange(moment.startMs, moment.endMs)
        playerHudHelper?.show("⭐ Moment: ${moment.name} (${formatDurationLabel(moment.startMs)} ➔ ${formatDurationLabel(moment.endMs)})")
    }

    private fun promptSaveActiveMoment() {
        if (!isLoopActive || loopPointA == null || loopPointB == null) {
            playerHudHelper?.show("No active loop")
            return
        }
        val start = loopPointA ?: return
        val end = loopPointB ?: return
        if (end <= start) {
            playerHudHelper?.show("No active loop")
            return
        }

        val videoUriStr = currentVideoUri?.toString() ?: return
        val input = EditText(this).apply {
            hint = "This is hilarious..."
            setSingleLine(true)
            val paddingPx = (16 * resources.displayMetrics.density).toInt()
            setPadding(paddingPx, paddingPx, paddingPx, paddingPx)
        }

        val container = FrameLayout(this).apply {
            addView(input, FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                val marginPx = (16 * resources.displayMetrics.density).toInt()
                setMargins(marginPx, marginPx / 2, marginPx, 0)
            })
        }

        val dialog = AlertDialog.Builder(this)
            .setTitle("Save Moment")
            .setMessage("${formatDurationLabel(start)} ➔ ${formatDurationLabel(end)}")
            .setView(container)
            .setPositiveButton("Save", null)
            .setNegativeButton("Cancel", null)
            .create()

        dialog.setOnShowListener {
            val saveBtn = dialog.getButton(AlertDialog.BUTTON_POSITIVE)
            saveBtn.setOnClickListener {
                val name = input.text.toString().trim()
                if (name.isEmpty()) {
                    input.error = "Name cannot be empty"
                    return@setOnClickListener
                }
                val newMoment = SavedMoment(
                    id = UUID.randomUUID().toString(),
                    videoKey = videoUriStr,
                    name = name,
                    startMs = start,
                    endMs = end,
                    createdAt = System.currentTimeMillis()
                )
                momentRepository.saveMoment(newMoment)
                reloadMomentsForCurrentVideo()
                playerHudHelper?.show("⭐ Saved moment: \"$name\"")
                dialog.dismiss()
            }
            input.requestFocus()
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            imm?.showSoftInput(input, InputMethodManager.SHOW_IMPLICIT)
        }

        dialog.show()
    }

    private fun showSavedMomentsDialog() {
        if (isFinishing || isDestroyed) return
        currentMomentsDialog?.dismiss()

        val videoUriStr = currentVideoUri?.toString() ?: return

        val dialog = BottomSheetDialog(this)
        currentMomentsDialog = dialog
        val view = layoutInflater.inflate(R.layout.dialog_saved_moments, null)
        dialog.setContentView(view)

        val txtEmpty = view.findViewById<TextView>(R.id.txt_moments_empty)
        val recycler = view.findViewById<RecyclerView>(R.id.recycler_saved_moments)
        val btnClose = view.findViewById<View>(R.id.btn_close_moments)

        btnClose?.setOnClickListener { dialog.dismiss() }

        var adapter: SavedMomentsAdapter? = null
        fun refreshList() {
            val currentList = momentRepository.getMoments(videoUriStr)
            if (currentList.isEmpty()) {
                txtEmpty?.visibility = View.VISIBLE
                recycler?.visibility = View.GONE
            } else {
                txtEmpty?.visibility = View.GONE
                recycler?.visibility = View.VISIBLE
                adapter?.submitList(currentList)
            }
            reloadMomentsForCurrentVideo()
        }

        adapter = SavedMomentsAdapter(
            onMomentClick = { moment ->
                restoreMomentLoop(moment)
                dialog.dismiss()
            },
            onMomentDeleteClick = { moment ->
                momentRepository.deleteMoment(videoUriStr, moment.id)
                refreshList()
                playerHudHelper?.show("🗑 Deleted moment: \"${moment.name}\"")
            },
            formatTime = { ms -> formatDurationLabel(ms) }
        )

        recycler?.layoutManager = LinearLayoutManager(this)
        recycler?.adapter = adapter

        refreshList()

        dialog.setOnDismissListener {
            currentMomentsDialog = null
        }

        dialog.show()
    }

    private val hideSnapshotBannerRunnable = Runnable {
        findViewById<View>(R.id.snapshot_action_banner)?.visibility = View.GONE
    }

    private fun hideSnapshotActionBanner() {
        uiHandler.removeCallbacks(hideSnapshotBannerRunnable)
        findViewById<View>(R.id.snapshot_action_banner)?.visibility = View.GONE
    }

    private fun captureFrameWithRetriever(onCaptured: (Bitmap?) -> Unit) {
        val uri = currentVideoUri
        val posMs = player?.currentPosition ?: 0L
        if (uri == null) {
            runOnUiThread { onCaptured(null) }
            return
        }
        lifecycleScope.launch(Dispatchers.IO) {
            var retriever: MediaMetadataRetriever? = null
            var frame: Bitmap? = null
            try {
                retriever = MediaMetadataRetriever()
                retriever.setDataSource(this@VideoPlayerActivity, uri)
                frame = retriever.getFrameAtTime(posMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST)
                    ?: retriever.getFrameAtTime(posMs * 1000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            } catch (e: Exception) {
                frame = null
            } finally {
                try {
                    retriever?.release()
                } catch (ignored: Exception) {}
            }
            withContext(Dispatchers.Main) {
                onCaptured(frame)
            }
        }
    }

    private fun capturePlayerFrame(onCaptured: (Bitmap?) -> Unit) {
        val pv = playerView
        val surfaceView = pv.videoSurfaceView
        if (surfaceView is SurfaceView) {
            val width = surfaceView.width
            val height = surfaceView.height
            if (width <= 0 || height <= 0) {
                captureFrameWithRetriever(onCaptured)
                return
            }

            val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            try {
                PixelCopy.request(surfaceView, bitmap, { copyResult ->
                    if (copyResult == PixelCopy.SUCCESS) {
                        runOnUiThread { onCaptured(bitmap) }
                    } else {
                        if (!bitmap.isRecycled) bitmap.recycle()
                        captureFrameWithRetriever(onCaptured)
                    }
                }, uiHandler)
            } catch (e: Exception) {
                if (!bitmap.isRecycled) bitmap.recycle()
                captureFrameWithRetriever(onCaptured)
            }
        } else if (surfaceView is TextureView) {
            val bitmap = surfaceView.bitmap
            if (bitmap != null) {
                runOnUiThread { onCaptured(bitmap) }
            } else {
                captureFrameWithRetriever(onCaptured)
            }
        } else {
            captureFrameWithRetriever(onCaptured)
        }
    }

    private fun captureFrameSnapshot() {
        if (isCapturingSnapshot) return
        if (player == null) return
        isCapturingSnapshot = true
        capturePlayerFrame { bitmap ->
            if (bitmap != null) {
                processAndSaveSnapshot(bitmap)
            } else {
                isCapturingSnapshot = false
                runOnUiThread {
                    playerHudHelper?.show("⚠️ Snapshot failed")
                }
            }
        }
    }

    private fun releaseMemeGridBitmaps() {
        for (i in 0 until 4) {
            rawFrameBitmaps[i]?.let {
                if (!it.isRecycled) it.recycle()
            }
            rawFrameBitmaps[i] = null

            memeGridFrames[i]?.let {
                if (!it.isRecycled && it != rawFrameBitmaps[i]) it.recycle()
            }
            memeGridFrames[i] = null
            frameAnnotations[i] = emptyList()
        }
        currentMemeGridPreviewBitmap?.let {
            if (!it.isRecycled) it.recycle()
        }
        currentMemeGridPreviewBitmap = null
    }

    private fun showFrameAnnotationDialog(slotIndex: Int, onSaved: () -> Unit) {
        if (isFinishing || isDestroyed) return
        val baseBitmap = rawFrameBitmaps[slotIndex] ?: memeGridFrames[slotIndex] ?: return

        val annotationDialog = android.app.Dialog(this, android.R.style.Theme_Black_NoTitleBar_Fullscreen)
        currentAnnotationDialog?.dismiss()
        currentAnnotationDialog = annotationDialog
        annotationDialog.setOnDismissListener {
            if (currentAnnotationDialog === annotationDialog) {
                currentAnnotationDialog = null
            }
        }
        val view = layoutInflater.inflate(R.layout.dialog_frame_annotation, null)
        annotationDialog.setContentView(view)

        val imgBase = view.findViewById<ImageView>(R.id.img_annotation_base)
        val drawingView = view.findViewById<MemeDrawingOverlayView>(R.id.drawing_overlay_view)
        val btnClose = view.findViewById<View>(R.id.btn_close_annotation)
        val btnCancel = view.findViewById<Button>(R.id.btn_cancel_annotation)
        val btnApply = view.findViewById<Button>(R.id.btn_apply_annotation)

        val btnPen = view.findViewById<Button>(R.id.btn_tool_pen)
        val btnArrow = view.findViewById<Button>(R.id.btn_tool_arrow)
        val btnRect = view.findViewById<Button>(R.id.btn_tool_rect)
        val btnCircle = view.findViewById<Button>(R.id.btn_tool_circle)
        val btnUndo = view.findViewById<Button>(R.id.btn_tool_undo)
        val btnClear = view.findViewById<Button>(R.id.btn_tool_clear)

        val colorRed = view.findViewById<View>(R.id.color_red)
        val colorYellow = view.findViewById<View>(R.id.color_yellow)
        val colorWhite = view.findViewById<View>(R.id.color_white)
        val colorBlack = view.findViewById<View>(R.id.color_black)
        val colorCyan = view.findViewById<View>(R.id.color_cyan)

        imgBase?.setImageBitmap(baseBitmap)
        drawingView?.annotations?.clear()
        drawingView?.annotations?.addAll(frameAnnotations[slotIndex])
        drawingView?.invalidate()

        fun updateToolUI(selected: DrawingTool) {
            drawingView?.currentTool = selected
            btnPen?.alpha = if (selected == DrawingTool.PEN) 1.0f else 0.5f
            btnArrow?.alpha = if (selected == DrawingTool.ARROW) 1.0f else 0.5f
            btnRect?.alpha = if (selected == DrawingTool.RECTANGLE) 1.0f else 0.5f
            btnCircle?.alpha = if (selected == DrawingTool.CIRCLE) 1.0f else 0.5f
        }
        updateToolUI(DrawingTool.PEN)

        btnPen?.setOnClickListener { updateToolUI(DrawingTool.PEN) }
        btnArrow?.setOnClickListener { updateToolUI(DrawingTool.ARROW) }
        btnRect?.setOnClickListener { updateToolUI(DrawingTool.RECTANGLE) }
        btnCircle?.setOnClickListener { updateToolUI(DrawingTool.CIRCLE) }
        btnUndo?.setOnClickListener { drawingView?.undo() }
        btnClear?.setOnClickListener { drawingView?.clear() }

        fun selectColor(color: Int, selectedView: View?) {
            drawingView?.currentColor = color
            val allColors = listOf(colorRed, colorYellow, colorWhite, colorBlack, colorCyan)
            for (cView in allColors) {
                cView?.scaleX = if (cView == selectedView) 1.25f else 1.0f
                cView?.scaleY = if (cView == selectedView) 1.25f else 1.0f
            }
        }
        selectColor(Color.parseColor("#F44336"), colorRed)

        colorRed?.setOnClickListener { selectColor(Color.parseColor("#F44336"), colorRed) }
        colorYellow?.setOnClickListener { selectColor(Color.parseColor("#FFEB3B"), colorYellow) }
        colorWhite?.setOnClickListener { selectColor(Color.parseColor("#FFFFFF"), colorWhite) }
        colorBlack?.setOnClickListener { selectColor(Color.parseColor("#000000"), colorBlack) }
        colorCyan?.setOnClickListener { selectColor(Color.parseColor("#00E5FF"), colorCyan) }

        btnClose?.setOnClickListener { annotationDialog.dismiss() }
        btnCancel?.setOnClickListener { annotationDialog.dismiss() }

        btnApply?.setOnClickListener {
            val annotated = drawingView?.renderToBitmap(baseBitmap) ?: baseBitmap
            frameAnnotations[slotIndex] = drawingView?.annotations?.toList().orEmpty()
            memeGridFrames[slotIndex]?.let {
                if (!it.isRecycled && it != baseBitmap && it != annotated) it.recycle()
            }
            memeGridFrames[slotIndex] = annotated
            onSaved()
            annotationDialog.dismiss()
            playerHudHelper?.show("✏️ Đã áp dụng vẽ cho Khung ${slotIndex + 1}")
        }

        annotationDialog.show()
    }

    private fun showMemeGridComposerDialog() {
        if (isFinishing || isDestroyed) return
        currentMemeGridDialog?.dismiss()
        releaseMemeGridBitmaps()

        val dialog = BottomSheetDialog(this)
        currentMemeGridDialog = dialog
        val view = layoutInflater.inflate(R.layout.dialog_meme_grid_composer, null)
        dialog.setContentView(view)

        val btnClose = view.findViewById<View>(R.id.btn_close_meme_grid)
        btnClose?.setOnClickListener { dialog.dismiss() }

        val layoutEdit = view.findViewById<View>(R.id.layout_meme_edit)
        val layoutPreview = view.findViewById<View>(R.id.layout_meme_preview)
        val imgPreview = view.findViewById<ImageView>(R.id.img_meme_composite_preview)
        val editCaption = view.findViewById<EditText>(R.id.edit_meme_caption)

        val btnSeekRewind = view.findViewById<View>(R.id.btn_meme_seek_rewind)
        val btnPlayPause = view.findViewById<Button>(R.id.btn_meme_play_pause)
        val btnSeekForward = view.findViewById<View>(R.id.btn_meme_seek_forward)

        btnSeekRewind?.setOnClickListener { seekBy(-5000L) }
        btnPlayPause?.setOnClickListener {
            player?.let { p ->
                if (p.isPlaying) p.pause() else p.play()
            }
        }
        btnSeekForward?.setOnClickListener { seekBy(5000L) }

        // Layout Format Buttons
        val btnLayoutH3 = view.findViewById<Button>(R.id.btn_layout_h3)
        val btnLayoutV3 = view.findViewById<Button>(R.id.btn_layout_v3)
        val btnLayoutV2 = view.findViewById<Button>(R.id.btn_layout_v2)
        val btnLayoutG4 = view.findViewById<Button>(R.id.btn_layout_g4)

        // Slot Views
        val wrappers = arrayOf(
            view.findViewById<View>(R.id.wrapper_slot_1),
            view.findViewById<View>(R.id.wrapper_slot_2),
            view.findViewById<View>(R.id.wrapper_slot_3),
            view.findViewById<View>(R.id.wrapper_slot_4)
        )
        val containers = arrayOf(
            view.findViewById<View>(R.id.container_slot_1),
            view.findViewById<View>(R.id.container_slot_2),
            view.findViewById<View>(R.id.container_slot_3),
            view.findViewById<View>(R.id.container_slot_4)
        )
        val imgSlots = arrayOf(
            view.findViewById<ImageView>(R.id.img_frame_slot_1),
            view.findViewById<ImageView>(R.id.img_frame_slot_2),
            view.findViewById<ImageView>(R.id.img_frame_slot_3),
            view.findViewById<ImageView>(R.id.img_frame_slot_4)
        )
        val emptyLayouts = arrayOf(
            view.findViewById<View>(R.id.layout_slot_1_empty),
            view.findViewById<View>(R.id.layout_slot_2_empty),
            view.findViewById<View>(R.id.layout_slot_3_empty),
            view.findViewById<View>(R.id.layout_slot_4_empty)
        )
        val badges = arrayOf(
            view.findViewById<TextView>(R.id.txt_frame_slot_1_badge),
            view.findViewById<TextView>(R.id.txt_frame_slot_2_badge),
            view.findViewById<TextView>(R.id.txt_frame_slot_3_badge),
            view.findViewById<TextView>(R.id.txt_frame_slot_4_badge)
        )
        val btnCaptures = arrayOf(
            view.findViewById<Button>(R.id.btn_frame_slot_1_capture),
            view.findViewById<Button>(R.id.btn_frame_slot_2_capture),
            view.findViewById<Button>(R.id.btn_frame_slot_3_capture),
            view.findViewById<Button>(R.id.btn_frame_slot_4_capture)
        )
        val btnDraws = arrayOf(
            view.findViewById<Button>(R.id.btn_frame_slot_1_draw),
            view.findViewById<Button>(R.id.btn_frame_slot_2_draw),
            view.findViewById<Button>(R.id.btn_frame_slot_3_draw),
            view.findViewById<Button>(R.id.btn_frame_slot_4_draw)
        )

        val btnPreview = view.findViewById<Button>(R.id.btn_preview_meme)
        val btnCreate = view.findViewById<Button>(R.id.btn_create_meme)
        val btnBackFromPreview = view.findViewById<Button>(R.id.btn_back_from_preview)
        val btnConfirmExport = view.findViewById<Button>(R.id.btn_confirm_export_meme)

        fun updateButtons() {
            val allPopulated = MemeGridHelper.isReadyToCompose(memeGridFrames.toList(), currentMemeGridLayout)
            btnPreview?.isEnabled = allPopulated
            btnCreate?.isEnabled = allPopulated
        }

        fun updateSlotUI(i: Int) {
            val frame = memeGridFrames[i]
            if (frame != null && !frame.isRecycled) {
                imgSlots[i]?.setImageBitmap(frame)
                imgSlots[i]?.visibility = View.VISIBLE
                emptyLayouts[i]?.visibility = View.GONE
                badges[i]?.text = "Khung ${i + 1} ✓"
                badges[i]?.setBackgroundColor(Color.parseColor("#4CAF50"))
                btnCaptures[i]?.text = "Thay đổi"
                btnDraws[i]?.isEnabled = true
            } else {
                imgSlots[i]?.setImageBitmap(null)
                imgSlots[i]?.visibility = View.GONE
                emptyLayouts[i]?.visibility = View.VISIBLE
                badges[i]?.text = "Khung ${i + 1}"
                badges[i]?.setBackgroundColor(Color.parseColor("#99000000"))
                btnCaptures[i]?.text = "+ Chụp"
                btnDraws[i]?.isEnabled = false
            }
        }

        fun updateLayoutSelection(layout: MemeGridLayout) {
            currentMemeGridLayout = layout
            btnLayoutH3?.alpha = if (layout == MemeGridLayout.HORIZONTAL_3) 1.0f else 0.5f
            btnLayoutV3?.alpha = if (layout == MemeGridLayout.VERTICAL_3) 1.0f else 0.5f
            btnLayoutV2?.alpha = if (layout == MemeGridLayout.VERTICAL_2) 1.0f else 0.5f
            btnLayoutG4?.alpha = if (layout == MemeGridLayout.GRID_4) 1.0f else 0.5f

            wrappers[0]?.visibility = View.VISIBLE
            wrappers[1]?.visibility = View.VISIBLE
            wrappers[2]?.visibility = if (layout == MemeGridLayout.VERTICAL_2) View.GONE else View.VISIBLE
            wrappers[3]?.visibility = if (layout == MemeGridLayout.GRID_4) View.VISIBLE else View.GONE

            updateButtons()
        }

        btnLayoutH3?.setOnClickListener { updateLayoutSelection(MemeGridLayout.HORIZONTAL_3) }
        btnLayoutV3?.setOnClickListener { updateLayoutSelection(MemeGridLayout.VERTICAL_3) }
        btnLayoutV2?.setOnClickListener { updateLayoutSelection(MemeGridLayout.VERTICAL_2) }
        btnLayoutG4?.setOnClickListener { updateLayoutSelection(MemeGridLayout.GRID_4) }
        updateLayoutSelection(MemeGridLayout.HORIZONTAL_3)

        fun captureSlot(slotIndex: Int) {
            capturePlayerFrame { rawBitmap ->
                if (rawBitmap == null) {
                    runOnUiThread {
                        playerHudHelper?.show("⚠️ Could not capture frame")
                    }
                    return@capturePlayerFrame
                }
                val downscaled = MemeGridComposer.downscaleIfNeeded(rawBitmap)
                if (downscaled !== rawBitmap && !rawBitmap.isRecycled) {
                    rawBitmap.recycle()
                }
                if (currentMemeGridDialog !== dialog || isFinishing || isDestroyed) {
                    if (!downscaled.isRecycled) downscaled.recycle()
                    return@capturePlayerFrame
                }

                val prevRaw = rawFrameBitmaps[slotIndex]
                val prevGrid = memeGridFrames[slotIndex]
                if (prevRaw != null && !prevRaw.isRecycled && prevRaw !== downscaled) {
                    prevRaw.recycle()
                }
                if (prevGrid != null && !prevGrid.isRecycled && prevGrid !== prevRaw && prevGrid !== downscaled) {
                    prevGrid.recycle()
                }
                rawFrameBitmaps[slotIndex] = downscaled
                frameAnnotations[slotIndex] = emptyList()
                memeGridFrames[slotIndex] = downscaled

                runOnUiThread {
                    updateSlotUI(slotIndex)
                    updateButtons()
                    playerHudHelper?.show("📸 Đã chụp Khung ${slotIndex + 1}")
                }
            }
        }

        for (i in 0 until 4) {
            updateSlotUI(i)
            containers[i]?.setOnClickListener { captureSlot(i) }
            btnCaptures[i]?.setOnClickListener { captureSlot(i) }
            btnDraws[i]?.setOnClickListener {
                showFrameAnnotationDialog(i) {
                    updateSlotUI(i)
                    updateButtons()
                }
            }
        }

        fun generateCompositeBitmap(): Bitmap? {
            val req = currentMemeGridLayout.requiredFrames
            val frames = mutableListOf<Bitmap>()
            for (i in 0 until req) {
                val f = memeGridFrames[i] ?: return null
                frames.add(f)
            }

            val caption = editCaption?.text?.toString()?.trim()
            val hasCaption = !caption.isNullOrEmpty()
            val dimensions = MemeGridHelper.calculateDimensionsForLayout(
                sourceFrameWidth = frames[0].width,
                sourceFrameHeight = frames[0].height,
                hasCaption = hasCaption,
                layout = currentMemeGridLayout
            )
            return MemeGridComposer.stitch(frames, caption, dimensions)
        }

        btnPreview?.setOnClickListener {
            val composite = generateCompositeBitmap()
            if (composite != null) {
                currentMemeGridPreviewBitmap?.let { if (!it.isRecycled) it.recycle() }
                currentMemeGridPreviewBitmap = composite
                imgPreview?.setImageBitmap(composite)
                layoutEdit?.visibility = View.GONE
                layoutPreview?.visibility = View.VISIBLE
            } else {
                playerHudHelper?.show("⚠️ Cần đủ ${currentMemeGridLayout.requiredFrames} khung hình để xem trước")
            }
        }

        btnBackFromPreview?.setOnClickListener {
            layoutPreview?.visibility = View.GONE
            layoutEdit?.visibility = View.VISIBLE
        }

        fun executeExport() {
            val req = currentMemeGridLayout.requiredFrames
            if (!MemeGridHelper.isReadyToCompose(memeGridFrames.toList(), currentMemeGridLayout)) {
                playerHudHelper?.show("⚠️ Cần đủ $req khung hình để tạo meme")
                return
            }
            val exportFrames = mutableListOf<Bitmap>()
            for (i in 0 until req) {
                val src = memeGridFrames[i]
                if (src == null || src.isRecycled) {
                    exportFrames.forEach { if (!it.isRecycled) it.recycle() }
                    playerHudHelper?.show("⚠️ Frame no longer available")
                    return
                }
                exportFrames.add(src.copy(src.config ?: Bitmap.Config.ARGB_8888, false))
            }
            val caption = editCaption?.text?.toString()?.trim()
            val hasCaption = !caption.isNullOrEmpty()
            val activeLayout = currentMemeGridLayout

            playerHudHelper?.show("⏳ Đang ghép meme...")
            dialog.dismiss()

            lifecycleScope.launch(Dispatchers.Default) {
                var composite: Bitmap? = null
                try {
                    val dimensions = MemeGridHelper.calculateDimensionsForLayout(
                        sourceFrameWidth = exportFrames[0].width,
                        sourceFrameHeight = exportFrames[0].height,
                        hasCaption = hasCaption,
                        layout = activeLayout
                    )
                    composite = MemeGridComposer.stitch(exportFrames, caption, dimensions)

                    withContext(Dispatchers.IO) {
                        val filename = MemeGridHelper.generateFilename()
                        val contentValues = ContentValues().apply {
                            put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                            put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                                put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/MemePlayer")
                            }
                        }
                        val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
                        if (uri != null) {
                            contentResolver.openOutputStream(uri)?.use { out ->
                                composite.compress(Bitmap.CompressFormat.PNG, 100, out)
                            }
                            withContext(Dispatchers.Main) {
                                showSnapshotActions(uri, filename)
                                playerHudHelper?.show("🎉 Meme đã sẵn sàng!")
                            }
                        } else {
                            withContext(Dispatchers.Main) {
                                playerHudHelper?.show("⚠️ Could not create meme")
                            }
                        }
                    }
                } catch (e: Exception) {
                    withContext(Dispatchers.Main) {
                        playerHudHelper?.show("⚠️ Could not create meme: ${e.message}")
                    }
                } finally {
                    composite?.let { if (!it.isRecycled) it.recycle() }
                    exportFrames.forEach { if (!it.isRecycled) it.recycle() }
                }
            }
        }

        btnCreate?.setOnClickListener { executeExport() }
        btnConfirmExport?.setOnClickListener { executeExport() }

        dialog.setOnDismissListener {
            currentMemeGridDialog = null
            releaseMemeGridBitmaps()
        }

        dialog.show()
    }

    private fun processAndSaveSnapshot(baseBitmap: Bitmap) {
        lifecycleScope.launch(Dispatchers.IO) {
            var outputBitmap: Bitmap? = null
            try {
                outputBitmap = baseBitmap.copy(Bitmap.Config.ARGB_8888, true)
                // Burn subtitle if enabled and current subtitle is visible
                val idx = currentSubtitleIndex
                if (subtitlesEnabled && idx in subtitleMap.indices) {
                    val subText = subtitleMap[idx].third
                    if (subText.isNotBlank()) {
                        val canvas = Canvas(outputBitmap)
                        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                            color = Color.WHITE
                            textSize = (outputBitmap.height * 0.045f).coerceAtLeast(32f)
                            textAlign = Paint.Align.CENTER
                            setShadowLayer(4f, 2f, 2f, Color.BLACK)
                        }
                        val x = outputBitmap.width / 2f
                        val y = outputBitmap.height * 0.90f
                        canvas.drawText(subText, x, y, paint)
                    }
                }

                // Save image via MediaStore
                val filename = "MemePlayer_${System.currentTimeMillis()}.png"
                val contentValues = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, filename)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
                        put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/MemePlayer")
                    }
                }

                val uri = contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, contentValues)
                if (uri != null) {
                    contentResolver.openOutputStream(uri)?.use { out ->
                        outputBitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                    withContext(Dispatchers.Main) {
                        showSnapshotActions(uri, filename)
                    }
                } else {
                    withContext(Dispatchers.Main) {
                        playerHudHelper?.show("⚠️ Could not save snapshot")
                    }
                }
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    playerHudHelper?.show("⚠️ Snapshot failed: ${e.message}")
                }
            } finally {
                outputBitmap?.let { if (!it.isRecycled) it.recycle() }
                if (!baseBitmap.isRecycled) baseBitmap.recycle()
                isCapturingSnapshot = false
            }
        }
    }

    private fun showSnapshotActions(uri: Uri, filename: String) {
        val banner = findViewById<View>(R.id.snapshot_action_banner) ?: return
        val bannerText = findViewById<TextView>(R.id.snapshot_banner_text)
        bannerText?.text = "📸 Đã lưu ảnh: $filename"

        val btnCopy = findViewById<View>(R.id.btn_snapshot_copy)
        val btnShare = findViewById<View>(R.id.btn_snapshot_share)

        btnCopy?.setOnClickListener {
            hideSnapshotActionBanner()
            copySnapshotToClipboard(uri)
        }

        btnShare?.setOnClickListener {
            hideSnapshotActionBanner()
            shareSnapshot(uri)
        }

        uiHandler.removeCallbacks(hideSnapshotBannerRunnable)
        banner.visibility = View.VISIBLE
        uiHandler.postDelayed(hideSnapshotBannerRunnable, 5000L)
    }

    private fun copySnapshotToClipboard(uri: Uri) {
        try {
            val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
            if (clipboard == null) {
                playerHudHelper?.show("⚠️ Copy failed")
                return
            }
            val clip = ClipData.newUri(contentResolver, "Meme Snapshot", uri)
            clipboard.setPrimaryClip(clip)
            playerHudHelper?.show("📋 Copied")
        } catch (e: Exception) {
            playerHudHelper?.show("⚠️ Copy failed: ${e.message}")
        }
    }

    private fun shareSnapshot(uri: Uri) {
        try {
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "image/png"
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "Share via...")
            startActivity(chooser)
        } catch (e: ActivityNotFoundException) {
            playerHudHelper?.show("⚠️ No share target available")
        } catch (e: Exception) {
            playerHudHelper?.show("⚠️ Share failed: ${e.message}")
        }
    }

    private fun startPlayerUiLoops() {
        stopPlayerUiLoops()
        val subtitleText = findViewById<TextView>(R.id.subtitle_text)
        val timeline = findViewById<SeekBar>(R.id.seek_timeline)
        val txtCurrent = findViewById<TextView>(R.id.txt_current)
        val txtDuration = findViewById<TextView>(R.id.txt_duration)

        val tickRunnable = object : Runnable {
            override fun run() {
                if (isFinishing || isDestroyed) return
                val p = player
                if (p != null) {
                    val positionMs = p.currentPosition
                    val adjustedPositionMs = (positionMs - subtitleDelayMs).coerceAtLeast(0L)
                    val idx = subtitleMap.indexOfFirst { adjustedPositionMs in it.first..it.second }
                    if (idx != currentSubtitleIndex) {
                        currentSubtitleIndex = idx
                        val sourceText = if (idx >= 0 && subtitlesEnabled) subtitleMap[idx].third else ""
                        if (sourceText.isEmpty()) {
                            subtitleText.text = ""
                            subtitleText.visibility = View.GONE
                        } else {
                            subtitleText.text = sourceText
                            subtitleText.visibility = View.VISIBLE
                        }
                    }
                    currentTranscriptAdapter?.updateActivePosition(adjustedPositionMs)
                    if (isLoopActive) {
                        val start = loopPointA ?: 0L
                        val end = loopPointB ?: Long.MAX_VALUE
                        if (positionMs >= end) {
                            p.seekTo(start)
                        }
                    }
                }
                uiHandler.postDelayed(this, 100L)
            }
        }

        val timelineRunnable = object : Runnable {
            override fun run() {
                if (isFinishing || isDestroyed) return
                player?.let { p ->
                    val dur = if (p.duration > 0) p.duration else 0L
                    val pos = p.currentPosition
                    txtDuration.text = formatDurationLabel(dur)
                    timelinePreviewController?.updateDuration(dur)
                    timelineMarkersOverlay?.durationMs = dur
                    if (!isTimelineScrubbing) {
                        txtCurrent.text = formatDurationLabel(pos)
                    }
                    if (dur > 0 && !isTimelineScrubbing) {
                        timeline.progress = ((pos.toDouble() / dur) * 1000).toInt()
                    }
                }
                uiHandler.postDelayed(this, 250L)
            }
        }

        subtitleLoopRunnable = tickRunnable
        timelineUpdateRunnable = timelineRunnable
        uiHandler.post(tickRunnable)
        uiHandler.post(timelineRunnable)
    }

    private fun stopPlayerUiLoops() {
        subtitleLoopRunnable?.let { uiHandler.removeCallbacks(it) }
        subtitleLoopRunnable = null
        timelineUpdateRunnable?.let { uiHandler.removeCallbacks(it) }
        timelineUpdateRunnable = null
    }

    private fun loadSubtitleAsync(uri: Uri, showToast: Boolean) {
        val targetVideoUri = currentVideoUri
        subtitleLoadJob?.cancel()
        subtitleLoadJob = lifecycleScope.launch {
            runCatching {
                try {
                    contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
                } catch (_: SecurityException) {
                }
                SubtitleFileLoader.loadFromUri(this@VideoPlayerActivity, uri)
            }.onSuccess { cues ->
                if (isFinishing || isDestroyed || currentVideoUri != targetVideoUri) return@onSuccess
                subtitleMap = cues
                currentSubtitleUri = uri
                currentSubtitleIndex = -1
                if (showToast) {
                    saveCurrentSubtitleSettings()
                    Toast.makeText(this@VideoPlayerActivity, "Đã tải phụ đề", Toast.LENGTH_SHORT).show()
                }
            }.onFailure { err ->
                if (isFinishing || isDestroyed || currentVideoUri != targetVideoUri) return@onFailure
                if (showToast) {
                    Toast.makeText(
                        this@VideoPlayerActivity,
                        "Lỗi đọc file phụ đề: ${err.message}",
                        Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    private fun applyPlaybackParameters(targetSpeed: Float, targetPlayer: ExoPlayer? = player) {
        val clampedSpeed = targetSpeed.coerceIn(0.5f, 16.0f)
        val pitch = PlaybackModePreferences.resolvePlaybackPitch(clampedSpeed, preservePitchEnabled)
        targetPlayer?.playbackParameters = PlaybackParameters(clampedSpeed, pitch)
    }

    private fun togglePinControls() {
        isControlsPinned = !isControlsPinned
        playbackModePreferences.setControlsPinned(isControlsPinned)
        updatePinControlsButton()
        if (isControlsPinned) {
            showControlsWithoutTimer()
            cancelAutoHide()
            playerHudHelper?.show(getString(R.string.player_panel_pinned), 1200L)
        } else {
            scheduleAutoHide()
            playerHudHelper?.show(getString(R.string.player_panel_unpinned), 1200L)
        }
    }

    private fun updatePinControlsButton() {
        if (!::btnPinControls.isInitialized) return
        btnPinControls.setImageResource(if (isControlsPinned) R.drawable.ic_pin else R.drawable.ic_pin_off)
        val tintColor = ContextCompat.getColor(
            this,
            if (isControlsPinned) R.color.primary_container else R.color.white
        )
        btnPinControls.setColorFilter(tintColor)
    }

    private fun showPlayerMoreMenu(
        anchor: View,
        pickSubtitle: androidx.activity.result.ActivityResultLauncher<Array<String>>,
        pickSubtitleFallback: androidx.activity.result.ActivityResultLauncher<String>
    ) {
        activeMoreMenuPopup?.dismiss()
        val contentView = layoutInflater.inflate(R.layout.popup_player_more_menu, null, false)
        val canDeleteCurrent = currentVideoUri != null && !StreamUrlValidator.isNetworkUri(currentVideoUri!!)
        contentView.findViewById<View>(R.id.menu_delete_divider).visibility = if (canDeleteCurrent) View.VISIBLE else View.GONE
        contentView.findViewById<View>(R.id.menu_action_delete_video).visibility = if (canDeleteCurrent) View.VISIBLE else View.GONE

        val widthPx = dpToPx(276)
        contentView.measure(
            View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(resources.displayMetrics.heightPixels - dpToPx(88), View.MeasureSpec.AT_MOST)
        )
        val maxHeightPx = (resources.displayMetrics.heightPixels - dpToPx(84)).coerceAtLeast(dpToPx(200))
        val popupHeight = contentView.measuredHeight.coerceAtMost(maxHeightPx)

        val popup = PopupWindow(contentView, widthPx, popupHeight, true).apply {
            isOutsideTouchable = true
            elevation = dpToPx(12).toFloat()
            setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
            setOnDismissListener {
                if (activeMoreMenuPopup === this) activeMoreMenuPopup = null
            }
        }
        activeMoreMenuPopup = popup

        fun bindAction(viewId: Int, resetTimer: Boolean = true, action: () -> Unit) {
            contentView.findViewById<View>(viewId)?.setOnClickListener {
                popup.dismiss()
                action()
                if (resetTimer) resetAutoHideTimer()
            }
        }

        bindAction(R.id.menu_action_prev) { playPreviousVideo() }
        bindAction(R.id.menu_action_next) { playNextVideo() }
        bindAction(R.id.menu_action_rotate) { toggleOrientation() }
        bindAction(R.id.menu_action_pip, resetTimer = false) { enterPipMode() }
        contentView.findViewById<TextView>(R.id.menu_action_minimal_explorer)?.text =
            if (isMinimalExplorerMode) "${getString(R.string.menu_action_minimal_explorer)} ✓"
            else getString(R.string.menu_action_minimal_explorer)
        bindAction(R.id.menu_action_minimal_explorer) { toggleMinimalExplorerMode() }
        bindAction(R.id.menu_action_precision_tools) { togglePrecisionToolsBar() }
        bindAction(R.id.menu_action_random_jump) { jumpToRandomPosition() }
        bindAction(R.id.menu_action_undo_seek) { undoLastSeek() }
        bindAction(R.id.menu_action_snapshot) { captureFrameSnapshot() }
        bindAction(R.id.menu_action_sub_pick) {
            try {
                pickSubtitle.launch(arrayOf("application/x-subrip", "text/*", "*/*"))
            } catch (_: ActivityNotFoundException) {
                pickSubtitleFallback.launch("*/*")
            }
        }
        bindAction(R.id.menu_action_sub_style) { showSubtitleEditor() }
        bindAction(R.id.menu_action_sub_defaults) {
            startActivity(Intent(this, DefaultSubtitleSettingsActivity::class.java))
        }
        bindAction(R.id.menu_action_transcript) { showTranscriptDrawer() }
        bindAction(R.id.menu_action_save_moment) { promptSaveActiveMoment() }
        bindAction(R.id.menu_action_view_moments) { showSavedMomentsDialog() }
        bindAction(R.id.menu_action_meme_grid) { showMemeGridComposerDialog() }
        bindAction(R.id.menu_action_delete_video, resetTimer = false) { promptDeleteCurrentVideo() }

        val xOff = -(widthPx - anchor.width + dpToPx(4))
        val yOff = dpToPx(6)
        popup.showAsDropDown(anchor, xOff, yOff)
    }

    private fun promptDeleteCurrentVideo() {
        val uri = currentVideoUri ?: return
        if (StreamUrlValidator.isNetworkUri(uri)) {
            Toast.makeText(this, R.string.delete_video_no_permission, Toast.LENGTH_SHORT).show()
            return
        }
        player?.pause()
        isDeleteConsentPending = true
        val file = uri.takeIf { it.scheme.equals("file", ignoreCase = true) }?.path?.let { java.io.File(it) }
        deleteFlowController.confirmAndDelete(
            VideoDeleteTarget(
                uri = uri,
                file = file,
                displayName = currentVideoName.ifBlank { "Video" }
            )
        )
    }

    private fun handleCurrentVideoDeleted(target: VideoDeleteTarget) {
        val deletedUriStr = target.uri?.toString()
        val aliasSet = target.aliasUris.toSet()
        val remainingItems = currentPlaylistSession?.items
            ?.filterNot { it.uriString == deletedUriStr || it.uriString in aliasSet }
            .orEmpty()

        PlaybackService.requestStop(this)
        player?.release()
        player = null
        timelinePreviewController?.release()
        timelinePreviewController = null

        if (remainingItems.isNotEmpty()) {
            val prevIndex = currentPlaylistSession?.currentIndex ?: 0
            val nextIndex = prevIndex.coerceIn(0, remainingItems.lastIndex)
            currentPlaylistSession = currentPlaylistSession?.copy(
                items = remainingItems,
                currentIndex = nextIndex
            )
            switchToVideo(Uri.parse(remainingItems[nextIndex].uriString))
        } else {
            currentVideoUri = null
            finish()
        }
    }
}


