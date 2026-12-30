package com.myselfmanager.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import com.myselfmanager.app.ui.theme.HealthSyncTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Settings' cards when Settings is left and opened again, kept the way the shell keeps its pages. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], qualifiers = "w390dp-h1500dp-xhdpi", application = com.myselfmanager.app.TestApp::class)
class SettingsCardsTest {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun colourIsClosedAgainAndTheOthersStayAsTheyWereLeft() {
        var shown by mutableStateOf(true)
        rule.setContent {
            HealthSyncTheme {
                val pages = rememberSaveableStateHolder()
                if (shown) pages.SaveableStateProvider("settings") { SettingsScreen() }
            }
        }
        rule.onNodeWithContentDescription("Colour, closed").performClick()
        rule.onNodeWithContentDescription("Profile, closed").performClick()
        rule.onNodeWithContentDescription("Colour, open").assertExists()

        shown = false
        rule.waitForIdle()
        shown = true
        rule.waitForIdle()

        rule.onNodeWithContentDescription("Colour, closed").assertExists()
        rule.onNodeWithContentDescription("Profile, open").assertExists()
    }
}
