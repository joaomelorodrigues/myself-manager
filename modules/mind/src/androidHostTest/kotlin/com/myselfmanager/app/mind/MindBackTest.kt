package com.myselfmanager.app.mind

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import com.myselfmanager.app.ui.theme.HealthSyncTheme
import java.util.concurrent.atomic.AtomicBoolean

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], application = com.myselfmanager.app.TestApp::class)
class MindBackTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun systemBackOnTheListReturnsHome() {
        val closed = AtomicBoolean(false)
        rule.setContent { HealthSyncTheme { MindScreen(onClose = { closed.set(true) }) } }
        rule.waitForIdle()
        rule.activity.onBackPressedDispatcher.onBackPressed()
        rule.waitForIdle()
        assertTrue(closed.get())
    }

    @Test
    fun backArrowLeavesAnUnstartedExerciseWithoutAScore() {
        rule.setContent { HealthSyncTheme { MindScreen(onClose = {}) } }
        rule.onNodeWithText("Visual field").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Close").performClick()
        rule.onNodeWithText("Start").assertExists()
        rule.onNodeWithText("threshold").assertDoesNotExist()
    }

    @Test
    fun systemBackDuringARunAsksBeforeLeaving() {
        rule.setContent { HealthSyncTheme { MindScreen(onClose = {}) } }
        rule.onNodeWithText("Visual field").performScrollTo().performClick()
        rule.onNodeWithText("Start").performClick()
        rule.waitForIdle()
        rule.activity.onBackPressedDispatcher.onBackPressed()
        rule.onNodeWithText("Leave the exercise?").assertExists()
        rule.onNodeWithText("Leave").performClick()
        rule.onNodeWithText("Start").assertExists()
        rule.onNodeWithText("threshold").assertDoesNotExist()
    }
}
