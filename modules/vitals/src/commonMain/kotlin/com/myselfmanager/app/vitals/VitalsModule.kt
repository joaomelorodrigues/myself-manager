package com.myselfmanager.app.vitals

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.myselfmanager.app.export.LisbonTime
import com.myselfmanager.app.modules.AppModule
import com.myselfmanager.app.modules.ModuleController
import com.myselfmanager.app.modules.moduleProblem
import com.myselfmanager.app.resources.Res
import com.myselfmanager.app.resources.ic_health
import com.myselfmanager.app.ui.theme.HeartStart
import com.myselfmanager.app.ui.theme.HomeIcon
import com.myselfmanager.app.ui.theme.HomeItem
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import kotlinx.coroutines.flow.drop
import com.myselfmanager.app.settings.ProfileStore
import com.myselfmanager.app.server.ServerSyncs
import com.myselfmanager.app.platform.LocalPlatformContext
import androidx.compose.runtime.LaunchedEffect

/**
 * Health (the days read from the phone and the server) as a module: its card on Home, its page, its
 * settings (the health store's access, past days and the bedtime reminder) and its side of the
 * server ([HealthServer]: the days sent with every sync, past days and all history, and the food
 * an assistant logged).
 * It keeps nothing of its own, so it has no field in the backup. Turned off, its days are no
 * longer sent: they wait in Health Connect or Apple Health until it is back on.
 */
object VitalsModule : AppModule {
    override val id = "vitals"
    override val title = "Health"
    override val summary = "Sleep, activity, heart and body"
    override val icon = Res.drawable.ic_health
    override val tint = HeartStart
    override val takesShares = false
    override val backup = null
    override val server = HealthServer
    override val reminders = VitalsReminders.all
    override val hasSettings = true
    override val needsAboutYou = true

    /** The person's measurements changed: they go up too. */
    @Composable
    override fun AppEffects(open: () -> Unit) {
        val context = LocalPlatformContext.current
        LaunchedEffect(context) { ProfileStore.changes.drop(1).collect { ServerSyncs.saved(context, id) } }
    }

    @Composable
    override fun controller(): ModuleController = vitalsViewModel()

    @Composable
    override fun Screen(onClose: () -> Unit, onSettings: () -> Unit) = VitalsTab(onClose = onClose, onSettings = onSettings)

    @Composable
    override fun Settings() = HealthSettings()

    /** Last night's sleep (since midnight, when only the server has it), today's steps and protein; under them, what kept its days off the server. */
    @Composable
    override fun HomeCard(open: () -> Unit) {
        val model = vitalsViewModel()
        val state by model.ui.collectAsStateWithLifecycle()
        LifecycleResumeEffect(model) {
            model.shown()
            onPauseOrDispose {}
        }
        val today = LisbonTime.today()
        val now = state.days.find { it.date == today }
        VitalsHomeCard(
            TodayVitals(
                sleep = formatHours(state.nightHours ?: now?.sleep?.hours),
                steps = formatSteps(now?.activity?.steps),
                protein = formatGrams(now?.food?.proteinG),
            ),
            onClick = open,
            problem = moduleProblem(this),
        )
    }
}

/** Health on Home, each "—" until there is data. */
data class TodayVitals(val sleep: String, val steps: String, val protein: String)

@Composable
fun VitalsHomeCard(today: TodayVitals, problem: String? = null, onClick: () -> Unit) {
    val nothing = today.sleep == "—" && today.steps == "—"
    HomeItem(
        label = "Health",
        title = if (nothing) "No data today" else "Sleep ${today.sleep} · ${today.steps} steps",
        detail = if (today.protein == "—") "Sleep, steps, heart and body" else "Protein ${today.protein}",
        onClick = onClick,
        modifier = Modifier.testTag("home-vitals"),
        leading = { HomeIcon(Res.drawable.ic_health, HeartStart) },
        problem = problem,
        quiet = nothing,
    )
}
