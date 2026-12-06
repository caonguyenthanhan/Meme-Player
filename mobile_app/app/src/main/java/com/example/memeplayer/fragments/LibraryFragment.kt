package com.example.memeplayer.fragments
import androidx.activity.result.contract.ActivityResultContracts
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.Toast
import androidx.core.widget.addTextChangedListener
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.example.memeplayer.R
import com.example.memeplayer.adapters.PlaylistAdapter
import com.example.memeplayer.adapters.VideoAdapter
import com.example.memeplayer.core_lib.media.VideoDeleteFlowController
import com.example.memeplayer.core_lib.media.VideoDeleteTarget
import com.example.memeplayer.core_lib.media.VideoDeletionHelper
import com.example.memeplayer.core_lib.playlist.PlaylistRepository
import com.example.memeplayer.core_lib.playlist.PlaylistSummary
import com.example.memeplayer.library.LibraryPlaylistActionHelper
import com.example.memeplayer.library.LibraryPlaylistBackupManager
import com.example.memeplayer.library.LibraryPlaylistDialogHelper
import com.example.memeplayer.library.LibraryPlaylistPlayerLauncher
import com.example.memeplayer.library.LibraryVideoFilterHelper
import com.example.memeplayer.library.LibraryVideoTimeFilter
import com.example.memeplayer.library.LibraryVideoActionHelper
import com.example.memeplayer.library.LibraryVideoScanner
import com.example.memeplayer.models.Playlist
import com.example.memeplayer.models.Video
import com.google.android.material.button.MaterialButton
import com.google.android.material.chip.ChipGroup
import com.google.android.material.textfield.TextInputEditText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class LibraryFragment : Fragment() {
    private lateinit var recyclerPlaylists: RecyclerView
    private lateinit var recyclerAllVideos: RecyclerView
    private lateinit var videoAdapter: VideoAdapter
    private lateinit var playlistAdapter: PlaylistAdapter
    private lateinit var searchEditText: TextInputEditText
    private lateinit var createPlaylistButton: MaterialButton
    private lateinit var exportPlaylistButton: MaterialButton
    private lateinit var importPlaylistButton: MaterialButton
    private lateinit var tagFilterScrollView: HorizontalScrollView
    private lateinit var tagChipGroup: ChipGroup
    private lateinit var timeFilterScrollView: HorizontalScrollView
    private lateinit var timeChipGroup: ChipGroup
    private lateinit var playlistRepository: PlaylistRepository
    private lateinit var playlistBackupManager: LibraryPlaylistBackupManager
    private lateinit var videoScanner: LibraryVideoScanner
    private lateinit var deleteFlowController: VideoDeleteFlowController
    private val deleteConsentLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (::deleteFlowController.isInitialized) {
            deleteFlowController.onConsentResult(result.resultCode)
        }
    }
    private val allVideoList = ArrayList<Video>()
    private var availableTags: List<String> = emptyList()
    private var lastSeenDeletionRevision: Long = 0L
    private var selectedTag: String? = null
    private var selectedTagVideoUris: Set<String> = emptySet()
    private var selectedTimeFilter: LibraryVideoTimeFilter = LibraryVideoTimeFilter.ALL
    private var searchQuery: String = ""
    private val exportPlaylistLauncher = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) {
            exportPlaylistsToUri(uri)
        }
    }
    private val importPlaylistLauncher = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            importPlaylistsFromUri(uri)
        }
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?
    ): View {
        val view = inflater.inflate(R.layout.fragment_library, container, false)

        recyclerPlaylists = view.findViewById(R.id.recycler_playlists)
        recyclerAllVideos = view.findViewById(R.id.recycler_library_videos)
        searchEditText = view.findViewById(R.id.edit_library_search)
        createPlaylistButton = view.findViewById(R.id.btn_create_playlist)
        exportPlaylistButton = view.findViewById(R.id.btn_export_playlists)
        importPlaylistButton = view.findViewById(R.id.btn_import_playlists)
        tagFilterScrollView = view.findViewById(R.id.scroll_library_tags)
        tagChipGroup = view.findViewById(R.id.chip_group_library_tags)
        timeFilterScrollView = view.findViewById(R.id.scroll_library_time_filters)
        timeChipGroup = view.findViewById(R.id.chip_group_library_time_filters)
        playlistRepository = PlaylistRepository.getInstance(requireContext())
        playlistBackupManager = LibraryPlaylistBackupManager(requireContext().contentResolver, playlistRepository)
        videoScanner = LibraryVideoScanner(requireContext().contentResolver)
        deleteFlowController = VideoDeleteFlowController(
            context = requireContext(),
            scope = viewLifecycleOwner.lifecycleScope,
            consentLauncher = deleteConsentLauncher,
            onDeleted = {
                lastSeenDeletionRevision = VideoDeletionHelper.getDeletionRevision()
                loadAllVideos()
                refreshLibraryFilters()
            }
        )
        deleteFlowController.restoreState(savedInstanceState)
        lastSeenDeletionRevision = VideoDeletionHelper.getDeletionRevision()

        playlistAdapter = PlaylistAdapter(
            onPlaylistClick = { summary -> openPlaylist(summary) },
            onPlaylistLongClick = { summary ->
                LibraryPlaylistActionHelper.showPlaylistActionsDialog(
                    fragment = this,
                    summary = summary,
                    playlistRepository = playlistRepository,
                    onLibraryDataChanged = ::refreshLibraryFilters
                )
            }
        )
        recyclerPlaylists.layoutManager = LinearLayoutManager(context, LinearLayoutManager.HORIZONTAL, false)
        recyclerPlaylists.adapter = playlistAdapter

        videoAdapter = VideoAdapter(
            videoList = allVideoList,
            onVideoMoreClick = { video ->
                LibraryVideoActionHelper.showVideoActionsDialog(
                    fragment = this,
                    video = video,
                    playlistRepository = playlistRepository,
                    onLibraryDataChanged = ::refreshLibraryFilters,
                    onDeleteVideo = { target ->
                        deleteFlowController.confirmAndDelete(
                            VideoDeleteTarget(
                                uri = target.uri,
                                file = target.path.takeIf { it.isNotBlank() }?.let(::File),
                                displayName = target.name
                            )
                        )
                    }
                )
            }
        )
        recyclerAllVideos.layoutManager = GridLayoutManager(context, 2)
        recyclerAllVideos.adapter = videoAdapter

        searchEditText.addTextChangedListener { text ->
            searchQuery = text?.toString().orEmpty().trim()
            filterAndRenderVideos()
            loadPlaylistSummaries()
        }

        createPlaylistButton.setOnClickListener {
            showCreatePlaylistDialog()
        }
        exportPlaylistButton.setOnClickListener {
            exportPlaylistLauncher.launch("meme-player-playlists.json")
        }
        importPlaylistButton.setOnClickListener {
            importPlaylistLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
        }
        renderTimeFilterChips()

        loadAllVideos()
        refreshLibraryFilters()
        return view
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        if (::deleteFlowController.isInitialized) {
            deleteFlowController.saveState(outState)
        }
    }

    override fun onResume() {
        super.onResume()
        val rev = VideoDeletionHelper.getDeletionRevision()
        if (rev != lastSeenDeletionRevision) {
            lastSeenDeletionRevision = rev
            loadAllVideos()
            refreshLibraryFilters()
        }
    }

    fun loadAllVideos() {
        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            val videoList = videoScanner.scanAllVideos()
            withContext(Dispatchers.Main) {
                allVideoList.clear()
                allVideoList.addAll(videoList)
                filterAndRenderVideos()

                if (videoList.isEmpty()) {
                    Toast.makeText(context, getString(R.string.library_no_videos_found), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun loadPlaylistSummaries() {
        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            val summaries = playlistRepository.getPlaylistSummaries(
                query = searchQuery,
                selectedTag = selectedTag
            )
            withContext(Dispatchers.Main) {
                playlistAdapter.updateData(summaries)
            }
        }
    }

    private fun filterAndRenderVideos() {
        videoAdapter.updateData(
            LibraryVideoFilterHelper.filterVideos(
                videos = allVideoList,
                searchQuery = searchQuery,
                selectedTag = selectedTag,
                selectedTagVideoUris = selectedTagVideoUris,
                selectedTimeFilter = selectedTimeFilter
            )
        )
    }

    private fun refreshLibraryFilters() {
        loadPlaylistSummaries()
        refreshAvailableTags()
        filterAndRenderVideos()
    }

    private fun refreshAvailableTags() {
        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            val tags = playlistRepository.getAllTags()
            val activeTagUris = selectedTag?.let { playlistRepository.getVideoUrisByTag(it) }.orEmpty()
            withContext(Dispatchers.Main) {
                availableTags = tags
                selectedTagVideoUris = activeTagUris
                if (selectedTag != null && availableTags.contains(selectedTag).not()) {
                    selectedTag = null
                    selectedTagVideoUris = emptySet()
                }
                renderTagChips()
                filterAndRenderVideos()
            }
        }
    }

    private fun renderTagChips() {
        val showFilters = availableTags.isNotEmpty()
        tagFilterScrollView.visibility = if (showFilters) View.VISIBLE else View.GONE

        if (!showFilters) {
            return
        }
        LibraryVideoFilterHelper.renderTagChips(
            fragment = this,
            chipGroup = tagChipGroup,
            selectedTag = selectedTag,
            availableTags = availableTags
        ) { tagValue ->
            if (selectedTag == tagValue) {
                return@renderTagChips
            }
            selectedTag = tagValue
            refreshLibraryFilters()
        }
    }

    private fun renderTimeFilterChips() {
        timeFilterScrollView.visibility = View.VISIBLE
        LibraryVideoFilterHelper.renderTimeFilterChips(
            fragment = this,
            chipGroup = timeChipGroup,
            selectedTimeFilter = selectedTimeFilter
        ) { filterValue ->
            if (selectedTimeFilter == filterValue) {
                return@renderTimeFilterChips
            }
            selectedTimeFilter = filterValue
            filterAndRenderVideos()
        }
    }

    private fun showCreatePlaylistDialog() {
        LibraryPlaylistDialogHelper.showCreatePlaylistDialog(this) { playlistName ->
            if (playlistName.isBlank()) {
                Toast.makeText(context, getString(R.string.library_playlist_name_required), Toast.LENGTH_SHORT).show()
                return@showCreatePlaylistDialog
            }
            viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
                playlistRepository.savePlaylist(Playlist(name = playlistName))
                withContext(Dispatchers.Main) {
                    refreshLibraryFilters()
                    Toast.makeText(context, getString(R.string.library_playlist_created), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun exportPlaylistsToUri(uri: android.net.Uri) {
        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            runCatching {
                playlistBackupManager.exportToUri(uri)
            }.onSuccess {
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, getString(R.string.library_export_success), Toast.LENGTH_SHORT).show()
                }
            }.onFailure {
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, getString(R.string.library_export_failed), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun importPlaylistsFromUri(uri: android.net.Uri) {
        val ctx = context ?: return
        val dialog = com.google.android.material.dialog.MaterialAlertDialogBuilder(
            ctx,
            R.style.ThemeOverlay_MemePlayer_DarkAlertDialog
        )
            .setTitle(R.string.library_import_confirm_title)
            .setMessage(R.string.library_import_confirm_message)
            .setPositiveButton(R.string.library_import_confirm_action) { _, _ ->
                executeImportPlaylistsFromUri(uri)
            }
            .setNegativeButton(android.R.string.cancel, null)
            .show()
        dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_POSITIVE)?.apply {
            setTextColor(androidx.core.content.ContextCompat.getColor(ctx, R.color.error_action))
            backgroundTintList = android.content.res.ColorStateList.valueOf(
                androidx.core.content.ContextCompat.getColor(ctx, R.color.error_surface)
            )
            typeface = android.graphics.Typeface.DEFAULT_BOLD
        }
        dialog.getButton(androidx.appcompat.app.AlertDialog.BUTTON_NEGATIVE)?.apply {
            setTextColor(androidx.core.content.ContextCompat.getColor(ctx, R.color.on_surface_variant))
            backgroundTintList = android.content.res.ColorStateList.valueOf(android.graphics.Color.TRANSPARENT)
        }
    }

    private fun executeImportPlaylistsFromUri(uri: android.net.Uri) {
        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            runCatching {
                playlistBackupManager.importFromUri(uri)
            }.onSuccess {
                withContext(Dispatchers.Main) {
                    refreshLibraryFilters()
                    Toast.makeText(context, getString(R.string.library_import_success), Toast.LENGTH_SHORT).show()
                }
            }.onFailure {
                withContext(Dispatchers.Main) {
                    Toast.makeText(context, getString(R.string.library_import_failed), Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    private fun openPlaylist(summary: PlaylistSummary) {
        viewLifecycleOwner.lifecycleScope.launch(Dispatchers.IO) {
            val playlist = playlistRepository.getPlaylist(summary.id)
            withContext(Dispatchers.Main) {
                if (playlist == null || playlist.items.isEmpty()) {
                    Toast.makeText(context, getString(R.string.library_playlist_empty), Toast.LENGTH_SHORT).show()
                    return@withContext
                }
                startActivity(LibraryPlaylistPlayerLauncher.buildIntent(requireContext(), playlist))
            }
        }
    }

}
