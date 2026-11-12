package com.myself.app.mente

import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performSemanticsAction
import com.github.takahirom.roborazzi.captureRoboImage
import com.myself.app.ui.theme.HealthSyncTheme
import java.io.File
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Mente → Jogos screenshots. Images land in shared/build/outputs/roborazzi. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi", application = android.app.Application::class)
class JogosShots {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun lista() = shot("mente-jogos") {
        MenteHub(
            attempts = emptyList(),
            onClose = {},
            onSession = {},
            onPlay = {},
            onInfo = {},
            tab = "jogos",
            games = sampleBests(),
        )
    }

    @Test
    fun intro() = shot("mente-jogo-intro") { JogoIntroPreview() }

    @Test
    fun intruso() = shot("mente-jogo-intruso") { JogoIntrusoPreview() }

    @Test
    fun tom() = shot("mente-jogo-tom") { JogoTomPreview() }

    @Test
    fun chuva() = shot("mente-jogo-chuva") { JogoChuvaPreview() }

    @Test
    fun eco() = shot("mente-jogo-eco") { JogoEcoPreview() }

    @Test
    fun ponteiro() = shot("mente-jogo-ponteiro") { JogoPonteiroPreview() }

    @Test
    fun resultados() = shot("mente-jogo-resultados") { JogoResultadosPreview() }

    /** Real timers on the test clock: the bar drains, the verdict stamps in, the next board bounces in. */
    @Test
    fun aoVivo() {
        MentePace.fast = false
        MentePace.reset()
        rule.mainClock.autoAdvance = false
        rule.setContent {
            HealthSyncTheme {
                JogoScreen("jogo-intruso", null, sound = false, onSound = {}, onEngage = {}, onRecord = {}, onClose = {}, seed = 3L)
            }
        }
        rule.mainClock.advanceTimeBy(100)
        clickTag("Jogar")
        rule.mainClock.advanceTimeBy(4000)
        capture("mente-jogo-vivo-1")
        val answer = rule.onAllNodes(SemanticsMatcher.keyIsDefined(MenteAnswerKey), useUnmergedTree = true)
            .fetchSemanticsNodes().last().config[MenteAnswerKey]
        val tiles = rule.onAllNodesWithContentDescription("Quadrado $answer", useUnmergedTree = true)
        tiles[tiles.fetchSemanticsNodes().indexOfFirst { it.config.contains(SemanticsActions.OnClick) }]
            .performSemanticsAction(SemanticsActions.OnClick)
        rule.mainClock.advanceTimeBy(150)
        capture("mente-jogo-vivo-2")
        rule.mainClock.advanceTimeBy(500)
        capture("mente-jogo-vivo-3")
        rule.mainClock.advanceTimeBy(1200)
        capture("mente-jogo-vivo-4")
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
