package com.myself.app.nutri

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.myself.app.export.LisbonTime
import com.myself.app.migration.inEnglish
import com.myself.app.migration.englishEatenKey
import com.myself.app.modules.AppModule
import com.myself.app.modules.ModuleController
import com.myself.app.modules.nasProblem
import com.myself.app.notify.ReminderScheduler
import com.myself.app.platform.localTimeNow
import com.myself.app.resources.Res
import com.myself.app.resources.ic_nutri
import com.myself.app.settings.BackupSection
import com.myself.app.ui.DayRow
import com.myself.app.ui.theme.AccentChip
import com.myself.app.ui.theme.FoodStart
import com.myself.app.ui.theme.HomeIcon
import com.myself.app.ui.theme.HomeItem
import com.myself.app.ui.theme.Lilac
import kotlinx.serialization.Serializable

/**
 * Nutrition as a module: the next meal on Home, the day's meals in "Your day", its page, its
 * reminders (meals, supper, Sunday prep and the fasting window), its field in the backup and its
 * folder on the NAS ([NutriNas]).
 */
object NutriModule : AppModule {
    override val id = "nutri"
    override val title = "Nutrition"
    override val summary = "Meal plan, recipes and fasting"
    override val icon = Res.drawable.ic_nutri
    override val tint = FoodStart
    override val takesShares = false
    override val backup = NutriBackupSection
    override val nas = NutriNas
    override val hasSettings = true
    override val reminders = setOf(
        ReminderScheduler.ACTION_MEAL,
        ReminderScheduler.ACTION_SUPPER,
        ReminderScheduler.ACTION_BATCH,
        ReminderScheduler.ACTION_FAST_OPEN,
        ReminderScheduler.ACTION_FAST_CLOSE,
        ReminderScheduler.ACTION_FAST_SUMMARY,
    )

    @Composable
    override fun controller(): ModuleController = nutriViewModel()

    @Composable
    override fun Screen(onClose: () -> Unit, onSettings: () -> Unit) {
        val model = nutriViewModel()
        RefreshOnResume(model)
        NutriTab(model, onExit = onClose, onSettings = onSettings)
    }

    @Composable
    override fun Settings() = NutriSettings()

    /** The next meal of the plan, with the fasting window beside it; a tap opens its recipe. */
    @Composable
    override fun HomeCard(open: () -> Unit) {
        val model = nutriViewModel()
        RefreshOnResume(model)
        val state by model.ui.collectAsStateWithLifecycle()
        val plan = state.plan
        val today = LisbonTime.today()
        val now = localTimeNow()
        val choice = state.todayChoice
        val upcoming = plan?.let { nextAgenda(it, today, now, choice, state.tomorrowChoice) }
        val problem = nasProblem(this)
        if (plan == null || upcoming == null) {
            HomeItem(
                label = title,
                title = if (plan == null) "No meal plan" else "No more meals today",
                detail = summary,
                onClick = open,
                modifier = Modifier.testTag("home-nutri"),
                leading = { HomeIcon(icon, tint) },
                problem = problem,
            )
            return
        }
        val recipe = plan.recipes.firstOrNull { it.id == upcoming.recipeId }
        val macros = recipe?.let { scaled(it, upcoming.servings) }
        val fasting = plan.fasting?.modes?.firstOrNull { it.id == choice.mode }?.let { mode ->
            val window = windowOf(mode, choice)
            "${choice.mode} · ${fastingLabel(now, window.first, window.second).substringBefore(" · ")}"
        }
        NutriHomeCard(
            NextMeal(
                title = upcoming.recipeName,
                meta = "${macros?.kcal?.toInt() ?: "—"} kcal · ${macros?.protein_g?.toInt() ?: "—"} g",
                image = recipe?.imageFile,
                fasting = fasting,
            ),
            onClick = {
                model.openRecipe(upcoming.recipeId, upcoming.servings)
                open()
            },
            problem = problem,
        )
    }

    /** Today's meals of the plan, each ticked once eaten; none without a plan. */
    @Composable
    override fun todayRows(): List<DayRow> {
        val state by nutriViewModel().ui.collectAsStateWithLifecycle()
        val plan = state.plan ?: return emptyList()
        return agenda(plan, LisbonTime.today(), state.todayChoice).map { meal ->
            DayRow(meal.title.ifBlank { meal.recipeName }, meal.key in state.eaten)
        }
    }
}

/** On resume: the clock, the date (after midnight) and anything changed elsewhere. */
@Composable
private fun RefreshOnResume(model: NutriViewModel) {
    LifecycleResumeEffect(model) {
        model.refresh()
        onPauseOrDispose { }
    }
}

/** The next meal on Home. */
data class NextMeal(val title: String, val meta: String, val image: String?, val fasting: String? = null)

/** The next meal on Home; [problem] is Nutrition's last problem with the NAS. */
@Composable
fun NutriHomeCard(meal: NextMeal, problem: String? = null, onClick: () -> Unit) {
    HomeItem(
        label = "Next meal",
        title = meal.title,
        detail = meal.meta,
        onClick = onClick,
        modifier = Modifier.testTag("home-nutri"),
        leading = {
            if (meal.image.isNullOrBlank()) {
                HomeIcon(Res.drawable.ic_nutri, FoodStart)
            } else {
                RecipePhoto(meal.image, meal.title, Modifier.fillMaxSize().testTag("home-meal-photo"))
            }
        },
        trailing = meal.fasting?.let { fasting -> { AccentChip(fasting.substringBefore(" · "), Lilac) } },
        problem = problem,
    )
}

/** The day choices, what was eaten and the shopping list, as the backup keeps them. */
@Serializable
data class NutriBackup(
    val choices: Map<String, DayChoice> = emptyMap(),
    val eaten: List<String> = emptyList(),
    val shop: List<String> = emptyList(),
)

/**
 * `nutri` in the backup. A file without it (version 1, or a build without Nutrition) leaves the
 * phone's choices, meals eaten and shopping list alone.
 */
internal val NutriBackupSection = BackupSection(
    key = "nutri",
    serializer = NutriBackup.serializer(),
    read = { context ->
        NutriBackup(
            choices = NutriPrefs.choices(context),
            eaten = NutriPrefs.eaten(context).sorted(),
            shop = NutriPrefs.shop(context).sorted(),
        )
    },
    write = { context, backup -> NutriPrefs.restore(context, backup.eaten.toSet(), backup.shop.toSet(), backup.choices) },
    upgrade = { backup ->
        backup.copy(
            choices = backup.choices.mapValues { it.value.inEnglish() },
            eaten = backup.eaten.map(::englishEatenKey),
        )
    },
)
