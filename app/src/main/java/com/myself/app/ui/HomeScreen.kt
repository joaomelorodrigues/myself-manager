package com.myself.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.myself.app.R
import com.myself.app.treino.TrainingProgram
import com.myself.app.treino.WeekDot
import com.myself.app.ui.theme.AppCard
import com.myself.app.ui.theme.GlowButton
import com.myself.app.ui.theme.Muted
import com.myself.app.ui.theme.Navy
import com.myself.app.ui.theme.Primary
import com.myself.app.ui.theme.TextPrimary

@Composable
fun HomeScreen(
    plan: TrainingProgram,
    sessionTitle: String,
    heroGif: String?,
    exerciseCount: Int,
    week: List<WeekDot>,
    nextWhen: String,
    nextDetail: String,
    greeting: String,
    dateLabel: String,
    hoje: HojeSaude = HojeSaude("—", "—", "—"),
    onPlans: () -> Unit,
    onStart: () -> Unit,
    onSettings: () -> Unit,
    onHealth: () -> Unit = {},
    proxima: ProximaRefeicao? = null,
    onMeal: () -> Unit = {},
    menteNote: String = "Sessão do dia",
    onMente: () -> Unit = {},
    dia: List<DiaLinha> = emptyList(),
    resume: Boolean = false,
    onResume: () -> Unit = {},
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(greeting, style = MaterialTheme.typography.labelLarge, color = Muted)
                Text("Myself", style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
            }
            Surface(
                onClick = onSettings,
                shape = CircleShape,
                color = Primary,
                modifier = Modifier.size(48.dp).semantics { contentDescription = "Definições" },
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("J", color = com.myself.app.ui.theme.Ink, style = MaterialTheme.typography.titleLarge)
                }
            }
        }
        Box(
            Modifier
                .fillMaxWidth()
                .height(232.dp)
                .clip(RoundedCornerShape(28.dp))
                .background(Navy),
        ) {
            if (heroGif != null) {
                com.myself.app.treino.HeroGif(heroGif, sessionTitle, Modifier.fillMaxSize(), darken = false)
            }
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(
                        0f to Color.Transparent,
                        0.55f to Color.Transparent,
                        1f to Color(0xE60F1724),
                    ),
                ),
            )
            Column(Modifier.align(Alignment.BottomStart).padding(20.dp)) {
                Text(
                    plan.name,
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(nextWhen, style = MaterialTheme.typography.titleMedium, color = Color(0xFFE7F79A), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        WeekMarks(week)
        if (resume) {
            Surface(
                onClick = onResume,
                shape = RoundedCornerShape(28.dp),
                color = Primary,
                modifier = Modifier.fillMaxWidth().height(56.dp).semantics { contentDescription = "Retomar treino" },
            ) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("Retomar treino", color = com.myself.app.ui.theme.Ink, style = MaterialTheme.typography.titleMedium)
                }
            }
        } else {
            GlowButton(
                onClick = onStart,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .semantics { contentDescription = "Começar treino" },
            ) {
                Icon(painterResource(R.drawable.ic_play), contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Começar", style = MaterialTheme.typography.titleMedium)
            }
        }
        OTeuDia(dia)
        proxima?.let { meal ->
            AppCard(onClick = onMeal, modifier = Modifier.fillMaxWidth()) {
                Text(meal.title, color = TextPrimary, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(meal.meta, color = Muted, style = MaterialTheme.typography.bodySmall, maxLines = 1)
            }
        }
        AppCard(onClick = onMente, modifier = Modifier.fillMaxWidth()) {
            Text("Mente", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
            Text(menteNote, color = Muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun OTeuDia(items: List<DiaLinha>) {
    var open by rememberSaveable { mutableStateOf(false) }
    val done = items.count { it.done }
    val pct = if (items.isEmpty()) null else done * 100 / items.size
    AppCard(onClick = { open = !open }, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(
                Modifier.size(48.dp).clip(CircleShape).background(Primary),
                contentAlignment = Alignment.Center,
            ) {
                Text(if (pct == null) "—" else "$pct%", color = com.myself.app.ui.theme.Ink, style = MaterialTheme.typography.labelLarge)
            }
            Column(Modifier.weight(1f)) {
                Text("O teu dia", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                Text(
                    if (items.isEmpty()) "Nada planeado" else "$done de ${items.size}",
                    color = Muted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        if (open) {
            items.forEach { item ->
                Text(
                    if (item.done) "Feito · ${item.label}" else item.label,
                    color = if (item.done) Primary else TextPrimary,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

private fun minuteRange(plan: TrainingProgram): String = "${plan.sessionMinutes}–${plan.sessionMinutes + 5}"

data class HojeSaude(val sleep: String, val steps: String, val protein: String)

data class DiaLinha(val label: String, val done: Boolean)

data class ProximaRefeicao(val title: String, val meta: String, val image: String?, val fasting: String? = null)
