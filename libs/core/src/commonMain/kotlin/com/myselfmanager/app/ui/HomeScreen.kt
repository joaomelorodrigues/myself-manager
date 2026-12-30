package com.myselfmanager.app.ui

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Color
import org.jetbrains.compose.resources.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import com.myselfmanager.app.resources.Res
import com.myselfmanager.app.resources.ic_add
import com.myselfmanager.app.resources.ic_check
import com.myselfmanager.app.resources.ic_settings
import com.myselfmanager.app.ui.theme.HomeItem
import com.myselfmanager.app.ui.theme.HomeCards
import com.myselfmanager.app.ui.theme.Ink
import com.myselfmanager.app.ui.theme.Accent
import com.myselfmanager.app.ui.theme.Muted
import com.myselfmanager.app.ui.theme.TextPrimary

/**
 * Today: the greeting, then "Your day" ([dayRows], the lines the modules that are on put in it;
 * left out on a day with none), then [cards]: each module that is on draws its own (the week's workouts,
 * the next meal, Tasks, Network, Mind, Health…), in the order of [com.myselfmanager.app.modules.Modules],
 * with what is wrong with its copy on the server (the connection's too, when it met it).
 */
@Composable
fun HomeScreen(
    greeting: String,
    dateLabel: String,
    onSettings: () -> Unit,
    dayRows: List<DayRow> = emptyList(),
    /** "+": something to keep, without going to its module first. Null when no module takes it. */
    onAdd: (() -> Unit)? = null,
    cards: @Composable () -> Unit = {},
) {
    Box(Modifier.fillMaxSize()) {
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
                    modifier = Modifier.size(48.dp).clip(CircleShape).background(com.myselfmanager.app.ui.theme.Surface),
                ) {
                    Icon(painterResource(Res.drawable.ic_settings), contentDescription = "Settings", tint = TextPrimary)
                }
            }
            if (dayRows.isNotEmpty()) YourDay(dayRows)
            HomeCards { cards() }
            // Room to scroll the last card clear of the button.
            Spacer(Modifier.height(if (onAdd != null) 76.dp else 8.dp))
        }
        if (onAdd != null) {
            Surface(
                onClick = onAdd,
                shape = CircleShape,
                color = Accent,
                shadowElevation = 8.dp,
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp).size(56.dp).testTag("home-add"),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(painterResource(Res.drawable.ic_add), contentDescription = "Add", tint = Ink, modifier = Modifier.size(24.dp))
                }
            }
        }
    }
}

@Composable
private fun YourDay(items: List<DayRow>) {
    var open by rememberSaveable { mutableStateOf(true) }
    val done = items.count { it.done }
    HomeItem(
        label = "Your day",
        title = if (done == items.size) "All done" else "$done of ${items.size} done",
        detail = null,
        onClick = { open = !open },
        leading = {
            val progress = done.toFloat() / items.size
            Box(Modifier.fillMaxSize().background(Accent.copy(alpha = 0.10f)))
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize().padding(7.dp)) {
                val stroke = androidx.compose.ui.graphics.drawscope.Stroke(4.dp.toPx(), cap = androidx.compose.ui.graphics.StrokeCap.Round)
                drawArc(Color.White.copy(alpha = 0.08f), 0f, 360f, false, style = stroke)
                drawArc(Accent, -90f, 360f * progress, false, style = stroke)
            }
            Text("${done * 100 / items.size}%", color = TextPrimary, style = MaterialTheme.typography.labelSmall)
        },
        trailing = {
            Text(
                "›",
                color = com.myselfmanager.app.ui.theme.TextTertiary,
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
                                Modifier.size(22.dp).clip(CircleShape).background(if (item.done) Accent else Color.White.copy(alpha = 0.08f)),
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

/** A line in "Your day", ticked once [done]. */
data class DayRow(val label: String, val done: Boolean)
