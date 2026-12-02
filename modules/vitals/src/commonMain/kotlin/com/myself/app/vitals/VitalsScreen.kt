package com.myself.app.vitals

import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.myself.app.platform.LocalPlatformContext
import com.myself.app.platform.PlatformBackHandler
import com.myself.app.platform.appContext
import com.myself.app.ui.theme.AccentChip
import com.myself.app.ui.theme.CloseButton
import com.myself.app.ui.theme.ActivityEnd
import com.myself.app.ui.theme.ActivityStart
import com.myself.app.ui.theme.AppCard
import com.myself.app.ui.theme.AreaChart
import com.myself.app.ui.theme.BodyEnd
import com.myself.app.ui.theme.BodyStart
import com.myself.app.ui.theme.FoodEnd
import com.myself.app.ui.theme.FoodStart
import com.myself.app.ui.theme.GradientBars
import com.myself.app.ui.theme.HeartEnd
import com.myself.app.ui.theme.HeartStart
import com.myself.app.ui.theme.MetricRing
import com.myself.app.ui.theme.Muted
import com.myself.app.ui.theme.SleepEnd
import com.myself.app.ui.theme.SleepStart
import com.myself.app.ui.theme.SurfaceHigh
import com.myself.app.ui.theme.TextPrimary
import com.myself.app.ui.theme.TextTertiary
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import kotlin.math.roundToInt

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
    val topic = state.detail
    PlatformBackHandler(enabled = topic != null) { model.close() }
    if (topic == null) {
        VitalsScreen(state.days, state.selected, state.loading, state.note, model::select, model::open, onClose, onSettings)
    } else {
        VitalsDetail(
            topic = topic,
            days = state.days,
            selected = state.selected,
            range = state.range,
            onRange = model::setRange,
            onBack = model::close,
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
) {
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
            if (onSettings != null) com.myself.app.ui.theme.SettingsButton(onClick = onSettings, contentDescription = "Health settings")
            if (onClose != null) com.myself.app.ui.theme.CloseButton(onClick = onClose)
        }
        note?.let {
            AppCard(accent = HeartStart, modifier = Modifier.fillMaxWidth()) {
                Text("Couldn't read everything", color = HeartEnd, style = MaterialTheme.typography.titleSmall)
                Text(it, color = TextPrimary, style = MaterialTheme.typography.bodyMedium)
            }
        }
        DayPills(recent.map { it.date }, selected, onSelect)
        if (loading && days.isEmpty()) {
            com.myself.app.ui.theme.LoadingCard()
            com.myself.app.ui.theme.LoadingCard(lines = 4)
            return@Column
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            MetricRing(formatHours(day.sleep.hours), (day.sleep.hours ?: 0.0).toFloat() / SLEEP_TARGET_HOURS.toFloat(), "Sleep", "target 7 h", SleepStart, SleepEnd, { onOpen(VitalsTopic.SLEEP) }, Modifier.weight(1f))
            MetricRing(formatSteps(day.activity.steps), (day.activity.steps ?: 0L).toFloat() / STEP_TARGET, "Steps", "target 9,000", ActivityStart, ActivityEnd, { onOpen(VitalsTopic.ACTIVITY) }, Modifier.weight(1f))
            MetricRing(formatGrams(day.food.proteinG), ((day.food.proteinG ?: 0.0) / PROTEIN_MIN_G).toFloat(), "Protein", "target 120 g", FoodStart, FoodEnd, { onOpen(VitalsTopic.FOOD) }, Modifier.weight(1f))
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
) {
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
        com.myself.app.ui.theme.SegmentedTabs(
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
                Headline(formatKcal(day.food.kcal), "Protein ${formatGrams(day.food.proteinG)} · target 120–165 g")
                if (!day.food.logged) {
                    EmptyLine("No food logged on this day.")
                } else {
                    day.food.meals.forEach { MealRow(it) }
                }
                ChartCard("kcal", series.map { (it.food.kcal ?: 0).toFloat() }, series, FoodStart, FoodEnd) { "${it.roundToInt()} kcal" }
                ChartCard("Protein (g)", series.map { (it.food.proteinG ?: 0.0).toFloat() }, series, FoodStart, FoodEnd, PROTEIN_MIN_G.toFloat(), "target 120 g") { "${it.roundToInt()} g" }
            }
        }
    }
}

@Composable
private fun DayPills(dates: List<LocalDate>, selected: LocalDate, onSelect: (LocalDate) -> Unit) {
    val names = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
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
                color = if (on) com.myself.app.ui.theme.Primary else MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.size(width = 48.dp, height = 60.dp),
            ) {
                Column(verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(names[date.dayOfWeek.isoDayNumber - 1], color = if (on) com.myself.app.ui.theme.Ink else Muted, style = MaterialTheme.typography.labelMedium)
                    Text("${date.day}", color = if (on) com.myself.app.ui.theme.Ink else TextPrimary, style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}

@Composable
private fun SleepCard(day: VitalsDay, week: List<VitalsDay>, onClick: () -> Unit) {
    SectionCard("Sleep", SleepStart, onClick) {
        Text(formatHours(day.sleep.hours), style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
        Text(
            listOfNotNull(day.sleep.bedtime?.let { "Bed $it" }, day.sleep.wake?.let { "Wake $it" }).joinToString(" · ").ifBlank { "No sleep session" },
            color = Muted,
        )
        AccentChip(bedtimeNote(day.sleep.bedtime), SleepEnd)
        Stages(day.sleep)
        GradientBars(week.map { (it.sleep.hours ?: 0.0).toFloat() }, weekLabels(week), SleepStart, SleepEnd, target = SLEEP_TARGET_HOURS.toFloat(), targetLabel = "target 7h", valueText = { formatHours(it.toDouble()) })
    }
}

@Composable
private fun ActivityCard(day: VitalsDay, week: List<VitalsDay>, onClick: () -> Unit) {
    SectionCard("Activity", ActivityStart, onClick) {
        Text(formatSteps(day.activity.steps), style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
        Text("${formatKcal(day.activity.activeKcal?.roundToInt())} active · ${formatKm(day.activity.distanceKm)}", color = Muted)
        GradientBars(week.map { (it.activity.steps ?: 0L).toFloat() }, weekLabels(week), ActivityStart, ActivityEnd, target = STEP_TARGET.toFloat(), targetLabel = "target 9,000", valueText = { formatSteps(it.toLong()) })
    }
}

@Composable
private fun HeartCard(day: VitalsDay, onClick: () -> Unit) {
    SectionCard("Heart", HeartStart, onClick) {
        Text(heartLine(day.heart), color = TextPrimary, style = MaterialTheme.typography.bodyLarge)
        if (day.heart.spo2Dip) {
            AccentChip("SpO2 below 88%", HeartStart)
        }
    }
}

@Composable
private fun BodyCard(week: List<VitalsDay>, onClick: () -> Unit) {
    val day = week.last()
    SectionCard("Body", BodyStart, onClick) {
        Text(formatKg(day.body.weightKg), style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
        Text("${formatPercent(day.body.fatPercent)} fat · ${formatKg(day.body.muscleKg)} muscle", color = Muted)
        AreaChart(week.map { (it.body.weightKg ?: 0.0).toFloat() }, weekLabels(week), BodyStart, BodyEnd, valueText = { formatKg(it.toDouble()) })
    }
}

@Composable
private fun FoodCard(day: VitalsDay, week: List<VitalsDay>, onClick: () -> Unit) {
    SectionCard("Food", FoodStart, onClick) {
        if (!day.food.logged) {
            EmptyLine("No food logged on this day.")
        } else {
            Text(formatKcal(day.food.kcal), style = MaterialTheme.typography.headlineSmall, color = TextPrimary)
            Text("Protein ${formatGrams(day.food.proteinG)} · target 120–165 g", color = Muted)
            val protein = ((day.food.proteinG ?: 0.0) / PROTEIN_MAX_G).toFloat().coerceIn(0f, 1f)
            Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(8.dp)).background(SurfaceHigh)) {
                Box(Modifier.fillMaxWidth(protein).height(8.dp).background(Brush.horizontalGradient(listOf(FoodStart, FoodEnd))))
            }
            Text("${formatGrams(day.food.carbsG)} carbs · ${formatGrams(day.food.fatG)} fat", color = Muted, style = MaterialTheme.typography.bodySmall)
            day.food.meals.take(3).forEach { MealRow(it) }
        }
        GradientBars(week.map { (it.food.kcal ?: 0).toFloat() }, weekLabels(week), FoodStart, FoodEnd, valueText = { "${it.roundToInt()} kcal" })
    }
}

@Composable
private fun SectionCard(title: String, accent: Color, onClick: () -> Unit, content: @Composable () -> Unit) {
    AppCard(onClick = onClick, accent = accent, modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(8.dp).background(accent, CircleShape))
            Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
        }
        content()
    }
}

@Composable
private fun Stages(sleep: SleepView) {
    val parts = listOf(
        sleep.deepMin to Color(0xFF7C6CFF),
        sleep.lightMin to SleepEnd,
        sleep.remMin to BodyStart,
        sleep.awakeMin to FoodStart,
    )
    val total = parts.sumOf { it.first }.takeIf { it > 0.0 } ?: return
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.fillMaxWidth().height(12.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            parts.forEach { (minutes, color) ->
                if (minutes > 0) {
                    Box(Modifier.weight((minutes / total).toFloat()).height(12.dp).background(color, RoundedCornerShape(6.dp)))
                }
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("Deep" to Color(0xFF7C6CFF), "Light" to SleepEnd, "REM" to BodyStart, "Awake" to FoodStart).forEach { (name, color) ->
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

private fun weekLabels(days: List<VitalsDay>): List<String> {
    val names = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    return if (days.size > 10) days.map { if (it.date.day == 1 || it.date.dayOfWeek.isoDayNumber == 1) names[it.date.dayOfWeek.isoDayNumber - 1] else "" }
    else days.map { names[it.date.dayOfWeek.isoDayNumber - 1] }
}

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
