package com.myself.app.mente

import kotlinx.serialization.Serializable
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

/*
 * Mente → Jogos: five short perception and memory games with points, streaks and levels.
 * Everything here is plain Kotlin with an injected Random, so levels and scores are testable.
 */

/** One free game. [id] is what an attempt stores as `exercise`. [lives] null means a fixed number of [rounds]. */
data class Jogo(
    val id: String,
    val title: String,
    val tagline: String,
    val howTo: String,
    val lives: Int?,
    val rounds: Int?,
)

val JOGOS: List<Jogo> = listOf(
    Jogo(
        "jogo-tom", "Tom certo",
        "Memoriza uma cor e refá-la de cabeça.",
        "Fixa a cor enquanto está no ecrã. Depois acerta o tom com os controlos: quanto mais perto, mais pontos.",
        lives = null, rounds = 5,
    ),
    Jogo(
        "jogo-intruso", "O intruso",
        "Um quadrado não é igual aos outros.",
        "Toca no quadrado diferente antes de a barra acabar. A cada nível há mais quadrados e a diferença encolhe.",
        lives = 3, rounds = null,
    ),
    Jogo(
        "jogo-chuva", "Chuva de pontos",
        "Os pontos caem um a um. Quantos foram?",
        "Conta os pontos à medida que caem e escolhe o total. Cada nível é mais rápido e as opções ficam mais próximas.",
        lives = 3, rounds = null,
    ),
    Jogo(
        "jogo-eco", "Eco",
        "As teclas acendem por ordem. Repete-as.",
        "Vê as teclas a acender e toca nelas pela mesma ordem. Cada acerto junta mais uma à cadeia.",
        lives = 3, rounds = null,
    ),
    Jogo(
        "jogo-ponteiro", "Ponteiro",
        "Fixa uma inclinação e devolve-a de memória.",
        "Vês um ponteiro inclinado durante uns segundos. Depois roda-o até ao mesmo ângulo.",
        lives = null, rounds = 5,
    ),
)

fun jogo(id: String): Jogo = JOGOS.first { it.id == id }

fun isJogo(id: String?): Boolean = id != null && JOGOS.any { it.id == id }

// ---------------------------------------------------------------------------------------------
// Run state: points, streak (série), level (nível) and lives.
// ---------------------------------------------------------------------------------------------

/** Accuracy (0–100) from which a round counts as a hit and keeps the streak going. */
const val GOOD_ACCURACY = 80

data class GameRun(
    val points: Int = 0,
    val streak: Int = 0,
    val bestStreak: Int = 0,
    val level: Int = 1,
    val lives: Int? = null,
    val rounds: Int? = null,
    val played: Int = 0,
    val hits: Int = 0,
    val accuracyTotal: Int = 0,
) {
    /** Out of lives, or every round played. */
    val over: Boolean get() = (lives != null && lives <= 0) || (rounds != null && played >= rounds)

    val lastLife: Boolean get() = lives == 1
}

fun newRun(jogo: Jogo, rounds: Int? = jogo.rounds): GameRun = GameRun(lives = jogo.lives, rounds = rounds)

/** Points for a hit: +10 % per hit already in the streak, up to +50 %. */
fun streakBonus(base: Int, streakBefore: Int): Int = base * (10 + streakBefore.coerceIn(0, 5)) / 10

/** Points a round would add, before it is recorded. */
fun GameRun.gain(base: Int, good: Boolean): Int = if (good) streakBonus(base, streak) else base.coerceAtLeast(0)

/**
 * Records one round. A hit grows the streak and, with [levelUp], the level. A miss ends the streak
 * and costs a life in games that have lives. Fixed-round games never show a level past the last round.
 */
fun GameRun.record(base: Int, good: Boolean, levelUp: Boolean = good, accuracy: Int? = null): GameRun {
    val nextStreak = if (good) streak + 1 else 0
    val raised = if (levelUp) level + 1 else level
    return copy(
        points = points + gain(base, good),
        streak = nextStreak,
        bestStreak = max(bestStreak, nextStreak),
        level = if (rounds != null) min(raised, rounds) else raised,
        lives = if (!good && lives != null) (lives - 1).coerceAtLeast(0) else lives,
        played = played + 1,
        hits = hits + if (good) 1 else 0,
        accuracyTotal = accuracyTotal + (accuracy ?: 0),
    )
}

/** A round scored by closeness (colour, angle): the accuracy is the points, 80 or more keeps the streak. */
fun GameRun.recordAccuracy(accuracy: Int): GameRun =
    record(accuracy.coerceIn(0, 100), good = accuracy >= GOOD_ACCURACY, levelUp = true, accuracy = accuracy.coerceIn(0, 100))

data class GameOutcome(
    val game: String,
    val points: Int,
    val bestStreak: Int,
    val level: Int,
    val played: Int,
    val hits: Int,
    /** Mean accuracy for colour and angle games; null for the others. */
    val accuracy: Int?,
)

fun GameRun.outcome(game: String, scoredByAccuracy: Boolean): GameOutcome = GameOutcome(
    game = game,
    points = points,
    bestStreak = bestStreak,
    level = if (rounds != null) played else level,
    played = played,
    hits = hits,
    accuracy = if (scoredByAccuracy && played > 0) (accuracyTotal.toDouble() / played).roundToInt() else null,
)

/** Best results for one game, kept in the Mente history file. */
@Serializable
data class GameBest(val points: Int = 0, val streak: Int = 0, val level: Int = 0, val plays: Int = 0)

fun GameBest?.updatedWith(outcome: GameOutcome): GameBest {
    val old = this ?: GameBest()
    return GameBest(
        points = max(old.points, outcome.points),
        streak = max(old.streak, outcome.bestStreak),
        level = max(old.level, outcome.level),
        plays = old.plays + 1,
    )
}

/** "Novo recorde!" when the old best is beaten, "Primeiro recorde!" on a first scoring game, else null. */
fun recordLabel(best: GameBest?, points: Int): String? = when {
    points <= 0 -> null
    best == null || best.plays == 0 -> "Primeiro recorde!"
    points > best.points -> "Novo recorde!"
    else -> null
}

/** One line for the attempt history, e.g. "1 240 pontos · série 6 · nível 7". */
fun gameDetail(outcome: GameOutcome): String = buildString {
    append(ptPoints(outcome.points))
    append(if (outcome.points == 1) " ponto" else " pontos")
    append(" · série ${outcome.bestStreak}")
    append(" · nível ${outcome.level}")
    outcome.accuracy?.let { append(" · $it %") }
}

/** Headline on the results card (a record gets its own badge on top). */
fun resultsTitle(outcome: GameOutcome): String = when {
    outcome.accuracy != null -> when {
        outcome.accuracy >= 90 -> "Precisão de relojoeiro."
        outcome.accuracy >= 75 -> "Bela pontaria."
        outcome.accuracy >= 50 -> "Bom aquecimento."
        else -> "Amanhã há mais."
    }
    outcome.level >= 10 -> "Que corrida."
    outcome.level >= 5 -> "Boa partida."
    else -> "Bom aquecimento."
}

/** Thousands with a narrow no-break space, as elsewhere in the app. */
fun ptPoints(value: Int): String {
    val digits = abs(value).toString().reversed().chunked(3).joinToString(" ").reversed()
    return if (value < 0) "-$digits" else digits
}

// ---------------------------------------------------------------------------------------------
// Verdicts: short, a little witty, never mean.
// ---------------------------------------------------------------------------------------------

enum class Tone { TOP, GOOD, OK, MISS }

data class Verdict(val text: String, val tone: Tone)

fun accuracyVerdict(accuracy: Int): Verdict = when {
    accuracy >= 97 -> Verdict("Na mouche.", Tone.TOP)
    accuracy >= 90 -> Verdict("Cirúrgico.", Tone.TOP)
    accuracy >= 80 -> Verdict("Olho de lince.", Tone.GOOD)
    accuracy >= 65 -> Verdict("Bem perto.", Tone.OK)
    accuracy >= 50 -> Verdict("Quase.", Tone.OK)
    accuracy >= 25 -> Verdict("Desviaste-te.", Tone.MISS)
    else -> Verdict("Noutra freguesia.", Tone.MISS)
}

private val HIT_WORDS = listOf("Certeiro.", "Apanhado.", "Isso mesmo.", "Bem visto.")

/** [timeLeft] is the share of the time bar still left (0–1), null for untimed rounds; [streak] is after the hit. */
fun hitVerdict(timeLeft: Float?, streak: Int, round: Int): Verdict = when {
    streak >= 5 && streak % 5 == 0 -> Verdict("Imparável.", Tone.TOP)
    timeLeft != null && timeLeft >= 0.7f -> Verdict("Relâmpago.", Tone.TOP)
    else -> Verdict(HIT_WORDS[round.mod(HIT_WORDS.size)], Tone.GOOD)
}

enum class Miss { WRONG, CLOSE, TIMEOUT, ORDER }

fun missVerdict(miss: Miss): Verdict = when (miss) {
    Miss.WRONG -> Verdict("Não era esse.", Tone.MISS)
    Miss.CLOSE -> Verdict("Por um triz.", Tone.MISS)
    Miss.TIMEOUT -> Verdict("O tempo voou.", Tone.MISS)
    Miss.ORDER -> Verdict("Trocaste a ordem.", Tone.MISS)
}

// ---------------------------------------------------------------------------------------------
// Colour: HSV in the game, CIEDE2000 in CIELAB (D65) to score how close two colours look.
// ΔE00 ≈ 1 is about the smallest difference people notice side by side; ≈ 2–3 at a glance.
// ---------------------------------------------------------------------------------------------

/** [h] 0–360, [s] and [v] 0–1. */
data class Hsv(val h: Float, val s: Float, val v: Float)

data class Lab(val l: Double, val a: Double, val b: Double)

fun Hsv.toRgb(): Triple<Double, Double, Double> {
    val hue = ((h % 360f) + 360f) % 360f
    val sat = s.coerceIn(0f, 1f).toDouble()
    val value = v.coerceIn(0f, 1f).toDouble()
    val c = value * sat
    val x = c * (1 - abs((hue / 60.0) % 2 - 1))
    val m = value - c
    val (r, g, b) = when {
        hue < 60 -> Triple(c, x, 0.0)
        hue < 120 -> Triple(x, c, 0.0)
        hue < 180 -> Triple(0.0, c, x)
        hue < 240 -> Triple(0.0, x, c)
        hue < 300 -> Triple(x, 0.0, c)
        else -> Triple(c, 0.0, x)
    }
    return Triple(r + m, g + m, b + m)
}

private fun linear(channel: Double): Double =
    if (channel <= 0.04045) channel / 12.92 else ((channel + 0.055) / 1.055).pow(2.4)

private fun labF(t: Double): Double {
    val d = 6.0 / 29.0
    return if (t > d * d * d) cbrt(t) else t / (3 * d * d) + 4.0 / 29.0
}

fun rgbToLab(r: Double, g: Double, b: Double): Lab {
    val lr = linear(r)
    val lg = linear(g)
    val lb = linear(b)
    val x = (0.4124564 * lr + 0.3575761 * lg + 0.1804375 * lb) / 0.95047
    val y = (0.2126729 * lr + 0.7151522 * lg + 0.0721750 * lb) / 1.0
    val z = (0.0193339 * lr + 0.1191920 * lg + 0.9503041 * lb) / 1.08883
    val fx = labF(x)
    val fy = labF(y)
    val fz = labF(z)
    return Lab(116 * fy - 16, 500 * (fx - fy), 200 * (fy - fz))
}

fun Hsv.toLab(): Lab = toRgb().let { (r, g, b) -> rgbToLab(r, g, b) }

private fun deg(rad: Double) = rad * 180.0 / PI
private fun rad(deg: Double) = deg * PI / 180.0

/** CIEDE2000 colour difference (Sharma, Wu and Dalal 2005). */
fun deltaE00(x: Lab, y: Lab): Double {
    val c1 = hypot(x.a, x.b)
    val c2 = hypot(y.a, y.b)
    val cBar = (c1 + c2) / 2
    val c7 = cBar.pow(7)
    val g = 0.5 * (1 - sqrt(c7 / (c7 + 25.0.pow(7))))
    val a1 = (1 + g) * x.a
    val a2 = (1 + g) * y.a
    val c1p = hypot(a1, x.b)
    val c2p = hypot(a2, y.b)
    fun hue(a: Double, b: Double): Double {
        if (a == 0.0 && b == 0.0) return 0.0
        val h = deg(atan2(b, a))
        return if (h < 0) h + 360 else h
    }
    val h1 = hue(a1, x.b)
    val h2 = hue(a2, y.b)
    val dL = y.l - x.l
    val dC = c2p - c1p
    val dh = when {
        c1p * c2p == 0.0 -> 0.0
        abs(h2 - h1) <= 180 -> h2 - h1
        h2 - h1 > 180 -> h2 - h1 - 360
        else -> h2 - h1 + 360
    }
    val dH = 2 * sqrt(c1p * c2p) * sin(rad(dh / 2))
    val lBar = (x.l + y.l) / 2
    val cBarP = (c1p + c2p) / 2
    val hBar = when {
        c1p * c2p == 0.0 -> h1 + h2
        abs(h1 - h2) <= 180 -> (h1 + h2) / 2
        h1 + h2 < 360 -> (h1 + h2 + 360) / 2
        else -> (h1 + h2 - 360) / 2
    }
    val t = 1 - 0.17 * cos(rad(hBar - 30)) + 0.24 * cos(rad(2 * hBar)) +
        0.32 * cos(rad(3 * hBar + 6)) - 0.20 * cos(rad(4 * hBar - 63))
    val dTheta = 30 * exp(-((hBar - 275) / 25).pow(2))
    val cp7 = cBarP.pow(7)
    val rc = 2 * sqrt(cp7 / (cp7 + 25.0.pow(7)))
    val sl = 1 + 0.015 * (lBar - 50).pow(2) / sqrt(20 + (lBar - 50).pow(2))
    val sc = 1 + 0.045 * cBarP
    val sh = 1 + 0.015 * cBarP * t
    val rt = -sin(rad(2 * dTheta)) * rc
    val l = dL / sl
    val c = dC / sc
    val h = dH / sh
    return sqrt(l * l + c * c + h * h + rt * c * h)
}

fun deltaE(a: Hsv, b: Hsv): Double = deltaE00(a.toLab(), b.toLab())

/** 100 for the same colour, 4 points less per unit of ΔE00 (ΔE 5 → 80, ΔE 25 → 0). */
fun colourAccuracy(target: Hsv, guess: Hsv): Int = (100 - 4 * deltaE(target, guess)).roundToInt().coerceIn(0, 100)

// ---------------------------------------------------------------------------------------------
// Tom certo
// ---------------------------------------------------------------------------------------------

enum class Dial { HUE, SAT, VAL }

data class TomRound(val level: Int, val target: Hsv, val start: Hsv, val dials: List<Dial>, val memorizeMs: Long)

/** Level 1–2: hue only. Level 3: hue and intensity. Level 4+: hue, intensity and brightness. Less time to look as it goes. */
fun tomDials(level: Int): List<Dial> = when {
    level <= 2 -> listOf(Dial.HUE)
    level == 3 -> listOf(Dial.HUE, Dial.SAT)
    else -> listOf(Dial.HUE, Dial.SAT, Dial.VAL)
}

fun tomMemorizeMs(level: Int): Long = when (level) {
    1 -> 3000L
    2, 3 -> 2500L
    4 -> 2000L
    else -> 1500L
}

fun tomRound(level: Int, random: Random): TomRound {
    val target = Hsv(
        h = random.nextFloat() * 360f,
        s = 0.45f + random.nextFloat() * 0.45f,
        v = 0.55f + random.nextFloat() * 0.4f,
    )
    val dials = tomDials(level)
    val shift = 60f + random.nextFloat() * 240f
    val s = if (Dial.SAT in dials) {
        if (target.s > 0.67f) 0.25f + random.nextFloat() * 0.15f else 0.8f + random.nextFloat() * 0.15f
    } else target.s
    val v = if (Dial.VAL in dials) {
        if (target.v > 0.75f) 0.4f + random.nextFloat() * 0.15f else 0.85f + random.nextFloat() * 0.12f
    } else target.v
    return TomRound(level, target, Hsv((target.h + shift) % 360f, s, v), dials, tomMemorizeMs(level))
}

// ---------------------------------------------------------------------------------------------
// O intruso
// ---------------------------------------------------------------------------------------------

data class IntrusoBoard(
    val level: Int,
    val side: Int,
    val base: Hsv,
    val odd: Hsv,
    val oddIndex: Int,
    val deltaE: Double,
    val seconds: Int,
)

fun intrusoSide(level: Int): Int = when {
    level <= 2 -> 3
    level <= 5 -> 4
    level <= 9 -> 5
    else -> 6
}

/** The colour gap asked for at each level, in ΔE00: 22 at level 1, about 18 % less per level, never under 1.5. */
fun intrusoTarget(level: Int): Double = max(1.5, 22.0 * 0.82.pow(level - 1))

fun intrusoSeconds(level: Int): Int = when {
    level <= 5 -> 10
    level <= 10 -> 8
    else -> 6
}

/**
 * Moves [base] along one of hue, intensity or brightness until it is [target] ΔE00 away.
 * Bisection on the size of the move; turns round when the first direction runs out of room.
 */
fun shiftedColour(base: Hsv, target: Double, axis: Dial, sign: Int): Hsv {
    fun apply(t: Float, dir: Int): Hsv = when (axis) {
        Dial.HUE -> base.copy(h = ((base.h + dir * t * 90f) % 360f + 360f) % 360f)
        Dial.SAT -> base.copy(s = (base.s + dir * t).coerceIn(0f, 1f))
        Dial.VAL -> base.copy(v = (base.v + dir * t).coerceIn(0f, 1f))
    }
    fun room(dir: Int) = deltaE(base, apply(1f, dir))
    val dir = if (room(sign) >= target) sign else if (room(-sign) >= target) -sign else if (room(sign) >= room(-sign)) sign else -sign
    if (room(dir) <= target) return apply(1f, dir)
    var lo = 0f
    var hi = 1f
    repeat(32) {
        val mid = (lo + hi) / 2
        if (deltaE(base, apply(mid, dir)) < target) lo = mid else hi = mid
    }
    return apply(hi, dir)
}

fun intrusoBoard(level: Int, random: Random): IntrusoBoard {
    val side = intrusoSide(level)
    val base = Hsv(
        h = random.nextFloat() * 360f,
        s = 0.35f + random.nextFloat() * 0.45f,
        v = 0.5f + random.nextFloat() * 0.35f,
    )
    val target = intrusoTarget(level)
    val sign = if (random.nextBoolean()) 1 else -1
    // Hue, intensity or brightness in a random order; the first that can reach the gap wins.
    val tries = Dial.entries.shuffled(random).map { shiftedColour(base, target, it, sign) }
    val odd = tries.firstOrNull { abs(deltaE(base, it) - target) < 0.05 } ?: tries.maxBy { deltaE(base, it) }
    return IntrusoBoard(level, side, base, odd, random.nextInt(side * side), deltaE(base, odd), intrusoSeconds(level))
}

/** Base points for finding the odd tile, plus up to 10 for speed. */
fun intrusoPoints(level: Int, timeLeft: Float): Int = 10 + 5 * level + (10 * timeLeft.coerceIn(0f, 1f)).roundToInt()

// ---------------------------------------------------------------------------------------------
// Chuva de pontos
// ---------------------------------------------------------------------------------------------

/** A dot on the board, 0–1 coordinates. [counted] false is a hollow ring that does not count. */
data class Drop(val x: Float, val y: Float, val counted: Boolean)

data class ChuvaRound(
    val level: Int,
    val drops: List<Drop>,
    val answer: Int,
    val options: List<Int>,
    val intervalMs: Long,
)

fun chuvaCountRange(level: Int): IntRange = (3 + level).coerceAtMost(22)..(5 + 2 * level).coerceAtMost(30)

fun chuvaIntervalMs(level: Int): Long = max(150, 650 - 50 * (level - 1)).toLong()

/** From level 4 hollow rings fall too and must be left out of the count. */
fun chuvaDecoys(level: Int): Int = if (level < 4) 0 else min(level - 3, 6)

/** Distance between the answer options: they creep closer as the levels go up. */
fun chuvaGap(level: Int): Int = when {
    level <= 2 -> 3
    level <= 5 -> 2
    else -> 1
}

/** Four distinct options in steps of [gap], all at least 1, one of them [answer], not always in the same place. */
fun chuvaOptions(answer: Int, gap: Int, random: Random): List<Int> {
    val step = gap.coerceAtLeast(1)
    val maxBelow = ((answer - 1) / step).coerceAtMost(3)
    val below = random.nextInt(0, maxBelow + 1)
    val first = answer - below * step
    return List(4) { first + it * step }
}

/** Points spread over the board with at least [minGap] between them; the gap relaxes if the board is too full. */
fun scatter(count: Int, minGap: Float, random: Random): List<Pair<Float, Float>> {
    val placed = mutableListOf<Pair<Float, Float>>()
    var gap = minGap
    while (placed.size < count) {
        var tries = 0
        var done = false
        while (tries < 300 && !done) {
            val x = 0.08f + random.nextFloat() * 0.84f
            val y = 0.08f + random.nextFloat() * 0.84f
            if (placed.none { hypot((it.first - x).toDouble(), (it.second - y).toDouble()) < gap }) {
                placed += x to y
                done = true
            }
            tries++
        }
        if (!done) gap *= 0.85f
    }
    return placed
}

fun chuvaRound(level: Int, random: Random): ChuvaRound {
    val range = chuvaCountRange(level)
    val answer = random.nextInt(range.first, range.last + 1)
    val decoys = chuvaDecoys(level)
    val total = answer + decoys
    val spots = scatter(total, if (total <= 20) 0.12f else 0.1f, random)
    val kinds = (List(answer) { true } + List(decoys) { false }).shuffled(random).toMutableList()
    // The first drop is always a real one, so the count starts at once.
    if (!kinds.first()) {
        val swap = kinds.indexOfFirst { it }
        kinds[0] = true
        kinds[swap] = false
    }
    val drops = spots.mapIndexed { index, (x, y) -> Drop(x, y, kinds[index]) }
    return ChuvaRound(level, drops, answer, chuvaOptions(answer, chuvaGap(level), random), chuvaIntervalMs(level))
}

fun chuvaPoints(level: Int): Int = 10 + 5 * level

// ---------------------------------------------------------------------------------------------
// Eco
// ---------------------------------------------------------------------------------------------

fun ecoPads(level: Int): Int = when {
    level <= 3 -> 4
    level <= 7 -> 6
    else -> 9
}

fun ecoLength(level: Int): Int = level + 2

fun ecoOnMs(level: Int): Long = max(240, 560 - 30 * (level - 1)).toLong()

fun ecoGapMs(level: Int): Long = max(100, 220 - 12 * (level - 1)).toLong()

/** A chain over [pads] keys that never lights the same key twice in a row. */
fun ecoChain(length: Int, pads: Int, random: Random): List<Int> {
    val chain = mutableListOf<Int>()
    while (chain.size < length) {
        val next = random.nextInt(pads)
        if (chain.lastOrNull() != next) chain += next
    }
    return chain
}

fun ecoPoints(length: Int): Int = 10 * length

// ---------------------------------------------------------------------------------------------
// Ponteiro
// ---------------------------------------------------------------------------------------------

data class PonteiroRound(
    val level: Int,
    val target: Float,
    val start: Float,
    val memorizeMs: Long,
    val guides: Boolean,
    /** A square frame tilted this many degrees behind the line (rod-and-frame effect); 0 for none. */
    val frameTilt: Float,
)

/** How far apart two line tilts are, in degrees: lines repeat every 180°, so 0–90. */
fun angleOff(a: Float, b: Float): Float {
    val d = (((a - b) % 180f) + 180f) % 180f
    return min(d, 180f - d)
}

/** 100 for the same tilt, 4 points less per degree (5° → 80, 25° → 0). */
fun angleAccuracy(off: Float): Int = (100 - 4 * off).roundToInt().coerceIn(0, 100)

fun ponteiroMemorizeMs(level: Int): Long = when (level) {
    1 -> 2500L
    2, 3 -> 2000L
    4 -> 1500L
    else -> 1200L
}

/** Guide lines help on levels 1–2; from level 4 a tilted frame pulls the eye. Easy tilts near 0° and 90° stop at level 3. */
fun ponteiroRound(level: Int, random: Random): PonteiroRound {
    var target: Float
    do {
        target = random.nextFloat() * 180f
    } while (level >= 3 && (angleOff(target, 0f) < 6f || angleOff(target, 90f) < 6f))
    var start: Float
    do {
        start = random.nextFloat() * 180f
    } while (angleOff(start, target) < 30f)
    val tilt = if (level >= 4) (8f + random.nextFloat() * 12f) * (if (random.nextBoolean()) 1f else -1f) else 0f
    return PonteiroRound(level, target, start, ponteiroMemorizeMs(level), guides = level <= 2, frameTilt = tilt)
}

/** Tilt of a drag point around the dial centre, as a line angle 0–180 (0 is horizontal, counter-clockwise up). */
fun dragAngle(dx: Float, dy: Float): Float {
    val a = (-atan2(dy.toDouble(), dx.toDouble()) * 180.0 / PI).toFloat()
    return ((a % 180f) + 180f) % 180f
}
