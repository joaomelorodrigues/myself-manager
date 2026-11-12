package com.myself.app.mente

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.test.core.app.ApplicationProvider
import com.myself.app.platform.filesPath
import com.myself.app.ui.theme.HealthSyncTheme
import java.util.concurrent.atomic.AtomicReference
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], application = android.app.Application::class, qualifiers = "w360dp-h640dp")
class JogosPlayTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val recorded = AtomicReference<GameOutcome?>(null)
    private var engaged = 0

    @Before
    fun pace() {
        MentePace.fast = true
        MentePace.reset()
        recorded.set(null)
        engaged = 0
        rule.mainClock.autoAdvance = false
    }

    @After
    fun restore() {
        MentePace.fast = false
        rule.mainClock.autoAdvance = true
    }

    @Test
    fun intrusoScoresHitsCostsLivesAndEndsOnTheResults() {
        play("jogo-intruso")
        repeat(2) {
            clickDesc("Quadrado ${answer()}")
            assertTrue(dump(), existsAny("Relâmpago.", "Certeiro.", "Apanhado.", "Isso mesmo.", "Bem visto."))
            tick()
        }
        repeat(3) {
            val right = answer().toInt()
            clickDesc("Quadrado ${if (right == 1) 2 else 1}")
            assertTrue(dump(), exists("Não era esse."))
            tick()
        }
        settle()
        val outcome = recorded.get()
        assertNotNull(dump(), outcome)
        assertEquals(2, outcome!!.hits)
        assertEquals(2, outcome.bestStreak)
        assertEquals(3, outcome.level)
        assertTrue(outcome.points >= 2 * (10 + 5))
        assertTrue(exists("Fim da partida"))
        assertTrue(exists("Primeiro recorde!"))
        assertEquals(1, engaged)
    }

    @Test
    fun aTimeoutCountsAsAMiss() {
        play("jogo-intruso")
        tick()
        assertTrue(dump(), exists("O tempo voou."))
        assertTrue(descExists("Vidas 2 de 3"))
    }

    @Test
    fun tomScoresByHowCloseTheColourIs() {
        play("jogo-tom")
        val (h, _, _) = tomAnswer()
        tick()
        setProgress("Tom", h / 360f)
        clickTag("Confirmar")
        assertTrue(dump(), exists("Na mouche."))
        tick()
        val second = tomAnswer()
        tick()
        setProgress("Tom", ((second.first + 50f) % 360f) / 360f)
        clickTag("Confirmar")
        assertFalse(exists("Na mouche."))
        tick()
        settle()
        val outcome = recorded.get()
        assertNotNull(dump(), outcome)
        assertEquals(2, outcome!!.played)
        assertEquals(1, outcome.hits)
        assertTrue(outcome.points in 100..199)
        assertTrue(outcome.accuracy!! in 50..99)
        assertTrue(exists("Ronda a ronda"))
    }

    @Test
    fun chuvaAsksForTheCountAfterTheLastDrop() {
        play("jogo-chuva")
        untilTagClickable("Opção ${answer()}")
        clickTag("Opção ${answer()}")
        assertTrue(dump(), existsPart("Eram "))
        tick()
        repeat(3) {
            val right = answer().toInt()
            untilTagClickable("Opção $right")
            val wrong = rule.onAllNodes(SemanticsMatcher("opção") { node ->
                node.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("Opção") == true
            }, useUnmergedTree = true).fetchSemanticsNodes()
                .map { it.config[SemanticsProperties.TestTag] }
                .first { it != "Opção $right" }
            clickTag(wrong)
            assertTrue(dump(), existsAny("Por um triz.", "Não era esse."))
            tick()
        }
        settle()
        val outcome = recorded.get()
        assertNotNull(dump(), outcome)
        assertEquals(1, outcome!!.hits)
        assertEquals(15, outcome.points)
    }

    @Test
    fun ecoRepeatsTheChainAndAWrongKeyEndsTheStreak() {
        play("jogo-eco")
        val chain = answer().split(",")
        assertEquals(3, chain.size)
        untilDescClickable("Tecla ${chain.first()}")
        chain.forEach { clickDesc("Tecla $it") }
        assertTrue(dump(), descExists("Pontos 30"))
        tick()
        val longer = answer().split(",")
        assertEquals(4, longer.size)
        untilDescClickable("Tecla ${longer.first()}")
        val wrong = (1..4).first { it.toString() != longer.first() }
        clickDesc("Tecla $wrong")
        assertTrue(dump(), exists("Trocaste a ordem."))
        assertTrue(descExists("Vidas 2 de 3"))
    }

    @Test
    fun ponteiroScoresDegreesOff() {
        play("jogo-ponteiro")
        val target = answer().toFloat()
        tick()
        setProgress("Ponteiro", target)
        clickTag("Confirmar")
        assertTrue(dump(), exists("Na mouche."))
        tick()
        val next = answer().toFloat()
        tick()
        setProgress("Ponteiro", (next + 8f) % 180f)
        clickTag("Confirmar")
        assertTrue(dump(), exists("Bem perto."))
        assertTrue(existsPart("Desvio de 8,0"))
        tick()
        settle()
        val outcome = recorded.get()
        assertNotNull(dump(), outcome)
        assertEquals(100 + 68, outcome!!.points)
        assertEquals(84, outcome.accuracy)
    }

    @Test
    fun playAgainStartsAFreshGame() {
        play("jogo-intruso")
        repeat(3) {
            val right = answer().toInt()
            clickDesc("Quadrado ${if (right == 1) 2 else 1}")
            tick()
        }
        settle()
        assertNotNull(recorded.get())
        clickTag("Jogar outra vez")
        settle()
        assertTrue(dump(), descExists("Pontos 0"))
        assertTrue(descExists("Vidas 3 de 3"))
        assertEquals(2, engaged)
    }

    @Test
    fun theViewModelRecordsAGameOnceAsAnAttemptAndABest() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        MenteStore(app.filesPath).write(MenteFile())
        val model = MenteViewModel(app)
        model.playGame("jogo-eco")
        assertEquals("jogos", model.ui.value.hubTab)
        model.engage()
        model.recordGame(GameOutcome("jogo-tom", 50, 1, 1, 1, 1, 90))
        assertEquals(0, model.ui.value.file.attempts.size)
        model.recordGame(GameOutcome("jogo-eco", 120, 3, 4, 6, 3, null))
        val file = model.ui.value.file
        assertEquals("jogo-eco", file.attempts.single().exercise)
        assertEquals("120 pontos · série 3 · nível 4", file.attempts.single().detail)
        assertEquals(GameBest(120, 3, 4, 1), file.games["jogo-eco"])
        assertFalse(model.ui.value.engaged)
        assertEquals(file, MenteStore(app.filesPath).read())
        model.back()
        assertEquals("hub", model.ui.value.page)
        assertEquals("jogos", model.ui.value.hubTab)
    }

    @Test
    fun leavingAGameInProgressAsksFirstAndSavesNothing() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        MenteStore(app.filesPath).write(MenteFile())
        rule.mainClock.autoAdvance = true
        rule.setContent { HealthSyncTheme { MenteScreen(onClose = {}) } }
        rule.waitForIdle()
        rule.onAllNodesWithText("Jogos")[0].performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        clickTag("Eco")
        clickTag("Jogar")
        rule.activity.onBackPressedDispatcher.onBackPressed()
        rule.waitForIdle()
        assertTrue(dump(), exists("Sair do jogo?"))
        assertTrue(exists("Esta partida não fica gravada."))
        rule.onAllNodesWithText("Sair")[0].performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        assertTrue(dump(), exists("O intruso"))
        assertTrue(MenteStore(app.filesPath).read().attempts.isEmpty())
    }

    // --- helpers ---------------------------------------------------------------------------------

    private fun play(id: String) {
        rule.setContent {
            HealthSyncTheme {
                JogoScreen(
                    id = id,
                    best = null,
                    sound = false,
                    onSound = {},
                    onEngage = { engaged++ },
                    onRecord = { recorded.set(it) },
                    onClose = {},
                    seed = 7L,
                )
            }
        }
        frame()
        clickTag("Jogar")
        settle()
    }

    private fun frame() {
        rule.mainClock.advanceTimeByFrame()
        rule.waitForIdle()
    }

    /** Lets transitions and purely visual delays finish. Game waits only move on [tick]. */
    private fun settle() {
        if (rule.mainClock.autoAdvance) {
            rule.waitForIdle()
            return
        }
        rule.mainClock.advanceTimeBy(1200)
        rule.waitForIdle()
    }

    private fun tick() {
        rule.runOnUiThread {
            MentePace.step()
            androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        }
        frame()
        frame()
    }

    private fun answer(): String {
        rule.waitForIdle()
        val nodes = rule.onAllNodes(SemanticsMatcher.keyIsDefined(MenteAnswerKey), useUnmergedTree = true).fetchSemanticsNodes()
        if (nodes.isEmpty()) throw AssertionError("sem resposta. ${dump()}")
        return nodes.last().config[MenteAnswerKey]
    }

    private fun tomAnswer(): Triple<Float, Float, Float> {
        val parts = answer().split(";").map { it.toFloat() }
        return Triple(parts[0], parts[1], parts[2])
    }

    private fun setProgress(description: String, value: Float) {
        val matcher = hasContentDescription(description) and SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress)
        rule.onNode(matcher, useUnmergedTree = true).performSemanticsAction(SemanticsActions.SetProgress) { it(value) }
        frame()
    }

    private fun clickTag(tag: String) {
        val nodes = rule.onAllNodesWithTag(tag, useUnmergedTree = true)
        val index = nodes.fetchSemanticsNodes().indexOfFirst { it.config.contains(SemanticsActions.OnClick) && !it.config.contains(SemanticsProperties.Disabled) }
        if (index < 0) throw AssertionError("sem '$tag' clicável. ${dump()}")
        nodes[index].performSemanticsAction(SemanticsActions.OnClick)
        frame()
    }

    private fun clickDesc(description: String) {
        val nodes = rule.onAllNodesWithContentDescription(description, useUnmergedTree = true)
        val index = nodes.fetchSemanticsNodes().indexOfFirst { it.config.contains(SemanticsActions.OnClick) && !it.config.contains(SemanticsProperties.Disabled) }
        if (index < 0) throw AssertionError("sem '$description' clicável. ${dump()}")
        nodes[index].performSemanticsAction(SemanticsActions.OnClick)
        frame()
    }

    private fun untilTagClickable(tag: String) = until(tag) {
        rule.onAllNodesWithTag(tag, useUnmergedTree = true).fetchSemanticsNodes().any { it.config.contains(SemanticsActions.OnClick) && !it.config.contains(SemanticsProperties.Disabled) }
    }

    private fun untilDescClickable(description: String) = until(description) {
        rule.onAllNodesWithContentDescription(description, useUnmergedTree = true).fetchSemanticsNodes().any { it.config.contains(SemanticsActions.OnClick) && !it.config.contains(SemanticsProperties.Disabled) }
    }

    private fun until(label: String, ready: () -> Boolean) {
        repeat(80) {
            if (ready()) return
            tick()
        }
        if (!ready()) throw AssertionError("ainda sem $label. ${dump()}")
    }

    private fun exists(text: String) = rule.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun existsAny(vararg texts: String) = texts.any { exists(it) }

    private fun existsPart(text: String) = rule.onAllNodesWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun descExists(text: String) = rule.onAllNodesWithContentDescription(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun dump(): String {
        val nodes = rule.onAllNodes(SemanticsMatcher("all") { true }, useUnmergedTree = true).fetchSemanticsNodes()
        return nodes.mapNotNull { node ->
            val text = node.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }
            val desc = node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()
            val tag = node.config.getOrNull(SemanticsProperties.TestTag)
            listOfNotNull(text?.let { "T[$it]" }, desc?.let { "D[$it]" }, tag?.let { "#$it" }).joinToString("").ifBlank { null }
        }.joinToString(" | ")
    }
}
