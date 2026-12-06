package com.example.memeplayer.core_lib.media

import android.app.Activity
import android.content.Context
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.appcompat.app.AlertDialog
import androidx.core.content.ContextCompat
import com.example.memeplayer.R
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import java.io.File

class VideoDeleteFlowController(
    private val context: Context,
    private val scope: CoroutineScope,
    private val consentLauncher: ActivityResultLauncher<IntentSenderRequest>,
    private val onDeleted: (VideoDeleteTarget) -> Unit,
    private val onCancelled: (() -> Unit)? = null
) {
    private var pendingTarget: VideoDeleteTarget? = null
    private var pendingRetryAfterConsent: Boolean = false

    fun saveState(outState: Bundle) {
        val target = pendingTarget ?: return
        outState.putString(STATE_PENDING_URI, target.uri?.toString())
        outState.putString(STATE_PENDING_FILE, target.file?.absolutePath)
        outState.putString(STATE_PENDING_NAME, target.displayName)
        outState.putStringArrayList(STATE_PENDING_ALIASES, ArrayList(target.aliasUris))
        outState.putBoolean(STATE_PENDING_RETRY, pendingRetryAfterConsent)
    }

    fun restoreState(savedInstanceState: Bundle?) {
        if (savedInstanceState == null) return
        val name = savedInstanceState.getString(STATE_PENDING_NAME) ?: return
        val uriString = savedInstanceState.getString(STATE_PENDING_URI)
        val filePath = savedInstanceState.getString(STATE_PENDING_FILE)
        val aliases = savedInstanceState.getStringArrayList(STATE_PENDING_ALIASES).orEmpty()
        pendingTarget = VideoDeleteTarget(
            uri = uriString?.let(Uri::parse),
            file = filePath?.takeIf { it.isNotBlank() }?.let(::File),
            displayName = name,
            aliasUris = aliases
        )
        pendingRetryAfterConsent = savedInstanceState.getBoolean(STATE_PENDING_RETRY, false)
    }

    fun confirmAndDelete(target: VideoDeleteTarget) {
        val dialog = MaterialAlertDialogBuilder(context, R.style.ThemeOverlay_MemePlayer_DarkAlertDialog)
            .setTitle(R.string.delete_video_title)
            .setMessage(context.getString(R.string.delete_video_message, target.displayName))
            .setPositiveButton(R.string.library_delete) { _, _ ->
                executeDelete(target)
            }
            .setNegativeButton(android.R.string.cancel) { _, _ ->
                onCancelled?.invoke()
            }
            .setOnCancelListener {
                onCancelled?.invoke()
            }
            .show()

        dialog.getButton(AlertDialog.BUTTON_POSITIVE)?.apply {
            setTextColor(ContextCompat.getColor(context, R.color.error_action))
            backgroundTintList = ColorStateList.valueOf(ContextCompat.getColor(context, R.color.error_surface))
            typeface = Typeface.DEFAULT_BOLD
        }
        dialog.getButton(AlertDialog.BUTTON_NEGATIVE)?.apply {
            setTextColor(ContextCompat.getColor(context, R.color.on_surface_variant))
            backgroundTintList = ColorStateList.valueOf(Color.TRANSPARENT)
            typeface = Typeface.DEFAULT
        }
    }

    fun onConsentResult(resultCode: Int) {
        val target = pendingTarget ?: return
        val shouldRetry = pendingRetryAfterConsent
        pendingTarget = null
        pendingRetryAfterConsent = false

        if (resultCode != Activity.RESULT_OK) {
            onCancelled?.invoke()
            return
        }

        if (shouldRetry) {
            executeDelete(target)
        } else {
            scope.launch {
                VideoDeletionHelper.onVideoDeletedCleanup(context, target.uri, target.file, target.aliasUris)
                Toast.makeText(context, R.string.delete_video_success, Toast.LENGTH_SHORT).show()
                onDeleted(target)
            }
        }
    }

    private fun executeDelete(target: VideoDeleteTarget) {
        scope.launch {
            val aliases = VideoDeletionHelper.captureAliasesBeforeDelete(context, target)
            val targetWithAliases = target.copy(aliasUris = aliases)
            when (val result = VideoDeletionHelper.deleteVideo(context, targetWithAliases)) {
                is DeleteVideoResult.Deleted -> {
                    VideoDeletionHelper.onVideoDeletedCleanup(
                        context,
                        targetWithAliases.uri,
                        targetWithAliases.file,
                        targetWithAliases.aliasUris
                    )
                    Toast.makeText(context, R.string.delete_video_success, Toast.LENGTH_SHORT).show()
                    onDeleted(targetWithAliases)
                }
                is DeleteVideoResult.RequiresUserConsent -> {
                    pendingTarget = targetWithAliases
                    pendingRetryAfterConsent = result.retryAfterConsent
                    val request = IntentSenderRequest.Builder(result.intentSender).build()
                    consentLauncher.launch(request)
                }
                is DeleteVideoResult.Failed -> {
                    Toast.makeText(context, result.reason, Toast.LENGTH_LONG).show()
                    onCancelled?.invoke()
                }
            }
        }
    }

    companion object {
        private const val STATE_PENDING_URI = "delete_pending_uri"
        private const val STATE_PENDING_FILE = "delete_pending_file"
        private const val STATE_PENDING_NAME = "delete_pending_name"
        private const val STATE_PENDING_ALIASES = "delete_pending_aliases"
        private const val STATE_PENDING_RETRY = "delete_pending_retry"
    }
}
