package com.myself.app.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import com.myself.app.nutri.DayChoice
import com.myself.app.nutri.NutriPrefs
import com.myself.app.nutri.agenda
import com.myself.app.nutri.loadNutriPlan
import com.myself.app.nutri.supperInsideWindow
import com.myself.app.nutri.windowOf
import com.myself.app.treino.TreinoStore
import com.myself.app.treino.programById
import com.myself.app.treino.slotOn
import java.time.DayOfWeek
import java.time.LocalDate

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
    const val ACTION_MENTE = "com.myself.app.MENTE"
    const val ACTION_BEMESTAR = "com.myself.app.BEMESTAR"

    fun reschedule(context: Context) {
        if (ReminderPrefs.trainingEnabled(context)) scheduleTraining(context, afternoon = true) else cancel(context, ACTION_TRAIN, 11)
        if (ReminderPrefs.morningEnabled(context)) scheduleTraining(context, afternoon = false) else cancel(context, ACTION_MORNING, 19)
        if (ReminderPrefs.bedtimeEnabled(context)) scheduleBed(context) else cancel(context, ACTION_BED, 12)
        if (ReminderPrefs.supperEnabled(context)) scheduleSupper(context) else cancel(context, ACTION_SUPPER, 15)
        if (ReminderPrefs.batchEnabled(context)) scheduleBatch(context) else cancel(context, ACTION_BATCH, 16)
        if (ReminderPrefs.fastOpenEnabled(context)) scheduleFast(context, closing = false) else cancel(context, ACTION_FAST_OPEN, 17)
        if (ReminderPrefs.fastCloseEnabled(context)) scheduleFast(context, closing = true) else cancel(context, ACTION_FAST_CLOSE, 18)
        if (ReminderPrefs.fastSummaryEnabled(context)) scheduleSummary(context) else cancel(context, ACTION_FAST_SUMMARY, 21)
        if (ReminderPrefs.mealEnabled(context)) scheduleMeal(context) else cancel(context, ACTION_MEAL, 20)
        if (ReminderPrefs.menteEnabled(context)) scheduleMente(context) else cancel(context, ACTION_MENTE, 22)
        if (ReminderPrefs.bemEstarEnabled(context)) scheduleBemEstar(context) else cancel(context, ACTION_BEMESTAR, 23)
    }

    fun scheduleRest(context: Context, seconds: Int) {
        if (!ReminderPrefs.restEnabled(context) || seconds <= 0) return
        val at = System.currentTimeMillis() + seconds * 1000L
        fire(context, ACTION_REST, 13, at)
    }

    fun cancelRest(context: Context) = cancel(context, ACTION_REST, 13)

    private fun scheduleTraining(context: Context, afternoon: Boolean) {
        val active = TreinoStore(context.filesDir).readActive()
        val program = programById(active.planId)
        val start = runCatching { LocalDate.parse(active.start) }.getOrDefault(LocalDate.of(2026, 11, 9))
        val now = lisbonNow()
        val hour = if (afternoon) ReminderPrefs.trainingHour(context) else ReminderPrefs.morningHour(context)
        val minute = if (afternoon) ReminderPrefs.trainingMinute(context) else ReminderPrefs.morningMinute(context)
        val tennis = com.myself.app.treino.TennisPrefs.days(context)
        val action = if (afternoon) ACTION_TRAIN else ACTION_MORNING
        val request = if (afternoon) 11 else 19
        val whenAt = nextTrainingAlarm(program, start, now, hour, minute, tennis, trainedDays(context))
        if (whenAt == null) {
            cancel(context, action, request)
            return
        }
        val pick = slotOn(program, start, whenAt.toLocalDate(), tennis)
        val session = program.days.firstOrNull { it.id == pick?.dayId }?.label ?: "Treino"
        val (title, body) = workoutCopy(program.name, session, afternoon)
        fire(context, action, request, whenAt.toInstant().toEpochMilli(), bundle(title, body))
    }

    private fun trainedDays(context: Context): Set<LocalDate> =
        TreinoStore(context.filesDir).list()
            .filter { it.finishedAt != null }
            .mapNotNull { runCatching { LocalDate.parse(it.date) }.getOrNull() }
            .toSet()

    private fun menteDoneToday(context: Context): Boolean {
        val today = lisbonNow().toLocalDate().toString()
        return com.myself.app.mente.MenteStore(context.filesDir).read().attempts.any { com.myself.app.mente.attemptDay(it.at) == today }
    }

    /** Checked when an alarm fires: a reminder switched off, or already done today, stays quiet. */
    fun stillWanted(context: Context, action: String?): Boolean = when (action) {
        ACTION_TRAIN -> ReminderPrefs.trainingEnabled(context) && lisbonNow().toLocalDate() !in trainedDays(context)
        ACTION_MORNING -> ReminderPrefs.morningEnabled(context) && lisbonNow().toLocalDate() !in trainedDays(context)
        ACTION_BED -> ReminderPrefs.bedtimeEnabled(context)
        ACTION_REST -> ReminderPrefs.restEnabled(context)
        ACTION_SUPPER -> ReminderPrefs.supperEnabled(context)
        ACTION_BATCH -> ReminderPrefs.batchEnabled(context)
        ACTION_FAST_OPEN -> ReminderPrefs.fastOpenEnabled(context)
        ACTION_FAST_CLOSE -> ReminderPrefs.fastCloseEnabled(context)
        ACTION_FAST_SUMMARY -> ReminderPrefs.fastSummaryEnabled(context)
        ACTION_MEAL -> ReminderPrefs.mealEnabled(context)
        ACTION_MENTE -> ReminderPrefs.menteEnabled(context) && !menteDoneToday(context)
        ACTION_BEMESTAR -> ReminderPrefs.bemEstarEnabled(context)
        else -> false
    }

    private fun scheduleSupper(context: Context) {
        val now = lisbonNow()
        val plan = runCatching { loadNutriPlan(context) }.getOrNull()
        val whenAt = nextSupperAt(now) { date ->
            val choice = NutriPrefs.choice(context, date)
            val end = plan?.fasting?.modes?.firstOrNull { it.id == choice.mode }?.let { windowOf(it, choice).second }
            supperInsideWindow(choice, end)
        }
        if (whenAt == null) {
            cancel(context, ACTION_SUPPER, 15)
            return
        }
        fire(context, ACTION_SUPPER, 15, whenAt.toInstant().toEpochMilli(), bundle("Ceia às 22:30", "Quark, se ainda estiveres na janela."))
    }

    private fun scheduleFast(context: Context, closing: Boolean) {
        val now = lisbonNow()
        val note = nextWindowAlert(now, windows(context, now.toLocalDate()), closing)
        val action = if (closing) ACTION_FAST_CLOSE else ACTION_FAST_OPEN
        val request = if (closing) 18 else 17
        if (note == null) {
            cancel(context, action, request)
            return
        }
        fire(context, action, request, note.at.toInstant().toEpochMilli(), bundle(note.title, note.body))
    }

    private fun scheduleSummary(context: Context) {
        val now = lisbonNow()
        val note = nextFastSummary(now, windows(context, now.toLocalDate()))
        if (note == null) {
            cancel(context, ACTION_FAST_SUMMARY, 21)
            return
        }
        fire(context, ACTION_FAST_SUMMARY, 21, note.at.toInstant().toEpochMilli(), bundle(note.title, note.body))
    }

    private fun scheduleMeal(context: Context) {
        val now = lisbonNow()
        val plan = runCatching { loadNutriPlan(context) }.getOrNull()
        if (plan == null) {
            cancel(context, ACTION_MEAL, 20)
            return
        }
        val eaten = NutriPrefs.eaten(context)
        val slots = (0..2).flatMap { offset ->
            val date = now.toLocalDate().plusDays(offset.toLong())
            val choice = NutriPrefs.choice(context, date)
            agenda(plan, date, choice)
                .groupBy { it.time to it.title }
                .mapNotNull { (key, items) ->
                    if (items.all { it.key in eaten }) null
                    else MealSlot(date.atTime(key.first), key.second)
                }
        }
        val note = nextMealNotice(slots, now, ReminderPrefs.mealLead(context))
        if (note == null) {
            cancel(context, ACTION_MEAL, 20)
            return
        }
        fire(context, ACTION_MEAL, 20, note.at.toInstant().toEpochMilli(), bundle(note.title, note.body))
    }

    private fun windows(context: Context, from: LocalDate): List<WindowDay> {
        val plan = runCatching { loadNutriPlan(context) }.getOrNull() ?: return emptyList()
        val choices = NutriPrefs.choices(context)
        return (0..8).mapNotNull { offset ->
            val date = from.plusDays(offset.toLong())
            val choice = choices[date.toString()] ?: return@mapNotNull null
            explicitWindow(plan, choice, date)
        }
    }

    private fun scheduleBatch(context: Context) {
        val whenAt = nextWeekdayAlarm(lisbonNow(), DayOfWeek.SUNDAY, 10, 0)
        fire(context, ACTION_BATCH, 16, whenAt.toInstant().toEpochMilli(), bundle("Preparação de domingo", "Refeições da semana, às 10:00."))
    }

    private fun scheduleBemEstar(context: Context) {
        val whenAt = nextDailyAlarm(lisbonNow(), ReminderPrefs.bemEstarHour(context), ReminderPrefs.bemEstarMinute(context))
        fire(context, ACTION_BEMESTAR, 23, whenAt.toInstant().toEpochMilli(), bundle("Bem-estar", "Três coisas boas, se te apetecer. Não é treino."))
    }

    private fun scheduleMente(context: Context) {
        val whenAt = nextDailyAlarm(lisbonNow(), ReminderPrefs.menteHour(context), ReminderPrefs.menteMinute(context), menteDoneToday(context))
        fire(context, ACTION_MENTE, 22, whenAt.toInstant().toEpochMilli(), bundle("Sessão Mente", "Uns minutos de foco, quando puderes."))
    }

    private fun scheduleBed(context: Context) {
        val whenAt = nextDailyAlarm(lisbonNow(), 23, 0)
        fire(context, ACTION_BED, 12, whenAt.toInstant().toEpochMilli(), bundle("Hora de deitar", "Alvo 23:30."))
    }

    private fun fire(context: Context, action: String, request: Int, atMillis: Long, extras: Bundle = Bundle()) {
        val alarm = context.getSystemService(AlarmManager::class.java) ?: return
        val pending = pending(context, action, request, extras)
        val canExact = if (Build.VERSION.SDK_INT >= 31) alarm.canScheduleExactAlarms() else true
        if (canExact) {
            alarm.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pending)
        } else {
            alarm.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pending)
        }
    }

    private fun cancel(context: Context, action: String, request: Int) {
        context.getSystemService(AlarmManager::class.java)
            ?.cancel(pending(context, action, request, Bundle()))
    }

    private fun pending(context: Context, action: String, request: Int, extras: Bundle): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).setAction(action)
        extras.keySet().forEach { key -> intent.putExtra(key, extras.getString(key)) }
        return PendingIntent.getBroadcast(
            context,
            request,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    private fun bundle(title: String, body: String) = Bundle().apply {
        putString("title", title)
        putString("body", body)
    }
}

internal fun explicitWindow(plan: com.myself.app.nutri.NutriPlan, choice: DayChoice, date: LocalDate): WindowDay? {
    val mode = plan.fasting.modes.firstOrNull { it.id == choice.mode } ?: return null
    val window = windowOf(mode, choice)
    return WindowDay(date, mode.id, window.first, window.second)
}
