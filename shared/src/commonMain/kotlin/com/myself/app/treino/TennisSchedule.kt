package com.myself.app.treino

import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.isoDayNumber

/** Wednesday and Friday until he picks something else. */
val DEFAULT_TENNIS: Set<DayOfWeek> = setOf(DayOfWeek.WEDNESDAY, DayOfWeek.FRIDAY)

private val SHORT_DAYS = listOf("Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom")
private val LONG_DAYS = listOf("segunda", "terça", "quarta", "quinta", "sexta", "sábado", "domingo")

fun Set<DayOfWeek>.blockedIndices(): Set<Int> = map { it.isoDayNumber - 1 }.toSet()

/**
 * Moves gym sessions off tennis weekdays.
 *
 * A session that already falls on a free day stays there. Sessions that land on
 * tennis move, in the same order, onto free days. The placement keeps the
 * weekly session count when enough days remain, and prefers a longer gap
 * between sessions over stacking them. If tennis leaves too few days, the
 * later colliding sessions are the ones left out.
 */
fun adaptPattern(pattern: List<Int>, blocked: Set<Int>): List<Int> {
    if (pattern.size != 7 || blocked.isEmpty()) return pattern
    val sessions = pattern.mapIndexedNotNull { index, slot -> if (slot >= 0) index to slot else null }
    if (sessions.isEmpty() || sessions.none { it.first in blocked }) return pattern
    val kept = sessions.filter { it.first !in blocked }
    val moved = sessions.filter { it.first in blocked }
    val free = (0..6).filter { day -> day !in blocked && kept.none { it.first == day } }
    val placing = moved.take(free.size)
    if (placing.isEmpty()) return pattern.mapIndexed { index, slot -> if (index in blocked) -1 else slot }
    var best: List<Int>? = null
    var bestRank: Rank? = null
    var bestDays: List<Int>? = null
    for (combo in combinations(free, placing.size)) {
        val days = combo.sorted()
        val result = MutableList(7) { -1 }
        kept.forEach { (index, slot) -> result[index] = slot }
        days.zip(placing).forEach { (day, session) -> result[day] = session.second }
        val rank = rankOf(result, days.zip(placing) { day, session -> day to session.first })
        val better = bestRank == null || rank < bestRank || (rank == bestRank && bestDays != null && earlierDays(days, bestDays!!))
        if (better) {
            best = result
            bestRank = rank
            bestDays = days
        }
    }
    return best ?: pattern
}

fun gymDayLine(pattern: List<Int>): String {
    val names = pattern.mapIndexedNotNull { index, slot -> if (slot >= 0) LONG_DAYS[index] else null }
    if (names.isEmpty()) return "Não sobra nenhum dia para o ginásio."
    val list = if (names.size == 1) names.first() else names.dropLast(1).joinToString(", ") + " e " + names.last()
    return "Ginásio: $list."
}

fun sessionChipLabel(program: TrainingProgram, dayId: String, tennis: Set<DayOfWeek>): String {
    val pattern = adaptPattern(program.pattern, tennis.blockedIndices())
    val hits = pattern.mapIndexedNotNull { index, slot ->
        if (program.days.getOrNull(slot)?.id == dayId) SHORT_DAYS[index] else null
    }
    return if (hits.isEmpty()) "—" else hits.joinToString(" · ")
}

fun droppedSessionCount(pattern: List<Int>, blocked: Set<Int>): Int {
    val adapted = adaptPattern(pattern, blocked)
    return pattern.count { it >= 0 } - adapted.count { it >= 0 }
}

private data class Rank(
    val minGap: Int,
    val longest: Int,
    val pairs: Int,
    val uneven: Long,
    val distance: Int,
) : Comparable<Rank> {
    override fun compareTo(other: Rank): Int = compareValuesBy(
        this,
        other,
        { -it.minGap },
        { it.longest },
        { it.pairs },
        { it.uneven },
        { it.distance },
    )
}

private fun rankOf(pattern: List<Int>, moves: List<Pair<Int, Int>>): Rank {
    val days = pattern.mapIndexedNotNull { index, slot -> if (slot >= 0) index else null }
    val gaps = circularGaps(days)
    val ideal = if (gaps.isEmpty()) 0.0 else 700.0 / gaps.size
    val uneven = gaps.sumOf { gap ->
        val delta = gap * 100.0 - ideal
        (delta * delta).toLong()
    }
    val distance = moves.sumOf { (to, from) ->
        val raw = kotlin.math.abs(to - from)
        minOf(raw, 7 - raw)
    }
    return Rank(
        minGap = gaps.minOrNull() ?: 0,
        longest = longestRun(days),
        pairs = gaps.count { it == 1 },
        uneven = uneven,
        distance = distance,
    )
}

private fun circularGaps(days: List<Int>): List<Int> {
    if (days.isEmpty()) return emptyList()
    if (days.size == 1) return listOf(7)
    val sorted = days.sorted()
    val gaps = sorted.zipWithNext { left, right -> right - left }.toMutableList()
    gaps += sorted.first() + 7 - sorted.last()
    return gaps
}

private fun longestRun(days: List<Int>): Int {
    val set = days.toSet()
    var best = 0
    for (start in set) {
        if ((start + 6) % 7 in set) continue
        var length = 0
        var cursor = start
        while (cursor in set) {
            length++
            cursor = (cursor + 1) % 7
        }
        best = maxOf(best, length)
    }
    return best
}

private fun earlierDays(left: List<Int>, right: List<Int>): Boolean {
    for (index in 0 until minOf(left.size, right.size)) {
        if (left[index] != right[index]) return left[index] < right[index]
    }
    return left.size < right.size
}

private fun <T> combinations(items: List<T>, count: Int): List<List<T>> {
    if (count == 0) return listOf(emptyList())
    if (items.size < count) return emptyList()
    val out = mutableListOf<List<T>>()
    fun walk(start: Int, chosen: List<T>) {
        if (chosen.size == count) {
            out += chosen
            return
        }
        for (index in start..items.size - (count - chosen.size)) {
            walk(index + 1, chosen + items[index])
        }
    }
    walk(0, emptyList())
    return out
}
