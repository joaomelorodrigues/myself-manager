package com.myselfmanager.app.mind

import androidx.activity.ComponentActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.performTextInput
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
import com.myselfmanager.app.ui.theme.HealthSyncTheme
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], application = com.myselfmanager.app.TestApp::class, qualifiers = "w360dp-h640dp")
class MindPlayTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val finished = AtomicReference<PlayResult?>(null)

    @Before
    fun pace() {
        MindPace.fast = true
        MindPace.reset()
        finished.set(null)
        rule.mainClock.autoAdvance = false
    }

    @After
    fun restore() {
        MindPace.fast = false
        rule.mainClock.autoAdvance = true
    }

    @Test
    fun fieldAcceptsCenterAndStarAndRejectsAWrongCenter() {
        showGame("visual-field")
        click("Start")
        answerField(correct = true)
        answerField(correct = false)
        val result = finished.get()
        assertNotNull(result)
        assertTrue(result!!.detail.startsWith("1/2"))
    }

    @Test
    fun nBackScoresTheCellAndTheLetter() {
        showGame("nback", level = 1)
        val seen = mutableListOf<Pair<Int, Char>>()
        repeat(4) {
            val desc = tagged("Square").single()
            val parts = desc.removePrefix("Square ").split(" ")
            val item = parts[0].toInt() to parts[1].single()
            val same = seen.size >= 1 && seen[seen.lastIndex] == item
            seen += item
            click(if (same) "Same" else "Different")
        }
        assertTrue(finished.get()!!.detail.contains("100%"))
    }

    @Test
    fun nBackWrongAnswerIsNotCountedRight() {
        showGame("nback", level = 1)
        repeat(4) { click("Same") }
        assertFalse(finished.get()!!.detail.contains("100%"))
    }

    @Test
    fun corsiPlaysTheShownOrderAndRaisesTheSpanAfterTwoHits() {
        showGame("corsi", level = 3)
        playCorsi(correct = true)
        val result = finished.get()
        assertEquals(result?.detail ?: dump(), 3.0, result?.score ?: -1.0, 0.01)
        assertEquals(3, result?.level)
    }

    @Test
    fun corsiDropsTheSpanAfterAMiss() {
        showGame("corsi", level = 3)
        playCorsi(correct = false)
        val result = finished.get()
        assertEquals(result?.detail ?: dump(), 2, result?.level)
    }

    @Test
    fun stroopUsesInkAndATimeoutCountsAsWrong() {
        showGame("stroop")
        click(tagged("Ink").single().removePrefix("Ink "))
        click(tagged("Ink").single().removePrefix("Ink "))
        assertTrue(finished.get()?.detail ?: dump(), finished.get()?.detail?.startsWith("2/2") == true)
    }

    @Test
    fun stroopTimeoutCountsAsWrong() {
        showGame("stroop")
        val ink = tagged("Ink").single().removePrefix("Ink ")
        click(listOf("Red", "Green", "Blue", "Yellow").first { it != ink })
        ticks(1)
        assertTrue(finished.get()?.detail ?: dump(), finished.get()?.detail?.startsWith("0/2") == true)
    }

    @Test
    fun goNoGoTapsGreenAndCountsARedTap() {
        showGame("gono")
        var reds = 0
        repeat(4) {
            val stop = rule.onAllNodesWithTag("Stop", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            if (stop) {
                click("Stop")
                reds++
            } else click("Tap")
            ticks(1)
        }
        val detail = finished.get()!!.detail
        assertTrue(detail, detail.contains("Red taps") && detail.contains("right"))
    }

    @Test
    fun goNoGoWithoutTappingCountsEveryMissedGreen() {
        showGame("gono")
        repeat(4) { ticks(1) }
        val result = finished.get() ?: throw AssertionError(dump())
        val greens = Regex("right 0/(\\d+)").find(result.detail)!!.groupValues[1].toInt()
        assertEquals(result.detail, greens.toDouble(), result.score, 0.01)
    }

    @Test
    fun aPausedGameDoesNotRunOnBehindTheDialog() {
        showGame("gono")
        MindPace.paused.value = true
        repeat(6) { ticks(1) }
        assertEquals(null, finished.get())
        MindPace.paused.value = false
        for (step in 0 until 8) {
            if (finished.get() != null) break
            ticks(1)
        }
        assertNotNull(finished.get())
    }

    @Test
    fun aNewRecallCardWaitsForTomorrow() {
        val saved = AtomicReference<List<RecallCard>?>(null)
        val live = mutableStateOf(emptyList<RecallCard>())
        show {
            MindGame("recall", 0, emptyList(), live.value, 3, {}, { live.value = it; saved.set(it) }, { finished.set(it) })
        }
        val fields = rule.onAllNodes(hasSetTextAction())
        fields[0].performTextInput("Capital")
        fields[1].performTextInput("Lisbon")
        click("Save card")
        rule.onNodeWithText("I'll ask you tomorrow", substring = true).assertExists()
        assertTrue(rule.onAllNodesWithText("Check").fetchSemanticsNodes().isEmpty())
        val today = com.myselfmanager.app.export.LisbonTime.today().toString()
        assertTrue(saved.get()!!.single().due > today)
        click("Finish")
        assertTrue(finished.get()!!.skipped)
    }

    @Test
    fun lociIgnoresBlankLines() {
        showGame("loci", places = listOf("kitchen", "street", "square"))
        val words = mutableListOf<String>()
        repeat(3) {
            words += tagged("Word").single().removePrefix("Word ")
            ticks(1)
        }
        untilNode({ rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }, "answer field")
        rule.onNode(hasSetTextAction()).performTextInput("\n" + words.joinToString("\n\n"))
        click("Check")
        assertTrue(finished.get()!!.detail, finished.get()!!.detail.startsWith("3/3"))
    }

    @Test
    fun switchFollowsTheRuleOnScreen() {
        showGame("task-switch")
        repeat(3) {
            val parity = exists("Even or odd?")
            val number = tagged("Number").single().removePrefix("Number ").toInt()
            val left = if (parity) number % 2 == 0 else number < 5
            click(if (parity) if (left) "Even" else "Odd" else if (left) "≤ 4" else "≥ 6")
        }
        assertTrue(finished.get()?.detail ?: dump(), finished.get()?.detail?.startsWith("3/3") == true)
    }

    @Test
    fun rotationTellsMirrorFromTurn() {
        showGame("rotation")
        repeat(2) { click(answerHint()) }
        assertTrue(finished.get()?.detail ?: dump(), finished.get()?.detail?.startsWith("2/2") == true)
    }

    @Test
    fun schulteFollowsTheNumbersAndCountsAnEarlyTap() {
        showGame("schulte")
        click("2")
        (1..9).forEach { click("$it") }
        assertTrue(finished.get()!!.detail.contains("1 error"))
    }

    /** 520dp is what a 640dp tall phone leaves under the system's bars and the exercise's own. */
    @Test
    @Config(qualifiers = "w360dp-h520dp")
    fun theAnswersFitASmallScreen() {
        val id = mutableStateOf("nback")
        show { androidx.compose.runtime.key(id.value) { MindGame(id.value, 3, emptyList(), emptyList(), 3, {}, {}, { finished.set(it) }) } }
        val bottom = rule.onRoot().fetchSemanticsNode().boundsInRoot.bottom
        listOf("nback" to "Same", "stroop" to "Yellow", "gono" to null, "task-switch" to "Odd", "rotation" to "Mirror", "span" to "True", "arithmetic" to "OK", "faces" to "Next", "reasoning" to null, "schulte" to "36")
            .forEach { (game, last) ->
                rule.runOnUiThread {
                    id.value = game
                    androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
                }
                repeat(3) { frame() }
                val buttons = rule.onAllNodes(hasClickAction(), useUnmergedTree = true).fetchSemanticsNodes()
                assertTrue(game, buttons.isNotEmpty())
                // Unclipped: what is under the fold still says where it is.
                assertTrue(game, buttons.all { it.positionInRoot.y + it.size.height <= bottom })
                if (last != null) assertTrue("$game $last", rule.onAllNodesWithTag(last, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
            }
    }

    @Test
    fun schulteSixBySixStaysOnScreen() {
        showGame("schulte", level = 2)
        rule.onNodeWithText("Schulte 6×6").assertExists()
        click("1")
        rule.onNodeWithText("2").assertExists()
    }

    @Test
    fun lociRecallsTheWordsThatWereShown() {
        val places = listOf("kitchen", "street", "square")
        showGame("loci", places = places)
        val words = mutableListOf<String>()
        repeat(3) {
            words += tagged("Word").single().removePrefix("Word ")
            ticks(1)
        }
        untilNode({ rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }, "answer field")
        rule.onNode(hasSetTextAction()).performTextInput(words.joinToString("\n"))
        click("Check")
        assertTrue(finished.get()!!.detail.startsWith("3/3"))
    }

    @Test
    fun recallKeepsTheNextCardWhenTheFirstIsRescheduled() {
        val today = java.time.LocalDate.now().toString()
        val cards = listOf(
            RecallCard("a", "Capital", "Lisbon", 0, today),
            RecallCard("b", "River", "Tagus", 0, today),
        )
        val saved = AtomicReference<List<RecallCard>?>(null)
        val live = mutableStateOf(cards)
        show {
            val current = live.value
            MindGame("recall", 0, emptyList(), current, 3, {}, { live.value = it; saved.set(it) }, { finished.set(it) })
        }
        rule.onNode(hasSetTextAction()).performTextInput("Porto")
        click("Check")
        rule.onNodeWithText("River").assertExists()
        rule.onNode(hasSetTextAction()).performTextInput("Tagus")
        click("Check")
        click("Finish")
        assertEquals("1/2", finished.get()!!.detail)
        assertTrue(saved.get()!!.first { it.id == "a" }.due > today)
    }

    @Test
    fun recallCanLeaveAnEmptyDeck() {
        showGame("recall")
        click("Not now")
        assertEquals("No cards today", finished.get()!!.detail)
        assertTrue(finished.get()!!.skipped)
    }

    @Test
    fun breathFinishes() {
        showGame("breathe", breath = 3)
        click("Start 3 min")
        ticks(1)
        assertTrue(dump() + " " + finished.get()?.detail, finished.get()?.detail?.contains("3 min") == true)
    }

    @Test
    fun handsSlowDownAndThenSettle() {
        showGame("hands", level = 50)
        click("Start")
        untilTag("No")
        click("No")
        rule.onNodeWithText("40 bpm", substring = true).assertExists()
        ticks(2)
        click("Yes")
        ticks(2)
        click("Yes")
        assertEquals(50, finished.get()!!.level)
    }

    @Test
    fun mentalArithmeticChecksTheTypedAnswerAndMovesLevel() {
        showGame("arithmetic")
        click("0")
        click("OK")
        val prompt = tagged("Sum").single().removePrefix("Sum ")
        val expected = prompt.split(" + ").let { it[0].trim().toInt() + it[1].trim().toInt() }
        expected.toString().forEach { click("$it") }
        click("OK")
        ticks(1)
        assertEquals(1.0, finished.get()!!.score, 0.01)
        assertEquals(1, finished.get()!!.level)
    }

    @Test
    fun trackingHighlightsThenAsksForThoseBalls() {
        showGame("mot", level = 2)
        val targets = tagged("Ball").filter { it.endsWith("lit") }.map { it.removePrefix("Ball ").substringBefore(" ") }
        assertEquals(2, targets.size)
        ticks(1)
        ticks(2)
        targets.forEach { clickDesc("Ball $it") }
        assertTrue(finished.get()!!.detail.contains("targets"))
    }

    @Test
    fun changeDetectionComparesTheMarkedSquare() {
        showGame("change-detection", level = 3)
        var previous = ""
        repeat(2) {
            untilNode({
                tagged("Square").none { it.contains("marked") } && trialHeading() != previous
            }, "study display")
            val before = tagged("Square")
            untilNode({ tagged("Square").any { it.contains("marked") } }, "probe")
            val after = tagged("Square")
            val marked = after.first { it.contains("marked") }
            val index = marked.removePrefix("Square ").substringBefore(" ")
            val earlier = before.first { it.startsWith("Square $index ") }.split(" ")[2]
            val later = marked.split(" ")[2]
            previous = trialHeading()
            click(if (earlier == later) "Same" else "Changed")
        }
        assertEquals(finished.get()?.detail ?: dump(), 4, finished.get()?.level)
    }

    @Test
    fun spanShowsTheLetterThenAsksForItBack() {
        showGame("span", level = 3)
        val letters = mutableListOf<Char>()
        repeat(3) {
            letters += tagged("Letter").single().removePrefix("Letter ").single()
            val equation = rule.onNode(hasText("×", substring = true)).fetchSemanticsNode()
                .config[SemanticsProperties.Text].first().text
            val parts = equation.split(" ")
            val truth = parts[0].toInt() * parts[2].toInt() == parts[4].toInt()
            click(if (truth) "True" else "False")
        }
        letters.forEach { click("$it") }
        assertEquals(4, finished.get()!!.level)
    }

    @Test
    fun reasoningUsesTheVisibleRelation() {
        showGame("reasoning", level = 1)
        repeat(2) { click(reasoningAnswer()) }
        assertEquals(finished.get()?.detail, 2, finished.get()?.level)
    }

    @Test
    fun multitaskingReachesAResult() {
        showGame("multi")
        for (step in 0 until 12) {
            if (finished.get() != null) break
            ticks(1)
            if (exists("Green signal") && rule.onAllNodesWithTag("Signal", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) click("Signal")
        }
        assertNotNull(finished.get())
        assertTrue(finished.get()!!.detail.startsWith("Cost"))
    }

    @Test
    fun facesMatchTheDrawingThatWasStudied() {
        showGame("faces")
        val names = mutableMapOf<String, String>()
        repeat(4) { index ->
            val seed = tagged("Drawing").single()
            val name = listOf("Rose", "Oliver", "Lily", "Ben").first { exists(it) }
            names[seed] = name
            click(if (index == 3) "Pause" else "Next")
        }
        ticks(1)
        repeat(4) {
            click(names.getValue(tagged("Drawing").single()))
        }
        assertTrue(finished.get()!!.detail.startsWith("4/4"))
    }

    @Test
    fun prospectiveMemoryCountsTheCircleOnce() {
        val intention = AtomicReference<String?>(null)
        show { MindGame("prospective", 0, emptyList(), emptyList(), 3, {}, {}, { finished.set(it) }, onIntention = { intention.set(it) }) }
        rule.onNode(hasSetTextAction()).performTextInput("if a circle appears then tap Did it")
        click("Start the round")
        assertEquals("if a circle appears then tap Did it", intention.get())
        repeat(2) {
            assertTrue(hasDesc("Neutral"))
            click("Next")
        }
        assertTrue(hasDesc("Cue"))
        click("Next")
        assertEquals("0/1 in the game", finished.get()!!.detail)
    }

    @Test
    fun openMonitoringNotesASound() {
        showGame("open-monitoring")
        click("Start 3 min")
        click("Sound")
        click("Finish")
        assertTrue(finished.get()!!.detail, finished.get()!!.detail.contains("1 note ·"))
        assertFalse(finished.get()!!.skipped)
    }

    @Test
    fun gratitudeAndWritingStayInTheLocalNote() {
        val notes = mutableListOf<String>()
        show { MindGame("gratitude", 0, emptyList(), emptyList(), 3, {}, {}, { finished.set(it) }, onNote = { kind, body, _, _ -> notes += "$kind:$body" }) }
        val fields = rule.onAllNodes(hasSetTextAction())
        fields[0].performTextInput("sun at the window")
        fields[1].performTextInput("the coffee")
        fields[2].performTextInput("a message")
        click("5")
        click("Save here")
        assertTrue(notes.single().startsWith("gratitude:"))
        assertTrue(notes.single().contains("sun at the window"))
        assertEquals(5, finished.get()!!.level)
    }

    @Test
    fun blankGratitudeIsNotSaved() {
        val notes = mutableListOf<String>()
        show { MindGame("gratitude", 0, emptyList(), emptyList(), 3, {}, {}, { finished.set(it) }, onNote = { kind, body, _, _ -> notes += "$kind:$body" }) }
        click("Save here")
        assertTrue(notes.isEmpty())
        assertEquals(null, finished.get())
    }

    @Test
    fun openMonitoringWithoutStartingIsSkipped() {
        showGame("open-monitoring")
        click("Finish")
        assertTrue(finished.get()!!.skipped)
    }

    @Test
    fun sessionMovesFromBreathToTheNextExerciseAndBackToTheList() {
        // 3 minutes on weekdays, 10 at the weekend; the fast pace ends either in one tick.
        val breath = breathMinutes(com.myselfmanager.app.export.LisbonTime.today())
        rule.setContent { HealthSyncTheme { MindScreen(onClose = {}) } }
        untilNode({ exists("Today's session") }, "Today's session")
        click("Start")
        click("Start $breath min")
        untilNode({ existsPart("Visual field · 2/") }, "next exercise")
        rule.onNodeWithText("Visual field · 2/", substring = true).assertExists()
        clickDesc("Close")
        untilNode({ exists("Today's session") }, "Mind list")
        rule.onNodeWithText("$breath min · 0 distractions noticed", substring = true).assertExists()
    }

    @Test
    @Config(qualifiers = "w800dp-h900dp")
    fun aSavedExerciseCanBeOpenedAgainEmpty() {
        rule.setContent { HealthSyncTheme { MindScreen(onClose = {}) } }
        frame()
        openWellbeing("Gratitude journal")
        rule.onAllNodes(hasText("Gratitude journal", substring = true))[0].performClick()
        frame()
        rule.onAllNodes(hasSetTextAction())[0].performTextInput("sun at the window")
        click("Save here")
        openWellbeing("Gratitude journal")
        rule.onNodeWithText("Mood 3", substring = true).assertExists()
        rule.onAllNodes(hasText("Gratitude journal", substring = true))[0].performClick()
        frame()
        assertTrue(rule.onAllNodesWithText("sun at the window").fetchSemanticsNodes().isEmpty())
    }

    private fun showGame(
        id: String,
        level: Int = 0,
        places: List<String> = emptyList(),
        cards: List<RecallCard> = emptyList(),
        breath: Int = 3,
    ) {
        show { MindGame(id, level, places, cards, breath, {}, {}, { finished.set(it) }) }
    }

    private fun show(content: @Composable () -> Unit) {
        rule.mainClock.autoAdvance = false
        rule.setContent { HealthSyncTheme { content() } }
        frame()
    }

    private fun frame() {
        rule.mainClock.advanceTimeByFrame()
        rule.waitForIdle()
    }

    private fun openWellbeing(title: String) {
        rule.onNodeWithText("Essentials").performTouchInput { swipeLeft() }
        frame()
        rule.onNode(hasText("Wellbeing") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        frame()
        if (rule.onAllNodes(hasText(title, substring = true)).fetchSemanticsNodes().isEmpty()) throw AssertionError(dump())
    }

    private fun trialHeading(): String = rule.onAllNodes(hasText("change?", substring = true)).fetchSemanticsNodes()
        .firstOrNull()?.config?.get(SemanticsProperties.Text)?.firstOrNull()?.text.orEmpty()

    private fun untilTag(text: String) = untilNode({
        rule.onAllNodesWithTag(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    }, text)

    private fun untilNode(ready: () -> Boolean, label: String) {
        repeat(8) {
            if (ready()) return
            ticks(1)
        }
        if (!ready()) throw AssertionError("still no $label. ${dump()}")
    }

    private fun ticks(count: Int) {
        repeat(count) {
            rule.runOnUiThread {
                MindPace.step()
                androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
            }
            rule.mainClock.advanceTimeByFrame()
            rule.waitForIdle()
        }
    }

    private val clickLog = mutableListOf<String>()

    private fun click(text: String) {
        val nodes = rule.onAllNodesWithTag(text, useUnmergedTree = true)
        val tagged = nodes.fetchSemanticsNodes()
        val index = tagged.indexOfFirst { it.config.contains(SemanticsActions.OnClick) }
        clickLog += "$text tags=${tagged.size} click=$index"
        try {
            if (index >= 0) nodes[index].performSemanticsAction(SemanticsActions.OnClick)
            else rule.onNodeWithText(text).performClick()
        } catch (e: AssertionError) {
            throw AssertionError("missing '$text' log=$clickLog in ${dump()}", e)
        }
        frame()
    }

    private fun dump(): String {
        val nodes = rule.onAllNodes(SemanticsMatcher("all") { true }, useUnmergedTree = true).fetchSemanticsNodes()
        return nodes.mapNotNull { node ->
            val text = node.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }
            val desc = node.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()
            val bounds = node.boundsInRoot
            listOfNotNull(text?.let { "T[$it]@$bounds" }, desc?.let { "D[$it]" }).joinToString("").ifBlank { null }
        }.joinToString(" | ")
    }

    private fun clickDesc(text: String) {
        val nodes = rule.onAllNodesWithContentDescription(text, useUnmergedTree = true)
        val all = nodes.fetchSemanticsNodes()
        val index = all.indexOfFirst { it.config.contains(SemanticsActions.OnClick) }
        if (index >= 0) nodes[index].performSemanticsAction(SemanticsActions.OnClick)
        else nodes[0].performClick()
        frame()
    }

    private fun exists(text: String) = rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun existsPart(text: String) = rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()

    private fun hasDesc(text: String) = rule.onAllNodesWithContentDescription(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    private fun tagged(prefix: String): List<String> {
        rule.waitForIdle()
        return rule.onAllNodes(
            SemanticsMatcher("desc $prefix") { node ->
                node.config.getOrNull(SemanticsProperties.ContentDescription)?.any { it.startsWith(prefix) } == true
            },
            useUnmergedTree = true,
        ).fetchSemanticsNodes().map { node ->
            node.config.getOrNull(SemanticsProperties.ContentDescription)!!.first { it.startsWith(prefix) }
        }
    }

    private fun answerHint(): String {
        rule.waitForIdle()
        val nodes = rule.onAllNodes(SemanticsMatcher.keyIsDefined(MindAnswerKey), useUnmergedTree = true).fetchSemanticsNodes()
        if (nodes.isEmpty()) throw AssertionError("no answer. ${dump()}")
        return nodes.single().config[MindAnswerKey]
    }

    private fun answerField(correct: Boolean) {
        val centers = tagged("Centre")
        if (centers.isEmpty()) throw AssertionError(dump())
        val center = centers.single()
        val star = tagged("Star").single().removePrefix("Star ")
        ticks(1)
        val vehicle = if (center.endsWith("Car")) "Car" else "Lorry"
        click(if (correct) vehicle else if (vehicle == "Car") "Lorry" else "Car")
        click(star)
    }

    private fun playCorsi(correct: Boolean) {
        untilNode({ exists("Repeat the sequence") && !exists("Watch the sequence") }, "repeat")
        val seq = answerHint().split(",")
        if (correct) seq.forEach { clickDesc("Square ${it.trim()}") } else repeat(seq.size) { clickDesc("Square 1") }
    }

    private fun reasoningAnswer(): String {
        frame()
        val text = rule.onAllNodes(hasText("Who is the biggest?", substring = true) or hasText("circles", substring = true))
            .fetchSemanticsNodes().first().config[SemanticsProperties.Text].joinToString("\n") { it.text }
        if (text.contains(">")) {
            val lines = text.lines().filter { it.contains(">") }
            val greater = lines.map { it.substringBefore(">").trim() }
            val lesser = lines.map { it.substringAfter(">").trim() }
            return greater.first { it !in lesser }
        }
        val groups = text.substringBefore("?").trim().split("   ")
        return (groups[1].count { it == '●' } + 1).toString()
    }
}
