package com.example.memeplayer.core_lib.update

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.nio.file.Files

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AppUpdateManagerTest {

    private lateinit var context: Context

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.getSharedPreferences("app_update", Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Test
    fun pendingInstallApk_persistsAcrossManagerInstancesAndClearsOnConsume() {
        val tempApk = Files.createTempFile("memeplayer-update", ".apk").toFile().apply {
            writeText("dummy apk payload")
            deleteOnExit()
        }

        val firstManager = AppUpdateManager(context)
        firstManager.savePendingInstallApk(tempApk, "1.10.0")

        val recreatedManager = AppUpdateManager(context)
        val restored = recreatedManager.consumePendingInstallApk()
        assertNotNull(restored)
        assertEquals(tempApk.absolutePath, restored!!.first.absolutePath)
        assertEquals("1.10.0", restored.second)

        assertNull(recreatedManager.consumePendingInstallApk())
    }

    @Test
    fun verifyDownloadedApk_rejectsMissingAndZeroByteArchives() {
        val manager = AppUpdateManager(context)

        val missing = File(context.cacheDir, "does-not-exist.apk")
        assertTrue(manager.verifyDownloadedApk(missing, "1.10.0") is ApkVerificationResult.Invalid)

        val empty = Files.createTempFile("empty-update", ".apk").toFile().apply {
            deleteOnExit()
        }
        assertEquals(0L, empty.length())
        assertTrue(manager.verifyDownloadedApk(empty, "1.10.0") is ApkVerificationResult.Invalid)
    }
}
