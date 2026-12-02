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
import androidx.compose.ui.graphics.graphicsLayer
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
import com.myself.app.network.sinceLabel
import com.myself.app.network.FollowUp
import com.myself.app.ui.theme.Violet
import com.myself.app.resources.ic_network
import com.myself.app.resources.ic_check
import com.myself.app.resources.ic_health
import com.myself.app.resources.ic_mind
import com.myself.app.resources.ic_nutri
import com.myself.app.resources.ic_settings
import com.myself.app.resources.ic_tasks
import com.myself.app.tasks.TodayTask
import com.myself.app.ui.theme.TaskStart
import com.myself.app.workout.WeekDot
import com.myself.app.ui.theme.AppCard
import com.myself.app.ui.theme.IconPill
import com.myself.app.ui.theme.Ink
import com.myself.app.ui.theme.Lilac
import com.myself.app.ui.theme.Lime
import com.myself.app.ui.theme.GlowButton
import com.myself.app.ui.theme.Muted
import com.myself.app.ui.theme.Navy
import com.myself.app.ui.theme.Primary
import com.myself.app.ui.theme.TextPrimary

/**
 * Today. The workout lives in Workout; here only the week's trained days show ([week], left out
 * when empty) and the workout joins "O teu dia" once started.
 */
@Composable
fun HomeScreen(
    week: List<WeekDot>,
    greeting: String,
    dateLabel: String,
    todayVitals: TodayVitals = TodayVitals("—", "—", "—"),
    onSettings: () -> Unit,
    onHealth: () -> Unit = {},
    next: NextMeal? = null,
    onMeal: () -> Unit = {},
    mindNote: String = "Sessão do dia",
    onMind: () -> Unit = {},
    dayRows: List<DayRow> = emptyList(),
    nasAlert: String? = null,
    network: NetworkToday? = null,
    onNetwork: () -> Unit = {},
    onPerson: (String) -> Unit = {},
    onContacted: (String) -> Unit = {},
    tasks: TasksCard? = null,
    onTasks: () -> Unit = {},
    onTask: (String) -> Unit = {},
    onTaskDone: (String) -> Unit = {},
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
        if (week.isNotEmpty()) WeekMarks(week)
        YourDay(dayRows)
        next?.let { meal ->
            HomeItem(
                label = "Próxima refeição",
                title = meal.title,
                detail = meal.meta,
                onClick = onMeal,
                leading = {
                    if (meal.image.isNullOrBlank()) {
                        HomeIcon(Res.drawable.ic_nutri, com.myself.app.ui.theme.FoodStart)
                    } else {
                        com.myself.app.nutri.RecipePhoto(
                            meal.image,
                            meal.title,
                            Modifier.fillMaxSize().testTag("home-meal-photo"),
                        )
                    }
                },
                trailing = meal.fasting?.let { fasting -> { com.myself.app.ui.theme.AccentChip(fasting.substringBefore(" · "), Lilac) } },
            )
        }
        tasks?.let { TasksItem(it, onTasks, onTask, onTaskDone) }
        network?.let { NetworkItem(it, onNetwork, onPerson, onContacted) }
        HomeItem(
            label = "Mente",
            title = mindNote.substringBefore(" · "),
            detail = mindNote.substringAfter(" · ", "").ifBlank { null },
            onClick = onMind,
            leading = { HomeIcon(Res.drawable.ic_mind, Lilac) },
        )
        HomeItem(
            label = "Saúde",
            title = if (todayVitals.sleep == "—" && todayVitals.steps == "—") "Sem dados de hoje" else "Sono ${todayVitals.sleep} · ${todayVitals.steps} passos",
            detail = if (todayVitals.protein == "—") "Sono, passos, coração e corpo" else "Proteína ${todayVitals.protein}",
            onClick = onHealth,
            leading = { HomeIcon(Res.drawable.ic_health, com.myself.app.ui.theme.HeartStart) },
        )
        Spacer(Modifier.height(8.dp))
    }
}

private val HOME_ITEM_LEADING = 56.dp

/** Icon on a tinted rounded square, the same size and shape as a photo. */
@Composable
private fun HomeIcon(icon: org.jetbrains.compose.resources.DrawableResource, tint: Color) {
    Box(Modifier.fillMaxSize().background(tint.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
        Icon(painterResource(icon), contentDescription = null, tint = tint, modifier = Modifier.size(26.dp))
    }
}

/**
 * The one kind of row the home list uses: a picture or icon on the left, a small label,
 * a title and one line of detail, and a chip, button or chevron on the right.
 */
@Composable
private fun HomeItem(
    label: String,
    title: String,
    detail: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leading: @Composable () -> Unit,
    trailing: (@Composable () -> Unit)? = null,
    below: (@Composable () -> Unit)? = null,
) {
    AppCard(onClick = onClick, modifier = modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = HOME_ITEM_LEADING),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                Modifier.size(HOME_ITEM_LEADING).clip(RoundedCornerShape(16.dp)),
                contentAlignment = Alignment.Center,
            ) { leading() }
            Column(Modifier.weight(1f)) {
                Text(label, color = Muted, style = MaterialTheme.typography.labelMedium, maxLines = 1)
                Text(title, color = TextPrimary, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (detail != null) {
                    Text(detail, color = Muted, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            if (trailing != null) {
                trailing()
            } else {
                Text("›", color = com.myself.app.ui.theme.TextTertiary, style = MaterialTheme.typography.titleLarge)
            }
        }
        below?.invoke()
    }
}

@Composable
private fun YourDay(items: List<DayRow>) {
    var open by rememberSaveable { mutableStateOf(false) }
    val done = items.count { it.done }
    val pct = if (items.isEmpty()) null else done * 100 / items.size
    HomeItem(
        label = "O teu dia",
        title = if (items.isEmpty()) "Nada planeado" else "$done de ${items.size} feitos",
        detail = if (items.isEmpty()) null else if (open) "toca para fechar" else "toca para ver",
        onClick = { open = !open },
        leading = {
            val progress = if (items.isEmpty()) 0f else done.toFloat() / items.size
            Box(Modifier.fillMaxSize().background(Lime.copy(alpha = 0.10f)))
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize().padding(7.dp)) {
                val stroke = androidx.compose.ui.graphics.drawscope.Stroke(4.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawArc(Color.White.copy(alpha = 0.08f), 0f, 360f, false, style = stroke)
                drawArc(Lime, -90f, 360f * progress, false, style = stroke)
            }
            Text(if (pct == null) "—" else "$pct%", color = TextPrimary, style = MaterialTheme.typography.labelSmall)
        },
        trailing = {
            Text(
                "›",
                color = com.myself.app.ui.theme.TextTertiary,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.graphicsLayer { rotationZ = if (open) -90f else 90f },
            )
        },
        below = if (open) {
            {
                Column(Modifier.padding(start = 4.dp, top = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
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
        } else {
            null
        },
    )
}

/** One line when the NAS needs the person; the tap opens Settings where it can be fixed. */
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


data class TodayVitals(val sleep: String, val steps: String, val protein: String)

data class DayRow(val label: String, val done: Boolean)

/** Network on the home screen: who to talk to again. Null hides the card (nobody in Network yet). */
data class NetworkToday(val due: List<FollowUp>)

@Composable
private fun NetworkItem(network: NetworkToday, onNetwork: () -> Unit, onPerson: (String) -> Unit, onContacted: (String) -> Unit) {
    val first = network.due.firstOrNull()
    val others = network.due.size - 1
    HomeItem(
        label = if (first != null) "Rede · voltar a falar" else "Rede",
        title = first?.name ?: "Em dia com toda a gente",
        detail = first?.let {
            "Último contacto ${sinceLabel(it.daysSince)}" + if (others > 0) " · +$others" else ""
        } ?: "Ninguém há mais de um mês sem notícias",
        onClick = { if (first != null) onPerson(first.personId) else onNetwork() },
        modifier = Modifier.testTag("home-network"),
        leading = { HomeIcon(Res.drawable.ic_network, Violet) },
        trailing = first?.let { person ->
            {
                Surface(
                    onClick = { onContacted(person.personId) },
                    shape = CircleShape,
                    color = Violet.copy(alpha = 0.18f),
                    modifier = Modifier.size(44.dp).semantics { contentDescription = "Falei hoje com ${person.name}" },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(painterResource(Res.drawable.ic_check), contentDescription = null, tint = Violet, modifier = Modifier.size(20.dp))
                    }
                }
            }
        },
    )
}

data class NextMeal(val title: String, val meta: String, val image: String?, val fasting: String? = null)

/**
 * Tasks on the home screen: what is [due] today or late (the oldest first) and how many tasks are
 * [open] in all. Null hides the card (nothing to do yet).
 */
data class TasksCard(val due: List<TodayTask>, val open: Int)

/** The first task due, with a tick to complete it there; a tap opens it, or Tasks when nothing is due. */
@Composable
private fun TasksItem(card: TasksCard, onTasks: () -> Unit, onTask: (String) -> Unit, onDone: (String) -> Unit) {
    val first = card.due.firstOrNull()
    val others = card.due.size - 1
    HomeItem(
        label = when {
            first == null -> "Tarefas"
            first.late -> "Tarefas · em atraso"
            else -> "Tarefas · para hoje"
        },
        title = first?.let { it.name.ifBlank { "Sem nome" } } ?: "Nada para hoje",
        detail = when {
            first != null && others > 0 -> "Mais $others para hoje"
            card.open == 1 -> "1 tarefa por fazer"
            else -> "${card.open} tarefas por fazer"
        },
        onClick = { if (first != null) onTask(first.id) else onTasks() },
        modifier = Modifier.testTag("home-tasks"),
        leading = { HomeIcon(Res.drawable.ic_tasks, TaskStart) },
        trailing = first?.let { task ->
            {
                Surface(
                    onClick = { onDone(task.id) },
                    shape = CircleShape,
                    color = TaskStart.copy(alpha = 0.18f),
                    modifier = Modifier.size(44.dp).semantics { contentDescription = "Concluir ${task.name}" },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(painterResource(Res.drawable.ic_check), contentDescription = null, tint = TaskStart, modifier = Modifier.size(20.dp))
                    }
                }
            }
        },
    )
}
