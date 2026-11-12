package com.myself.app.notify

import com.myself.app.treino.TrainingProgram
import com.myself.app.treino.slotOn
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Next instant at [hour]:[minute] on a day this plan actually trains and that has not been trained yet.
 * Null when the plan has no training day in the next three weeks (finished plan), so nothing fires.
 */
fun nextTrainingAlarm(
    program: TrainingProgram,
    start: LocalDate,
    now: ZonedDateTime,
    hour: Int,
    minute: Int,
    tennis: Set<java.time.DayOfWeek> = emptySet(),
    trained: Set<LocalDate> = emptySet(),
): ZonedDateTime? {
    var date = now.toLocalDate()
    repeat(21) {
        val at = date.atTime(hour, minute).atZone(now.zone)
        if (date !in trained && slotOn(program, start, date, tennis) != null && at.isAfter(now)) return at
        date = date.plusDays(1)
    }
    return null
}

fun nextWeekdayAlarm(now: ZonedDateTime, day: DayOfWeek, hour: Int, minute: Int): ZonedDateTime {
    var date = now.toLocalDate()
    repeat(8) {
        val at = date.atTime(hour, minute).atZone(now.zone)
        if (date.dayOfWeek == day && at.isAfter(now)) return at
        date = date.plusDays(1)
    }
    return now.plusDays(7)
}

/** [doneToday] moves the reminder to tomorrow, e.g. when today's Mente session is already done. */
fun nextDailyAlarm(now: ZonedDateTime, hour: Int, minute: Int, doneToday: Boolean = false): ZonedDateTime {
    var at = now.toLocalDate().atTime(hour, minute).atZone(now.zone)
    if (doneToday || !at.isAfter(now)) at = at.plusDays(1)
    return at
}
fun lisbonNow(nowMillis: Long = System.currentTimeMillis()): ZonedDateTime =
    ZonedDateTime.ofInstant(java.time.Instant.ofEpochMilli(nowMillis), ZoneId.of("Europe/Lisbon"))

data class MealSlot(val at: java.time.LocalDateTime, val label: String)

data class TimedNote(val at: ZonedDateTime, val title: String, val body: String)

data class WindowDay(
    val date: LocalDate,
    val modeId: String,
    val start: java.time.LocalTime,
    val end: java.time.LocalTime,
)

fun nextMealNotice(slots: List<MealSlot>, now: ZonedDateTime, leadMinutes: Int): TimedNote? {
    val sorted = slots.sortedBy { it.at }
    var index = 0
    while (index < sorted.size) {
        val anchor = sorted[index]
        val cluster = mutableListOf(anchor)
        var cursor = index + 1
        while (cursor < sorted.size) {
            val gap = java.time.Duration.between(anchor.at, sorted[cursor].at).toMinutes()
            if (gap in 0..10) cluster += sorted[cursor++] else break
        }
        val fire = anchor.at.minusMinutes(leadMinutes.toLong()).atZone(now.zone)
        if (fire.isAfter(now.plusMinutes(1))) {
            val clock = java.time.format.DateTimeFormatter.ofPattern("HH:mm")
            return if (cluster.size == 1) {
                TimedNote(fire, "${anchor.label} às ${anchor.at.format(clock)}", "Dentro de $leadMinutes min.")
            } else {
                TimedNote(
                    fire,
                    "Próximas refeições",
                    cluster.joinToString(" · ") { "${it.label} às ${it.at.format(clock)}" },
                )
            }
        }
        index = cursor
    }
    return null
}

fun nextWindowAlert(now: ZonedDateTime, days: List<WindowDay>, closing: Boolean): TimedNote? {
    return days.map { day ->
        val clock = if (closing) day.end else day.start
        val lead = if (closing) 30L else 5L
        val shifted = clock.minusMinutes(lead)
        val date = if (shifted.isAfter(clock)) day.date.minusDays(1) else day.date
        val at = date.atTime(shifted).atZone(now.zone)
        val stamp = "%02d:%02d".format(clock.hour, clock.minute)
        val title = if (closing) "Janela ${day.modeId} fecha às $stamp" else "Janela ${day.modeId} abre às $stamp"
        val body = if (closing) "Faltam 30 minutos." else "Faltam 5 minutos."
        TimedNote(at, title, body)
    }.filter { it.at.isAfter(now.plusMinutes(1)) }.minByOrNull { it.at }
}

/** 21:30 on the evening before a day that already has 14:10 or 16:8 chosen. */
fun nextFastSummary(now: ZonedDateTime, days: List<WindowDay>): TimedNote? {
    return days.map { day ->
        val at = day.date.minusDays(1).atTime(21, 30).atZone(now.zone)
        val start = "%02d:%02d".format(day.start.hour, day.start.minute)
        val end = "%02d:%02d".format(day.end.hour, day.end.minute)
        TimedNote(at, "Jejum de amanhã", "${day.modeId} · $start–$end")
    }.filter { it.at.isAfter(now.plusMinutes(1)) }.minByOrNull { it.at }
}

fun nextSupperAt(now: ZonedDateTime, allowed: (LocalDate) -> Boolean): ZonedDateTime? {
    var date = now.toLocalDate()
    repeat(8) {
        val at = date.atTime(22, 30).atZone(now.zone)
        if (at.isAfter(now.plusMinutes(1)) && allowed(date)) return at
        date = date.plusDays(1)
    }
    return null
}

fun workoutCopy(planName: String, sessionTitle: String, afternoon: Boolean): Pair<String, String> {
    val title = if (afternoon) "Treino daqui a pouco" else "Treino de hoje"
    return title to "$planName · $sessionTitle"
}
