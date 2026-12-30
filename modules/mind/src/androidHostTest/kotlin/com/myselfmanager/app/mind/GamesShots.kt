package com.myselfmanager.app.mind

import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import com.github.takahirom.roborazzi.captureRoboImage
import com.myselfmanager.app.ui.theme.HealthSyncTheme
import java.io.File
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Mind → Games screenshots. Images land in modules/mind/build/outputs/roborazzi. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi", application = com.myselfmanager.app.TestApp::class)
class GamesShots {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun gamesList() = shot("mind-games") {
        MindHub(
            attempts = emptyList(),
            onClose = {},
            onSession = {},
            onPlay = {},
            onInfo = {},
            games = sampleBests(),
        )
    }

    @Test
    fun intro() = shot("mind-game-intro") { GameIntroPreview() }

    @Test
    fun oddOneOut() = shot("mind-game-odd-one-out") { GameOddOneOutPreview() }

    @Test
    fun tone() = shot("mind-game-tone") { GameTonePreview() }

    @Test
    fun rain() = shot("mind-game-rain") { GameRainPreview() }

    @Test
    fun echo() = shot("mind-game-echo") { GameEchoPreview() }

    @Test
    fun clockHand() = shot("mind-game-clock-hand") { GameClockHandPreview() }

    @Test
    fun results() = shot("mind-game-results") { GameResultsPreview() }

    /** Real timers on the test clock: the bar drains, the verdict stamps in, the next board bounces in. */
    @Test
    fun live() {
        MindPace.fast = false
        MindPace.reset()
        rule.mainClock.autoAdvance = false
        rule.setContent {
            HealthSyncTheme {
                GameScreen("game-odd-one-out", null, sound = false, onSound = {}, onEngage = {}, onRecord = {}, onClose = {}, seed = 3L)
            }
        }
        rule.mainClock.advanceTimeBy(100)
        clickTag("Play")
        rule.mainClock.advanceTimeBy(4000)
        capture("mind-game-live-1")
        val answer = rule.onAllNodes(SemanticsMatcher.keyIsDefined(MindAnswerKey), useUnmergedTree = true)
            .fetchSemanticsNodes().last().config[MindAnswerKey]
        val tiles = rule.onAllNodesWithContentDescription("Square $answer", useUnmergedTree = true)
        tiles[tiles.fetchSemanticsNodes().indexOfFirst { it.config.contains(SemanticsActions.OnClick) }]
            .performSemanticsAction(SemanticsActions.OnClick)
        rule.mainClock.advanceTimeBy(150)
        capture("mind-game-live-2")
        rule.mainClock.advanceTimeBy(500)
        capture("mind-game-live-3")
        rule.mainClock.advanceTimeBy(1200)
        capture("mind-game-live-4")
        rule.mainClock.autoAdvance = true
    }

    private fun clickTag(tag: String) {
        val nodes = rule.onAllNodesWithTag(tag, useUnmergedTree = true)
        nodes[nodes.fetchSemanticsNodes().indexOfFirst { it.config.contains(SemanticsActions.OnClick) }]
            .performSemanticsAction(SemanticsActions.OnClick)
    }

    private fun capture(name: String) {
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(File(dir, "$name.png"))
    }

    private fun shot(name: String, content: @Composable () -> Unit) {
        rule.setContent { HealthSyncTheme(content) }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(File(dir, "$name.png"))
    }

    companion object {
        private val dir = File("build/outputs/roborazzi")

        @JvmStatic
        @BeforeClass
        fun prepare() {
            dir.mkdirs()
        }
    }
}
