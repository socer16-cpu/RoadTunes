package com.example

import android.app.Application
import android.content.ComponentName
import android.os.Binder
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import com.example.playback.RoadTunesMediaService
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class MainActivityLaunchTest {

    @get:Rule
    val composeRule = createEmptyComposeRule()

    @Before
    fun setupServiceShadow() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Shadows.shadowOf(app).setComponentNameAndServiceForBindService(
            ComponentName(app, RoadTunesMediaService::class.java),
            Binder()
        )
    }

    @Test
    fun `main activity launches and displays RoadTunes UI`() {
        ActivityScenario.launch(MainActivity::class.java).use {
            composeRule.waitForIdle()
            composeRule.onNodeWithText("RoadTunes").assertIsDisplayed()
            composeRule.onNodeWithText("Library").assertIsDisplayed()
            composeRule.onNodeWithText("Playlists").assertIsDisplayed()
        }
    }
}
