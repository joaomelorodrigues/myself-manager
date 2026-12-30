package com.myselfmanager.app.mind

import com.myselfmanager.app.export.LisbonTime
import com.myselfmanager.app.platform.formatFixed
import com.myselfmanager.app.platform.pad2
import com.myselfmanager.app.platform.stripAccents
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.datetime.toLocalDateTime
import kotlin.random.Random
import kotlin.time.Instant
import kotlin.time.TimeSource

internal object MindPace {
    var fast: Boolean = false
    private var generation = 0
    private val steps = MutableSharedFlow<Int>(replay = 1, extraBufferCapacity = 8)

    /**
     * True while the "Leave the exercise?" dialog is open or the app is not on screen.
     * Every game clock goes through [hold], so a round cannot finish (and be saved) behind the dialog.
     */
    val paused = MutableStateFlow(false)

    fun count(full: Int, quick: Int = 2): Int = if (fast) quick else full
    fun step() { steps.tryEmit(++generation) }
    fun reset() {
        generation = 0
        steps.tryEmit(0)
        paused.value = false
    }

    /** Waits [ms] of unpaused time: a pause mid-wait keeps what is left for after it. */
    suspend fun hold(ms: Long) {
        if (!fast) {
            var left = ms
            while (left > 0) {
                paused.first { !it }
                val start = TimeSource.Monotonic.markNow()
                val interrupted = withTimeoutOrNull(left) { paused.first { it } } != null
                if (!interrupted) return
                left -= start.elapsedNow().inWholeMilliseconds
            }
            return
        }
        val start = generation
        steps.first { it != start }
        paused.first { !it }
    }
}

fun nBackMatch(index: Int, n: Int, cells: List<Int>, letters: List<Char>): Boolean =
    index >= n && cells[index] == cells[index - n] && letters[index] == letters[index - n]

fun nBackSequence(total: Int, n: Int, random: Random): Pair<List<Int>, List<Char>> {
    val cells = MutableList(total) { random.nextInt(9) }
    val letters = MutableList(total) { ('A'..'H').random(random) }
    for (i in n until total) {
        if (random.nextFloat() < 0.45f) {
            cells[i] = cells[i - n]
            letters[i] = letters[i - n]
        }
    }
    return cells to letters
}

fun stroopIsInk(button: String, inkName: String): Boolean = button == inkName

fun corsiSequence(span: Int, random: Random): List<Int> {
    val seq = mutableListOf<Int>()
    while (seq.size < span) {
        val next = random.nextInt(9)
        if (seq.lastOrNull() != next) seq += next
    }
    return seq
}

fun schulteHit(value: Int, next: Int): Boolean = value == next

fun sameCells(a: List<Pair<Int, Int>>, b: List<Pair<Int, Int>>): Boolean = a.toSet() == b.toSet()

fun mirrorIsRotation(shape: List<Pair<Int, Int>>): Boolean {
    val mirrored = mirrorOf(shape)
    var turned = shape
    repeat(4) {
        if (sameCells(turned, mirrored)) return true
        turned = rotateOf(turned)
    }
    return false
}

fun rotateOf(cells: List<Pair<Int, Int>>): List<Pair<Int, Int>> {
    val rotated = cells.map { (x, y) -> y to -x }
    val minX = rotated.minOf { it.first }
    val minY = rotated.minOf { it.second }
    return rotated.map { (x, y) -> x - minX to y - minY }
}

fun mirrorOf(cells: List<Pair<Int, Int>>): List<Pair<Int, Int>> {
    val maxX = cells.maxOf { it.first }
    return cells.map { (x, y) -> maxX - x to y }
}

fun probeColors(base: List<Int>, probe: Int, changed: Boolean, replacement: Int): List<Int> {
    if (!changed) return base
    return base.mapIndexed { index, color -> if (index == probe) replacement else color }
}

fun motTargetsMatch(picked: Set<Int>, targets: Set<Int>): Boolean = picked == targets

fun multitaskCost(singleHits: Int, singleChances: Int, dualHits: Int, dualChances: Int): Double {
    val single = if (singleChances == 0) 1.0 else singleHits.toDouble() / singleChances
    val dual = if (dualChances == 0) 1.0 else dualHits.toDouble() / dualChances
    return ((single - dual).coerceAtLeast(0.0) * 100)
}

/** Signal hits after taking off taps when no signal was showing, so tapping blindly does not pay. */
fun fairHits(hits: Int, falseTaps: Int): Int = (hits - falseTaps).coerceAtLeast(0)

/** Whether the ball sits inside the lane, both as 0..1 positions on the track used by the multitasking game. */
fun laneHit(lane: Float, ball: Float): Boolean {
    val laneStart = ((lane - 0.05f) / 0.75f).coerceIn(0f, 1f) * (1f - LANE_WIDTH)
    val ballCentre = ((ball - 0.1f) / 0.8f).coerceIn(0f, 1f) * (1f - BALL_WIDTH) + BALL_WIDTH / 2f
    return ballCentre in laneStart..(laneStart + LANE_WIDTH)
}

internal const val LANE_WIDTH = 0.28f
private const val BALL_WIDTH = 0.08f

/** N-back score: the N you held (70 % or more), else one below it. The next level is separate. */
fun nBackScore(n: Int, percent: Int): Int = if (percent >= 70) n else (n - 1).coerceAtLeast(0)

/** Day of an attempt in Lisbon. Attempts are stored as UTC instants; a 00:30 session in summer is still today. */
fun attemptDay(at: String): String = runCatching {
    Instant.parse(at).toLocalDateTime(LisbonTime.zone).date.toString()
}.getOrElse { at.take(10) }

fun nextSessionStep(queue: List<String>, step: Int): Pair<Int, String>? {
    if (queue.isEmpty() || step >= queue.lastIndex) return null
    val next = step + 1
    return next to queue[next]
}

fun stepBall(x: Float, y: Float, sx: Float, sy: Float, speed: Float): FloatArray {
    var nx = x + sx * speed
    var ny = y + sy * speed
    var nsx = sx
    var nsy = sy
    if (nx < 0.08f || nx > 0.92f) nsx = -sx
    if (ny < 0.08f || ny > 0.92f) nsy = -sy
    nx = nx.coerceIn(0.08f, 0.92f)
    ny = ny.coerceIn(0.08f, 0.92f)
    return floatArrayOf(nx, ny, nsx, nsy)
}

fun motRing(index: Int, count: Int): Pair<Float, Float> {
    val angle = index * 6.2831855f / count.coerceAtLeast(1)
    return (0.5f + kotlin.math.cos(angle) * 0.32f) to (0.5f + kotlin.math.sin(angle) * 0.32f)
}

fun chartScores(scores: List<Float>): List<Float> {
    if (scores.isEmpty()) return emptyList()
    val floor = scores.min().coerceAtMost(0f)
    val pad = if (floor < 0f) 1f else 0f
    return scores.map { it - floor + pad }
}

fun chartScoreLabel(shown: Float, scores: List<Float>): String {
    val floor = (scores.minOrNull() ?: 0f).coerceAtMost(0f)
    val pad = if (floor < 0f) 1f else 0f
    val original = shown + floor - pad
    return if (original % 1f == 0f) original.toInt().toString() else oneDecimal(original.toDouble())
}

/** One decimal place, with a point: "1.5". */
fun oneDecimal(value: Double): String = formatFixed(value, 1)

/** Mean of the slow condition minus the fast one. Null when either side has no correct answers yet. */
fun reactionCost(slow: List<Long>, fast: List<Long>): Double? {
    if (slow.isEmpty() || fast.isEmpty()) return null
    return slow.average() - fast.average()
}

/**
 * Cowan's K for single-probe change detection: set size × (hit rate − false-alarm rate).
 * Hits are "Changed" on a changed trial; false alarms are "Changed" on an unchanged one.
 */
fun cowanK(setSize: Int, hits: Int, changeTrials: Int, falseAlarms: Int, sameTrials: Int): Double {
    val hitRate = if (changeTrials == 0) 0.0 else hits.toDouble() / changeTrials
    val faRate = if (sameTrials == 0) 0.0 else falseAlarms.toDouble() / sameTrials
    return (setSize * (hitRate - faRate)).coerceAtLeast(0.0)
}

/** Typed recall: case, accents and extra spaces do not count against the answer. */
fun sameAnswer(typed: String, expected: String): Boolean = foldAnswer(typed) == foldAnswer(expected) && foldAnswer(expected).isNotEmpty()

private fun foldAnswer(text: String): String =
    stripAccents(text.trim().lowercase())
        .replace(Regex("\\s+"), " ")

/** Where the circles appear in a prospective-memory round: never first, never back to back, not always last. */
fun prospectiveCues(total: Int, random: Random): Set<Int> {
    if (total <= 3) return setOf((total - 1).coerceAtLeast(0))
    val wanted = if (total >= 8) 2 else 1
    val picked = mutableSetOf<Int>()
    var guard = 0
    while (picked.size < wanted && guard < 100) {
        val at = 1 + random.nextInt(total - 1)
        if (picked.none { kotlin.math.abs(it - at) < 2 }) picked += at
        guard++
    }
    return picked
}

/** Hits on circles minus taps on neutral symbols, as a percentage of circles. */
fun prospectiveScore(hits: Int, cues: Int, falseAlarms: Int): Double {
    if (cues == 0) return 0.0
    return ((hits - falseAlarms).coerceAtLeast(0) * 100.0 / cues)
}

/** The rhythm exercise stops after this many check-ins even if it never settles. */
fun handsCheckIns(fast: Boolean): Int = if (fast) 3 else 8

fun plural(count: Int, one: String, many: String): String = if (count == 1) "1 $one" else "$count $many"

/** Seconds left on a timed exercise, as "m:ss". */
fun minutesSeconds(seconds: Int): String = "${seconds / 60}:${pad2(seconds % 60)}"
