package com.example.memeplayer.playback

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.SessionCommand
import androidx.media3.session.SessionResult
import com.example.memeplayer.R
import com.example.memeplayer.VideoPlayerActivity
import com.example.memeplayer.core_lib.playback.PlaybackModePreferences
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture

/** Snapshot mô tả trạng thái phát nền hiện tại, bao gồm cả playlist. */
data class BackgroundPlaybackSnapshot(
    val uriString: String,
    val title: String,
    val positionMs: Long,
    val playbackSpeed: Float,
    val playWhenReady: Boolean,
    val preservePitch: Boolean = true,
    val playlistUriStrings: List<String> = emptyList(),
    val playlistTitles: List<String> = emptyList(),
    val playlistCurrentIndex: Int = 0
)

/**
 * Service phát video/audio nền với Media3 MediaSession.
 * Tự động hiển thị notification với các nút Play/Pause, Prev, Next và Stop.
 */
class PlaybackService : MediaSessionService() {

    private var player: ExoPlayer? = null
    private var mediaSession: MediaSession? = null

    // ─── Lifecycle ────────────────────────────────────────────────────────────

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
        val exoPlayer = buildExoPlayer()
        player = exoPlayer
        mediaSession = buildMediaSession(exoPlayer)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)
        when (intent?.action) {
            ACTION_START_BACKGROUND_PLAYBACK -> startBackgroundPlayback(intent)
            ACTION_STOP_BACKGROUND_PLAYBACK  -> stopBackgroundPlayback()
        }
        return START_NOT_STICKY
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onTaskRemoved(rootIntent: Intent?) {
        if (player?.isPlaying != true) stopBackgroundPlayback()
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        player = null
        latestSnapshot = null
        super.onDestroy()
    }

    // ─── Builder helpers ──────────────────────────────────────────────────────

    private fun buildExoPlayer(): ExoPlayer =
        ExoPlayer.Builder(this)
            .build()
            .also { exo ->
                exo.setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(C.USAGE_MEDIA)
                        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
                        .build(),
                    true
                )
                exo.setHandleAudioBecomingNoisy(true)
                exo.addListener(object : Player.Listener {
                    override fun onEvents(player: Player, events: Player.Events) {
                        updateSnapshot()
                    }
                })
            }

    private fun buildMediaSession(exo: ExoPlayer): MediaSession {
        val openAppIntent = Intent(this, VideoPlayerActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openAppPendingIntent = PendingIntent.getActivity(
            this, 0, openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopButton = CommandButton.Builder()
            .setDisplayName(getString(R.string.notif_action_stop))
            .setIconResId(R.drawable.ic_notif_stop)
            .setSessionCommand(SessionCommand(SESSION_COMMAND_STOP, Bundle.EMPTY))
            .build()

        return MediaSession.Builder(this, exo)
            .setSessionActivity(openAppPendingIntent)
            .setCallback(object : MediaSession.Callback {
                override fun onConnect(
                    session: MediaSession,
                    controller: MediaSession.ControllerInfo
                ): MediaSession.ConnectionResult {
                    val result = super.onConnect(session, controller)
                    val customCommands = result.availableSessionCommands
                        .buildUpon()
                        .add(SessionCommand(SESSION_COMMAND_STOP, Bundle.EMPTY))
                        .build()
                    return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                        .setAvailableSessionCommands(customCommands)
                        .setCustomLayout(ImmutableList.of(stopButton))
                        .build()
                }

                override fun onCustomCommand(
                    session: MediaSession,
                    controller: MediaSession.ControllerInfo,
                    customCommand: SessionCommand,
                    args: Bundle
                ): ListenableFuture<SessionResult> {
                    if (customCommand.customAction == SESSION_COMMAND_STOP) {
                        stopBackgroundPlayback()
                    }
                    return Futures.immediateFuture(SessionResult(SessionResult.RESULT_SUCCESS))
                }
            })
            .build()
    }

    // ─── Notification channel ─────────────────────────────────────────────────

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                NOTIFICATION_CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notif_channel_desc)
                setShowBadge(false)
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    // ─── Playback control ─────────────────────────────────────────────────────

    private fun startBackgroundPlayback(intent: Intent) {
        val uriString        = intent.getStringExtra(EXTRA_URI) ?: return
        val title            = intent.getStringExtra(EXTRA_TITLE) ?: "Video"
        val positionMs       = intent.getLongExtra(EXTRA_POSITION_MS, 0L)
        val playbackSpeed    = intent.getFloatExtra(EXTRA_PLAYBACK_SPEED, 1.0f)
        val playWhenReady    = intent.getBooleanExtra(EXTRA_PLAY_WHEN_READY, true)
        val preservePitch    = intent.getBooleanExtra(EXTRA_PRESERVE_PITCH, true)
        val playlistUris     = intent.getStringArrayListExtra(EXTRA_PLAYLIST_URIS)?.toList()
            ?: listOf(uriString)
        val playlistTitles   = intent.getStringArrayListExtra(EXTRA_PLAYLIST_TITLES)?.toList()
            ?: listOf(title)
        val currentIndex     = intent.getIntExtra(EXTRA_PLAYLIST_INDEX, 0)
            .coerceIn(0, (playlistUris.size - 1).coerceAtLeast(0))

        val mediaItems = playlistUris.mapIndexed { i, uri ->
            MediaItem.Builder()
                .setUri(Uri.parse(uri))
                .setMediaId(uri)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(playlistTitles.getOrElse(i) { title })
                        .build()
                )
                .build()
        }

        val clampedSpeed = playbackSpeed.coerceIn(0.5f, 16.0f)
        val resolvedPitch = PlaybackModePreferences.resolvePlaybackPitch(clampedSpeed, preservePitch)
        player?.apply {
            setMediaItems(mediaItems, currentIndex, positionMs.coerceAtLeast(0L))
            prepare()
            playbackParameters = PlaybackParameters(clampedSpeed, resolvedPitch)
            this.playWhenReady = playWhenReady
            if (playWhenReady) play() else pause()
        }

        latestSnapshot = BackgroundPlaybackSnapshot(
            uriString            = uriString,
            title                = title,
            positionMs           = positionMs,
            playbackSpeed        = playbackSpeed,
            playWhenReady        = playWhenReady,
            preservePitch        = preservePitch,
            playlistUriStrings   = playlistUris,
            playlistTitles       = playlistTitles,
            playlistCurrentIndex = currentIndex
        )
    }

    private fun stopBackgroundPlayback() {
        player?.run {
            pause()
            stop()
            clearMediaItems()
        }
        latestSnapshot = null
        stopSelf()
    }

    // ─── Snapshot sync ────────────────────────────────────────────────────────

    private fun updateSnapshot() {
        val currentPlayer = player ?: return
        val currentItem   = currentPlayer.currentMediaItem ?: return
        val prev          = latestSnapshot
        latestSnapshot = BackgroundPlaybackSnapshot(
            uriString            = currentItem.localConfiguration?.uri?.toString() ?: currentItem.mediaId,
            title                = currentItem.mediaMetadata.title?.toString() ?: "Video",
            positionMs           = currentPlayer.currentPosition,
            playbackSpeed        = currentPlayer.playbackParameters.speed,
            playWhenReady        = currentPlayer.playWhenReady,
            preservePitch        = prev?.preservePitch ?: true,
            playlistUriStrings   = prev?.playlistUriStrings.orEmpty(),
            playlistTitles       = prev?.playlistTitles.orEmpty(),
            playlistCurrentIndex = currentPlayer.currentMediaItemIndex
        )
    }

    // ─── Companion ────────────────────────────────────────────────────────────

    companion object {
        const val NOTIFICATION_CHANNEL_ID        = "meme_player_bg_playback"
        private const val SESSION_COMMAND_STOP   = "com.example.memeplayer.session.STOP"

        private const val ACTION_START_BACKGROUND_PLAYBACK =
            "com.example.memeplayer.playback.action.START_BACKGROUND"
        private const val ACTION_STOP_BACKGROUND_PLAYBACK =
            "com.example.memeplayer.playback.action.STOP_BACKGROUND"

        private const val EXTRA_URI             = "extra_uri"
        private const val EXTRA_TITLE           = "extra_title"
        private const val EXTRA_POSITION_MS     = "extra_position_ms"
        private const val EXTRA_PLAYBACK_SPEED  = "extra_playback_speed"
        private const val EXTRA_PLAY_WHEN_READY = "extra_play_when_ready"
        private const val EXTRA_PRESERVE_PITCH  = "extra_preserve_pitch"
        private const val EXTRA_PLAYLIST_URIS   = "extra_playlist_uris"
        private const val EXTRA_PLAYLIST_TITLES = "extra_playlist_titles"
        private const val EXTRA_PLAYLIST_INDEX  = "extra_playlist_index"

        @Volatile
        private var latestSnapshot: BackgroundPlaybackSnapshot? = null

        fun buildStartIntent(context: Context, snapshot: BackgroundPlaybackSnapshot): Intent =
            Intent(context, PlaybackService::class.java).apply {
                action = ACTION_START_BACKGROUND_PLAYBACK
                putExtra(EXTRA_URI, snapshot.uriString)
                putExtra(EXTRA_TITLE, snapshot.title)
                putExtra(EXTRA_POSITION_MS, snapshot.positionMs)
                putExtra(EXTRA_PLAYBACK_SPEED, snapshot.playbackSpeed)
                putExtra(EXTRA_PLAY_WHEN_READY, snapshot.playWhenReady)
                putExtra(EXTRA_PRESERVE_PITCH, snapshot.preservePitch)
                putStringArrayListExtra(EXTRA_PLAYLIST_URIS, ArrayList(snapshot.playlistUriStrings))
                putStringArrayListExtra(EXTRA_PLAYLIST_TITLES, ArrayList(snapshot.playlistTitles))
                putExtra(EXTRA_PLAYLIST_INDEX, snapshot.playlistCurrentIndex)
            }

        fun buildStopIntent(context: Context): Intent =
            Intent(context, PlaybackService::class.java).apply {
                action = ACTION_STOP_BACKGROUND_PLAYBACK
            }

        fun requestStop(context: Context) {
            val hadSnapshot = latestSnapshot != null
            latestSnapshot = null
            if (hadSnapshot) {
                runCatching { context.startService(buildStopIntent(context)) }
            }
            runCatching { context.stopService(Intent(context, PlaybackService::class.java)) }
        }

        fun matchesAnyUri(candidateKeys: Collection<String>): Boolean {
            val snap = latestSnapshot ?: return false
            if (candidateKeys.isEmpty()) return false
            val activeKeys = buildSet {
                add(snap.uriString)
                val parsed = runCatching { Uri.parse(snap.uriString) }.getOrNull()
                if (parsed?.scheme.equals("file", ignoreCase = true)) {
                    parsed?.path?.let { path ->
                        add(path)
                        add("file://$path")
                    }
                } else if (snap.uriString.startsWith("/")) {
                    add("file://${snap.uriString}")
                    add(Uri.fromFile(java.io.File(snap.uriString)).toString())
                }
            }
            return candidateKeys.any { it in activeKeys }
        }

        fun getLatestSnapshot(): BackgroundPlaybackSnapshot? = latestSnapshot

        internal fun setLatestSnapshotForTest(snapshot: BackgroundPlaybackSnapshot?) {
            latestSnapshot = snapshot
        }
    }
}
