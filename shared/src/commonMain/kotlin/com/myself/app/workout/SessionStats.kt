package com.myself.app.workout

import com.myself.app.migration.LegacySyncWords
import com.myself.app.platform.isAfter
import com.myself.app.platform.isIos
import com.myself.app.platform.isBefore
import com.myself.app.platform.minusDays
import com.myself.app.platform.plusDays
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

data class WeekDot(val label: String, val state: String, val today: Boolean = false)

/**
 * This week, Monday to Sunday: the days with a finished workout are done (whatever plan it was
 * saved with), and with a plan today is marked. Nothing is planned: you pick when to train.
 */
fun weekStrip(today: LocalDate, finished: List<WorkoutSession>, hasPlan: Boolean): List<WeekDot> {
    val labels = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    val monday = today.mondayOfWeek()
    val done = trainedDates(finished)
    return labels.mapIndexed { index, label ->
        val date = monday.plusDays(index.toLong())
        val state = when {
            date.toString() in done -> "done"
            hasPlan && date == today -> "today"
            else -> "no workout"
        }
        WeekDot(label, state, today = date == today)
    }
}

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

/** Dates (ISO text) with a finished workout. */
private fun trainedDates(sessions: List<WorkoutSession>): Set<String> =
    sessions.filter { it.finishedAt != null }.map { it.date }.toSet()

/** Nothing is planned or missed: the calendar marks the days trained, and nothing else. */
fun trainedCalendar(finished: List<WorkoutSession>): List<CalendarCell> =
    finished.filter { it.finishedAt != null }.mapNotNull { session ->
        val date = runCatching { LocalDate.parse(session.date) }.getOrNull() ?: return@mapNotNull null
        CalendarCell(session.week, session.day, date, DayMark.DONE)
    }.distinctBy { it.date }

/** Health store named in [simpleMessage]: Health Connect on Android, Apple Health on iOS. */
private val HEALTH_STORE: String get() = if (isIos) "Apple Health" else "Health Connect"

/** Words of NAS and network errors: a line with one of them is not shown as it is. */
private val TECHNICAL_WORDS = listOf(
    "synology", "dsm", "error", "exception", "json", "http", "host", "upload", "session", "token",
    "timeout", "timed out", "refused", "socket", "ssl", "certif",
)

private fun String.hasAny(words: List<String>): Boolean = words.any { contains(it, ignoreCase = true) }

/**
 * A line the app wrote for people (a full sentence with no NAS or network jargon), shown as it is.
 * Old Portuguese lines count too.
 */
private fun plainLine(raw: String, head: String): Boolean =
    LegacySyncWords.isPortuguese(head) ||
        (head.trimEnd().lastOrNull()?.let { it in ".…!?" } == true && !raw.hasAny(TECHNICAL_WORDS))

/** Short plain line for banners. Technical NAS text stays out of the main screens. */
fun simpleMessage(raw: String?): String {
    if (raw.isNullOrBlank()) return "Nothing new."
    val head = raw
        .substringBefore(" DSM response:")
        .substringBefore(" Earlier attempt")
        .replace(Regex("\\(error \\d+\\)"), "")
        .replace(Regex("(?i)error \\d+"), "")
        .trim()
    return when {
        // The app's own progress lines ("Connected. …", "Talking to the NAS…") stay as they are.
        head.startsWith("Connected.") || head.endsWith("…") || head.contains("settings saved", true) ||
            LegacySyncWords.isProgressLine(head) ->
            head.take(180)
        head.hasAny(listOf("OpenVPN", "unreachable", "can't be reached") + LegacySyncWords.unreachable) ->
            "The NAS can't be reached. Your data stays on the phone."
        head.hasAny(listOf("revoked", "device token", "no longer recognises") + LegacySyncWords.revoked) ->
            "The NAS no longer recognises this phone. A new code is needed."
        head.hasAny(listOf("one-time", "authenticator code") + LegacySyncWords.oneTimeCode) ->
            "The NAS asked for the authenticator code."
        head.hasAny(listOf("password", "username") + LegacySyncWords.password) ->
            "The NAS didn't accept the username or password."
        head.hasAny(listOf("permission") + LegacySyncWords.permission) ->
            "Missing $HEALTH_STORE permission."
        head.hasAny(listOf("not installed", "not available", "isn't installed", "isn't available") + LegacySyncWords.notInstalled) ->
            "$HEALTH_STORE isn't available."
        head.contains("needs an update", true) ->
            "$HEALTH_STORE needs an update."
        head.hasAny(listOf("incomplete", "Save NAS", "isn't set up", "not set up") + LegacySyncWords.notSetUp) ->
            "The NAS isn't set up yet."
        // "Skipped 3 empty days." already says it plainly.
        head.contains("empty day", true) ->
            head.take(180)
        head.hasAny(listOf("history cleared") + LegacySyncWords.logCleared) ->
            "Sync history cleared."
        head.hasAny(listOf("Connected") + LegacySyncWords.connected) ->
            "Connected to the NAS."
        head.hasAny(listOf("Uploaded", "Workouts sent") + LegacySyncWords.finished) ->
            "Sync finished."
        head.hasAny(listOf("queued") + LegacySyncWords.queued) ->
            "Queued: it tries again when there's a connection."
        head.hasAny(listOf("Nothing to upload", "Nothing was uploaded", "Nothing new to send")) ->
            "Nothing new to send."
        head.contains("Sync finished", true) ->
            "Sync finished."
        head.contains("folder", true) ->
            "The NAS folder isn't valid. Check it in Settings."
        head.hasAny(listOf("NAS URL", "NAS address")) ->
            if (head.contains("http")) "The NAS address must start with http:// or https://." else "The NAS address isn't valid."
        plainLine(raw, head) -> head.take(180)
        else -> "Couldn't finish. Your data stays on the phone."
    }
}
