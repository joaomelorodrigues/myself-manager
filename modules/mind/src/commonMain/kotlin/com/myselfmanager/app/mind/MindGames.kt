package com.myselfmanager.app.mind

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import com.myselfmanager.app.ui.theme.Muted
import androidx.compose.animation.togetherWith
import androidx.compose.ui.semantics.SemanticsPropertyKey
import androidx.compose.ui.semantics.SemanticsPropertyReceiver
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.first
import com.myselfmanager.app.platform.LocalPlatformContext
import com.myselfmanager.app.platform.plusDays
import com.myselfmanager.app.platform.randomUuid
import com.myselfmanager.app.platform.uptimeMillis
import com.myselfmanager.app.platform.vibrate
import com.myselfmanager.app.ui.theme.SurfaceHigh
import com.myselfmanager.app.ui.theme.TextPrimary
import com.myselfmanager.app.ui.theme.TextSecondary
import kotlin.random.Random

/** [skipped] moves the session on without saving a score, e.g. "Not now" on an empty deck. */
data class PlayResult(val score: Double, val detail: String, val level: Int, val skipped: Boolean = false)

/** Test-only hook for the expected answer. Kept out of the content description so TalkBack never reads it. */
val MindAnswerKey = SemanticsPropertyKey<String>("MindAnswer")
var SemanticsPropertyReceiver.mindAnswer by MindAnswerKey

private val ink = listOf(
    "Red" to Color(0xFFF43F5E),
    "Green" to Color(0xFF22C55E),
    "Blue" to Color(0xFF4F7CFF),
    "Yellow" to Color(0xFFFBBF24),
)

/** Exercises that count as started only when the person starts them (a button, a first tap, a first word). */
private val MANUAL_START = setOf("visual-field", "breathe", "schulte", "hands", "loci", "recall", "prospective", "open-monitoring", "gratitude", "expressive-writing")

@Composable
fun MindGame(
    id: String,
    startLevel: Int,
    places: List<String>,
    cards: List<com.myselfmanager.app.mind.RecallCard>,
    breathMinutes: Int,
    onPlaces: (List<String>) -> Unit,
    onCards: (List<RecallCard>) -> Unit,
    onFinished: (PlayResult) -> Unit,
    onNote: (String, String, Int, Int) -> Unit = { _, _, _, _ -> },
    onEngage: () -> Unit = {},
    onIntention: (String) -> Unit = {},
) {
    LaunchedEffect(id) { if (id !in MANUAL_START) onEngage() }
    when (id) {
        "visual-field" -> FieldGame(startLevel, onFinished, onEngage)
        "nback" -> NBackGame(startLevel.coerceAtLeast(1), onFinished)
        "corsi" -> CorsiGame(startLevel.coerceAtLeast(3), onFinished)
        "stroop" -> StroopGame(startLevel, onFinished)
        "gono" -> GoNoGoGame(startLevel, onFinished)
        "task-switch" -> SwitchGame(onFinished)
        "rotation" -> RotationGame(onFinished)
        "loci" -> LociGame(places, onPlaces, onFinished, onEngage)
        "recall" -> RecallGame(cards, onCards, onFinished, onEngage)
        "breathe" -> BreatheGame(breathMinutes, onFinished, onEngage)
        "schulte" -> SchulteGame(startLevel.coerceIn(0, 2), onFinished, onEngage)
        "hands" -> HandsGame(startLevel.coerceIn(40, 90), onFinished, onEngage)
        "arithmetic" -> SumsGame(startLevel.coerceIn(0, 2), onFinished)
        "mot" -> MotGame(startLevel.coerceAtLeast(2), onFinished)
        "change-detection" -> ChangeGame(startLevel.coerceIn(3, 8), onFinished)
        "span" -> SpanGame(startLevel.coerceIn(3, 6), onFinished)
        "reasoning" -> ReasoningGame(startLevel, onFinished)
        "multi" -> MultiGame(onFinished)
        "faces" -> FacesGame(onFinished)
        "prospective" -> ProspectiveGame(onFinished, onEngage, onIntention)
        "open-monitoring" -> OpenAwarenessGame(onFinished, onEngage)
        "gratitude" -> GratitudeGame(onFinished, onNote, onEngage)
        "expressive-writing" -> WritingGame(onFinished, onNote, onEngage)
        else -> Text("Exercise missing.", color = TextPrimary)
    }
}

@Composable
private fun FieldGame(startMs: Int, onFinished: (PlayResult) -> Unit, onEngage: () -> Unit) {
    val trials = MindPace.count(12, 2)
    var index by remember { mutableIntStateOf(0) }
    var ms by remember { mutableIntStateOf(if (startMs <= 0) 500 else startMs.coerceIn(17, 500)) }
    var streak by remember { mutableIntStateOf(0) }
    var hits by remember { mutableIntStateOf(0) }
    // Fastest flash actually answered right. Null until one is: a speed is never claimed before it was shown.
    var best by remember { mutableStateOf<Int?>(null) }
    var phase by remember { mutableStateOf("ready") }
    var vehicle by remember { mutableIntStateOf(0) }
    var slot by remember { mutableIntStateOf(0) }
    var centerOk by remember { mutableStateOf(false) }
    fun deal() {
        vehicle = Random.nextInt(2)
        slot = Random.nextInt(8)
        centerOk = false
        phase = "flash"
    }
    fun finish(ok: Boolean) {
        if (phase != "where") return
        phase = "scored"
        val tested = ms
        if (ok) best = minOf(best ?: tested, tested)
        val faster = ok && streak + 1 >= 2
        ms = if (faster) (ms * 0.85f).toInt().coerceAtLeast(17) else if (!ok) (ms * 1.2f).toInt().coerceAtMost(500) else ms
        streak = if (ok && !faster) streak + 1 else 0
        if (ok) hits++
        val next = index + 1
        if (next >= trials) {
            // No right answer: the threshold is the slower speed the staircase ended on.
            val threshold = best ?: ms
            onFinished(PlayResult(threshold.toDouble(), "$hits/$trials · threshold $threshold ms", ms))
        } else {
            index = next
            deal()
        }
    }
    LaunchedEffect(phase, index) {
        if (phase == "flash") {
            MindPace.hold(ms.toLong())
            phase = "center"
        }
    }
    Column(gamePage().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Visual field", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        Text("Centre and star. ${index + 1}/$trials · $ms ms", color = TextSecondary)
        when (phase) {
            "ready" -> BigButton("Start") { onEngage(); deal() }
            "flash" -> Box(Modifier.fillMaxWidth().height(280.dp)) {
                Text(
                    if (vehicle == 0) "Car" else "Lorry",
                    color = TextPrimary,
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.align(Alignment.Center).semantics { contentDescription = if (vehicle == 0) "Centre Car" else "Centre Lorry" },
                )
                Text("★", color = Color(0xFFFBBF24), modifier = Modifier.align(ringSlot(slot)).semantics { contentDescription = "Star ${slot + 1}" })
            }
            "center" -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("Car", "Lorry").forEachIndexed { kind, label ->
                    Box(Modifier.weight(1f)) {
                        BigButton(label) {
                            centerOk = vehicle == kind
                            phase = "where"
                        }
                    }
                }
            }
            else -> {
                Text(if (centerOk) "Where was the star?" else "Wrong centre. Where was the star?", color = TextSecondary)
                SlotPad { chosen -> finish(centerOk && chosen == slot) }
            }
        }
    }
}

@Composable
private fun SlotPad(onPick: (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (row in 0 until 3) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (col in 0 until 3) {
                    val i = row * 3 + col
                    if (i == 4) Box(Modifier.weight(1f).height(64.dp))
                    else {
                        val slot = if (i < 4) i else i - 1
                        BigButton("${slot + 1}", Modifier.weight(1f).height(64.dp)) { onPick(slot) }
                    }
                }
            }
        }
    }
}

private fun ringSlot(slot: Int): Alignment = when (slot) {
    0 -> Alignment.TopStart
    1 -> Alignment.TopCenter
    2 -> Alignment.TopEnd
    3 -> Alignment.CenterStart
    4 -> Alignment.CenterEnd
    5 -> Alignment.BottomStart
    6 -> Alignment.BottomCenter
    else -> Alignment.BottomEnd
}

@Composable
private fun NBackGame(startN: Int, onFinished: (PlayResult) -> Unit) {
    val n = startN.coerceIn(1, 4)
    val total = MindPace.count(16, 4)
    val deck = remember { nBackSequence(total, n, Random.Default) }
    val cells = deck.first
    val letters = deck.second
    var index by remember { mutableIntStateOf(0) }
    var hits by remember { mutableIntStateOf(0) }
    var answered by remember { mutableIntStateOf(0) }
    var locked by remember { mutableStateOf(false) }
    LaunchedEffect(index) { locked = false }
    fun answer(same: Boolean) {
        if (locked) return
        locked = true
        val expected = nBackMatch(index, n, cells, letters)
        if (same == expected) hits++
        answered++
        if (index + 1 >= total) {
            val pct = hits * 100 / answered.coerceAtLeast(1)
            val next = when {
                pct >= 85 -> n + 1
                pct < 70 -> n - 1
                else -> n
            }.coerceIn(1, 4)
            onFinished(PlayResult(nBackScore(n, pct).toDouble(), "N $n · $pct% · $hits/$answered right", next))
        } else index++
    }
    Column(gamePage().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("N-back · N = $n", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        Text("Same letter and square as ${plural(n, "step", "steps")} ago. ${index + 1}/$total", color = TextSecondary)
        Grid(3) { cell ->
            val on = cells[index] == cell
            val pulse = remember { androidx.compose.animation.core.Animatable(1f) }
            LaunchedEffect(index) {
                if (on) {
                    pulse.snapTo(0.35f)
                    pulse.animateTo(1f, androidx.compose.animation.core.tween(180))
                }
            }
            Box(
                Modifier.aspectRatio(1f).clip(RoundedCornerShape(12.dp))
                    .background(if (on) MindAccent.copy(alpha = pulse.value) else SurfaceHigh)
                    .then(if (on) Modifier.semantics { contentDescription = "Square ${cell + 1} ${letters[index]}" } else Modifier),
                contentAlignment = Alignment.Center,
            ) { if (on) Text(letters[index].toString(), color = com.myselfmanager.app.ui.theme.Ink, style = MaterialTheme.typography.headlineMedium) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigButton("Different", Modifier.weight(1f)) { answer(false) }
            BigButton("Same", Modifier.weight(1f)) { answer(true) }
        }
    }
}

@Composable
private fun CorsiGame(startSpan: Int, onFinished: (PlayResult) -> Unit) {
    var span by remember { mutableIntStateOf(startSpan.coerceIn(2, 7)) }
    var streak by remember { mutableIntStateOf(0) }
    var best by remember { mutableIntStateOf(0) }
    var round by remember { mutableIntStateOf(0) }
    var sequence by remember { mutableStateOf(corsiSequence(span, Random.Default)) }
    var play by remember { mutableIntStateOf(-1) }
    var input by remember { mutableStateOf(listOf<Int>()) }
    var showing by remember { mutableStateOf(true) }
    var open by remember { mutableStateOf(false) }
    var misses by remember { mutableIntStateOf(0) }
    val rounds = MindPace.count(6, 1)
    LaunchedEffect(round) {
        showing = true
        input = emptyList()
        play = -1
        open = false
        for (step in sequence.indices) {
            play = step
            MindPace.hold(500)
        }
        MindPace.hold(200)
        showing = false
        play = -1
        open = true
    }
    fun restart(nextSpan: Int) {
        span = nextSpan
        sequence = corsiSequence(nextSpan, Random.Default)
        round++
    }
    fun tap(cell: Int) {
        if (!open || showing || input.size >= sequence.size) return
        val next = input + cell
        input = next
        if (next.size < sequence.size) return
        open = false
        val ok = next == sequence
        if (ok) best = maxOf(best, span) else misses++
        val pair = stair(span, streak, ok, 2, 7)
        streak = pair.second
        if (round + 1 >= rounds) onFinished(PlayResult(best.toDouble(), "Span $best", pair.first))
        else restart(pair.first)
    }
    Column(gamePage().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            if (showing) "Watch the sequence" else "Repeat the sequence",
            color = TextPrimary,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics { mindAnswer = sequence.joinToString(",") { (it + 1).toString() } },
        )
        Text("Span $span · best $best · ${input.size}/${sequence.size}", color = TextSecondary)
        Grid(3, Modifier.wiggle(misses)) { cell ->
            val lit = showing && play in sequence.indices && sequence[play] == cell
            val tapped = !showing && input.lastOrNull() == cell
            Box(
                Modifier
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(
                        when {
                            lit -> MindAccent
                            tapped -> MindAccent.copy(alpha = 0.45f)
                            else -> SurfaceHigh
                        },
                    )
                    .clickable(enabled = !showing) { tap(cell) }
                    .semantics { contentDescription = "Square ${cell + 1}" },
                contentAlignment = Alignment.Center,
            ) {
                Text("${cell + 1}", color = if (lit) com.myselfmanager.app.ui.theme.Ink else TextPrimary, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun StroopGame(startLimit: Int, onFinished: (PlayResult) -> Unit) {
    val total = MindPace.count(20, 2)
    var index by remember { mutableIntStateOf(0) }
    var limit by remember { mutableIntStateOf(if (startLimit in 800..2000) startLimit else 2000) }
    var streak by remember { mutableIntStateOf(0) }
    var correct by remember { mutableIntStateOf(0) }
    var congruentRt by remember { mutableStateOf(listOf<Long>()) }
    var incongruentRt by remember { mutableStateOf(listOf<Long>()) }
    var word by remember { mutableIntStateOf(0) }
    var color by remember { mutableIntStateOf(1) }
    var started by remember { mutableLongStateOf(uptimeMillis()) }
    var open by remember { mutableStateOf(true) }
    var misses by remember { mutableIntStateOf(0) }
    fun deal() {
        word = Random.nextInt(4)
        color = if (Random.nextBoolean()) word else (word + Random.nextInt(1, 4)) % 4
        started = uptimeMillis()
        open = true
    }
    fun advance(ok: Boolean, rt: Long) {
        if (!open) return
        open = false
        if (ok) {
            correct++
            if (word == color) congruentRt = congruentRt + rt else incongruentRt = incongruentRt + rt
            val pair = stair(limit, streak, true, 800, 2000)
            streak = pair.second
            if (pair.second == 0) limit = (limit * 0.9f).toInt().coerceAtLeast(800)
        } else {
            streak = 0
            misses++
            limit = (limit * 1.1f).toInt().coerceAtMost(2000)
        }
        if (index + 1 >= total) {
            val effect = reactionCost(incongruentRt, congruentRt)
            val label = effect?.let { "effect ${it.toInt()} ms" } ?: "effect: no data"
            // Without both kinds of right answers there is no effect to chart; 0 ms would read as the best ever.
            onFinished(PlayResult(effect ?: 0.0, "$correct/$total · $label", limit, skipped = effect == null))
        } else index++
    }
    LaunchedEffect(index) { deal() }
    LaunchedEffect(index, limit) {
        val token = index
        MindPace.hold(limit.toLong())
        if (token == index) advance(false, limit.toLong())
    }
    Column(gamePage().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Stroop", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        Text("Tap the ink colour, not the word. ${index + 1}/$total", color = TextSecondary)
        DrainBar(index, limit.toLong(), running = open, accent = MindAccent)
        Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
            Text(
                ink[word].first.uppercase(),
                color = ink[color].second,
                style = MaterialTheme.typography.displaySmall,
                modifier = Modifier.wiggle(misses).semantics { contentDescription = "Ink ${ink[color].first}" },
            )
        }
        ink.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (name, tint) ->
                    BigButton(name, Modifier.weight(1f), tint) {
                        advance(stroopIsInk(name, ink[color].first), uptimeMillis() - started)
                    }
                }
            }
        }
    }
}

@Composable
private fun GoNoGoGame(startGap: Int, onFinished: (PlayResult) -> Unit) {
    val total = MindPace.count(24, 4)
    var index by remember { mutableIntStateOf(0) }
    var go by remember { mutableStateOf(true) }
    var gap by remember { mutableIntStateOf(if (startGap in 450..1000) startGap else 900) }
    var commissions by remember { mutableIntStateOf(0) }
    var hits by remember { mutableIntStateOf(0) }
    var gos by remember { mutableIntStateOf(0) }
    var misses by remember { mutableIntStateOf(0) }
    var locked by remember { mutableStateOf(false) }
    var done by remember { mutableStateOf(false) }
    LaunchedEffect(index) {
        if (done) return@LaunchedEffect
        go = Random.nextInt(4) != 0
        if (go) gos++
        locked = false
        MindPace.hold(gap.toLong())
        if (done) return@LaunchedEffect
        if (!locked && go) misses++
        if (index + 1 >= total) {
            done = true
            // Both kinds of error count: never tapping must not look like a perfect round.
            onFinished(PlayResult((commissions + misses).toDouble(), "Red taps $commissions · missed greens $misses · right $hits/$gos", gap))
        } else {
            val trialOk = if (go) locked else !locked
            gap = (if (trialOk) gap - 40 else gap + 40).coerceIn(450, 1000)
            index++
        }
    }
    val pulse = remember { androidx.compose.animation.core.Animatable(1f) }
    LaunchedEffect(index) {
        pulse.snapTo(0.3f)
        pulse.animateTo(1f, androidx.compose.animation.core.tween(160))
    }
    Column(gamePage().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Go / No-Go", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        Text("Tap on green. Don't tap on red. ${index + 1}/$total", color = TextSecondary)
        BigButton(
            if (go) "Tap" else "Stop",
            Modifier.fillMaxWidth().height(160.dp).graphicsLayer { alpha = pulse.value },
            if (go) Color(0xFF22C55E) else Color(0xFFF43F5E),
        ) {
            if (locked) return@BigButton
            locked = true
            if (go) hits++ else commissions++
        }
    }
}

@Composable
private fun SwitchGame(onFinished: (PlayResult) -> Unit) {
    val total = MindPace.count(20, 3)
    var index by remember { mutableIntStateOf(0) }
    var parity by remember { mutableStateOf(true) }
    var number by remember { mutableIntStateOf(2) }
    var lastParity by remember { mutableStateOf<Boolean?>(null) }
    var switchRt by remember { mutableStateOf(listOf<Long>()) }
    var repeatRt by remember { mutableStateOf(listOf<Long>()) }
    var correct by remember { mutableIntStateOf(0) }
    var started by remember { mutableLongStateOf(uptimeMillis()) }
    var open by remember { mutableStateOf(true) }
    fun deal() {
        val switch = index > 0 && index % 3 == 0
        parity = if (switch) !parity else parity
        number = listOf(1, 2, 3, 4, 6, 7, 8, 9).random()
        started = uptimeMillis()
        open = true
    }
    LaunchedEffect(index) { deal() }
    Column(gamePage().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(if (parity) "Even or odd?" else "Below or above 5?", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        Box(
            Modifier.fillMaxWidth().height(140.dp).clip(RoundedCornerShape(24.dp)).background(if (parity) MindAccent.copy(alpha = 0.18f) else com.myselfmanager.app.ui.theme.FoodStart.copy(alpha = 0.18f)),
            contentAlignment = Alignment.Center,
        ) { Text("$number", color = TextPrimary, style = MaterialTheme.typography.displaySmall, modifier = Modifier.semantics { contentDescription = "Number $number" }) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val left = if (parity) "Even" else "≤ 4"
            val right = if (parity) "Odd" else "≥ 6"
            listOf(left to true, right to false).forEach { (label, isLeft) ->
                BigButton(label, Modifier.weight(1f)) {
                    if (!open) return@BigButton
                    open = false
                    val rt = uptimeMillis() - started
                    val leftCorrect = if (parity) number % 2 == 0 else number < 5
                    val ok = isLeft == leftCorrect
                    if (ok) correct++
                    // Only right answers time the switch, as in the Stroop effect.
                    if (ok && lastParity != null) {
                        if (lastParity != parity) switchRt = switchRt + rt else repeatRt = repeatRt + rt
                    }
                    lastParity = parity
                    if (index + 1 >= total) {
                        val cost = reactionCost(switchRt, repeatRt)
                        val label = cost?.let { "cost ${it.toInt()} ms" } ?: "cost: no data"
                        onFinished(PlayResult(cost ?: 0.0, "$correct/$total · $label", correct, skipped = cost == null))
                    } else index++
                }
            }
        }
    }
}

@Composable
private fun RotationGame(onFinished: (PlayResult) -> Unit) {
    val shapes = listOf(
        listOf(0 to 0, 1 to 0, 2 to 0, 2 to 1),
        listOf(0 to 0, 1 to 0, 1 to 1, 2 to 1),
        listOf(0 to 1, 1 to 0, 1 to 1, 1 to 2),
        listOf(0 to 0, 0 to 1, 1 to 1, 2 to 1),
    )
    val total = MindPace.count(12, 2)
    var index by remember { mutableIntStateOf(0) }
    var mirror by remember { mutableStateOf(false) }
    var turns by remember { mutableIntStateOf(1) }
    var correct by remember { mutableIntStateOf(0) }
    var shape by remember { mutableStateOf(shapes.first()) }
    var other by remember { mutableStateOf(shapes.first()) }
    var open by remember { mutableStateOf(true) }
    fun deal() {
        var picked = shapes.random()
        var flipped = Random.nextBoolean()
        var guard = 0
        while (flipped && mirrorIsRotation(picked) && guard < 8) {
            picked = shapes.random()
            flipped = Random.nextBoolean()
            guard++
        }
        if (flipped && mirrorIsRotation(picked)) flipped = false
        shape = picked
        mirror = flipped
        turns = Random.nextInt(1, 4)
        var next = shape
        if (mirror) next = mirrorOf(next)
        repeat(turns) { next = rotateOf(next) }
        other = next
        open = true
    }
    fun choose(saidMirror: Boolean) {
        if (!open) return
        open = false
        if (saidMirror == mirror) correct++
        if (index + 1 >= total) onFinished(PlayResult(correct * 100.0 / total, "$correct/$total", correct)) else index++
    }
    LaunchedEffect(index) { deal() }
    Column(gamePage().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Mental rotation", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        Text(
            "Same shape or a mirror image? ${index + 1}/$total",
            color = TextSecondary,
            modifier = Modifier.semantics { mindAnswer = if (mirror) "Mirror" else "Same" },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ShapeView(shape, Modifier.weight(1f))
            ShapeView(other, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigButton("Same", Modifier.weight(1f)) { choose(false) }
            BigButton("Mirror", Modifier.weight(1f)) { choose(true) }
        }
    }
}

@Composable
private fun ShapeView(cells: List<Pair<Int, Int>>, modifier: Modifier) {
    CanvasShape(cells, modifier.height(160.dp).clip(RoundedCornerShape(20.dp)).background(SurfaceHigh))
}

@Composable
private fun CanvasShape(cells: List<Pair<Int, Int>>, modifier: Modifier) {
    androidx.compose.foundation.Canvas(modifier) {
        val max = (cells.maxOf { maxOf(it.first, it.second) } + 1).coerceAtLeast(1)
        val cell = size.minDimension / (max + 1)
        val ox = (size.width - cell * max) / 2f
        val oy = (size.height - cell * max) / 2f
        cells.forEach { (x, y) ->
            drawRoundRect(
                MindAccent,
                topLeft = androidx.compose.ui.geometry.Offset(ox + x * cell, oy + y * cell),
                size = androidx.compose.ui.geometry.Size(cell * 0.86f, cell * 0.86f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(12f, 12f),
            )
        }
    }
}

private val LOCI_WORDS = listOf(
    "key", "boat", "honey", "bridge", "tiger", "book", "cloud", "cup", "violin", "ladder",
    "lemon", "map", "drum", "rose", "train", "ring", "lighthouse", "fish", "lantern", "chair",
)

@Composable
private fun LociGame(places: List<String>, onPlaces: (List<String>) -> Unit, onFinished: (PlayResult) -> Unit, onEngage: () -> Unit) {
    var draft by rememberSaveable { mutableStateOf(places.joinToString("\n")) }
    var phase by rememberSaveable { mutableStateOf(if (places.size >= 3) "show" else "setup") }
    LaunchedEffect(phase) { if (phase != "setup") onEngage() }
    var route by rememberSaveable { mutableStateOf(places.take(8)) }
    var words by rememberSaveable { mutableStateOf(LOCI_WORDS.shuffled().take(route.size.coerceIn(3, 8))) }
    var shown by rememberSaveable { mutableIntStateOf(0) }
    var answer by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(phase, words) {
        if (phase == "show") {
            var index = shown
            while (index < words.size) {
                MindPace.hold(2500)
                index++
                shown = index
            }
            phase = "wait"
        } else if (phase == "wait") {
            MindPace.hold(20000)
            phase = "recall"
        }
    }
    Column(gamePage().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Memory palace", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        when (phase) {
            "setup" -> {
                Text("Write at least 3 places along a route you know, one per line.", color = TextSecondary)
                OutlinedTextField(draft, { draft = it }, modifier = Modifier.fillMaxWidth().height(180.dp), label = { Text("Places") })
                BigButton("Save places") {
                    val parsed = draft.lines().map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(10)
                    if (parsed.size >= 3) {
                        onEngage()
                        onPlaces(parsed)
                        route = parsed.take(8)
                        words = LOCI_WORDS.shuffled().take(route.size)
                        shown = 0
                        phase = "show"
                    }
                }
                TextButton(
                    onClick = { onFinished(PlayResult(0.0, "No palace today", places.size, skipped = true)) },
                    modifier = Modifier.height(48.dp),
                ) { Text("Not now") }
            }
            "show" -> {
                val at = shown.coerceAtMost(words.lastIndex)
                val word = words.getOrElse(at) { "" }
                Text("Put this word in place ${at + 1} of ${words.size}.", color = TextSecondary)
                Text(
                    word,
                    color = TextPrimary,
                    style = MaterialTheme.typography.displaySmall,
                    modifier = Modifier.semantics { contentDescription = "Word $word" },
                )
                Text(route.getOrElse(at) { "" }, color = MindAccent, style = MaterialTheme.typography.titleMedium)
            }
            "wait" -> Text("A 20-second pause. Don't reread the list.", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
            else -> {
                Text("Write the words in order, one per line.", color = TextSecondary)
                OutlinedTextField(answer, { answer = it }, modifier = Modifier.fillMaxWidth().height(160.dp))
                BigButton("Check") {
                    if (phase != "recall") return@BigButton
                    phase = "scored"
                    // A stray blank line must not shift every later word out of place.
                    val got = answer.lines().map { it.trim() }.filter { it.isNotEmpty() }
                    val hits = words.indices.count { index -> got.getOrNull(index)?.let { sameAnswer(it, words[index]) } == true }
                    onFinished(PlayResult(hits.toDouble(), "$hits/${words.size} in order", hits))
                }
            }
        }
    }
}

@Composable
private fun RecallGame(cards: List<RecallCard>, onCards: (List<RecallCard>) -> Unit, onFinished: (PlayResult) -> Unit, onEngage: () -> Unit) {
    val todayDate = remember { com.myselfmanager.app.export.LisbonTime.today() }
    val today = todayDate.toString()
    val due = remember { dueCards(cards, todayDate) }
    var queue by rememberSaveable { mutableStateOf(due.map { it.id }) }
    var index by rememberSaveable { mutableIntStateOf(0) }
    var typed by rememberSaveable { mutableStateOf("") }
    var hits by rememberSaveable { mutableIntStateOf(0) }
    var prompt by rememberSaveable { mutableStateOf("") }
    var answer by rememberSaveable { mutableStateOf("") }
    var adding by rememberSaveable { mutableStateOf(due.isEmpty()) }
    var checking by remember { mutableStateOf(false) }
    var feedback by rememberSaveable { mutableStateOf<String?>(null) }
    var added by rememberSaveable { mutableIntStateOf(0) }
    var closed by remember { mutableStateOf(false) }
    fun close(result: PlayResult) {
        if (closed) return
        closed = true
        onFinished(result)
    }
    LaunchedEffect(index) { checking = false }
    if (adding) {
        Column(gamePage().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("New card", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
            Text("The app will ask you, not show the answer.", color = TextSecondary)
            OutlinedTextField(prompt, { prompt = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Clue") })
            OutlinedTextField(answer, { answer = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Answer") })
            BigButton("Save card") {
                if (prompt.isBlank() || answer.isBlank()) return@BigButton
                val id = randomUuid()
                // Asked for the first time tomorrow: quizzing it now, with the answer just typed, proves nothing.
                val firstReview = todayDate.plusDays(RECALL_GAPS[0].toLong()).toString()
                onCards(cards + RecallCard(id, prompt.trim(), answer.trim(), 0, firstReview))
                added++
                adding = false
                prompt = ""
                answer = ""
            }
            TextButton(
                onClick = {
                    if (index > 0) close(PlayResult(hits * 100.0 / index, "$hits/$index", hits))
                    else close(PlayResult(0.0, "No cards today", 0, skipped = true))
                },
                modifier = Modifier.height(48.dp),
            ) { Text("Not now") }
        }
        return
    }
    val card = cards.firstOrNull { it.id == queue.getOrNull(index) }
    LaunchedEffect(card?.id) { if (card != null) onEngage() }
    Column(gamePage().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Remember", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        feedback?.let { Text(it, color = if (it == "Right.") MindAccent else TextSecondary, style = MaterialTheme.typography.labelLarge) }
        if (card == null) {
            Text(
                when {
                    index > 0 -> "Done. $hits of $index right."
                    added > 0 -> if (added == 1) "Card saved. I'll ask you tomorrow." else "$added cards saved. I'll ask you tomorrow."
                    else -> "No cards for today."
                },
                color = TextSecondary,
            )
            BigButton("Finish") {
                if (index == 0) close(PlayResult(0.0, "No cards today", 0, skipped = true))
                else close(PlayResult(hits * 100.0 / index, "$hits/$index", hits))
            }
            TextButton(onClick = { adding = true }, modifier = Modifier.height(48.dp)) { Text("Add card") }
        } else {
            Text(card.prompt, color = TextPrimary, style = MaterialTheme.typography.headlineSmall)
            OutlinedTextField(typed, { typed = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Answer") })
            BigButton("Check") {
                if (checking) return@BigButton
                checking = true
                val ok = sameAnswer(typed, card.answer)
                if (ok) hits++
                val gap = if (ok) RECALL_GAPS[(card.intervalIndex + 1).coerceAtMost(RECALL_GAPS.lastIndex)] else RECALL_GAPS[0]
                val dueDate = todayDate.plusDays(gap.toLong()).toString()
                val updated = card.copy(intervalIndex = if (ok) (card.intervalIndex + 1).coerceAtMost(3) else 0, due = dueDate)
                onCards(cards.map { if (it.id == card.id) updated else it })
                feedback = if (ok) "Right." else "It was ‘${card.answer}’."
                typed = ""
                index++
            }
        }
    }
}

@Composable
private fun BreatheGame(minutes: Int, onFinished: (PlayResult) -> Unit, onEngage: () -> Unit) {
    var left by remember { mutableIntStateOf(if (MindPace.fast) 1 else minutes * 60) }
    var lapses by remember { mutableIntStateOf(0) }
    var running by remember { mutableStateOf(false) }
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        var remaining = left
        while (remaining > 0) {
            MindPace.hold(1000)
            remaining--
            left = remaining
        }
        onFinished(PlayResult(minutes.toDouble(), "$minutes min · ${plural(lapses, "distraction", "distractions")} noticed", minutes))
    }
    val clock = rememberSceneSeconds(animate = !MindPace.fast)
    // Where the idle swell was when the exercise started, so the first breath eases out of it.
    var startedAt by remember { mutableStateOf<Float?>(null) }
    var startLevel by remember { mutableStateOf(0f) }
    LaunchedEffect(running) {
        if (running) {
            startLevel = idleSwell(clock.floatValue)
            startedAt = clock.floatValue
        }
    }
    // Only the scene follows the clock every frame; the page changes when the breath turns.
    val inhale by remember { derivedStateOf { breathPhase(startedAt?.let { clock.floatValue - it } ?: 0f).inhale } }
    Column(
        gamePage().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text("Focused breathing", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(0.86f)
                .clip(RoundedCornerShape(32.dp)),
            contentAlignment = Alignment.BottomCenter,
        ) {
            LiveBreathScene(clock, running, startedAt, startLevel, Modifier.matchParentSize())
            androidx.compose.animation.AnimatedContent(
                targetState = if (!running) "Ready when you are" else if (inhale) "Breathe in" else "Breathe out",
                transitionSpec = {
                    (androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(700)) +
                        androidx.compose.animation.scaleIn(androidx.compose.animation.core.tween(700), initialScale = 0.92f))
                        .togetherWith(androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(500)))
                },
                label = "phase",
                modifier = Modifier.padding(bottom = 22.dp),
            ) { label ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(label, color = TextPrimary, style = MaterialTheme.typography.headlineSmall)
                    if (running) {
                        Text(
                            if (label == "Breathe in") "through your nose" else "slowly, a little longer",
                            color = TextSecondary,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
        Text(minutesSeconds(left), color = TextPrimary, style = MaterialTheme.typography.displaySmall)
        if (!running) {
            Text(
                "Breathe in for 4 s and out for 6 s, following the sphere. When your mind wanders, tap ‘I drifted’ and come back to the breath.",
                color = TextSecondary,
                style = MaterialTheme.typography.bodyMedium,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            )
            BigButton("Start $minutes min") { onEngage(); running = true }
        } else {
            if (lapses > 0) Text("Distractions noticed: $lapses", color = Muted, style = MaterialTheme.typography.labelMedium)
            BigButton("I drifted") { lapses++ }
        }
    }
}

/** The scene at [clock]'s time: an idle swell, then from [startedAt] the breath, eased out of [startLevel] over 1.6 s. */
@Composable
private fun LiveBreathScene(clock: FloatState, running: Boolean, startedAt: Float?, startLevel: Float, modifier: Modifier) {
    val seconds = clock.floatValue
    val breathSeconds = startedAt?.let { seconds - it } ?: 0f
    val level = if (running && startedAt != null) {
        val blend = (breathSeconds / 1.6f).coerceIn(0f, 1f)
        val eased = blend * blend * (3 - 2 * blend)
        startLevel + (breathLevel(breathSeconds) - startLevel) * eased
    } else {
        idleSwell(seconds)
    }
    val phase = breathPhase(breathSeconds)
    BreathScene(seconds, level, phaseProgress = if (running) phase.progress else null, inhale = phase.inhale, modifier = modifier)
}

private fun idleSwell(seconds: Float): Float = 0.32f + 0.12f * kotlin.math.sin(seconds * 0.55f)

/** Static frame of the breathing scene, for screenshots. */
@Composable
fun BreathScenePreview(seconds: Float = 13f, level: Float = 0.82f) {
    Box(Modifier.fillMaxWidth().aspectRatio(0.86f).clip(RoundedCornerShape(32.dp)), contentAlignment = Alignment.BottomCenter) {
        BreathScene(seconds, level, phaseProgress = 0.65f, inhale = true, modifier = Modifier.matchParentSize())
        Column(Modifier.padding(bottom = 22.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text("Breathe in", color = TextPrimary, style = MaterialTheme.typography.headlineSmall)
            Text("through your nose", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun SchulteGame(startLevel: Int, onFinished: (PlayResult) -> Unit, onEngage: () -> Unit) {
    val size = listOf(3, 5, 6)[startLevel.coerceIn(0, 2)]
    val grids = MindPace.count(3, 1)
    val cellHeight = if (size >= 5) 48.dp else 64.dp
    var grid by remember { mutableIntStateOf(0) }
    var cells by remember { mutableStateOf((1..size * size).shuffled()) }
    var next by remember { mutableIntStateOf(1) }
    var errors by remember { mutableIntStateOf(0) }
    var started by remember { mutableLongStateOf(0L) }
    var times by remember { mutableStateOf(listOf<Double>()) }
    Column(gamePage().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Schulte ${size}×$size", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        Text("Tap in order, from 1 to ${size * size}. Grid ${grid + 1}/$grids", color = TextSecondary)
        Grid(size, Modifier.wiggle(errors)) { index ->
            val value = cells[index]
            BigButton("$value", Modifier.height(cellHeight), height = cellHeight) {
                if (!schulteHit(value, next)) {
                    errors++
                    return@BigButton
                }
                if (started == 0L) {
                    onEngage()
                    started = uptimeMillis()
                }
                next++
                    if (next > size * size) {
                        val seconds = (uptimeMillis() - started) / 1000.0
                        times = times + seconds
                        if (grid + 1 >= grids) {
                            val mean = times.average()
                            val level = if (errors == 0 && mean < listOf(12, 40, 70)[startLevel]) (startLevel + 1).coerceAtMost(2) else startLevel
                            onFinished(PlayResult(mean, "${oneDecimal(mean)} s · ${plural(errors, "error", "errors")}", level))
                        } else {
                            grid++
                            cells = (1..size * size).shuffled()
                            next = 1
                            started = 0L
                        }
                    }
            }
        }
    }
}

@Composable
fun SchultePreview() {
    val cells = listOf(7, 1, 14, 22, 5, 18, 9, 3, 25, 11, 16, 8, 2, 20, 13, 4, 19, 12, 6, 24, 15, 10, 21, 17, 23)
    Column(gamePage().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Schulte 5×5", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        Text("Tap in order, from 1 to 25.", color = TextSecondary)
        Grid(5) { index -> BigButton("${cells[index]}") {} }
    }
}

@Composable
fun StroopPreview() {
    Column(gamePage().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Stroop", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        Text("Tap the ink colour, not the word.", color = TextSecondary)
        Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
            Text("GREEN", color = Color(0xFFF43F5E), style = MaterialTheme.typography.displaySmall)
        }
        ink.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (name, tint) -> BigButton(name, Modifier.weight(1f), tint) {} }
            }
        }
    }
}

@Composable
fun NBackPreview() {
    Column(gamePage().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("N-back · N = 2", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        Text("Same letter and square as 2 steps ago.", color = TextSecondary)
        Grid(3) { cell ->
            Box(
                Modifier.aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(if (cell == 4) MindAccent else SurfaceHigh),
                contentAlignment = Alignment.Center,
            ) { if (cell == 4) Text("K", color = com.myselfmanager.app.ui.theme.Ink, style = MaterialTheme.typography.headlineMedium) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigButton("Different", Modifier.weight(1f)) {}
            BigButton("Same", Modifier.weight(1f)) {}
        }
    }
}

@Composable
private fun HandsGame(startBpm: Int, onFinished: (PlayResult) -> Unit, onEngage: () -> Unit) {
    val context = LocalPlatformContext.current
    var bpm by remember { mutableIntStateOf(startBpm.coerceIn(40, 90)) }
    var beat by remember { mutableIntStateOf(0) }
    var running by remember { mutableStateOf(false) }
    var ask by remember { mutableStateOf(false) }
    var good by remember { mutableIntStateOf(0) }
    // Fastest tempo the person said went well. Null until a "Yes": a tempo is never claimed before it was played.
    var best by remember { mutableStateOf<Int?>(null) }
    var checkIns by remember { mutableIntStateOf(0) }
    val leftPeace = beat % 2 == 0
    val batch = if (MindPace.fast) 2 else 10
    val goal = if (MindPace.fast) 2 else 4
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        var count = beat
        while (true) {
            if (ask) {
                snapshotFlow { ask }.first { !it }
                continue
            }
            MindPace.hold(60_000L / bpm)
            if (!MindPace.fast) runCatching { context.vibrate(25) }
            count++
            beat = count
            if (count % batch == 0) ask = true
        }
    }
    Column(gamePage().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Peace and thumbs-up", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        Text("Swap hands on the beat. $bpm bpm.", color = TextSecondary, textAlign = TextAlign.Center)
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Text(if (leftPeace) "✌️" else "👍", style = MaterialTheme.typography.displaySmall)
            Text(if (leftPeace) "👍" else "✌️", style = MaterialTheme.typography.displaySmall)
        }
        Text("Left · right", color = TextSecondary)
        if (!running) BigButton("Start") { onEngage(); running = true }
        if (ask) {
            Text("Did these $batch swaps go well?", color = TextPrimary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                // The beat loop alone moves the hands: a tap here must not swap them off the beat.
                BigButton("Yes", Modifier.weight(1f)) {
                    if (!ask) return@BigButton
                    val played = bpm
                    val top = maxOf(best ?: played, played)
                    best = top
                    good++
                    checkIns++
                    if (good >= 2) bpm = (bpm + 10).coerceAtMost(90)
                    ask = false
                    if (good >= goal || checkIns >= handsCheckIns(MindPace.fast)) {
                        running = false
                        onFinished(PlayResult(top.toDouble(), "$top bpm", bpm))
                    }
                }
                BigButton("No", Modifier.weight(1f)) {
                    if (!ask) return@BigButton
                    good = 0
                    checkIns++
                    bpm = (bpm - 10).coerceAtLeast(40)
                    ask = false
                    if (checkIns >= handsCheckIns(MindPace.fast)) {
                        running = false
                        val steady = best
                        onFinished(
                            PlayResult(
                                (steady ?: bpm).toDouble(),
                                if (steady != null) "$steady bpm · not steady yet" else "not steady yet",
                                bpm,
                            ),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SumsGame(level: Int, onFinished: (PlayResult) -> Unit) {
    var left by remember { mutableIntStateOf(if (MindPace.fast) 1 else 60) }
    var hits by remember { mutableIntStateOf(0) }
    var typed by remember { mutableStateOf("") }
    var prompt by remember { mutableStateOf("") }
    var expected by remember { mutableIntStateOf(0) }
    fun deal() {
        val a = Random.nextInt(2, 12)
        val b = Random.nextInt(2, 12)
        when (level) {
            0 -> { prompt = "$a + $b"; expected = a + b }
            1 -> { prompt = "$a × $b"; expected = a * b }
            else -> { prompt = "10% of ${a * 10}"; expected = a }
        }
        typed = ""
    }
    LaunchedEffect(Unit) { deal() }
    LaunchedEffect(left) {
        if (left > 0) {
            MindPace.hold(1000)
            left--
            if (left == 0) {
                val budget = if (MindPace.fast) 1 else 60
                val perMinute = hits * 60 / budget
                val next = when {
                    perMinute >= 12 -> (level + 1).coerceAtMost(2)
                    hits == 0 -> (level - 1).coerceAtLeast(0)
                    else -> level
                }
                onFinished(PlayResult(hits.toDouble(), "$hits right in a minute", next))
            }
        }
    }
    Column(gamePage().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Mental arithmetic · ${left}s", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        Text(prompt, color = TextPrimary, style = MaterialTheme.typography.displaySmall, modifier = Modifier.semantics { contentDescription = "Sum $prompt" })
        Text(typed.ifBlank { "—" }, color = TextSecondary, style = MaterialTheme.typography.headlineMedium)
        for (row in 0 until 3) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (col in 1..3) {
                    val n = row * 3 + col
                    BigButton("$n", Modifier.weight(1f)) { if (typed.length < 4) typed += n }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigButton("0", Modifier.weight(1f)) { if (typed.length < 4) typed += "0" }
            BigButton("Delete", Modifier.weight(1f)) { typed = typed.dropLast(1) }
            BigButton("OK", Modifier.weight(1f)) {
                if (typed.toIntOrNull() == expected) hits++
                deal()
            }
        }
    }
}

@Composable
private fun Grid(size: Int, modifier: Modifier = Modifier, cell: @Composable (Int) -> Unit) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (row in 0 until size) {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                for (col in 0 until size) {
                    Box(Modifier.weight(1f)) { cell(row * size + col) }
                }
            }
        }
    }
}

@Composable
internal fun gamePage(): Modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState())

@Composable
internal fun BigButton(
    label: String,
    modifier: Modifier = Modifier,
    tint: Color = SurfaceHigh,
    height: androidx.compose.ui.unit.Dp = 64.dp,
    onClick: () -> Unit,
) {
    androidx.compose.material3.Surface(
        onClick = {
            onClick()
            androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        },
        modifier = modifier.fillMaxWidth().height(height.coerceAtLeast(48.dp)).testTag(label),
        shape = RoundedCornerShape(18.dp),
        color = tint,
        border = if (tint == SurfaceHigh) androidx.compose.foundation.BorderStroke(1.dp, com.myselfmanager.app.ui.theme.Hairline) else null,
    ) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Text(
                label,
                color = onTint(tint),
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag(label),
            )
        }
    }
}

/** Dark ink on bright game colours keeps AA contrast; light text on the dark surface. */
internal fun onTint(tint: Color): Color = if (tint.luminance() > 0.18f) com.myselfmanager.app.ui.theme.Ink else TextPrimary

internal val MindAccent get() = com.myselfmanager.app.ui.theme.AccentSoft
