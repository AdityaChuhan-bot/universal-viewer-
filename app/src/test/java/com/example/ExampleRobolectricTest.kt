package com.example

import android.content.Context
import android.os.Looper
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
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
        composeRule.onNodeWithTag("home_file_picker").assertIsDisplayed()
        composeRule.onNodeWithTag("home_list").performScrollToNode(hasTestTag("home_browse_button"))
        composeRule.onNodeWithTag("home_browse_button").assertIsDisplayed()
        composeRule.onNodeWithTag("home_list").performScrollToNode(hasTestTag("home_open_file_cta"))
        composeRule.onNodeWithTag("home_open_file_cta").assertIsDisplayed()
    }

    @Test
    fun `browse, recent, and settings tabs function smoothly`() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_home").assertIsSelected()
        composeRule.onNodeWithTag("nav_browse").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_browse").assertIsSelected()
        composeRule.onNodeWithTag("browse_list").performScrollToNode(hasTestTag("saf_permission_panel"))
        composeRule.onNodeWithTag("saf_permission_panel").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_recent").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_recent").assertIsSelected()
        composeRule.onNodeWithTag("recent_list").performScrollToNode(hasTestTag("recent_open_file_button"))
        composeRule.onNodeWithTag("recent_open_file_button").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_settings").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasText("Liquid Glass Preview"))
        composeRule.onNodeWithText("Liquid Glass Preview").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("updates_enabled_switch"))
        composeRule.onNodeWithTag("updates_enabled_switch").assertIsDisplayed()
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("clear_cache_button"))
        composeRule.onNodeWithTag("clear_cache_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("cache_size_label"))
        composeRule.onNodeWithTag("cache_size_label").assertIsDisplayed()
    }
    @Test
    fun `glass tab bar drag selects settings and solid mode keeps navigation usable`() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_home").assertIsSelected()
        composeRule.onNodeWithTag("glass_bottom_nav").performTouchInput { swipeRight() }
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_settings").assertIsSelected()
        composeRule.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("surface_material_solid"))
        val solid = composeRule.onNodeWithTag("surface_material_solid")
        solid.performScrollTo()
        solid.assertIsDisplayed()
        solid.performTouchInput { click() }
        // Robolectric's paused Android looper must process the coroutine
        // continuation when DataStore completes its write on Dispatchers.IO.
        composeRule.waitUntil(timeoutMillis = 10_000) {
            shadowOf(Looper.getMainLooper()).idle()
            composeRule.onAllNodes(hasTestTag("surface_material_solid") and isSelected())
                .fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("surface_material_solid").assertIsSelected()
        composeRule.onNodeWithTag("nav_browse").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_browse").assertIsSelected()
        composeRule.onNodeWithTag("browse_list").assertIsDisplayed()
    }
}
