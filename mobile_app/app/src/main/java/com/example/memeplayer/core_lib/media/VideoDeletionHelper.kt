package com.example.memeplayer.core_lib.media

import android.app.RecoverableSecurityException
import android.content.ContentUris
import android.content.Context
import android.content.IntentSender
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.documentfile.provider.DocumentFile
import com.example.memeplayer.PlaybackHistoryService
import com.example.memeplayer.R
import com.example.memeplayer.browser.DocumentDirectoryTreeScanner
import com.example.memeplayer.browser.LocalDirectoryTreeScanner
import com.example.memeplayer.core_lib.playlist.PlaylistRepository
import com.example.memeplayer.playback.PlaybackService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import java.util.concurrent.atomic.AtomicLong

data class VideoDeleteTarget(
    val uri: Uri?,
    val file: File? = null,
    val displayName: String,
    val aliasUris: List<String> = emptyList()
)

sealed class DeleteVideoResult {
    data object Deleted : DeleteVideoResult()
    data class RequiresUserConsent(
        val intentSender: IntentSender,
        val retryAfterConsent: Boolean
    ) : DeleteVideoResult()
    data class Failed(val reason: String) : DeleteVideoResult()
}

object VideoDeletionHelper {

    private val deletionRevision = AtomicLong(0L)

    fun getDeletionRevision(): Long = deletionRevision.get()

    suspend fun captureAliasesBeforeDelete(context: Context, target: VideoDeleteTarget): List<String> =
        withContext(Dispatchers.IO) {
            val appContext = context.applicationContext
            val keys = linkedSetOf<String>()
            keys.addAll(target.aliasUris.filter { it.isNotBlank() })
            target.uri?.let { uri ->
                keys.add(uri.toString())
                if (uri.scheme.equals("file", ignoreCase = true)) {
                    uri.path?.takeIf { it.isNotBlank() }?.let { path ->
                        keys.add(path)
                        keys.add(Uri.fromFile(File(path)).toString())
                    }
                } else if (uri.scheme.equals("content", ignoreCase = true) && uri.authority == MediaStore.AUTHORITY) {
                    queryMediaStoreFilePath(appContext, uri)?.let { path ->
                        keys.add(path)
                        keys.add(Uri.fromFile(File(path)).toString())
                    }
                }
            }
            val file = target.file ?: target.uri?.takeIf { it.scheme.equals("file", ignoreCase = true) }?.path?.let(::File)
            if (file != null) {
                keys.add(file.absolutePath)
                keys.add(Uri.fromFile(file).toString())
                queryMediaStoreUriForFile(appContext, file)?.let { msUri ->
                    keys.add(msUri.toString())
                }
            }
            keys.toList()
        }

    suspend fun deleteVideo(context: Context, target: VideoDeleteTarget): DeleteVideoResult =
        withContext(Dispatchers.IO) {
            val appContext = context.applicationContext
            val uri = target.uri
            val file = target.file ?: uri?.takeIf { it.scheme.equals("file", ignoreCase = true) }?.path?.let(::File)
            val resolvedMediaStoreUri = if (file != null) queryMediaStoreUriForFile(appContext, file) else null

            val canDeleteDirectFile = uri == null ||
                uri.scheme.equals("file", ignoreCase = true) ||
                (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && Environment.isExternalStorageManager())

            if (file != null && file.exists() && canDeleteDirectFile) {
                if (runCatching { file.delete() }.getOrDefault(false)) {
                    cleanupMediaStoreRow(appContext, uri ?: resolvedMediaStoreUri, file)
                    return@withContext DeleteVideoResult.Deleted
                }
            }

            if (uri != null && uri.scheme.equals("content", ignoreCase = true)) {
                return@withContext deleteContentUri(appContext, uri)
            }

            if (resolvedMediaStoreUri != null) {
                return@withContext deleteContentUri(appContext, resolvedMediaStoreUri)
            }

            if (file != null && file.exists()) {
                return@withContext if (runCatching { file.delete() }.getOrDefault(false)) {
                    cleanupMediaStoreRow(appContext, uri, file)
                    DeleteVideoResult.Deleted
                } else {
                    DeleteVideoResult.Failed(appContext.getString(R.string.delete_video_no_permission))
                }
            }

            DeleteVideoResult.Failed(appContext.getString(R.string.delete_video_not_found))
        }

    suspend fun onVideoDeletedCleanup(
        context: Context,
        uri: Uri?,
        file: File? = null,
        aliasUris: List<String> = emptyList()
    ) = withContext(Dispatchers.IO) {
        val appContext = context.applicationContext
        LocalDirectoryTreeScanner.invalidateAll()
        DocumentDirectoryTreeScanner.invalidateAll()

        val candidateUris = linkedSetOf<String>()
        candidateUris.addAll(aliasUris.filter { it.isNotBlank() })
        uri?.let { u ->
            candidateUris.add(u.toString())
            if (u.scheme.equals("file", ignoreCase = true)) {
                u.path?.takeIf { it.isNotBlank() }?.let { path ->
                    candidateUris.add(path)
                    candidateUris.add(Uri.fromFile(File(path)).toString())
                }
            }
        }
        file?.let { f ->
            candidateUris.add(f.absolutePath)
            candidateUris.add(Uri.fromFile(f).toString())
        }

        if (PlaybackService.matchesAnyUri(candidateUris)) {
            PlaybackService.requestStop(appContext)
        }

        val historyService = PlaybackHistoryService(appContext)
        val repo = PlaylistRepository.getInstance(appContext)
        candidateUris.forEach { key ->
            runCatching { historyService.removeHistoryEntry(Uri.parse(key)) }
            runCatching { repo.removeVideoReferences(key) }
        }
        deletionRevision.incrementAndGet()
    }

    fun doesLocalVideoExist(context: Context, uri: Uri): Boolean {
        return when (uri.scheme?.lowercase(Locale.ROOT)) {
            "file" -> uri.path?.let { File(it).exists() } ?: false
            "content" -> {
                if (uri.authority == MediaStore.AUTHORITY) {
                    runCatching {
                        context.contentResolver.query(
                            uri,
                            arrayOf(MediaStore.MediaColumns._ID),
                            null,
                            null,
                            null
                        )?.use { it.moveToFirst() } ?: false
                    }.getOrDefault(true)
                } else {
                    runCatching {
                        DocumentFile.fromSingleUri(context, uri)?.exists() ?: true
                    }.getOrDefault(true)
                }
            }
            else -> true
        }
    }

    private fun deleteContentUri(context: Context, uri: Uri): DeleteVideoResult {
        val resolver = context.contentResolver
        val isDocumentUri = DocumentsContract.isDocumentUri(context, uri) || uri.authority != MediaStore.AUTHORITY
        if (isDocumentUri) {
            val docDeleted = runCatching {
                DocumentFile.fromSingleUri(context, uri)?.delete() == true ||
                    DocumentsContract.deleteDocument(resolver, uri)
            }.getOrDefault(false)
            return if (docDeleted) {
                DeleteVideoResult.Deleted
            } else {
                DeleteVideoResult.Failed(context.getString(R.string.delete_video_no_permission))
            }
        }

        return try {
            val deletedRows = resolver.delete(uri, null, null)
            if (deletedRows > 0) {
                DeleteVideoResult.Deleted
            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                createMediaStoreDeleteConsent(context, resolver, uri)
            } else {
                DeleteVideoResult.Failed(context.getString(R.string.delete_video_failed))
            }
        } catch (se: SecurityException) {
            when {
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R ->
                    createMediaStoreDeleteConsent(context, resolver, uri)
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && se is RecoverableSecurityException -> {
                    DeleteVideoResult.RequiresUserConsent(
                        se.userAction.actionIntent.intentSender,
                        retryAfterConsent = true
                    )
                }
                else -> DeleteVideoResult.Failed(se.message ?: context.getString(R.string.delete_video_no_permission))
            }
        } catch (e: Exception) {
            DeleteVideoResult.Failed(e.message ?: context.getString(R.string.delete_video_failed))
        }
    }

    private fun createMediaStoreDeleteConsent(
        context: Context,
        resolver: android.content.ContentResolver,
        uri: Uri
    ): DeleteVideoResult {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            return DeleteVideoResult.Failed(context.getString(R.string.delete_video_no_permission))
        }
        return try {
            val pi = MediaStore.createDeleteRequest(resolver, listOf(uri))
            DeleteVideoResult.RequiresUserConsent(pi.intentSender, retryAfterConsent = false)
        } catch (e: Exception) {
            DeleteVideoResult.Failed(e.message ?: context.getString(R.string.delete_video_no_permission))
        }
    }

    private fun queryMediaStoreUriForFile(context: Context, file: File): Uri? {
        return runCatching {
            val projection = arrayOf(MediaStore.Video.Media._ID)
            context.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                projection,
                "${MediaStore.Video.Media.DATA} = ?",
                arrayOf(file.absolutePath),
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val id = cursor.getLong(cursor.getColumnIndexOrThrow(MediaStore.Video.Media._ID))
                    ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, id)
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    private fun queryMediaStoreFilePath(context: Context, uri: Uri): String? {
        return runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(MediaStore.Video.Media.DATA),
                null,
                null,
                null
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val col = cursor.getColumnIndex(MediaStore.Video.Media.DATA)
                    if (col >= 0) cursor.getString(col) else null
                } else {
                    null
                }
            }
        }.getOrNull()
    }

    private fun cleanupMediaStoreRow(context: Context, uri: Uri?, file: File) {
        val resolver = context.contentResolver
        if (uri != null && uri.scheme.equals("content", ignoreCase = true) && uri.authority == MediaStore.AUTHORITY) {
            runCatching { resolver.delete(uri, null, null) }
            return
        }
        runCatching {
            resolver.delete(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                "${MediaStore.Video.Media.DATA} = ?",
                arrayOf(file.absolutePath)
            )
        }
    }
}
