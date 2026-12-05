package com.example.memeplayer.core_lib.update

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInfo
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.FileProvider
import androidx.core.content.pm.PackageInfoCompat
import com.example.memeplayer.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

sealed class UpdateCheckResult {
    data class UpdateAvailable(val release: GitHubReleaseInfo, val currentVersion: String) : UpdateCheckResult()
    data class UpToDate(val currentVersion: String) : UpdateCheckResult()
    data class NoReleaseFound(val currentVersion: String) : UpdateCheckResult()
    data class Error(val message: String) : UpdateCheckResult()
}

sealed class ApkVerificationResult {
    data class Valid(val versionName: String, val versionCode: Long) : ApkVerificationResult()
    data class Invalid(val reason: String) : ApkVerificationResult()
}

class AppUpdateManager(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun getCurrentVersionName(): String {
        return getInstalledPackageInfo(0)?.versionName ?: "0.0.0"
    }

    fun shouldAutoCheck(nowMs: Long = System.currentTimeMillis()): Boolean {
        val lastChecked = prefs.getLong(KEY_LAST_CHECKED_AT, 0L)
        return nowMs - lastChecked >= AUTO_CHECK_INTERVAL_MS
    }

    fun skipVersion(versionName: String) {
        prefs.edit().putString(KEY_SKIPPED_VERSION, SemanticVersion.normalize(versionName)).apply()
    }

    fun clearSkippedVersion() {
        prefs.edit().remove(KEY_SKIPPED_VERSION).apply()
    }

    suspend fun checkForUpdate(force: Boolean): UpdateCheckResult = withContext(Dispatchers.IO) {
        val currentVersion = getCurrentVersionName()
        val now = System.currentTimeMillis()
        if (!force && !shouldAutoCheck(now)) {
            return@withContext UpdateCheckResult.UpToDate(currentVersion)
        }

        var connection: HttpURLConnection? = null
        try {
            connection = openHttpsConnection(LATEST_RELEASE_API_URL, accept = "application/vnd.github+json")
            val code = connection.responseCode
            prefs.edit().putLong(KEY_LAST_CHECKED_AT, now).apply()

            if (code == HttpURLConnection.HTTP_NOT_FOUND) {
                return@withContext UpdateCheckResult.NoReleaseFound(currentVersion)
            }
            if (code !in 200..299) {
                return@withContext UpdateCheckResult.Error("GitHub API HTTP $code")
            }

            val body = connection.inputStream.bufferedReader().use { it.readText() }
            val release = GitHubReleaseParser.parseLatestRelease(body)
                ?: return@withContext UpdateCheckResult.NoReleaseFound(currentVersion)

            val skipped = prefs.getString(KEY_SKIPPED_VERSION, null)
            if (!force && skipped != null && skipped == release.versionName) {
                return@withContext UpdateCheckResult.UpToDate(currentVersion)
            }

            if (SemanticVersion.isNewer(release.versionName, currentVersion)) {
                UpdateCheckResult.UpdateAvailable(release = release, currentVersion = currentVersion)
            } else {
                UpdateCheckResult.UpToDate(currentVersion = currentVersion)
            }
        } catch (e: Exception) {
            UpdateCheckResult.Error(e.message ?: "Network error")
        } finally {
            connection?.disconnect()
        }
    }

    fun savePendingInstallApk(apkFile: File?, expectedVersionName: String? = null) {
        prefs.edit().apply {
            if (apkFile == null) {
                remove(KEY_PENDING_APK_PATH)
                remove(KEY_PENDING_APK_VERSION)
            } else {
                putString(KEY_PENDING_APK_PATH, apkFile.absolutePath)
                if (!expectedVersionName.isNullOrBlank()) {
                    putString(KEY_PENDING_APK_VERSION, expectedVersionName)
                } else {
                    remove(KEY_PENDING_APK_VERSION)
                }
            }
        }.apply()
    }

    fun consumePendingInstallApk(): Pair<File, String>? {
        val path = prefs.getString(KEY_PENDING_APK_PATH, null) ?: return null
        val version = prefs.getString(KEY_PENDING_APK_VERSION, "") ?: ""
        savePendingInstallApk(null)
        val file = File(path)
        if (!file.exists() || file.length() <= 0L) return null
        return file to version
    }

    suspend fun downloadApk(
        release: GitHubReleaseInfo,
        onProgress: (Int) -> Unit
    ): File = withContext(Dispatchers.IO) {
        if (ApkVerificationRules.isDebugApkName(release.apkFileName)) {
            throw IllegalStateException(appContext.getString(R.string.update_verify_debug_rejected))
        }

        val updatesDir = File(appContext.cacheDir, UPDATES_DIR).apply { mkdirs() }
        updatesDir.listFiles()?.forEach { existing ->
            runCatching { existing.delete() }
        }

        val sanitizedName = release.apkFileName
            .replace(Regex("[^a-zA-Z0-9._-]"), "_")
            .ifBlank { "memeplayer-update.apk" }
        val tempFile = File(updatesDir, "$sanitizedName.part")
        val targetFile = File(updatesDir, sanitizedName)

        var connection: HttpURLConnection? = null
        try {
            connection = openHttpsConnection(release.apkDownloadUrl, accept = "application/octet-stream")
            val code = connection.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("Download failed (HTTP $code)")
            }

            val totalBytes = connection.contentLengthLong.takeIf { it > 0L } ?: release.apkSizeBytes
            var downloadedBytes = 0L
            var lastReportedProgress = -1

            connection.inputStream.use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        currentCoroutineContext().ensureActive()
                        val read = input.read(buffer)
                        if (read < 0) break
                        output.write(buffer, 0, read)
                        downloadedBytes += read
                        if (totalBytes > 0L) {
                            val pct = ((downloadedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
                            if (pct != lastReportedProgress) {
                                lastReportedProgress = pct
                                withContext(Dispatchers.Main) { onProgress(pct) }
                            }
                        }
                    }
                    output.flush()
                }
            }

            if (downloadedBytes <= 0L || !tempFile.exists()) {
                throw IllegalStateException(appContext.getString(R.string.update_verify_corrupt_apk))
            }
            if (targetFile.exists()) targetFile.delete()
            if (!tempFile.renameTo(targetFile)) {
                tempFile.copyTo(targetFile, overwrite = true)
                tempFile.delete()
            }

            when (val verification = verifyDownloadedApk(targetFile, release.versionName)) {
                is ApkVerificationResult.Valid -> targetFile
                is ApkVerificationResult.Invalid -> {
                    runCatching { targetFile.delete() }
                    throw IllegalStateException(verification.reason)
                }
            }
        } catch (e: Exception) {
            runCatching { tempFile.delete() }
            throw e
        } finally {
            connection?.disconnect()
        }
    }

    fun verifyDownloadedApk(apkFile: File, expectedVersionName: String): ApkVerificationResult {
        if (!apkFile.exists() || apkFile.length() <= 0L) {
            return ApkVerificationResult.Invalid(appContext.getString(R.string.update_verify_corrupt_apk))
        }

        val flags = signingPackageFlags()
        val archiveInfo = getArchivePackageInfo(apkFile.absolutePath, flags)
            ?: return ApkVerificationResult.Invalid(appContext.getString(R.string.update_verify_corrupt_apk))

        if (archiveInfo.packageName != appContext.packageName) {
            return ApkVerificationResult.Invalid(
                appContext.getString(R.string.update_verify_package_mismatch, archiveInfo.packageName ?: "unknown")
            )
        }

        val installedInfo = getInstalledPackageInfo(flags)
            ?: return ApkVerificationResult.Invalid(appContext.getString(R.string.update_verify_corrupt_apk))

        val installedVersionCode = PackageInfoCompat.getLongVersionCode(installedInfo)
        val archiveVersionCode = PackageInfoCompat.getLongVersionCode(archiveInfo)
        val installedVersionName = installedInfo.versionName ?: "0.0.0"
        val archiveVersionName = archiveInfo.versionName ?: expectedVersionName

        if (!ApkVerificationRules.isUpgradeAllowed(
                archivePackageName = archiveInfo.packageName,
                installedPackageName = appContext.packageName,
                archiveVersionCode = archiveVersionCode,
                installedVersionCode = installedVersionCode,
                archiveVersionName = archiveVersionName,
                installedVersionName = installedVersionName
            )
        ) {
            return ApkVerificationResult.Invalid(
                appContext.getString(R.string.update_verify_downgrade_blocked, installedVersionName, archiveVersionName)
            )
        }

        val installedSigners = extractSignerDigests(installedInfo)
        val archiveSigners = extractSignerDigests(archiveInfo)
        if (!ApkVerificationRules.hasCompatibleSignerUpgrade(
                installedCurrentDigests = installedSigners.currentDigests,
                installedHistoryDigests = installedSigners.historyDigests,
                archiveCurrentDigests = archiveSigners.currentDigests,
                archiveHistoryDigests = archiveSigners.historyDigests,
                installedHasMultipleSigners = installedSigners.hasMultipleSigners,
                archiveHasMultipleSigners = archiveSigners.hasMultipleSigners
            )
        ) {
            return ApkVerificationResult.Invalid(appContext.getString(R.string.update_verify_signature_mismatch))
        }

        return ApkVerificationResult.Valid(versionName = archiveVersionName, versionCode = archiveVersionCode)
    }

    fun buildInstallIntent(apkFile: File): Intent {
        val uri = FileProvider.getUriForFile(
            appContext,
            "${appContext.packageName}.fileprovider",
            apkFile
        )
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
    }

    private fun signingPackageFlags(): Int {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            PackageManager.GET_SIGNING_CERTIFICATES
        } else {
            @Suppress("DEPRECATION")
            PackageManager.GET_SIGNATURES
        }
    }

    private fun getInstalledPackageInfo(flags: Int): PackageInfo? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.packageManager.getPackageInfo(
                    appContext.packageName,
                    PackageManager.PackageInfoFlags.of(flags.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                appContext.packageManager.getPackageInfo(appContext.packageName, flags)
            }
        }.getOrNull()
    }

    private fun getArchivePackageInfo(apkPath: String, flags: Int): PackageInfo? {
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                appContext.packageManager.getPackageArchiveInfo(
                    apkPath,
                    PackageManager.PackageInfoFlags.of(flags.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                appContext.packageManager.getPackageArchiveInfo(apkPath, flags)
            }
        }.getOrNull()
    }

    private data class SignerDigestInfo(
        val currentDigests: Set<String>,
        val historyDigests: Set<String>,
        val hasMultipleSigners: Boolean
    )

    private fun extractSignerDigests(pkgInfo: PackageInfo): SignerDigestInfo {
        val md = MessageDigest.getInstance("SHA-256")
        fun toHexSet(signatures: Array<android.content.pm.Signature>?): Set<String> {
            if (signatures == null) return emptySet()
            return signatures.map { sig ->
                md.digest(sig.toByteArray()).joinToString("") { "%02x".format(it) }
            }.toSet()
        }

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val signingInfo = pkgInfo.signingInfo
                ?: return SignerDigestInfo(emptySet(), emptySet(), false)
            val multiple = signingInfo.hasMultipleSigners()
            val current = toHexSet(signingInfo.apkContentsSigners)
            val history = if (multiple) current else toHexSet(signingInfo.signingCertificateHistory)
            return SignerDigestInfo(current, history, multiple)
        }

        @Suppress("DEPRECATION")
        val legacy = toHexSet(pkgInfo.signatures)
        return SignerDigestInfo(legacy, legacy, legacy.size > 1)
    }

    private fun openHttpsConnection(initialUrl: String, accept: String): HttpURLConnection {
        var currentUrl = initialUrl
        repeat(MAX_REDIRECT_HOPS) {
            require(currentUrl.startsWith("https://", ignoreCase = true)) {
                "Only HTTPS update URLs are allowed"
            }
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                instanceFollowRedirects = false
                connectTimeout = CONNECT_TIMEOUT_MS
                readTimeout = READ_TIMEOUT_MS
                requestMethod = "GET"
                setRequestProperty("Accept", accept)
                setRequestProperty("User-Agent", "MemePlayer-Android")
            }
            val code = conn.responseCode
            if (code == HttpURLConnection.HTTP_MOVED_PERM ||
                code == HttpURLConnection.HTTP_MOVED_TEMP ||
                code == HttpURLConnection.HTTP_SEE_OTHER ||
                code == 307 ||
                code == 308
            ) {
                val location = conn.getHeaderField("Location")
                conn.disconnect()
                if (location.isNullOrBlank()) {
                    throw IllegalStateException("Redirect missing Location header")
                }
                currentUrl = URL(URL(currentUrl), location).toString()
            } else {
                return conn
            }
        }
        throw IllegalStateException("Too many redirects")
    }

    companion object {
        const val GITHUB_OWNER = "caonguyenthanhan"
        const val GITHUB_REPO = "Meme-Player"
        const val LATEST_RELEASE_API_URL =
            "https://api.github.com/repos/$GITHUB_OWNER/$GITHUB_REPO/releases/latest"

        private const val PREFS_NAME = "app_update"
        private const val KEY_LAST_CHECKED_AT = "last_checked_at"
        private const val KEY_SKIPPED_VERSION = "skipped_version"
        private const val KEY_PENDING_APK_PATH = "pending_apk_path"
        private const val KEY_PENDING_APK_VERSION = "pending_apk_version"
        private const val UPDATES_DIR = "updates"
        private const val AUTO_CHECK_INTERVAL_MS = 12L * 60L * 60L * 1000L
        private const val CONNECT_TIMEOUT_MS = 10_000
        private const val READ_TIMEOUT_MS = 15_000
        private const val MAX_REDIRECT_HOPS = 5
    }
}
