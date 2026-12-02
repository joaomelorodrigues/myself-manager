package com.myself.app.mind

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import com.myself.app.platform.LocalPlatformContext
import com.myself.app.platform.filesPath
import com.myself.app.network.NetworkStore
import com.myself.app.ui.theme.SurfaceHigh
import com.myself.app.ui.theme.TextPrimary
import com.myself.app.ui.theme.TextSecondary
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private val palette = listOf(
    Color(0xFFF43F5E), Color(0xFF22C55E), Color(0xFF4F7CFF), Color(0xFFFBBF24),
    Color(0xFF8B5CF6), Color(0xFF06B6D4), Color(0xFFF97316), Color(0xFFE2E8F0),
)

@Composable
internal fun MotGame(startTargets: Int, onFinished: (PlayResult) -> Unit) {
    val count = 8
    var targetsN by remember { mutableIntStateOf(startTargets.coerceIn(2, 4)) }
    var speed by remember { mutableFloatStateOf(0.012f) }
    var round by remember { mutableIntStateOf(0) }
    var perfect by remember { mutableIntStateOf(0) }
    var rightRounds by remember { mutableIntStateOf(0) }
    // Most targets followed without a slip this session; the level is where the staircase ends.
    var best by remember { mutableIntStateOf(0) }
    var phase by remember { mutableStateOf("cue") }
    var positions by remember { mutableStateOf(List(count) { index -> motRing(index, count).let { Offset(it.first, it.second) } }) }
    var direction by remember { mutableStateOf(List(count) { (if (Random.nextBoolean()) 1f else -1f) to (if (Random.nextBoolean()) 1f else -1f) }) }
    var targets by remember { mutableStateOf(setOf(0, 1)) }
    var picked by remember { mutableStateOf(setOf<Int>()) }
    var done by remember { mutableStateOf(false) }
    fun deal() {
        targets = (0 until count).shuffled().take(targetsN).toSet()
        picked = emptySet()
        phase = "cue"
    }
    LaunchedEffect(round) { deal() }
    LaunchedEffect(phase) {
        if (phase == "cue") {
            MindPace.hold(1200)
            phase = "move"
        } else if (phase == "move") {
            val steps = MindPace.count(90, 2)
            repeat(steps) {
                val next = positions.mapIndexed { index, spot ->
                    val (sx, sy) = direction[index]
                    val moved = stepBall(spot.x, spot.y, sx, sy, speed)
                    direction = direction.mapIndexed { at, pair -> if (at == index) moved[2] to moved[3] else pair }
                    Offset(moved[0], moved[1])
                }
                positions = next
                MindPace.hold(40)
            }
            phase = "pick"
        }
    }
    Column(gamePage().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Rastreio · $targetsN alvos", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        Text(
            when (phase) {
                "pick" -> "Toca nos que piscaram. ${picked.size}/$targetsN"
                "cue" -> "Memoriza os amarelos."
                else -> "Segue os alvos."
            },
            color = TextSecondary,
        )
        BallField(positions, if (phase == "cue") targets else emptySet(), if (phase == "pick") picked else emptySet()) { index ->
            if (done || phase != "pick" || index in picked) return@BallField
            val next = picked + index
            picked = next
            if (next.size == targetsN) {
                val ok = motTargetsMatch(next, targets)
                if (ok) {
                    perfect++
                    rightRounds++
                    best = maxOf(best, targetsN)
                } else {
                    perfect = 0
                }
                when {
                    ok && perfect >= 3 -> {
                        targetsN = (targetsN + 1).coerceAtMost(4)
                        perfect = 0
                    }
                    // A slip makes the next round easier, so the count can come down as well as up.
                    !ok -> targetsN = (targetsN - 1).coerceAtLeast(2)
                }
                speed = if (ok) speed + 0.003f else (speed - 0.002f).coerceAtLeast(0.008f)
                val rounds = MindPace.count(8, 1)
                if (round + 1 >= rounds) {
                    done = true
                    val label = if (best > 0) "$best alvos" else "sem rondas certas"
                    onFinished(PlayResult(best.toDouble(), "$label · $rightRounds/$rounds rondas certas", targetsN))
                } else round++
            }
        }
    }
}

@Composable
private fun BallField(
    positions: List<Offset>,
    lit: Set<Int>,
    picked: Set<Int>,
    onTap: (Int) -> Unit,
) {
    Box(Modifier.fillMaxWidth().height(280.dp).clip(RoundedCornerShape(24.dp)).background(SurfaceHigh)) {
        positions.forEachIndexed { index, spot ->
            androidx.compose.material3.Surface(
                onClick = { onTap(index) },
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .offset(x = (spot.x * 240).dp, y = (spot.y * 220).dp)
                    .size(48.dp)
                    .semantics { contentDescription = "Bola ${index + 1}" + if (index in lit) " acesa" else "" },
                shape = CircleShape,
                color = when {
                    index in lit -> Color(0xFFFBBF24)
                    index in picked -> MindAccent
                    else -> Color(0xFF94A3B8)
                },
            ) {}
        }
    }
}

@Composable
fun MotPreview() {
    val spots = List(8) { index ->
        val angle = index * 6.283f / 8f
        Offset(0.5f + cos(angle) * 0.32f, 0.5f + sin(angle) * 0.32f)
    }
    Column(gamePage().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Rastreio · 2 alvos", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        Text("Segue os que piscaram.", color = TextSecondary)
        BallField(spots, setOf(0, 3), emptySet()) {}
    }
}

@Composable
internal fun ChangeGame(startN: Int, onFinished: (PlayResult) -> Unit) {
    val total = MindPace.count(16, 2)
    var n by remember { mutableIntStateOf(startN.coerceIn(3, 8)) }
    var index by remember { mutableIntStateOf(0) }
    var hits by remember { mutableIntStateOf(0) }
    var alarms by remember { mutableIntStateOf(0) }
    var changeTrials by remember { mutableIntStateOf(0) }
    var sameTrials by remember { mutableIntStateOf(0) }
    var sizes by remember { mutableStateOf(listOf<Int>()) }
    var phase by remember { mutableStateOf("show") }
    var open by remember { mutableStateOf(false) }
    var streak by remember { mutableIntStateOf(0) }
    var base by remember { mutableStateOf(List(n) { 0 }) }
    var shown by remember { mutableStateOf(List(n) { 0 }) }
    var changed by remember { mutableStateOf(false) }
    var probe by remember { mutableIntStateOf(0) }
    fun deal() {
        val fresh = List(n) { Random.nextInt(palette.size) }
        val willChange = Random.nextBoolean()
        val mark = Random.nextInt(n)
        val replacement = (fresh[mark] + 1 + Random.nextInt(palette.size - 1)) % palette.size
        base = fresh
        shown = probeColors(fresh, mark, willChange, replacement)
        changed = willChange
        probe = mark
        phase = "show"
        open = false
    }
    LaunchedEffect(index) { deal() }
    LaunchedEffect(index) {
        phase = "show"
        open = false
        MindPace.hold(500)
        phase = "blank"
        MindPace.hold(1000)
        phase = "probe"
        open = true
    }
    fun answer(saidChange: Boolean) {
        if (!open || phase != "probe") return
        open = false
        val ok = saidChange == changed
        if (changed) changeTrials++ else sameTrials++
        if (changed && saidChange) hits++
        if (!changed && saidChange) alarms++
        sizes = sizes + base.size
        val pair = stair(n, streak, ok, 3, 8)
        streak = pair.second
        n = pair.first
        if (index + 1 >= total) {
            val setSize = sizes.average().toInt().coerceAtLeast(1)
            val k = cowanK(setSize, hits, changeTrials, alarms, sameTrials)
            onFinished(PlayResult(k, "K ${ptDecimal(k)}", n))
        } else index++
    }
    Column(gamePage().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Deteção de mudança", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        Text("O quadrado marcado mudou? ${index + 1}/$total", color = TextSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val visible = if (phase == "probe") shown else base
            visible.forEachIndexed { i, colorIndex ->
                val name = listOf("vermelho", "verde", "azul", "amarelo", "violeta", "ciano", "laranja", "branco").getOrElse(colorIndex) { "cor" }
                val mark = phase == "probe" && i == probe
                Box(
                    Modifier.weight(1f).height(72.dp).clip(RoundedCornerShape(12.dp))
                        .background(if (phase == "blank") Color.Transparent else palette[colorIndex])
                        .border(if (phase == "probe" && i == probe) 3.dp else 0.dp, Color.White, RoundedCornerShape(12.dp))
                        .semantics {
                            contentDescription = "Quadrado ${i + 1} $name" + if (mark) " marcado" else ""
                        },
                )
            }
        }
        if (phase == "probe") {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) { BigButton("Igual") { answer(false) } }
                Box(Modifier.weight(1f)) { BigButton("Mudou") { answer(true) } }
            }
        }
    }
}

@Composable
internal fun SpanGame(startLen: Int, onFinished: (PlayResult) -> Unit) {
    var length by remember { mutableIntStateOf(startLen.coerceIn(3, 6)) }
    var set by remember { mutableIntStateOf(0) }
    var step by remember { mutableIntStateOf(0) }
    var letters by remember { mutableStateOf(listOf<Char>()) }
    var equation by remember { mutableStateOf("2 + 2 = 4") }
    var equationTrue by remember { mutableStateOf(true) }
    var mathHits by remember { mutableIntStateOf(0) }
    var mathTries by remember { mutableIntStateOf(0) }
    var letterHits by remember { mutableIntStateOf(0) }
    var picking by remember { mutableStateOf(false) }
    var picked by remember { mutableStateOf(listOf<Char>()) }
    var open by remember { mutableStateOf(true) }
    val sets = MindPace.count(3, 1)
    val bank = remember { ('A'..'L').toList() }
    fun nextEquation() {
        val a = Random.nextInt(2, 6)
        val b = Random.nextInt(2, 6)
        val truth = a * b
        val shown = if (Random.nextBoolean()) truth else truth + 1
        equation = "$a × $b = $shown"
        equationTrue = shown == truth
        letters = letters + ('B'..'H').random()
    }
    LaunchedEffect(set) {
        letters = emptyList()
        step = 0
        picking = false
        picked = emptyList()
        open = true
        nextEquation()
    }
    Column(gamePage().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Contas e letras", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        if (!picking) {
            Text(equation, color = TextPrimary, style = MaterialTheme.typography.headlineMedium)
            Text(
                "Letra: ${letters.lastOrNull() ?: ""}",
                color = TextPrimary,
                style = MaterialTheme.typography.displaySmall,
                modifier = Modifier.semantics { contentDescription = "Letra ${letters.lastOrNull() ?: ""}" },
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigButton("Certa", Modifier.weight(1f)) {
                    mathTries++
                    if (equationTrue) mathHits++
                    if (step + 1 >= length) picking = true else {
                        step++
                        nextEquation()
                    }
                }
                BigButton("Errada", Modifier.weight(1f)) {
                    mathTries++
                    if (!equationTrue) mathHits++
                    if (step + 1 >= length) picking = true else {
                        step++
                        nextEquation()
                    }
                }
            }
            Text("Depois escolhes as letras pela ordem.", color = TextSecondary)
        } else {
            Text("Letras: ${picked.joinToString(" ")}", color = TextSecondary)
            bank.chunked(4).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEach { letter ->
                        BigButton(letter.toString(), Modifier.weight(1f)) {
                            if (!open || picked.size >= letters.size) return@BigButton
                            val next = picked + letter
                            picked = next
                            if (next.size == letters.size) {
                                open = false
                                val right = next.zip(letters).count { it.first == it.second }
                                letterHits += right
                                val mathOk = mathTries == 0 || mathHits * 100 / mathTries >= 85
                                val passed = mathOk && right == letters.size
                                if (!passed && right < letters.size) length = (length - 1).coerceAtLeast(3)
                                if (passed) length = (length + 1).coerceAtMost(6)
                                if (set + 1 >= sets) {
                                    onFinished(PlayResult(letterHits.toDouble(), "$letterHits letras" + if (mathOk) "" else " · contas abaixo de 85 %", length))
                                } else set++
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ReasoningGame(startRules: Int, onFinished: (PlayResult) -> Unit) {
    val total = MindPace.count(6, 2)
    var index by remember { mutableIntStateOf(0) }
    var correct by remember { mutableIntStateOf(0) }
    var rules by remember { mutableIntStateOf(if (startRules in 1..3) startRules else 1) }
    var solved by remember { mutableIntStateOf(0) }
    var streak by remember { mutableIntStateOf(0) }
    var open by remember { mutableStateOf(true) }
    var transitive by remember { mutableStateOf(true) }
    var prompt by remember { mutableStateOf("") }
    var options by remember { mutableStateOf(listOf<String>()) }
    var answer by remember { mutableStateOf("") }
    val names = listOf("Ana", "Rui", "Lia", "Gil", "Eva", "Nuno")
    fun deal() {
        transitive = index % 2 == 0
        if (transitive) {
            val used = names.shuffled().take(rules + 2)
            val lines = used.zipWithNext().shuffled().joinToString("\n") { "${it.first} > ${it.second}" }
            prompt = "$lines\nQuem é o maior?"
            options = used.shuffled()
            answer = used.first()
        } else {
            val count = rules
            val missing = count + 2
            prompt = "●".repeat(count) + "   " + "●".repeat(count + 1) + "   ?\nQuantos círculos faltam?"
            val distractors = (1..5).filter { it != missing }.shuffled().take(3).map { it.toString() }
            options = (distractors + missing.toString()).shuffled()
            answer = missing.toString()
        }
        open = true
    }
    LaunchedEffect(index) { deal() }
    Column(gamePage().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Raciocínio · $rules regra(s)", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        Text(prompt, color = TextPrimary, style = MaterialTheme.typography.titleMedium, modifier = Modifier.semantics { contentDescription = "Enunciado $prompt" })
        options.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { option ->
                    BigButton(option, Modifier.weight(1f)) {
                        if (!open) return@BigButton
                        open = false
                        val ok = option == answer
                        if (ok) {
                            correct++
                            solved = maxOf(solved, rules)
                        }
                        val pair = stair(rules, streak, ok, 1, 3)
                        streak = pair.second
                        rules = pair.first
                        // Score: the most rules actually solved. The next level is kept apart.
                        if (index + 1 >= total) onFinished(PlayResult(solved.toDouble(), "$correct/$total · $solved regras", rules))
                        else index++
                    }
                }
            }
        }
    }
}

@Composable
fun ReasoningPreview() {
    Column(gamePage().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Raciocínio relacional", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        Text("Ana > Rui\nRui > Lia\nQuem é o maior?", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigButton("Ana", Modifier.weight(1f)) {}
            BigButton("Rui", Modifier.weight(1f)) {}
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigButton("Lia", Modifier.weight(1f)) {}
            BigButton("Nuno", Modifier.weight(1f)) {}
        }
    }
}

@Composable
internal fun MultiGame(onFinished: (PlayResult) -> Unit) {
    val seconds = if (MindPace.fast) 1 else 20
    var block by remember { mutableIntStateOf(0) }
    var left by remember { mutableIntStateOf(seconds) }
    var lane by remember { mutableFloatStateOf(0.5f) }
    var ball by remember { mutableFloatStateOf(0.5f) }
    var signal by remember { mutableStateOf(false) }
    var singleHits by remember { mutableIntStateOf(0) }
    var singleSeen by remember { mutableIntStateOf(0) }
    var singleFalse by remember { mutableIntStateOf(0) }
    var dualHits by remember { mutableIntStateOf(0) }
    var dualSeen by remember { mutableIntStateOf(0) }
    var dualFalse by remember { mutableIntStateOf(0) }
    // Half-second samples with the ball inside the lane, for the tracking-only and the dual block.
    var trackSingleIn by remember { mutableIntStateOf(0) }
    var trackDualIn by remember { mutableIntStateOf(0) }
    var done by remember { mutableStateOf(false) }
    val track = block != 1
    val signs = block != 0
    LaunchedEffect(block) {
        if (done) return@LaunchedEffect
        // Two half-second ticks per second, so "20s" really lasts 20 seconds.
        var ticks = seconds * 2
        left = seconds
        signal = false
        while (ticks > 0) {
            MindPace.hold(500)
            ball = (ball + if (Random.nextBoolean()) 0.08f else -0.08f).coerceIn(0.1f, 0.9f)
            if (laneHit(lane, ball)) {
                if (block == 0) trackSingleIn++
                if (block == 2) trackDualIn++
            }
            val show = signs && Random.nextInt(3) == 0
            signal = show
            if (show && block == 1) singleSeen++
            if (show && block == 2) dualSeen++
            ticks--
            left = (ticks + 1) / 2
        }
        signal = false
        if (block == 2) {
            done = true
            val samples = seconds * 2
            val signalCost = multitaskCost(fairHits(singleHits, singleFalse), singleSeen, fairHits(dualHits, dualFalse), dualSeen)
            val trackCost = multitaskCost(trackSingleIn, samples, trackDualIn, samples)
            val cost = (signalCost + trackCost) / 2
            val inLane = trackDualIn * 100 / samples
            onFinished(PlayResult(cost, "Custo ${cost.toInt()} % · bola na faixa $inLane %", cost.toInt()))
        } else block++
    }
    Column(gamePage().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(when (block) { 0 -> "Só a faixa"; 1 -> "Só o sinal"; else -> "As duas" }, color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        Text("${left}s · arrasta para manter a bola na faixa.", color = TextSecondary)
        androidx.compose.foundation.layout.BoxWithConstraints(
            Modifier.fillMaxWidth().height(80.dp).clip(RoundedCornerShape(20.dp)).background(SurfaceHigh),
        ) {
            val laneWidth = maxWidth * LANE_WIDTH
            val ballSize = 28.dp
            val laneX = (maxWidth - laneWidth) * ((lane - 0.05f) / 0.75f).coerceIn(0f, 1f)
            val ballX = (maxWidth - ballSize) * ((ball - 0.1f) / 0.8f).coerceIn(0f, 1f)
            Box(
                Modifier.offset(x = laneX).width(laneWidth).fillMaxHeight()
                    .background(MindAccent.copy(alpha = 0.22f))
                    .semantics { contentDescription = "Faixa" },
            )
            Box(Modifier.offset(x = ballX, y = 26.dp).size(ballSize).clip(CircleShape).background(MindAccent))
        }
        if (signal) Text("Sinal verde", color = Color(0xFF22C55E), style = MaterialTheme.typography.titleMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (track) BigButton("←", Modifier.weight(1f)) { lane = (lane - 0.08f).coerceIn(0.05f, 0.8f) }
            if (signs) BigButton("Sinal", Modifier.weight(1f), Color(0xFF22C55E)) {
                when {
                    signal && block == 1 -> singleHits++
                    signal && block == 2 -> dualHits++
                    // A tap with no signal is a false alarm, so tapping non-stop does not catch everything for free.
                    block == 1 -> singleFalse++
                    block == 2 -> dualFalse++
                }
                signal = false
            }
            if (track) BigButton("→", Modifier.weight(1f)) { lane = (lane + 0.08f).coerceIn(0.05f, 0.8f) }
        }
    }
}

private data class SampleFace(val name: String, val job: String, val hint: String, val seed: Int)

private val sampleFaces = listOf(
    SampleFace("Rosa", "florista", "Uma rosa no cabelo.", 1),
    SampleFace("Duarte", "piloto", "Um avião no queixo.", 2),
    SampleFace("Lia", "violinista", "Um arco na sobrancelha.", 3),
    SampleFace("Nuno", "padeiro", "Farinha na barba.", 4),
)

@Composable
internal fun FacesGame(onFinished: (PlayResult) -> Unit) {
    val context = LocalPlatformContext.current
    var useNetwork by remember { mutableStateOf(false) }
    val networkNames = remember { runCatching { NetworkStore(context.filesPath).list().map { it.name }.filter { it.isNotBlank() } }.getOrDefault(emptyList()) }
    var faces by remember { mutableStateOf(sampleFaces) }
    var phase by remember { mutableStateOf("study") }
    var shown by remember { mutableIntStateOf(0) }
    var wait by remember { mutableIntStateOf(if (MindPace.fast) 1 else 15) }
    var ask by remember { mutableIntStateOf(0) }
    var hits by remember { mutableIntStateOf(0) }
    LaunchedEffect(phase) {
        if (phase == "wait") {
            while (wait > 0) {
                MindPace.hold(1000)
                wait--
            }
            phase = "test"
        }
    }
    Column(gamePage().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Rosto e nome", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigButton(if (useNetwork) "Nomes da Rede" else "Nomes de exemplo", Modifier.weight(1f)) {
                if (phase != "study" || shown != 0) return@BigButton
                val next = !useNetwork
                useNetwork = next
                faces = if (next && networkNames.isNotEmpty()) {
                    networkNames.take(4).mapIndexed { index, name -> SampleFace(name, "da tua rede", "Liga o nome a um traço do desenho.", index + 1) }
                } else sampleFaces
            }
        }
        if (useNetwork && networkNames.isEmpty()) Text("Ainda não há pessoas na Rede. Ficam os exemplos.", color = TextSecondary)
        when (phase) {
            "study" -> {
                val face = faces[shown.coerceAtMost(faces.lastIndex)]
                FaceDrawing(face.seed, Modifier.fillMaxWidth().height(140.dp).semantics { contentDescription = "Desenho ${face.seed}" })
                Text(face.name, color = TextPrimary, style = MaterialTheme.typography.headlineMedium)
                Text("${face.job}. ${face.hint}", color = TextSecondary)
                BigButton(if (shown + 1 >= faces.size) "Pausa" else "Seguinte") {
                    if (shown + 1 >= faces.size) phase = "wait" else shown++
                }
            }
            "wait" -> Text("Pausa de $wait s. Não releias os nomes.", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
            else -> {
                // Asked in a new order, so the names cannot be recited in the order they were studied.
                val order = remember(faces) { faces.indices.shuffled() }
                val face = faces[order[ask.coerceIn(0, order.lastIndex)]]
                val choices = remember(ask, faces) {
                    (faces.map { it.name } + "Outro").distinct().shuffled().take(4)
                        .let { if (face.name in it) it else it.dropLast(1) + face.name }
                        .shuffled()
                }
                FaceDrawing(face.seed, Modifier.fillMaxWidth().height(120.dp).semantics { contentDescription = "Desenho ${face.seed}" })
                choices.chunked(2).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { name ->
                            BigButton(name, Modifier.weight(1f)) {
                                if (phase != "test") return@BigButton
                                if (name == face.name) hits++
                                if (ask + 1 >= faces.size) {
                                    phase = "done"
                                    onFinished(PlayResult(hits * 100.0 / faces.size, "$hits/${faces.size}", hits))
                                }
                                else ask++
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun FacesPreview() {
    Column(gamePage().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Rosto e nome", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        Text("Escolhe um traço e liga-o ao nome.", color = TextSecondary)
        FaceDrawing(1, Modifier.fillMaxWidth().height(180.dp))
        Text("Rosa · florista", color = TextPrimary, style = MaterialTheme.typography.headlineSmall)
        Text("Uma rosa no cabelo.", color = TextSecondary)
    }
}

@Composable
private fun FaceDrawing(seed: Int, modifier: Modifier) {
    val tagged = modifier.semantics { contentDescription = "Desenho $seed" }
    val hair = palette[seed % palette.size]
    val eyes = if (seed % 2 == 0) 18f else 10f
    Canvas(tagged.clip(RoundedCornerShape(24.dp)).background(SurfaceHigh)) {
        val c = Offset(size.width / 2f, size.height * 0.58f)
        drawCircle(hair, size.minDimension * 0.34f, Offset(c.x, c.y - size.minDimension * 0.12f))
        drawCircle(Color(0xFFF3D2B3), size.minDimension * 0.28f, c)
        drawCircle(Color(0xFF1A1406), eyes, Offset(c.x - 28f, c.y - 8f))
        drawCircle(Color(0xFF1A1406), eyes, Offset(c.x + 28f, c.y - 8f))
        drawCircle(Color(0xFF1A1406), 8f, Offset(c.x, c.y + 18f))
    }
}

@Composable
internal fun ProspectiveGame(onFinished: (PlayResult) -> Unit, onEngage: () -> Unit = {}, onIntention: (String) -> Unit = {}) {
    var phase by remember { mutableStateOf("plan") }
    var text by remember { mutableStateOf("") }
    var cues by remember { mutableIntStateOf(0) }
    var hits by remember { mutableIntStateOf(0) }
    var alarms by remember { mutableIntStateOf(0) }
    var step by remember { mutableIntStateOf(0) }
    var open by remember { mutableStateOf(true) }
    val total = MindPace.count(12, 3)
    val symbols = remember(total) {
        val at = prospectiveCues(total, Random.Default)
        List(total) { if (it in at) "●" else listOf("▲", "■", "◆").random() }
    }
    Column(gamePage().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Lembrar de fazer", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        when (phase) {
            "plan" -> {
                Text("Se aparecer um círculo, toca em «Cumpri». Imagina o momento.", color = TextSecondary)
                BigButton("Começar a ronda") {
                    onEngage()
                    if (text.isNotBlank()) onIntention(text.trim())
                    phase = "play"
                }
                Text("Na vida real, escreve um se-então e faz o check-in à noite.", color = TextSecondary)
                OutlinedTextField(text, { text = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Se… então…") })
            }
            "play" -> {
                val symbol = symbols[step]
                Text("${step + 1}/${symbols.size}", color = TextSecondary, style = MaterialTheme.typography.labelLarge)
                Text(symbol, color = if (symbol == "●") Color(0xFFF43F5E) else TextPrimary, style = MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().semantics { contentDescription = if (symbol == "●") "Pista" else "Neutro" })
                fun advance(claimed: Boolean) {
                    if (!open) return
                    open = false
                    var seen = cues
                    var got = hits
                    var wrong = alarms
                    if (symbol == "●") {
                        seen++
                        if (claimed) got++
                    } else if (claimed) {
                        wrong++
                    }
                    cues = seen
                    hits = got
                    alarms = wrong
                    if (step + 1 >= symbols.size) {
                        val extra = if (wrong > 0) " · ${plural(wrong, "toque a mais", "toques a mais")}" else ""
                        onFinished(PlayResult(prospectiveScore(got, seen, wrong), "$got/$seen no jogo$extra", got))
                    } else step++
                }
                LaunchedEffect(step) { open = true }
                BigButton("Cumpri") { advance(true) }
                BigButton("Seguinte") { advance(false) }
            }
        }
    }
}

@Composable
internal fun OpenAwarenessGame(onFinished: (PlayResult) -> Unit, onEngage: () -> Unit = {}) {
    var left by remember { mutableIntStateOf(180) }
    var notes by remember { mutableIntStateOf(0) }
    var running by remember { mutableStateOf(false) }
    var ideas by remember { mutableStateOf("") }
    LaunchedEffect(running, left) {
        if (running && left > 0) {
            MindPace.hold(1000)
            left--
        }
    }
    Column(gamePage().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Monitorização aberta", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        Text("Nota o que surge, sem te prenderes. ${left / 60}:${(left % 60).toString().padStart(2, '0')}", color = TextSecondary)
        if (!running) BigButton("Começar 3 min") { onEngage(); running = true }
        if (running && left == 0) Text("Os 3 minutos acabaram. Podes terminar.", color = MindAccent)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Som", "Corpo", "Pensamento").forEach { label ->
                BigButton(label, Modifier.weight(1f)) { if (running) notes++ }
            }
        }
        Text("Usos para um tijolo, se quiseres.", color = TextSecondary)
        OutlinedTextField(ideas, { ideas = it }, modifier = Modifier.fillMaxWidth().height(100.dp))
        BigButton("Terminar") {
            if (!running) {
                onFinished(PlayResult(0.0, "Não começou", 0, skipped = true))
                return@BigButton
            }
            val minutes = (180 - left) / 60.0
            val ideaCount = ideas.lines().count { it.isNotBlank() }
            onFinished(
                PlayResult(
                    minutes,
                    "${ptDecimal(minutes)} min · ${plural(notes, "nota", "notas")} · ${plural(ideaCount, "ideia", "ideias")}",
                    notes,
                ),
            )
        }
    }
}

@Composable
internal fun GratitudeGame(onFinished: (PlayResult) -> Unit, onNote: (String, String, Int, Int) -> Unit, onEngage: () -> Unit = {}) {
    var one by remember { mutableStateOf("") }
    var two by remember { mutableStateOf("") }
    var three by remember { mutableStateOf("") }
    var mood by remember { mutableIntStateOf(3) }
    LaunchedEffect(one, two, three) { if (listOf(one, two, three).any { it.isNotBlank() }) onEngage() }
    Column(gamePage().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Três coisas boas", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        Text("Bem-estar emocional, não treino cognitivo. O texto fica só neste telemóvel.", color = TextSecondary)
        OutlinedTextField(one, { one = it }, modifier = Modifier.fillMaxWidth(), label = { Text("1. O quê e porquê") })
        OutlinedTextField(two, { two = it }, modifier = Modifier.fillMaxWidth(), label = { Text("2. O quê e porquê") })
        OutlinedTextField(three, { three = it }, modifier = Modifier.fillMaxWidth(), label = { Text("3. O quê e porquê") })
        Text("Humor agora: $mood", color = TextSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            (1..5).forEach { value -> BigButton("$value", Modifier.weight(1f)) { mood = value } }
        }
        val written = listOf(one, two, three).filter { it.isNotBlank() }
        if (written.isEmpty()) Text("Escreve pelo menos uma coisa para guardar.", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
        BigButton("Guardar aqui", tint = if (written.isEmpty()) SurfaceHigh else MindAccent) {
            val lines = listOf(one, two, three).filter { it.isNotBlank() }
            if (lines.isEmpty()) return@BigButton
            onNote("gratitude", lines.joinToString("\n"), mood, mood)
            onFinished(PlayResult(1.0, "Humor $mood", mood))
        }
    }
}

@Composable
internal fun WritingGame(onFinished: (PlayResult) -> Unit, onNote: (String, String, Int, Int) -> Unit, onEngage: () -> Unit = {}) {
    var text by remember { mutableStateOf("") }
    var left by remember { mutableIntStateOf(180) }
    var running by remember { mutableStateOf(false) }
    var stress by remember { mutableIntStateOf(3) }
    LaunchedEffect(text, running) { if (running || text.isNotBlank()) onEngage() }
    LaunchedEffect(running, left) {
        if (running && left > 0) {
            MindPace.hold(1000)
            left--
        }
    }
    Column(gamePage().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Escrita expressiva", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        Text("Escreve sem editar. Não vai para o NAS. ${left / 60}:${(left % 60).toString().padStart(2, '0')}", color = TextSecondary)
        OutlinedTextField(text, { text = it }, modifier = Modifier.fillMaxWidth().height(160.dp), label = { Text("O que te preocupa") })
        Text("Stress agora: $stress", color = TextSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            (1..5).forEach { value -> BigButton("$value", Modifier.weight(1f)) { stress = value } }
        }
        if (!running) BigButton("Começar 3 min") { running = true }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigButton("Apagar", Modifier.weight(1f)) {
                val wrote = text.isNotBlank() || running
                text = ""
                onFinished(PlayResult(1.0, "Texto apagado · stress $stress", stress, skipped = !wrote))
            }
            BigButton("Guardar aqui", Modifier.weight(1f), tint = if (text.isBlank()) SurfaceHigh else MindAccent) {
                if (text.isBlank()) return@BigButton
                onNote("expressive-writing", text, stress, stress)
                onFinished(PlayResult(1.0, "Guardado neste telemóvel · stress $stress", stress))
            }
        }
    }
}
