package com.example.memeplayer.core_lib.update

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GitHubReleaseParserTest {

    @Test
    fun semanticVersion_comparesNumericSegmentsAndPreRelease() {
        assertTrue(SemanticVersion.isNewer("v1.10.0", "1.9.0"))
        assertTrue(SemanticVersion.isNewer("1.9.1", "1.9.0"))
        assertTrue(SemanticVersion.isNewer("1.10.0", "1.10.0-beta.1"))
        assertFalse(SemanticVersion.isNewer("1.9.0", "1.9.0"))
        assertFalse(SemanticVersion.isNewer("1.8.9", "1.9.0"))
        assertFalse(SemanticVersion.isNewer("1.10.0-rc1", "1.10.0"))
    }

    @Test
    fun parseLatestRelease_selectsStableReleaseApkAndRejectsDebugApk() {
        val json = """
            {
              "tag_name": "v1.10.0",
              "name": "Meme Player 1.10.0",
              "body": "- Auto update\\n- Pin panel",
              "draft": false,
              "prerelease": false,
              "html_url": "https://github.com/caonguyenthanhan/Meme-Player/releases/tag/v1.10.0",
              "assets": [
                {
                  "name": "app-debug.apk",
                  "browser_download_url": "https://github.com/caonguyenthanhan/Meme-Player/releases/download/v1.10.0/app-debug.apk",
                  "size": 12000000
                },
                {
                  "name": "memeplayer-release-1.10.0.apk",
                  "browser_download_url": "https://github.com/caonguyenthanhan/Meme-Player/releases/download/v1.10.0/memeplayer-release-1.10.0.apk",
                  "size": 7500000
                }
              ]
            }
        """.trimIndent()

        val parsed = GitHubReleaseParser.parseLatestRelease(json)
        assertNotNull(parsed)
        assertEquals("1.10.0", parsed!!.versionName)
        assertEquals("memeplayer-release-1.10.0.apk", parsed.apkFileName)
        assertEquals(7500000L, parsed.apkSizeBytes)
    }

    @Test
    fun parseLatestRelease_rejectsPrereleaseDraftDebugOnlyAndHttp() {
        val prereleaseJson = """
            {
              "tag_name": "v1.10.0-rc1",
              "prerelease": true,
              "assets": [{"name": "app-release.apk", "browser_download_url": "https://example.com/app.apk", "size": 100}]
            }
        """.trimIndent()
        assertNull(GitHubReleaseParser.parseLatestRelease(prereleaseJson))

        val debugOnlyJson = """
            {
              "tag_name": "v1.10.0",
              "prerelease": false,
              "assets": [{"name": "memeplayer-debug.apk", "browser_download_url": "https://example.com/debug.apk", "size": 100}]
            }
        """.trimIndent()
        assertNull(GitHubReleaseParser.parseLatestRelease(debugOnlyJson))

        val httpJson = """
            {
              "tag_name": "v1.10.0",
              "prerelease": false,
              "assets": [{"name": "app-release.apk", "browser_download_url": "http://example.com/app.apk", "size": 100}]
            }
        """.trimIndent()
        assertNull(GitHubReleaseParser.parseLatestRelease(httpJson))
    }

    @Test
    fun apkVerificationRules_blocksDowngradePackageMismatchAndBadSignature() {
        assertTrue(
            ApkVerificationRules.isUpgradeAllowed(
                archivePackageName = "com.lightking.memeplayer",
                installedPackageName = "com.lightking.memeplayer",
                archiveVersionCode = 14L,
                installedVersionCode = 13L,
                archiveVersionName = "1.10.0",
                installedVersionName = "1.9.0"
            )
        )
        assertFalse(
            ApkVerificationRules.isUpgradeAllowed(
                archivePackageName = "com.other.app",
                installedPackageName = "com.lightking.memeplayer",
                archiveVersionCode = 14L,
                installedVersionCode = 13L,
                archiveVersionName = "1.10.0",
                installedVersionName = "1.9.0"
            )
        )
        assertFalse(
            ApkVerificationRules.isUpgradeAllowed(
                archivePackageName = "com.lightking.memeplayer",
                installedPackageName = "com.lightking.memeplayer",
                archiveVersionCode = 12L,
                installedVersionCode = 13L,
                archiveVersionName = "1.8.9",
                installedVersionName = "1.9.0"
            )
        )
        assertFalse(
            ApkVerificationRules.isUpgradeAllowed(
                archivePackageName = "com.lightking.memeplayer",
                installedPackageName = "com.lightking.memeplayer",
                archiveVersionCode = 13L,
                installedVersionCode = 13L,
                archiveVersionName = "1.9.0",
                installedVersionName = "1.9.0"
            )
        )

        assertTrue(ApkVerificationRules.hasMatchingCertificateDigest(setOf("abc123"), setOf("abc123")))
        assertFalse(ApkVerificationRules.hasMatchingCertificateDigest(setOf("abc123"), setOf("def456")))
        assertFalse(ApkVerificationRules.hasMatchingCertificateDigest(emptySet(), setOf("abc123")))
    }

    @Test
    fun apkVerificationRules_signerRotationAndMultiSignerCompatibility() {
        assertTrue(
            ApkVerificationRules.hasCompatibleSignerUpgrade(
                installedCurrentDigests = setOf("k1"),
                installedHistoryDigests = setOf("k1"),
                archiveCurrentDigests = setOf("k1"),
                archiveHistoryDigests = setOf("k1"),
                installedHasMultipleSigners = false,
                archiveHasMultipleSigners = false
            )
        )
        // Valid rotated successor: installed K1 -> archive K2 with history [K1, K2]
        assertTrue(
            ApkVerificationRules.hasCompatibleSignerUpgrade(
                installedCurrentDigests = setOf("k1"),
                installedHistoryDigests = setOf("k1"),
                archiveCurrentDigests = setOf("k2"),
                archiveHistoryDigests = setOf("k1", "k2"),
                installedHasMultipleSigners = false,
                archiveHasMultipleSigners = false
            )
        )
        // Negative control: downgrade to revoked K1 after rotation to K2 must fail
        assertFalse(
            ApkVerificationRules.hasCompatibleSignerUpgrade(
                installedCurrentDigests = setOf("k2"),
                installedHistoryDigests = setOf("k1", "k2"),
                archiveCurrentDigests = setOf("k1"),
                archiveHistoryDigests = setOf("k1"),
                installedHasMultipleSigners = false,
                archiveHasMultipleSigners = false
            )
        )
        // Negative control: multi-signer must match full signer set, not partial subset
        assertFalse(
            ApkVerificationRules.hasCompatibleSignerUpgrade(
                installedCurrentDigests = setOf("a", "b"),
                installedHistoryDigests = setOf("a", "b"),
                archiveCurrentDigests = setOf("a"),
                archiveHistoryDigests = setOf("a"),
                installedHasMultipleSigners = true,
                archiveHasMultipleSigners = false
            )
        )
        assertTrue(
            ApkVerificationRules.hasCompatibleSignerUpgrade(
                installedCurrentDigests = setOf("a", "b"),
                installedHistoryDigests = setOf("a", "b"),
                archiveCurrentDigests = setOf("a", "b"),
                archiveHistoryDigests = setOf("a", "b"),
                installedHasMultipleSigners = true,
                archiveHasMultipleSigners = true
            )
        )
    }
}

