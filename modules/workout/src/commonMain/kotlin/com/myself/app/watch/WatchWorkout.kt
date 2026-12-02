package com.myself.app.watch

import com.myself.app.migration.englishPlanId
import com.myself.app.platform.PlatformContext
import com.myself.app.workout.ActivePlan
import com.myself.app.workout.LoggedExercise
import com.myself.app.workout.LoggedSet
import com.myself.app.workout.WorkoutSession
import com.myself.app.workout.cueOf
import com.myself.app.workout.effortTextOrNull
import com.myself.app.workout.findProgram
import com.myself.app.workout.phaseFor
import com.myself.app.workout.planFor
import com.myself.app.workout.prefilledSession
import com.myself.app.workout.prescriptionFor
import com.myself.app.workout.program
import com.myself.app.workout.progressionHints
import com.myself.app.workout.restSeconds
import com.myself.app.workout.sessionSeconds
import com.myself.app.workout.startDate
import com.myself.app.workout.suggestedDay
import com.myself.app.workout.timedWork
import com.myself.app.workout.weekOf
import com.myself.app.wearlink.WearDay
import com.myself.app.wearlink.WearExercise
import com.myself.app.wearlink.WearPlan
import com.myself.app.wearlink.WearSession
import com.myself.app.wearlink.WearSet
import kotlinx.datetime.LocalDate
import kotlin.math.roundToInt
import kotlin.time.Instant

/*
 * Workout on the Galaxy Watch (Wear OS). The phone keeps the plan, the history and the NAS; the
 * watch trains from a copy of the active plan and sends each finished workout back. This file is
 * the pure part of that exchange; WatchLink and the Android listener service carry it.
 */

/** The phone tells the watch that the plan or the history changed. */
expect object WatchLink {
    /** Sends the watch a fresh copy of the plan, in the background. Does nothing without a watch API (iOS). */
    fun planChanged(context: PlatformContext)
}

/**
 * The active plan as the watch trains it on [today]: every workout of the plan in this week's
 * phase, each exercise with its dose and its sets filled from last time, as the phone would open
 * it. Without an active plan, a [WearPlan] with no [WearPlan.planId].
 */
fun wearPlanFor(active: ActivePlan?, sessions: List<WorkoutSession>, today: LocalDate, generatedAt: String): WearPlan {
    val program = active?.program() ?: return WearPlan(generatedAt = generatedAt, date = today.toString())
    val week = weekOf(active.startDate(), today, program.weeks)
    val finished = sessions.filter { it.finishedAt != null }
    val days = program.days.map { day ->
        val session = prefilledSession(today, week, day.id, light = false, program, sessions)
        val hints = progressionHints(session, sessions)
        val planned = session.exercises.mapNotNull { logged -> planFor(program, day.id, logged, week)?.let { logged to it } }
        WearDay(
            id = day.id,
            label = day.label,
            easy = day.zone2,
            minutes = (sessionSeconds(program, week, planned.map { it.second }, light = false) / 60.0).roundToInt().takeIf { it > 0 },
            exercises = planned.map { (logged, plan) ->
                val dose = prescriptionFor(program, week, plan, light = false)
                val work = timedWork(dose.reps)
                // Done as its substitute: the substitute's animation and equipment, as on the phone.
                val swapped = logged.substitute || (logged.id != plan.id && logged.id == plan.substitute.id)
                val cue = cueOf(plan).let { if (swapped) it.copy(gif = plan.substitute.gif.takeUnless { gif -> gif.isBlank() }, equip = plan.substitute.equip) else it }
                WearExercise(
                    id = logged.id,
                    name = logged.name,
                    datasetName = logged.datasetName,
                    reps = dose.reps,
                    rest = dose.rest,
                    restSeconds = restSeconds(dose.rest)?.takeIf { it > 0 },
                    timedSeconds = work?.total,
                    sides = work?.sides ?: 1,
                    effort = effortTextOrNull(dose.rpe),
                    note = plan.note?.takeIf { it.isNotBlank() },
                    // As on the phone: nothing to load at home, in body-weight work or against the clock.
                    load = work == null && !program.home && cue.equip != "Body weight",
                    sets = logged.sets.map { WearSet(kg = it.kg, reps = it.reps) },
                    hint = hints[logged.id],
                    gif = cue.gif,
                    muscles = cue.muscles.takeIf { it.isNotBlank() },
                    steps = cue.steps,
                )
            },
        )
    }
    return WearPlan(
        generatedAt = generatedAt,
        date = today.toString(),
        planId = program.id,
        planName = program.name,
        week = week,
        phaseName = phaseFor(program, week).name,
        suggestedDay = suggestedDay(program, finished),
        doneToday = finished.filter { it.date == today.toString() && it.planId == program.id }.map { it.day }.distinct(),
        days = days,
    )
}

/**
 * A workout done on the watch, as the phone saves it (`workout_<date>_<day>.json`), or null when
 * the phone already has that workout finished at the same time or later.
 *
 * The week counts from the active plan's start when the workout belongs to it. Notes and the
 * readiness numbers already on the phone for that workout are kept.
 */
fun sessionFromWatch(result: WearSession, existing: WorkoutSession?, active: ActivePlan?): WorkoutSession? {
    val phoneFinished = existing?.finishedAt
    if (phoneFinished != null && phoneFinished >= result.finishedAt) return null
    // A watch app from before December 2026 sends the plan's old id.
    val planId = englishPlanId(result.planId)
    val program = findProgram(planId)
    val date = runCatching { LocalDate.parse(result.date) }.getOrNull() ?: return null
    val week = if (program != null && active?.planId == planId) {
        weekOf(active.startDate(), date, program.weeks)
    } else {
        result.week
    }
    return WorkoutSession(
        date = result.date,
        week = week,
        day = result.day,
        light = false,
        walkInstead = false,
        startedAt = result.startedAt,
        finishedAt = result.finishedAt,
        durationMinutes = minutesBetween(result.startedAt, result.finishedAt),
        notes = existing?.notes.orEmpty(),
        sleepHours = existing?.sleepHours,
        hrvMs = existing?.hrvMs,
        restingHr = existing?.restingHr,
        exercises = result.exercises.map { logged ->
            LoggedExercise(
                id = logged.id,
                name = logged.name,
                datasetName = logged.datasetName,
                substitute = false,
                sets = logged.sets.map { LoggedSet(kg = it.kg, reps = it.reps, done = it.done, seconds = it.seconds) },
            )
        },
        uploaded = false,
        planId = planId,
        planName = program?.name ?: result.planName,
    )
}

/** Whole minutes from [start] to [end], at least 1; null when either is unreadable. */
private fun minutesBetween(start: String, end: String): Int? {
    val from = runCatching { Instant.parse(start) }.getOrNull() ?: return null
    val to = runCatching { Instant.parse(end) }.getOrNull() ?: return null
    return (to - from).inWholeMinutes.toInt().coerceAtLeast(1)
}

/** What Workout says when a workout from the watch was saved. */
const val WATCH_SAVED = "Workout from the watch saved."
