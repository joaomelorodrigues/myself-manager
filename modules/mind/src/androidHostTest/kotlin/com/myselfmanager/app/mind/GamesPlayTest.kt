package com.myselfmanager.app.mind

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
import com.myselfmanager.app.platform.filesPath
import com.myselfmanager.app.ui.theme.HealthSyncTheme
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
@Config(sdk = [33], application = com.myselfmanager.app.TestApp::class, qualifiers = "w360dp-h640dp")
class GamesPlayTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val recorded = AtomicReference<GameOutcome?>(null)
    private var engaged = 0

    @Before
    fun pace() {
        MindPace.fast = true
        MindPace.reset()
        recorded.set(null)
        engaged = 0
        rule.mainClock.autoAdvance = false
    }

    @After
    fun restore() {
        MindPace.fast = false
        rule.mainClock.autoAdvance = true
    }

    @Test
    fun oddOneOutScoresHitsCostsLivesAndEndsOnTheResults() {
        play("game-odd-one-out")
        repeat(2) {
            clickDesc("Square ${answer()}")
            assertTrue(dump(), existsAny("Lightning.", "Spot on.", "Got it.", "That's it.", "Well spotted."))
            tick()
        }
        repeat(3) {
            val right = answer().toInt()
            clickDesc("Square ${if (right == 1) 2 else 1}")
            assertTrue(dump(), exists("Not that one."))
            tick()
        }
        settle()
        val outcome = recorded.get()
        assertNotNull(dump(), outcome)
        assertEquals(2, outcome!!.hits)
        assertEquals(2, outcome.bestStreak)
        assertEquals(3, outcome.level)
        assertTrue(outcome.points >= 2 * (10 + 5))
        assertTrue(exists("Game over"))
        assertTrue(exists("First record!"))
        assertEquals(1, engaged)
    }

    @Test
    fun aTimeoutCountsAsAMiss() {
        play("game-odd-one-out")
        tick()
        assertTrue(dump(), exists("Time's up."))
        assertTrue(descExists("Lives 2 of 3"))
    }

    @Test
    fun toneScoresByHowCloseTheColourIs() {
        play("game-tone")
        val (h, _, _) = toneAnswer()
        tick()
        setProgress("Hue", h / 360f)
        clickTag("Confirm")
        assertTrue(dump(), exists("Bullseye."))
        tick()
        val second = toneAnswer()
        tick()
        setProgress("Hue", ((second.first + 50f) % 360f) / 360f)
        clickTag("Confirm")
        assertFalse(exists("Bullseye."))
        tick()
        settle()
        val outcome = recorded.get()
        assertNotNull(dump(), outcome)
        assertEquals(2, outcome!!.played)
        assertEquals(1, outcome.hits)
        assertTrue(outcome.points in 100..199)
        assertTrue(outcome.accuracy!! in 50..99)
        assertTrue(exists("Round by round"))
    }

    @Test
    fun rainAsksForTheCountAfterTheLastDrop() {
        play("game-rain")
        untilTagClickable("Option ${answer()}")
        clickTag("Option ${answer()}")
        assertTrue(dump(), existsPart("There were "))
        tick()
        repeat(3) {
            val right = answer().toInt()
            untilTagClickable("Option $right")
            val wrong = rule.onAllNodes(SemanticsMatcher("option") { node ->
                node.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("Option") == true
            }, useUnmergedTree = true).fetchSemanticsNodes()
                .map { it.config[SemanticsProperties.TestTag] }
                .first { it != "Option $right" }
            clickTag(wrong)
            assertTrue(dump(), existsAny("So close.", "Not that one."))
            tick()
        }
        settle()
        val outcome = recorded.get()
        assertNotNull(dump(), outcome)
        assertEquals(1, outcome!!.hits)
        assertEquals(15, outcome.points)
    }

    @Test
    fun echoRepeatsTheChainAndAWrongKeyEndsTheStreak() {
        play("game-echo")
        val chain = answer().split(",")
        assertEquals(3, chain.size)
        untilDescClickable("Key ${chain.first()}")
        chain.forEach { clickDesc("Key $it") }
        assertTrue(dump(), descExists("Points 30"))
        tick()
        val longer = answer().split(",")
        assertEquals(4, longer.size)
        untilDescClickable("Key ${longer.first()}")
        val wrong = (1..4).first { it.toString() != longer.first() }
        clickDesc("Key $wrong")
        assertTrue(dump(), exists("Wrong order."))
        assertTrue(descExists("Lives 2 of 3"))
    }

    @Test
    fun clockHandScoresDegreesOff() {
        play("game-clock-hand")
        val target = answer().toFloat()
        tick()
        setProgress("Clock hand", target)
        clickTag("Confirm")
        assertTrue(dump(), exists("Bullseye."))
        tick()
        val next = answer().toFloat()
        tick()
        setProgress("Clock hand", (next + 8f) % 180f)
        clickTag("Confirm")
        assertTrue(dump(), exists("Very close."))
        assertTrue(existsPart("Off by 8.0"))
        tick()
        settle()
        val outcome = recorded.get()
        assertNotNull(dump(), outcome)
        assertEquals(100 + 68, outcome!!.points)
        assertEquals(84, outcome.accuracy)
    }

    @Test
    fun playAgainStartsAFreshGame() {
        play("game-odd-one-out")
        repeat(3) {
            val right = answer().toInt()
            clickDesc("Square ${if (right == 1) 2 else 1}")
            tick()
        }
        settle()
        assertNotNull(recorded.get())
        clickTag("Play again")
        settle()
        assertTrue(dump(), descExists("Points 0"))
        assertTrue(descExists("Lives 3 of 3"))
        assertEquals(2, engaged)
    }

    @Test
    fun theViewModelRecordsAGameOnceAsAnAttemptAndABest() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        MindStore(app.filesPath).write(MindFile())
        val model = MindViewModel(app)
        model.playGame("game-echo")
        model.engage()
        model.recordGame(GameOutcome("game-tone", 50, 1, 1, 1, 1, 90))
        assertEquals(0, model.ui.value.file.attempts.size)
        model.recordGame(GameOutcome("game-echo", 120, 3, 4, 6, 3, null))
        val file = model.ui.value.file
        assertEquals("game-echo", file.attempts.single().exercise)
        assertEquals("120 points · streak 3 · level 4", file.attempts.single().detail)
        assertEquals(GameBest(120, 3, 4, 1), file.games["game-echo"])
        assertFalse(model.ui.value.engaged)
        assertEquals(file, MindStore(app.filesPath).read())
        model.back()
        assertEquals("hub", model.ui.value.page)
    }

    @Test
    fun leavingAGameInProgressAsksFirstAndSavesNothing() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        MindStore(app.filesPath).write(MindFile())
        rule.mainClock.autoAdvance = true
        rule.setContent { HealthSyncTheme { MindScreen(onClose = {}) } }
        rule.waitForIdle()
        clickTag("Echo")
        clickTag("Play")
        rule.activity.onBackPressedDispatcher.onBackPressed()
        rule.waitForIdle()
        assertTrue(dump(), exists("Leave the game?"))
        assertTrue(exists("This game won't be saved."))
        rule.onAllNodesWithText("Leave")[0].performSemanticsAction(SemanticsActions.OnClick)
        rule.waitForIdle()
        assertTrue(dump(), exists("Odd one out"))
        assertTrue(MindStore(app.filesPath).read().attempts.isEmpty())
    }

    // --- helpers ---------------------------------------------------------------------------------

    private fun play(id: String) {
        rule.setContent {
            HealthSyncTheme {
                GameScreen(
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
        clickTag("Play")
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
            MindPace.step()
            androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        }
        frame()
        frame()
    }

    private fun answer(): String {
        rule.waitForIdle()
        val nodes = rule.onAllNodes(SemanticsMatcher.keyIsDefined(MindAnswerKey), useUnmergedTree = true).fetchSemanticsNodes()
        if (nodes.isEmpty()) throw AssertionError("no answer. ${dump()}")
        return nodes.last().config[MindAnswerKey]
    }

    private fun toneAnswer(): Triple<Float, Float, Float> {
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
        if (index < 0) throw AssertionError("no clickable '$tag'. ${dump()}")
        nodes[index].performSemanticsAction(SemanticsActions.OnClick)
        frame()
    }

    private fun clickDesc(description: String) {
        val nodes = rule.onAllNodesWithContentDescription(description, useUnmergedTree = true)
        val index = nodes.fetchSemanticsNodes().indexOfFirst { it.config.contains(SemanticsActions.OnClick) && !it.config.contains(SemanticsProperties.Disabled) }
        if (index < 0) throw AssertionError("no clickable '$description'. ${dump()}")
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
        if (!ready()) throw AssertionError("still no $label. ${dump()}")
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
