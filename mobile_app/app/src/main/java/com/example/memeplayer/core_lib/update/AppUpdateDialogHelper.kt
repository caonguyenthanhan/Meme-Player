package com.example.memeplayer.core_lib.update

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.appcompat.app.AlertDialog
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.example.memeplayer.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

class AppUpdateDialogHelper(
    private val context: Context,
    private val scope: CoroutineScope,
    private val installPermissionLauncher: ActivityResultLauncher<Intent>,
    private val isUiAlive: () -> Boolean,
    lifecycle: Lifecycle? = null
) {
    private val updateManager = AppUpdateManager(context)
    private var pendingApkFile: File? = null
    private var activePromptDialog: AlertDialog? = null
    private var activeProgressDialog: AlertDialog? = null
    private var activePermissionDialog: AlertDialog? = null
    private var activeDownloadJob: Job? = null

    init {
        lifecycle?.addObserver(object : DefaultLifecycleObserver {
            override fun onDestroy(owner: LifecycleOwner) {
                dismissActiveDialogs()
            }
        })
    }

    fun dismissActiveDialogs() {
        activeDownloadJob?.cancel()
        activeDownloadJob = null
        safeDismiss(activePromptDialog)
        activePromptDialog = null
        safeDismiss(activeProgressDialog)
        activeProgressDialog = null
        safeDismiss(activePermissionDialog)
        activePermissionDialog = null
    }

    private fun safeDismiss(dialog: AlertDialog?) {
        if (dialog != null && dialog.isShowing) {
            runCatching { dialog.dismiss() }
        }
    }

    fun checkInBackground(force: Boolean, showNoUpdateFeedback: Boolean) {
        scope.launch {
            val result = updateManager.checkForUpdate(force = force)
            if (!isUiAlive()) return@launch
            when (result) {
                is UpdateCheckResult.UpdateAvailable -> showUpdatePrompt(result.release, result.currentVersion)
                is UpdateCheckResult.UpToDate -> if (showNoUpdateFeedback) {
                    Toast.makeText(
                        context,
                        context.getString(R.string.update_up_to_date, result.currentVersion),
                        Toast.LENGTH_SHORT
                    ).show()
                }
                is UpdateCheckResult.NoReleaseFound -> if (showNoUpdateFeedback) {
                    Toast.makeText(
                        context,
                        context.getString(R.string.update_no_release_found, result.currentVersion),
                        Toast.LENGTH_SHORT
                    ).show()
                }
                is UpdateCheckResult.Error -> if (showNoUpdateFeedback) {
                    Toast.makeText(
                        context,
                        context.getString(R.string.update_check_failed, result.message),
                        Toast.LENGTH_SHORT
                    ).show()
                }
            }
        }
    }

    fun onInstallPermissionResult() {
        val restored = updateManager.consumePendingInstallApk()
        val apk = pendingApkFile ?: restored?.first ?: return
        val expectedVersion = restored?.second ?: ""
        pendingApkFile = null

        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O || context.packageManager.canRequestPackageInstalls()) {
            val verification = updateManager.verifyDownloadedApk(apk, expectedVersion)
            if (verification is ApkVerificationResult.Valid) {
                launchInstaller(apk)
            } else if (isUiAlive()) {
                val reason = (verification as ApkVerificationResult.Invalid).reason
                Toast.makeText(context, context.getString(R.string.update_download_failed, reason), Toast.LENGTH_LONG).show()
            }
        } else {
            Toast.makeText(context, R.string.update_install_permission_denied, Toast.LENGTH_LONG).show()
        }
    }

    private fun showUpdatePrompt(release: GitHubReleaseInfo, currentVersion: String) {
        if (!isUiAlive()) return
        safeDismiss(activePromptDialog)
        val notes = release.body.ifBlank { context.getString(R.string.update_no_release_notes) }
        val message = context.getString(
            R.string.update_available_message,
            currentVersion,
            release.versionName,
            notes
        )
        activePromptDialog = AlertDialog.Builder(context)
            .setTitle(context.getString(R.string.update_available_title, release.versionName))
            .setMessage(message)
            .setPositiveButton(R.string.update_now) { _, _ ->
                startDownloadAndInstall(release)
            }
            .setNeutralButton(R.string.update_skip_version) { _, _ ->
                updateManager.skipVersion(release.versionName)
            }
            .setNegativeButton(R.string.update_later, null)
            .show()
    }

    private fun startDownloadAndInstall(release: GitHubReleaseInfo) {
        if (!isUiAlive()) return
        safeDismiss(activeProgressDialog)
        val density = context.resources.displayMetrics.density
        val pad = (20 * density).toInt()
        val container = LinearLayout(context).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(pad, pad, pad, pad)
        }
        val statusText = TextView(context).apply {
            text = context.getString(R.string.update_downloading_progress, 0)
        }
        val progressBar = ProgressBar(context, null, android.R.attr.progressBarStyleHorizontal).apply {
            isIndeterminate = false
            max = 100
            progress = 0
            setPadding(0, (12 * density).toInt(), 0, 0)
        }
        container.addView(statusText)
        container.addView(progressBar)

        val progressDialog = AlertDialog.Builder(context)
            .setTitle(R.string.update_downloading_title)
            .setView(container)
            .setCancelable(false)
            .setNegativeButton(android.R.string.cancel) { _, _ ->
                activeDownloadJob?.cancel()
            }
            .show()
        activeProgressDialog = progressDialog

        activeDownloadJob?.cancel()
        activeDownloadJob = scope.launch {
            try {
                val apkFile = updateManager.downloadApk(release) { pct ->
                    if (isUiAlive() && progressDialog.isShowing) {
                        progressBar.progress = pct
                        statusText.text = context.getString(R.string.update_downloading_progress, pct)
                    }
                }
                withContext(Dispatchers.Main) {
                    safeDismiss(progressDialog)
                    if (activeProgressDialog === progressDialog) activeProgressDialog = null
                    if (isUiAlive()) {
                        installOrRequestPermission(apkFile, release.versionName)
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (err: Exception) {
                withContext(Dispatchers.Main) {
                    if (isUiAlive()) {
                        Toast.makeText(
                            context,
                            context.getString(R.string.update_download_failed, err.message ?: "Error"),
                            Toast.LENGTH_LONG
                        ).show()
                    }
                }
            } finally {
                withContext(NonCancellable + Dispatchers.Main) {
                    safeDismiss(progressDialog)
                    if (activeProgressDialog === progressDialog) activeProgressDialog = null
                }
            }
        }
    }

    private fun installOrRequestPermission(apkFile: File, expectedVersionName: String) {
        if (!isUiAlive()) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && !context.packageManager.canRequestPackageInstalls()) {
            pendingApkFile = apkFile
            updateManager.savePendingInstallApk(apkFile, expectedVersionName)
            safeDismiss(activePermissionDialog)
            activePermissionDialog = AlertDialog.Builder(context)
                .setTitle(R.string.update_install_permission_title)
                .setMessage(R.string.update_install_permission_message)
                .setPositiveButton(R.string.update_go_to_settings) { _, _ ->
                    val intent = Intent(
                        Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                        Uri.parse("package:${context.packageName}")
                    )
                    installPermissionLauncher.launch(intent)
                }
                .setNegativeButton(android.R.string.cancel) { _, _ ->
                    pendingApkFile = null
                    updateManager.savePendingInstallApk(null)
                }
                .show()
            return
        }
        updateManager.savePendingInstallApk(null)
        launchInstaller(apkFile)
    }

    private fun launchInstaller(apkFile: File) {
        runCatching {
            context.startActivity(updateManager.buildInstallIntent(apkFile))
        }.onFailure { err ->
            Toast.makeText(
                context,
                context.getString(R.string.update_download_failed, err.message ?: "Installer error"),
                Toast.LENGTH_LONG
            ).show()
        }
    }
}
