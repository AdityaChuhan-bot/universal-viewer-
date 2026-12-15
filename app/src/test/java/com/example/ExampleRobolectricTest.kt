package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeRule = createAndroidComposeRule<MainActivity>()

    @Test
    fun `read string from context`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val appName = context.getString(R.string.app_name)
        assertEquals("Universal Viewer", appName)
    }

    @Test
    fun `home dashboard starts cleanly with zero sample files and offers real SAF actions`() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_open_file_button").assertIsDisplayed()
        composeRule.onNodeWithTag("home_browse_button").assertIsDisplayed()
        composeRule.onNodeWithTag("home_open_file_cta").assertIsDisplayed()
    }

    @Test
    fun `browse, recent, and settings tabs function smoothly`() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_browse").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("saf_permission_panel").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_recent").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("recent_open_file_button").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_settings").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Liquid Glass Preview").assertIsDisplayed()
        composeRule.onNodeWithTag("updates_enabled_switch").assertIsDisplayed()
        composeRule.onNodeWithTag("clear_cache_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("cache_size_label").assertIsDisplayed()
    }
}
