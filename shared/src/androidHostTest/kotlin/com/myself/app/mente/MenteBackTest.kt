package com.myself.app.mente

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
import com.myself.app.ui.theme.HealthSyncTheme
import java.util.concurrent.atomic.AtomicBoolean

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], application = android.app.Application::class)
class MenteBackTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun systemBackOnTheListReturnsHome() {
        val closed = AtomicBoolean(false)
        rule.setContent { HealthSyncTheme { MenteScreen(onClose = { closed.set(true) }) } }
        rule.waitForIdle()
        rule.activity.onBackPressedDispatcher.onBackPressed()
        rule.waitForIdle()
        assertTrue(closed.get())
    }

    @Test
    fun backArrowLeavesAnUnstartedExerciseWithoutAScore() {
        rule.setContent { HealthSyncTheme { MenteScreen(onClose = {}) } }
        rule.onNodeWithText("Campo visual").performScrollTo().performClick()
        rule.onNodeWithContentDescription("Fechar").performClick()
        rule.onNodeWithText("Começar").assertExists()
        rule.onNodeWithText("limiar").assertDoesNotExist()
    }

    @Test
    fun systemBackDuringARunAsksBeforeLeaving() {
        rule.setContent { HealthSyncTheme { MenteScreen(onClose = {}) } }
        rule.onNodeWithText("Campo visual").performScrollTo().performClick()
        rule.onNodeWithText("Começar").performClick()
        rule.waitForIdle()
        rule.activity.onBackPressedDispatcher.onBackPressed()
        rule.onNodeWithText("Sair do exercício?").assertExists()
        rule.onNodeWithText("Sair").performClick()
        rule.onNodeWithText("Começar").assertExists()
        rule.onNodeWithText("limiar").assertDoesNotExist()
    }
}
