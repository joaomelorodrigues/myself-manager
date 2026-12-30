package com.myselfmanager.app.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateList
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.myselfmanager.app.resources.Res
import com.myselfmanager.app.resources.ic_add
import com.myselfmanager.app.resources.ic_check
import com.myselfmanager.app.ui.theme.Surface as CardColor
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/*
 * Pieces shared by Tasks and Lists: rows grouped into cards, the round tick, chips, the add
 * button and the dialogs to name or delete something. Neither module owns them, so either can
 * be left out of the app without the other losing its look.
 */

/** What a list or a project can be coloured with. Each stores the index. */
val SWATCHES: List<Color> = listOf(
    TaskStart,
    Orange,
    Lavender,
    BodyStart,
    FoodStart,
    HeartStart,
    Color(0xFFF2A0C8),
    Color(0xFFFFAE70),
)

fun swatchColor(index: Int): Color = SWATCHES[index.mod(SWATCHES.size)]

/** How long a row just ticked stays where it was before it leaves for the done ones. */
private const val LINGER_MS = 1100L

/** Drops each id from [ids] a moment after it was added: the tick shows, then the row leaves the list. */
@Composable
fun LingerEffects(ids: SnapshotStateList<String>) {
    ids.toList().forEach { id ->
        key(id) {
            LaunchedEffect(id) {
                delay(LINGER_MS)
                ids.remove(id)
            }
        }
    }
}

/**
 * The round tick of a task or a line of a list: an outline with a faint check while open, filled in orange once done.
 * The touch target is 48dp whatever the [size] of the circle.
 */
@Composable
fun CheckCircle(
    done: Boolean,
    label: String,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 26.dp,
) {
    val fill by animateColorAsState(if (done) Accent else Color.Transparent, tween(160), label = "tick")
    Box(
        modifier
            .size(48.dp)
            .clip(CircleShape)
            .toggleable(value = done, role = Role.Checkbox, onValueChange = { onToggle() })
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(size)
                .clip(CircleShape)
                .background(fill)
                .then(if (done) Modifier else Modifier.border(2.dp, TextTertiary, CircleShape)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painterResource(Res.drawable.ic_check),
                contentDescription = null,
                tint = if (done) Ink else TextTertiary,
                modifier = Modifier.size(size * 0.58f),
            )
        }
    }
}

/** Rows of one group share a card: the first and last rows carry its rounded corners. */
fun groupShape(index: Int, count: Int): Shape = when {
    count <= 1 -> RoundedCornerShape(22.dp)
    index == 0 -> RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp)
    index == count - 1 -> RoundedCornerShape(bottomStart = 22.dp, bottomEnd = 22.dp)
    else -> RectangleShape
}

/** A row's slice of its group's card, with a hairline under every row but the last. */
@Composable
fun GroupSlice(index: Int, count: Int, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(modifier.fillMaxWidth().clip(groupShape(index, count)).background(CardColor)) {
        content()
        if (index < count - 1) {
            Box(Modifier.align(Alignment.BottomStart).padding(start = 52.dp).fillMaxWidth().height(1.dp).background(Hairline))
        }
    }
}

/** The title of a group or section: a caret, the name and how many rows. A tap folds it. */
@Composable
fun GroupHeader(
    title: String,
    count: Int,
    open: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier.fillMaxWidth().heightIn(min = 48.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            Modifier
                .weight(1f)
                .heightIn(min = 48.dp)
                .clip(RoundedCornerShape(16.dp))
                .clickable(onClickLabel = if (open) "Collapse $title" else "Expand $title", role = Role.Button, onClick = onToggle)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "›",
                color = TextTertiary,
                style = MaterialTheme.typography.titleMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.width(20.dp).rotate(if (open) 90f else 0f),
            )
            Text(
                title,
                color = TextPrimary,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 6.dp).weight(1f, fill = false),
            )
            Text(count.toString(), color = TextTertiary, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(start = 8.dp))
        }
        trailing?.invoke()
    }
}

/** A row that opens what is less often needed under it. */
@Composable
fun FoldRow(title: String, open: Boolean, onToggle: () -> Unit, modifier: Modifier = Modifier, tag: String? = null) {
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(onClickLabel = if (open) "Close" else "Open", role = Role.Button, onClick = onToggle)
            .then(if (tag != null) Modifier.testTag(tag) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, color = TextSecondary, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
        Text("›", color = TextTertiary, style = MaterialTheme.typography.titleMedium, modifier = Modifier.rotate(if (open) -90f else 90f))
    }
}

/** The orange pill that adds something, bottom-right of a list. */
@Composable
fun AddFab(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(28.dp),
        color = Accent,
        shadowElevation = 8.dp,
        modifier = modifier.height(56.dp),
    ) {
        Row(
            Modifier.padding(start = 16.dp, end = 20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(painterResource(Res.drawable.ic_add), contentDescription = null, tint = Ink, modifier = Modifier.size(20.dp))
            Text(label, color = Ink, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** One choice among a few (a day, a project, a state): lit once it is chosen. */
@Composable
fun PickChip(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    icon: DrawableResource? = null,
    dot: Color? = null,
) {
    Surface(
        onClick = onClick,
        shape = ChipShape,
        color = if (active) Accent.copy(alpha = 0.16f) else Color.Transparent,
        border = BorderStroke(1.dp, if (active) Accent.copy(alpha = 0.5f) else Color.White.copy(alpha = 0.14f)),
        modifier = modifier.heightIn(min = 44.dp),
    ) {
        Row(
            Modifier.padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            if (dot != null) Box(Modifier.size(10.dp).clip(CircleShape).background(dot))
            if (icon != null) {
                Icon(painterResource(icon), contentDescription = null, tint = if (active) Accent else TextSecondary, modifier = Modifier.size(18.dp))
            }
            Text(text, color = if (active) Accent else TextSecondary, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

/** A name and a colour, for something new (a project, a list) or to change one. [label] names the field. */
@Composable
fun NameColorDialog(
    title: String,
    confirm: String,
    label: String,
    initialName: String = "",
    initialColor: Int = 0,
    onDismiss: () -> Unit,
    onConfirm: (String, Int) -> Unit,
) {
    var name by remember { mutableStateOf(initialName) }
    var color by remember { mutableStateOf(initialColor) }
    DismissDialog(
        onDismiss = onDismiss,
        title = title,
        confirm = {
            TextButton(onClick = { onConfirm(name, color) }, enabled = name.isNotBlank()) { Text(confirm) }
        },
        dismiss = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(label) },
                singleLine = true,
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                modifier = Modifier.fillMaxWidth().testTag("name-color-name"),
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                SWATCHES.forEachIndexed { index, tone ->
                    val on = index == color.mod(SWATCHES.size)
                    Box(
                        Modifier
                            .size(32.dp)
                            .clip(CircleShape)
                            .then(if (on) Modifier.border(2.dp, TextPrimary, CircleShape) else Modifier)
                            .padding(4.dp)
                            .clip(CircleShape)
                            .background(tone)
                            .toggleable(value = on, role = Role.RadioButton, onValueChange = { color = index })
                            .semantics { contentDescription = "Colour ${index + 1}" },
                    )
                }
            }
        }
    }
}

/** "Delete…?" with what goes, a red confirm and "Cancel". */
@Composable
fun DeleteDialog(title: String, body: String, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    DismissDialog(
        onDismiss = onDismiss,
        title = title,
        confirm = { TextButton(onClick = onConfirm) { Text("Delete", color = HeartStart) } },
        dismiss = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        Text(body, color = TextSecondary)
    }
}
