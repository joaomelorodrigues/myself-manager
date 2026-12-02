package com.myself.app.workout

import com.myself.app.export.LisbonTime
import com.myself.app.notify.ModuleReminder
import com.myself.app.notify.NoticeChannel
import com.myself.app.notify.ReminderKind
import com.myself.app.notify.ReminderPrefs
import com.myself.app.notify.ReminderScheduler
import com.myself.app.notify.TimedNote
import com.myself.app.notify.isLater
import com.myself.app.notify.lisbonNow
import com.myself.app.notify.wallClock
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.currentTimeMillis
import com.myself.app.platform.filesPath
import com.myself.app.platform.minusDays
import com.myself.app.platform.plusDays
import com.myself.app.platform.plusWeeks
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.TimeZone

/**
 * Workout's reminders: the training day's and the next workout's, while there is a plan and until
 * you train that day, and the end of rest, which a session sets itself ([scheduleRest]).
 */
object WorkoutReminders {
    const val ACTION_TRAIN = "com.myself.app.TRAIN"
    const val ACTION_MORNING = "com.myself.app.MORNING"
    const val ACTION_REST = "com.myself.app.REST"

    private val rest = object : ModuleReminder {
        override val kind = ReminderKind(
            ACTION_REST, 13, NoticeChannel.WORKOUT, "Rest over", "Ready for the next set.",
            openWorkout = true,
            planned = false,
            // On screen, the countdown and a short vibration already say it.
            quietWhileOpen = true,
        )

        override fun enabled(context: PlatformContext) = ReminderPrefs.restEnabled(context)
    }

    val all: List<ModuleReminder> = listOf(Training(afternoon = true), Training(afternoon = false), rest)

    /** The end of rest, [seconds] from now. */
    fun scheduleRest(context: PlatformContext, seconds: Int) {
        if (!ReminderPrefs.restEnabled(context) || seconds <= 0) return
        ReminderScheduler.fire(context, rest.kind, currentTimeMillis() + seconds * 1000L)
    }

    fun cancelRest(context: PlatformContext) = ReminderScheduler.cancel(context, rest.kind)

    /** The training day's reminder ([afternoon]) or the next workout's. Without a plan, none. */
    private class Training(private val afternoon: Boolean) : ModuleReminder {
        override val kind = if (afternoon) {
            ReminderKind(ACTION_TRAIN, 11, NoticeChannel.WORKOUT, "Workout soon", "There's a workout today.", openWorkout = true)
        } else {
            ReminderKind(ACTION_MORNING, 19, NoticeChannel.WORKOUT, "Today's workout", "There's a workout today.", openWorkout = true)
        }

        override fun enabled(context: PlatformContext) =
            if (afternoon) ReminderPrefs.trainingEnabled(context) else ReminderPrefs.morningEnabled(context)

        override fun next(context: PlatformContext): TimedNote? {
            val store = WorkoutStore(context.filesPath)
            val hour = if (afternoon) ReminderPrefs.trainingHour(context) else ReminderPrefs.morningHour(context)
            val minute = if (afternoon) ReminderPrefs.trainingMinute(context) else ReminderPrefs.morningMinute(context)
            val finished = store.list().filter { it.finishedAt != null }
            val next = nextTrainingReminder(store.readActive(), lisbonNow(), hour, minute, trainedDays(context), finished = finished)
                ?: return null
            val (title, body) = workoutCopy(next.program.name, next.session, afternoon)
            return TimedNote(next.at, title, body)
        }

        /** A workout reminder set before the plan was deleted, or on a day already trained, stays quiet. */
        override fun stillWanted(context: PlatformContext) =
            enabled(context) && hasPlan(context) && lisbonNow().date !in trainedDays(context)
    }

    private fun hasPlan(context: PlatformContext): Boolean =
        WorkoutStore(context.filesPath).readActive()?.program() != null

    private fun trainedDays(context: PlatformContext): Set<LocalDate> =
        WorkoutStore(context.filesPath).list()
            .filter { it.finishedAt != null }
            .mapNotNull { runCatching { LocalDate.parse(it.date) }.getOrNull() }
            .toSet()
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
        val at = wallClock(date, hour, minute, zone)
        if (date !in trained && isLater(at, now, zone)) return at
        date = date.plusDays(1)
    }
    return null
}

/** A workout reminder: when, for which plan, and the workout it suggests ("Workout A"). */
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
    val session = program.days.firstOrNull { it.id == next }?.label ?: "Workout"
    return TrainingReminder(program, at, session)
}

fun workoutCopy(planName: String, sessionTitle: String, afternoon: Boolean): Pair<String, String> {
    val title = if (afternoon) "Workout soon" else "Today's workout"
    return title to "$planName · $sessionTitle"
}
