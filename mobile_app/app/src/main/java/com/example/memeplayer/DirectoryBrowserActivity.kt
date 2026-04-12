package com.example.memeplayer

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.view.Menu
import android.view.MenuItem
import android.view.View
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.widget.SearchView
import androidx.appcompat.widget.Toolbar
import androidx.documentfile.provider.DocumentFile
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

class DirectoryBrowserActivity : AppCompatActivity() {
    private lateinit var recyclerView: RecyclerView
    private lateinit var adapter: VideoFileAdapter
    private lateinit var toolbar: Toolbar
    // private lateinit var swipeRefreshLayout: SwipeRefreshLayout
    private var currentDirectory: File = Environment.getExternalStorageDirectory()
    private var allFiles = listOf<FileItem>()
    private var isGridView = true
    private var isShowingMediaFiles = false
    private var isShowingDocumentTree = false
    private val documentDirStack = mutableListOf<Uri>()

    private val openUsbTreeLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocumentTree()
    ) { uri ->
        if (uri != null) {
            try {
                contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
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
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_directory_browser)
        
        setupToolbar()
         setupSwipeRefresh()
        setupRecyclerView()
        loadMediaFiles()

        if (intent.getBooleanExtra(EXTRA_PLAY_RANDOM, false)) {
            playRandomFromConfiguredFolder()
        }
    }
     
     private fun setupToolbar() {
         toolbar = findViewById(R.id.toolbar)
         setSupportActionBar(toolbar)
         supportActionBar?.setDisplayHomeAsUpEnabled(true)
         supportActionBar?.setDisplayShowHomeEnabled(true)
         updateToolbarTitle()
     }
     
     private fun setupSwipeRefresh() {
        // SwipeRefreshLayout temporarily disabled
        // swipeRefreshLayout = findViewById<SwipeRefreshLayout>(R.id.swipeRefreshLayout)
        // swipeRefreshLayout.setColorSchemeResources(
        //     android.R.color.holo_blue_bright,
        //     android.R.color.holo_green_light,
        //     android.R.color.holo_orange_light
        // )
        // swipeRefreshLayout.setOnRefreshListener {
        //     loadDirectory(currentDirectory)
        //     swipeRefreshLayout.isRefreshing = false
        // }
    }

    private fun setupRecyclerView() {
        recyclerView = findViewById(R.id.recyclerView)
        updateLayoutManager()
        
        adapter = VideoFileAdapter { fileItem ->
            when (fileItem.kind) {
                FileItemKind.BrowseFolders -> loadDirectory(currentDirectory)
                FileItemKind.UsbStorages -> showUsbStorageOptions()
                FileItemKind.ChooseUsbFolder -> chooseUsbFolder()
                FileItemKind.BackToMediaFiles -> loadMediaFiles()
                FileItemKind.ParentDirectory, FileItemKind.Directory -> loadDirectory(fileItem.file ?: currentDirectory)
                FileItemKind.DocumentParentDirectory -> navigateDocumentParent()
                FileItemKind.DocumentDirectory -> fileItem.uri?.let { loadDocumentDirectory(it, resetStack = false) }
                FileItemKind.VideoFile -> playVideoItem(fileItem)
            }
        }
        recyclerView.adapter = adapter
    }
    
    private fun updateLayoutManager() {
        recyclerView.layoutManager = if (isGridView) {
            GridLayoutManager(this, 2)
        } else {
            LinearLayoutManager(this)
        }
    }
    
    private fun updateToolbarTitle() {
        supportActionBar?.title = if (isShowingDocumentTree) {
            val current = documentDirStack.lastOrNull()
            current?.lastPathSegment?.takeIf { it.isNotBlank() } ?: "USB"
        } else {
            val pathParts = currentDirectory.absolutePath.split("/")
            if (pathParts.size > 3) {
                ".../${pathParts.takeLast(2).joinToString("/")}"
            } else {
                currentDirectory.name.ifEmpty { "Thư mục gốc" }
            }
        }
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
         
         if (usbStorages.size == 1) {
             // Directly browse the single USB storage
             loadDirectory(usbStorages[0])
         } else {
             // Show selection dialog for multiple USB storages
             val options = usbStorages.mapIndexed { index, file ->
                 "💾 USB ${index + 1}: ${file.name}"
             }.toMutableList()

             options.add("📂 Chọn thư mục USB")
             val optionsArray = options.toTypedArray()
             
             androidx.appcompat.app.AlertDialog.Builder(this)
                 .setTitle("Chọn USB Storage")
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
     }

    private fun loadMediaFiles() {
        try {
            isShowingMediaFiles = true
            isShowingDocumentTree = false
            documentDirStack.clear()
            supportActionBar?.title = "Video trên thiết bị"
            
            val items = mutableListOf<FileItem>()
            
            // Query video files from MediaStore
            val projection = arrayOf(
                MediaStore.Video.Media._ID,
                MediaStore.Video.Media.DISPLAY_NAME,
                MediaStore.Video.Media.DATA,
                MediaStore.Video.Media.SIZE,
                MediaStore.Video.Media.DURATION
            )
            
            // Query both external and internal storage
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
                        val filePath = it.getString(dataColumn)
                        val fileName = it.getString(nameColumn)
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
            
            // Add option to browse folders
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
            
            // Add USB storage option if available
            val usbStorages = getUsbStorages()
            if (usbStorages.isNotEmpty()) {
                items.add(
                    1,
                    FileItem(
                        file = usbStorages[0],
                        displayName = "💾 USB Storage (${usbStorages.size} thiết bị)",
                        isDirectory = true,
                        isParentDirectory = false,
                        kind = FileItemKind.UsbStorages
                    )
                )
            } else {
                val savedUsb = loadUsbTreeUri()
                if (savedUsb != null) {
                    items.add(
                        1,
                        FileItem(
                            uri = savedUsb,
                            displayName = "💾 USB (đã cấp quyền)",
                            isDirectory = true,
                            isParentDirectory = false,
                            kind = FileItemKind.DocumentDirectory
                        )
                    )
                } else {
                    items.add(
                        1,
                        FileItem(
                            displayName = "📂 Chọn thư mục USB",
                            isDirectory = true,
                            isParentDirectory = false,
                            kind = FileItemKind.ChooseUsbFolder
                        )
                    )
                }
            }
            
            allFiles = items
            adapter.updateItems(items)
            
        } catch (e: Exception) {
            Toast.makeText(this, "Không thể tải video: ${e.message}", Toast.LENGTH_SHORT).show()
            loadDirectory(currentDirectory)
        }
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

    private fun loadDirectory(directory: File) {
        try {
            isShowingMediaFiles = false
            isShowingDocumentTree = false
            documentDirStack.clear()
            currentDirectory = directory
            updateToolbarTitle()
            
            val files = directory.listFiles()?.filter { file ->
                file.isDirectory || isVideoFile(file)
            }?.sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() }) ?: emptyList()
            
            val items = mutableListOf<FileItem>()
            
            // Add back to media files option
            items.add(
                FileItem(
                    file = currentDirectory,
                    displayName = "🔙 Quay lại danh sách video",
                    isDirectory = true,
                    isParentDirectory = true,
                    kind = FileItemKind.BackToMediaFiles
                )
            )
            
            // Add parent directory option if not at root
            if (directory.parent != null) {
                items.add(
                    FileItem(
                        file = File(directory.parent!!),
                        displayName = ".. (Thư mục cha)",
                        isDirectory = true,
                        isParentDirectory = true,
                        kind = FileItemKind.ParentDirectory
                    )
                )
            }
            
            // Add directories and video files
            files.forEach { file ->
                val displayName = if (file.isDirectory) {
                    "📁 ${file.name}"
                } else {
                    "🎬 ${file.nameWithoutExtension}"
                }
                items.add(
                    FileItem(
                        file = file,
                        displayName = displayName,
                        isDirectory = file.isDirectory,
                        isParentDirectory = false,
                        kind = if (file.isDirectory) FileItemKind.Directory else FileItemKind.VideoFile
                    )
                )
            }
            
            allFiles = items
            adapter.updateItems(items)
            
        } catch (e: Exception) {
            Toast.makeText(this, "Không thể truy cập thư mục: ${e.message}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun isVideoFile(file: File): Boolean {
        return RandomVideoPicker.isVideoFile(file)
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

    override fun onCreateOptionsMenu(menu: Menu?): Boolean {
        menuInflater.inflate(R.menu.directory_browser_menu, menu)
        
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
                } else if (currentDirectory.parent != null) {
                    loadDirectory(File(currentDirectory.parent!!))
                } else {
                    loadMediaFiles()
                }
                true
            }
            R.id.action_toggle_view -> {
                isGridView = !isGridView
                updateLayoutManager()
                item.setIcon(if (isGridView) R.drawable.ic_view_list else R.drawable.ic_view_grid)
                true
            }
            R.id.action_set_random_folder -> {
                if (isShowingMediaFiles) {
                    Toast.makeText(this, "Hãy vào chế độ duyệt thư mục để chọn thư mục ngẫu nhiên", Toast.LENGTH_SHORT).show()
                    return true
                }
                saveRandomRootPath(currentDirectory)
                Toast.makeText(this, "Đã đặt thư mục ngẫu nhiên: ${currentDirectory.name}", Toast.LENGTH_SHORT).show()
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
    }
    
    override fun onBackPressed() {
        if (isShowingDocumentTree) {
            if (documentDirStack.size > 1) {
                navigateDocumentParent()
            } else {
                loadMediaFiles()
            }
            return
        }
        if (isShowingMediaFiles) {
            super.onBackPressed()
        } else if (currentDirectory.parent != null) {
            loadDirectory(File(currentDirectory.parent!!))
        } else {
            loadMediaFiles()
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
        val root = if (!isShowingMediaFiles) currentDirectory else loadRandomRoot()
        if (root == null) {
            Toast.makeText(this, "Chưa đặt thư mục ngẫu nhiên. Hãy duyệt đến thư mục gốc rồi chọn “Đặt làm thư mục ngẫu nhiên”.", Toast.LENGTH_LONG).show()
            return
        }

        val randomFile = RandomVideoPicker.pickRandomVideoFile(root, Random.Default)
        if (randomFile == null) {
            Toast.makeText(this, "Không tìm thấy video trong thư mục đã chọn", Toast.LENGTH_SHORT).show()
            return
        }

        playVideo(randomFile)
        finish()
    }

    private fun chooseUsbFolder() {
        openUsbTreeLauncher.launch(null)
    }

    private fun saveUsbTreeUri(uri: Uri) {
        getSharedPreferences(PREFS_USB, Context.MODE_PRIVATE)
            .edit()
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

    private fun loadDocumentDirectory(uri: Uri, resetStack: Boolean) {
        val docDir = DocumentFile.fromTreeUri(this, uri)
        if (docDir == null || !docDir.isDirectory) {
            Toast.makeText(this, "Thư mục USB không hợp lệ", Toast.LENGTH_SHORT).show()
            return
        }

        isShowingMediaFiles = false
        isShowingDocumentTree = true

        if (resetStack) {
            documentDirStack.clear()
            documentDirStack.add(uri)
        } else {
            val last = documentDirStack.lastOrNull()
            if (last == null || last != uri) {
                documentDirStack.add(uri)
            }
        }

        updateToolbarTitle()

        val children = docDir.listFiles()
            .filter { it.isDirectory || (it.isFile && (it.name?.lowercase(Locale.ROOT)?.let { n -> n.endsWith(".mp4") || n.endsWith(".mkv") || n.endsWith(".avi") || n.endsWith(".mov") || n.endsWith(".wmv") || n.endsWith(".flv") || n.endsWith(".webm") || n.endsWith(".m4v") || n.endsWith(".3gp") } == true)) }
            .sortedWith(compareBy<DocumentFile> { !it.isDirectory }.thenBy { (it.name ?: "").lowercase(Locale.ROOT) })

        val items = mutableListOf<FileItem>()
        items.add(
            FileItem(
                displayName = "🔙 Quay lại danh sách video",
                isDirectory = true,
                isParentDirectory = true,
                kind = FileItemKind.BackToMediaFiles
            )
        )

        if (documentDirStack.size > 1) {
            items.add(
                FileItem(
                    uri = documentDirStack[documentDirStack.size - 2],
                    displayName = ".. (Thư mục cha)",
                    isDirectory = true,
                    isParentDirectory = true,
                    kind = FileItemKind.DocumentParentDirectory
                )
            )
        }

        for (child in children) {
            val name = child.name ?: if (child.isDirectory) "Thư mục" else "Video"
            val displayName = if (child.isDirectory) "📁 $name" else "🎬 ${name.substringBeforeLast('.')}"
            items.add(
                FileItem(
                    uri = child.uri,
                    displayName = displayName,
                    isDirectory = child.isDirectory,
                    isParentDirectory = false,
                    kind = if (child.isDirectory) FileItemKind.DocumentDirectory else FileItemKind.VideoFile
                )
            )
        }

        allFiles = items
        adapter.updateItems(items)
    }

    private fun navigateDocumentParent() {
        if (documentDirStack.size <= 1) {
            loadMediaFiles()
            return
        }
        documentDirStack.removeAt(documentDirStack.lastIndex)
        val parent = documentDirStack.lastOrNull()
        if (parent != null) {
            loadDocumentDirectory(parent, resetStack = false)
        } else {
            loadMediaFiles()
        }
    }
}

data class FileItem(
    val file: File? = null,
    val uri: Uri? = null,
    val displayName: String,
    val isDirectory: Boolean,
    val isParentDirectory: Boolean = false,
    val kind: FileItemKind = if (isDirectory) FileItemKind.Directory else FileItemKind.VideoFile
)

enum class FileItemKind {
    BrowseFolders,
    UsbStorages,
    ChooseUsbFolder,
    BackToMediaFiles,
    ParentDirectory,
    Directory,
    DocumentParentDirectory,
    DocumentDirectory,
    VideoFile
}
