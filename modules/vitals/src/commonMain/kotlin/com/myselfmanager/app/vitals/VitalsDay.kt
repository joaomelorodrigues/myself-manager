package com.myselfmanager.app.vitals

import com.myselfmanager.app.platform.formatFixed
import com.myselfmanager.app.platform.minusDays
import com.myselfmanager.app.platform.pad2
import kotlinx.datetime.LocalDate
import kotlin.math.roundToInt

const val SLEEP_TARGET_HOURS = 7.0
const val STEP_TARGET = 9_000
/** Until the person's own is known ([healthTargets]). */
const val PROTEIN_MIN_G = 120
const val BED_TARGET_MINUTES = 23 * 60 + 30
const val SPO2_DIP = 88.0

data class SleepView(
    val hours: Double? = null,
    val bedtime: String? = null,
    val wake: String? = null,
    val deepMin: Double = 0.0,
    val lightMin: Double = 0.0,
    val remMin: Double = 0.0,
    val awakeMin: Double = 0.0,
)

data class ActivityView(
    val steps: Long? = null,
    val activeKcal: Double? = null,
    val distanceKm: Double? = null,
)

data class HeartView(
    val restingBpm: Int? = null,
    val sleepBpm: Int? = null,
    val minBpm: Int? = null,
    val maxBpm: Int? = null,
    val spo2: Double? = null,
    val spo2Dip: Boolean = false,
    val hrvMs: Double? = null,
    val hrvManual: Boolean = false,
)

data class BodyView(
    val weightKg: Double? = null,
    val fatPercent: Double? = null,
    val muscleKg: Double? = null,
)

data class MealView(
    val meal: String,
    val time: String? = null,
    val kcal: Int? = null,
    val description: String? = null,
)

data class FoodView(
    val kcal: Int? = null,
    val proteinG: Double? = null,
    val carbsG: Double? = null,
    val fatG: Double? = null,
    val fiberG: Double? = null,
    val meals: List<MealView> = emptyList(),
) {
    val logged: Boolean get() = kcal != null || meals.isNotEmpty()
}

data class VitalsDay(
    val date: LocalDate,
    val sleep: SleepView = SleepView(),
    val activity: ActivityView = ActivityView(),
    val heart: HeartView = HeartView(),
    val body: BodyView = BodyView(),
    val food: FoodView = FoodView(),
) {
    /** Nothing at all was recorded. */
    val blank: Boolean get() = this == empty(date)

    companion object {
        fun empty(date: LocalDate) = VitalsDay(date)
    }
}

enum class VitalsTopic(val title: String) {
    SLEEP("Sleep"),
    ACTIVITY("Activity"),
    HEART("Heart"),
    BODY("Body"),
    FOOD("Food"),
}

fun mealLabel(raw: String?): String = when (raw?.trim()?.lowercase()) {
    "breakfast" -> "Breakfast"
    "lunch" -> "Lunch"
    "dinner" -> "Dinner"
    "snack" -> "Snack"
    null, "" -> "Meal"
    else -> raw.trim().replaceFirstChar { it.uppercase() }
}

fun formatHours(hours: Double?): String {
    if (hours == null) return "—"
    val minutes = (hours * 60).roundToInt().coerceAtLeast(0)
    return "${minutes / 60}h${pad2(minutes % 60)}"
}

fun formatSteps(steps: Long?): String = steps?.let { grouped(it) } ?: "—"

fun formatGrams(value: Double?): String = value?.let { "${it.roundToInt()} g" } ?: "—"

fun formatKcal(value: Int?): String = value?.let { "${grouped(it.toLong())} kcal" } ?: "—"

fun formatKm(value: Double?): String = value?.let { "${formatFixed(it, 1)} km" } ?: "—"

fun formatBpm(value: Int?): String = value?.let { "$it bpm" } ?: "—"

fun formatKg(value: Double?): String = value?.let { "${formatFixed(it, 1)} kg" } ?: "—"

fun formatPercent(value: Double?): String = value?.let { "${formatFixed(it, 1)}%" } ?: "—"

fun bedtimeNote(bedtime: String?): String {
    val minutes = clockMinutes(bedtime) ?: return "No bedtime"
    val delta = minutes - BED_TARGET_MINUTES
    return when {
        delta > 15 -> "$bedtime · ${delta} min after 23:30"
        delta < -15 -> "$bedtime · ${-delta} min before 23:30"
        else -> "$bedtime · within the 23:30 target"
    }
}

fun clockMinutes(clock: String?): Int? {
    val parts = clock?.split(":") ?: return null
    if (parts.size != 2) return null
    val hour = parts[0].toIntOrNull() ?: return null
    val minute = parts[1].toIntOrNull() ?: return null
    val raw = hour * 60 + minute
    return if (hour < 12) raw + 24 * 60 else raw
}

fun windowEnding(days: List<VitalsDay>, end: LocalDate, count: Int): List<VitalsDay> {
    val byDate = days.associateBy { it.date }
    return (count - 1 downTo 0).map { offset ->
        val date = end.minusDays(offset.toLong())
        byDate[date] ?: VitalsDay.empty(date)
    }
}

private fun grouped(value: Long): String =
    value.toString().reversed().chunked(3).joinToString(",").reversed()
