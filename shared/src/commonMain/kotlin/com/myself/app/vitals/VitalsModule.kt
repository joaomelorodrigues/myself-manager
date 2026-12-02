package com.myself.app.vitals

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.myself.app.export.LisbonTime
import com.myself.app.modules.AppModule
import com.myself.app.modules.ModuleController
import com.myself.app.platform.minusDays
import com.myself.app.resources.Res
import com.myself.app.resources.ic_health
import com.myself.app.ui.theme.HeartStart
import com.myself.app.ui.theme.HomeIcon
import com.myself.app.ui.theme.HomeItem
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag

/**
 * Health (the days read from the phone and the NAS) as a module: its card on Home and its page.
 * It keeps nothing of its own, so it has no field in the backup. Sending the health data to the
 * NAS is part of the app itself and goes on with it off.
 */
object VitalsModule : AppModule {
    override val id = "vitals"
    override val title = "Health"
    override val summary = "Sleep, activity, heart and body"
    override val icon = Res.drawable.ic_health
    override val tint = HeartStart
    override val takesShares = false
    override val backup = null

    @Composable
    override fun controller(): ModuleController = vitalsViewModel()

    @Composable
    override fun Screen(onClose: () -> Unit) = VitalsTab(onClose = onClose)

    /** Last night's sleep, today's steps and protein. */
    @Composable
    override fun HomeCard(open: () -> Unit) {
        val state by vitalsViewModel().ui.collectAsStateWithLifecycle()
        val today = LisbonTime.today()
        val now = state.days.find { it.date == today }
        val night = state.days.find { it.date == today.minusDays(1) }
        VitalsHomeCard(
            TodayVitals(
                sleep = formatHours(night?.sleep?.hours),
                steps = formatSteps(now?.activity?.steps),
                protein = formatGrams(now?.food?.proteinG),
            ),
            onClick = open,
        )
    }
}

/** Health on Home, each "—" until there is data. */
data class TodayVitals(val sleep: String, val steps: String, val protein: String)

@Composable
fun VitalsHomeCard(today: TodayVitals, onClick: () -> Unit) {
    HomeItem(
        label = "Health",
        title = if (today.sleep == "—" && today.steps == "—") "No data today" else "Sleep ${today.sleep} · ${today.steps} steps",
        detail = if (today.protein == "—") "Sleep, steps, heart and body" else "Protein ${today.protein}",
        onClick = onClick,
        modifier = Modifier.testTag("home-vitals"),
        leading = { HomeIcon(Res.drawable.ic_health, HeartStart) },
    )
}
