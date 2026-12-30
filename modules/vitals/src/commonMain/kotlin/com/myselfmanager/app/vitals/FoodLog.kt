package com.myselfmanager.app.vitals

import kotlinx.datetime.LocalDate
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlin.math.roundToInt

private val foodJson = Json { ignoreUnknownKeys = true; isLenient = true }

@Serializable
private data class FoodFile(
    val date: String = "",
    val meals: List<FoodMeal> = emptyList(),
    val day_totals: FoodTotals? = null,
)

@Serializable
private data class FoodMeal(
    val meal: String = "",
    val time: String? = null,
    val description: String? = null,
    val totals: FoodTotals? = null,
)

@Serializable
private data class FoodTotals(
    val kcal: Double? = null,
    val protein_g: Double? = null,
    val carbs_g: Double? = null,
    val fat_g: Double? = null,
    val fiber_g: Double? = null,
)

fun parseFoodLog(text: String): FoodView = runCatching {
    val file = foodJson.decodeFromString<FoodFile>(text)
    val meals = file.meals.map { meal ->
        MealView(
            meal = mealLabel(meal.meal),
            time = meal.time?.takeIf { it.isNotBlank() },
            kcal = meal.totals?.kcal?.roundToInt(),
            description = meal.description?.takeIf { it.isNotBlank() },
        )
    }
    val totals = file.day_totals
    FoodView(
        kcal = totals?.kcal?.roundToInt() ?: meals.mapNotNull { it.kcal }.sum().takeIf { meals.any { it.kcal != null } },
        proteinG = totals?.protein_g,
        carbsG = totals?.carbs_g,
        fatG = totals?.fat_g,
        fiberG = totals?.fiber_g,
        meals = meals,
    )
}.getOrDefault(FoodView())

fun foodFileName(date: LocalDate): String = "food_$date.json"
