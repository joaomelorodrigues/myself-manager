package com.myself.app.nutri

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import com.myself.app.platform.formatFixedPt
import com.myself.app.platform.plusDays
import com.myself.app.treino.TrainingProgram
import com.myself.app.treino.blockedIndices
import kotlinx.datetime.DayOfWeek
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalTime
import kotlinx.datetime.isoDayNumber
import kotlin.time.Instant

const val NUTRI_FOLDER = "/MyHealth/Nutricao"
const val NUTRI_FILE = "plano_nutricao.json"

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

fun dayCode(date: LocalDate): String = listOf("Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom")[date.dayOfWeek.isoDayNumber - 1]

fun slotLabel(slot: String): String = when (slot) {
    "pequeno-almoço" -> "Pequeno-almoço"
    "almoço" -> "Almoço"
    "lanche" -> "Lanche"
    "jantar" -> "Jantar"
    "ceia" -> "Ceia"
    else -> slot.replaceFirstChar { it.uppercase() }
}

fun gymDayCodes(program: TrainingProgram, tennis: Set<DayOfWeek> = emptySet()): Set<String> {
    val names = listOf("Seg", "Ter", "Qua", "Qui", "Sex", "Sáb", "Dom")
    val pattern = com.myself.app.treino.adaptPattern(program.pattern, tennis.blockedIndices())
    return pattern.mapIndexedNotNull { index, slot ->
        if (slot < 0) return@mapIndexedNotNull null
        val id = program.days.getOrNull(slot)?.id
        if (id == null || id == "Z") null else names[index]
    }.toSet()
}

fun timedMeals(day: NutriDay): List<TimedMeal> {
    var snacks = 0
    return day.meals.mapIndexed { index, meal ->
        val time = when (meal.slot) {
            "pequeno-almoço" -> LocalTime(8, 0)
            "almoço" -> LocalTime(13, 30)
            "jantar" -> LocalTime(20, 0)
            "ceia" -> LocalTime(22, 30)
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
    else -> "${formatFixedPt(qty, 1)} $unit"
}
