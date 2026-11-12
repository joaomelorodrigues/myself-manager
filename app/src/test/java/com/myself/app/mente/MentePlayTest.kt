package com.myself.app.mente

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
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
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
import com.myself.app.ui.theme.HealthSyncTheme
import java.util.concurrent.atomic.AtomicReference

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], application = android.app.Application::class, qualifiers = "w360dp-h640dp")
class MentePlayTest {
    @get:Rule
    val rule = createAndroidComposeRule<ComponentActivity>()

    private val finished = AtomicReference<PlayResult?>(null)

    @Before
    fun pace() {
        MentePace.fast = true
        MentePace.reset()
        finished.set(null)
        rule.mainClock.autoAdvance = false
    }

    @After
    fun restore() {
        MentePace.fast = false
        rule.mainClock.autoAdvance = true
    }

    @Test
    fun campoAcceptsCenterAndStarAndRejectsAWrongCenter() {
        showGame("campo")
        click("Começar")
        answerCampo(correct = true)
        answerCampo(correct = false)
        val result = finished.get()
        assertNotNull(result)
        assertTrue(result!!.detail.startsWith("1/2"))
    }

    @Test
    fun nBackScoresTheCellAndTheLetter() {
        showGame("nback", level = 1)
        val seen = mutableListOf<Pair<Int, Char>>()
        repeat(4) {
            val desc = tagged("Casa").single()
            val parts = desc.removePrefix("Casa ").split(" ")
            val item = parts[0].toInt() to parts[1].single()
            val same = seen.size >= 1 && seen[seen.lastIndex] == item
            seen += item
            click(if (same) "Igual" else "Diferente")
        }
        assertTrue(finished.get()!!.detail.contains("100 %"))
    }

    @Test
    fun nBackWrongAnswerIsNotCountedRight() {
        showGame("nback", level = 1)
        repeat(4) { click("Igual") }
        assertFalse(finished.get()!!.detail.contains("100 %"))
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
        click(tagged("Tinta").single().removePrefix("Tinta "))
        click(tagged("Tinta").single().removePrefix("Tinta "))
        assertTrue(finished.get()?.detail ?: dump(), finished.get()?.detail?.startsWith("2/2") == true)
    }

    @Test
    fun stroopTimeoutCountsAsWrong() {
        showGame("stroop")
        val ink = tagged("Tinta").single().removePrefix("Tinta ")
        click(listOf("Vermelho", "Verde", "Azul", "Amarelo").first { it != ink })
        ticks(1)
        assertTrue(finished.get()?.detail ?: dump(), finished.get()?.detail?.startsWith("0/2") == true)
    }

    @Test
    fun goNoGoTapsGreenAndCountsARedTap() {
        showGame("gono")
        var reds = 0
        repeat(4) {
            val stop = rule.onAllNodesWithTag("Para", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
            if (stop) {
                click("Para")
                reds++
            } else click("Toca")
            ticks(1)
        }
        val detail = finished.get()!!.detail
        assertTrue(detail, detail.contains("Erros no vermelho") && detail.contains("certos"))
    }

    @Test
    fun goNoGoWithoutTappingCountsEveryMissedGreen() {
        showGame("gono")
        repeat(4) { ticks(1) }
        val result = finished.get() ?: throw AssertionError(dump())
        val greens = Regex("certos 0/(\\d+)").find(result.detail)!!.groupValues[1].toInt()
        assertEquals(result.detail, greens.toDouble(), result.score, 0.01)
    }

    @Test
    fun aPausedGameDoesNotRunOnBehindTheDialog() {
        showGame("gono")
        MentePace.paused.value = true
        repeat(6) { ticks(1) }
        assertEquals(null, finished.get())
        MentePace.paused.value = false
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
            MindGame("recordar", 0, emptyList(), live.value, 3, {}, { live.value = it; saved.set(it) }, { finished.set(it) })
        }
        val fields = rule.onAllNodes(hasSetTextAction())
        fields[0].performTextInput("Capital")
        fields[1].performTextInput("Lisboa")
        click("Guardar cartão")
        rule.onNodeWithText("Pergunto-te amanhã", substring = true).assertExists()
        assertTrue(rule.onAllNodesWithText("Verificar").fetchSemanticsNodes().isEmpty())
        val today = com.myself.app.export.LisbonTime.today().toString()
        assertTrue(saved.get()!!.single().due > today)
        click("Terminar")
        assertTrue(finished.get()!!.skipped)
    }

    @Test
    fun lociIgnoresBlankLines() {
        showGame("loci", places = listOf("cozinha", "rua", "praça"))
        val words = mutableListOf<String>()
        repeat(3) {
            words += tagged("Palavra").single().removePrefix("Palavra ")
            ticks(1)
        }
        untilNode({ rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }, "campo de resposta")
        rule.onNode(hasSetTextAction()).performTextInput("\n" + words.joinToString("\n\n"))
        click("Corrigir")
        assertTrue(finished.get()!!.detail, finished.get()!!.detail.startsWith("3/3"))
    }

    @Test
    fun trocaFollowsTheRuleOnScreen() {
        showGame("troca")
        repeat(3) {
            val parity = exists("Par ou ímpar?")
            val number = tagged("Número").single().removePrefix("Número ").toInt()
            val left = if (parity) number % 2 == 0 else number < 5
            click(if (parity) if (left) "Par" else "Ímpar" else if (left) "≤ 4" else "≥ 6")
        }
        assertTrue(finished.get()?.detail ?: dump(), finished.get()?.detail?.startsWith("3/3") == true)
    }

    @Test
    fun rotationTellsMirrorFromTurn() {
        showGame("rotacao")
        repeat(2) { click(answerHint()) }
        assertTrue(finished.get()?.detail ?: dump(), finished.get()?.detail?.startsWith("2/2") == true)
    }

    @Test
    fun schulteFollowsTheNumbersAndCountsAnEarlyTap() {
        showGame("schulte")
        click("2")
        (1..9).forEach { click("$it") }
        assertTrue(finished.get()!!.detail.contains("1 erro"))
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
        val places = listOf("cozinha", "rua", "praça")
        showGame("loci", places = places)
        val words = mutableListOf<String>()
        repeat(3) {
            words += tagged("Palavra").single().removePrefix("Palavra ")
            ticks(1)
        }
        untilNode({ rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }, "campo de resposta")
        rule.onNode(hasSetTextAction()).performTextInput(words.joinToString("\n"))
        click("Corrigir")
        assertTrue(finished.get()!!.detail.startsWith("3/3"))
    }

    @Test
    fun recallKeepsTheNextCardWhenTheFirstIsRescheduled() {
        val today = java.time.LocalDate.now().toString()
        val cards = listOf(
            RecallCard("a", "Capital", "Lisboa", 0, today),
            RecallCard("b", "Rio", "Tejo", 0, today),
        )
        val saved = AtomicReference<List<RecallCard>?>(null)
        val live = mutableStateOf(cards)
        show {
            val current = live.value
            MindGame("recordar", 0, emptyList(), current, 3, {}, { live.value = it; saved.set(it) }, { finished.set(it) })
        }
        rule.onNode(hasSetTextAction()).performTextInput("Porto")
        click("Verificar")
        rule.onNodeWithText("Rio").assertExists()
        rule.onNode(hasSetTextAction()).performTextInput("Tejo")
        click("Verificar")
        click("Terminar")
        assertEquals("1/2", finished.get()!!.detail)
        assertTrue(saved.get()!!.first { it.id == "a" }.due > today)
    }

    @Test
    fun recallCanLeaveAnEmptyDeck() {
        showGame("recordar")
        click("Agora não")
        assertEquals("Sem cartões hoje", finished.get()!!.detail)
        assertTrue(finished.get()!!.skipped)
    }

    @Test
    fun breathFinishes() {
        showGame("respirar", breath = 3)
        click("Começar 3 min")
        ticks(1)
        assertTrue(dump() + " " + finished.get()?.detail, finished.get()?.detail?.contains("3 min") == true)
    }

    @Test
    fun handsSlowDownAndThenSettle() {
        showGame("maos", level = 50)
        click("Começar")
        untilTag("Não")
        click("Não")
        rule.onNodeWithText("40 bpm", substring = true).assertExists()
        ticks(2)
        click("Sim")
        ticks(2)
        click("Sim")
        assertEquals(50, finished.get()!!.level)
    }

    @Test
    fun mentalArithmeticChecksTheTypedAnswerAndMovesLevel() {
        showGame("contas")
        click("0")
        click("Ok")
        val prompt = tagged("Conta").single().removePrefix("Conta ")
        val expected = prompt.split(" + ").let { it[0].trim().toInt() + it[1].trim().toInt() }
        expected.toString().forEach { click("$it") }
        click("Ok")
        ticks(1)
        assertEquals(1.0, finished.get()!!.score, 0.01)
        assertEquals(1, finished.get()!!.level)
    }

    @Test
    fun trackingHighlightsThenAsksForThoseBalls() {
        showGame("mot", level = 2)
        val targets = tagged("Bola").filter { it.endsWith("acesa") }.map { it.removePrefix("Bola ").substringBefore(" ") }
        assertEquals(2, targets.size)
        ticks(1)
        ticks(2)
        targets.forEach { clickDesc("Bola $it") }
        assertTrue(finished.get()!!.detail.contains("alvos"))
    }

    @Test
    fun changeDetectionComparesTheMarkedSquare() {
        showGame("mudanca", level = 3)
        var previous = ""
        repeat(2) {
            untilNode({
                tagged("Quadrado").none { it.contains("marcado") } && trialHeading() != previous
            }, "mostragem")
            val before = tagged("Quadrado")
            untilNode({ tagged("Quadrado").any { it.contains("marcado") } }, "sondagem")
            val after = tagged("Quadrado")
            val marked = after.first { it.contains("marcado") }
            val index = marked.removePrefix("Quadrado ").substringBefore(" ")
            val earlier = before.first { it.startsWith("Quadrado $index ") }.split(" ")[2]
            val later = marked.split(" ")[2]
            previous = trialHeading()
            click(if (earlier == later) "Igual" else "Mudou")
        }
        assertEquals(finished.get()?.detail ?: dump(), 4, finished.get()?.level)
    }

    @Test
    fun spanShowsTheLetterThenAsksForItBack() {
        showGame("span", level = 3)
        val letters = mutableListOf<Char>()
        repeat(3) {
            letters += tagged("Letra").single().removePrefix("Letra ").single()
            val equation = rule.onNode(hasText("×", substring = true)).fetchSemanticsNode()
                .config[SemanticsProperties.Text].first().text
            val parts = equation.split(" ")
            val truth = parts[0].toInt() * parts[2].toInt() == parts[4].toInt()
            click(if (truth) "Certa" else "Errada")
        }
        letters.forEach { click("$it") }
        assertEquals(4, finished.get()!!.level)
    }

    @Test
    fun reasoningUsesTheVisibleRelation() {
        showGame("raciocinio", level = 1)
        repeat(2) { click(reasoningAnswer()) }
        assertEquals(finished.get()?.detail, 2, finished.get()?.level)
    }

    @Test
    fun multitaskingReachesAResult() {
        showGame("multi")
        for (step in 0 until 12) {
            if (finished.get() != null) break
            ticks(1)
            if (exists("Sinal verde") && rule.onAllNodesWithTag("Sinal", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) click("Sinal")
        }
        assertNotNull(finished.get())
        assertTrue(finished.get()!!.detail.startsWith("Custo"))
    }

    @Test
    fun facesMatchTheDrawingThatWasStudied() {
        showGame("rostos")
        val names = mutableMapOf<String, String>()
        repeat(4) { index ->
            val seed = tagged("Desenho").single()
            val name = listOf("Rosa", "Duarte", "Lia", "Nuno").first { exists(it) }
            names[seed] = name
            click(if (index == 3) "Pausa" else "Seguinte")
        }
        ticks(1)
        repeat(4) {
            click(names.getValue(tagged("Desenho").single()))
        }
        assertTrue(finished.get()!!.detail.startsWith("4/4"))
    }

    @Test
    fun prospectiveMemoryCountsTheCircleOnce() {
        val intention = AtomicReference<String?>(null)
        show { MindGame("prospetiva", 0, emptyList(), emptyList(), 3, {}, {}, { finished.set(it) }, onIntention = { intention.set(it) }) }
        rule.onNode(hasSetTextAction()).performTextInput("se aparecer um círculo então tocar em Cumpri")
        click("Começar a ronda")
        assertEquals("se aparecer um círculo então tocar em Cumpri", intention.get())
        repeat(2) {
            assertTrue(hasDesc("Neutro"))
            click("Seguinte")
        }
        assertTrue(hasDesc("Pista"))
        click("Seguinte")
        assertEquals("0/1 no jogo", finished.get()!!.detail)
    }

    @Test
    fun openMonitoringNotesASound() {
        showGame("abrir")
        click("Começar 3 min")
        click("Som")
        click("Terminar")
        assertTrue(finished.get()!!.detail, finished.get()!!.detail.contains("1 nota ·"))
        assertFalse(finished.get()!!.skipped)
    }

    @Test
    fun gratitudeAndWritingStayInTheLocalNote() {
        val notes = mutableListOf<String>()
        show { MindGame("gratidao", 0, emptyList(), emptyList(), 3, {}, {}, { finished.set(it) }, onNote = { kind, body, _, _ -> notes += "$kind:$body" }) }
        val fields = rule.onAllNodes(hasSetTextAction())
        fields[0].performTextInput("o sol na janela")
        fields[1].performTextInput("o café")
        fields[2].performTextInput("uma mensagem")
        click("5")
        click("Guardar aqui")
        assertTrue(notes.single().startsWith("gratidao:"))
        assertTrue(notes.single().contains("o sol na janela"))
        assertEquals(5, finished.get()!!.level)
    }

    @Test
    fun blankGratitudeIsNotSaved() {
        val notes = mutableListOf<String>()
        show { MindGame("gratidao", 0, emptyList(), emptyList(), 3, {}, {}, { finished.set(it) }, onNote = { kind, body, _, _ -> notes += "$kind:$body" }) }
        click("Guardar aqui")
        assertTrue(notes.isEmpty())
        assertEquals(null, finished.get())
    }

    @Test
    fun openMonitoringWithoutStartingIsSkipped() {
        showGame("abrir")
        click("Terminar")
        assertTrue(finished.get()!!.skipped)
    }

    @Test
    fun sessionMovesFromBreathToRecallAndBackToTheList() {
        val today = java.time.LocalDate.now(java.time.ZoneId.of("Europe/Lisbon")).dayOfWeek
        // AndroidViewModelFactory is a JVM-wide singleton, so under Robolectric the model can hold an earlier test's Application.
        val model = androidx.lifecycle.ViewModelProvider(rule.activity)[MenteViewModel::class.java]
        com.myself.app.treino.TennisPrefs.save(model.getApplication(), setOf(today))
        rule.setContent { HealthSyncTheme { MenteScreen(onClose = {}) } }
        untilNode({ exists("Mente leve") }, "Mente leve")
        click("Começar")
        click("Começar 3 min")
        untilNode({ exists("Novo cartão") }, "cartão seguinte")
        rule.onNodeWithText("Novo cartão").assertExists()
        for (step in 0 until 6) {
            if (!exists("Agora não")) break
            click("Agora não")
            frame()
        }
        untilNode({ exists("Sessão do dia") || exists("Mente leve") }, "lista da Mente")
        rule.onNodeWithText("3 min · 0 distrações notadas", substring = true).assertExists()
    }

    @Test
    @Config(qualifiers = "w800dp-h900dp")
    fun aSavedExerciseCanBeOpenedAgainEmpty() {
        rule.setContent { HealthSyncTheme { MenteScreen(onClose = {}) } }
        frame()
        openWellbeing("Diário de gratidão")
        rule.onAllNodes(hasText("Diário de gratidão", substring = true))[0].performClick()
        frame()
        rule.onAllNodes(hasSetTextAction())[0].performTextInput("o sol na janela")
        click("Guardar aqui")
        openWellbeing("Diário de gratidão")
        rule.onNodeWithText("Humor 3", substring = true).assertExists()
        rule.onAllNodes(hasText("Diário de gratidão", substring = true))[0].performClick()
        frame()
        assertTrue(rule.onAllNodesWithText("o sol na janela").fetchSemanticsNodes().isEmpty())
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
        rule.onNodeWithText("Essenciais").performTouchInput { swipeLeft() }
        frame()
        rule.onNode(hasText("Bem-estar") and hasClickAction()).performSemanticsAction(SemanticsActions.OnClick)
        frame()
        if (rule.onAllNodes(hasText(title, substring = true)).fetchSemanticsNodes().isEmpty()) throw AssertionError(dump())
    }

    private fun trialHeading(): String = rule.onAllNodes(hasText("mudou?", substring = true)).fetchSemanticsNodes()
        .firstOrNull()?.config?.get(SemanticsProperties.Text)?.firstOrNull()?.text.orEmpty()

    private fun untilTag(text: String) = untilNode({
        rule.onAllNodesWithTag(text, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    }, text)

    private fun untilNode(ready: () -> Boolean, label: String) {
        repeat(8) {
            if (ready()) return
            ticks(1)
        }
        if (!ready()) throw AssertionError("ainda sem $label. ${dump()}")
    }

    private fun ticks(count: Int) {
        repeat(count) {
            rule.runOnUiThread {
                MentePace.step()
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
        val nodes = rule.onAllNodes(SemanticsMatcher.keyIsDefined(MenteAnswerKey), useUnmergedTree = true).fetchSemanticsNodes()
        if (nodes.isEmpty()) throw AssertionError("sem resposta. ${dump()}")
        return nodes.single().config[MenteAnswerKey]
    }

    private fun answerCampo(correct: Boolean) {
        val centers = tagged("Centro")
        if (centers.isEmpty()) throw AssertionError(dump())
        val center = centers.single()
        val star = tagged("Estrela").single().removePrefix("Estrela ")
        ticks(1)
        val vehicle = if (center.endsWith("Carro")) "Carro" else "Camião"
        click(if (correct) vehicle else if (vehicle == "Carro") "Camião" else "Carro")
        click(star)
    }

    private fun playCorsi(correct: Boolean) {
        untilNode({ exists("Repete a sequência") && !exists("Vê a sequência") }, "repetir")
        val seq = answerHint().split(",")
        if (correct) seq.forEach { clickDesc("Casa ${it.trim()}") } else repeat(seq.size) { clickDesc("Casa 1") }
    }

    private fun reasoningAnswer(): String {
        frame()
        val text = rule.onAllNodes(hasText("Quem é o maior?", substring = true) or hasText("círculos", substring = true))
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
