package com.myself.app.mente

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateIntAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myself.app.platform.LocalPlatformContext
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.playPcm
import com.myself.app.platform.vibrate
import com.myself.app.resources.Res
import com.myself.app.resources.ic_play
import com.myself.app.resources.ic_volume
import com.myself.app.resources.ic_volume_off
import com.myself.app.ui.theme.AccentCard
import com.myself.app.ui.theme.BodyStart
import com.myself.app.ui.theme.CardShape
import com.myself.app.ui.theme.ChipShape
import com.myself.app.ui.theme.CloseButton
import com.myself.app.ui.theme.FoodStart
import com.myself.app.ui.theme.GlowButton
import com.myself.app.ui.theme.Hairline
import com.myself.app.ui.theme.HeartEnd
import com.myself.app.ui.theme.HeartStart
import com.myself.app.ui.theme.Ink
import com.myself.app.ui.theme.Lilac
import com.myself.app.ui.theme.Lime
import com.myself.app.ui.theme.SurfaceHigh
import com.myself.app.ui.theme.SurfaceLow
import com.myself.app.ui.theme.TextPrimary
import com.myself.app.ui.theme.TextSecondary
import com.myself.app.ui.theme.TextTertiary
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.painterResource
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

/*
 * The shell every game in Mente → Jogos shares: intro card, HUD (pontos, série, nível, vidas),
 * the verdict that stamps in, the wiggle on a miss, the draining time bar and the results card.
 * Colours and type come from the app theme; only the motion is borrowed from arcade games.
 */

// ---------------------------------------------------------------------------------------------
// Look and motion
// ---------------------------------------------------------------------------------------------

/** Overshoots a little and settles: cubic-bezier(.34, 1.56, .64, 1). */
internal val SpringyEasing = CubicBezierEasing(0.34f, 1.56f, 0.64f, 1f)

internal fun jogoAccent(id: String): Color = when (id) {
    "jogo-tom" -> Lilac
    "jogo-intruso" -> Lime
    "jogo-chuva" -> BodyStart
    "jogo-eco" -> FoodStart
    else -> HeartStart
}

internal fun Tone.fill(): Color = when (this) {
    Tone.TOP -> Lime
    Tone.GOOD -> Lilac
    Tone.OK -> FoodStart
    Tone.MISS -> HeartStart
}

internal fun Hsv.toColor(): Color =
    Color.hsv(((h % 360f) + 360f) % 360f, s.coerceIn(0f, 1f), v.coerceIn(0f, 1f))

/** Soft pastel keys for Eco, in the app's palette family. */
internal val EcoColours = listOf(
    Lime, Lilac, HeartStart, FoodStart, BodyStart,
    Color(0xFF8EC5FF), Color(0xFFF2A0D0), Color(0xFFFFB877), Color(0xFFA8C79A),
)

// ---------------------------------------------------------------------------------------------
// Sound and haptics
// ---------------------------------------------------------------------------------------------

/** Plays the game sounds (when [soundOn]) and haptics. Silent in tests ([MentePace.fast]). */
internal class GameFx(private val context: PlatformContext?, private val soundOn: () -> Boolean) {
    private val clips = mutableMapOf<String, FloatArray>()

    fun play(blip: Blip) {
        haptic(blip)
        sound("b${blip.name}") { blipNotes(blip) }
    }

    fun pad(index: Int) = sound("p$index") { padNotes(index) }

    private fun sound(key: String, notes: () -> List<Note>) {
        val ctx = context ?: return
        if (MentePace.fast || !soundOn()) return
        val clip = clips.getOrPut(key) { synthesize(notes()) }
        playPcm(ctx, clip, SOUND_RATE)
    }

    private fun haptic(blip: Blip) {
        val ctx = context ?: return
        if (MentePace.fast) return
        val ms = when (blip) {
            Blip.RIGHT -> 12L
            Blip.WRONG -> 45L
            Blip.LEVEL_UP, Blip.RECORD -> 28L
            else -> return
        }
        runCatching { ctx.vibrate(ms) }
    }
}

// ---------------------------------------------------------------------------------------------
// Session: the observable side of a GameRun
// ---------------------------------------------------------------------------------------------

internal data class Feedback(val id: Int, val verdict: Verdict, val detail: String? = null)

internal data class Gain(val id: Int, val points: Int)

/** What the results card replays round by round. */
internal sealed interface Recap {
    val accuracy: Int

    data class Colour(val target: Hsv, val guess: Hsv, override val accuracy: Int) : Recap
    data class Angle(val target: Float, val guess: Float, override val accuracy: Int) : Recap
}

/** Shared by a game body and the shell. Games call [hit], [miss] or [scoreAccuracy], then [finish]. */
@Stable
internal class GameSession(val jogo: Jogo, val fx: GameFx, seed: Long, rounds: Int? = jogo.rounds) {
    val random = Random(seed)
    var run by mutableStateOf(newRun(jogo, rounds))
        private set
    var feedback by mutableStateOf<Feedback?>(null)
        private set
    var gain by mutableStateOf<Gain?>(null)
        private set
    var shake by mutableIntStateOf(0)
        private set
    var finished by mutableStateOf(false)
        private set
    var lastHit = false
        private set
    val recaps = mutableStateListOf<Recap>()
    private var ids = 0

    fun hit(base: Int, verdict: Verdict, detail: String? = null) {
        if (finished) return
        val added = run.gain(base, true)
        run = run.record(base, good = true)
        lastHit = true
        show(verdict, detail, added)
        fx.play(if (run.rounds == null && run.level % 5 == 0) Blip.LEVEL_UP else Blip.RIGHT)
    }

    fun miss(verdict: Verdict, detail: String? = null) {
        if (finished) return
        run = run.record(0, good = false, levelUp = false)
        lastHit = false
        shake++
        show(verdict, detail, 0)
        fx.play(Blip.WRONG)
    }

    fun scoreAccuracy(accuracy: Int, detail: String?, recap: Recap) {
        if (finished) return
        val good = accuracy >= GOOD_ACCURACY
        val added = run.gain(accuracy, good)
        run = run.recordAccuracy(accuracy)
        recaps += recap
        lastHit = good
        if (accuracy < 50) shake++
        show(accuracyVerdict(accuracy), detail, added)
        fx.play(
            when {
                good -> Blip.RIGHT
                accuracy < 50 -> Blip.WRONG
                else -> Blip.TICK
            },
        )
    }

    fun clearFeedback() {
        feedback = null
    }

    fun finish() {
        finished = true
    }

    private fun show(verdict: Verdict, detail: String?, added: Int) {
        ids++
        feedback = Feedback(ids, verdict, detail)
        if (added > 0) gain = Gain(ids, added)
    }
}

// ---------------------------------------------------------------------------------------------
// The screen: intro → play → results
// ---------------------------------------------------------------------------------------------

private sealed interface JogoPhase {
    val key: String

    data object Intro : JogoPhase {
        override val key = "intro"
    }

    data class Playing(val run: Int) : JogoPhase {
        override val key get() = "play$run"
    }

    data class Done(val run: Int, val outcome: GameOutcome, val label: String?, val recaps: List<Recap>) : JogoPhase {
        override val key get() = "done$run"
    }
}

/**
 * One game, start to finish. [onEngage] when a game starts (leaving then asks first), [onRecord]
 * once per finished game. [best] is the stored best before this game.
 */
@Composable
fun JogoScreen(
    id: String,
    best: GameBest?,
    sound: Boolean,
    onSound: (Boolean) -> Unit,
    onEngage: () -> Unit,
    onRecord: (GameOutcome) -> Unit,
    onClose: () -> Unit,
    seed: Long? = null,
) {
    val jogo = remember(id) { jogo(id) }
    val context = LocalPlatformContext.current
    val soundNow by rememberUpdatedState(sound)
    val fx = remember { GameFx(context) { soundNow } }
    var phase by remember { mutableStateOf<JogoPhase>(JogoPhase.Intro) }
    var runs by remember { mutableIntStateOf(0) }
    val bestNow by rememberUpdatedState(best)
    fun start() {
        onEngage()
        fx.play(Blip.START)
        runs++
        phase = JogoPhase.Playing(runs)
    }
    Column(Modifier.fillMaxSize()) {
        JogoTopBar(jogo.title, sound, onSound, onClose)
        AnimatedContent(
            targetState = phase,
            modifier = Modifier.fillMaxWidth().weight(1f),
            contentKey = { it.key },
            transitionSpec = {
                (
                    fadeIn(tween(160)) +
                        scaleIn(spring(dampingRatio = 0.62f, stiffness = Spring.StiffnessMediumLow), initialScale = 0.9f) +
                        slideInVertically(spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMediumLow)) { it / 14 }
                    ).togetherWith(fadeOut(tween(120)) + scaleOut(tween(150), targetScale = 1.04f))
                    .using(SizeTransform(clip = false))
            },
            label = "jogo",
        ) { shown ->
            when (shown) {
                JogoPhase.Intro -> JogoIntro(jogo, best, onPlay = ::start)
                is JogoPhase.Playing -> key(shown.run) {
                    val session = remember {
                        GameSession(jogo, fx, seed?.plus(shown.run) ?: Random.nextLong(), jogo.rounds?.let { MentePace.count(it, 2) })
                    }
                    LaunchedEffect(session) {
                        snapshotFlow { session.finished }.first { it }
                        val outcome = session.run.outcome(jogo.id, scoredByAccuracy = jogo.rounds != null)
                        val label = recordLabel(bestNow, outcome.points)
                        onRecord(outcome)
                        if (label != null) fx.play(Blip.RECORD)
                        phase = JogoPhase.Done(shown.run, outcome, label, session.recaps.toList())
                    }
                    Playfield(jogo, session.run, session.gain) { GameBody(jogo.id, session) }
                }
                is JogoPhase.Done -> JogoResults(
                    jogo = jogo,
                    outcome = shown.outcome,
                    label = shown.label,
                    recaps = shown.recaps,
                    best = best,
                    onAgain = ::start,
                    onBack = onClose,
                )
            }
        }
    }
}

@Composable
internal fun GameBody(id: String, session: GameSession) {
    when (id) {
        "jogo-tom" -> TomPlay(session)
        "jogo-intruso" -> IntrusoPlay(session)
        "jogo-chuva" -> ChuvaPlay(session)
        "jogo-eco" -> EcoPlay(session)
        else -> PonteiroPlay(session)
    }
}

@Composable
internal fun JogoTopBar(title: String, sound: Boolean, onSound: (Boolean) -> Unit, onClose: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            title,
            color = TextPrimary,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        SoundButton(sound, onSound)
        CloseButton(onClick = onClose)
    }
}

@Composable
internal fun SoundButton(on: Boolean, onToggle: (Boolean) -> Unit) {
    IconButton(
        onClick = { onToggle(!on) },
        modifier = Modifier.size(48.dp).semantics { stateDescription = if (on) "Ligado" else "Desligado" },
    ) {
        Icon(
            painterResource(if (on) Res.drawable.ic_volume else Res.drawable.ic_volume_off),
            contentDescription = "Som",
            tint = if (on) TextPrimary else TextTertiary,
        )
    }
}

/** HUD on top, then the game. */
@Composable
internal fun Playfield(jogo: Jogo, run: GameRun, gain: Gain?, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        JogoHud(jogo, run, gain)
        content()
    }
}

// ---------------------------------------------------------------------------------------------
// HUD
// ---------------------------------------------------------------------------------------------

@Composable
internal fun JogoHud(jogo: Jogo, run: GameRun, gain: Gain?) {
    val accent = jogoAccent(jogo.id)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            HudTile("Pontos", Modifier.weight(1.35f)) { PointsCounter(run.points, gain, accent) }
            HudTile("Série", Modifier.weight(1f)) {
                FlipText(run.streak.toString(), if (run.streak >= 3) accent else TextPrimary)
            }
            HudTile("Nível", Modifier.weight(1f)) {
                FlipText(if (run.rounds != null) "${run.level}/${run.rounds}" else run.level.toString(), TextPrimary)
            }
            val lives = run.lives
            val max = jogo.lives
            if (lives != null && max != null) {
                HudTile("Vidas", Modifier.weight(1.1f)) { Lives(lives, max) }
            }
        }
        AnimatedVisibility(
            visible = run.lastLife && !run.over,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically(),
        ) {
            Text("Última vida: a próxima falha acaba a partida.", color = HeartEnd, style = MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun HudTile(label: String, modifier: Modifier, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        modifier
            .fillMaxHeight()
            .clip(shape)
            .background(SurfaceLow)
            .border(1.dp, Hairline, shape)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, color = TextTertiary, style = MaterialTheme.typography.labelSmall, maxLines = 1)
        content()
    }
}

@Composable
private fun PointsCounter(points: Int, gain: Gain?, accent: Color) {
    val shown by animateIntAsState(points, tween(520, easing = FastOutSlowInEasing), label = "pontos")
    Box {
        Text(
            ptPoints(shown),
            color = TextPrimary,
            style = MaterialTheme.typography.titleLarge,
            maxLines = 1,
            modifier = Modifier.semantics { contentDescription = "Pontos $points" },
        )
        if (gain != null) {
            val rise = remember(gain.id) { Animatable(0f) }
            LaunchedEffect(gain.id) { rise.animateTo(1f, tween(900, easing = FastOutSlowInEasing)) }
            Text(
                "+${gain.points}",
                color = accent,
                style = MaterialTheme.typography.labelLarge,
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 4.dp)
                    .graphicsLayer {
                        translationY = -rise.value * 18.dp.toPx()
                        alpha = (1f - rise.value).coerceIn(0f, 1f) * if (rise.value < 0.08f) rise.value / 0.08f else 1f
                    },
            )
        }
    }
}

/** A number that slides up into place when it changes. */
@Composable
internal fun FlipText(text: String, color: Color) {
    AnimatedContent(
        targetState = text,
        transitionSpec = {
            (slideInVertically(spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium)) { it } + fadeIn(tween(120)))
                .togetherWith(slideOutVertically(tween(140)) { -it } + fadeOut(tween(100)))
        },
        label = "flip",
    ) { value ->
        Text(value, color = color, style = MaterialTheme.typography.titleLarge, maxLines = 1)
    }
}

@Composable
private fun Lives(lives: Int, max: Int) {
    Row(
        Modifier.height(26.dp).semantics { contentDescription = "Vidas $lives de $max" },
        horizontalArrangement = Arrangement.spacedBy(3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(max) { index ->
            val full = index < lives
            val pop = remember { Animatable(1f) }
            LaunchedEffect(full) {
                if (!full) {
                    pop.snapTo(1.5f)
                    pop.animateTo(1f, spring(dampingRatio = 0.4f, stiffness = Spring.StiffnessMedium))
                }
            }
            Canvas(Modifier.size(18.dp).graphicsLayer { scaleX = pop.value; scaleY = pop.value }) {
                val heart = heartPath(size)
                if (full) drawPath(heart, HeartStart) else drawPath(heart, TextTertiary, style = Stroke(1.6.dp.toPx()))
            }
        }
    }
}

internal fun heartPath(size: Size): Path = Path().apply {
    val w = size.width
    val h = size.height
    moveTo(w / 2f, h * 0.92f)
    cubicTo(w * 0.1f, h * 0.62f, -w * 0.02f, h * 0.3f, w * 0.18f, h * 0.14f)
    cubicTo(w * 0.33f, h * 0.02f, w * 0.47f, h * 0.12f, w / 2f, h * 0.24f)
    cubicTo(w * 0.53f, h * 0.12f, w * 0.67f, h * 0.02f, w * 0.82f, h * 0.14f)
    cubicTo(w * 1.02f, h * 0.3f, w * 0.9f, h * 0.62f, w / 2f, h * 0.92f)
    close()
}

// ---------------------------------------------------------------------------------------------
// Verdict stamp, wiggle, time bar
// ---------------------------------------------------------------------------------------------

/**
 * The verdict word stamps in (scale 1.65 → 0.9 → 1.07 → 1, fading in) and fades out when the
 * feedback is cleared. The optional detail sits under it, e.g. "ΔE 3,4" or "Eram 12.".
 */
@Composable
internal fun StampVerdict(feedback: Feedback?, modifier: Modifier = Modifier) {
    var shown by remember { mutableStateOf<Feedback?>(null) }
    val scale = remember { Animatable(1f) }
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(feedback?.id) {
        if (feedback == null) {
            alpha.animateTo(0f, tween(160))
            shown = null
            return@LaunchedEffect
        }
        shown = feedback
        alpha.snapTo(0f)
        scale.snapTo(1.65f)
        launch { alpha.animateTo(1f, tween(110)) }
        scale.animateTo(
            1f,
            keyframes {
                durationMillis = 440
                1.65f at 0
                0.9f at 200 using FastOutSlowInEasing
                1.07f at 320
                1f at 440
            },
        )
    }
    // The new verdict shows from its first frame; the last one stays only while it fades out.
    val item = feedback ?: shown ?: return
    Column(
        modifier.graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
            this.alpha = alpha.value
            rotationZ = -3f
        },
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        val fill = item.verdict.tone.fill()
        val shape = RoundedCornerShape(16.dp)
        Text(
            item.verdict.text,
            color = Ink,
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .shadow(14.dp, shape, ambientColor = fill, spotColor = fill)
                .clip(shape)
                .background(fill)
                .border(2.dp, Ink.copy(alpha = 0.16f), shape)
                .padding(horizontal = 18.dp, vertical = 6.dp)
                .semantics { liveRegion = LiveRegionMode.Polite },
        )
        item.detail?.let {
            Text(
                it,
                color = TextPrimary,
                style = MaterialTheme.typography.labelMedium,
                modifier = Modifier.clip(ChipShape).background(SurfaceHigh).padding(horizontal = 10.dp, vertical = 3.dp),
            )
        }
    }
}

/** The line above a board: the instruction, replaced by the verdict when there is one. */
@Composable
internal fun PromptSlot(prompt: String, feedback: Feedback?, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().heightIn(min = 76.dp), contentAlignment = Alignment.Center) {
        val hidden by androidx.compose.animation.core.animateFloatAsState(if (feedback == null) 1f else 0f, tween(140), label = "prompt")
        Text(
            prompt,
            color = TextPrimary,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.graphicsLayer { alpha = hidden },
        )
        StampVerdict(feedback)
    }
}

/** Shakes by ±5° each time [trigger] goes up. */
@Composable
internal fun Modifier.wiggle(trigger: Int): Modifier {
    val angle = remember { Animatable(0f) }
    LaunchedEffect(trigger) {
        if (trigger <= 0) return@LaunchedEffect
        angle.snapTo(0f)
        angle.animateTo(
            0f,
            keyframes {
                durationMillis = 420
                -5f at 50
                5f at 130
                -4f at 210
                3f at 290
                -1.5f at 360
                0f at 420
            },
        )
    }
    return this.graphicsLayer { rotationZ = angle.value }
}

/** A bar that drains over [millis]; it stops while Mente is paused and turns coral near the end. */
@Composable
internal fun DrainBar(key: Any, millis: Long, running: Boolean, modifier: Modifier = Modifier, accent: Color = Lime) {
    val left = remember { Animatable(1f) }
    val shownKey = remember { arrayOfNulls<Any>(1) }
    LaunchedEffect(key, running) {
        // A new key refills the bar; stopping (an answer) just freezes it where it is.
        if (shownKey[0] != key) {
            shownKey[0] = key
            left.snapTo(1f)
        }
        if (!running) return@LaunchedEffect
        MentePace.paused.collectLatest { paused ->
            if (!paused && left.value > 0f) {
                left.animateTo(0f, tween((left.value * millis).toInt().coerceAtLeast(1), easing = LinearEasing))
            }
        }
    }
    val color = lerp(HeartStart, accent, (left.value / 0.3f).coerceIn(0f, 1f))
    Box(
        modifier
            .fillMaxWidth()
            .height(8.dp)
            .clip(ChipShape)
            .background(SurfaceHigh)
            .semantics { contentDescription = "Tempo" },
    ) {
        Box(Modifier.fillMaxHeight().fillMaxWidth(left.value).clip(ChipShape).background(color))
    }
}

// ---------------------------------------------------------------------------------------------
// Intro
// ---------------------------------------------------------------------------------------------

@Composable
internal fun JogoIntro(jogo: Jogo, best: GameBest?, onPlay: () -> Unit) {
    val accent = jogoAccent(jogo.id)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        AccentCard(color = accent, modifier = Modifier.fillMaxWidth()) {
            Box(Modifier.fillMaxWidth().height(150.dp), contentAlignment = Alignment.Center) {
                JogoEmblem(jogo.id, Modifier.size(132.dp), fg = Ink, onAccent = true)
            }
            Text(jogo.title, style = MaterialTheme.typography.headlineMedium)
            Text(jogo.tagline, style = MaterialTheme.typography.bodyLarge)
        }
        Text("Como se joga", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
        Text(jogo.howTo, color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            jogo.lives?.let { RuleChip("$it vidas") }
            jogo.rounds?.let { RuleChip("$it rondas") }
            RuleChip(if (jogo.rounds != null) "Pontos por precisão" else "Série dá bónus")
        }
        if (best != null && best.plays > 0) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatTile("Recorde", ptPoints(best.points), accent, Modifier.weight(1f))
                StatTile("Melhor série", best.streak.toString(), TextPrimary, Modifier.weight(1f))
                StatTile(if (jogo.rounds != null) "Partidas" else "Nível máximo", if (jogo.rounds != null) best.plays.toString() else best.level.toString(), TextPrimary, Modifier.weight(1f))
            }
        } else {
            Text("Ainda não jogaste. O primeiro recorde é teu.", color = TextTertiary, style = MaterialTheme.typography.bodyMedium)
        }
        GlowButton(onClick = onPlay, modifier = Modifier.fillMaxWidth().height(56.dp).testTag("Jogar")) {
            Text("Jogar", style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun RuleChip(text: String) {
    Text(
        text,
        color = TextSecondary,
        style = MaterialTheme.typography.labelMedium,
        modifier = Modifier.clip(ChipShape).border(1.dp, Hairline, ChipShape).background(SurfaceLow).padding(horizontal = 12.dp, vertical = 6.dp),
    )
}

@Composable
private fun StatTile(label: String, value: String, color: Color, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier.clip(shape).background(SurfaceLow).border(1.dp, Hairline, shape).padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(label, color = TextTertiary, style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(value, color = color, style = MaterialTheme.typography.titleLarge, maxLines = 1)
    }
}

// ---------------------------------------------------------------------------------------------
// Results
// ---------------------------------------------------------------------------------------------

@Composable
internal fun JogoResults(
    jogo: Jogo,
    outcome: GameOutcome,
    label: String?,
    recaps: List<Recap>,
    best: GameBest?,
    onAgain: () -> Unit,
    onBack: () -> Unit,
) {
    val accent = jogoAccent(jogo.id)
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(Modifier.fillMaxWidth()) {
            AccentCard(color = accent, modifier = Modifier.fillMaxWidth().padding(top = 10.dp)) {
                Text(
                    if (jogo.lives != null) "Fim da partida" else "${outcome.played} rondas feitas",
                    style = MaterialTheme.typography.labelLarge,
                    color = Ink.copy(alpha = 0.7f),
                )
                Text(resultsTitle(outcome), style = MaterialTheme.typography.headlineSmall)
                CountUp(outcome.points)
                Text(if (outcome.points == 1) "ponto" else "pontos", style = MaterialTheme.typography.titleMedium)
            }
            if (label != null) {
                RecordBadge(label, Modifier.align(Alignment.TopEnd).padding(end = 12.dp))
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            StatTile("Melhor série", outcome.bestStreak.toString(), if (outcome.bestStreak >= 3) accent else TextPrimary, Modifier.weight(1f))
            if (outcome.accuracy != null) {
                StatTile("Precisão", "${outcome.accuracy} %", TextPrimary, Modifier.weight(1f))
            } else {
                StatTile("Nível", outcome.level.toString(), TextPrimary, Modifier.weight(1f))
            }
            StatTile("Recorde", ptPoints(maxOf(best?.points ?: 0, outcome.points)), TextPrimary, Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Surface(
                onClick = onBack,
                shape = RoundedCornerShape(28.dp),
                color = SurfaceLow,
                modifier = Modifier.weight(1f).height(56.dp).border(1.dp, Hairline, RoundedCornerShape(28.dp)).testTag("Voltar"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text("Voltar", color = TextPrimary, style = MaterialTheme.typography.labelLarge)
                }
            }
            GlowButton(onClick = onAgain, modifier = Modifier.weight(1.6f).height(56.dp).testTag("Jogar outra vez")) {
                Text("Jogar outra vez", style = MaterialTheme.typography.titleMedium)
            }
        }
        if (recaps.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Ronda a ronda", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                Text(
                    if (recaps.first() is Recap.Colour) "À esquerda a cor certa, à direita a tua." else "A verde o ângulo certo, a coral o teu.",
                    color = TextTertiary,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            recaps.forEachIndexed { index, recap -> RecapRow(index + 1, recap, accent) }
        }
    }
}

@Composable
private fun CountUp(points: Int) {
    val shown = remember { Animatable(0f) }
    LaunchedEffect(points) {
        shown.animateTo(points.toFloat(), tween(durationMillis = 700 + min(points, 1500) / 3, easing = FastOutSlowInEasing))
    }
    Text(
        ptPoints(shown.value.roundToInt()),
        color = Ink,
        style = MaterialTheme.typography.displaySmall.copy(fontSize = 64.sp, lineHeight = 68.sp),
        modifier = Modifier.semantics { contentDescription = "${ptPoints(points)} pontos" },
    )
}

@Composable
private fun RecordBadge(label: String, modifier: Modifier = Modifier) {
    val scale = remember { Animatable(1.8f) }
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        launch { alpha.animateTo(1f, tween(140, delayMillis = 450)) }
        scale.animateTo(
            1f,
            keyframes {
                durationMillis = 900
                1.8f at 0
                1.8f at 450
                0.9f at 650 using FastOutSlowInEasing
                1.07f at 780
                1f at 900
            },
        )
    }
    val shape = RoundedCornerShape(14.dp)
    Text(
        label,
        color = Ink,
        style = MaterialTheme.typography.titleMedium,
        modifier = modifier
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                this.alpha = alpha.value
                rotationZ = 6f
            }
            .shadow(12.dp, shape, ambientColor = Lime, spotColor = Lime)
            .clip(shape)
            .background(Lime)
            .border(2.dp, Ink.copy(alpha = 0.2f), shape)
            .padding(horizontal = 14.dp, vertical = 6.dp),
    )
}

@Composable
private fun RecapRow(number: Int, recap: Recap, accent: Color) {
    val shape = RoundedCornerShape(20.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(SurfaceLow).border(1.dp, Hairline, shape).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("$number", color = TextTertiary, style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(16.dp))
        when (recap) {
            is Recap.Colour -> {
                SplitSwatch(recap.target.toColor(), recap.guess.toColor(), Modifier.size(44.dp))
                Column(Modifier.weight(1f)) {
                    Text(accuracyVerdict(recap.accuracy).text, color = TextPrimary, style = MaterialTheme.typography.titleSmall)
                    Text("Diferença ΔE ${ptDecimal(deltaE(recap.target, recap.guess))}", color = TextTertiary, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                }
            }
            is Recap.Angle -> {
                Canvas(Modifier.size(44.dp)) {
                    drawCircle(SurfaceHigh)
                    drawTilt(recap.target, Lime, 3.dp.toPx(), size.minDimension * 0.42f)
                    drawTilt(recap.guess, HeartStart, 3.dp.toPx(), size.minDimension * 0.42f)
                }
                Column(Modifier.weight(1f)) {
                    Text(accuracyVerdict(recap.accuracy).text, color = TextPrimary, style = MaterialTheme.typography.titleSmall)
                    Text("Desvio de ${ptDecimal(angleOff(recap.target, recap.guess).toDouble())}°", color = TextTertiary, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
        Text("${recap.accuracy}", color = if (recap.accuracy >= GOOD_ACCURACY) accent else TextSecondary, style = MaterialTheme.typography.titleLarge)
    }
}

/** A circle split down the middle: [left] the colour asked for, [right] the one given. */
@Composable
internal fun SplitSwatch(left: Color, right: Color, modifier: Modifier) {
    Canvas(modifier) {
        drawArc(left, 90f, 180f, useCenter = true)
        drawArc(right, 270f, 180f, useCenter = true)
    }
}

/** A line through the centre at [degrees] (0 horizontal, counter-clockwise), [half] long each way. */
internal fun DrawScope.drawTilt(degrees: Float, color: Color, width: Float, half: Float, center: Offset = this.center) {
    val rad = degrees * PI.toFloat() / 180f
    val dx = cos(rad) * half
    val dy = -sin(rad) * half
    drawLine(color, Offset(center.x - dx, center.y - dy), Offset(center.x + dx, center.y + dy), width, StrokeCap.Round)
}

// ---------------------------------------------------------------------------------------------
// Game cards (the Mente hub lists them next to the other exercises)
// ---------------------------------------------------------------------------------------------

@Composable
internal fun JogosList(
    games: Map<String, GameBest>,
    sound: Boolean,
    onSound: (Boolean) -> Unit,
    onPlay: (String) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Partidas curtas, com pontos e recordes. Joga quando te apetecer.",
                color = TextSecondary,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            SoundButton(sound, onSound)
        }
        JOGOS.forEach { jogo -> JogoCard(jogo, games[jogo.id]) { onPlay(jogo.id) } }
        val plays = games.values.sumOf { it.plays }
        if (plays > 0) {
            Text(
                "${if (plays == 1) "1 partida" else "$plays partidas"} jogadas. Os recordes ficam na cópia de segurança.",
                color = TextTertiary,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
internal fun JogoCard(jogo: Jogo, best: GameBest?, onClick: () -> Unit) {
    val accent = jogoAccent(jogo.id)
    Surface(
        onClick = onClick,
        shape = CardShape,
        color = com.myself.app.ui.theme.Surface,
        modifier = Modifier.fillMaxWidth().testTag(jogo.title),
    ) {
        Row(
            Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                Modifier.size(68.dp).clip(RoundedCornerShape(22.dp)).background(accent.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center,
            ) {
                JogoEmblem(jogo.id, Modifier.size(48.dp), fg = accent, onAccent = false)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(jogo.title, color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                Text(jogo.tagline, color = TextSecondary, style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (best != null && best.plays > 0) {
                    Text(
                        "Recorde ${ptPoints(best.points)} · série ${best.streak}",
                        color = accent,
                        style = MaterialTheme.typography.labelMedium,
                    )
                } else {
                    Text("Ainda sem recorde", color = TextTertiary, style = MaterialTheme.typography.labelMedium)
                }
            }
            Box(Modifier.size(40.dp).clip(CircleShape).background(accent), contentAlignment = Alignment.Center) {
                Icon(painterResource(Res.drawable.ic_play), contentDescription = null, tint = Ink, modifier = Modifier.size(22.dp))
            }
        }
    }
}

/** Small moving picture of each game, for the list and the intro card. */
@Composable
internal fun JogoEmblem(id: String, modifier: Modifier, fg: Color, onAccent: Boolean) {
    val loop = rememberInfiniteTransition(label = "emblema")
    val t by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(2400, easing = LinearEasing), RepeatMode.Restart), label = "t")
    Canvas(modifier) {
        val s = size.minDimension
        when (id) {
            "jogo-tom" -> {
                val hues = List(7) { Color.hsv(it * 60f % 360f, 0.55f, 0.95f) }
                drawCircle(Brush.sweepGradient(hues), radius = s * 0.44f, style = Stroke(s * 0.11f))
                drawCircle(Color.hsv(t * 360f % 360f, 0.5f, 0.95f), radius = s * 0.26f)
                if (onAccent) drawCircle(fg, radius = s * 0.26f, style = Stroke(s * 0.03f))
            }
            "jogo-intruso" -> {
                val gap = s * 0.08f
                val tile = (s - gap * 2) / 3f
                for (i in 0 until 9) {
                    val x = (i % 3) * (tile + gap)
                    val y = (i / 3) * (tile + gap)
                    val odd = i == 5
                    val alpha = if (odd) 0.45f + 0.25f * sin(t * 2 * PI.toFloat()) else 0.9f
                    drawRoundRect(fg.copy(alpha = alpha.coerceIn(0f, 1f)), Offset(x, y), Size(tile, tile), CornerRadius(tile * 0.28f))
                }
            }
            "jogo-chuva" -> {
                val spots = listOf(0.22f to 0.7f, 0.5f to 0.78f, 0.78f to 0.66f, 0.36f to 0.48f, 0.66f to 0.42f)
                spots.forEach { (x, y) -> drawCircle(fg, radius = s * 0.075f, center = Offset(x * s, y * s)) }
                val fall = (t * 1.25f).coerceAtMost(1f)
                drawCircle(
                    fg.copy(alpha = 1f - (t - 0.8f).coerceAtLeast(0f) * 5f),
                    radius = s * 0.075f,
                    center = Offset(0.5f * s, (0.04f + 0.18f * fall) * s),
                )
                if (!onAccent) drawCircle(fg.copy(alpha = 0.6f), radius = s * 0.07f, center = Offset(0.2f * s, 0.3f * s), style = Stroke(s * 0.025f))
            }
            "jogo-eco" -> {
                val gap = s * 0.08f
                val pad = (s - gap) / 2f
                val lit = (t * 4).toInt().coerceIn(0, 3)
                for (i in 0 until 4) {
                    val x = (i % 2) * (pad + gap)
                    val y = (i / 2) * (pad + gap)
                    val base = if (onAccent) fg else EcoColours[i]
                    drawRoundRect(base.copy(alpha = if (i == lit) 1f else 0.3f), Offset(x, y), Size(pad, pad), CornerRadius(pad * 0.3f))
                }
            }
            else -> {
                drawCircle(fg.copy(alpha = 0.35f), radius = s * 0.45f, style = Stroke(s * 0.04f))
                drawTilt(32f + 14f * sin(t * 2 * PI.toFloat()), fg, s * 0.08f, s * 0.36f)
                drawCircle(fg, radius = s * 0.07f)
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------
// Controls
// ---------------------------------------------------------------------------------------------

/**
 * A slider with a colour track, 0–1. Drag or tap; accessibility services (and tests) can set it
 * through the progress semantics.
 */
@Composable
internal fun ColourSlider(
    label: String,
    value: Float,
    track: Brush,
    thumb: Color,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val change by rememberUpdatedState(onChange)
    Column(modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = TextSecondary, style = MaterialTheme.typography.labelMedium)
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .height(40.dp)
                .semantics {
                    contentDescription = label
                    progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(0f, 1f), 0f..1f)
                    setProgress { target ->
                        change(target.coerceIn(0f, 1f))
                        true
                    }
                }
                .pointerInput(Unit) { detectTapGestures { change((it.x / size.width).coerceIn(0f, 1f)) } }
                .pointerInput(Unit) {
                    detectHorizontalDragGestures { pointer, _ ->
                        pointer.consume()
                        change((pointer.position.x / size.width).coerceIn(0f, 1f))
                    }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            val knob = 34.dp
            Box(Modifier.fillMaxWidth().height(22.dp).clip(ChipShape).background(track).border(1.dp, Hairline, ChipShape))
            Box(
                Modifier
                    .offset(x = (maxWidth - knob) * value.coerceIn(0f, 1f))
                    .size(knob)
                    .shadow(6.dp, CircleShape)
                    .clip(CircleShape)
                    .background(TextPrimary)
                    .padding(4.dp)
                    .clip(CircleShape)
                    .background(thumb),
            )
        }
    }
}

internal fun hueTrack(guess: Hsv): Brush =
    Brush.horizontalGradient(List(13) { Color.hsv((it * 30f).coerceAtMost(360f), guess.s.coerceAtLeast(0.35f), guess.v.coerceAtLeast(0.6f)) })

internal fun satTrack(guess: Hsv): Brush =
    Brush.horizontalGradient(listOf(Hsv(guess.h, 0f, guess.v).toColor(), Hsv(guess.h, 1f, guess.v).toColor()))

internal fun valTrack(guess: Hsv): Brush =
    Brush.horizontalGradient(listOf(Color.Black, Hsv(guess.h, guess.s, 1f).toColor()))

/** Tap-anywhere spacer used by the reveal steps: "toca para continuar". */
@Composable
internal fun ContinueHint(onTap: () -> Unit) {
    val tap by rememberUpdatedState(onTap)
    Text(
        "Toca para continuar",
        color = TextTertiary,
        style = MaterialTheme.typography.labelLarge,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth().clip(ChipShape).pointerInput(Unit) { detectTapGestures { tap() } }.padding(12.dp),
    )
}

@Composable
internal fun Gap(height: androidx.compose.ui.unit.Dp) = Spacer(Modifier.height(height))
