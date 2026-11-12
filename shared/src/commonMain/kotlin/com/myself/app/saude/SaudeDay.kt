package com.myself.app.saude

import com.myself.app.platform.formatFixedPt
import com.myself.app.platform.minusDays
import kotlinx.datetime.LocalDate
import kotlin.math.roundToInt

const val SLEEP_TARGET_HOURS = 7.0
const val STEP_TARGET = 9_000
const val PROTEIN_MIN_G = 120.0
const val PROTEIN_MAX_G = 165.0
const val BED_TARGET_MINUTES = 23 * 60 + 30
const val SPO2_DIP = 88.0
const val FOOD_FOLDER = "/MyHealth/Food Log"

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

data class SaudeDay(
    val date: LocalDate,
    val sleep: SleepView = SleepView(),
    val activity: ActivityView = ActivityView(),
    val heart: HeartView = HeartView(),
    val body: BodyView = BodyView(),
    val food: FoodView = FoodView(),
) {
    companion object {
        fun empty(date: LocalDate) = SaudeDay(date)
    }
}

enum class SaudeTopic(val title: String) {
    SONO("Sono"),
    ATIVIDADE("Atividade"),
    CORACAO("Coração"),
    CORPO("Corpo"),
    ALIMENTACAO("Alimentação"),
}

fun mealLabel(raw: String?): String = when (raw?.trim()?.lowercase()) {
    "breakfast" -> "Pequeno-almoço"
    "lunch" -> "Almoço"
    "dinner" -> "Jantar"
    "snack" -> "Lanche"
    null, "" -> "Refeição"
    else -> raw.trim().replaceFirstChar { it.uppercase() }
}

fun formatHours(hours: Double?): String {
    if (hours == null) return "—"
    val minutes = (hours * 60).roundToInt().coerceAtLeast(0)
    return "${minutes / 60}h${(minutes % 60).toString().padStart(2, '0')}"
}

fun formatSteps(steps: Long?): String = steps?.let { grouped(it) } ?: "—"

fun formatGrams(value: Double?): String = value?.let { "${it.roundToInt()} g" } ?: "—"

fun formatKcal(value: Int?): String = value?.let { "${grouped(it.toLong())} kcal" } ?: "—"

fun formatKm(value: Double?): String = value?.let { "${comma(it)} km" } ?: "—"

fun formatBpm(value: Int?): String = value?.let { "$it bpm" } ?: "—"

fun formatKg(value: Double?): String = value?.let { "${comma(it)} kg" } ?: "—"

fun formatPercent(value: Double?): String = value?.let { "${comma(it)}%" } ?: "—"

fun bedtimeNote(bedtime: String?): String {
    val minutes = clockMinutes(bedtime) ?: return "Sem hora de deitar"
    val delta = minutes - BED_TARGET_MINUTES
    return when {
        delta > 15 -> "$bedtime · ${delta} min depois das 23:30"
        delta < -15 -> "$bedtime · ${-delta} min antes das 23:30"
        else -> "$bedtime · dentro da meta das 23:30"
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

fun windowEnding(days: List<SaudeDay>, end: LocalDate, count: Int): List<SaudeDay> {
    val byDate = days.associateBy { it.date }
    return (count - 1 downTo 0).map { offset ->
        val date = end.minusDays(offset.toLong())
        byDate[date] ?: SaudeDay.empty(date)
    }
}

private fun grouped(value: Long): String =
    value.toString().reversed().chunked(3).joinToString("\u202f").reversed()

private fun comma(value: Double): String = formatFixedPt(value, 1)
