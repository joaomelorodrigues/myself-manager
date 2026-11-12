package com.myself.app.treino

import androidx.compose.foundation.Canvas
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
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.myself.app.export.LisbonTime
import com.myself.app.platform.lengthOfMonth
import com.myself.app.platform.withDayOfMonth
import com.myself.app.resources.Res
import com.myself.app.resources.ic_fitness
import com.myself.app.resources.ic_layers
import com.myself.app.resources.ic_play
import com.myself.app.ui.ptMonthTitle
import com.myself.app.ui.theme.AppCard
import com.myself.app.ui.theme.Blue
import com.myself.app.ui.theme.GlowButton
import com.myself.app.ui.theme.GradientBars
import com.myself.app.ui.theme.Muted
import com.myself.app.ui.theme.Primary
import com.myself.app.ui.theme.Violet
import kotlinx.datetime.LocalDate
import kotlinx.datetime.isoDayNumber
import org.jetbrains.compose.resources.painterResource

/**
 * Workouts done, volume and the month. [program] is the active plan, null without one: then the
 * volume chart (it counts plan weeks) is left out and the month shows the days trained only.
 * [onStart] starts today's workout, or opens Treino to pick a plan when there is none.
 */
@Composable
fun ProgressScreen(
    history: List<TreinoSession>,
    program: TrainingProgram?,
    start: LocalDate,
    onStart: () -> Unit = {},
) {
    val finished = history.filter { it.finishedAt != null }
    val today = LisbonTime.today()
    if (finished.isEmpty()) {
        Column(
            Modifier.fillMaxSize().background(Color.Transparent).padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Text("Progresso", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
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
        Text("Progresso", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
        if (program == null) {
            // No plan: what was done, without plan weeks or days to miss.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Metric("${finished.size}", "treinos", Modifier.weight(1f), highlight = true)
                Metric("${currentStreak(finished, today)}", "sequência", Modifier.weight(1f))
            }
            BestLifts(finished)
            BestReps(finished)
            MonthCard(trainedCalendar(finished), today, planned = false)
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
                Metric("${finished.size}", "treinos", Modifier.weight(1f), highlight = true)
                Metric("${currentStreak(finished, today)}", "sequência", Modifier.weight(1f))
                if (home) {
                    Metric("${(volume.getOrNull(lastWeek)?.second ?: 0.0).toInt()}", "séries/semana", Modifier.weight(1f))
                } else {
                    Metric(formatKg(volume.getOrNull(lastWeek)?.second ?: 0.0), "kg na semana", Modifier.weight(1f))
                }
            }
            if (home) {
                VolumeChart(shown, title = "Séries por semana", description = "Gráfico de séries por semana", unit = { "${it.toInt()} séries" })
                BestReps(finished)
            } else {
                VolumeChart(shown)
            }
            BestLifts(finished)
            MonthCard(planCalendar(program, start, today, finished), today)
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
                    tint = Blue,
                    modifier = Modifier.size(40.dp),
                )
            }
        }
        Text(
            "Ainda sem treinos",
            style = MaterialTheme.typography.headlineSmall,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
        )
        Text(
            if (hasPlan) {
                "Quando terminares uma sessão, o volume e o calendário aparecem aqui."
            } else {
                "Cria ou escolhe um plano de treino. Quando terminares uma sessão, o volume e o calendário aparecem aqui."
            },
            style = MaterialTheme.typography.bodyLarge,
            color = Muted,
            textAlign = TextAlign.Center,
        )
        GlowButton(onClick = onStart, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(56.dp)) {
            Icon(painterResource(if (hasPlan) Res.drawable.ic_play else Res.drawable.ic_layers), contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(8.dp))
            Text(if (hasPlan) "Começar treino" else "Escolher um plano", style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun Metric(value: String, label: String, modifier: Modifier, highlight: Boolean = false) {
    if (highlight) {
        com.myself.app.ui.theme.AccentCard(color = Primary, modifier = modifier) {
            Text(value, style = MaterialTheme.typography.headlineSmall, maxLines = 1)
            Text(label, style = MaterialTheme.typography.bodySmall, maxLines = 1)
        }
    } else {
        AppCard(modifier = modifier, accent = Primary) {
            Text(value, style = MaterialTheme.typography.headlineSmall, maxLines = 1, color = MaterialTheme.colorScheme.onBackground)
            Text(label, style = MaterialTheme.typography.bodySmall, color = Muted, maxLines = 1)
        }
    }
}

/** Heaviest completed set per exercise, newest exercises first. */
internal fun bestLifts(history: List<TreinoSession>, limit: Int = 4): List<Pair<String, Double>> =
    history.sortedByDescending { it.date }
        .flatMap { session -> session.exercises }
        .groupBy { it.name }
        .mapNotNull { (name, logged) ->
            val best = logged.flatMap { it.sets }.filter { it.done }.mapNotNull { it.kg }.maxOrNull()
            best?.takeIf { it > 0.0 }?.let { name to it }
        }
        .take(limit)

@Composable
private fun BestLifts(history: List<TreinoSession>) {
    val lifts = bestLifts(history)
    if (lifts.isEmpty()) return
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Text("Melhores cargas", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
        val top = lifts.maxOf { it.second }
        lifts.forEach { (name, kg) ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth()) {
                    Text(name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f), maxLines = 1)
                    Text("${formatKg(kg)} kg", style = MaterialTheme.typography.labelLarge, color = Violet)
                }
                Box(Modifier.fillMaxWidth().height(6.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(3.dp))) {
                    Box(Modifier.fillMaxWidth((kg / top).toFloat()).height(6.dp).background(Violet, RoundedCornerShape(3.dp)))
                }
            }
        }
    }
}

@Composable
private fun VolumeChart(
    points: List<Pair<Int, Double>>,
    title: String = "Volume por semana",
    description: String = "Gráfico de volume semanal",
    unit: (Float) -> String = { "${formatKg(it.toDouble())} kg" },
) {
    AppCard(modifier = Modifier.fillMaxWidth(), accent = Primary) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
        GradientBars(
            values = points.map { it.second.toFloat() },
            labels = points.map { "S${it.first}" },
            start = Primary,
            end = Violet,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = description },
            valueText = unit,
        )
    }
}

/** At home: the most reps in one set, per exercise. */
@Composable
private fun BestReps(history: List<TreinoSession>) {
    val best = bestReps(history)
    if (best.isEmpty()) return
    AppCard(modifier = Modifier.fillMaxWidth()) {
        Text("Mais repetições numa série", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
        val top = best.maxOf { it.second }
        best.forEach { (name, reps) ->
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(Modifier.fillMaxWidth()) {
                    Text(name, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onBackground, modifier = Modifier.weight(1f), maxLines = 1)
                    Text("$reps reps", style = MaterialTheme.typography.labelLarge, color = Violet)
                }
                Box(Modifier.fillMaxWidth().height(6.dp).background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(3.dp))) {
                    Box(Modifier.fillMaxWidth(reps.toFloat() / top).height(6.dp).background(Violet, RoundedCornerShape(3.dp)))
                }
            }
        }
    }
}

/** The month; [planned] false (no plan) leaves "em falta" and "planeado" out of the legend. */
@Composable
private fun MonthCard(cells: List<CalendarCell>, today: LocalDate, planned: Boolean = true) {
    val marks = cells.associate { it.date to it.mark }
    val first = today.withDayOfMonth(1)
    val lead = first.dayOfWeek.isoDayNumber - 1
    val length = today.lengthOfMonth()
    val headers = listOf("S", "T", "Q", "Q", "S", "S", "D")
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(ptMonthTitle(first), style = MaterialTheme.typography.titleMedium)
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
                                val date = first.withDayOfMonth(dayNum)
                                val mark = marks[date]
                                val color = when (mark) {
                                    DayMark.DONE -> Primary
                                    DayMark.TODAY -> Violet
                                    DayMark.MISSED -> MissedDay
                                    DayMark.AHEAD -> MaterialTheme.colorScheme.surfaceContainerHigh
                                    null -> Color.Transparent
                                }
                                val label = when (mark) {
                                    DayMark.DONE -> "feito"
                                    DayMark.MISSED -> "em falta"
                                    DayMark.TODAY -> "hoje"
                                    DayMark.AHEAD -> "planeado"
                                    null -> "sem treino"
                                }
                                Box(
                                    Modifier
                                        .size(34.dp)
                                        .background(color, CircleShape)
                                        .semantics { contentDescription = "$dayNum $label" },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        "$dayNum",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = when (mark) {
                                            null -> Muted
                                            DayMark.DONE, DayMark.TODAY -> com.myself.app.ui.theme.Ink
                                            else -> Color.White
                                        },
                                    )
                                }
                            }
                        }
                    }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), modifier = Modifier.padding(top = 4.dp)) {
                listOfNotNull(
                    Primary to "feito",
                    if (planned) Violet to "hoje" else null,
                    if (planned) MissedDay to "em falta" else null,
                    if (planned) MaterialTheme.colorScheme.surfaceContainerHigh to "planeado" else null,
                ).forEach { (color, label) ->
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(Modifier.size(10.dp).background(color, CircleShape))
                        Text(label, style = MaterialTheme.typography.labelMedium, color = Muted)
                    }
                }
            }
        }
    }
}

/** Missed sessions: a soft coral, visible on the dark card without shouting. */
private val MissedDay = com.myself.app.ui.theme.HeartStart.copy(alpha = 0.38f)
