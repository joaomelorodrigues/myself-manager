package com.myself.app.mind

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myself.app.platform.formatFixed
import com.myself.app.ui.theme.BodyStart
import com.myself.app.ui.theme.GlowButton
import com.myself.app.ui.theme.Hairline
import com.myself.app.ui.theme.HeartStart
import com.myself.app.ui.theme.Ink
import com.myself.app.ui.theme.Lilac
import com.myself.app.ui.theme.Lime
import com.myself.app.ui.theme.SurfaceHigh
import com.myself.app.ui.theme.SurfaceLow
import com.myself.app.ui.theme.TextPrimary
import com.myself.app.ui.theme.TextSecondary
import com.myself.app.ui.theme.TextTertiary
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.random.Random
import kotlin.time.TimeSource

/*
 * The five games. Each one is a small round loop (stateful) over a board drawn by a stateless
 * composable, so previews and screenshots can show any moment of a game.
 * Waits go through MindPace.hold: they pause with Mind and tests step through them.
 */

internal enum class Step { SHOW, BUILD, REVEAL, NEXT }

private const val RAIN_ASK_MS = 8000L

// ---------------------------------------------------------------------------------------------
// True colour
// ---------------------------------------------------------------------------------------------

@Composable
internal fun TonePlay(session: GameSession) {
    var round by remember { mutableStateOf(toneRound(session.run.level, session.random)) }
    var turn by remember { mutableIntStateOf(0) }
    var step by remember { mutableStateOf(Step.SHOW) }
    var guess by remember { mutableStateOf(round.start) }
    fun advance() {
        if (step != Step.REVEAL) return
        session.clearFeedback()
        if (session.run.over) {
            step = Step.NEXT
            session.finish()
        } else {
            // Straight into the next round's first step: the new round is never drawn as a reveal.
            round = toneRound(session.run.level, session.random)
            guess = round.start
            step = Step.SHOW
            turn++
        }
    }
    LaunchedEffect(turn) {
        step = Step.SHOW
        MindPace.hold(round.memorizeMs)
        guess = round.start
        step = Step.BUILD
    }
    LaunchedEffect(step) {
        if (step == Step.REVEAL) {
            MindPace.hold(2200)
            advance()
        }
    }
    ToneBoard(
        round = round,
        guess = guess,
        step = step,
        feedback = session.feedback,
        turn = turn,
        onGuess = { if (step == Step.BUILD) guess = it },
        onConfirm = {
            if (step == Step.BUILD) {
                val accuracy = colourAccuracy(round.target, guess)
                step = Step.REVEAL
                session.scoreAccuracy(accuracy, "ΔE ${oneDecimal(deltaE(round.target, guess))}", Recap.Colour(round.target, guess, accuracy))
            }
        },
        onContinue = { advance() },
    )
}

@Composable
internal fun ToneBoard(
    round: ToneRound,
    guess: Hsv,
    step: Step,
    feedback: Feedback?,
    turn: Int,
    onGuess: (Hsv) -> Unit,
    onConfirm: () -> Unit,
    onContinue: () -> Unit,
) {
    Column(gamePage(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (step == Step.SHOW) DrainBar(turn, round.memorizeMs, running = true, accent = Lilac) else Gap(8.dp)
        PromptSlot(
            when (step) {
                Step.SHOW -> "Memorise this colour."
                Step.BUILD -> when (round.dials.size) {
                    1 -> "Make the colour again: only the hue changes."
                    2 -> "Make the colour again: hue and intensity."
                    else -> "Make the colour again: hue, intensity and brightness."
                }
                else -> ""
            },
            feedback,
        )
        val showing = step == Step.SHOW
        val pop = remember(turn, showing) { Animatable(0.55f) }
        LaunchedEffect(turn, showing) { pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMediumLow)) }
        Box(
            Modifier.fillMaxWidth().height(216.dp).semantics {
                mindAnswer = "${formatFixed(round.target.h, 2)};${formatFixed(round.target.s, 3)};${formatFixed(round.target.v, 3)}"
            },
            contentAlignment = Alignment.Center,
        ) {
            val target = round.target.toColor()
            val mine = guess.toColor()
            val swatch = Modifier.size(196.dp).graphicsLayer {
                scaleX = pop.value
                scaleY = pop.value
            }
            when (step) {
                Step.SHOW -> Box(
                    swatch.shadow(28.dp, CircleShape, ambientColor = target, spotColor = target).clip(CircleShape).background(target)
                        .semantics { contentDescription = "Colour to memorise" },
                )
                Step.BUILD -> Box(
                    swatch.shadow(28.dp, CircleShape, ambientColor = mine, spotColor = mine).clip(CircleShape).background(mine)
                        .border(3.dp, Color.White.copy(alpha = 0.12f), CircleShape)
                        .semantics { contentDescription = "Your colour" },
                )
                else -> Box(swatch, contentAlignment = Alignment.Center) {
                    SplitSwatch(target, mine, Modifier.fillMaxSize())
                    Row(Modifier.fillMaxWidth()) {
                        Text("Target", color = onTint(target), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                        Text("Yours", color = onTint(mine), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center, modifier = Modifier.weight(1f))
                    }
                }
            }
        }
        when (step) {
            Step.BUILD -> {
                round.dials.forEach { dial ->
                    when (dial) {
                        Dial.HUE -> ColourSlider("Hue", guess.h / 360f, hueTrack(guess), mine(guess), { onGuess(guess.copy(h = (it * 360f).coerceAtMost(359.9f))) })
                        Dial.SAT -> ColourSlider("Intensity", guess.s, satTrack(guess), mine(guess), { onGuess(guess.copy(s = it)) })
                        Dial.VAL -> ColourSlider("Brightness", guess.v, valTrack(guess), mine(guess), { onGuess(guess.copy(v = it)) })
                    }
                }
                GlowButton(onClick = onConfirm, modifier = Modifier.fillMaxWidth().height(56.dp).testTag("Confirm")) {
                    Text("Confirm", style = MaterialTheme.typography.titleMedium)
                }
            }
            Step.REVEAL -> ContinueHint(onContinue)
            else -> Unit
        }
    }
}

private fun mine(guess: Hsv): Color = guess.toColor()

// ---------------------------------------------------------------------------------------------
// Odd one out
// ---------------------------------------------------------------------------------------------

@Composable
internal fun OddOneOutPlay(session: GameSession) {
    var board by remember { mutableStateOf(oddOneOutBoard(session.run.level, session.random)) }
    var turn by remember { mutableIntStateOf(0) }
    var step by remember { mutableStateOf(Step.BUILD) }
    var picked by remember { mutableStateOf<Int?>(null) }
    var started by remember { mutableStateOf(TimeSource.Monotonic.markNow()) }
    fun advance() {
        if (step != Step.REVEAL) return
        session.clearFeedback()
        if (session.run.over) {
            step = Step.NEXT
            session.finish()
        } else {
            board = oddOneOutBoard(session.run.level, session.random)
            picked = null
            started = TimeSource.Monotonic.markNow()
            step = Step.BUILD
            turn++
        }
    }
    LaunchedEffect(turn) {
        val mine = turn
        step = Step.BUILD
        started = TimeSource.Monotonic.markNow()
        MindPace.hold(board.seconds * 1000L)
        // Only this round's timer may end this round, even if the next round started in the same instant.
        if (step == Step.BUILD && turn == mine) {
            step = Step.REVEAL
            session.miss(missVerdict(Miss.TIMEOUT), "It was the ringed one.")
        }
    }
    LaunchedEffect(step) {
        if (step == Step.REVEAL) {
            MindPace.hold(if (session.lastHit) 700 else 1600)
            advance()
        }
    }
    OddOneOutBoardView(board, step, picked, session.feedback, session.shake, turn) { index ->
        if (step != Step.BUILD) return@OddOneOutBoardView
        picked = index
        step = Step.REVEAL
        val left = (1f - started.elapsedNow().inWholeMilliseconds / (board.seconds * 1000f)).coerceIn(0f, 1f)
        if (index == board.oddIndex) {
            session.hit(oddOneOutPoints(board.level, left), hitVerdict(left, session.run.streak + 1, session.run.played), "ΔE ${oneDecimal(board.deltaE)}")
        } else {
            session.miss(missVerdict(Miss.WRONG), "It was the ringed one.")
        }
    }
}

@Composable
internal fun OddOneOutBoardView(
    board: OddOneOutBoard,
    step: Step,
    picked: Int?,
    feedback: Feedback?,
    shake: Int,
    turn: Int,
    onTap: (Int) -> Unit,
) {
    Column(gamePage(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DrainBar(turn, board.seconds * 1000L, running = step == Step.BUILD, accent = Lime)
        PromptSlot(if (step == Step.BUILD) "Tap the square that is different." else "", feedback)
        BoxWithConstraints(Modifier.fillMaxWidth().wiggle(shake).semantics { mindAnswer = "${board.oddIndex + 1}" }) {
            val side = board.side
            val gap = if (side >= 5) 6.dp else 8.dp
            val tile = (maxWidth - gap * (side - 1)) / side
            Column(verticalArrangement = Arrangement.spacedBy(gap)) {
                repeat(side) { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(gap)) {
                        repeat(side) { col ->
                            val index = row * side + col
                            val odd = index == board.oddIndex
                            key(turn, index) {
                                OddOneOutTile(
                                    index = index,
                                    colour = (if (odd) board.odd else board.base).toColor(),
                                    size = tile,
                                    stagger = row + col,
                                    odd = odd,
                                    reveal = step == Step.REVEAL || step == Step.NEXT,
                                    wrong = picked == index && !odd,
                                    enabled = step == Step.BUILD,
                                    onTap = { onTap(index) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OddOneOutTile(
    index: Int,
    colour: Color,
    size: Dp,
    stagger: Int,
    odd: Boolean,
    reveal: Boolean,
    wrong: Boolean,
    enabled: Boolean,
    onTap: () -> Unit,
) {
    val appear = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        delay(stagger * 24L)
        appear.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 520f))
    }
    val pulse = remember { Animatable(1f) }
    LaunchedEffect(reveal && odd) {
        if (reveal && odd) {
            pulse.snapTo(1.16f)
            pulse.animateTo(1f, spring(dampingRatio = 0.35f, stiffness = Spring.StiffnessMediumLow))
        } else {
            pulse.snapTo(1f)
        }
    }
    val shape = RoundedCornerShape(size * 0.24f)
    Box(
        Modifier
            .size(size)
            .graphicsLayer {
                val s = appear.value * pulse.value
                scaleX = s
                scaleY = s
                alpha = if (reveal && !odd && !wrong) 0.45f else 1f
            }
            .clip(shape)
            .background(colour)
            .then(
                when {
                    reveal && odd -> Modifier.border(4.dp, TextPrimary, shape)
                    wrong -> Modifier.border(4.dp, HeartStart, shape)
                    else -> Modifier
                },
            )
            .clickable(enabled = enabled, role = Role.Button, onClick = onTap)
            .semantics { contentDescription = "Square ${index + 1}" },
    )
}

// ---------------------------------------------------------------------------------------------
// Dot rain
// ---------------------------------------------------------------------------------------------

@Composable
internal fun RainPlay(session: GameSession) {
    var round by remember { mutableStateOf(rainRound(session.run.level, session.random)) }
    var turn by remember { mutableIntStateOf(0) }
    var step by remember { mutableStateOf(Step.SHOW) }
    var shown by remember { mutableIntStateOf(0) }
    var picked by remember { mutableStateOf<Int?>(null) }
    fun advance() {
        if (step != Step.REVEAL) return
        session.clearFeedback()
        if (session.run.over) {
            step = Step.NEXT
            session.finish()
        } else {
            round = rainRound(session.run.level, session.random)
            shown = 0
            picked = null
            step = Step.SHOW
            turn++
        }
    }
    LaunchedEffect(turn) {
        val mine = turn
        step = Step.SHOW
        shown = 0
        picked = null
        MindPace.hold(450)
        for (index in round.drops.indices) {
            shown = index + 1
            session.fx.play(Blip.TICK)
            MindPace.hold(round.intervalMs)
        }
        MindPace.hold(200)
        step = Step.BUILD
        MindPace.hold(RAIN_ASK_MS)
        if (step == Step.BUILD && turn == mine) {
            step = Step.REVEAL
            session.miss(missVerdict(Miss.TIMEOUT), "There were ${round.answer}.")
        }
    }
    LaunchedEffect(step) {
        if (step == Step.REVEAL) {
            MindPace.hold(if (session.lastHit) 800 else 1700)
            advance()
        }
    }
    RainBoardView(round, step, shown, picked, session.feedback, session.shake, turn) { n ->
        if (step != Step.BUILD) return@RainBoardView
        picked = n
        step = Step.REVEAL
        if (n == round.answer) {
            session.hit(rainPoints(round.level), hitVerdict(null, session.run.streak + 1, session.run.played), "There were $n.")
        } else {
            val close = abs(n - round.answer) <= 1
            session.miss(missVerdict(if (close) Miss.CLOSE else Miss.WRONG), "There were ${round.answer}.")
        }
    }
}

@Composable
internal fun RainBoardView(
    round: RainRound,
    step: Step,
    shown: Int,
    picked: Int?,
    feedback: Feedback?,
    shake: Int,
    turn: Int,
    onPick: (Int) -> Unit,
) {
    val rings = round.drops.any { !it.counted }
    Column(gamePage(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (step == Step.BUILD) DrainBar(turn, RAIN_ASK_MS, running = true, accent = BodyStart) else Gap(8.dp)
        PromptSlot(
            when (step) {
                Step.SHOW -> if (rings) "Count only the solid dots." else "Count the dots as they fall."
                Step.BUILD -> if (rings) "How many solid dots?" else "How many dots fell?"
                else -> ""
            },
            feedback,
        )
        val shape = RoundedCornerShape(28.dp)
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1.05f)
                .wiggle(shake)
                .clip(shape)
                .background(SurfaceLow)
                .border(1.dp, Hairline, shape)
                .semantics { mindAnswer = round.answer.toString() },
        ) {
            val dot = if (round.drops.size > 20) 18.dp else 22.dp
            val visible = when (step) {
                Step.SHOW -> shown
                Step.BUILD -> 0
                else -> round.drops.size
            }
            round.drops.take(visible).forEachIndexed { index, drop ->
                key(turn, index) { DropDot(drop, dot, maxWidth, maxHeight, animate = step == Step.SHOW) }
            }
            if (step == Step.BUILD) {
                Text(
                    "?",
                    color = TextTertiary,
                    style = MaterialTheme.typography.displaySmall.copy(fontSize = 72.sp, lineHeight = 76.sp),
                    modifier = Modifier.align(Alignment.Center),
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            round.options.forEach { n ->
                val reveal = step == Step.REVEAL || step == Step.NEXT
                val fill = when {
                    reveal && n == round.answer -> BodyStart
                    reveal && n == picked -> HeartStart
                    else -> SurfaceHigh
                }
                OptionButton(n.toString(), fill, enabled = step == Step.BUILD, visible = step != Step.SHOW, modifier = Modifier.weight(1f)) { onPick(n) }
            }
        }
    }
}

@Composable
private fun DropDot(drop: Drop, size: Dp, width: Dp, height: Dp, animate: Boolean) {
    val fall = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (animate) fall.animateTo(1f, spring(dampingRatio = 0.42f, stiffness = 520f))
    }
    Box(
        Modifier
            .offset(x = width * drop.x - size / 2, y = height * drop.y - size / 2)
            .size(size)
            .graphicsLayer {
                translationY = (1f - fall.value) * -46.dp.toPx()
                val scale = 0.6f + 0.4f * fall.value
                scaleX = scale
                scaleY = scale
                alpha = fall.value.coerceIn(0f, 1f)
            }
            .then(
                if (drop.counted) Modifier.clip(CircleShape).background(BodyStart)
                else Modifier.border(3.dp, TextSecondary, CircleShape),
            ),
    )
}

@Composable
private fun OptionButton(label: String, fill: Color, enabled: Boolean, visible: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shown by animateFloatAsState(if (visible) 1f else 0f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMediumLow), label = "option")
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(22.dp),
        color = fill,
        modifier = modifier
            .height(64.dp)
            .graphicsLayer {
                alpha = shown.coerceIn(0f, 1f)
                scaleX = 0.7f + 0.3f * shown
                scaleY = 0.7f + 0.3f * shown
            }
            .border(1.dp, Hairline, RoundedCornerShape(22.dp))
            .testTag("Option $label"),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(label, color = onTint(fill), style = MaterialTheme.typography.titleLarge)
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Echo
// ---------------------------------------------------------------------------------------------

@Composable
internal fun EchoPlay(session: GameSession) {
    var chain by remember { mutableStateOf(echoChain(echoLength(session.run.level), echoPads(session.run.level), session.random)) }
    var pads by remember { mutableIntStateOf(echoPads(session.run.level)) }
    var turn by remember { mutableIntStateOf(0) }
    var step by remember { mutableStateOf(Step.SHOW) }
    var lit by remember { mutableStateOf<Int?>(null) }
    var played by remember { mutableIntStateOf(0) }
    var input by remember { mutableStateOf(listOf<Int>()) }
    var wrong by remember { mutableStateOf<Int?>(null) }
    var flash by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    fun advance() {
        if (step != Step.REVEAL) return
        session.clearFeedback()
        if (session.run.over) {
            step = Step.NEXT
            session.finish()
        } else {
            val level = session.run.level
            pads = echoPads(level)
            chain = echoChain(echoLength(level), pads, session.random)
            input = emptyList()
            wrong = null
            played = 0
            step = Step.SHOW
            turn++
        }
    }
    LaunchedEffect(turn) {
        step = Step.SHOW
        input = emptyList()
        wrong = null
        lit = null
        played = 0
        val level = session.run.level
        MindPace.hold(550)
        for (pad in chain) {
            lit = pad
            played++
            session.fx.pad(pad)
            MindPace.hold(echoOnMs(level))
            lit = null
            MindPace.hold(echoGapMs(level))
        }
        step = Step.BUILD
    }
    LaunchedEffect(step) {
        if (step == Step.REVEAL) {
            MindPace.hold(if (session.lastHit) 650 else 1600)
            advance()
        }
    }
    LaunchedEffect(flash) {
        if (flash != null) {
            delay(170)
            flash = null
        }
    }
    EchoBoardView(
        chain = chain,
        pads = pads,
        step = step,
        lit = lit ?: flash?.first,
        progress = if (step == Step.SHOW) played else input.size,
        wrong = wrong,
        expected = if (wrong != null) chain.getOrNull(input.size - 1) else null,
        feedback = session.feedback,
        shake = session.shake,
    ) { pad ->
        if (step != Step.BUILD) return@EchoBoardView
        session.fx.pad(pad)
        flash = pad to ((flash?.second ?: 0) + 1)
        val next = input + pad
        input = next
        if (pad != chain[next.size - 1]) {
            wrong = pad
            step = Step.REVEAL
            session.miss(missVerdict(Miss.ORDER), "The right key flashes.")
            return@EchoBoardView
        }
        if (next.size == chain.size) {
            step = Step.REVEAL
            session.hit(echoPoints(chain.size), hitVerdict(null, session.run.streak + 1, session.run.played), "${chain.size} keys")
        }
    }
}

@Composable
internal fun EchoBoardView(
    chain: List<Int>,
    pads: Int,
    step: Step,
    lit: Int?,
    progress: Int,
    wrong: Int?,
    expected: Int?,
    feedback: Feedback?,
    shake: Int,
    onTap: (Int) -> Unit,
) {
    Column(gamePage(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Gap(8.dp)
        PromptSlot(
            when (step) {
                Step.SHOW -> "Watch the sequence."
                Step.BUILD -> "Your turn, in the same order."
                else -> ""
            },
            feedback,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally)) {
            chain.indices.forEach { index ->
                val done = index < progress
                val grow by animateFloatAsState(if (done) 1f else 0f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium), label = "step")
                Box(
                    Modifier
                        .size(10.dp)
                        .graphicsLayer {
                            scaleX = 0.8f + 0.35f * grow
                            scaleY = 0.8f + 0.35f * grow
                        }
                        .clip(CircleShape)
                        .background(lerp(SurfaceHigh, com.myself.app.ui.theme.FoodStart, grow.coerceIn(0f, 1f))),
                )
            }
        }
        val cols = if (pads == 4) 2 else 3
        val rows = pads / cols
        Column(
            Modifier
                .fillMaxWidth()
                .padding(start = 6.dp, end = 6.dp, top = 4.dp, bottom = 40.dp)
                .wiggle(shake)
                .semantics { mindAnswer = chain.joinToString(",") { (it + 1).toString() } },
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            repeat(rows) { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    repeat(cols) { col ->
                        val index = row * cols + col
                        EchoPad(
                            index = index,
                            on = lit == index,
                            hint = step == Step.REVEAL && expected == index,
                            wrong = step == Step.REVEAL && wrong == index,
                            enabled = step == Step.BUILD,
                            modifier = Modifier.weight(1f).aspectRatio(if (pads == 4) 1.1f else 1f),
                            onTap = { onTap(index) },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun EchoPad(index: Int, on: Boolean, hint: Boolean, wrong: Boolean, enabled: Boolean, modifier: Modifier, onTap: () -> Unit) {
    val colour = EchoColours[index % EchoColours.size]
    val scale by animateFloatAsState(if (on) 1.07f else 1f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMedium), label = "key")
    val glow by animateFloatAsState(if (on || hint) 1f else 0f, tween(if (on) 60 else 240), label = "glow")
    val blink = remember { Animatable(0f) }
    LaunchedEffect(hint) {
        if (hint) {
            repeat(3) {
                blink.animateTo(1f, tween(160))
                blink.animateTo(0f, tween(160))
            }
        }
    }
    val shape = RoundedCornerShape(28.dp)
    val light = (glow - blink.value * 0.6f).coerceIn(0f, 1f)
    Box(
        modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow((20 * light).dp, shape, ambientColor = colour, spotColor = colour)
            .clip(shape)
            .background(lerp(colour.copy(alpha = 0.22f), colour, light))
            .border(2.dp, if (wrong) HeartStart else colour.copy(alpha = 0.55f + 0.45f * light), shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onTap)
            .semantics { contentDescription = "Key ${index + 1}" },
    )
}

// ---------------------------------------------------------------------------------------------
// Clock hand
// ---------------------------------------------------------------------------------------------

@Composable
internal fun ClockHandPlay(session: GameSession) {
    var round by remember { mutableStateOf(clockHandRound(session.run.level, session.random)) }
    var turn by remember { mutableIntStateOf(0) }
    var step by remember { mutableStateOf(Step.SHOW) }
    var angle by remember { mutableFloatStateOf(round.start) }
    fun advance() {
        if (step != Step.REVEAL) return
        session.clearFeedback()
        if (session.run.over) {
            step = Step.NEXT
            session.finish()
        } else {
            round = clockHandRound(session.run.level, session.random)
            angle = round.start
            step = Step.SHOW
            turn++
        }
    }
    LaunchedEffect(turn) {
        step = Step.SHOW
        MindPace.hold(round.memorizeMs)
        angle = round.start
        step = Step.BUILD
    }
    LaunchedEffect(step) {
        if (step == Step.REVEAL) {
            MindPace.hold(2200)
            advance()
        }
    }
    ClockHandBoardView(
        round = round,
        angle = angle,
        step = step,
        feedback = session.feedback,
        turn = turn,
        onAngle = { if (step == Step.BUILD) angle = it },
        onConfirm = {
            if (step == Step.BUILD) {
                val off = angleOff(round.target, angle)
                val accuracy = angleAccuracy(off)
                step = Step.REVEAL
                session.scoreAccuracy(accuracy, "Off by ${oneDecimal(off.toDouble())}°", Recap.Angle(round.target, angle, accuracy))
            }
        },
        onContinue = { advance() },
    )
}

@Composable
internal fun ClockHandBoardView(
    round: ClockHandRound,
    angle: Float,
    step: Step,
    feedback: Feedback?,
    turn: Int,
    onAngle: (Float) -> Unit,
    onConfirm: () -> Unit,
    onContinue: () -> Unit,
) {
    Column(gamePage(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (step == Step.SHOW) DrainBar(turn, round.memorizeMs, running = true, accent = HeartStart) else Gap(8.dp)
        PromptSlot(
            when (step) {
                Step.SHOW -> if (round.frameTilt != 0f) "Memorise the tilt. The frame misleads." else "Memorise the tilt."
                Step.BUILD -> "Drag to turn the hand."
                else -> ""
            },
            feedback,
        )
        ClockHandDial(round, angle, step, turn, onAngle, Modifier.fillMaxWidth(0.86f).aspectRatio(1f).align(Alignment.CenterHorizontally))
        when (step) {
            Step.BUILD -> GlowButton(onClick = onConfirm, modifier = Modifier.fillMaxWidth().height(56.dp).testTag("Confirm")) {
                Text("Confirm", style = MaterialTheme.typography.titleMedium)
            }
            Step.REVEAL -> {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically) {
                    LegendDot(Lime, "Target")
                    LegendDot(HeartStart, "Yours")
                }
                ContinueHint(onContinue)
            }
            else -> Unit
        }
    }
}

@Composable
private fun LegendDot(colour: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(colour))
        Text(label, color = TextSecondary, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun ClockHandDial(round: ClockHandRound, angle: Float, step: Step, turn: Int, onAngle: (Float) -> Unit, modifier: Modifier) {
    val change by rememberUpdatedState(onAngle)
    val active = step == Step.BUILD
    val pop = remember(turn) { Animatable(0.85f) }
    LaunchedEffect(turn) { pop.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = Spring.StiffnessMediumLow)) }
    Canvas(
        modifier
            .graphicsLayer {
                scaleX = pop.value
                scaleY = pop.value
            }
            .semantics {
                contentDescription = "Clock hand"
                mindAnswer = formatFixed(round.target, 2)
                progressBarRangeInfo = ProgressBarRangeInfo(angle.coerceIn(0f, 180f), 0f..180f)
                if (active) {
                    setProgress { value ->
                        change(value.coerceIn(0f, 180f))
                        true
                    }
                }
            }
            .pointerInput(active) {
                if (active) {
                    detectDragGestures(onDragStart = { change(dragAngle(it.x - size.width / 2f, it.y - size.height / 2f)) }) { pointer, _ ->
                        pointer.consume()
                        change(dragAngle(pointer.position.x - size.width / 2f, pointer.position.y - size.height / 2f))
                    }
                }
            }
            .pointerInput(active) {
                if (active) detectTapGestures { change(dragAngle(it.x - size.width / 2f, it.y - size.height / 2f)) }
            },
    ) {
        val r = size.minDimension / 2f
        drawCircle(SurfaceLow, r)
        drawCircle(Color.White.copy(alpha = 0.07f), r, style = Stroke(2.dp.toPx()))
        for (i in 0 until 24) {
            val long = i % 6 == 0
            val a = i * 15f * kotlin.math.PI.toFloat() / 180f
            val inner = r * if (long) 0.84f else 0.9f
            drawLine(
                TextTertiary.copy(alpha = if (long) 0.7f else 0.35f),
                Offset(center.x + kotlin.math.cos(a) * inner, center.y - kotlin.math.sin(a) * inner),
                Offset(center.x + kotlin.math.cos(a) * r * 0.95f, center.y - kotlin.math.sin(a) * r * 0.95f),
                strokeWidth = if (long) 3.dp.toPx() else 2.dp.toPx(),
                cap = StrokeCap.Round,
            )
        }
        if (round.guides) {
            val dash = PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx(), 8.dp.toPx()))
            val guide = TextTertiary.copy(alpha = 0.3f)
            drawLine(guide, Offset(center.x - r * 0.8f, center.y), Offset(center.x + r * 0.8f, center.y), 2.dp.toPx(), pathEffect = dash)
            drawLine(guide, Offset(center.x, center.y - r * 0.8f), Offset(center.x, center.y + r * 0.8f), 2.dp.toPx(), pathEffect = dash)
        }
        if (step == Step.SHOW && round.frameTilt != 0f) {
            rotate(round.frameTilt) {
                val half = r * 0.6f
                drawRect(
                    TextSecondary.copy(alpha = 0.45f),
                    topLeft = Offset(center.x - half, center.y - half),
                    size = Size(half * 2, half * 2),
                    style = Stroke(3.dp.toPx()),
                )
            }
        }
        val reach = r * 0.76f
        when (step) {
            Step.SHOW -> drawTilt(round.target, HeartStart, 10.dp.toPx(), reach)
            Step.BUILD -> {
                drawTilt(angle, HeartStart, 10.dp.toPx(), reach)
                val rad = angle * kotlin.math.PI.toFloat() / 180f
                val dx = kotlin.math.cos(rad) * reach
                val dy = -kotlin.math.sin(rad) * reach
                listOf(Offset(center.x + dx, center.y + dy), Offset(center.x - dx, center.y - dy)).forEach { end ->
                    drawCircle(TextPrimary, 13.dp.toPx(), end)
                    drawCircle(HeartStart, 8.dp.toPx(), end)
                }
            }
            else -> {
                val diff = ((angle - round.target + 90f) % 180f + 180f) % 180f - 90f
                listOf(0f, 180f).forEach { turnOver ->
                    drawArc(
                        HeartStart.copy(alpha = 0.22f),
                        startAngle = -(round.target + turnOver),
                        sweepAngle = -diff,
                        useCenter = true,
                        topLeft = Offset(center.x - reach, center.y - reach),
                        size = Size(reach * 2, reach * 2),
                    )
                }
                drawTilt(round.target, Lime, 8.dp.toPx(), reach)
                drawTilt(angle, HeartStart, 8.dp.toPx(), reach)
            }
        }
        drawCircle(TextPrimary, 7.dp.toPx())
    }
}

// ---------------------------------------------------------------------------------------------
// Previews for screenshots
// ---------------------------------------------------------------------------------------------

fun sampleBests(): Map<String, GameBest> = mapOf(
    "game-tone" to GameBest(points = 412, streak = 3, level = 5, plays = 6),
    "game-odd-one-out" to GameBest(points = 1240, streak = 9, level = 11, plays = 14),
    "game-echo" to GameBest(points = 380, streak = 5, level = 6, plays = 3),
)

@Composable
private fun PreviewFrame(id: String, run: GameRun, gain: Gain? = null, body: @Composable () -> Unit) {
    val game = game(id)
    Column(Modifier.fillMaxSize()) {
        GameTopBar(game.title, true, {}, {})
        Playfield(game, run, gain) { body() }
    }
}

@Composable
fun GameIntroPreview() {
    Column(Modifier.fillMaxSize()) {
        GameTopBar(game("game-tone").title, true, {}, {})
        GameIntro(game("game-tone"), sampleBests()["game-tone"]) {}
    }
}

@Composable
fun GameOddOneOutPreview() {
    val board = oddOneOutBoard(7, Random(11))
    PreviewFrame("game-odd-one-out", GameRun(points = 486, streak = 6, bestStreak = 6, level = 8, lives = 2, played = 7, hits = 6)) {
        OddOneOutBoardView(
            board = board,
            step = Step.REVEAL,
            picked = board.oddIndex,
            feedback = Feedback(1, Verdict("Lightning.", Tone.TOP), "ΔE ${oneDecimal(board.deltaE)}"),
            shake = 0,
            turn = 0,
            onTap = {},
        )
    }
}

@Composable
fun GameTonePreview() {
    val round = toneRound(4, Random(5))
    val guess = Hsv((round.target.h + 18f) % 360f, (round.target.s - 0.12f).coerceIn(0f, 1f), round.target.v)
    PreviewFrame("game-tone", GameRun(points = 251, streak = 1, bestStreak = 2, level = 4, rounds = 5, played = 3, hits = 2)) {
        ToneBoard(round, guess, Step.BUILD, null, 0, {}, {}, {})
    }
}

@Composable
fun GameRainPreview() {
    val round = rainRound(5, Random(3))
    PreviewFrame("game-rain", GameRun(points = 214, streak = 4, bestStreak = 4, level = 5, lives = 3, played = 4, hits = 4)) {
        RainBoardView(round, Step.SHOW, shown = round.drops.size - 2, picked = null, feedback = null, shake = 0, turn = 0) {}
    }
}

@Composable
fun GameEchoPreview() {
    val chain = echoChain(echoLength(5), echoPads(5), Random(8))
    PreviewFrame("game-echo", GameRun(points = 260, streak = 4, bestStreak = 4, level = 5, lives = 1, played = 6, hits = 4)) {
        EchoBoardView(chain, echoPads(5), Step.SHOW, lit = chain[3], progress = 4, wrong = null, expected = null, feedback = null, shake = 0) {}
    }
}

@Composable
fun GameClockHandPreview() {
    val round = clockHandRound(4, Random(2))
    val guess = (round.target + 6.5f) % 180f
    PreviewFrame("game-clock-hand", GameRun(points = 238, streak = 2, bestStreak = 2, level = 4, rounds = 5, played = 3, hits = 2), Gain(2, 74)) {
        ClockHandBoardView(
            round = round,
            angle = guess,
            step = Step.REVEAL,
            feedback = Feedback(2, accuracyVerdict(angleAccuracy(6.5f)), "Off by 6.5°"),
            turn = 0,
            onAngle = {},
            onConfirm = {},
            onContinue = {},
        )
    }
}

@Composable
fun GameResultsPreview() {
    val rounds = List(5) { toneRound(it + 1, Random(20 + it)) }
    val recaps = rounds.mapIndexed { index, round ->
        val guess = round.target.copy(h = (round.target.h + listOf(4f, 9f, 2f, 16f, 7f)[index]) % 360f)
        Recap.Colour(round.target, guess, colourAccuracy(round.target, guess))
    }
    val outcome = GameOutcome("game-tone", points = 431, bestStreak = 3, level = 5, played = 5, hits = 3, accuracy = recaps.map { it.accuracy }.average().toInt())
    Column(Modifier.fillMaxSize()) {
        GameTopBar(game("game-tone").title, true, {}, {})
        GameResults(game("game-tone"), outcome, "New record!", recaps, sampleBests()["game-tone"], {}, {})
    }
}
