package com.myself.app.workout

import com.myself.app.platform.isAfter
import com.myself.app.platform.isBefore
import com.myself.app.platform.minusDays
import kotlinx.datetime.LocalDate
import kotlinx.datetime.daysUntil
import kotlinx.datetime.isoDayNumber

enum class DayMark { DONE, MISSED, TODAY, AHEAD }

data class CalendarCell(
    val week: Int,
    val dayId: String,
    val date: LocalDate,
    val mark: DayMark,
)

data class SessionRecap(
    val volumeKg: Double,
    val setsDone: Int,
    val setsPlanned: Int,
    val prs: List<String>,
)

fun sessionVolume(session: WorkoutSession): Double =
    session.exercises.sumOf { exercise ->
        exercise.sets.filter { it.done }.sumOf { set -> (set.kg ?: 0.0) * (set.reps ?: 0) }
    }

fun personalRecords(session: WorkoutSession, earlier: List<WorkoutSession>): List<String> =
    session.exercises.mapNotNull { exercise ->
        val best = exercise.sets.filter { it.done }.mapNotNull { it.kg }.maxOrNull() ?: return@mapNotNull null
        val previousBest = earlier
            .flatMap { it.exercises }
            .filter { it.id == exercise.id }
            .flatMap { it.sets }
            .mapNotNull { it.kg }
            .maxOrNull()
        if (previousBest == null || best > previousBest) {
            "${exercise.name} · ${formatKg(best)} kg"
        } else {
            null
        }
    }

fun recap(session: WorkoutSession, earlier: List<WorkoutSession>): SessionRecap = SessionRecap(
    volumeKg = sessionVolume(session),
    setsDone = session.exercises.sumOf { exercise -> exercise.sets.count { it.done } },
    setsPlanned = session.exercises.sumOf { it.sets.size },
    prs = personalRecords(session, earlier),
)

/**
 * Finished sessions that count for [program] from [start]: its own and those of the plans it
 * replaced (the first gym plans for the gym plan, the first at-home plans for the home plan).
 * Their week numbers carry on, since a replaced plan keeps its start date.
 */
fun sessionsOfPlan(history: List<WorkoutSession>, program: TrainingProgram, start: LocalDate): List<WorkoutSession> =
    history.filter { session ->
        val date = runCatching { LocalDate.parse(session.date) }.getOrNull()
        session.finishedAt != null && date != null && !date.isBefore(start) &&
            (session.planId == program.id || currentPlanId(session.planId) == program.id)
    }

/** Weeks 1–12, or more for a plan of yours that runs longer and is past week 12. */
private fun chartWeeks(history: List<WorkoutSession>): IntRange =
    1..maxOf(PLAN_WEEKS, history.filter { it.finishedAt != null }.maxOfOrNull { it.week } ?: 0)

fun weeklyVolume(history: List<WorkoutSession>): List<Pair<Int, Double>> =
    chartWeeks(history).map { week ->
        week to history.filter { it.week == week && it.finishedAt != null }.sumOf { sessionVolume(it) }
    }

/** Sets done per plan week, for plans without loads (at home), where kg × reps says nothing. */
fun weeklySets(history: List<WorkoutSession>): List<Pair<Int, Double>> =
    chartWeeks(history).map { week ->
        week to history.filter { it.week == week && it.finishedAt != null }
            .sumOf { session -> session.exercises.sumOf { exercise -> exercise.sets.count { it.done } } }
            .toDouble()
    }

/** Most reps in one set per exercise, newest exercises first. Timed sets do not count. */
fun bestReps(history: List<WorkoutSession>, limit: Int = 4): List<Pair<String, Int>> =
    history.sortedByDescending { it.date }
        .flatMap { session -> session.exercises }
        .groupBy { it.name }
        .mapNotNull { (name, logged) ->
            val best = logged.flatMap { it.sets }.filter { it.done && it.seconds == null }.mapNotNull { it.reps }.maxOrNull()
            best?.takeIf { it > 0 }?.let { name to it }
        }
        .take(limit)

fun currentStreak(finished: List<WorkoutSession>, today: LocalDate): Int {
    val dates = finished
        .filter { it.finishedAt != null }
        .mapNotNull { runCatching { LocalDate.parse(it.date) }.getOrNull() }
        .distinct()
        .sortedDescending()
    if (dates.isEmpty() || dates.first().isBefore(today.minusDays(6))) return 0
    var count = 1
    for (index in 1 until dates.size) {
        val gap = dates[index].daysUntil(dates[index - 1])
        if (gap in 1..7) count++ else break
    }
    return count
}

/** Nothing is planned or missed: the calendar marks the days trained, and nothing else. */
fun trainedCalendar(finished: List<WorkoutSession>): List<CalendarCell> =
    finished.filter { it.finishedAt != null }.mapNotNull { session ->
        val date = runCatching { LocalDate.parse(session.date) }.getOrNull() ?: return@mapNotNull null
        CalendarCell(session.week, session.day, date, DayMark.DONE)
    }.distinctBy { it.date }

