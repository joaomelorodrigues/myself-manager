package com.myselfmanager.app.workout

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.myselfmanager.app.export.LisbonTime
import com.myselfmanager.app.platform.lengthOfMonth
import com.myselfmanager.app.platform.withDayOfMonth
import com.myselfmanager.app.resources.Res
import com.myselfmanager.app.resources.ic_fitness
import com.myselfmanager.app.resources.ic_layers
import com.myselfmanager.app.resources.ic_play
import com.myselfmanager.app.ui.monthTitle
import com.myselfmanager.app.ui.theme.AppCard
import com.myselfmanager.app.ui.theme.Accent
import com.myselfmanager.app.ui.theme.GlowButton
import com.myselfmanager.app.ui.theme.GradientBars
import com.myselfmanager.app.ui.theme.Ink
import com.myselfmanager.app.ui.theme.Muted
import com.myselfmanager.app.ui.theme.AccentSoft
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import org.jetbrains.compose.resources.painterResource

@Composable
private fun ProgressTitle(onClose: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text("Progress", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f))
        if (onClose != null) com.myselfmanager.app.ui.theme.CloseButton(onClick = onClose)
    }
}

/**
 * Workouts done, volume and the month. [program] is the active plan, null without one: then the
 * volume chart (it counts plan weeks) is left out and the month shows the days trained only.
 * [onStart] starts today's workout, or opens Workout to pick a plan when there is none.
 */
@Composable
fun ProgressScreen(
    history: List<WorkoutSession>,
    program: TrainingProgram?,
    start: LocalDate,
    onStart: () -> Unit = {},
    /** Back to Workout (the X beside the title); none when null. */
    onClose: (() -> Unit)? = null,
) {
    val finished = history.filter { it.finishedAt != null }
    val today = LisbonTime.today()
    if (finished.isEmpty()) {
        Column(
            Modifier.fillMaxSize().background(Color.Transparent).padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            ProgressTitle(onClose)
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                EmptyProgress(hasPlan = program != null, onStart = onStart)
            }
        }
        return
    }
    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        ProgressTitle(onClose)
        val streak = currentStreak(finished, today)
        if (program == null) {
            // No plan: what was done, without plan weeks or days to miss.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Metric("${finished.size}", if (finished.size == 1) "workout" else "workouts", Modifier.weight(1f), highlight = true)
                if (streak > 0) Metric("$streak", "streak", Modifier.weight(1f))
            }
            BestLifts(finished)
            BestReps(finished)
            MonthCard(trainedCalendar(finished).toSet(), today)
            Spacer(Modifier.height(8.dp))
            return@Column
        }
        run {
            // At home there is no load: the week is counted in sets done, and the best set in reps.
            val home = program.home
            val planSessions = sessionsOfPlan(finished, program, start)
            val volume = if (home) weeklySets(planSessions) else weeklyVolume(planSessions)
            val lastWeek = volume.indexOfLast { it.second > 0.0 }
            val cap = if (home) minOf(volume.size, maxOf(4, program.weeks)) else volume.size
            // At most twelve bars: a plan of yours past week 12 shows its latest weeks.
            val shown = volume.take((lastWeek + 2).coerceIn(4, cap)).takeLast(PLAN_WEEKS)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Metric("${finished.size}", if (finished.size == 1) "workout" else "workouts", Modifier.weight(1f), highlight = true)
                if (streak > 0) Metric("$streak", "streak", Modifier.weight(1f))
                volume.getOrNull(lastWeek)?.let { (_, amount) ->
                    if (home) {
                        Metric("${amount.toInt()}", "sets/week", Modifier.weight(1f))
                    } else {
                        Metric(formatKg(amount), "kg this week", Modifier.weight(1f))
                    }
                }
            }
            if (lastWeek >= 0) {
                if (home) {
                    VolumeChart(shown, title = "Sets per week", description = "Chart of sets per week", unit = { if (it.toInt() == 1) "1 set" else "${it.toInt()} sets" })
                } else {
                    VolumeChart(shown)
                }
            }
            if (home) BestReps(finished)
            BestLifts(finished)
            MonthCard(trainedCalendar(finished).toSet(), today)
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun EmptyProgress(hasPlan: Boolean, onStart: () -> Unit) {
    Column(
        Modifier.fillMaxWidth().padding(bottom = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            modifier = Modifier.size(88.dp),
        ) {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Icon(
                    painterResource(Res.drawable.ic_fitness),
                    contentDescription = null,
                    tint = Accent,
                    modifier = Modifier.size(40.dp),
                )
            }
        }
        Text(
            "No workouts yet",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Text(
            if (hasPlan) {
                "Once you finish a session, your volume and calendar show up here."
            } else {
                "Create your workout plan. Once you finish a session, your volume and calendar show up here."
            },
            style = MaterialTheme.typography.bodyLarge,
            color = Muted,
            textAlign = TextAlign.Center,
        )
        GlowButton(onClick = onStart, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(56.dp)) {
            Icon(painterResource(if (hasPlan) Res.drawable.ic_play else Res.drawable.ic_layers), contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(8.dp))
            Text(if (hasPlan) "Start workout" else "Create plan", style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun Metric(value: String, label: String, modifier: Modifier, highlight: Boolean = false) {
    if (highlight) {
        com.myselfmanager.app.ui.theme.AccentCard(color = Accent, modifier = modifier) {
            Text(value, style = MaterialTheme.typography.headlineSmall, maxLines = 1)
            Text(label, style = MaterialTheme.typography.bodySmall, maxLines = 1)
        }
    } else {
        AppCard(modifier = modifier, accent = Accent) {
            Text(value, style = MaterialTheme.typography.headlineSmall, maxLines = 1, color = MaterialTheme.colorScheme.onBackground)
            Text(label, style = MaterialTheme.typography.bodySmall, color = Muted, maxLines = 1)
        }
    }
}

/** Heaviest completed set per exercise, newest exercises first. */
internal fun bestLifts(history: List<WorkoutSession>, limit: Int = 4): List<Pair<String, Double>> =
    history.sortedByDescending { it.date }
        .flatMap { session -> session.exercises }
        .groupBy { it.name }
        .mapNotNull { (name, logged) ->
            val best = logged.flatMap { it.sets }.filter { it.done }.mapNotNull { it.kg }.maxOrNull()
            best?.takeIf { it > 0.0 }?.let { name to it }
        }
        .take(limit)

@Composable
private fun BestLifts(history: List<WorkoutSession>) {
    val lifts = bestLifts(history)
    if (lifts.isEmpty()) return
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Text("Best loads", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
        val top = lifts.maxOf { it.second }
        lifts.forEach { (name, kg) ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth()) {
                    Text(name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f), maxLines = 1)
                    Text("${formatKg(kg)} kg", style = MaterialTheme.typography.labelLarge, color = AccentSoft)
                }
                Box(Modifier.fillMaxWidth().height(6.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(3.dp))) {
                    Box(Modifier.fillMaxWidth((kg / top).toFloat()).height(6.dp).background(AccentSoft, RoundedCornerShape(3.dp)))
                }
            }
        }
    }
}

@Composable
private fun VolumeChart(
    points: List<Pair<Int, Double>>,
    title: String = "Volume per week",
    description: String = "Chart of weekly volume",
    unit: (Float) -> String = { "${formatKg(it.toDouble())} kg" },
) {
    AppCard(modifier = Modifier.fillMaxWidth(), accent = Accent) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
        GradientBars(
            values = points.map { it.second.toFloat() },
            labels = points.map { "W${it.first}" },
            start = Accent,
            end = AccentSoft,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = description },
            valueText = unit,
        )
    }
}

/** At home: the most reps in one set, per exercise. */
@Composable
private fun BestReps(history: List<WorkoutSession>) {
    val best = bestReps(history)
    if (best.isEmpty()) return
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Text("Most reps in one set", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
        val top = best.maxOf { it.second }
        best.forEach { (name, reps) ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth()) {
                    Text(name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f), maxLines = 1)
                    Text(if (reps == 1) "1 rep" else "$reps reps", style = MaterialTheme.typography.labelLarge, color = AccentSoft)
                }
                Box(Modifier.fillMaxWidth().height(6.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(3.dp))) {
                    Box(Modifier.fillMaxWidth(reps.toFloat() / top).height(6.dp).background(AccentSoft, RoundedCornerShape(3.dp)))
                }
            }
        }
    }
}

/** The month, with the days [trained] marked; nothing when none of them is in it. */
@Composable
private fun MonthCard(trained: Set<LocalDate>, today: LocalDate) {
    val first = today.withDayOfMonth(1)
    if (trained.none { it.withDayOfMonth(1) == first }) return
    val lead = first.dayOfWeek.isoDayNumber - 1
    val length = today.lengthOfMonth()
    val headers = listOf("M", "T", "W", "T", "F", "S", "S")
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(monthTitle(first), style = MaterialTheme.typography.titleMedium)
            Row(Modifier.fillMaxWidth()) {
                headers.forEach { label ->
                    Text(
                        label,
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.labelMedium,
                        color = Muted,
                        textAlign = TextAlign.Center,
                    )
                }
            }
            val rows = (lead + length + 6) / 7
            repeat(rows) { row ->
                Row(Modifier.fillMaxWidth()) {
                    repeat(7) { column ->
                        val dayNum = row * 7 + column - lead + 1
                        Box(Modifier.weight(1f).aspectRatio(1f), contentAlignment = Alignment.Center) {
                            if (dayNum in 1..length) {
                                val done = first.withDayOfMonth(dayNum) in trained
                                Box(
                                    Modifier
                                        .size(34.dp)
                                        .background(if (done) Accent else Color.Transparent, CircleShape)
                                        .semantics { contentDescription = "$dayNum ${if (done) "done" else "no workout"}" },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        "$dayNum",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (done) Ink else Muted,
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Row(Modifier.padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(Modifier.size(10.dp).background(Accent, CircleShape))
                Text("done", style = MaterialTheme.typography.labelMedium, color = Muted)
            }
        }
    }
}
