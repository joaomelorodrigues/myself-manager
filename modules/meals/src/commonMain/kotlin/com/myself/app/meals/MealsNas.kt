package com.myself.app.meals

import com.myself.app.modules.NasJsonFile
import com.myself.app.platform.filesPath

/** Meal Planner's folder on the NAS, below the base folder. */
const val MEALS_FOLDER = "Meal Planner"

/** The file it keeps there: the recipes, the plan, the groceries and the pantry, as on the phone. */
const val MEALS_NAS_FILE = "meal_planner.json"

/**
 * Meal Planner on the NAS: its whole file, kept the same on both sides. A change on the phone goes
 * up; one made on the NAS (by hand, or by an assistant) comes down ([NasJsonFile]).
 */
val MealsNas = NasJsonFile(
    module = { MealsModule },
    folder = MEALS_FOLDER,
    name = MEALS_NAS_FILE,
    serializer = MealsFile.serializer(),
    read = { MealsStore(it.filesPath).read() },
    write = { context, data -> MealsStore(context.filesPath).write(data) },
    changedAt = { MealsStore(it.filesPath).changedAt() },
    isEmpty = { it.recipes.isEmpty() && it.plan.isEmpty() && it.groceries.isEmpty() && it.pantry.isEmpty() },
    describe = { "${recipeCount(it.recipes.size) ?: "No recipes"}, the plan and the lists" },
)
