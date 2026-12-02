package com.myself.app.nutri

import com.myself.app.platform.hhmm
import com.myself.app.platform.localTimeOfMinutes
import com.myself.app.platform.minusDays
import com.myself.app.platform.minuteOfDay
import com.myself.app.platform.plusDays
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.isoDayNumber
import kotlinx.serialization.Serializable

/** No fasting window that day: the plan's meal times. */
const val FREE_MODE = "free"

@Serializable
data class FastingPlan(
    val enabled: Boolean = false,
    val defaultMode: String = FREE_MODE,
    val recommendedStartingMode: String = "14:10",
    val guidance: List<String> = emptyList(),
    val caveats: List<NutriPrinciple> = emptyList(),
    val modes: List<FastMode> = emptyList(),
)

@Serializable
data class FastMode(
    val id: String = "",
    val name: String = "",
    val eatHours: Int = 8,
    val defaultWindow: FastWindow = FastWindow(),
    val description: String = "",
    val mealSchedules: List<FastDay> = emptyList(),
)

@Serializable
data class FastWindow(val start: String = "12:00", val end: String = "20:00")

@Serializable
data class FastDay(
    val day: String = "",
    val training: Boolean = false,
    val targetType: String = "restDay",
    val eatingOccasions: List<EatingOccasion> = emptyList(),
    val dayTotals: DayTotals = DayTotals(),
    val trainingNote: String = "",
)

@Serializable
data class EatingOccasion(
    val id: String = "",
    val time: String = "",
    val name: String = "",
    val components: List<MealComponent> = emptyList(),
    val note: String = "",
)

@Serializable
data class MealComponent(
    val recipeId: String = "",
    val servings: Double = 1.0,
    val recipeName: String = "",
    val originalSlot: String = "",
    val complement: Boolean = false,
)

@Serializable
data class DayChoice(
    val mode: String = FREE_MODE,
    val start: String? = null,
    val end: String? = null,
)

data class AgendaItem(
    val time: LocalTime,
    val title: String,
    val recipeId: String,
    val recipeName: String,
    val servings: Double,
    val slot: String,
    val key: String,
)

fun FastingPlan.mode(id: String): FastMode? = modes.firstOrNull { it.id == id }

fun dateForCode(today: LocalDate, code: String): LocalDate {
    val names = listOf("Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom")
    val monday = today.minusDays(today.dayOfWeek.isoDayNumber - 1)
    return monday.plusDays(names.indexOf(code).coerceAtLeast(0))
}

fun windowOf(mode: FastMode, choice: DayChoice): Pair<LocalTime, LocalTime> {
    val raw = if (choice.start.isNullOrBlank()) mode.defaultWindow.start else choice.start
    val start = clampStart(parseClock(raw), mode.eatHours)
    return start to start.plusMinutes(mode.eatHours * 60)
}

fun clampStart(start: LocalTime, eatHours: Int): LocalTime {
    val latest = (24 * 60 - eatHours * 60).coerceAtLeast(0)
    val minutes = (start.hour * 60 + start.minute).coerceIn(5 * 60, latest)
    return LocalTime(minutes / 60, minutes % 60)
}

fun shiftWindow(mode: FastMode, choice: DayChoice, deltaMinutes: Int): DayChoice {
    val start = windowOf(mode, choice).first.plusMinutes(deltaMinutes)
    val clamped = clampStart(start, mode.eatHours)
    val end = clamped.plusMinutes(mode.eatHours * 60)
    return choice.copy(mode = mode.id, start = clamped.hhmm(), end = end.hhmm())
}

fun fastingLabel(now: LocalTime, start: LocalTime, end: LocalTime): String = when {
    now < start -> "Em jejum · a janela abre às ${start.hhmm()}"
    now < end -> "A comer · a janela fecha às ${end.hhmm()}"
    else -> "Janela fechada · horário previsto"
}

fun agenda(plan: NutriPlan, date: LocalDate, choice: DayChoice): List<AgendaItem> {
    val code = dayCode(date)
    if (choice.mode == FREE_MODE) {
        val day = plan.day(code) ?: return emptyList()
        return timedMeals(day).map { timed ->
            AgendaItem(
                time = timed.time,
                title = slotLabel(timed.meal.slot),
                recipeId = timed.meal.recipeId,
                recipeName = timed.meal.recipeName,
                servings = timed.meal.servings,
                slot = timed.meal.slot,
                key = "$date|$FREE_MODE|${timed.index}|${timed.meal.recipeId}",
            )
        }
    }
    val mode = plan.fasting.mode(choice.mode) ?: return emptyList()
    val schedule = mode.mealSchedules.firstOrNull { it.day == code } ?: return emptyList()
    val delta = windowOf(mode, choice).first.minuteOfDay() - parseClock(mode.defaultWindow.start).minuteOfDay()
    return schedule.eatingOccasions.flatMap { occasion ->
        val time = parseClock(occasion.time).plusMinutes(delta)
        occasion.components.map { component ->
            AgendaItem(
                time = time,
                title = occasion.name,
                recipeId = component.recipeId,
                recipeName = component.recipeName,
                servings = component.servings,
                slot = component.originalSlot.ifBlank { occasion.name },
                key = "$date|${choice.mode}|${occasion.id}|${component.recipeId}",
            )
        }
    }.sortedBy { it.time }
}

fun dayTotalsFor(plan: NutriPlan, date: LocalDate, choice: DayChoice): DayTotals {
    if (choice.mode == FREE_MODE) return plan.day(dayCode(date))?.dayTotals ?: DayTotals()
    return plan.fasting.mode(choice.mode)?.mealSchedules?.firstOrNull { it.day == dayCode(date) }?.dayTotals ?: DayTotals()
}

fun trainingTip(plan: NutriPlan, date: LocalDate, choice: DayChoice): String? {
    if (choice.mode == FREE_MODE) return null
    val note = plan.fasting.mode(choice.mode)?.mealSchedules?.firstOrNull { it.day == dayCode(date) }?.trainingNote
    return note?.takeIf { it.isNotBlank() }
}

/** [tomorrow] is the choice saved for the next day, so a 16:8 tomorrow shows its first meal at the window start. */
fun nextAgenda(
    plan: NutriPlan,
    date: LocalDate,
    now: LocalTime,
    choice: DayChoice,
    tomorrow: DayChoice = DayChoice(),
): AgendaItem? {
    return agenda(plan, date, choice).firstOrNull { it.time >= now }
        ?: agenda(plan, date.plusDays(1), tomorrow).firstOrNull()
}

/** The supper reminder ([SUPPER_TIME]) only fires when that time is still inside the eating window. */
fun supperInsideWindow(choice: DayChoice, windowEnd: LocalTime?): Boolean {
    if (choice.mode == FREE_MODE || windowEnd == null) return true
    return SUPPER_TIME <= windowEnd
}

private fun parseClock(value: String?): LocalTime =
    runCatching { LocalTime.parse(value.orEmpty().take(5)) }.getOrDefault(LocalTime(12, 0))

/** Clock arithmetic that wraps past midnight, like `java.time.LocalTime.plusMinutes` (times here have no seconds). */
private fun LocalTime.plusMinutes(minutes: Int): LocalTime = localTimeOfMinutes(minuteOfDay() + minutes)
