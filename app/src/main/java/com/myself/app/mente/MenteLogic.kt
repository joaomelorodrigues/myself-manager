package com.myself.app.mente

import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.first
import kotlin.random.Random

internal object MentePace {
    var fast: Boolean = false
    private var generation = 0
    private val steps = MutableSharedFlow<Int>(replay = 1, extraBufferCapacity = 8)
    fun count(full: Int, quick: Int = 2): Int = if (fast) quick else full
    fun step() { steps.tryEmit(++generation) }
    fun reset() {
        generation = 0
        steps.tryEmit(0)
    }

    suspend fun hold(ms: Long) {
        if (!fast) {
            delay(ms)
            return
        }
        val start = generation
        steps.first { it != start }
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

fun sameCells(a: List<Pair<Int, Int>>, b: List<Pair<Int, Int>>): Boolean = a.map { it.first to it.second }.toSet() == b.toSet()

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

fun greatestName(chain: List<String>): String = chain.first()

fun spanLettersShown(letters: List<Char>): String = letters.joinToString(" ")

fun multitaskCost(singleHits: Int, singleChances: Int, dualHits: Int, dualChances: Int): Double {
    val single = if (singleChances == 0) 1.0 else singleHits.toDouble() / singleChances
    val dual = if (dualChances == 0) 1.0 else dualHits.toDouble() / dualChances
    return ((single - dual).coerceAtLeast(0.0) * 100)
}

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
    return if (original % 1f == 0f) original.toInt().toString() else original.toInt().toString()
}
