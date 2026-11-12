package com.myself.app.mente

import android.os.SystemClock
import android.os.VibrationEffect
import android.os.Vibrator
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import com.myself.app.ui.theme.SurfaceHigh
import com.myself.app.ui.theme.TextPrimary
import com.myself.app.ui.theme.TextSecondary
import kotlin.random.Random

data class PlayResult(val score: Double, val detail: String, val level: Int)

private val ink = listOf(
    "Vermelho" to Color(0xFFF43F5E),
    "Verde" to Color(0xFF22C55E),
    "Azul" to Color(0xFF4F7CFF),
    "Amarelo" to Color(0xFFFBBF24),
)

@Composable
fun MindGame(
    id: String,
    startLevel: Int,
    places: List<String>,
    cards: List<com.myself.app.mente.RecallCard>,
    breathMinutes: Int,
    onPlaces: (List<String>) -> Unit,
    onCards: (List<RecallCard>) -> Unit,
    onFinished: (PlayResult) -> Unit,
    onNote: (String, String, Int, Int) -> Unit = { _, _, _, _ -> },
    onEngage: () -> Unit = {},
    onIntention: (String) -> Unit = {},
) {
    val manual = id in setOf("campo", "respirar", "schulte", "maos", "loci", "recordar", "prospetiva", "abrir", "gratidao", "escrita")
    androidx.compose.runtime.LaunchedEffect(id) { if (!manual) onEngage() }
    when (id) {
        "campo" -> CampoGame(startLevel, onFinished, onEngage)
        "nback" -> NBackGame(startLevel.coerceAtLeast(1), onFinished)
        "corsi" -> CorsiGame(startLevel.coerceAtLeast(3), onFinished)
        "stroop" -> StroopGame(startLevel, onFinished)
        "gono" -> GoNoGoGame(startLevel, onFinished)
        "troca" -> TrocaGame(onFinished)
        "rotacao" -> RotacaoGame(onFinished)
        "loci" -> LociGame(places, onPlaces, onFinished, onEngage)
        "recordar" -> RecordarGame(cards, onCards, onFinished, onEngage)
        "respirar" -> RespirarGame(breathMinutes, onFinished, onEngage)
        "schulte" -> SchulteGame(startLevel.coerceIn(0, 2), onFinished, onEngage)
        "maos" -> MaosGame(startLevel.coerceIn(40, 90), onFinished, onEngage)
        "contas" -> ContasGame(startLevel.coerceIn(0, 2), onFinished)
        "mot" -> MotGame(startLevel.coerceAtLeast(2), onFinished)
        "mudanca" -> MudancaGame(startLevel.coerceIn(3, 8), onFinished)
        "span" -> SpanGame(startLevel.coerceIn(3, 6), onFinished)
        "raciocinio" -> RaciocinioGame(startLevel, onFinished)
        "multi" -> MultiGame(onFinished)
        "rostos" -> RostosGame(onFinished)
        "prospetiva" -> ProspetivaGame(onFinished, onEngage, onIntention)
        "abrir" -> AbrirGame(onFinished, onEngage)
        "gratidao" -> GratidaoGame(onFinished, onNote, onEngage)
        "escrita" -> EscritaGame(onFinished, onNote, onEngage)
        else -> Text("Exercício em falta.", color = TextPrimary)
    }
}

@Composable
private fun CampoGame(startMs: Int, onFinished: (PlayResult) -> Unit, onEngage: () -> Unit) {
    val trials = MentePace.count(12, 2)
    var index by remember { mutableIntStateOf(0) }
    var ms by remember { mutableIntStateOf(if (startMs <= 0) 500 else startMs.coerceIn(17, 500)) }
    var streak by remember { mutableIntStateOf(0) }
    var hits by remember { mutableIntStateOf(0) }
    var best by remember { mutableIntStateOf(ms) }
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
        val faster = ok && streak + 1 >= 2
        ms = if (faster) (ms * 0.85f).toInt().coerceAtLeast(17) else if (!ok) (ms * 1.2f).toInt().coerceAtMost(500) else ms
        streak = if (ok && !faster) streak + 1 else 0
        if (ok) hits++
        if (ms < best) best = ms
        val next = index + 1
        if (next >= trials) onFinished(PlayResult(best.toDouble(), "$hits/$trials · limiar $best ms", best))
        else {
            index = next
            deal()
        }
    }
    LaunchedEffect(phase, index) {
        if (phase == "flash") {
            MentePace.hold(ms.toLong())
            phase = "center"
        }
    }
    Column(gamePage().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Campo visual", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        Text("Centro e estrela. ${index + 1}/$trials · $ms ms", color = TextSecondary)
        when (phase) {
            "ready" -> BigButton("Começar") { onEngage(); deal() }
            "flash" -> Box(Modifier.fillMaxWidth().height(280.dp)) {
                Text(
                    if (vehicle == 0) "Carro" else "Camião",
                    color = TextPrimary,
                    style = MaterialTheme.typography.headlineMedium,
                    modifier = Modifier.align(Alignment.Center).semantics { contentDescription = if (vehicle == 0) "Centro Carro" else "Centro Camião" },
                )
                Text("★", color = Color(0xFFFBBF24), modifier = Modifier.align(ringSlot(slot)).semantics { contentDescription = "Estrela ${slot + 1}" })
            }
            "center" -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) {
                    BigButton("Carro") {
                        centerOk = vehicle == 0
                        phase = "where"
                    }
                }
                Box(Modifier.weight(1f)) {
                    BigButton("Camião") {
                        centerOk = vehicle == 1
                        phase = "where"
                    }
                }
            }
            else -> {
                Text(if (centerOk) "Onde estava a estrela?" else "O centro falhou. Onde estava a estrela?", color = TextSecondary)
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
    val total = MentePace.count(16, 4)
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
            onFinished(PlayResult(next.toDouble(), "N $n · $pct % · d' aproximado ${hits - (answered - hits)}", next))
        } else index++
    }
    Column(gamePage().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("N-back · N = $n", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        Text("Igual à letra e à casa de há $n passos.", color = TextSecondary)
        Grid(3) { cell ->
            val on = cells[index] == cell
            Box(
                Modifier.aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(if (on) Color(0xFF8B5CF6) else SurfaceHigh)
                    .then(if (on) Modifier.semantics { contentDescription = "Casa ${cell + 1} ${letters[index]}" } else Modifier),
                contentAlignment = Alignment.Center,
            ) { if (on) Text(letters[index].toString(), color = Color.White, style = MaterialTheme.typography.headlineMedium) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigButton("Diferente", Modifier.weight(1f)) { answer(false) }
            BigButton("Igual", Modifier.weight(1f)) { answer(true) }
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
    val rounds = MentePace.count(6, 1)
    LaunchedEffect(round) {
        showing = true
        input = emptyList()
        play = -1
        open = false
        for (step in sequence.indices) {
            play = step
            MentePace.hold(500)
        }
        MentePace.hold(200)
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
        if (ok) best = maxOf(best, span)
        val pair = stair(span, streak, ok, 2, 7)
        streak = pair.second
        if (round + 1 >= rounds) onFinished(PlayResult(best.toDouble(), "Span $best", pair.first))
        else restart(pair.first)
    }
    Column(gamePage().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(
            if (showing) "Vê a sequência" else "Repete a sequência",
            color = TextPrimary,
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier.semantics { contentDescription = "Sequência ${sequence.joinToString(",") { (it + 1).toString() }}" },
        )
        Text("Span $span · melhor $best", color = TextSecondary)
        Grid(3) { cell ->
            val lit = showing && play in sequence.indices && sequence[play] == cell
            Box(
                Modifier
                    .aspectRatio(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (lit) Color(0xFF4F7CFF) else SurfaceHigh)
                    .clickable(enabled = !showing) { tap(cell) }
                    .semantics { contentDescription = "Casa ${cell + 1}" },
                contentAlignment = Alignment.Center,
            ) {
                Text("${cell + 1}", color = Color.White, style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@Composable
private fun StroopGame(startLimit: Int, onFinished: (PlayResult) -> Unit) {
    val total = MentePace.count(20, 2)
    var index by remember { mutableIntStateOf(0) }
    var limit by remember { mutableIntStateOf(if (startLimit in 800..2000) startLimit else 2000) }
    var streak by remember { mutableIntStateOf(0) }
    var correct by remember { mutableIntStateOf(0) }
    var congruentRt by remember { mutableStateOf(listOf<Long>()) }
    var incongruentRt by remember { mutableStateOf(listOf<Long>()) }
    var word by remember { mutableIntStateOf(0) }
    var color by remember { mutableIntStateOf(1) }
    var started by remember { mutableLongStateOf(SystemClock.uptimeMillis()) }
    var open by remember { mutableStateOf(true) }
    fun deal() {
        word = Random.nextInt(4)
        color = if (Random.nextBoolean()) word else (word + Random.nextInt(1, 4)) % 4
        started = SystemClock.uptimeMillis()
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
            limit = (limit * 1.1f).toInt().coerceAtMost(2000)
        }
        if (index + 1 >= total) {
            val effect = avg(incongruentRt) - avg(congruentRt)
            onFinished(PlayResult(effect, "$correct/$total · efeito ${effect.toInt()} ms", limit))
        } else index++
    }
    LaunchedEffect(index) { deal() }
    LaunchedEffect(index, limit) {
        val token = index
        MentePace.hold(limit.toLong())
        if (token == index) advance(false, limit.toLong())
    }
    Column(gamePage().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Stroop", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        Text("Toca na cor da tinta, não na palavra. ${index + 1}/$total", color = TextSecondary)
        Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
            Text(
                ink[word].first.uppercase(),
                color = ink[color].second,
                style = MaterialTheme.typography.displaySmall,
                modifier = Modifier.semantics { contentDescription = "Tinta ${ink[color].first}" },
            )
        }
        ink.chunked(2).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (name, tint) ->
                    BigButton(name, Modifier.weight(1f), tint) {
                        advance(stroopIsInk(name, ink[color].first), SystemClock.uptimeMillis() - started)
                    }
                }
            }
        }
    }
}

@Composable
private fun GoNoGoGame(startGap: Int, onFinished: (PlayResult) -> Unit) {
    val total = MentePace.count(24, 4)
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
        MentePace.hold(gap.toLong())
        if (done) return@LaunchedEffect
        if (!locked && go) misses++
        if (index + 1 >= total) {
            done = true
            onFinished(PlayResult(commissions.toDouble(), "Erros no vermelho $commissions · falhas no verde $misses · certos $hits/$gos", gap))
        } else {
            val trialOk = if (go) locked else !locked
            gap = (if (trialOk) gap - 40 else gap + 40).coerceIn(450, 1000)
            index++
        }
    }
    Column(gamePage().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Go / No-Go", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        Text("Toca no verde. Não toques no vermelho.", color = TextSecondary)
        BigButton(if (go) "Toca" else "Para", Modifier.fillMaxWidth().height(160.dp), if (go) Color(0xFF22C55E) else Color(0xFFF43F5E)) {
            if (locked) return@BigButton
            locked = true
            if (go) hits++ else commissions++
        }
    }
}

@Composable
private fun TrocaGame(onFinished: (PlayResult) -> Unit) {
    val total = MentePace.count(20, 3)
    var index by remember { mutableIntStateOf(0) }
    var parity by remember { mutableStateOf(true) }
    var number by remember { mutableIntStateOf(2) }
    var lastParity by remember { mutableStateOf<Boolean?>(null) }
    var switchRt by remember { mutableStateOf(listOf<Long>()) }
    var repeatRt by remember { mutableStateOf(listOf<Long>()) }
    var correct by remember { mutableIntStateOf(0) }
    var started by remember { mutableLongStateOf(SystemClock.uptimeMillis()) }
    var open by remember { mutableStateOf(true) }
    fun deal() {
        val switch = index > 0 && index % 3 == 0
        parity = if (switch) !parity else parity
        number = listOf(1, 2, 3, 4, 6, 7, 8, 9).random()
        started = SystemClock.uptimeMillis()
        open = true
    }
    LaunchedEffect(index) { deal() }
    Column(gamePage().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(if (parity) "Par ou ímpar?" else "Maior ou menor que 5?", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        Box(
            Modifier.fillMaxWidth().height(140.dp).clip(RoundedCornerShape(24.dp)).background(if (parity) Color(0xFF24345C) else Color(0xFF3A2A12)),
            contentAlignment = Alignment.Center,
        ) { Text("$number", color = TextPrimary, style = MaterialTheme.typography.displaySmall, modifier = Modifier.semantics { contentDescription = "Número $number" }) }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val left = if (parity) "Par" else "≤ 4"
            val right = if (parity) "Ímpar" else "≥ 6"
            listOf(left to true, right to false).forEach { (label, isLeft) ->
                BigButton(label, Modifier.weight(1f)) {
                    if (!open) return@BigButton
                    open = false
                    val rt = SystemClock.uptimeMillis() - started
                    val leftCorrect = if (parity) number % 2 == 0 else number < 5
                    val ok = isLeft == leftCorrect
                    if (ok) correct++
                    if (lastParity != null && lastParity != parity) switchRt = switchRt + rt else if (lastParity != null) repeatRt = repeatRt + rt
                    lastParity = parity
                    if (index + 1 >= total) {
                        val cost = avg(switchRt) - avg(repeatRt)
                        onFinished(PlayResult(cost, "$correct/$total · custo ${cost.toInt()} ms", correct))
                    } else index++
                }
            }
        }
    }
}

@Composable
private fun RotacaoGame(onFinished: (PlayResult) -> Unit) {
    val shapes = listOf(
        listOf(0 to 0, 1 to 0, 2 to 0, 2 to 1),
        listOf(0 to 0, 1 to 0, 1 to 1, 2 to 1),
        listOf(0 to 1, 1 to 0, 1 to 1, 1 to 2),
        listOf(0 to 0, 0 to 1, 1 to 1, 2 to 1),
    )
    val total = MentePace.count(12, 2)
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
        Text("Rotação mental", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        Text(
            "São a mesma figura ou um espelho?",
            color = TextSecondary,
            modifier = Modifier.semantics { contentDescription = if (mirror) "Resposta Espelho" else "Resposta Iguais" },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ShapeView(shape, Modifier.weight(1f))
            ShapeView(other, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigButton("Iguais", Modifier.weight(1f)) { choose(false) }
            BigButton("Espelho", Modifier.weight(1f)) { choose(true) }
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
                Color(0xFF8B5CF6),
                topLeft = androidx.compose.ui.geometry.Offset(ox + x * cell, oy + y * cell),
                size = androidx.compose.ui.geometry.Size(cell * 0.86f, cell * 0.86f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(12f, 12f),
            )
        }
    }
}

private val LOCI_WORDS = listOf(
    "chave", "barco", "mel", "ponte", "tigre", "livro", "nuvem", "copo", "violino", "escada",
    "limão", "mapa", "tambor", "rosa", "comboio", "anel", "farol", "peixe", "lanterna", "cadeira",
)

@Composable
private fun LociGame(places: List<String>, onPlaces: (List<String>) -> Unit, onFinished: (PlayResult) -> Unit, onEngage: () -> Unit) {
    var draft by remember { mutableStateOf(places.joinToString("\n")) }
    var phase by remember { mutableStateOf(if (places.size >= 3) "show" else "setup") }
    LaunchedEffect(phase) { if (phase != "setup") onEngage() }
    val count = places.size.coerceAtLeast(3).coerceAtMost(8)
    val words = remember(places.joinToString("|")) { LOCI_WORDS.shuffled().take(count) }
    var shown by remember { mutableIntStateOf(0) }
    var answer by remember { mutableStateOf("") }
    LaunchedEffect(phase) {
        if (phase == "show") {
            var index = shown
            while (index < words.size) {
                MentePace.hold(2500)
                index++
                shown = index
            }
            phase = "wait"
        } else if (phase == "wait") {
            MentePace.hold(20000)
            phase = "recall"
        }
    }
    Column(gamePage().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Palácio da memória", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        when (phase) {
            "setup" -> {
                Text("Escreve pelo menos 3 sítios de um caminho que conheças, um por linha.", color = TextSecondary)
                OutlinedTextField(draft, { draft = it }, modifier = Modifier.fillMaxWidth().height(180.dp), label = { Text("Sítios") })
                BigButton("Guardar sítios") {
                    val parsed = draft.lines().map { it.trim() }.filter { it.isNotEmpty() }.distinct().take(10)
                    if (parsed.size >= 3) {
                        onEngage()
                        onPlaces(parsed)
                        phase = "show"
                    }
                }
                TextButton(onClick = { onFinished(PlayResult(0.0, "Sem palácio hoje", places.size)) }) { Text("Agora não") }
            }
            "show" -> {
                val word = words.getOrElse(shown.coerceAtMost(words.lastIndex)) { "" }
                Text("Põe esta palavra no sítio ${shown.coerceAtMost(words.lastIndex) + 1}.", color = TextSecondary)
                Text(
                    word,
                    color = TextPrimary,
                    style = MaterialTheme.typography.displaySmall,
                    modifier = Modifier.semantics { contentDescription = "Palavra $word" },
                )
                Text(places.getOrElse(shown.coerceAtMost(places.lastIndex)) { "" }, color = TextSecondary)
            }
            "wait" -> Text("Pausa de 20 segundos. Não releias a lista.", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
            else -> {
                Text("Escreve as palavras pela ordem, uma por linha.", color = TextSecondary)
                OutlinedTextField(answer, { answer = it }, modifier = Modifier.fillMaxWidth().height(160.dp))
                BigButton("Corrigir") {
                    val got = answer.lines().map { it.trim().lowercase() }
                    val hits = words.indices.count { words[it].lowercase() == got.getOrNull(it) }
                    onFinished(PlayResult(hits.toDouble(), "$hits/${words.size} por ordem", hits))
                }
            }
        }
    }
}

@Composable
private fun RecordarGame(cards: List<RecallCard>, onCards: (List<RecallCard>) -> Unit, onFinished: (PlayResult) -> Unit, onEngage: () -> Unit) {
    val today = remember { java.time.LocalDate.now().toString() }
    val due = remember { cards.filter { it.due <= today } }
    var queue by remember { mutableStateOf(due.map { it.id }) }
    var index by remember { mutableIntStateOf(0) }
    var typed by remember { mutableStateOf("") }
    var hits by remember { mutableIntStateOf(0) }
    var prompt by remember { mutableStateOf("") }
    var answer by remember { mutableStateOf("") }
    var adding by remember { mutableStateOf(due.isEmpty()) }
    var checking by remember { mutableStateOf(false) }
    LaunchedEffect(index) { checking = false }
    if (adding) {
        Column(gamePage().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Novo cartão", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
            Text("A app vai perguntar, não mostrar a resposta.", color = TextSecondary)
            OutlinedTextField(prompt, { prompt = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Pista") })
            OutlinedTextField(answer, { answer = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Resposta") })
            BigButton("Guardar cartão") {
                if (prompt.isBlank() || answer.isBlank()) return@BigButton
                val id = java.util.UUID.randomUUID().toString()
                onCards(cards + RecallCard(id, prompt.trim(), answer.trim(), 0, today))
                queue = queue + id
                adding = false
                prompt = ""
                answer = ""
            }
            TextButton(onClick = { onFinished(PlayResult(0.0, "Sem cartões hoje", 0)) }) { Text("Agora não") }
        }
        return
    }
    val card = cards.firstOrNull { it.id == queue.getOrNull(index) }
    LaunchedEffect(card?.id) { if (card != null) onEngage() }
    Column(gamePage().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Lembra-te", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        if (card == null) {
            Text(if (hits == 0 && index == 0) "Não há cartões para hoje." else "Feito.", color = TextSecondary)
            BigButton("Terminar") {
                val pct = if (index == 0) 0.0 else hits * 100.0 / index
                onFinished(PlayResult(pct, "$hits/$index", hits))
            }
            TextButton(onClick = { adding = true }) { Text("Adicionar cartão") }
        } else {
            Text(card.prompt, color = TextPrimary, style = MaterialTheme.typography.headlineSmall)
            OutlinedTextField(typed, { typed = it }, modifier = Modifier.fillMaxWidth(), label = { Text("Resposta") })
            BigButton("Verificar") {
                if (checking) return@BigButton
                checking = true
                val ok = typed.trim().equals(card.answer, ignoreCase = true)
                if (ok) hits++
                val gap = if (ok) RECALL_GAPS[(card.intervalIndex + 1).coerceAtMost(RECALL_GAPS.lastIndex)] else RECALL_GAPS[0]
                val dueDate = java.time.LocalDate.now().plusDays(gap.toLong()).toString()
                val updated = card.copy(intervalIndex = if (ok) (card.intervalIndex + 1).coerceAtMost(3) else 0, due = dueDate)
                onCards(cards.map { if (it.id == card.id) updated else it })
                typed = ""
                index++
            }
        }
    }
}

@Composable
private fun RespirarGame(minutes: Int, onFinished: (PlayResult) -> Unit, onEngage: () -> Unit) {
    var left by remember { mutableIntStateOf(if (MentePace.fast) 1 else minutes * 60) }
    var lapses by remember { mutableIntStateOf(0) }
    var running by remember { mutableStateOf(false) }
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        var remaining = left
        while (remaining > 0) {
            MentePace.hold(1000)
            remaining--
            left = remaining
        }
        onFinished(PlayResult(minutes.toDouble(), "$minutes min · $lapses distrações notadas", minutes))
    }
    val phase = ((minutes * 60 - left) / 4) % 2 == 0
    Column(gamePage().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Respiração focada", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        Text(if (phase) "Inspira" else "Expira", color = TextSecondary)
        Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) {
            Box(Modifier.fillMaxWidth(if (phase) 0.55f else 0.35f).aspectRatio(1f).clip(CircleShape).background(Color(0xFF8B5CF6)))
        }
        Text("${left / 60}:${(left % 60).toString().padStart(2, '0')}", color = TextPrimary, style = MaterialTheme.typography.displaySmall)
        if (!running) BigButton("Começar $minutes min") { onEngage(); running = true }
        else BigButton("Distraí-me") { lapses++ }
    }
}

@Composable
private fun SchulteGame(startLevel: Int, onFinished: (PlayResult) -> Unit, onEngage: () -> Unit) {
    val size = listOf(3, 5, 6)[startLevel.coerceIn(0, 2)]
    val grids = MentePace.count(3, 1)
    val cellHeight = if (size >= 6) 40.dp else if (size == 5) 48.dp else 64.dp
    var grid by remember { mutableIntStateOf(0) }
    var cells by remember { mutableStateOf((1..size * size).shuffled()) }
    var next by remember { mutableIntStateOf(1) }
    var errors by remember { mutableIntStateOf(0) }
    var started by remember { mutableLongStateOf(0L) }
    var times by remember { mutableStateOf(listOf<Double>()) }
    Column(gamePage().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Schulte ${size}×$size", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        Text("Toca por ordem, do 1 ao ${size * size}. Grelha ${grid + 1}/$grids", color = TextSecondary)
        Grid(size) { index ->
            val value = cells[index]
            BigButton("$value", Modifier.height(cellHeight)) {
                if (!schulteHit(value, next)) {
                    errors++
                    return@BigButton
                }
                if (started == 0L) {
                    onEngage()
                    started = SystemClock.uptimeMillis()
                }
                next++
                    if (next > size * size) {
                        val seconds = (SystemClock.uptimeMillis() - started) / 1000.0
                        times = times + seconds
                        if (grid + 1 >= grids) {
                            val mean = times.average()
                            val level = if (errors == 0 && mean < listOf(12, 40, 70)[startLevel]) (startLevel + 1).coerceAtMost(2) else startLevel
                            val erros = if (errors == 1) "1 erro" else "$errors erros"
                            onFinished(PlayResult(mean, "${String.format(java.util.Locale.US, "%.1f", mean)} s · $erros", level))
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
        Text("Toca por ordem, do 1 ao 25.", color = TextSecondary)
        Grid(5) { index -> BigButton("${cells[index]}") {} }
    }
}

@Composable
fun StroopPreview() {
    Column(gamePage().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("Stroop", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        Text("Toca na cor da tinta, não na palavra.", color = TextSecondary)
        Box(Modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
            Text("VERDE", color = Color(0xFFF43F5E), style = MaterialTheme.typography.displaySmall)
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
        Text("Igual à letra e à casa de há 2 passos.", color = TextSecondary)
        Grid(3) { cell ->
            Box(
                Modifier.aspectRatio(1f).clip(RoundedCornerShape(12.dp)).background(if (cell == 4) Color(0xFF8B5CF6) else SurfaceHigh),
                contentAlignment = Alignment.Center,
            ) { if (cell == 4) Text("K", color = Color.White, style = MaterialTheme.typography.headlineMedium) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigButton("Diferente", Modifier.weight(1f)) {}
            BigButton("Igual", Modifier.weight(1f)) {}
        }
    }
}

@Composable
private fun MaosGame(startBpm: Int, onFinished: (PlayResult) -> Unit, onEngage: () -> Unit) {
    val context = LocalContext.current
    var bpm by remember { mutableIntStateOf(startBpm.coerceIn(40, 90)) }
    var beat by remember { mutableIntStateOf(0) }
    var running by remember { mutableStateOf(false) }
    var ask by remember { mutableStateOf(false) }
    var good by remember { mutableIntStateOf(0) }
    var best by remember { mutableIntStateOf(bpm) }
    val leftPeace = beat % 2 == 0
    val batch = if (MentePace.fast) 2 else 10
    val goal = if (MentePace.fast) 2 else 4
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        var count = beat
        while (true) {
            if (ask) {
                snapshotFlow { ask }.first { !it }
                continue
            }
            MentePace.hold(60_000L / bpm)
            val vibrator = context.getSystemService(Vibrator::class.java)
            if (!MentePace.fast) vibrator?.vibrate(VibrationEffect.createOneShot(25, VibrationEffect.DEFAULT_AMPLITUDE))
            count++
            beat = count
            if (count % batch == 0) ask = true
        }
    }
    Column(gamePage().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Text("Paz e polegar", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        Text("Troca as mãos ao sinal. $bpm bpm.", color = TextSecondary, textAlign = TextAlign.Center)
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Text(if (leftPeace) "✌️" else "👍", style = MaterialTheme.typography.displaySmall)
            Text(if (leftPeace) "👍" else "✌️", style = MaterialTheme.typography.displaySmall)
        }
        Text("Esquerda · direita", color = TextSecondary)
        if (!running) BigButton("Começar") { onEngage(); running = true }
        if (ask) {
            Text("Estas $batch trocas correram bem?", color = TextPrimary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                BigButton("Sim", Modifier.weight(1f)) {
                    good++
                    if (good >= 2) bpm = (bpm + 10).coerceAtMost(90)
                    if (bpm > best) best = bpm
                    ask = false
                    beat++
                    if (good >= goal) onFinished(PlayResult(best.toDouble(), "$bpm bpm", bpm))
                }
                BigButton("Não", Modifier.weight(1f)) {
                    good = 0
                    bpm = (bpm - 10).coerceAtLeast(40)
                    ask = false
                    beat++
                }
            }
        }
    }
}

@Composable
private fun ContasGame(level: Int, onFinished: (PlayResult) -> Unit) {
    var left by remember { mutableIntStateOf(if (MentePace.fast) 1 else 60) }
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
            else -> { prompt = "10 % de ${a * 10}"; expected = a }
        }
        typed = ""
    }
    LaunchedEffect(Unit) { deal() }
    LaunchedEffect(left) {
        if (left > 0) {
            MentePace.hold(1000)
            left--
            if (left == 0) {
                val budget = if (MentePace.fast) 1 else 60
                val perMinute = hits * 60 / budget
                val next = when {
                    perMinute >= 12 -> (level + 1).coerceAtMost(2)
                    hits == 0 -> (level - 1).coerceAtLeast(0)
                    else -> level
                }
                onFinished(PlayResult(hits.toDouble(), "$hits certas num minuto", next))
            }
        }
    }
    Column(gamePage().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("Cálculo mental · ${left}s", color = TextPrimary, style = MaterialTheme.typography.titleLarge)
        Text(prompt, color = TextPrimary, style = MaterialTheme.typography.displaySmall, modifier = Modifier.semantics { contentDescription = "Conta $prompt" })
        Text(typed.ifBlank { "—" }, color = TextSecondary, style = MaterialTheme.typography.headlineMedium)
        for (row in 0 until 3) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (col in 1..3) {
                    val n = row * 3 + col
                    BigButton("$n", Modifier.weight(1f)) { typed += n }
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BigButton("0", Modifier.weight(1f)) { typed += "0" }
            BigButton("Apagar", Modifier.weight(1f)) { typed = typed.dropLast(1) }
            BigButton("Ok", Modifier.weight(1f)) {
                if (typed.toIntOrNull() == expected) hits++
                deal()
            }
        }
    }
}

@Composable
private fun Grid(size: Int, cell: @Composable (Int) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
internal fun BigButton(label: String, modifier: Modifier = Modifier, tint: Color = Color(0xFF24345C), onClick: () -> Unit) {
    androidx.compose.material3.Surface(
        onClick = {
            onClick()
            androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        },
        modifier = modifier.fillMaxWidth().height(64.dp).testTag(label),
        shape = RoundedCornerShape(18.dp),
        color = tint,
    ) {
        Box(Modifier.fillMaxWidth().padding(vertical = 14.dp), contentAlignment = Alignment.Center) {
            Text(label, color = if (tint == Color(0xFFFBBF24)) Color(0xFF1A1406) else Color.White, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center, modifier = Modifier.testTag(label))
        }
    }
}

private fun avg(values: List<Long>): Double = if (values.isEmpty()) 0.0 else values.average()
