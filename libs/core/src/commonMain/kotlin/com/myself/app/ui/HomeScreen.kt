package com.myself.app.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.myself.app.resources.Res
import com.myself.app.resources.ic_arrow_down
import com.myself.app.resources.ic_arrow_up
import com.myself.app.resources.ic_check
import com.myself.app.resources.ic_settings
import com.myself.app.ui.theme.Muted
import com.myself.app.ui.theme.TextPrimary
import org.jetbrains.compose.resources.painterResource

/**
 * Today: the greeting and ⚙, then "Your day" ([dayRows], the lines the modules that are on put in
 * it; null leaves it out), then [cards]: each module that is on draws its row (the week's workouts,
 * the next meal, Tasks, Network, Mind, Health…), in the order of [com.myself.app.modules.Modules],
 * with what is wrong with its copy on the server (the connection's too, when it met it). Under
 * them, "Add module" while [onAddModule] is there (some modules are off).
 */
@Composable
fun HomeScreen(
    greeting: String,
    dateLabel: String,
    onSettings: () -> Unit,
    dayRows: List<DayRow>? = emptyList(),
    onAddModule: (() -> Unit)? = null,
    cards: @Composable () -> Unit = {},
) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 8.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(greeting, style = MaterialTheme.typography.headlineMedium, color = TextPrimary)
                Text(dateLabel, style = MaterialTheme.typography.bodyMedium, color = Muted)
            }
            // Its glyph lines up with the end of the rows below.
            IconButton(onClick = onSettings, modifier = Modifier.offset(x = 12.dp)) {
                Icon(painterResource(Res.drawable.ic_settings), contentDescription = "Settings", tint = TextPrimary)
            }
        }
        Spacer(Modifier.height(14.dp))
        dayRows?.let { YourDay(it) }
        // The modules' rows under a heavier rule, drawn over the thin one each row has above it.
        Column(
            Modifier
                .fillMaxWidth()
                .padding(top = 4.dp)
                .drawWithContent {
                    drawContent()
                    if (size.height > 0f) drawRect(TextPrimary, size = Size(size.width, 1.5.dp.toPx()))
                },
        ) { cards() }
        if (onAddModule != null) AddModuleItem(onClick = onAddModule)
        Spacer(Modifier.height(8.dp))
    }
}

/** "Your day" in a line (how many of its lines are done), which opens to show them. */
@Composable
private fun YourDay(items: List<DayRow>) {
    var open by rememberSaveable { mutableStateOf(false) }
    if (items.isEmpty()) {
        Text(
            "Your day · nothing planned",
            color = Muted,
            style = MaterialTheme.typography.bodyMedium,
            modifier = Modifier.padding(vertical = 14.dp),
        )
        return
    }
    val summary = "Your day · ${items.count { it.done }} of ${items.size} done"
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable { open = !open }
            .semantics { contentDescription = summary + if (open) ", open" else ", closed" },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Text(summary, color = Muted, style = MaterialTheme.typography.bodyMedium)
        Icon(
            painterResource(if (open) Res.drawable.ic_arrow_up else Res.drawable.ic_arrow_down),
            contentDescription = null,
            tint = Muted,
            modifier = Modifier.size(20.dp),
        )
    }
    if (open) {
        Column(Modifier.padding(top = 2.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            items.forEach { item ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Box(Modifier.size(16.dp).border(1.dp, Muted, CircleShape), contentAlignment = Alignment.Center) {
                        if (item.done) {
                            Icon(painterResource(Res.drawable.ic_check), contentDescription = "Done", tint = TextPrimary, modifier = Modifier.size(12.dp))
                        }
                    }
                    Text(
                        item.label,
                        color = if (item.done) Muted else TextPrimary,
                        style = MaterialTheme.typography.bodyMedium,
                        textDecoration = if (item.done) TextDecoration.LineThrough else null,
                    )
                }
            }
        }
    }
}

/** A line in "Your day", ticked once [done]. */
data class DayRow(val label: String, val done: Boolean)
