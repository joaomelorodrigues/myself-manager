package com.myself.app.nutri

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import com.myself.app.platform.formatFixed
import com.myself.app.platform.plusDays
import com.myself.app.workout.WorkoutSession
import com.myself.app.workout.findProgram
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.isoDayNumber
import kotlin.time.Instant

/** The plan's file name on the NAS (in the nutrition folder) and in the phone's cache. */
const val NUTRI_FILE = "nutrition_plan.json"

private val nutriJson = Json { ignoreUnknownKeys = true; isLenient = true }

@Serializable
data class NutriPlan(
    val version: String = "",
    val generatedAt: String = "",
    val profile: NutriProfile = NutriProfile(),
    val targets: NutriTargets = NutriTargets(),
    val principles: List<NutriPrinciple> = emptyList(),
    val supplements: List<NutriSupplement> = emptyList(),
    val sources: List<NutriSource> = emptyList(),
    val weekPlan: List<NutriDay> = emptyList(),
    val recipes: List<NutriRecipe> = emptyList(),
    val shoppingList: List<ShopSection> = emptyList(),
    val shoppingNote: String = "",
    val batchCookSunday: BatchCook = BatchCook(),
    val disclaimer: String = "",
    val imageLicenseNote: String = "",
    val fasting: FastingPlan = FastingPlan(),
)

@Serializable
data class NutriProfile(val name: String = "", val goal: String = "", val diet: String = "")

@Serializable
data class MacroTarget(
    val kcal: Int = 0,
    val protein_g: Int = 0,
    val carbs_g: Int = 0,
    val fat_g: Int = 0,
    val fiber_g: Int = 0,
)

@Serializable
data class NutriTargets(
    val trainingDay: MacroTarget = MacroTarget(),
    val restDay: MacroTarget = MacroTarget(),
)

@Serializable
data class NutriPrinciple(val title: String = "", val text: String = "")

@Serializable
data class NutriSupplement(
    val name: String = "",
    val dose: String = "",
    val `when`: String = "",
    val why: String = "",
)

@Serializable
data class NutriSource(val id: String = "", val citation: String = "", val url: String = "")

@Serializable
data class PlannedMeal(
    val slot: String = "",
    val recipeId: String = "",
    val servings: Double = 1.0,
    val recipeName: String = "",
    val complement: Boolean = false,
)

@Serializable
data class DayTotals(
    val kcal: Double = 0.0,
    val protein_g: Double = 0.0,
    val carbs_g: Double = 0.0,
    val fat_g: Double = 0.0,
)

@Serializable
data class NutriDay(
    val day: String = "",
    val training: Boolean = false,
    val targetType: String = "restDay",
    val meals: List<PlannedMeal> = emptyList(),
    val dayTotals: DayTotals = DayTotals(),
    val dayLabel: String = "",
)

@Serializable
data class Ingredient(val item: String = "", val qty: Double? = null, val unit: String = "")

@Serializable
data class PerServing(
    val kcal: Double = 0.0,
    val protein_g: Double = 0.0,
    val carbs_g: Double = 0.0,
    val fat_g: Double = 0.0,
    val fiber_g: Double = 0.0,
)

@Serializable
data class NutriRecipe(
    val id: String = "",
    val name: String = "",
    val tags: List<String> = emptyList(),
    val prepMin: Int = 0,
    val cookMin: Int = 0,
    val servings: Double = 1.0,
    val ingredients: List<Ingredient> = emptyList(),
    val steps: List<String> = emptyList(),
    val mealPrepTip: String = "",
    val perServing: PerServing = PerServing(),
    val imageFile: String = "",
    val imageCredit: String = "",
    val imageSource: String = "",
)

@Serializable
data class ShopItem(val item: String = "", val qty: Double? = null, val unit: String = "")

@Serializable
data class ShopSection(val section: String = "", val items: List<ShopItem> = emptyList())

@Serializable
data class BatchStep(val order: Int = 0, val task: String = "", val minutes: Int = 0)

@Serializable
data class MidweekTask(val day: String = "", val task: String = "")

@Serializable
data class BatchCook(
    val durationMin: Int = 0,
    val steps: List<BatchStep> = emptyList(),
    val midweek: List<MidweekTask> = emptyList(),
)

data class TimedMeal(val meal: PlannedMeal, val index: Int, val time: LocalTime)

fun decodeNutriPlan(text: String): NutriPlan = nutriJson.decodeFromString(text)

fun NutriPlan.isNewerThan(other: NutriPlan): Boolean {
    val here = runCatching { Instant.parse(generatedAt) }.getOrNull()
    val there = runCatching { Instant.parse(other.generatedAt) }.getOrNull()
    return when {
        here != null && there != null -> here > there
        version.isNotBlank() && version != other.version -> true
        else -> false
    }
}

fun NutriPlan.recipe(id: String): NutriRecipe? = recipes.firstOrNull { it.id == id }

fun NutriPlan.day(code: String): NutriDay? = weekPlan.firstOrNull { it.day == code }

/**
 * The plan document's day codes, Monday first. They are the document's own format (it is
 * written in Portuguese), not UI text: [dayCodeLabel] gives the name shown.
 */
val PLAN_DAY_CODES = listOf("Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom")

private val SHORT_WEEKDAYS = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

fun dayCode(date: LocalDate): String = PLAN_DAY_CODES[date.dayOfWeek.isoDayNumber - 1]

/** The short weekday shown for a plan day code ("Mon" for the first day); an unknown code as it is. */
fun dayCodeLabel(code: String): String = SHORT_WEEKDAYS.getOrNull(PLAN_DAY_CODES.indexOf(code)) ?: code

/** The label shown for a meal slot. The slots are the plan document's keys, in its Portuguese. */
fun slotLabel(slot: String): String = when (slot) {
    "pequeno-almoço" -> "Breakfast"
    "almoço" -> "Lunch"
    "lanche" -> "Snack"
    "jantar" -> "Dinner"
    "ceia" -> "Supper"
    else -> slot.replaceFirstChar { it.uppercase() }
}

/**
 * The weekdays of [today]'s week with a finished gym workout, as plan day codes ([PLAN_DAY_CODES]).
 * No weekday is a training day any more, so these are the days you trained. Easy zone-2 cardio
 * and a walk in place of the workout are not gym days.
 */
fun gymDayCodes(sessions: List<WorkoutSession>, today: LocalDate): Set<String> {
    val monday = today.plusDays(1 - today.dayOfWeek.isoDayNumber)
    val sunday = monday.plusDays(6)
    return sessions.mapNotNull { session ->
        if (session.finishedAt == null || session.walkInstead) return@mapNotNull null
        val date = runCatching { LocalDate.parse(session.date) }.getOrNull() ?: return@mapNotNull null
        if (date < monday || date > sunday) return@mapNotNull null
        val day = findProgram(session.planId)?.days?.firstOrNull { it.id == session.day }
        if (day?.zone2 == true || session.day == "Z") null else dayCode(date)
    }.toSet()
}

/** Meal times without fasting ([FREE_MODE]), the same as the 14:10 window's lunch and dinner. */
val LUNCH_TIME = LocalTime(13, 0)
val DINNER_TIME = LocalTime(19, 30)
val SUPPER_TIME = LocalTime(22, 0)

fun timedMeals(day: NutriDay): List<TimedMeal> {
    var snacks = 0
    return day.meals.mapIndexed { index, meal ->
        val time = when (meal.slot) {
            "pequeno-almoço" -> LocalTime(8, 0)
            "almoço" -> LUNCH_TIME
            "jantar" -> DINNER_TIME
            "ceia" -> SUPPER_TIME
            "lanche" -> {
                snacks += 1
                if (meal.complement || snacks > 1) LocalTime(11, 0) else LocalTime(16, 30)
            }
            else -> LocalTime(12, 0)
        }
        TimedMeal(meal, index, time)
    }.sortedBy { it.time }
}

fun nextMeal(plan: NutriPlan, today: LocalDate, now: LocalTime): TimedMeal? {
    val todayMeals = plan.day(dayCode(today))?.let(::timedMeals).orEmpty()
    todayMeals.firstOrNull { it.time >= now }?.let { return it }
    val tomorrow = plan.day(dayCode(today.plusDays(1)))?.let(::timedMeals).orEmpty()
    return tomorrow.firstOrNull() ?: todayMeals.firstOrNull()
}

fun scaled(recipe: NutriRecipe, servings: Double) = PerServing(
    kcal = recipe.perServing.kcal * servings,
    protein_g = recipe.perServing.protein_g * servings,
    carbs_g = recipe.perServing.carbs_g * servings,
    fat_g = recipe.perServing.fat_g * servings,
    fiber_g = recipe.perServing.fiber_g * servings,
)

fun qtyText(qty: Double?, unit: String): String = when {
    qty == null -> unit
    qty % 1.0 == 0.0 -> "${qty.toInt()} $unit"
    else -> "${formatFixed(qty, 1)} $unit"
}
