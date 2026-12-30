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
import com.myselfmanager.app.ui.weekdayName
import com.myselfmanager.app.ui.theme.CloseButton
import com.myselfmanager.app.ui.theme.ActivityEnd
import com.myselfmanager.app.ui.theme.ActivityStart
import com.myselfmanager.app.ui.theme.AppCard
import com.myselfmanager.app.ui.theme.AreaChart
import com.myselfmanager.app.ui.theme.BodyEnd
import com.myselfmanager.app.ui.theme.BodyStart
import com.myselfmanager.app.ui.theme.FoodEnd
import com.myselfmanager.app.ui.theme.FoodStart
import com.myselfmanager.app.ui.theme.GradientBars
import com.myselfmanager.app.ui.theme.HeartEnd
import com.myselfmanager.app.ui.theme.HeartStart
import com.myselfmanager.app.ui.theme.MetricRing
import com.myselfmanager.app.ui.theme.Muted
import com.myselfmanager.app.ui.theme.SleepEnd
import com.myselfmanager.app.ui.theme.SleepStart
import com.myselfmanager.app.ui.theme.TextPrimary
import com.myselfmanager.app.ui.theme.TextTertiary
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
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
    val context = LocalPlatformContext.current
    val saves by ProfileStore.changes.collectAsStateWithLifecycle()
    val profile = remember(saves) { ProfileStore(context.filesPath).read() }
    val targets = healthTargets(profile, state.days.lastOrNull { it.body.weightKg != null }?.body?.weightKg, LisbonTime.today())
    val topic = state.detail
    PlatformBackHandler(enabled = topic != null) { model.close() }
    if (topic == null) {
        VitalsScreen(state.days, state.selected, state.loading, state.note, model::select, model::open, onClose, onSettings, targets, onAboutYou = { AppEvents.aboutYou.value = true }.takeIf { !profile.knowsYou })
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
        note?.let {
            AppCard(accent = HeartStart, modifier = Modifier.fillMaxWidth()) {
                Text("Couldn't read everything", color = HeartEnd, style = MaterialTheme.typography.titleSmall)
                Text(it, color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
            }
        }
        DayPills(recent.map { it.date }, selected, onSelect)
        if (loading && days.isEmpty()) {
            com.myselfmanager.app.ui.theme.LoadingCard()
            com.myselfmanager.app.ui.theme.LoadingCard(lines = 4)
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
        TrendCard(
            title = "Heart",
            value = formatBpm(day.heart.restingBpm),
            caption = listOfNotNull("resting", day.heart.hrvMs?.let { "HRV ${it.roundToInt()} ms" }).joinToString(" · "),
            values = week.map { (it.heart.restingBpm ?: 0).toFloat() },
            labels = weekLabels(week),
            start = HeartStart,
            end = HeartEnd,
            onClick = { onOpen(VitalsTopic.HEART) },
            valueText = { "${it.roundToInt()} bpm" },
        )
        TrendCard(
            title = "Body",
            value = formatKg(day.body.weightKg),
            caption = "${formatPercent(day.body.fatPercent)} fat · ${formatKg(day.body.muscleKg)} muscle",
            values = week.map { (it.body.weightKg ?: 0.0).toFloat() },
            labels = weekLabels(week),
            start = BodyStart,
            end = BodyEnd,
            onClick = { onOpen(VitalsTopic.BODY) },
            valueText = { formatKg(it.toDouble()) },
        )
        Text("Swipe sideways to change day.", color = TextTertiary, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun TrendCard(
    title: String,
    value: String,
    caption: String,
    values: List<Float>,
    labels: List<String>,
    start: Color,
    end: Color,
    onClick: () -> Unit,
    valueText: (Float) -> String,
) {
    AppCard(onClick = onClick, accent = start, modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(8.dp).background(start, CircleShape))
            Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary, modifier = Modifier.weight(1f))
            Text("›", style = MaterialTheme.typography.titleLarge, color = TextTertiary)
        }
        Text(value, style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
        Text(caption, color = Muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        AreaChart(values, labels, start, end, valueText = valueText)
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
    val series = windowEnding(days, selected, range)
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
        com.myselfmanager.app.ui.theme.SegmentedTabs(
            items = listOf("7 days", "30 days"),
            selected = if (range == 30) 1 else 0,
            onSelect = { onRange(if (it == 1) 30 else 7) },
        )
        when (topic) {
            VitalsTopic.SLEEP -> {
                val day = series.last()
                Headline(formatHours(day.sleep.hours), bedtimeNote(day.sleep.bedtime))
                Stages(day.sleep)
                ChartCard("Hours of sleep", series.map { (it.sleep.hours ?: 0.0).toFloat() }, series, SleepStart, SleepEnd, SLEEP_TARGET_HOURS.toFloat(), "target 7h") { formatHours(it.toDouble()) }
            }
            VitalsTopic.ACTIVITY -> {
                val day = series.last()
                Headline(formatSteps(day.activity.steps), "${formatKcal(day.activity.activeKcal?.roundToInt())} · ${formatKm(day.activity.distanceKm)}")
                ChartCard("Steps", series.map { (it.activity.steps ?: 0L).toFloat() }, series, ActivityStart, ActivityEnd, STEP_TARGET.toFloat(), "target 9,000") { formatSteps(it.toLong()) }
            }
            VitalsTopic.HEART -> {
                val day = series.last()
                Headline(formatBpm(day.heart.restingBpm), heartLine(day.heart))
                ChartCard("Resting HR", series.map { (it.heart.restingBpm ?: 0).toFloat() }, series, HeartStart, HeartEnd) { "${it.roundToInt()} bpm" }
            }
            VitalsTopic.BODY -> {
                val day = series.last()
                Headline(formatKg(day.body.weightKg), "${formatPercent(day.body.fatPercent)} fat · ${formatKg(day.body.muscleKg)} muscle")
                ChartCard("Weight", series.map { (it.body.weightKg ?: 0.0).toFloat() }, series, BodyStart, BodyEnd, line = true) { formatKg(it.toDouble()) }
            }
            VitalsTopic.FOOD -> {
                val day = series.last()
                Headline(formatKcal(day.food.kcal), listOfNotNull(targets?.kcal?.let { "target ${formatKcal(it)}" }, "protein ${formatGrams(day.food.proteinG)} of $protein g").joinToString(" · "))
                if (!day.food.logged) {
                    EmptyLine("No food logged on this day.")
                } else {
                    day.food.meals.forEach { MealRow(it) }
                }
                ChartCard("kcal", series.map { (it.food.kcal ?: 0).toFloat() }, series, FoodStart, FoodEnd, targets?.kcal?.toFloat(), targets?.kcal?.let { "target ${formatKcal(it)}" }) { "${it.roundToInt()} kcal" }
                ChartCard("Protein (g)", series.map { (it.food.proteinG ?: 0.0).toFloat() }, series, FoodStart, FoodEnd, protein.toFloat(), "target $protein g") { "${it.roundToInt()} g" }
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
        Text(meal.kcal?.let { "$it kcal" } ?: "—", color = Color.White, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
private fun ChartCard(
    title: String,
    values: List<Float>,
    series: List<VitalsDay>,
    start: Color,
    end: Color,
    target: Float? = null,
    targetLabel: String? = null,
    line: Boolean = false,
    valueText: (Float) -> String = { it.roundToInt().toString() },
) {
    AppCard(accent = start, modifier = Modifier.fillMaxWidth()) {
        Text(title, color = TextPrimary, style = MaterialTheme.typography.titleMedium)
        if (line) {
            AreaChart(values, weekLabels(series), start, end, valueText = valueText)
        } else {
            GradientBars(values, weekLabels(series), start, end, target = target, targetLabel = targetLabel, valueText = valueText)
        }
    }
}

private fun weekLabels(days: List<VitalsDay>): List<String> =
    if (days.size > 10) days.map { if (it.date.day == 1 || it.date.dayOfWeek.isoDayNumber == 1) shortWeekday(it.date) else "" }
    else days.map { shortWeekday(it.date) }

/** "Mon". */
private fun shortWeekday(date: LocalDate): String = weekdayName(date).take(3)

@Composable
private fun Headline(value: String, caption: String) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(value, style = MaterialTheme.typography.headlineMedium, color = Color.White)
        Text(caption, color = Muted, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun EmptyLine(text: String) {
    Text(text, color = Muted, style = MaterialTheme.typography.bodyLarge)
}

private fun heartLine(heart: HeartView): String {
    val range = if (heart.minBpm != null && heart.maxBpm != null) "${heart.minBpm}–${heart.maxBpm} bpm" else "no range"
    val hrv = heart.hrvMs?.let { "${it.roundToInt()} ms${if (heart.hrvManual) " manual" else ""}" } ?: "no HRV"
    return "Resting ${formatBpm(heart.restingBpm)} · sleep ${formatBpm(heart.sleepBpm)} · $range · SpO2 ${formatPercent(heart.spo2)} · HRV $hrv"
}
