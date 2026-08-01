package com.example.memeplayer

import android.Manifest
import android.os.Build
import android.view.View
import androidx.test.core.app.ActivityScenario
import androidx.test.espresso.Espresso.onView
import androidx.test.espresso.UiController
import androidx.test.espresso.ViewAction
import androidx.test.espresso.action.ViewActions.click
import androidx.test.espresso.action.ViewActions.closeSoftKeyboard
import androidx.test.espresso.action.ViewActions.replaceText
import androidx.test.espresso.assertion.ViewAssertions.matches
import androidx.test.espresso.matcher.ViewMatchers.isDisplayed
import androidx.test.espresso.matcher.ViewMatchers.isRoot
import androidx.test.espresso.matcher.ViewMatchers.withId
import androidx.test.espresso.matcher.ViewMatchers.withText
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.rule.GrantPermissionRule
import com.example.memeplayer.core_lib.playlist.PlaylistDatabase
import com.example.memeplayer.core_lib.playlist.PlaylistRepository
import com.example.memeplayer.models.Playlist
import com.example.memeplayer.models.PlaylistItem
import kotlinx.coroutines.runBlocking
import org.hamcrest.Matcher
import org.hamcrest.Matchers.any
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MainActivityE2ESmokeTest {
    @get:Rule
    val permissionRule: GrantPermissionRule = GrantPermissionRule.grant(
        *buildRuntimePermissions()
    )

    private val context by lazy {
        InstrumentationRegistry.getInstrumentation().targetContext
    }

    private val playlistRepository by lazy {
        PlaylistRepository.getInstance(context)
    }

    private val playlistDao by lazy {
        PlaylistDatabase.getInstance(context).playlistDao()
    }

    @Before
    fun seedPlaylistData() = runBlocking {
        playlistDao.deleteAllPlaylistItems()
        playlistDao.deleteAllVideoTags()
        playlistDao.deleteAllPlaylistSearch()
        playlistDao.deleteAllPlaylists()

        val videoUri = "content://com.example.memeplayer.test/video/1"
        playlistRepository.savePlaylist(
            Playlist(
                name = "Anime Mix",
                items = listOf(
                    PlaylistItem(
                        videoUri = videoUri,
                        displayName = "Naruto Tutorial Clip",
                        filePath = "/storage/emulated/0/Test/Naruto Tutorial Clip.mp4"
                    )
                )
            )
        )
        playlistRepository.saveTags(
            videoUri = videoUri,
            tags = listOf("#anime", "#tutorial")
        )
    }

    @Test
    fun homeShowsStreamingEntryPoint() {
        ActivityScenario.launch(MainActivity::class.java).use {
            onView(withId(R.id.card_stream_input)).check(matches(isDisplayed()))
            onView(withId(R.id.et_stream_url)).check(matches(isDisplayed()))
            onView(withId(R.id.btn_stream_history)).check(matches(isDisplayed()))
            onView(withId(R.id.btn_stream_play)).check(matches(isDisplayed()))
        }
    }

    @Test
    fun libraryShowsPlaylistSearchAndTagFilter() {
        ActivityScenario.launch(MainActivity::class.java).use {
            onView(withId(R.id.nav_library)).perform(click())
            onView(isRoot()).perform(waitFor(500))

            onView(withId(R.id.btn_create_playlist)).check(matches(isDisplayed()))
            onView(withText("Anime Mix")).check(matches(isDisplayed()))
            onView(withText("#anime")).check(matches(isDisplayed()))

            onView(withId(R.id.edit_library_search))
                .perform(replaceText("Anime"), closeSoftKeyboard())
            onView(isRoot()).perform(waitFor(300))
            onView(withText("Anime Mix")).check(matches(isDisplayed()))
        }
    }

    @Test
    fun settingsShowsAudioOnlyToggle() {
        ActivityScenario.launch(MainActivity::class.java).use {
            onView(withId(R.id.nav_settings)).perform(click())
            onView(isRoot()).perform(waitFor(300))
            onView(withId(R.id.switch_audio_only)).check(matches(isDisplayed()))
            onView(withId(R.id.row_clear_cache)).check(matches(isDisplayed()))
            onView(withId(R.id.row_user_guide)).check(matches(isDisplayed()))
        }
    }

    private fun waitFor(delayMs: Long): ViewAction {
        return object : ViewAction {
            override fun getConstraints(): Matcher<View> = any(View::class.java)

            override fun getDescription(): String = "wait for $delayMs milliseconds"

            override fun perform(uiController: UiController, view: View?) {
                uiController.loopMainThreadForAtLeast(delayMs)
            }
        }
    }

    companion object {
        private fun buildRuntimePermissions(): Array<String> {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                arrayOf(Manifest.permission.READ_MEDIA_VIDEO)
            } else {
                arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
            }
        }
    }
}
