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
import androidx.compose.foundation.layout.heightIn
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import org.jetbrains.compose.resources.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.myself.app.resources.Res
import com.myself.app.rede.sinceLabel
import com.myself.app.rede.FollowUp
import com.myself.app.ui.theme.Violet
import com.myself.app.resources.ic_rede
import com.myself.app.resources.ic_check
import com.myself.app.resources.ic_health
import com.myself.app.resources.ic_mente
import com.myself.app.resources.ic_nutri
import com.myself.app.resources.ic_play
import com.myself.app.resources.ic_settings
import com.myself.app.treino.NoPlanCard
import com.myself.app.treino.TrainingProgram
import com.myself.app.treino.WeekDot
import com.myself.app.ui.theme.AppCard
import com.myself.app.ui.theme.AccentCard
import com.myself.app.ui.theme.IconPill
import com.myself.app.ui.theme.Ink
import com.myself.app.ui.theme.Lilac
import com.myself.app.ui.theme.Lime
import androidx.compose.foundation.clickable
import com.myself.app.ui.theme.GlowButton
import com.myself.app.ui.theme.Muted
import com.myself.app.ui.theme.Navy
import com.myself.app.ui.theme.Primary
import com.myself.app.ui.theme.TextPrimary

/** The workout card on Hoje: today's (or the next) session of the active plan. */
data class HojeTreino(
    val plan: TrainingProgram,
    val sessionTitle: String,
    val heroGif: String?,
    val exerciseCount: Int,
    /** Estimated length of the shown session, e.g. "≈ 36 min". */
    val sessionDuration: String? = null,
    /** "Hoje · Treino A" or "Quarta · Treino B": the part before " · " is shown. */
    val nextWhen: String,
)

/**
 * Hoje. [treino] is the workout card, null without a plan: the card then suggests making one
 * ([onCreatePlan], the editor) or picking a ready one ([onPlans], the library). [week] is left
 * out when empty.
 */
@Composable
fun HomeScreen(
    treino: HojeTreino?,
    week: List<WeekDot>,
    greeting: String,
    dateLabel: String,
    hoje: HojeSaude = HojeSaude("—", "—", "—"),
    onPlans: () -> Unit,
    onStart: () -> Unit,
    onSettings: () -> Unit,
    onCreatePlan: () -> Unit = {},
    onHealth: () -> Unit = {},
    proxima: ProximaRefeicao? = null,
    onMeal: () -> Unit = {},
    menteNote: String = "Sessão do dia",
    onMente: () -> Unit = {},
    dia: List<DiaLinha> = emptyList(),
    resume: Boolean = false,
    onResume: () -> Unit = {},
    nasAlert: String? = null,
    rede: RedeHoje? = null,
    onRede: () -> Unit = {},
    onPerson: (String) -> Unit = {},
    onContacted: (String) -> Unit = {},
) {
    Column(
        Modifier
            .fillMaxSize()
            .background(Color.Transparent)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(greeting, style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                Text(dateLabel, style = MaterialTheme.typography.labelLarge, color = Muted)
            }
            androidx.compose.material3.IconButton(
                onClick = onSettings,
                modifier = Modifier.size(48.dp).clip(CircleShape).background(com.myself.app.ui.theme.Surface),
            ) {
                Icon(painterResource(Res.drawable.ic_settings), contentDescription = "Definições", tint = TextPrimary)
            }
        }
        nasAlert?.let { NasAlertPill(it, onSettings) }
        if (treino == null) {
            NoPlanCard(onCreate = onCreatePlan, onLibrary = onPlans)
        } else {
            WorkoutCard(treino, resume, onStart, onResume, onPlans)
        }
        if (week.isNotEmpty()) WeekMarks(week)
        OTeuDia(dia)
        proxima?.let { meal ->
            AppCard(onClick = onMeal, modifier = Modifier.fillMaxWidth()) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (meal.image.isNullOrBlank()) {
                        IconPill(Res.drawable.ic_nutri, com.myself.app.ui.theme.FoodStart)
                    } else {
                        com.myself.app.nutri.RecipePhoto(
                            meal.image,
                            meal.title,
                            Modifier
                                .size(64.dp)
                                .clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                                .testTag("home-meal-photo"),
                        )
                    }
                    Column(Modifier.weight(1f)) {
                        Text("Próxima refeição", color = Muted, style = MaterialTheme.typography.labelMedium)
                        Text(meal.title, color = TextPrimary, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(meal.meta, color = Muted, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                    }
                    meal.fasting?.let { com.myself.app.ui.theme.AccentChip(it.substringBefore(" · "), Lilac) }
                }
            }
        }
        rede?.let { RedeCard(it, onRede, onPerson, onContacted) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            AccentCard(color = Lilac, modifier = Modifier.weight(1f).height(132.dp), onClick = onMente) {
                Icon(painterResource(Res.drawable.ic_mente), contentDescription = null, tint = Ink, modifier = Modifier.size(24.dp))
                Spacer(Modifier.weight(1f))
                Text("Mente", color = Ink, style = MaterialTheme.typography.titleMedium)
                Text(menteNote, color = Ink.copy(alpha = 0.75f), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            AppCard(modifier = Modifier.weight(1f).height(132.dp), onClick = onHealth) {
                Icon(painterResource(Res.drawable.ic_health), contentDescription = null, tint = com.myself.app.ui.theme.HeartStart, modifier = Modifier.size(24.dp))
                Spacer(Modifier.weight(1f))
                Text("Saúde", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                Text(
                    if (hoje.sleep == "—" && hoje.steps == "—") "Sem dados de hoje" else "Sono ${hoje.sleep} · ${hoje.steps} passos",
                    color = Muted,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

/** Today's (or the next) session, "Começar" (or "Retomar treino") and the plan's name with "Planos ›". */
@Composable
private fun WorkoutCard(treino: HojeTreino, resume: Boolean, onStart: () -> Unit, onResume: () -> Unit, onPlans: () -> Unit) {
    AccentCard(color = Lime, modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(treino.nextWhen.substringBefore(" · "), style = MaterialTheme.typography.labelLarge, color = Ink.copy(alpha = 0.72f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(treino.sessionTitle, style = MaterialTheme.typography.headlineSmall, color = Ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text(
                    "${treino.exerciseCount} exercícios · ${treino.sessionDuration ?: "${minuteRange(treino.plan)} min"}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = Ink.copy(alpha = 0.72f),
                )
            }
            treino.heroGif?.let { heroGif ->
                Box(
                    Modifier.size(104.dp).clip(RoundedCornerShape(22.dp)).background(Color.White),
                ) {
                    com.myself.app.treino.HeroGif(heroGif, treino.sessionTitle, Modifier.fillMaxSize(), darken = false)
                }
            }
        }
        Surface(
            onClick = if (resume) onResume else onStart,
            shape = RoundedCornerShape(28.dp),
            color = Ink,
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .semantics { contentDescription = if (resume) "Retomar treino" else "Começar treino" },
        ) {
            Row(horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(Res.drawable.ic_play), contentDescription = null, tint = Lime, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(if (resume) "Retomar treino" else "Começar", color = Lime, style = MaterialTheme.typography.titleMedium)
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(24.dp))
                .clickable(onClickLabel = "Ver planos", role = androidx.compose.ui.semantics.Role.Button, onClick = onPlans),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                treino.plan.name,
                style = MaterialTheme.typography.labelMedium,
                color = Ink.copy(alpha = 0.72f),
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text("Planos ›", style = MaterialTheme.typography.labelLarge, color = Ink)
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
            Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
                val progress = if (items.isEmpty()) 0f else done.toFloat() / items.size
                androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                    val stroke = androidx.compose.ui.graphics.drawscope.Stroke(5.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                    drawArc(Color.White.copy(alpha = 0.08f), 0f, 360f, false, style = stroke)
                    drawArc(Lime, -90f, 360f * progress, false, style = stroke)
                }
                Text(if (pct == null) "—" else "$pct%", color = TextPrimary, style = MaterialTheme.typography.labelMedium)
            }
            Column(Modifier.weight(1f)) {
                Text("O teu dia", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                Text(
                    if (items.isEmpty()) "Nada planeado" else "$done de ${items.size} feitos · toca para ver",
                    color = Muted,
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        }
        if (open) {
            items.forEach { item ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(
                        Modifier.size(22.dp).clip(CircleShape).background(if (item.done) Lime else Color.White.copy(alpha = 0.08f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        if (item.done) Icon(painterResource(Res.drawable.ic_check), contentDescription = "Feito", tint = Ink, modifier = Modifier.size(14.dp))
                    }
                    Text(item.label, color = if (item.done) Muted else TextPrimary, style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
    }
}

/** One line when the NAS needs the person; the tap opens Definições where it can be fixed. */
@Composable
private fun NasAlertPill(message: String, onOpen: () -> Unit) {
    Surface(
        onClick = onOpen,
        shape = RoundedCornerShape(24.dp),
        color = Color(0xFF3A2420),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .semantics { contentDescription = "O NAS precisa de ti. $message Abrir Definições" },
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(com.myself.app.ui.theme.HeartStart))
            Column(Modifier.weight(1f)) {
                Text("O NAS precisa de ti", color = Color(0xFFFFD2C8), style = MaterialTheme.typography.titleSmall)
                Text(message, color = Color(0xFFFFD2C8).copy(alpha = 0.8f), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Text("›", color = Color(0xFFFFD2C8), style = MaterialTheme.typography.titleLarge)
        }
    }
}

private fun minuteRange(plan: TrainingProgram): String = "${plan.sessionMinutes}–${plan.sessionMinutes + 5}"

data class HojeSaude(val sleep: String, val steps: String, val protein: String)

data class DiaLinha(val label: String, val done: Boolean)

/** Rede on the home screen: who to talk to again. Null hides the card (nobody in Rede yet). */
data class RedeHoje(val due: List<FollowUp>)

@Composable
private fun RedeCard(rede: RedeHoje, onRede: () -> Unit, onPerson: (String) -> Unit, onContacted: (String) -> Unit) {
    AppCard(onClick = onRede, accent = Violet, modifier = Modifier.fillMaxWidth().testTag("home-rede")) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            IconPill(Res.drawable.ic_rede, Violet)
            Column(Modifier.weight(1f)) {
                Text("Rede", color = Muted, style = MaterialTheme.typography.labelMedium)
                Text(
                    when (rede.due.size) {
                        0 -> "Em dia com toda a gente"
                        1 -> "1 pessoa para voltar a falar"
                        else -> "${rede.due.size} pessoas para voltar a falar"
                    },
                    color = TextPrimary,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        rede.due.take(3).forEach { person ->
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(androidx.compose.foundation.shape.RoundedCornerShape(16.dp))
                    .clickable(onClickLabel = "Abrir ${person.name}") { onPerson(person.personId) }
                    .padding(start = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(person.name, color = TextPrimary, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("Último contacto ${sinceLabel(person.daysSince)}", color = Muted, style = MaterialTheme.typography.bodySmall)
                }
                androidx.compose.material3.TextButton(onClick = { onContacted(person.personId) }) {
                    Icon(painterResource(Res.drawable.ic_check), contentDescription = null, tint = Violet, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Falei hoje", color = Violet, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

data class ProximaRefeicao(val title: String, val meta: String, val image: String?, val fasting: String? = null)
