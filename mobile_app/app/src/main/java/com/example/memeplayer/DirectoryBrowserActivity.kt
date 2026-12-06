package com.example.memeplayer

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import androidx.appcompat.app.AlertDialog
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SearchView
import androidx.appcompat.widget.Toolbar
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.LinearLayoutManager
// import androidx.swiperefreshlayout.widget.SwipeRefreshLayout
import androidx.recyclerview.widget.RecyclerView
import android.os.storage.StorageManager
import android.os.storage.StorageVolume
import android.os.Build
import androidx.annotation.RequiresApi
import java.io.File
import java.util.Locale
import android.content.ContentUris
import kotlin.random.Random

import android.widget.TextView
import com.google.android.material.button.MaterialButton
import android.widget.LinearLayout
import com.example.memeplayer.browser.DirectoryTreeNode
import com.example.memeplayer.browser.DirectoryVideoEntry
import com.example.memeplayer.browser.DocumentDirectoryTreeScanner
import com.example.memeplayer.browser.LocalDirectoryTreeScanner
import com.example.memeplayer.browser.indexDirectoryTree
import com.example.memeplayer.core_lib.media.VideoDeleteFlowController
import com.example.memeplayer.core_lib.media.VideoDeleteTarget
import com.example.memeplayer.core_lib.media.VideoDeletionHelper
import com.example.memeplayer.core_lib.playlist.PlayerPlaylistEntry
import com.example.memeplayer.core_lib.playlist.PlayerPlaylistResolver
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class DirectoryBrowserActivity : AppCompatActivity() {
    private lateinit var recyclerView: RecyclerView
    private lateinit var adapter: VideoFileAdapter
    private lateinit var toolbar: Toolbar
    private lateinit var tvItemCount: TextView
    private lateinit var btnPlayAll: MaterialButton
    private lateinit var btnPlayRandom: MaterialButton
    private lateinit var breadcrumbContainer: LinearLayout
    private var currentDirectory: File = Environment.getExternalStorageDirectory()
    private var allFiles = listOf<FileItem>()
    private var isGridView = true
    private var isShowingMediaFiles = false
    private var isShowingDocumentTree = false
    private var currentTreeRoot: DirectoryTreeNode? = null
    private var currentTreeIndex = emptyMap<String, DirectoryTreeNode>()
    private val currentTreePathKeys = mutableListOf<String>()
    private lateinit var deleteFlowController: VideoDeleteFlowController

    private val deleteConsentLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { result ->
        if (::deleteFlowController.isInitialized) {
            deleteFlowController.onConsentResult(result.resultCode)
        }
    }

    private val openUsbTreeLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            try {
                try {
                    contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                    )
                } catch (_: SecurityException) {
                    contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION
                    )
                }
                saveUsbTreeUri(uri)
                loadDocumentDirectory(uri, resetStack = true)
            } catch (_: Exception) {
                Toast.makeText(this, "Không thể cấp quyền truy cập USB", Toast.LENGTH_SHORT).show()
            }
        }
    }

    companion object {
        const val EXTRA_PLAY_RANDOM = "extra_play_random"
        private const val PREFS_RANDOM = "random_play"
        private const val KEY_RANDOM_ROOT_PATH = "random_root_path"
        private const val PREFS_USB = "usb_access"
        private const val KEY_USB_TREE_URI = "usb_tree_uri"
        private const val PREFS_BROWSER_VIEW = "browser_view"
        private const val KEY_IS_GRID_VIEW = "is_grid_view"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_directory_browser)
        isGridView = getSharedPreferences(PREFS_BROWSER_VIEW, Context.MODE_PRIVATE)
            .getBoolean(KEY_IS_GRID_VIEW, false)
        
        tvItemCount = findViewById(R.id.tv_item_count)
        btnPlayAll = findViewById(R.id.btn_play_all)
        btnPlayRandom = findViewById(R.id.btn_play_random)
        breadcrumbContainer = findViewById(R.id.breadcrumb_container)
        deleteFlowController = VideoDeleteFlowController(
            context = this,
            scope = lifecycleScope,
            consentLauncher = deleteConsentLauncher,
            onDeleted = { refreshCurrentListingAfterDeletion() }
        )
        deleteFlowController.restoreState(savedInstanceState)
        lastSeenDeletionRevision = VideoDeletionHelper.getDeletionRevision()
        
        setupToolbar()
        setupRecyclerView()
        
        val swipeRefresh = findViewById<androidx.swiperefreshlayout.widget.SwipeRefreshLayout>(R.id.swipeRefreshLayout)
        swipeRefresh.setOnRefreshListener {
            com.example.memeplayer.browser.LocalDirectoryTreeScanner.invalidateAll()
            com.example.memeplayer.browser.DocumentDirectoryTreeScanner.invalidateAll()
            val documentRootUri = currentTreeRoot?.uri
            if (isShowingDocumentTree && documentRootUri != null) {
                loadDocumentDirectory(documentRootUri, resetStack = false, forceRefresh = true)
            } else if (!isShowingMediaFiles) {
                loadDirectory(currentDirectory, forceRefresh = true)
            } else {
                loadMediaFiles()
            }
        }
        
        loadMediaFiles()

        if (intent.getBooleanExtra(EXTRA_PLAY_RANDOM, false)) {
            playRandomFromConfiguredFolder()
        }
    }
     
     private fun setupToolbar() {
         toolbar = findViewById(R.id.toolbar)
         setSupportActionBar(toolbar)
         supportActionBar?.setDisplayHomeAsUpEnabled(false) // Custom icon already handled in XML
         supportActionBar?.setDisplayShowHomeEnabled(false)
         supportActionBar?.setDisplayShowTitleEnabled(false) // Use custom TextView
         
         toolbar.setNavigationOnClickListener {
             onBackPressedDispatcher.onBackPressed()
         }
     }
     
     // Removed setupSwipeRefresh

    private fun setupRecyclerView() {
        recyclerView = findViewById(R.id.recyclerView)
        updateLayoutManager()
        
        adapter = VideoFileAdapter(
            onItemClick = { fileItem ->
                when (fileItem.kind) {
                    FileItemKind.BrowseFolders -> loadDirectory(currentDirectory)
                    FileItemKind.UsbStorages -> showUsbStorageOptions()
                    FileItemKind.ChooseUsbFolder -> chooseUsbFolder()
                    FileItemKind.BackToMediaFiles -> loadMediaFiles()
                    FileItemKind.ParentDirectory, FileItemKind.DocumentParentDirectory, FileItemKind.TreeParentDirectory -> navigateTreeParent()
                    FileItemKind.Directory -> fileItem.file?.let(::loadDirectory)
                    FileItemKind.DocumentDirectory -> fileItem.treeNodeKey?.let { openTreeNode(fileItem) } ?: fileItem.uri?.let { loadDocumentDirectory(it, resetStack = true) }
                    FileItemKind.TreeDirectory -> openTreeNode(fileItem)
                    FileItemKind.VideoFile -> playVideoItem(fileItem)
                }
            },
            onVideoActionClick = { fileItem ->
                showVideoFileOptions(fileItem)
            }
        )
        adapter.setGridMode(isGridView)
        recyclerView.adapter = adapter
    }
    
    private fun updateLayoutManager() {
        recyclerView.layoutManager = if (isGridView) {
            GridLayoutManager(this, 2)
        } else {
            LinearLayoutManager(this)
        }
        if (::adapter.isInitialized) {
            adapter.setGridMode(isGridView)
        }
    }
    
    private fun updateToolbarTitle() {
        breadcrumbContainer.removeAllViews()
        val inflater = android.view.LayoutInflater.from(this)
        
        // Root icon
        val rootIcon = inflater.inflate(R.layout.item_breadcrumb_icon, breadcrumbContainer, false) as android.widget.ImageView
        rootIcon.setImageResource(if (isShowingDocumentTree) R.drawable.ic_storage else R.drawable.ic_folder)
        rootIcon.setOnClickListener {
            if (isShowingDocumentTree) {
                navigateToTreeRoot()
            } else {
                if (isShowingMediaFiles) loadMediaFiles() else navigateToTreeRoot()
            }
        }
        breadcrumbContainer.addView(rootIcon)

        if (isShowingMediaFiles) {
            addBreadcrumbChevron(inflater)
            addBreadcrumbText(inflater, "Thư mục Media", true)
            return
        }

        val breadcrumbNodes = currentTreePathKeys.mapNotNull { key -> currentTreeIndex[key] }
        breadcrumbNodes.forEachIndexed { index, node ->
            addBreadcrumbChevron(inflater)
            val isLast = index == breadcrumbNodes.lastIndex
            val tv = addBreadcrumbText(inflater, node.name, isLast)
            if (!isLast) {
                tv.setOnClickListener { navigateToTreeNode(node.key) }
            }
        }
    }

    private fun addBreadcrumbChevron(inflater: android.view.LayoutInflater) {
        val chevron = inflater.inflate(R.layout.item_breadcrumb_chevron, breadcrumbContainer, false)
        breadcrumbContainer.addView(chevron)
    }

    private fun addBreadcrumbText(inflater: android.view.LayoutInflater, text: String, isLast: Boolean): TextView {
        val tv = inflater.inflate(if (isLast) R.layout.item_breadcrumb_text_active else R.layout.item_breadcrumb_text_inactive, breadcrumbContainer, false) as TextView
        tv.text = text
        breadcrumbContainer.addView(tv)
        return tv
    }

    private fun getUsbStorages(): List<File> {
        val usbStorages = mutableListOf<File>()
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                val storageManager = getSystemService(Context.STORAGE_SERVICE) as StorageManager
                val storageVolumes = storageManager.storageVolumes
                
                for (volume in storageVolumes) {
                    if (volume.isRemovable && !volume.isPrimary) {
                        // Try to get the path for removable storage
                        val volumePath = getVolumePath(volume)
                        if (volumePath != null) {
                            val usbDir = File(volumePath)
                            if (usbDir.exists() && usbDir.canRead()) {
                                usbStorages.add(usbDir)
                            }
                        }
                    }
                }
            }
            
            // Fallback: Check common USB mount points
            val commonUsbPaths = listOf(
                "/storage/usbotg",
                "/storage/usb",
                "/mnt/usb",
                "/mnt/usbotg",
                "/storage/sda1",
                "/storage/sdb1",
                "/storage/sdc1",
                "/storage/sdd1",
                "/mnt/media_rw",
                "/storage/extSdCard",
                "/storage/external_SD",
                "/storage/removable"
            )
            
            // Also check /storage directory for any removable storage
            try {
                val storageDir = File("/storage")
                if (storageDir.exists() && storageDir.isDirectory) {
                    storageDir.listFiles()?.forEach { dir ->
                        if (dir.isDirectory && dir.canRead() && 
                            !dir.name.equals("emulated", ignoreCase = true) &&
                            !dir.name.equals("self", ignoreCase = true) &&
                            !usbStorages.contains(dir)) {
                            usbStorages.add(dir)
                        }
                    }
                }
            } catch (e: Exception) {
                // Ignore errors
            }
            
            for (path in commonUsbPaths) {
                val usbDir = File(path)
                if (usbDir.exists() && usbDir.canRead() && !usbStorages.contains(usbDir)) {
                    usbStorages.add(usbDir)
                }
            }
            
        } catch (e: Exception) {
            // Ignore errors in USB detection
        }
        return usbStorages
    }
    
    @RequiresApi(Build.VERSION_CODES.N)
     private fun getVolumePath(volume: StorageVolume): String? {
         if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
             return volume.directory?.absolutePath
         }
         return try {
             val getPathMethod = volume.javaClass.getMethod("getPath")
             getPathMethod.invoke(volume) as? String
         } catch (e: Exception) {
             null
         }
     }
     
     private fun showUsbStorageOptions() {
         val usbStorages = getUsbStorages()
         if (usbStorages.isEmpty()) {
             androidx.appcompat.app.AlertDialog.Builder(this)
                 .setTitle("USB Storage không khả dụng")
                 .setMessage("Không tìm thấy USB storage nào.\n\nHướng dẫn:\n• Đảm bảo USB đã được cắm vào điện thoại\n• Kiểm tra USB có hỗ trợ OTG không\n• Thử rút và cắm lại USB\n• Một số thiết bị cần bật chế độ OTG trong cài đặt")
                 .setPositiveButton("Chọn thư mục USB") { _, _ ->
                     chooseUsbFolder()
                 }
                 .setNeutralButton("Thử lại") { _, _ ->
                     showUsbStorageOptions()
                 }
                 .setNegativeButton("Đóng", null)
                 .show()
             return
         }
         
         // Always show selection dialog to allow choosing SAF or local storage
         val options = usbStorages.mapIndexed { index, file ->
             val name = file.name
             if (name.contains("sdcard", ignoreCase = true) || name.contains("sd", ignoreCase = true)) {
                 "💾 Thẻ nhớ SD: $name"
             } else {
                 "💾 USB ngoài: $name"
             }
         }.toMutableList()

         options.add("📂 Chọn thư mục USB")
         val optionsArray = options.toTypedArray()
         
         androidx.appcompat.app.AlertDialog.Builder(this)
             .setTitle("Chọn bộ nhớ ngoài")
             .setItems(optionsArray) { _, which ->
                 if (which == usbStorages.size) {
                     chooseUsbFolder()
                     return@setItems
                 }
                 loadDirectory(usbStorages[which])
             }
             .setNegativeButton("Hủy", null)
             .show()
     }

    private var scanJob: kotlinx.coroutines.Job? = null
    private var scanGeneration: Long = 0L
    private var lastSeenDeletionRevision: Long = 0L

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
            refreshCurrentListingAfterDeletion()
        }
    }

    private fun loadMediaFiles() {
        val swipeRefresh = findViewById<androidx.swiperefreshlayout.widget.SwipeRefreshLayout>(R.id.swipeRefreshLayout)
        swipeRefresh.isRefreshing = true
        isShowingMediaFiles = true
        isShowingDocumentTree = false
        currentTreeRoot = null
        currentTreeIndex = emptyMap()
        currentTreePathKeys.clear()
        updateToolbarTitle()
        supportActionBar?.title = "Video trên thiết bị"

        scanJob?.cancel()
        val generation = ++scanGeneration
        scanJob = lifecycleScope.launch(Dispatchers.IO) {
            try {
                val items = queryMediaAndStorageItems()
                withContext(Dispatchers.Main) {
                    if (generation != scanGeneration || isFinishing || isDestroyed) return@withContext
                    allFiles = items
                    adapter.updateItems(items)
                    updateItemCount(items)
                    bindMediaFilesActionButtons(items)
                    swipeRefresh.isRefreshing = false
                }
            } catch (_: kotlinx.coroutines.CancellationException) {
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    if (generation != scanGeneration || isFinishing || isDestroyed) return@withContext
                    swipeRefresh.isRefreshing = false
                    Toast.makeText(this@DirectoryBrowserActivity, "Không thể tải video: ${e.message}", Toast.LENGTH_SHORT).show()
                    loadDirectory(currentDirectory)
                }
            }
        }
    }

    private fun queryMediaAndStorageItems(): List<FileItem> {
        val items = mutableListOf<FileItem>()
        val projection = arrayOf(
            MediaStore.Video.Media._ID,
            MediaStore.Video.Media.DISPLAY_NAME,
            MediaStore.Video.Media.DATA,
            MediaStore.Video.Media.SIZE,
            MediaStore.Video.Media.DURATION
        )
        val uris = listOf(
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            MediaStore.Video.Media.INTERNAL_CONTENT_URI
        )

        for (uri in uris) {
            val cursor = contentResolver.query(
                uri,
                projection,
                null,
                null,
                "${MediaStore.Video.Media.DISPLAY_NAME} ASC"
            )
            cursor?.use {
                val idColumn = it.getColumnIndexOrThrow(MediaStore.Video.Media._ID)
                val dataColumn = it.getColumnIndexOrThrow(MediaStore.Video.Media.DATA)
                val nameColumn = it.getColumnIndexOrThrow(MediaStore.Video.Media.DISPLAY_NAME)
                val sizeColumn = it.getColumnIndexOrThrow(MediaStore.Video.Media.SIZE)
                val durationColumn = it.getColumnIndexOrThrow(MediaStore.Video.Media.DURATION)

                while (it.moveToNext()) {
                    val id = it.getLong(idColumn)
                    val filePath = it.getString(dataColumn).orEmpty()
                    val fileName = it.getString(nameColumn).orEmpty()
                    val fileSize = it.getLong(sizeColumn)
                    val duration = it.getLong(durationColumn)

                    val contentUri = ContentUris.withAppendedId(uri, id)
                    val folderName = filePath.substringBeforeLast('/', missingDelimiterValue = "")
                        .substringAfterLast('/', missingDelimiterValue = "Unknown")
                    val sizeText = formatFileSize(fileSize)
                    val durationText = formatDuration(duration)
                    val storageType = if (filePath.contains("/storage/emulated/0/")) "📱 Bộ nhớ trong" else "💾 Ổ nhớ ngoài"
                    val displayName = "🎬 ${fileName.substringBeforeLast('.')}\n📁 $folderName • $storageType\n⏱️ $durationText • 📦 $sizeText"
                    val file = filePath.takeIf { it.isNotBlank() }?.let { File(it) }
                    items.add(
                        FileItem(
                            file = file,
                            uri = contentUri,
                            displayName = displayName,
                            isDirectory = false,
                            isParentDirectory = false,
                            kind = FileItemKind.VideoFile
                        )
                    )
                }
            }
        }

        items.add(
            0,
            FileItem(
                file = currentDirectory,
                displayName = "📂 Duyệt thư mục",
                isDirectory = true,
                isParentDirectory = false,
                kind = FileItemKind.BrowseFolders
            )
        )
        items.add(
            1,
            FileItem(
                displayName = "📂 Chọn thư mục USB",
                isDirectory = true,
                isParentDirectory = false,
                kind = FileItemKind.ChooseUsbFolder
            )
        )

        val savedUsb = loadUsbTreeUri()
        if (savedUsb != null) {
            items.add(
                1,
                FileItem(
                    uri = savedUsb,
                    displayName = "💾 USB (đã cấp quyền)",
                    isDirectory = true,
                    isParentDirectory = false,
                    kind = FileItemKind.DocumentDirectory,
                    secondaryText = "Quét sâu toàn bộ thư mục USB"
                )
            )
        }

        val usbStorages = getUsbStorages()
        if (usbStorages.isNotEmpty()) {
            items.add(
                1,
                FileItem(
                    file = usbStorages[0],
                    displayName = "💾 Thiết bị lưu trữ (${usbStorages.size} thiết bị)",
                    isDirectory = true,
                    isParentDirectory = false,
                    kind = FileItemKind.UsbStorages
                )
            )
        }

        return items
    }
    
    private fun formatFileSize(bytes: Long): String {
        val kb = bytes / 1024.0
        val mb = kb / 1024.0
        val gb = mb / 1024.0
        
        return when {
            gb >= 1 -> String.format("%.1f GB", gb)
            mb >= 1 -> String.format("%.1f MB", mb)
            else -> String.format("%.0f KB", kb)
        }
    }
    
    private fun formatDuration(milliseconds: Long): String {
        val seconds = milliseconds / 1000
        val minutes = seconds / 60
        val hours = minutes / 60
        
        return when {
            hours > 0 -> String.format("%d:%02d:%02d", hours, minutes % 60, seconds % 60)
            else -> String.format("%d:%02d", minutes, seconds % 60)
        }
    }

    private fun loadDirectory(directory: File, forceRefresh: Boolean = false) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
            showManageStoragePermissionDialog()
            return
        }
        val swipeRefresh = findViewById<androidx.swiperefreshlayout.widget.SwipeRefreshLayout>(R.id.swipeRefreshLayout)
        swipeRefresh.isRefreshing = true
        scanJob?.cancel()
        val generation = ++scanGeneration
        scanJob = lifecycleScope.launch(Dispatchers.IO) {
            try {
                val treeRoot = LocalDirectoryTreeScanner.scan(directory, forceRefresh)
                withContext(Dispatchers.Main) {
                    if (generation != scanGeneration || isFinishing || isDestroyed) return@withContext
                    if (treeRoot == null) {
                        Toast.makeText(this@DirectoryBrowserActivity, "Không thể quét thư mục đã chọn", Toast.LENGTH_SHORT).show()
                    } else {
                        isShowingMediaFiles = false
                        isShowingDocumentTree = false
                        currentTreeRoot = treeRoot
                        currentTreeIndex = indexDirectoryTree(treeRoot)
                        currentTreePathKeys.clear()
                        currentTreePathKeys.add(treeRoot.key)
                        renderCurrentTreeNode()
                    }
                    swipeRefresh.isRefreshing = false
                }
            } catch (_: kotlinx.coroutines.CancellationException) {
            } catch (e: Exception) {
                withContext(Dispatchers.Main) {
                    if (generation != scanGeneration || isFinishing || isDestroyed) return@withContext
                    Toast.makeText(this@DirectoryBrowserActivity, "Không thể truy cập thư mục: ${e.message}", Toast.LENGTH_SHORT).show()
                    swipeRefresh.isRefreshing = false
                }
            }
        }
    }

    private fun showManageStoragePermissionDialog() {
        AlertDialog.Builder(this)
            .setTitle(getString(R.string.manage_storage_permission_title))
            .setMessage(getString(R.string.manage_storage_permission_desc))
            .setPositiveButton(getString(R.string.manage_storage_permission_positive)) { _, _ ->
                try {
                    val intent = Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                        data = Uri.parse("package:$packageName")
                    }
                    startActivity(intent)
                } catch (e: Exception) {
                    val intent = Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                    startActivity(intent)
                }
            }
            .setNegativeButton(getString(R.string.manage_storage_permission_negative), null)
            .setCancelable(false)
            .show()
    }

    private fun playVideo(file: File) {
        val intent = Intent(this, VideoPlayerActivity::class.java).apply {
            data = Uri.fromFile(file)
        }
        startActivity(intent)
    }

    private fun playVideoItem(item: FileItem) {
        val uri = item.uri
        val file = item.file
        if (uri != null) {
            val intent = Intent(this, VideoPlayerActivity::class.java).apply {
                data = uri
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(intent)
            return
        }
        if (file != null) {
            playVideo(file)
            return
        }
        Toast.makeText(this, "Không thể mở video", Toast.LENGTH_SHORT).show()
    }

    private fun renderCurrentTreeNode() {
        val node = currentTreePathKeys.lastOrNull()?.let { currentTreeIndex[it] } ?: return
        node.file?.let { currentDirectory = it }
        updateToolbarTitle()

        val items = mutableListOf<FileItem>()
        items.add(
            FileItem(
                displayName = "🔙 Quay lại danh sách video",
                isDirectory = true,
                isParentDirectory = true,
                kind = FileItemKind.BackToMediaFiles,
                secondaryText = "Danh sách Media"
            )
        )

        if (currentTreePathKeys.size > 1) {
            items.add(
                FileItem(
                    displayName = ".. (Thư mục cha)",
                    isDirectory = true,
                    isParentDirectory = true,
                    kind = FileItemKind.TreeParentDirectory,
                    secondaryText = "Điều hướng lên cấp trên"
                )
            )
        }

        node.childDirectories.forEach { child ->
            val folderMeta = buildList {
                if (child.totalFolderCount > 0) add("${child.totalFolderCount} thư mục con")
                add("${child.totalVideoCount} video")
            }.joinToString(" • ")
            items.add(
                FileItem(
                    file = child.file,
                    uri = child.uri,
                    displayName = child.name,
                    isDirectory = true,
                    kind = FileItemKind.TreeDirectory,
                    secondaryText = if (child.relativePath.isBlank()) "Thư mục hiện tại" else child.relativePath,
                    metaText = folderMeta,
                    treeNodeKey = child.key
                )
            )
        }

        node.allVideos.forEach { video ->
            items.add(
                video.toFileItemForNode(node)
            )
        }

        btnPlayAll.setOnClickListener {
            val firstVideo = node.allVideos.firstOrNull()
            if (firstVideo == null) {
                Toast.makeText(this, "Không tìm thấy video để phát", Toast.LENGTH_SHORT).show()
            } else {
                playVideoEntry(firstVideo, node)
            }
        }

        btnPlayRandom.setOnClickListener {
            val allVideos = node.allVideos
            if (allVideos.isEmpty()) {
                Toast.makeText(this, "Không tìm thấy video nào để phát ngẫu nhiên", Toast.LENGTH_SHORT).show()
            } else {
                val sourceKey = node.file?.absolutePath ?: node.key
                launchSmartRandomEntries(sourceKey, allVideos)
            }
        }

        allFiles = items
        adapter.updateItems(items)
        updateItemCount(items)
    }

    private fun navigateToTreeRoot() {
        val root = currentTreeRoot ?: run {
            loadMediaFiles()
            return
        }
        currentTreePathKeys.clear()
        currentTreePathKeys.add(root.key)
        renderCurrentTreeNode()
    }

    private fun navigateToTreeNode(nodeKey: String) {
        if (!currentTreeIndex.containsKey(nodeKey)) return
        while (currentTreePathKeys.isNotEmpty() && currentTreePathKeys.last() != nodeKey) {
            currentTreePathKeys.removeAt(currentTreePathKeys.lastIndex)
        }
        if (currentTreePathKeys.isEmpty()) {
            currentTreePathKeys.add(nodeKey)
        }
        renderCurrentTreeNode()
    }

    private fun openTreeNode(item: FileItem) {
        val nodeKey = item.treeNodeKey ?: return
        if (!currentTreeIndex.containsKey(nodeKey)) return
        currentTreePathKeys.add(nodeKey)
        renderCurrentTreeNode()
    }

    private fun navigateTreeParent() {
        if (currentTreePathKeys.size <= 1) {
            loadMediaFiles()
            return
        }
        currentTreePathKeys.removeAt(currentTreePathKeys.lastIndex)
        renderCurrentTreeNode()
    }

    private fun playVideoEntry(
        video: DirectoryVideoEntry,
        node: DirectoryTreeNode? = null,
        overridePlaylist: List<DirectoryVideoEntry>? = null
    ) {
        val videoItem = FileItem(
            file = video.file,
            uri = video.uri,
            displayName = video.name,
            isDirectory = false,
            kind = FileItemKind.VideoFile
        )
        val sourceList = overridePlaylist ?: node?.allVideos.orEmpty()
        val playlistEntries = sourceList.map { entry ->
            PlayerPlaylistEntry(
                uriString = (entry.uri ?: entry.file?.let(Uri::fromFile))?.toString().orEmpty(),
                title = entry.name.substringBeforeLast('.'),
                subtitle = entry.relativeDirectoryPath.ifBlank { "Thư mục hiện tại" }
            )
        }.filter { it.uriString.isNotBlank() }

        if (playlistEntries.isNotEmpty()) {
            startPlayerWithPlaylist(
                item = videoItem,
                playlistEntries = playlistEntries,
                playlistTitle = if (overridePlaylist != null) "Phát ngẫu nhiên" else if (node?.name?.isNotBlank() == true) node.name else "Folder Queue"
            )
        } else {
            playVideoItem(videoItem)
        }
    }

    private fun startPlayerWithPlaylist(
        item: FileItem,
        playlistEntries: List<PlayerPlaylistEntry>,
        playlistTitle: String,
        discoverySourceKey: String? = null,
        discoveryTotalCount: Int = 0
    ) {
        val uri = item.uri ?: item.file?.let(Uri::fromFile)
        if (uri == null) {
            Toast.makeText(this, "Không thể mở video", Toast.LENGTH_SHORT).show()
            return
        }

        val intent = Intent(this, VideoPlayerActivity::class.java).apply {
            data = uri
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            if (!discoverySourceKey.isNullOrBlank()) {
                putExtra(VideoPlayerActivity.EXTRA_DISCOVERY_SOURCE_KEY, discoverySourceKey)
                putExtra(VideoPlayerActivity.EXTRA_DISCOVERY_TOTAL_COUNT, discoveryTotalCount)
            }
        }
        PlayerPlaylistResolver.attachPlaylist(intent, playlistTitle, playlistEntries)
        startActivity(intent)
    }

    private fun bindMediaFilesActionButtons(items: List<FileItem>) {
        val videoItems = items.filter { !it.isDirectory && it.kind == FileItemKind.VideoFile }
        btnPlayAll.setOnClickListener {
            val first = videoItems.firstOrNull()
            if (first == null) {
                Toast.makeText(this, "Không tìm thấy video để phát", Toast.LENGTH_SHORT).show()
            } else {
                val entries = videoItems.mapNotNull { it.toPlayerPlaylistEntry() }
                startPlayerWithPlaylist(first, entries, "All Device Videos")
            }
        }
        btnPlayRandom.setOnClickListener {
            if (videoItems.isEmpty()) {
                Toast.makeText(this, "Không tìm thấy video nào để phát ngẫu nhiên", Toast.LENGTH_SHORT).show()
            } else {
                launchSmartRandomFileItems("mediastore_all", videoItems)
            }
        }
    }

    private fun FileItem.toPlayerPlaylistEntry(): PlayerPlaylistEntry? {
        val uriStr = (uri ?: file?.let(Uri::fromFile))?.toString().orEmpty()
        if (uriStr.isBlank()) return null
        val cleanTitle = displayName.lineSequence().firstOrNull()?.removePrefix("🎬 ")?.trim().orEmpty()
        return PlayerPlaylistEntry(
            uriString = uriStr,
            title = cleanTitle.ifBlank { displayName },
            subtitle = secondaryText.ifBlank { "Device Library" }
        )
    }

    private fun launchSmartRandomEntries(
        sourceKey: String,
        allVideos: List<DirectoryVideoEntry>,
        finishAfterLaunch: Boolean = false
    ) {
        val byUri = linkedMapOf<String, DirectoryVideoEntry>()
        allVideos.forEach { entry ->
            val u = (entry.uri ?: entry.file?.let(Uri::fromFile))?.toString().orEmpty()
            if (u.isNotBlank() && !byUri.containsKey(u)) byUri[u] = entry
        }
        if (byUri.isEmpty()) return
        val discovery = com.example.memeplayer.core_lib.discovery.DiscoverySessionManager(this)
        val (orderedUris, progress) = discovery.buildSmartRandomQueue(sourceKey, byUri.keys.toList())
        val orderedEntries = orderedUris.mapNotNull { byUri[it] }
        if (orderedEntries.isEmpty()) return

        val first = orderedEntries.first()
        val videoItem = FileItem(
            file = first.file,
            uri = first.uri,
            displayName = first.name,
            isDirectory = false,
            kind = FileItemKind.VideoFile
        )
        val playlistEntries = orderedEntries.map { entry ->
            PlayerPlaylistEntry(
                uriString = (entry.uri ?: entry.file?.let(Uri::fromFile))?.toString().orEmpty(),
                title = entry.name.substringBeforeLast('.'),
                subtitle = entry.relativeDirectoryPath.ifBlank { "Thư mục hiện tại" }
            )
        }.filter { it.uriString.isNotBlank() }

        Toast.makeText(
            this,
            "Smart Random • ${progress.seenCount}/${progress.totalCount} explored (Cycle ${progress.cycleNumber})",
            Toast.LENGTH_SHORT
        ).show()
        startPlayerWithPlaylist(
            item = videoItem,
            playlistEntries = playlistEntries,
            playlistTitle = "Smart Random",
            discoverySourceKey = sourceKey,
            discoveryTotalCount = progress.totalCount
        )
        if (finishAfterLaunch) finish()
    }

    private fun launchSmartRandomFileItems(
        sourceKey: String,
        videoItems: List<FileItem>,
        finishAfterLaunch: Boolean = false
    ) {
        val byUri = linkedMapOf<String, FileItem>()
        videoItems.forEach { item ->
            val u = (item.uri ?: item.file?.let(Uri::fromFile))?.toString().orEmpty()
            if (u.isNotBlank() && !byUri.containsKey(u)) byUri[u] = item
        }
        if (byUri.isEmpty()) return
        val discovery = com.example.memeplayer.core_lib.discovery.DiscoverySessionManager(this)
        val (orderedUris, progress) = discovery.buildSmartRandomQueue(sourceKey, byUri.keys.toList())
        val orderedItems = orderedUris.mapNotNull { byUri[it] }
        if (orderedItems.isEmpty()) return

        val playlistEntries = orderedItems.mapNotNull { it.toPlayerPlaylistEntry() }
        Toast.makeText(
            this,
            "Smart Random • ${progress.seenCount}/${progress.totalCount} explored (Cycle ${progress.cycleNumber})",
            Toast.LENGTH_SHORT
        ).show()
        startPlayerWithPlaylist(
            item = orderedItems.first(),
            playlistEntries = playlistEntries,
            playlistTitle = "Smart Random",
            discoverySourceKey = sourceKey,
            discoveryTotalCount = progress.totalCount
        )
        if (finishAfterLaunch) finish()
    }

    private fun DirectoryVideoEntry.toFileItemForNode(node: DirectoryTreeNode): FileItem {
        val folderLabel = relativePathFromNode(node, this).ifBlank { "Thư mục hiện tại" }
        return FileItem(
            file = file,
            uri = uri,
            displayName = name.substringBeforeLast('.'),
            isDirectory = false,
            kind = FileItemKind.VideoFile,
            secondaryText = folderLabel,
            metaText = formatFileSize(sizeBytes)
        )
    }

    private fun relativePathFromNode(node: DirectoryTreeNode, video: DirectoryVideoEntry): String {
        val nodePath = node.relativePath.trim('/')
        val videoPath = video.relativeDirectoryPath.trim('/')
        if (videoPath.isBlank()) return ""
        if (nodePath.isBlank()) return videoPath
        return videoPath.removePrefix("$nodePath/").takeIf { it != videoPath } ?: ""
    }

    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        menuInflater.inflate(R.menu.directory_browser_menu, menu)
        menu?.findItem(R.id.action_toggle_view)
            ?.setIcon(if (isGridView) R.drawable.ic_view_list else R.drawable.ic_view_grid)
        
        val searchItem = menu?.findItem(R.id.action_search)
        val searchView = searchItem?.actionView as? SearchView
        
        searchView?.setOnQueryTextListener(object : SearchView.OnQueryTextListener {
            override fun onQueryTextSubmit(query: String?): Boolean {
                return false
            }
            
            override fun onQueryTextChange(newText: String?): Boolean {
                filterFiles(newText ?: "")
                return true
            }
        })
        
        return true
    }
    
    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            android.R.id.home -> {
                if (isShowingMediaFiles) {
                    finish()
                } else {
                    navigateTreeParent()
                }
                true
            }
            R.id.action_toggle_view -> {
                isGridView = !isGridView
                getSharedPreferences(PREFS_BROWSER_VIEW, Context.MODE_PRIVATE)
                    .edit()
                    .putBoolean(KEY_IS_GRID_VIEW, isGridView)
                    .apply()
                updateLayoutManager()
                item.setIcon(if (isGridView) R.drawable.ic_view_list else R.drawable.ic_view_grid)
                true
            }
            R.id.action_set_random_folder -> {
                val currentNode = currentTreePathKeys.lastOrNull()?.let { currentTreeIndex[it] }
                val targetDir = currentNode?.file ?: currentTreeRoot?.file
                if (isShowingMediaFiles || isShowingDocumentTree || targetDir == null) {
                    Toast.makeText(this, "Hãy vào chế độ duyệt thư mục cục bộ để chọn thư mục ngẫu nhiên", Toast.LENGTH_SHORT).show()
                    return true
                }
                saveRandomRootPath(targetDir)
                Toast.makeText(this, "Đã đặt thư mục ngẫu nhiên: ${targetDir.name}", Toast.LENGTH_SHORT).show()
                true
            }
            R.id.action_play_random -> {
                playRandomFromConfiguredFolder()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }
    
    private fun filterFiles(query: String) {
        val filteredItems = if (query.isEmpty()) {
            allFiles
        } else {
            allFiles.filter { item ->
                item.displayName.contains(query, ignoreCase = true)
            }
        }
        adapter.updateItems(filteredItems)
        updateItemCount(filteredItems)
    }
    
    override fun onBackPressed() {
        if (isShowingMediaFiles) {
            super.onBackPressed()
        } else {
            navigateTreeParent()
        }
    }

    private fun saveRandomRootPath(directory: File) {
        getSharedPreferences(PREFS_RANDOM, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_RANDOM_ROOT_PATH, directory.absolutePath)
            .apply()
    }

    private fun loadRandomRoot(): File? {
        val path = getSharedPreferences(PREFS_RANDOM, Context.MODE_PRIVATE)
            .getString(KEY_RANDOM_ROOT_PATH, null)
            ?: return null
        val dir = File(path)
        if (!dir.exists() || !dir.isDirectory || !dir.canRead()) return null
        return dir
    }

    private fun playRandomFromConfiguredFolder() {
        val node = if (!isShowingMediaFiles) {
            currentTreePathKeys.lastOrNull()?.let { currentTreeIndex[it] }
        } else {
            null
        }

        if (node != null) {
            val allVideos = node.allVideos
            if (allVideos.isEmpty()) {
                Toast.makeText(this, "Không tìm thấy video nào trong thư mục hiện tại để phát ngẫu nhiên", Toast.LENGTH_SHORT).show()
                return
            }
            val sourceKey = node.file?.absolutePath ?: node.key
            launchSmartRandomEntries(sourceKey, allVideos, finishAfterLaunch = true)
            return
        }

        // Fallback: sử dụng thư mục cấu hình sẵn, hoặc MediaStore toàn thiết bị nếu chưa đặt
        val root = loadRandomRoot()
        if (root == null) {
            lifecycleScope.launch(Dispatchers.IO) {
                val mediaItems = queryMediaAndStorageItems().filter { !it.isDirectory && it.kind == FileItemKind.VideoFile }
                withContext(Dispatchers.Main) {
                    if (mediaItems.isEmpty()) {
                        Toast.makeText(
                            this@DirectoryBrowserActivity,
                            "Chưa có video để phát ngẫu nhiên. Hãy duyệt thư mục để chọn nguồn.",
                            Toast.LENGTH_LONG
                        ).show()
                    } else {
                        launchSmartRandomFileItems("mediastore_all", mediaItems, finishAfterLaunch = true)
                    }
                }
            }
            return
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && !Environment.isExternalStorageManager()) {
            showManageStoragePermissionDialog()
            return
        }

        lifecycleScope.launch(Dispatchers.IO) {
            val treeRoot = LocalDirectoryTreeScanner.scan(root)
            withContext(Dispatchers.Main) {
                if (treeRoot == null || treeRoot.allVideos.isEmpty()) {
                    Toast.makeText(this@DirectoryBrowserActivity, "Không tìm thấy video nào trong thư mục ngẫu nhiên đã đặt", Toast.LENGTH_SHORT).show()
                    return@withContext
                }
                launchSmartRandomEntries(root.absolutePath, treeRoot.allVideos, finishAfterLaunch = true)
            }
        }
    }

    private fun chooseUsbFolder() {
        openUsbTreeLauncher.launch(null)
    }

    private fun saveUsbTreeUri(uri: Uri) {
        getSharedPreferences(PREFS_USB, Context.MODE_PRIVATE).edit()
            .putString(KEY_USB_TREE_URI, uri.toString())
            .apply()
    }

    private fun loadUsbTreeUri(): Uri? {
        val s = getSharedPreferences(PREFS_USB, Context.MODE_PRIVATE)
            .getString(KEY_USB_TREE_URI, null)
            ?: return null
        return try {
            Uri.parse(s)
        } catch (_: Exception) {
            null
        }
    }

    private fun loadDocumentDirectory(uri: Uri, resetStack: Boolean, forceRefresh: Boolean = false) {
        val swipeRefresh = findViewById<androidx.swiperefreshlayout.widget.SwipeRefreshLayout>(R.id.swipeRefreshLayout)
        swipeRefresh.isRefreshing = true
        scanJob?.cancel()
        val generation = ++scanGeneration
        scanJob = lifecycleScope.launch(Dispatchers.IO) {
            val treeRoot = DocumentDirectoryTreeScanner.scan(this@DirectoryBrowserActivity, uri, forceRefresh)
            withContext(Dispatchers.Main) {
                if (generation != scanGeneration || isFinishing || isDestroyed) return@withContext
                if (treeRoot == null) {
                    Toast.makeText(this@DirectoryBrowserActivity, "Thư mục USB không hợp lệ", Toast.LENGTH_SHORT).show()
                } else {
                    isShowingMediaFiles = false
                    isShowingDocumentTree = true
                    currentTreeRoot = treeRoot
                    currentTreeIndex = indexDirectoryTree(treeRoot)
                    if (resetStack || currentTreePathKeys.isEmpty()) {
                        currentTreePathKeys.clear()
                        currentTreePathKeys.add(treeRoot.key)
                    }
                    renderCurrentTreeNode()
                }
                swipeRefresh.isRefreshing = false
            }
        }
    }

    private fun showVideoFileOptions(item: FileItem) {
        val label = item.file?.name ?: item.displayName.lineSequence().firstOrNull().orEmpty().ifBlank { "Video" }
        AlertDialog.Builder(this)
            .setTitle(label)
            .setItems(
                arrayOf(
                    getString(R.string.browser_action_play),
                    getString(R.string.library_delete_video)
                )
            ) { _, which ->
                if (which == 0) {
                    playVideoItem(item)
                } else {
                    deleteFlowController.confirmAndDelete(
                        VideoDeleteTarget(
                            uri = item.uri,
                            file = item.file,
                            displayName = label
                        )
                    )
                }
            }
            .show()
    }

    private fun refreshCurrentListingAfterDeletion() {
        val documentRootUri = currentTreeRoot?.uri
        when {
            isShowingDocumentTree && documentRootUri != null ->
                loadDocumentDirectory(documentRootUri, resetStack = false, forceRefresh = true)
            !isShowingMediaFiles ->
                loadDirectory(currentTreeRoot?.file ?: currentDirectory, forceRefresh = true)
            else -> loadMediaFiles()
        }
    }

    private fun updateItemCount(items: List<FileItem>) {
        val videoCount = items.count { it.kind == FileItemKind.VideoFile }
        val folderCount = items.count { it.kind == FileItemKind.TreeDirectory || it.kind == FileItemKind.Directory || it.kind == FileItemKind.DocumentDirectory }
        val countText = mutableListOf<String>()
        if (folderCount > 0) countText.add("$folderCount Folders")
        if (videoCount > 0) countText.add("$videoCount Videos")
        tvItemCount.text = if (countText.isEmpty()) "0 Items" else countText.joinToString(" • ")
    }
}
