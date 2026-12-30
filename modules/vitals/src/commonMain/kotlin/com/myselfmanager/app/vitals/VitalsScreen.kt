package com.myselfmanager.app.vitals

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.myselfmanager.app.platform.LocalPlatformContext
import com.myselfmanager.app.platform.PlatformBackHandler
import com.myselfmanager.app.platform.appContext
import com.myselfmanager.app.health.LocalRequestHealthAccess
import com.myselfmanager.app.resources.Res
import com.myselfmanager.app.resources.ic_health
import com.myselfmanager.app.ui.theme.CloseButton
import com.myselfmanager.app.ui.theme.EmptyState
import com.myselfmanager.app.ui.theme.ActivityEnd
import com.myselfmanager.app.ui.theme.ActivityStart
import com.myselfmanager.app.ui.theme.AppCard
import com.myselfmanager.app.ui.theme.BodyEnd
import com.myselfmanager.app.ui.theme.BodyStart
import com.myselfmanager.app.ui.theme.FoodEnd
import com.myselfmanager.app.ui.theme.FoodStart
import com.myselfmanager.app.ui.theme.HeartEnd
import com.myselfmanager.app.ui.theme.HeartStart
import com.myselfmanager.app.ui.theme.MetricRing
import com.myselfmanager.app.ui.theme.Muted
import com.myselfmanager.app.ui.theme.SleepEnd
import com.myselfmanager.app.ui.theme.SleepStart
import com.myselfmanager.app.ui.theme.TextPrimary
import com.myselfmanager.app.ui.theme.TextTertiary
import kotlinx.datetime.LocalDate
import kotlin.math.roundToInt
import com.myselfmanager.app.export.LisbonTime
import androidx.compose.ui.platform.testTag
import com.myselfmanager.app.ui.AppEvents
import com.myselfmanager.app.settings.ProfileStore
import com.myselfmanager.app.platform.filesPath

/** The [VitalsViewModel] of the current screen, built with the application context. */
@Composable
fun vitalsViewModel(): VitalsViewModel {
    val app = LocalPlatformContext.current.appContext
    return viewModel { VitalsViewModel(app) }
}

@Composable
fun VitalsTab(onClose: (() -> Unit)? = null, onSettings: (() -> Unit)? = null) {
    val model: VitalsViewModel = vitalsViewModel()
    val state by model.ui.collectAsStateWithLifecycle()
    LifecycleResumeEffect(model) {
        model.shown()
        onPauseOrDispose {}
    }
    // Access was just answered: the days can be read now.
    LaunchedEffect(model) { AppEvents.refresh.collect { model.refresh() } }
    val context = LocalPlatformContext.current
    val saves by ProfileStore.changes.collectAsStateWithLifecycle()
    val profile = remember(saves) { ProfileStore(context.filesPath).read() }
    val targets = healthTargets(profile, state.days.lastOrNull { it.body.weightKg != null }?.body?.weightKg, LisbonTime.today())
    val topic = state.detail
    PlatformBackHandler(enabled = topic != null) { model.close() }
    if (topic == null) {
        val requestAccess = LocalRequestHealthAccess.current
        VitalsScreen(
            state.days, state.selected, state.loading, state.note, model::select, model::open, onClose, onSettings, targets,
            onAboutYou = { AppEvents.aboutYou.value = true }.takeIf { !profile.knowsYou },
            step = state.step,
            onStep = { it.start(context, requestAccess) },
        )
    } else {
        VitalsDetail(
            topic = topic,
            days = state.days,
            selected = state.selected,
            range = state.range,
            onRange = model::setRange,
            onBack = model::close,
            targets = targets,
        )
    }
}

@Composable
fun VitalsScreen(
    days: List<VitalsDay>,
    selected: LocalDate,
    loading: Boolean = false,
    note: String? = null,
    onSelect: (LocalDate) -> Unit,
    onOpen: (VitalsTopic) -> Unit,
    onClose: (() -> Unit)? = null,
    onSettings: (() -> Unit)? = null,
    targets: HealthTargets? = null,
    /** Asks for what the person's own targets need; null when it is known. */
    onAboutYou: (() -> Unit)? = null,
    /** What keeps the phone's days from being read, offered on a day with nothing. */
    step: HealthStep? = null,
    onStep: (HealthStep) -> Unit = {},
) {
    val protein = targets?.proteinG ?: PROTEIN_MIN_G
    val recent = days.takeLast(7).ifEmpty { listOf(VitalsDay.empty(selected)) }
    val day = days.find { it.date == selected } ?: recent.last()
    val week = windowEnding(days, day.date, 7)
    var drag by remember { mutableFloatStateOf(0f) }
    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .pointerInput(selected) {
                detectHorizontalDragGestures(
                    onDragEnd = { drag = 0f },
                    onHorizontalDrag = { _, amount ->
                        drag += amount
                        val index = recent.indexOfFirst { it.date == selected }
                        if (drag > 72 && index > 0) {
                            onSelect(recent[index - 1].date)
                            drag = 0f
                        } else if (drag < -72 && index in 0 until recent.lastIndex) {
                            onSelect(recent[index + 1].date)
                            drag = 0f
                        }
                    },
                )
            }
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Health", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
            if (onSettings != null) com.myselfmanager.app.ui.theme.SettingsButton(onClick = onSettings, contentDescription = "Health settings")
            if (onClose != null) com.myselfmanager.app.ui.theme.CloseButton(onClick = onClose)
        }
        note?.takeIf { !day.blank }?.let {
            AppCard(accent = HeartStart, modifier = Modifier.fillMaxWidth()) {
                Text("Couldn't read everything", color = HeartEnd, style = MaterialTheme.typography.titleSmall)
                Text(it, color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
            }
        }
        DayPills(recent.map { it.date }, selected, onSelect)
        if (day.blank) {
            if (loading) {
                com.myselfmanager.app.ui.theme.LoadingCard()
                com.myselfmanager.app.ui.theme.LoadingCard(lines = 4)
            } else {
                BlankDay(step, note, onStep, onSettings)
            }
            return@Column
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricRing(formatHours(day.sleep.hours), (day.sleep.hours ?: 0.0).toFloat() / SLEEP_TARGET_HOURS.toFloat(), "Sleep", "target 7 h", SleepStart, SleepEnd, { onOpen(VitalsTopic.SLEEP) }, Modifier.weight(1f))
            MetricRing(formatSteps(day.activity.steps), (day.activity.steps ?: 0L).toFloat() / STEP_TARGET, "Steps", "target 9,000", ActivityStart, ActivityEnd, { onOpen(VitalsTopic.ACTIVITY) }, Modifier.weight(1f))
            MetricRing(formatGrams(day.food.proteinG), ((day.food.proteinG ?: 0.0) / protein).toFloat(), "Protein", "target $protein g", FoodStart, FoodEnd, { onOpen(VitalsTopic.FOOD) }, Modifier.weight(1f))
        }
        onAboutYou?.let {
            AppCard(onClick = it, accent = FoodStart, modifier = Modifier.fillMaxWidth().testTag("about-you")) {
                Text("Get targets made for you", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                Text("Five quick questions, for your protein and calories.", color = Muted, style = MaterialTheme.typography.bodyMedium)
            }
        }
        TopicCard(VitalsTopic.HEART, formatBpm(day.heart.restingBpm), "resting", days, day, HeartStart, HeartEnd, onOpen)
        TopicCard(VitalsTopic.BODY, formatKg(day.body.weightKg), null, days, day, BodyStart, BodyEnd, onOpen)
        TopicCard(VitalsTopic.SLEEP, formatHours(day.sleep.hours), null, days, day, SleepStart, SleepEnd, onOpen)
        TopicCard(VitalsTopic.ACTIVITY, formatSteps(day.activity.steps), "steps", days, day, ActivityStart, ActivityEnd, onOpen)
        TopicCard(VitalsTopic.FOOD, formatKcal(day.food.kcal), null, days, day, FoodStart, FoodEnd, onOpen)
    }
}

/** A day with nothing recorded: why, when that is known, and the button that fixes it. */
@Composable
private fun BlankDay(step: HealthStep?, note: String?, onStep: (HealthStep) -> Unit, onSettings: (() -> Unit)?) {
    when {
        step == HealthStep.ACCESS ->
            EmptyState("No data yet", "Health shows your sleep, steps, heart and weight once you allow it.", icon = Res.drawable.ic_health, action = "Allow access", onAction = { onStep(step) })
        step != null ->
            EmptyState("No data yet", "Health reads your days from Health Connect.", icon = Res.drawable.ic_health, action = step.action, onAction = { onStep(step) })
        note != null ->
            EmptyState("Nothing on this day", note, icon = Res.drawable.ic_health, action = "Health settings".takeIf { onSettings != null }, onAction = { onSettings?.invoke() })
        else -> EmptyState("Nothing on this day", "What your phone or watch records shows here.", icon = Res.drawable.ic_health)
    }
}

/**
 * A topic at a glance: its number ([unit] says of what), how it compares with the person's week, and
 * the week's line. Not there for who has never recorded it.
 */
@Composable
private fun TopicCard(
    topic: VitalsTopic,
    value: String,
    unit: String?,
    days: List<VitalsDay>,
    day: VitalsDay,
    start: Color,
    end: Color,
    onOpen: (VitalsTopic) -> Unit,
) {
    if (days.none { topic.valueOn(it) != null }) return
    val week = windowEnding(days, day.date, 7)
    AppCard(onClick = { onOpen(topic) }, modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.size(8.dp).background(start, CircleShape))
                    Text(topic.title, style = MaterialTheme.typography.titleSmall, color = TextPrimary)
                }
                if (topic.valueOn(day) == null) {
                    Text("No record on this day", color = Muted, style = MaterialTheme.typography.bodyMedium)
                } else {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(value, style = MaterialTheme.typography.headlineSmall, color = TextPrimary, modifier = Modifier.alignByBaseline())
                        if (unit != null) Text(unit, style = MaterialTheme.typography.bodySmall, color = Muted, modifier = Modifier.alignByBaseline())
                    }
                    weekLine(topic, days, day.date, LisbonTime.today())?.let { Text(it, color = Muted, style = MaterialTheme.typography.bodySmall) }
                }
            }
            TrendLine(topic, week.map { (topic.valueOn(it) ?: 0.0).toFloat() }, start, end, Modifier.size(width = 112.dp, height = 48.dp))
            Text("›", style = MaterialTheme.typography.titleLarge, color = TextTertiary)
        }
    }
}

@Composable
fun VitalsDetail(
    topic: VitalsTopic,
    days: List<VitalsDay>,
    selected: LocalDate,
    range: Int,
    onRange: (Int) -> Unit,
    onBack: () -> Unit,
    targets: HealthTargets? = null,
) {
    val protein = targets?.proteinG ?: PROTEIN_MIN_G
    val series = remember(days, selected, range) { windowEnding(days, selected, range) }
    val compared = weekLine(topic, days, selected, LisbonTime.today())
    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(topic.title, style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
            CloseButton(onClick = onBack)
        }
        val day = series.last()
        val value = topic.valueOn(day)
        when (topic) {
            VitalsTopic.SLEEP -> Headline(formatHours(value), "No sleep recorded", value, compared)
            VitalsTopic.ACTIVITY -> Headline("${formatSteps(day.activity.steps)} steps", "No steps recorded", value, compared)
            VitalsTopic.HEART -> Headline("${formatBpm(day.heart.restingBpm)} resting", "No resting heart rate", value, compared)
            VitalsTopic.BODY -> Headline(formatKg(value), "No weight recorded", value, compared)
            VitalsTopic.FOOD -> Headline(formatKcal(day.food.kcal), if (day.food.logged) "No calories logged" else "No food logged", value, compared)
        }
        com.myselfmanager.app.ui.theme.SegmentedTabs(
            items = listOf("7 days", "30 days"),
            selected = if (range == 30) 1 else 0,
            onSelect = { onRange(if (it == 1) 30 else 7) },
        )
        val values = series.map { (topic.valueOn(it) ?: 0.0).toFloat() }
        when (topic) {
            VitalsTopic.SLEEP -> {
                BarsCard("Hours of sleep", series, values, SleepStart, SleepEnd, SLEEP_TARGET_HOURS.toFloat(), "target 7 h") { formatHours(it.toDouble()) }
                Stages(day.sleep)
                Facts("Bedtime" to day.sleep.bedtime?.let(::bedtimeNote))
            }
            VitalsTopic.ACTIVITY -> {
                BarsCard("Steps", series, values, ActivityStart, ActivityEnd, STEP_TARGET.toFloat(), "target 9,000") { formatSteps(it.toLong()) }
                Facts(
                    "Active calories" to day.activity.activeKcal?.let { formatKcal(it.roundToInt()) },
                    "Distance" to day.activity.distanceKm?.let(::formatKm),
                )
            }
            VitalsTopic.HEART -> {
                BarsCard("Resting heart rate", series, values, HeartStart, HeartEnd) { "${it.roundToInt()} bpm" }
                val heart = day.heart
                Facts(
                    "Asleep" to heart.sleepBpm?.let(::formatBpm),
                    "Lowest to highest" to heart.minBpm?.let { low -> heart.maxBpm?.let { "$low–$it bpm" } },
                    "Blood oxygen (SpO2)" to heart.spo2?.let(::formatPercent),
                    "Heart rate variability" to heart.hrvMs?.let { "${it.roundToInt()} ms${if (heart.hrvManual) " (manual)" else ""}" },
                )
            }
            VitalsTopic.BODY -> {
                AppCard(Modifier.fillMaxWidth()) {
                    Text("Weight", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                    if (values.count { it > 0f } < 2) {
                        Text("Too few records for a line.", color = TextTertiary, style = MaterialTheme.typography.bodySmall)
                    } else {
                        TrendLine(topic, values, BodyStart, BodyEnd, Modifier.fillMaxWidth().height(132.dp))
                        DayLabels(series)
                    }
                }
                Facts("Body fat" to day.body.fatPercent?.let(::formatPercent), "Muscle" to day.body.muscleKg?.let(::formatKg))
            }
            VitalsTopic.FOOD -> {
                BarsCard("Calories", series, values, FoodStart, FoodEnd, targets?.kcal?.toFloat(), targets?.kcal?.let { "target ${formatKcal(it)}" }, ::kcalText)
                day.food.meals.forEach { MealRow(it) }
                Facts("Protein" to day.food.proteinG?.let { "${formatGrams(it)} of $protein g" })
                BarsCard("Protein", series, series.map { (it.food.proteinG ?: 0.0).toFloat() }, FoodStart, FoodEnd, protein.toFloat(), "target $protein g") { "${it.roundToInt()} g" }
                if (targets != null) Text("Targets are estimates from your profile, not medical advice.", color = TextTertiary, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun DayPills(dates: List<LocalDate>, selected: LocalDate, onSelect: (LocalDate) -> Unit) {
    val scroll = rememberScrollState()
    LaunchedEffect(selected) {
        withFrameNanos { }
        scroll.scrollTo(scroll.maxValue)
    }
    Row(Modifier.horizontalScroll(scroll), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        dates.forEach { date ->
            val on = date == selected
            Surface(
                onClick = { onSelect(date) },
                shape = RoundedCornerShape(24.dp),
                color = if (on) com.myselfmanager.app.ui.theme.Accent else MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.size(width = 48.dp, height = 60.dp),
            ) {
                Column(verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(shortWeekday(date), color = if (on) com.myselfmanager.app.ui.theme.Ink else Muted, style = MaterialTheme.typography.labelMedium)
                    Text("${date.day}", color = if (on) com.myselfmanager.app.ui.theme.Ink else TextPrimary, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
private fun Stages(sleep: SleepView) {
    val parts = listOf(
        Triple("Deep", sleep.deepMin, Color(0xFF7C6CFF)),
        Triple("Light", sleep.lightMin, SleepEnd),
        Triple("REM", sleep.remMin, BodyStart),
        Triple("Awake", sleep.awakeMin, FoodStart),
    )
    val total = parts.sumOf { it.second }.takeIf { it > 0.0 } ?: return
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth().height(12.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            parts.forEach { (_, minutes, color) ->
                if (minutes > 0) {
                    Box(Modifier.weight((minutes / total).toFloat()).height(12.dp).background(color, RoundedCornerShape(6.dp)))
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            parts.forEach { (name, _, color) ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Box(Modifier.size(6.dp).background(color, CircleShape))
                    Text(name, color = TextTertiary, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

@Composable
private fun MealRow(meal: MealView) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("${meal.meal}${meal.time?.let { " · $it" } ?: ""}", color = Color.White, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            meal.description?.let { Text(it, color = Muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        }
        meal.kcal?.let { Text(formatKcal(it), color = Color.White, style = MaterialTheme.typography.labelLarge) }
    }
}

/** The page's number and how it compares with the week; without a [value], only that there is [none]. */
@Composable
private fun Headline(text: String, none: String, value: Double?, compared: String?) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (value == null) {
            Text(none, style = MaterialTheme.typography.titleLarge, color = Muted)
        } else {
            Text(text, style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
            if (compared != null) Text(compared, color = Muted, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** What else the day has, a line each; what it hasn't is left out. */
@Composable
private fun Facts(vararg facts: Pair<String, String?>) {
    facts.forEach { (name, value) ->
        if (value != null) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(name, color = Muted, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                Text(value, color = TextPrimary, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
