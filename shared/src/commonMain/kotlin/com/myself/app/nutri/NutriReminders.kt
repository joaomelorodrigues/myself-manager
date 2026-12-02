package com.myself.app.nutri

import com.myself.app.export.LisbonTime
import com.myself.app.notify.ModuleReminder
import com.myself.app.notify.NoticeChannel
import com.myself.app.notify.ReminderKind
import com.myself.app.notify.ReminderPrefs
import com.myself.app.notify.TimedNote
import com.myself.app.notify.instantIn
import com.myself.app.notify.lisbonNow
import com.myself.app.notify.localMinutesBetween
import com.myself.app.notify.minusLocalMinutes
import com.myself.app.notify.minusMinutesWrapped
import com.myself.app.notify.nextWeekdayAlarm
import com.myself.app.notify.oneMinuteAfter
import com.myself.app.notify.resolveIn
import com.myself.app.notify.wallClock
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.hhmm
import com.myself.app.platform.minusDays
import com.myself.app.platform.plusDays
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone

/**
 * Nutrition's reminders: the next meal (skipping meals already eaten), supper while it fits the
 * window, Sunday prep, and the fasting window's opening, closing and tomorrow's summary.
 */
object NutriReminders {
    const val ACTION_SUPPER = "com.myself.app.SUPPER"
    const val ACTION_BATCH = "com.myself.app.BATCH"
    const val ACTION_FAST_OPEN = "com.myself.app.FAST_OPEN"
    const val ACTION_FAST_CLOSE = "com.myself.app.FAST_CLOSE"
    const val ACTION_FAST_SUMMARY = "com.myself.app.FAST_SUMMARY"
    const val ACTION_MEAL = "com.myself.app.MEAL"

    private val meal = object : ModuleReminder {
        override val kind = ReminderKind(ACTION_MEAL, 20, NoticeChannel.NUTRI, "Next meal", "It's nearly time.")

        override fun enabled(context: PlatformContext) = ReminderPrefs.mealEnabled(context)

        override fun next(context: PlatformContext): TimedNote? {
            val now = lisbonNow()
            val plan = runCatching { loadNutriPlan(context) }.getOrNull() ?: return null
            val eaten = NutriPrefs.eaten(context)
            val slots = (0..2).flatMap { offset ->
                val date = now.date.plusDays(offset)
                val choice = NutriPrefs.choice(context, date)
                agenda(plan, date, choice)
                    .groupBy { it.time to it.title }
                    .mapNotNull { (key, items) ->
                        if (items.all { it.key in eaten }) null
                        else MealSlot(LocalDateTime(date, key.first), key.second)
                    }
            }
            return nextMealNotice(slots, now, ReminderPrefs.mealLead(context))
        }
    }

    private val supper = object : ModuleReminder {
        override val kind = ReminderKind(ACTION_SUPPER, 15, NoticeChannel.NUTRI, "Supper at ${SUPPER_TIME.hhmm()}", "Quark, if you're still in your window.")

        override fun enabled(context: PlatformContext) = ReminderPrefs.supperEnabled(context)

        override fun next(context: PlatformContext): TimedNote? {
            val plan = runCatching { loadNutriPlan(context) }.getOrNull()
            val at = nextSupperAt(lisbonNow()) { date ->
                val choice = NutriPrefs.choice(context, date)
                val end = plan?.fasting?.modes?.firstOrNull { it.id == choice.mode }?.let { windowOf(it, choice).second }
                supperInsideWindow(choice, end)
            } ?: return null
            return TimedNote(at, kind.title, kind.body)
        }
    }

    private val batch = object : ModuleReminder {
        override val kind = ReminderKind(ACTION_BATCH, 16, NoticeChannel.NUTRI, "Sunday prep", "The week's meals, at 10:00.")

        override fun enabled(context: PlatformContext) = ReminderPrefs.batchEnabled(context)

        override fun next(context: PlatformContext) =
            TimedNote(nextWeekdayAlarm(lisbonNow(), DayOfWeek.SUNDAY, 10, 0), kind.title, kind.body)
    }

    private class Window(private val closing: Boolean) : ModuleReminder {
        override val kind = if (closing) {
            ReminderKind(ACTION_FAST_CLOSE, 18, NoticeChannel.FASTING, "Window closing", "30 minutes to go.")
        } else {
            ReminderKind(ACTION_FAST_OPEN, 17, NoticeChannel.FASTING, "Window opening", "5 minutes to go.")
        }

        override fun enabled(context: PlatformContext) =
            if (closing) ReminderPrefs.fastCloseEnabled(context) else ReminderPrefs.fastOpenEnabled(context)

        override fun next(context: PlatformContext): TimedNote? {
            val now = lisbonNow()
            return nextWindowAlert(now, windows(context, now.date), closing)
        }
    }

    private val summary = object : ModuleReminder {
        override val kind = ReminderKind(ACTION_FAST_SUMMARY, 21, NoticeChannel.FASTING, "Tomorrow's fast", "Tomorrow's window is already chosen.")

        override fun enabled(context: PlatformContext) = ReminderPrefs.fastSummaryEnabled(context)

        override fun next(context: PlatformContext): TimedNote? {
            val now = lisbonNow()
            return nextFastSummary(now, windows(context, now.date))
        }
    }

    val all: List<ModuleReminder> = listOf(meal, supper, batch, Window(closing = false), Window(closing = true), summary)

    /** The fasting windows already chosen for the next days. */
    private fun windows(context: PlatformContext, from: LocalDate): List<WindowDay> {
        val plan = runCatching { loadNutriPlan(context) }.getOrNull() ?: return emptyList()
        val choices = NutriPrefs.choices(context)
        return (0..8).mapNotNull { offset ->
            val date = from.plusDays(offset)
            val choice = choices[date.toString()] ?: return@mapNotNull null
            explicitWindow(plan, choice, date)
        }
    }
}

internal fun explicitWindow(plan: NutriPlan, choice: DayChoice, date: LocalDate): WindowDay? {
    val mode = plan.fasting.modes.firstOrNull { it.id == choice.mode } ?: return null
    val window = windowOf(mode, choice)
    return WindowDay(date, mode.id, window.first, window.second)
}

data class MealSlot(val at: LocalDateTime, val label: String)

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
        val fire = resolveIn(anchor.at.minusLocalMinutes(leadMinutes.toLong()), zone)
        if (fire.instantIn(zone) > oneMinuteAfter(now, zone)) {
            return if (cluster.size == 1) {
                TimedNote(fire, "${anchor.label} at ${anchor.at.hhmm()}", "In $leadMinutes min.")
            } else {
                TimedNote(
                    fire,
                    "Next meals",
                    cluster.joinToString(" · ") { "${it.label} at ${it.at.hhmm()}" },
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
        val at = resolveIn(LocalDateTime(date, shifted), zone)
        val stamp = clock.hhmm()
        val title = if (closing) "${day.modeId} window closes at $stamp" else "${day.modeId} window opens at $stamp"
        val body = if (closing) "30 minutes to go." else "5 minutes to go."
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
        val at = wallClock(day.date.minusDays(1), 21, 30, zone)
        TimedNote(at, "Tomorrow's fast", "${day.modeId} · ${day.start.hhmm()}–${day.end.hhmm()}")
    }.filter { it.at.instantIn(zone) > oneMinuteAfter(now, zone) }.minByOrNull { it.at.instantIn(zone) }
}

fun nextSupperAt(
    now: LocalDateTime,
    zone: TimeZone = LisbonTime.zone,
    allowed: (LocalDate) -> Boolean,
): LocalDateTime? {
    var date = now.date
    repeat(8) {
        val at = wallClock(date, SUPPER_TIME.hour, SUPPER_TIME.minute, zone)
        if (at.instantIn(zone) > oneMinuteAfter(now, zone) && allowed(date)) return at
        date = date.plusDays(1)
    }
    return null
}
