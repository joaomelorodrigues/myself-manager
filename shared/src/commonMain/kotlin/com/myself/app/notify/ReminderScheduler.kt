package com.myself.app.notify

import com.myself.app.mind.MindStore
import com.myself.app.mind.attemptDay
import com.myself.app.nutri.DayChoice
import com.myself.app.nutri.NutriPlan
import com.myself.app.nutri.NutriPrefs
import com.myself.app.nutri.SUPPER_TIME
import com.myself.app.nutri.agenda
import com.myself.app.nutri.loadNutriPlan
import com.myself.app.nutri.supperInsideWindow
import com.myself.app.nutri.windowOf
import com.myself.app.migration.LEGACY_ALARM_ACTIONS
import com.myself.app.modules.remindersOff
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.currentTimeMillis
import com.myself.app.platform.hhmm
import com.myself.app.platform.filesPath
import com.myself.app.platform.plusDays
import com.myself.app.workout.WorkoutStore
import com.myself.app.workout.program
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime

/**
 * What each reminder shows. [title]/[body] are the fallbacks; most reminders compute
 * their own text when they are scheduled.
 */
data class ReminderKind(
    val action: String,
    /** Notification id and alarm request code. */
    val request: Int,
    val channel: NoticeChannel,
    val title: String,
    val body: String,
    val openWorkout: Boolean = false,
)

/**
 * Plans every reminder from the saved preferences, the active plan, the nutrition
 * choices and the Mind log, and hands each one to [ReminderAlarms].
 */
object ReminderScheduler {
    const val ACTION_TRAIN = "com.myself.app.TRAIN"
    const val ACTION_MORNING = "com.myself.app.MORNING"
    const val ACTION_BED = "com.myself.app.BED"
    const val ACTION_REST = "com.myself.app.REST"
    const val ACTION_SUPPER = "com.myself.app.SUPPER"
    const val ACTION_BATCH = "com.myself.app.BATCH"
    const val ACTION_FAST_OPEN = "com.myself.app.FAST_OPEN"
    const val ACTION_FAST_CLOSE = "com.myself.app.FAST_CLOSE"
    const val ACTION_FAST_SUMMARY = "com.myself.app.FAST_SUMMARY"
    const val ACTION_MEAL = "com.myself.app.MEAL"
    const val ACTION_MIND = "com.myself.app.MIND"
    const val ACTION_WELLBEING = "com.myself.app.WELLBEING"

    val kinds: List<ReminderKind> = listOf(
        ReminderKind(ACTION_TRAIN, 11, NoticeChannel.WORKOUT, "Workout soon", "There's a workout today.", openWorkout = true),
        ReminderKind(ACTION_MORNING, 19, NoticeChannel.WORKOUT, "Today's workout", "There's a workout today.", openWorkout = true),
        ReminderKind(ACTION_BED, 12, NoticeChannel.SLEEP, "Bedtime", "Aim for 23:30."),
        ReminderKind(ACTION_REST, 13, NoticeChannel.WORKOUT, "Rest over", "Ready for the next set.", openWorkout = true),
        ReminderKind(ACTION_SUPPER, 15, NoticeChannel.NUTRI, "Supper at ${SUPPER_TIME.hhmm()}", "Quark, if you're still in your window."),
        ReminderKind(ACTION_BATCH, 16, NoticeChannel.NUTRI, "Sunday prep", "The week's meals, at 10:00."),
        ReminderKind(ACTION_FAST_OPEN, 17, NoticeChannel.FASTING, "Window opening", "5 minutes to go."),
        ReminderKind(ACTION_FAST_CLOSE, 18, NoticeChannel.FASTING, "Window closing", "30 minutes to go."),
        ReminderKind(ACTION_FAST_SUMMARY, 21, NoticeChannel.FASTING, "Tomorrow's fast", "Tomorrow's window is already chosen."),
        ReminderKind(ACTION_MEAL, 20, NoticeChannel.NUTRI, "Next meal", "It's nearly time."),
        ReminderKind(ACTION_MIND, 22, NoticeChannel.MIND, "Mind session", "A few minutes of focus, when you can."),
        ReminderKind(ACTION_WELLBEING, 23, NoticeChannel.MIND, "Wellbeing", "Three good things, if you fancy it. Not a workout."),
    )

    private val byAction: Map<String, ReminderKind> = kinds.associateBy { it.action }

    fun kind(action: String?): ReminderKind? = action?.let { byAction[it] }

    private fun kindOf(action: String): ReminderKind = byAction.getValue(action)

    fun reschedule(context: PlatformContext) {
        // Alarms an older version set under the old action names would fire beside the new ones.
        LEGACY_ALARM_ACTIONS.forEach { (action, request) -> ReminderAlarms.cancel(context, action, request) }
        // A module that is off has no reminders: they are cancelled like switched-off ones.
        val off = context.remindersOff()
        if (ACTION_TRAIN !in off && ReminderPrefs.trainingEnabled(context)) scheduleTraining(context, afternoon = true) else cancel(context, ACTION_TRAIN)
        if (ACTION_MORNING !in off && ReminderPrefs.morningEnabled(context)) scheduleTraining(context, afternoon = false) else cancel(context, ACTION_MORNING)
        if (ACTION_BED !in off && ReminderPrefs.bedtimeEnabled(context)) scheduleBed(context) else cancel(context, ACTION_BED)
        if (ACTION_SUPPER !in off && ReminderPrefs.supperEnabled(context)) scheduleSupper(context) else cancel(context, ACTION_SUPPER)
        if (ACTION_BATCH !in off && ReminderPrefs.batchEnabled(context)) scheduleBatch(context) else cancel(context, ACTION_BATCH)
        if (ACTION_FAST_OPEN !in off && ReminderPrefs.fastOpenEnabled(context)) scheduleFast(context, closing = false) else cancel(context, ACTION_FAST_OPEN)
        if (ACTION_FAST_CLOSE !in off && ReminderPrefs.fastCloseEnabled(context)) scheduleFast(context, closing = true) else cancel(context, ACTION_FAST_CLOSE)
        if (ACTION_FAST_SUMMARY !in off && ReminderPrefs.fastSummaryEnabled(context)) scheduleSummary(context) else cancel(context, ACTION_FAST_SUMMARY)
        if (ACTION_MEAL !in off && ReminderPrefs.mealEnabled(context)) scheduleMeal(context) else cancel(context, ACTION_MEAL)
        if (ACTION_MIND !in off && ReminderPrefs.mindEnabled(context)) scheduleMind(context) else cancel(context, ACTION_MIND)
        if (ACTION_WELLBEING !in off && ReminderPrefs.wellbeingEnabled(context)) scheduleWellbeing(context) else cancel(context, ACTION_WELLBEING)
    }

    fun scheduleRest(context: PlatformContext, seconds: Int) {
        if (!ReminderPrefs.restEnabled(context) || seconds <= 0) return
        val at = currentTimeMillis() + seconds * 1000L
        val kind = kindOf(ACTION_REST)
        fire(context, ACTION_REST, at, kind.title, kind.body)
    }

    fun cancelRest(context: PlatformContext) = cancel(context, ACTION_REST)

    /** Without a plan nothing is scheduled (and an earlier reminder is cancelled). */
    private fun scheduleTraining(context: PlatformContext, afternoon: Boolean) {
        val store = WorkoutStore(context.filesPath)
        val active = store.readActive()
        val now = lisbonNow()
        val hour = if (afternoon) ReminderPrefs.trainingHour(context) else ReminderPrefs.morningHour(context)
        val minute = if (afternoon) ReminderPrefs.trainingMinute(context) else ReminderPrefs.morningMinute(context)
        val action = if (afternoon) ACTION_TRAIN else ACTION_MORNING
        val finished = store.list().filter { it.finishedAt != null }
        val next = nextTrainingReminder(active, now, hour, minute, trainedDays(context), finished = finished)
        if (next == null) {
            cancel(context, action)
            return
        }
        val (title, body) = workoutCopy(next.program.name, next.session, afternoon)
        fire(context, action, lisbonMillis(next.at), title, body)
    }

    /** A plan to train: a workout reminder set before the plan was deleted stays quiet. */
    private fun hasPlan(context: PlatformContext): Boolean =
        WorkoutStore(context.filesPath).readActive()?.program() != null

    private fun trainedDays(context: PlatformContext): Set<LocalDate> =
        WorkoutStore(context.filesPath).list()
            .filter { it.finishedAt != null }
            .mapNotNull { runCatching { LocalDate.parse(it.date) }.getOrNull() }
            .toSet()

    private fun mindDoneToday(context: PlatformContext): Boolean {
        val today = lisbonNow().date.toString()
        return MindStore(context.filesPath).read().attempts.any { attemptDay(it.at) == today }
    }

    /** Checked when an alarm fires: a reminder switched off, or already done today, stays quiet. */
    fun stillWanted(context: PlatformContext, action: String?): Boolean = when (action) {
        ACTION_TRAIN -> ReminderPrefs.trainingEnabled(context) && hasPlan(context) && lisbonNow().date !in trainedDays(context)
        ACTION_MORNING -> ReminderPrefs.morningEnabled(context) && hasPlan(context) && lisbonNow().date !in trainedDays(context)
        ACTION_BED -> ReminderPrefs.bedtimeEnabled(context)
        ACTION_REST -> ReminderPrefs.restEnabled(context)
        ACTION_SUPPER -> ReminderPrefs.supperEnabled(context)
        ACTION_BATCH -> ReminderPrefs.batchEnabled(context)
        ACTION_FAST_OPEN -> ReminderPrefs.fastOpenEnabled(context)
        ACTION_FAST_CLOSE -> ReminderPrefs.fastCloseEnabled(context)
        ACTION_FAST_SUMMARY -> ReminderPrefs.fastSummaryEnabled(context)
        ACTION_MEAL -> ReminderPrefs.mealEnabled(context)
        ACTION_MIND -> ReminderPrefs.mindEnabled(context) && !mindDoneToday(context)
        ACTION_WELLBEING -> ReminderPrefs.wellbeingEnabled(context)
        else -> false
    }

    private fun scheduleSupper(context: PlatformContext) {
        val now = lisbonNow()
        val plan = runCatching { loadNutriPlan(context) }.getOrNull()
        val whenAt = nextSupperAt(now) { date ->
            val choice = NutriPrefs.choice(context, date)
            val end = plan?.fasting?.modes?.firstOrNull { it.id == choice.mode }?.let { windowOf(it, choice).second }
            supperInsideWindow(choice, end)
        }
        if (whenAt == null) {
            cancel(context, ACTION_SUPPER)
            return
        }
        fire(context, ACTION_SUPPER, lisbonMillis(whenAt), "Supper at ${SUPPER_TIME.hhmm()}", "Quark, if you're still in your window.")
    }

    private fun scheduleFast(context: PlatformContext, closing: Boolean) {
        val now = lisbonNow()
        val note = nextWindowAlert(now, windows(context, now.date), closing)
        val action = if (closing) ACTION_FAST_CLOSE else ACTION_FAST_OPEN
        if (note == null) {
            cancel(context, action)
            return
        }
        fire(context, action, lisbonMillis(note.at), note.title, note.body)
    }

    private fun scheduleSummary(context: PlatformContext) {
        val now = lisbonNow()
        val note = nextFastSummary(now, windows(context, now.date))
        if (note == null) {
            cancel(context, ACTION_FAST_SUMMARY)
            return
        }
        fire(context, ACTION_FAST_SUMMARY, lisbonMillis(note.at), note.title, note.body)
    }

    private fun scheduleMeal(context: PlatformContext) {
        val now = lisbonNow()
        val plan = runCatching { loadNutriPlan(context) }.getOrNull()
        if (plan == null) {
            cancel(context, ACTION_MEAL)
            return
        }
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
        val note = nextMealNotice(slots, now, ReminderPrefs.mealLead(context))
        if (note == null) {
            cancel(context, ACTION_MEAL)
            return
        }
        fire(context, ACTION_MEAL, lisbonMillis(note.at), note.title, note.body)
    }

    private fun windows(context: PlatformContext, from: LocalDate): List<WindowDay> {
        val plan = runCatching { loadNutriPlan(context) }.getOrNull() ?: return emptyList()
        val choices = NutriPrefs.choices(context)
        return (0..8).mapNotNull { offset ->
            val date = from.plusDays(offset)
            val choice = choices[date.toString()] ?: return@mapNotNull null
            explicitWindow(plan, choice, date)
        }
    }

    private fun scheduleBatch(context: PlatformContext) {
        val whenAt = nextWeekdayAlarm(lisbonNow(), DayOfWeek.SUNDAY, 10, 0)
        fire(context, ACTION_BATCH, lisbonMillis(whenAt), "Sunday prep", "The week's meals, at 10:00.")
    }

    private fun scheduleWellbeing(context: PlatformContext) {
        val whenAt = nextDailyAlarm(lisbonNow(), ReminderPrefs.wellbeingHour(context), ReminderPrefs.wellbeingMinute(context))
        fire(context, ACTION_WELLBEING, lisbonMillis(whenAt), "Wellbeing", "Three good things, if you fancy it. Not a workout.")
    }

    private fun scheduleMind(context: PlatformContext) {
        val whenAt = nextDailyAlarm(lisbonNow(), ReminderPrefs.mindHour(context), ReminderPrefs.mindMinute(context), mindDoneToday(context))
        fire(context, ACTION_MIND, lisbonMillis(whenAt), "Mind session", "A few minutes of focus, when you can.")
    }

    private fun scheduleBed(context: PlatformContext) {
        val whenAt = nextDailyAlarm(lisbonNow(), 23, 0)
        fire(context, ACTION_BED, lisbonMillis(whenAt), "Bedtime", "Aim for 23:30.")
    }

    private fun fire(context: PlatformContext, action: String, atMillis: Long, title: String, body: String) {
        val kind = kindOf(action)
        ReminderAlarms.schedule(
            context,
            ReminderAlarm(
                action = action,
                request = kind.request,
                atMillis = atMillis,
                title = title,
                body = body,
                channel = kind.channel,
                openWorkout = kind.openWorkout,
            ),
        )
    }

    private fun cancel(context: PlatformContext, action: String) {
        ReminderAlarms.cancel(context, action, kindOf(action).request)
    }
}

internal fun explicitWindow(plan: NutriPlan, choice: DayChoice, date: LocalDate): WindowDay? {
    val mode = plan.fasting.modes.firstOrNull { it.id == choice.mode } ?: return null
    val window = windowOf(mode, choice)
    return WindowDay(date, mode.id, window.first, window.second)
}
