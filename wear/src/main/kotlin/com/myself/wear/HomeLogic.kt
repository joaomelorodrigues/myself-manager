package com.myself.wear

import com.myself.app.wearlink.WearDay
import com.myself.app.wearlink.WearPlan

/** One workout on the start screen. */
data class DayRow(val day: WearDay, val suggested: Boolean, val doneToday: Boolean)

/**
 * The plan's workouts as the start screen lists them. "Done today" and the suggestion come from
 * the phone's copy, moved on by the workouts finished on the watch since (still on their way).
 */
fun dayRows(plan: WearPlan, finished: List<Finished>, today: String): List<DayRow> {
    val ids = plan.days.map { it.id }
    if (ids.isEmpty()) return emptyList()
    val mine = finished.filter { it.session.planId == plan.planId && it.session.day in ids }
    val done = buildSet {
        if (plan.date == today) addAll(plan.doneToday)
        mine.filter { it.session.date == today }.forEach { add(it.session.day) }
    }
    val newest = mine.filter { it.session.finishedAt > plan.generatedAt }.maxByOrNull { it.session.finishedAt }
    val suggested = newest?.let { ids[(ids.indexOf(it.session.day) + 1) % ids.size] } ?: plan.suggestedDay
    return plan.days.map { DayRow(it, suggested = it.id == suggested, doneToday = it.id in done) }
}

/** "6 exercícios · ≈ 55 min". */
fun daySummary(day: WearDay): String {
    val count = day.exercises.size
    val exercises = if (count == 1) "1 exercício" else "$count exercícios"
    return day.minutes?.let { "$exercises · ≈ $it min" } ?: exercises
}

/** "3 × 8–10 · 60 kg", "2 × 30 s por lado". */
fun doseLine(exercise: com.myself.app.wearlink.WearExercise): String {
    val sets = exercise.sets.size.coerceAtLeast(1)
    val kg = exercise.sets.firstNotNullOfOrNull { it.kg }?.takeIf { exercise.load }?.let { " · ${formatKg(it)} kg" }.orEmpty()
    return "$sets × ${exercise.reps}$kg"
}

/** Where a finished workout is, in words. */
fun statusText(item: Finished): String = when (item.status) {
    Finished.ARRIVED -> "Guardado no telemóvel."
    Finished.QUEUED -> "A caminho do telemóvel. Chega quando estiverem perto."
    else -> "Guardado no relógio. Vai para o telemóvel quando puder."
}
