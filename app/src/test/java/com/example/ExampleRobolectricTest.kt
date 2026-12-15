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
    fun `home dashboard navigates to pdf viewer and back`() {
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Architecture_Spec_v3.pdf").assertIsDisplayed()
        composeRule.onNodeWithTag("resume_button").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithTag("pdf_page_counter").assertIsDisplayed()
        composeRule.onNodeWithTag("pdf_fit_button").assertIsDisplayed()
        composeRule.onNodeWithTag("pdf_fullscreen_toggle").assertIsDisplayed()

        composeRule.onNodeWithTag("header_back_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("home_browse_button").assertIsDisplayed()
    }

    @Test
    fun `browse and settings tabs function smoothly`() {
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("nav_browse").performClick()
        composeRule.waitForIdle()

        composeRule.onNodeWithText("Product_Review_Q4.pptx").assertIsDisplayed()
        composeRule.onNodeWithTag("volume_tab_sd_card").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithTag("saf_permission_panel").assertIsDisplayed()

        composeRule.onNodeWithTag("nav_settings").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("Liquid Glass Preview").assertIsDisplayed()
        composeRule.onNodeWithTag("clear_cache_button").performClick()
        composeRule.waitForIdle()
        composeRule.onNodeWithText("0.0 MB · 100% Local").assertIsDisplayed()
    }
}
