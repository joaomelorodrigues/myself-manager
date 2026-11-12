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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.myself.app.R
import com.myself.app.export.LisbonTime
import com.myself.app.ui.ptMonthTitle
import com.myself.app.ui.theme.AppCard
import com.myself.app.ui.theme.Blue
import com.myself.app.ui.theme.GlowButton
import com.myself.app.ui.theme.GradientBars
import com.myself.app.ui.theme.Muted
import com.myself.app.ui.theme.Primary
import com.myself.app.ui.theme.Violet
import java.time.LocalDate

@Composable
fun ProgressScreen(
    history: List<TreinoSession>,
    program: TrainingProgram,
    start: LocalDate,
    onStart: () -> Unit = {},
    tennis: Set<java.time.DayOfWeek> = emptySet(),
) {
    val finished = history.filter { it.finishedAt != null }
    val today = LisbonTime.today()
    if (finished.isEmpty()) {
        Column(
            Modifier.fillMaxSize().background(Color.Transparent).padding(horizontal = 16.dp, vertical = 8.dp),
        ) {
            Text("Progresso", style = MaterialTheme.typography.headlineMedium, color = MaterialTheme.colorScheme.onBackground)
            Box(Modifier.fillMaxWidth().weight(1f), contentAlignment = Alignment.Center) {
                EmptyProgress(onStart)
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
        run {
            val volume = weeklyVolume(finished.filter { it.planId == program.id })
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Metric("${finished.size}", "treinos", Modifier.weight(1f))
                Metric("${currentStreak(finished, today)}", "sequência", Modifier.weight(1f))
            }
            Text("Volume", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onBackground)
            VolumeChart(volume)
            MonthCard(planCalendar(program, start, today, finished, tennis), today)
            Spacer(Modifier.height(8.dp))
        }
    }
}

@Composable
private fun EmptyProgress(onStart: () -> Unit) {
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
                    painterResource(R.drawable.ic_fitness),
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
            "Quando terminares uma sessão, o volume e o calendário aparecem aqui.",
            style = MaterialTheme.typography.bodyLarge,
            color = Muted,
            textAlign = TextAlign.Center,
        )
        GlowButton(onClick = onStart, modifier = Modifier.fillMaxWidth().padding(top = 8.dp).height(56.dp)) {
            Icon(painterResource(R.drawable.ic_play), contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(8.dp))
            Text("Começar treino", style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun Metric(value: String, label: String, modifier: Modifier) {
    AppCard(modifier = modifier, accent = Primary) {
        Text(value, style = MaterialTheme.typography.headlineSmall, maxLines = 1, color = MaterialTheme.colorScheme.onBackground)
        Text(label, style = MaterialTheme.typography.bodySmall, color = Muted)
    }
}

@Composable
private fun VolumeChart(points: List<Pair<Int, Double>>) {
    AppCard(modifier = Modifier.fillMaxWidth(), accent = Primary) {
        GradientBars(
            values = points.map { it.second.toFloat() },
            labels = points.map { "${it.first}" },
            start = Primary,
            end = Violet,
            modifier = Modifier
                .fillMaxWidth()
                .semantics { contentDescription = "Gráfico de volume semanal" },
            valueText = { "${formatKg(it.toDouble())} kg" },
        )
    }
}

@Composable
private fun MonthCard(cells: List<CalendarCell>, today: LocalDate) {
    val marks = cells.associate { it.date to it.mark }
    val first = today.withDayOfMonth(1)
    val lead = first.dayOfWeek.value - 1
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
                                    DayMark.DONE -> Blue
                                    DayMark.TODAY -> MaterialTheme.colorScheme.secondary
                                    DayMark.MISSED -> MaterialTheme.colorScheme.errorContainer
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
                                        .size(32.dp)
                                        .background(color, CircleShape)
                                        .semantics { contentDescription = "$dayNum $label" },
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        "$dayNum",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (mark == null) Muted else Color.White,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
