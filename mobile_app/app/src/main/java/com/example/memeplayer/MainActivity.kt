package com.example.memeplayer

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.appcompat.app.AlertDialog
import android.view.Menu
import android.view.MenuItem
import android.widget.Toast
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.example.memeplayer.core_lib.update.AppUpdateDialogHelper
import com.example.memeplayer.fragments.HomeFragment
import com.example.memeplayer.fragments.LibraryFragment
import com.example.memeplayer.fragments.SettingsFragment
import com.google.android.material.bottomnavigation.BottomNavigationView

class MainActivity : AppCompatActivity() {
    private lateinit var bottomNav: BottomNavigationView
    private val STORAGE_PERMISSION_CODE = 100
    private var pendingHomeRefresh: Boolean = false
    
    private val readMediaVideoPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            Toast.makeText(this, "Đã cấp quyền truy cập video", Toast.LENGTH_SHORT).show()
            loadVideosFromStorage()
        } else {
            Toast.makeText(this, "Cần quyền truy cập video để hiển thị thư viện", Toast.LENGTH_LONG).show()
        }
    }

    private val notificationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { /* Notification permission is optional; no action needed on denial */ }

    private lateinit var appUpdateDialogHelper: AppUpdateDialogHelper
    private val installApkPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (::appUpdateDialogHelper.isInitialized) {
            appUpdateDialogHelper.onInstallPermissionResult()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("settings", Context.MODE_PRIVATE)
        val darkEnabled = prefs.getBoolean("darkMode", false)
        AppCompatDelegate.setDefaultNightMode(
            if (darkEnabled) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
        )
        enableEdgeToEdge()
        setContentView(R.layout.activity_main)
        ViewCompat.setOnApplyWindowInsetsListener(findViewById(R.id.main)) { v, insets ->
            val systemBars = insets.getInsets(WindowInsetsCompat.Type.systemBars())
            v.setPadding(systemBars.left, systemBars.top, systemBars.right, systemBars.bottom)
            insets
        }

        // Khởi tạo bottom navigation
        bottomNav = findViewById(R.id.bottom_navigation)
        bottomNav.setOnItemSelectedListener { item ->
            when(item.itemId) {
                R.id.nav_home -> loadFragment(HomeFragment())
                R.id.nav_library -> loadFragment(LibraryFragment())
                R.id.nav_settings -> loadFragment(SettingsFragment())
                else -> false
            }
        }

        // Mặc định hiển thị HomeFragment
        loadFragment(HomeFragment())
        
        // Kiểm tra và xin quyền file khi khởi động
        checkAndRequestStoragePermissions()
        requestNotificationPermissionIfNeeded()

        appUpdateDialogHelper = AppUpdateDialogHelper(
            context = this,
            scope = lifecycleScope,
            installPermissionLauncher = installApkPermissionLauncher,
            isUiAlive = { !isFinishing && !isDestroyed },
            lifecycle = lifecycle
        )
        if (savedInstanceState == null) {
            appUpdateDialogHelper.checkInBackground(force = false, showNoUpdateFeedback = false)
        }
    }

    private fun loadFragment(fragment: Fragment): Boolean {
        supportFragmentManager.beginTransaction()
            .replace(R.id.fragment_container, fragment)
            .commit()
        return true
    }

    override fun onCreateOptionsMenu(menu: Menu): Boolean {
        menuInflater.inflate(R.menu.top_menu, menu)
        return true
    }

    override fun onOptionsItemSelected(item: MenuItem): Boolean {
        return when (item.itemId) {
            R.id.action_search -> {
                Toast.makeText(this, "Tìm kiếm", Toast.LENGTH_SHORT).show()
                true
            }
            R.id.action_subtitle_settings -> {
                val intent = Intent(this, DefaultSubtitleSettingsActivity::class.java)
                startActivity(intent)
                true
            }
            R.id.action_about -> {
                Toast.makeText(this, "Về ứng dụng", Toast.LENGTH_SHORT).show()
                true
            }
            else -> super.onOptionsItemSelected(item)
        }
    }
    
    private fun checkAndRequestStoragePermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            if (!Environment.isExternalStorageManager()) {
                showManageStoragePermissionDialog()
            } else {
                loadVideosFromStorage()
            }
        } else {
            // Android 10 và thấp hơn
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.READ_EXTERNAL_STORAGE
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE),
                    STORAGE_PERMISSION_CODE
                )
            } else {
                loadVideosFromStorage()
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
            .setNegativeButton(getString(R.string.manage_storage_permission_negative)) { _, _ ->
                requestStandardStoragePermissions()
            }
            .setCancelable(false)
            .show()
    }

    private fun requestStandardStoragePermissions() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.READ_MEDIA_VIDEO
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                readMediaVideoPermissionLauncher.launch(Manifest.permission.READ_MEDIA_VIDEO)
            } else {
                loadVideosFromStorage()
            }
        } else {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.READ_EXTERNAL_STORAGE
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                ActivityCompat.requestPermissions(
                    this,
                    arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE),
                    STORAGE_PERMISSION_CODE
                )
            } else {
                loadVideosFromStorage()
            }
        }
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            if (ContextCompat.checkSelfPermission(
                    this,
                    Manifest.permission.POST_NOTIFICATIONS
                ) != PackageManager.PERMISSION_GRANTED
            ) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }
    
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == STORAGE_PERMISSION_CODE) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                Toast.makeText(this, "Đã cấp quyền đọc file", Toast.LENGTH_SHORT).show()
                loadVideosFromStorage()
            } else {
                Toast.makeText(this, "Cần quyền đọc file để hiển thị video", Toast.LENGTH_LONG).show()
            }
        }
    }
    
    private fun loadVideosFromStorage() {
        pendingHomeRefresh = true
        tryDispatchHomeRefresh()
    }

    fun consumePendingHomeRefresh(): Boolean {
        if (!pendingHomeRefresh) return false
        pendingHomeRefresh = false
        return true
    }

    private fun tryDispatchHomeRefresh() {
        val homeFragment = supportFragmentManager.findFragmentById(R.id.fragment_container) as? HomeFragment
        if (homeFragment != null && homeFragment.view != null) {
            pendingHomeRefresh = false
            homeFragment.loadAllVideos()
        }
    }

    override fun onPostResume() {
        super.onPostResume()
        if (hasStorageOrMediaPermission()) {
            loadVideosFromStorage()
        }
        tryDispatchHomeRefresh()
    }

    private fun hasStorageOrMediaPermission(): Boolean {
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
                Environment.isExternalStorageManager() ||
                    ContextCompat.checkSelfPermission(this, Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
            }
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                Environment.isExternalStorageManager() ||
                    ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
            }
            else -> {
                ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
            }
        }
    }
}
