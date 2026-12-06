package com.example.memeplayer.fragments

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.memeplayer.DirectoryBrowserActivity
import com.example.memeplayer.MainActivity
import com.example.memeplayer.PlaybackHistoryService
import com.example.memeplayer.VideoPlayerActivity
import com.example.memeplayer.R
import com.example.memeplayer.adapters.VideoAdapter
import com.example.memeplayer.core_lib.media.VideoDeleteFlowController
import com.example.memeplayer.core_lib.media.VideoDeleteTarget
import com.example.memeplayer.core_lib.media.VideoDeletionHelper
import com.example.memeplayer.core_lib.playlist.PlaylistRepository
import com.example.memeplayer.core_lib.streaming.StreamHistoryService
import com.example.memeplayer.core_lib.streaming.StreamUrlValidator
import com.example.memeplayer.library.LibraryVideoActionHelper
import com.example.memeplayer.models.Video
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.textfield.TextInputEditText
import com.google.android.material.textfield.TextInputLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class HomeFragment : Fragment() {

    private lateinit var recyclerRecent: RecyclerView
    private lateinit var recyclerAllVideos: RecyclerView
    private lateinit var sectionRecent: View
    private lateinit var emptyState: View
    private lateinit var btnBrowseVideos: MaterialButton
    private lateinit var btnRandomPlay: MaterialButton
    private lateinit var tilStreamUrl: TextInputLayout
    private lateinit var etStreamUrl: TextInputEditText
    private lateinit var btnStreamPaste: MaterialButton
    private lateinit var btnStreamHistory: MaterialButton
    private lateinit var btnStreamPlay: MaterialButton
    private lateinit var streamHistoryService: StreamHistoryService

    private lateinit var recentAdapter: VideoAdapter
    private lateinit var allVideosAdapter: VideoAdapter
    private lateinit var playlistRepository: PlaylistRepository
    private lateinit var deleteFlowController: VideoDeleteFlowController

    private val deleteConsentLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (::deleteFlowController.isInitialized) {
            deleteFlowController.onConsentResult(result.resultCode)
        }
    }

    private val recentVideoList = ArrayList<Video>()
    private val allVideoList = ArrayList<Video>()
    private var lastSeenDeletionRevision: Long = 0L

    override fun onCreateView(
        inflater: LayoutInflater, container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View? {
        val view = inflater.inflate(R.layout.fragment_home, container, false)

        // Bind views - new layout IDs
        recyclerRecent = view.findViewById(R.id.recycler_recent)
        recyclerAllVideos = view.findViewById(R.id.recycler_all_videos)
        sectionRecent = view.findViewById(R.id.section_recent)
        emptyState = view.findViewById(R.id.empty_state)
        btnBrowseVideos = view.findViewById(R.id.btn_browse_videos)
        btnRandomPlay = view.findViewById(R.id.btn_random_play)
        tilStreamUrl = view.findViewById(R.id.til_stream_url)
        etStreamUrl = view.findViewById(R.id.et_stream_url)
        btnStreamPaste = view.findViewById(R.id.btn_stream_paste)
        btnStreamHistory = view.findViewById(R.id.btn_stream_history)
        btnStreamPlay = view.findViewById(R.id.btn_stream_play)
        streamHistoryService = StreamHistoryService(requireContext())
        playlistRepository = PlaylistRepository.getInstance(requireContext())
        deleteFlowController = VideoDeleteFlowController(
            context = requireContext(),
            scope = viewLifecycleOwner.lifecycleScope,
            consentLauncher = deleteConsentLauncher,
            onDeleted = { loadRecentVideos() }
        )
        deleteFlowController.restoreState(savedInstanceState)

        // Recent: horizontal list
        recyclerRecent.layoutManager = LinearLayoutManager(
            context, LinearLayoutManager.HORIZONTAL, false
        )
        recentAdapter = VideoAdapter(recentVideoList, onVideoMoreClick = ::showHomeVideoActions)
        recyclerRecent.adapter = recentAdapter

        // Recently watched grid: 2-column grid
        recyclerAllVideos.layoutManager = GridLayoutManager(context, 2)
        allVideosAdapter = VideoAdapter(allVideoList, onVideoMoreClick = ::showHomeVideoActions)
        recyclerAllVideos.adapter = allVideosAdapter

        // Browse button (inside empty state)
        btnBrowseVideos.setOnClickListener {
            openDirectoryBrowser()
        }

        btnRandomPlay.setOnClickListener {
            val intent = Intent(requireContext(), DirectoryBrowserActivity::class.java).apply {
                putExtra(DirectoryBrowserActivity.EXTRA_PLAY_RANDOM, true)
            }
            startActivity(intent)
        }

        val tabFolders = view.findViewById<TextView>(R.id.tab_folders)
        tabFolders.setOnClickListener {
            openDirectoryBrowser()
        }

        val tabAllVideos = view.findViewById<TextView>(R.id.tab_all_videos)
        tabAllVideos.setOnClickListener {
            loadAllVideos()
        }

        btnStreamPaste.setOnClickListener { pasteStreamUrlFromClipboard() }
        btnStreamHistory.setOnClickListener { showStreamHistoryDialog() }
        btnStreamPlay.setOnClickListener { playStreamFromInput() }
        etStreamUrl.setOnEditorActionListener { _, _, _ ->
            playStreamFromInput()
            true
        }

        lastSeenDeletionRevision = VideoDeletionHelper.getDeletionRevision()
        loadRecentVideos()

        return view
    }

    private fun openDirectoryBrowser() {
        val intent = Intent(requireContext(), DirectoryBrowserActivity::class.java)
        startActivity(intent)
    }

    override fun onResume() {
        super.onResume()
        val rev = VideoDeletionHelper.getDeletionRevision()
        val revisionChanged = rev != lastSeenDeletionRevision
        lastSeenDeletionRevision = rev
        val shouldRefresh = (activity as? MainActivity)?.consumePendingHomeRefresh() == true
        if (shouldRefresh || revisionChanged) {
            loadRecentVideos()
            loadAllVideos()
        }
    }

    fun loadRecentVideos() {
        if (view == null) return
        val owner = viewLifecycleOwner
        owner.lifecycleScope.launch(Dispatchers.IO) {
            val historyService = PlaybackHistoryService(requireContext())
            val recentHistory = historyService.getHistory().take(10)

            val loaded = mutableListOf<Video>()
            val ctx = requireContext()
            for (history in recentHistory) {
                try {
                    val uri = Uri.parse(history.uri)
                    if (!VideoDeletionHelper.doesLocalVideoExist(ctx, uri)) continue
                    loaded.add(
                        Video(
                            name = history.fileName,
                            path = "",
                            uri = uri,
                            duration = history.duration,
                            size = 0L
                        )
                    )
                } catch (_: Exception) {}
            }

            withContext(Dispatchers.Main) {
                if (view == null) return@withContext
                recentVideoList.clear()
                recentVideoList.addAll(loaded)
                recentAdapter.notifyDataSetChanged()

                // Show/hide recent section
                sectionRecent.visibility = if (loaded.isNotEmpty()) View.VISIBLE else View.GONE

                // All videos = same list for now (will be replaced when media scan is added)
                allVideoList.clear()
                allVideoList.addAll(loaded)
                allVideosAdapter.notifyDataSetChanged()

                // Show empty state if nothing
                emptyState.visibility = if (allVideoList.isEmpty()) View.VISIBLE else View.GONE
                recyclerAllVideos.visibility = if (allVideoList.isEmpty()) View.GONE else View.VISIBLE
            }
        }
    }

    fun loadAllVideos() {
        loadRecentVideos()
    }

    private fun pasteStreamUrlFromClipboard() {
        val clipboard = context?.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        val pastedText = clipboard?.primaryClip
            ?.takeIf { it.itemCount > 0 }
            ?.getItemAt(0)
            ?.coerceToText(requireContext())
            ?.toString()
            ?.trim()
            .orEmpty()

        val validation = StreamUrlValidator.validate(pastedText)
        if (validation.isValid) {
            tilStreamUrl.error = null
            etStreamUrl.setText(validation.normalizedUrl)
            etStreamUrl.setSelection(etStreamUrl.text?.length ?: 0)
        } else {
            tilStreamUrl.error = null
            Toast.makeText(requireContext(), validation.errorMessage ?: getString(R.string.stream_error_cannot_paste), Toast.LENGTH_SHORT).show()
        }
    }

    private fun playStreamFromInput() {
        val rawInput = etStreamUrl.text?.toString().orEmpty()
        val validation = StreamUrlValidator.validate(rawInput)
        if (!validation.isValid) {
            tilStreamUrl.error = validation.errorMessage
            return
        }

        val normalizedUrl = validation.normalizedUrl ?: return
        tilStreamUrl.error = null
        streamHistoryService.save(normalizedUrl, normalizedUrl)

        val intent = Intent(requireContext(), VideoPlayerActivity::class.java).apply {
            action = Intent.ACTION_VIEW
            data = Uri.parse(normalizedUrl)
        }

        runCatching { startActivity(intent) }
            .onFailure {
                Toast.makeText(requireContext(), getString(R.string.stream_error_open_failed), Toast.LENGTH_SHORT).show()
            }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (::deleteFlowController.isInitialized) {
            deleteFlowController.saveState(outState)
        }
    }

    private fun showHomeVideoActions(video: Video) {
        val canDelete = !StreamUrlValidator.isNetworkUri(video.uri)
        LibraryVideoActionHelper.showVideoActionsDialog(
            fragment = this,
            video = video,
            playlistRepository = playlistRepository,
            onLibraryDataChanged = { loadRecentVideos() },
            onDeleteVideo = if (canDelete) { target ->
                deleteFlowController.confirmAndDelete(
                    VideoDeleteTarget(
                        uri = target.uri,
                        file = target.path.takeIf { it.isNotBlank() }?.let(::File),
                        displayName = target.name
                    )
                )
            } else {
                null
            }
        )
    }

    private fun showStreamHistoryDialog() {
        val entries = streamHistoryService.getAll()
        if (entries.isEmpty()) {
            Toast.makeText(requireContext(), getString(R.string.stream_history_empty), Toast.LENGTH_SHORT).show()
            return
        }

        val labels = entries.map { it.label }.toTypedArray()
        MaterialAlertDialogBuilder(requireContext(), R.style.ThemeOverlay_MemePlayer_DarkAlertDialog)
            .setTitle(R.string.stream_history)
            .setItems(labels) { _, which ->
                val entry = entries[which]
                etStreamUrl.setText(entry.url)
                etStreamUrl.setSelection(entry.url.length)
                playStreamFromInput()
            }
            .setNeutralButton(R.string.stream_history_clear) { _, _ ->
                streamHistoryService.clear()
                Toast.makeText(requireContext(), getString(R.string.stream_history_cleared), Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
    }
}
