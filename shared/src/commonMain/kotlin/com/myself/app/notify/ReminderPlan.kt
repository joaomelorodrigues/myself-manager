package com.myself.app.notify

import com.myself.app.export.LisbonTime
import com.myself.app.nutri.SUPPER_TIME
import com.myself.app.platform.currentTimeMillis
import com.myself.app.platform.hhmm
import com.myself.app.platform.minusDays
import com.myself.app.platform.plusDays
import com.myself.app.platform.plusWeeks
import com.myself.app.workout.ActivePlan
import com.myself.app.workout.TrainingProgram
import com.myself.app.workout.WorkoutSession
import com.myself.app.workout.program
import com.myself.app.workout.startDate
import com.myself.app.workout.suggestedDay
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/*
 * Reminder times are wall-clock times in Lisbon ([LocalDateTime] + [zone]), like the
 * `ZonedDateTime` values they replace: comparisons and `plusMinutes` go through the
 * instant, `plusDays` keeps the clock time, and a time inside the spring-forward gap
 * moves forward by the gap.
 */

/** [local] as java.time's `atZone` resolves it (a time in the DST gap moves forward). */
private fun resolve(local: LocalDateTime, zone: TimeZone): LocalDateTime =
    local.toInstant(zone).toLocalDateTime(zone)

private fun LocalDateTime.instantIn(zone: TimeZone): Instant = toInstant(zone)

/** `a.isAfter(b)` on the timeline. */
private fun after(a: LocalDateTime, b: LocalDateTime, zone: TimeZone): Boolean = a.instantIn(zone) > b.instantIn(zone)

/** `now.plusMinutes(1)` on the timeline. */
private fun oneMinuteAfter(now: LocalDateTime, zone: TimeZone): Instant = now.instantIn(zone) + 1.minutes

private fun at(date: LocalDate, hour: Int, minute: Int, zone: TimeZone): LocalDateTime =
    resolve(LocalDateTime(date, LocalTime(hour, minute)), zone)

/** Same clock time [days] later (java `ZonedDateTime.plusDays`). */
private fun LocalDateTime.plusLocalDays(days: Int, zone: TimeZone): LocalDateTime =
    resolve(LocalDateTime(date.plusDays(days), time), zone)

/** Local arithmetic with no zone, like `LocalDateTime.minusMinutes`. */
private fun LocalDateTime.minusLocalMinutes(minutes: Long): LocalDateTime =
    (toInstant(TimeZone.UTC) - minutes.minutes).toLocalDateTime(TimeZone.UTC)

/** Whole minutes from [a] to [b] as local times, like `Duration.between(a, b).toMinutes()`. */
private fun localMinutesBetween(a: LocalDateTime, b: LocalDateTime): Long =
    (b.toInstant(TimeZone.UTC) - a.toInstant(TimeZone.UTC)).inWholeMinutes

/** `LocalTime.minusMinutes`, wrapping around midnight. */
private fun LocalTime.minusMinutesWrapped(minutes: Long): LocalTime {
    val day = 24 * 60 * 60
    val seconds = ((toSecondOfDay() - minutes * 60) % day + day) % day
    return LocalTime.fromSecondOfDay(seconds.toInt())
}

/**
 * Next time at [hour]:[minute] on a day not trained yet, from the plan's start until its last week.
 * No weekday is a training day (you pick when to train), so it comes each day until you train.
 * Null once the plan is over, so nothing fires.
 */
fun nextTrainingAlarm(
    program: TrainingProgram,
    start: LocalDate,
    now: LocalDateTime,
    hour: Int,
    minute: Int,
    trained: Set<LocalDate> = emptySet(),
    zone: TimeZone = LisbonTime.zone,
): LocalDateTime? {
    val end = start.plusWeeks(program.weeks.toLong()).minusDays(1)
    var date = maxOf(now.date, start)
    repeat(8) {
        if (date > end) return null
        val at = at(date, hour, minute, zone)
        if (date !in trained && after(at, now, zone)) return at
        date = date.plusDays(1)
    }
    return null
}

/** A workout reminder: when, for which plan, and the workout it suggests ("Treino A"). */
data class TrainingReminder(val program: TrainingProgram, val at: LocalDateTime, val session: String)

/**
 * The next workout reminder for the active plan, naming the workout after the last one in
 * [finished]. Null without a plan (there is nothing to remind of, and no plan is chosen for you),
 * with a plan the app does not know, or once the plan is over.
 */
fun nextTrainingReminder(
    active: ActivePlan?,
    now: LocalDateTime,
    hour: Int,
    minute: Int,
    trained: Set<LocalDate> = emptySet(),
    zone: TimeZone = LisbonTime.zone,
    finished: List<WorkoutSession> = emptyList(),
): TrainingReminder? {
    val program = active?.program() ?: return null
    val at = nextTrainingAlarm(program, active.startDate(), now, hour, minute, trained, zone) ?: return null
    val next = suggestedDay(program, finished)
    val session = program.days.firstOrNull { it.id == next }?.label ?: "Treino"
    return TrainingReminder(program, at, session)
}

fun nextWeekdayAlarm(
    now: LocalDateTime,
    day: DayOfWeek,
    hour: Int,
    minute: Int,
    zone: TimeZone = LisbonTime.zone,
): LocalDateTime {
    var date = now.date
    repeat(8) {
        val at = at(date, hour, minute, zone)
        if (date.dayOfWeek == day && after(at, now, zone)) return at
        date = date.plusDays(1)
    }
    return now.plusLocalDays(7, zone)
}

/** [doneToday] moves the reminder to tomorrow, e.g. when today's Mind session is already done. */
fun nextDailyAlarm(
    now: LocalDateTime,
    hour: Int,
    minute: Int,
    doneToday: Boolean = false,
    zone: TimeZone = LisbonTime.zone,
): LocalDateTime {
    var at = at(now.date, hour, minute, zone)
    if (doneToday || !after(at, now, zone)) at = at.plusLocalDays(1, zone)
    return at
}

/** Current wall-clock time in Lisbon. */
fun lisbonNow(nowMillis: Long = currentTimeMillis()): LocalDateTime =
    Instant.fromEpochMilliseconds(nowMillis).toLocalDateTime(LisbonTime.zone)

/** Epoch millis of a Lisbon wall-clock time. */
fun lisbonMillis(at: LocalDateTime): Long = at.toInstant(LisbonTime.zone).toEpochMilliseconds()

data class MealSlot(val at: LocalDateTime, val label: String)

/** [at] is a Lisbon wall-clock time. */
data class TimedNote(val at: LocalDateTime, val title: String, val body: String)

data class WindowDay(
    val date: LocalDate,
    val modeId: String,
    val start: LocalTime,
    val end: LocalTime,
)

fun nextMealNotice(
    slots: List<MealSlot>,
    now: LocalDateTime,
    leadMinutes: Int,
    zone: TimeZone = LisbonTime.zone,
): TimedNote? {
    val sorted = slots.sortedBy { it.at }
    var index = 0
    while (index < sorted.size) {
        val anchor = sorted[index]
        val cluster = mutableListOf(anchor)
        var cursor = index + 1
        while (cursor < sorted.size) {
            val gap = localMinutesBetween(anchor.at, sorted[cursor].at)
            if (gap in 0..10) cluster += sorted[cursor++] else break
        }
        val fire = resolve(anchor.at.minusLocalMinutes(leadMinutes.toLong()), zone)
        if (fire.instantIn(zone) > oneMinuteAfter(now, zone)) {
            return if (cluster.size == 1) {
                TimedNote(fire, "${anchor.label} às ${anchor.at.hhmm()}", "Dentro de $leadMinutes min.")
            } else {
                TimedNote(
                    fire,
                    "Próximas refeições",
                    cluster.joinToString(" · ") { "${it.label} às ${it.at.hhmm()}" },
                )
            }
        }
        index = cursor
    }
    return null
}

fun nextWindowAlert(
    now: LocalDateTime,
    days: List<WindowDay>,
    closing: Boolean,
    zone: TimeZone = LisbonTime.zone,
): TimedNote? {
    return days.map { day ->
        val clock = if (closing) day.end else day.start
        val lead = if (closing) 30L else 5L
        val shifted = clock.minusMinutesWrapped(lead)
        val date = if (shifted > clock) day.date.minusDays(1) else day.date
        val at = resolve(LocalDateTime(date, shifted), zone)
        val stamp = clock.hhmm()
        val title = if (closing) "Janela ${day.modeId} fecha às $stamp" else "Janela ${day.modeId} abre às $stamp"
        val body = if (closing) "Faltam 30 minutos." else "Faltam 5 minutos."
        TimedNote(at, title, body)
    }.filter { it.at.instantIn(zone) > oneMinuteAfter(now, zone) }.minByOrNull { it.at.instantIn(zone) }
}

/** 21:30 on the evening before a day that already has 14:10 or 16:8 chosen. */
fun nextFastSummary(
    now: LocalDateTime,
    days: List<WindowDay>,
    zone: TimeZone = LisbonTime.zone,
): TimedNote? {
    return days.map { day ->
        val at = at(day.date.minusDays(1), 21, 30, zone)
        TimedNote(at, "Jejum de amanhã", "${day.modeId} · ${day.start.hhmm()}–${day.end.hhmm()}")
    }.filter { it.at.instantIn(zone) > oneMinuteAfter(now, zone) }.minByOrNull { it.at.instantIn(zone) }
}

fun nextSupperAt(
    now: LocalDateTime,
    zone: TimeZone = LisbonTime.zone,
    allowed: (LocalDate) -> Boolean,
): LocalDateTime? {
    var date = now.date
    repeat(8) {
        val at = at(date, SUPPER_TIME.hour, SUPPER_TIME.minute, zone)
        if (at.instantIn(zone) > oneMinuteAfter(now, zone) && allowed(date)) return at
        date = date.plusDays(1)
    }
    return null
}

fun workoutCopy(planName: String, sessionTitle: String, afternoon: Boolean): Pair<String, String> {
    val title = if (afternoon) "Treino daqui a pouco" else "Treino de hoje"
    return title to "$planName · $sessionTitle"
}
