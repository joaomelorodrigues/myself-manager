package com.myselfmanager.app.server

/*
 * Things a person puts in an order with a finger (a list's items, a section's tasks), kept on the
 * Myself Manager Server entry by entry: the order is a place each ([ranked]) rather than where each is in
 * the file, so a drag changes one entry. And the page's changes put onto a file that a sync
 * changed meanwhile ([mergeById]), so neither is lost.
 */

/**
 * Each thing with a place ([pos]) that agrees with the order it is in, group by group ([group]:
 * a list, a section): the longest run already in order keeps its places, and the others (new,
 * dragged, or from a file older than places) get one between their neighbours ([placed]). The
 * same list when nothing had to change.
 */
fun <T> List<T>.ranked(group: (T) -> Any?, pos: (T) -> Double?, place: (T, Double) -> T): List<T> {
    val moved = HashMap<Int, Double>()
    withIndex().groupBy { group(it.value) }.values.forEach { members ->
        val places = placed(members.map { pos(it.value) })
        members.forEachIndexed { at, indexed -> if (places[at] != pos(indexed.value)) moved[indexed.index] = places[at] }
    }
    if (moved.isEmpty()) return this
    return mapIndexed { index, one -> moved[index]?.let { place(one, it) } ?: one }
}

/**
 * Places for things in this order, given the ones they have ([old], null for none): those in the
 * longest increasing run keep theirs; each other one goes evenly between its kept neighbours, one
 * after the last, or one before the first. When there is no room left between two (dragged between
 * the same two very many times), they are all numbered again: 1, 2, 3…
 */
fun placed(old: List<Double?>): List<Double> {
    val keep = increasingRun(old)
    val out = DoubleArray(old.size)
    var start = 0
    while (start < old.size) {
        if (keep[start]) {
            out[start] = old[start]!!
            start++
            continue
        }
        var end = start
        while (end < old.size && !keep[end]) end++
        val low = if (start > 0) out[start - 1] else null
        val high = if (end < old.size) old[end] else null
        val count = end - start
        for (n in 1..count) {
            out[start + n - 1] = when {
                low != null && high != null -> low + (high - low) * n / (count + 1)
                low != null -> low + n
                high != null -> high - (count + 1 - n)
                else -> n.toDouble()
            }
        }
        start = end
    }
    if ((1 until out.size).any { out[it] <= out[it - 1] }) return List(out.size) { it + 1.0 }
    return out.toList()
}

/** Which of [values] make the longest strictly increasing run (nulls and non-numbers never do). */
private fun increasingRun(values: List<Double?>): BooleanArray {
    val tails = ArrayList<Int>()
    val previous = IntArray(values.size) { -1 }
    for (index in values.indices) {
        val value = values[index]?.takeIf { it.isFinite() } ?: continue
        var low = 0
        var high = tails.size
        while (low < high) {
            val middle = (low + high) / 2
            if (values[tails[middle]]!! < value) low = middle + 1 else high = middle
        }
        if (low > 0) previous[index] = tails[low - 1]
        if (low == tails.size) tails.add(index) else tails[low] = index
    }
    val keep = BooleanArray(values.size)
    var at = tails.lastOrNull() ?: -1
    while (at >= 0) {
        keep[at] = true
        at = previous[at]
    }
    return keep
}

/**
 * Each group's things in the order of their places (two at the same place by [id], the same on
 * every phone; those without one last, as they were); the groups stay in the order they first
 * appear. The same list when it already was.
 */
fun <T> List<T>.inPlaceOrder(group: (T) -> Any?, pos: (T) -> Double?, id: (T) -> String): List<T> {
    val sorted = groupBy(group).values.flatMap { members ->
        members.withIndex().sortedWith { a, b ->
            val first = pos(a.value)
            val second = pos(b.value)
            when {
                first == null && second == null -> a.index.compareTo(b.index)
                first == null -> 1
                second == null -> -1
                first != second -> first.compareTo(second)
                else -> id(a.value).compareTo(id(b.value))
            }
        }.map { it.value }
    }
    return if (sorted == this) this else sorted
}

/**
 * What a page changed from [base] to [mine], put onto [current] (as a sync may have left it): each
 * thing changed on the page is the page's (gone when it deleted it, back when it changed one the
 * sync deleted), every other is as [current] has it. One new on the page goes after [current]'s.
 * [current] itself when the page changed nothing.
 */
fun <T> mergeById(current: List<T>, base: List<T>, mine: List<T>, id: (T) -> String): List<T> {
    val before = base.associateBy(id)
    val after = mine.associateBy(id)
    val changed = (before.keys + after.keys).filter { before[it] != after[it] }.toSet()
    if (changed.isEmpty()) return current
    val kept = current.mapNotNull { one -> if (id(one) in changed) after[id(one)] else one }
    val there = current.map(id).toSet()
    return kept + mine.filter { id(it) in changed && id(it) !in there }
}
