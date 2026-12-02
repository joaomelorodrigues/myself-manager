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
import com.myself.app.resources.ic_check
import com.myself.app.resources.ic_nutri
import com.myself.app.resources.ic_settings
import com.myself.app.workout.WeekDot
import com.myself.app.ui.theme.AppCard
import com.myself.app.ui.theme.HomeIcon
import com.myself.app.ui.theme.HomeItem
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
 * when empty) and the workout joins "Your day" once started. Below them, [cards]: each module
 * that is on draws its own (Tasks, Network, Mind, Health…), in the order of [com.myself.app.modules.Modules].
 */
@Composable
fun HomeScreen(
    week: List<WeekDot>,
    greeting: String,
    dateLabel: String,
    onSettings: () -> Unit,
    next: NextMeal? = null,
    onMeal: () -> Unit = {},
    dayRows: List<DayRow> = emptyList(),
    nasAlert: String? = null,
    cards: @Composable () -> Unit = {},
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
                Icon(painterResource(Res.drawable.ic_settings), contentDescription = "Settings", tint = TextPrimary)
            }
        }
        nasAlert?.let { NasAlertPill(it, onSettings) }
        if (week.isNotEmpty()) WeekMarks(week)
        YourDay(dayRows)
        next?.let { meal ->
            HomeItem(
                label = "Next meal",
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
        cards()
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun YourDay(items: List<DayRow>) {
    var open by rememberSaveable { mutableStateOf(false) }
    val done = items.count { it.done }
    val pct = if (items.isEmpty()) null else done * 100 / items.size
    HomeItem(
        label = "Your day",
        title = if (items.isEmpty()) "Nothing planned" else "$done of ${items.size} done",
        detail = if (items.isEmpty()) null else if (open) "tap to close" else "tap to see",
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
                                if (item.done) Icon(painterResource(Res.drawable.ic_check), contentDescription = "Done", tint = Ink, modifier = Modifier.size(14.dp))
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
            .semantics { contentDescription = "The NAS needs you. $message Open Settings" },
    ) {
        Row(
            Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.size(10.dp).clip(CircleShape).background(com.myself.app.ui.theme.HeartStart))
            Column(Modifier.weight(1f)) {
                Text("The NAS needs you", color = Color(0xFFFFD2C8), style = MaterialTheme.typography.titleSmall)
                Text(message, color = Color(0xFFFFD2C8).copy(alpha = 0.8f), style = MaterialTheme.typography.bodySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Text("›", color = Color(0xFFFFD2C8), style = MaterialTheme.typography.titleLarge)
        }
    }
}



data class DayRow(val label: String, val done: Boolean)

data class NextMeal(val title: String, val meta: String, val image: String?, val fasting: String? = null)
