package com.myself.app.ui.theme

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import com.myself.app.resources.Res
import com.myself.app.resources.ic_check
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/*
 * The rows of the home screen. Every module draws its row with [HomeItem], so Home reads as one
 * list: words first, and an icon only where it does a word's job (which module, a tick, settings).
 */

/** The thin rule above each row on Home. */
private val HomeRule = TextPrimary.copy(alpha = 0.12f)

/** What is late on Home (an overdue task), before the rest of its line. */
private val HomeAlert = FoodStart

/** What a row's tick does from Home: complete a task, a person talked to. [label] is read aloud. */
class HomeAction(val label: String, val run: () -> Unit)

/**
 * The one kind of row the home list uses: the module's [icon] and [name] in a narrow column, then
 * the [title] and a line under it ([alert] before the [detail]), and the tick of its [action] on
 * the right. A module's [problem] with the server (from [com.myself.app.modules.moduleProblem])
 * shows under them, in red. A tap anywhere but the tick runs [onClick].
 */
@Composable
fun HomeItem(
    name: String,
    icon: DrawableResource,
    title: String,
    detail: String?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    alert: String? = null,
    action: HomeAction? = null,
    problem: String? = null,
) {
    val titleStyle = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Medium)
    Row(
        modifier
            .fillMaxWidth()
            .drawBehind { drawLine(HomeRule, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx()) }
            .clickable(onClick = onClick)
            .padding(vertical = 14.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(0.3f).alignByBaseline().padding(end = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Icon(painterResource(icon), contentDescription = null, tint = Muted, modifier = Modifier.padding(top = 1.dp).size(14.dp))
            Text(name, color = Muted, style = MaterialTheme.typography.labelMedium)
        }
        Column(Modifier.weight(1f).alignByBaseline()) {
            Text(title, color = TextPrimary, style = titleStyle, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val line = buildAnnotatedString {
                if (alert != null) withStyle(SpanStyle(color = HomeAlert)) { append(alert) }
                if (alert != null && detail != null) append(" · ")
                if (detail != null) append(detail)
            }
            if (line.isNotEmpty()) {
                Text(line, color = Muted, style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (problem != null) {
                Text(
                    problem,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(top = 2.dp).testTag("home-module-problem"),
                )
            }
        }
        if (action != null) {
            // Its glyph lines up with the rule's end, as the ⚙ above does.
            IconButton(onClick = action.run, modifier = Modifier.onLine(titleStyle.lineHeight).offset(x = 12.dp)) {
                Icon(painterResource(Res.drawable.ic_check), contentDescription = action.label, tint = TextPrimary, modifier = Modifier.size(22.dp))
            }
        }
    }
}

/**
 * Lays the tick out as tall as one line of the title ([lineHeight]) and centred on it: it sits on
 * the title's line without making the row taller, and its 48 dp still take the touches.
 */
private fun Modifier.onLine(lineHeight: TextUnit) = layout { measurable, constraints ->
    val tick = measurable.measure(constraints.copy(minHeight = 0))
    val height = lineHeight.roundToPx()
    layout(tick.width, height) { tick.place(0, (height - tick.height) / 2) }
}
