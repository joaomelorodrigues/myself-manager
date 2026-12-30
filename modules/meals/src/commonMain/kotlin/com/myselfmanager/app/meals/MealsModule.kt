package com.myselfmanager.app.meals

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.myselfmanager.app.meals.resources.Res
import com.myselfmanager.app.meals.resources.ic_meals
import com.myselfmanager.app.modules.AppModule
import com.myselfmanager.app.modules.ModuleController
import com.myselfmanager.app.modules.moduleProblem
import com.myselfmanager.app.platform.LocalPlatformContext
import com.myselfmanager.app.platform.appContext
import com.myselfmanager.app.platform.filesPath
import com.myselfmanager.app.server.ModuleServerSettings
import com.myselfmanager.app.settings.BackupSection
import com.myselfmanager.app.ui.DayRow
import com.myselfmanager.app.ui.theme.HomeIcon
import com.myselfmanager.app.ui.theme.HomeItem
import kotlinx.coroutines.delay

/** The gold of Meal Planner, clear of the app's orange. */
val MealsTint = Color(0xFFF6C445)

/**
 * Meal Planner as a module: today's next meal on Home, the day's meals in "Your day", its page,
 * the recipe pages shared into it, its timers' alarm, its field in the backup, and its place on the
 * Myself Manager Server ([MealsServer]), where it can be a household's.
 */
object MealsModule : AppModule {
    override val id = "meals"
    override val title = "Meal Planner"
    override val summary = "Recipes from any site, the week's meals, groceries"
    override val icon = Res.drawable.ic_meals
    override val tint = MealsTint
    override val takesShares = true
    override val backup = MealsBackup
    override val server = MealsServer
    override val hasSettings = true

    override fun keepsAs(text: String) = if (firstUrl(text) != null) "Recipe" else "Grocery"

    @Composable
    override fun controller(): ModuleController = mealsModel()

    @Composable
    override fun Screen(onClose: () -> Unit, onSettings: () -> Unit) {
        val model = mealsModel()
        RefreshOnResume(model)
        MealsTab(model, onClose = onClose, onSettings = onSettings)
    }

    @Composable
    override fun Settings() = ModuleServerSettings(this)

    /** Today's next meal (a tap opens its recipe); else what there is to buy and how many recipes. */
    @Composable
    override fun HomeCard(open: () -> Unit) {
        val model = mealsModel()
        RefreshOnResume(model)
        val state by model.ui.collectAsStateWithLifecycle()
        val file = state.file
        val today = file.mealsOn(state.today)
        val next = today.firstOrNull { !it.done }
        val recipe = file.recipe(next?.recipeId)
        val toBuy = file.groceries.count { !it.done }
        val detail = listOfNotNull(
            today.filter { !it.done }.drop(1).firstOrNull()?.let { "Then ${MealSlot.of(it.slot).label.lowercase()}: ${file.mealTitle(it)}" },
            // With nothing planned the title says it already.
            toBuy.takeIf { it > 0 && today.isNotEmpty() }?.let { "$it to buy" },
            recipeCount(file.recipes.size).takeIf { next == null },
        ).joinToString(" · ").ifEmpty { summary }
        MealsHomeCard(
            label = if (next != null) "${MealSlot.of(next.slot).label} today" else title,
            title = next?.let { file.mealTitle(it) } ?: if (today.isNotEmpty()) "Today's meals are done" else if (toBuy > 0) "$toBuy to buy" else "Nothing planned",
            detail = detail,
            image = recipe?.image,
            problem = moduleProblem(this),
            quiet = next == null,
        ) {
            when {
                recipe != null -> {
                    model.openStart()
                    model.open(recipe.id)
                }
                today.isEmpty() && toBuy > 0 -> model.openStart(MealsSection.GROCERIES)
                file.plan.isNotEmpty() -> model.openStart(MealsSection.PLAN)
                else -> model.openStart()
            }
            open()
        }
    }

    /** Today's planned meals, each ticked once cooked; no part in the day while nothing was ever planned. */
    @Composable
    override fun todayRows(): List<DayRow>? {
        val state by mealsModel().ui.collectAsStateWithLifecycle()
        if (state.file.plan.isEmpty()) return null
        return state.file.mealsOn(state.today).map { meal ->
            DayRow("${MealSlot.of(meal.slot).label}: ${state.file.mealTitle(meal)}", meal.done)
        }
    }

    /** A cooking timer that ended, wherever the app is. */
    @Composable
    override fun note(): String? {
        val state by mealsModel().ui.collectAsStateWithLifecycle()
        return state.alarm
    }

    /** The timers keep counting on every page, and ring when they end. */
    @Composable
    override fun AppEffects(open: () -> Unit) {
        val model = mealsModel()
        val state by model.ui.collectAsStateWithLifecycle()
        if (state.timers.isNotEmpty()) {
            LaunchedEffect(state.timers) {
                while (true) {
                    model.checkTimers()
                    delay(500)
                }
            }
        }
    }
}

/** The Meal Planner model: one for the whole app, so Home, a share and the page see the same file. */
@Composable
fun mealsModel(): MealsViewModel {
    val context = LocalPlatformContext.current.appContext
    return viewModel { MealsViewModel(context) }
}

/** On resume: the day (after midnight). */
@Composable
private fun RefreshOnResume(model: MealsViewModel) {
    LifecycleResumeEffect(model) {
        model.refresh()
        onPauseOrDispose { }
    }
}

/**
 * `mealPlanner` in the backup: the person's own Meal Planner (a household's is on the Myself Manager Server).
 * A backup without it leaves the phone's alone.
 */
val MealsBackup = BackupSection(
    key = "mealPlanner",
    serializer = MealsFile.serializer(),
    read = { context -> MealsStore(context.filesPath).own.read() },
    write = { context, file -> MealsStore(context.filesPath).own.write(file) },
    describe = { file -> recipeCount(file.recipes.size) },
)

/**
 * Meal Planner on Home: [label] says which meal ("Dinner today"), [title] what it is, [image] its
 * recipe's photo (the module's icon without one), [problem] its last problem with the server.
 */
@Composable
fun MealsHomeCard(label: String, title: String, detail: String, image: String? = null, problem: String? = null, quiet: Boolean = false, onClick: () -> Unit) {
    HomeItem(
        label = label,
        title = title,
        detail = detail,
        onClick = onClick,
        modifier = Modifier.testTag("home-meals"),
        leading = {
            if (image != null) RecipePhoto(image, Modifier.fillMaxSize()) else HomeIcon(MealsModule.icon, MealsModule.tint)
        },
        problem = problem,
        quiet = quiet,
    )
}
