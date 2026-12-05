package com.example.memeplayer.core_lib.update

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import java.util.Locale

data class GitHubReleaseInfo(
    val tagName: String,
    val versionName: String,
    val title: String,
    val body: String,
    val apkDownloadUrl: String,
    val apkFileName: String,
    val apkSizeBytes: Long,
    val htmlUrl: String
)

object SemanticVersion {
    data class ParsedVersion(
        val numbers: List<Int>,
        val preRelease: String?
    )

    fun normalize(rawVersion: String): String {
        return rawVersion.trim().removePrefix("v").removePrefix("V")
    }

    fun parse(rawVersion: String): ParsedVersion? {
        val cleaned = normalize(rawVersion).substringBefore('+').trim()
        if (cleaned.isEmpty()) return null

        val dashIndex = cleaned.indexOf('-')
        val corePart = if (dashIndex >= 0) cleaned.substring(0, dashIndex) else cleaned
        val preRelease = if (dashIndex >= 0) {
            cleaned.substring(dashIndex + 1).trim().takeIf { it.isNotEmpty() }
        } else {
            null
        }

        val parts = corePart.split('.')
        if (parts.isEmpty()) return null
        val numbers = parts.map { part ->
            val numericPrefix = part.takeWhile { it.isDigit() }
            if (numericPrefix.isEmpty()) return null
            numericPrefix.toIntOrNull() ?: return null
        }
        return ParsedVersion(numbers = numbers, preRelease = preRelease)
    }

    fun compare(leftRaw: String, rightRaw: String): Int {
        val left = parse(leftRaw) ?: return 0
        val right = parse(rightRaw) ?: return 0

        val maxLen = maxOf(left.numbers.size, right.numbers.size)
        for (i in 0 until maxLen) {
            val l = left.numbers.getOrElse(i) { 0 }
            val r = right.numbers.getOrElse(i) { 0 }
            if (l != r) return l.compareTo(r)
        }

        return comparePreRelease(left.preRelease, right.preRelease)
    }

    fun isNewer(remoteVersion: String, currentVersion: String): Boolean {
        val remoteParsed = parse(remoteVersion) ?: return false
        val currentParsed = parse(currentVersion) ?: return false
        val maxLen = maxOf(remoteParsed.numbers.size, currentParsed.numbers.size)
        for (i in 0 until maxLen) {
            val r = remoteParsed.numbers.getOrElse(i) { 0 }
            val c = currentParsed.numbers.getOrElse(i) { 0 }
            if (r != c) return r > c
        }
        return comparePreRelease(remoteParsed.preRelease, currentParsed.preRelease) > 0
    }

    private fun comparePreRelease(left: String?, right: String?): Int {
        if (left == null && right == null) return 0
        if (left == null) return 1
        if (right == null) return -1

        val leftParts = left.split('.')
        val rightParts = right.split('.')
        val maxLen = maxOf(leftParts.size, rightParts.size)
        for (i in 0 until maxLen) {
            val l = leftParts.getOrNull(i) ?: return -1
            val r = rightParts.getOrNull(i) ?: return 1
            val lInt = l.toIntOrNull()
            val rInt = r.toIntOrNull()
            val cmp = when {
                lInt != null && rInt != null -> lInt.compareTo(rInt)
                lInt != null -> -1
                rInt != null -> 1
                else -> l.compareTo(r)
            }
            if (cmp != 0) return cmp
        }
        return 0
    }
}

object ApkVerificationRules {
    fun isDebugApkName(fileName: String): Boolean {
        val lower = fileName.trim().lowercase(Locale.ROOT)
        return lower.contains("debug")
    }

    fun isUpgradeAllowed(
        archivePackageName: String?,
        installedPackageName: String,
        archiveVersionCode: Long,
        installedVersionCode: Long,
        archiveVersionName: String?,
        installedVersionName: String
    ): Boolean {
        if (archivePackageName.isNullOrBlank() || archivePackageName != installedPackageName) {
            return false
        }
        if (archiveVersionCode < installedVersionCode) {
            return false
        }
        if (!archiveVersionName.isNullOrBlank() &&
            SemanticVersion.parse(archiveVersionName) != null &&
            SemanticVersion.parse(installedVersionName) != null
        ) {
            val cmp = SemanticVersion.compare(archiveVersionName, installedVersionName)
            if (cmp < 0) return false
            if (cmp == 0 && archiveVersionCode <= installedVersionCode) return false
        } else if (archiveVersionCode <= installedVersionCode) {
            return false
        }
        return true
    }

    fun hasMatchingCertificateDigest(
        installedDigests: Set<String>,
        archiveDigests: Set<String>
    ): Boolean {
        if (installedDigests.isEmpty() || archiveDigests.isEmpty()) return false
        return installedDigests.any { it in archiveDigests }
    }

    fun hasCompatibleSignerUpgrade(
        installedCurrentDigests: Set<String>,
        installedHistoryDigests: Set<String>,
        archiveCurrentDigests: Set<String>,
        archiveHistoryDigests: Set<String>,
        installedHasMultipleSigners: Boolean,
        archiveHasMultipleSigners: Boolean
    ): Boolean {
        if (installedCurrentDigests.isEmpty() || archiveCurrentDigests.isEmpty()) return false
        if (installedHasMultipleSigners || archiveHasMultipleSigners) {
            return installedCurrentDigests == archiveCurrentDigests
        }
        if (archiveCurrentDigests == installedCurrentDigests) return true
        val effectiveArchiveHistory = archiveHistoryDigests.ifEmpty { archiveCurrentDigests }
        return installedCurrentDigests.all { it in effectiveArchiveHistory }
    }
}

object GitHubReleaseParser {
    fun parseLatestRelease(json: String): GitHubReleaseInfo? {
        return try {
            val rootElement = JsonParser.parseString(json)
            if (!rootElement.isJsonObject) return null
            val root = rootElement.asJsonObject
            if (optBoolean(root, "draft") || optBoolean(root, "prerelease")) {
                return null
            }

            val tagName = optString(root, "tag_name")
            val normalizedVersion = SemanticVersion.normalize(tagName)
            if (normalizedVersion.isBlank() || SemanticVersion.parse(normalizedVersion) == null) {
                return null
            }

            val assetsElement = root.get("assets")
            if (assetsElement == null || !assetsElement.isJsonArray) return null
            val assets = assetsElement.asJsonArray
            var chosenApk: Triple<String, String, Long>? = null

            for (element in assets) {
                if (element == null || !element.isJsonObject) continue
                val asset = element.asJsonObject
                val assetName = optString(asset, "name")
                val downloadUrl = optString(asset, "browser_download_url")
                val size = optLong(asset, "size")

                if (!assetName.lowercase(Locale.ROOT).endsWith(".apk")) continue
                if (ApkVerificationRules.isDebugApkName(assetName)) continue
                if (!downloadUrl.startsWith("https://", ignoreCase = true)) continue

                chosenApk = Triple(downloadUrl, assetName, size)
                break
            }

            val apk = chosenApk ?: return null
            val releaseTitle = optString(root, "name").ifBlank { tagName }
            val releaseBody = optString(root, "body")
            val htmlUrl = optString(root, "html_url")

            GitHubReleaseInfo(
                tagName = tagName,
                versionName = normalizedVersion,
                title = releaseTitle,
                body = releaseBody,
                apkDownloadUrl = apk.first,
                apkFileName = apk.second,
                apkSizeBytes = apk.third,
                htmlUrl = htmlUrl
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun optBoolean(obj: JsonObject, key: String): Boolean {
        val el = obj.get(key) ?: return false
        return el.isJsonPrimitive && el.asJsonPrimitive.isBoolean && el.asBoolean
    }

    private fun optString(obj: JsonObject, key: String): String {
        val el = obj.get(key) ?: return ""
        return if (el.isJsonPrimitive) el.asString.trim() else ""
    }

    private fun optLong(obj: JsonObject, key: String): Long {
        val el = obj.get(key) ?: return 0L
        return if (el.isJsonPrimitive && el.asJsonPrimitive.isNumber) el.asLong else 0L
    }
}
