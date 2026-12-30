package com.myselfmanager.app.lists

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.myselfmanager.app.lists.resources.Res as ListsRes
import com.myselfmanager.app.lists.resources.ic_open
import com.myselfmanager.app.lists.resources.ic_refresh
import com.myselfmanager.app.lists.resources.ic_remove
import com.myselfmanager.app.lists.resources.ic_star
import com.myselfmanager.app.lists.resources.ic_star_outline
import com.myselfmanager.app.platform.LocalPlatformContext
import com.myselfmanager.app.platform.isoDateOrNull
import com.myselfmanager.app.platform.openUri
import com.myselfmanager.app.resources.Res
import com.myselfmanager.app.resources.ic_add
import com.myselfmanager.app.resources.ic_check
import com.myselfmanager.app.resources.ic_delete
import com.myselfmanager.app.resources.ic_layers
import com.myselfmanager.app.resources.ic_more
import com.myselfmanager.app.resources.ic_search
import com.myselfmanager.app.ui.shortDate
import com.myselfmanager.app.ui.theme.AppMenu
import com.myselfmanager.app.ui.theme.AppMenuDivider
import com.myselfmanager.app.ui.theme.AppMenuItem
import com.myselfmanager.app.ui.theme.ChipShape
import com.myselfmanager.app.ui.theme.CloseButton
import com.myselfmanager.app.ui.theme.DeleteDialog
import com.myselfmanager.app.ui.theme.DismissDialog
import com.myselfmanager.app.ui.theme.FoodStart
import com.myselfmanager.app.ui.theme.GlowButton
import com.myselfmanager.app.ui.theme.Ink
import com.myselfmanager.app.ui.theme.Accent
import com.myselfmanager.app.ui.theme.PickChip
import com.myselfmanager.app.ui.theme.Surface as CardColor
import com.myselfmanager.app.ui.theme.SurfaceHigh
import com.myselfmanager.app.ui.theme.TextPrimary
import com.myselfmanager.app.ui.theme.TextSecondary
import com.myselfmanager.app.ui.theme.TextTertiary
import com.myselfmanager.app.ui.theme.swatchColor
import org.jetbrains.compose.resources.painterResource

/**
 * One item. A collection's item shows its cover and record, its state, your stars, the episode or
 * page you are on, your notes and the synopsis. A simple item is its line, a tick and a note (and the
 * link's preview, when it is one). There is no "Save": every change is kept as it is made.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ItemPage(state: ListsUi, item: Item?, list: UserList?, on: ListsActions, onBack: () -> Unit) {
    if (item == null || list == null) {
        NotFound("Item not found.", onBack)
        return
    }
    var menu by remember { mutableStateOf(false) }
    var moving by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val kind = list.listKind
    val record = item.record
    val tint = swatchColor(list.color)
    val fetching = item.id in state.fetching
    val context = LocalPlatformContext.current
    // Shared with the person to see only: no menu, and nothing to change.
    val canEdit = list.canEdit
    if (state.recordFor == item.id) {
        RecordSearch(state, item, list, on)
        return
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp).testTag("item-page"),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                list.name,
                color = TextSecondary,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = 4.dp),
            )
            if (fetching) CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp, color = TextSecondary)
            if (canEdit) Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.size(48.dp)) {
                    Icon(painterResource(Res.drawable.ic_more), contentDescription = "Item options", tint = TextPrimary)
                }
                AppMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    if (record != null && (record.source != SOURCE_LINK || record.url != null)) {
                        AppMenuItem("Refresh details", icon = ListsRes.drawable.ic_refresh, detail = "Again from ${sourceLabel(record.source)}", onClick = {
                            menu = false
                            on.refreshRecord(item.id)
                        })
                    }
                    if (kind != null) {
                        AppMenuItem(if (record == null) "Find details" else "Change details", icon = Res.drawable.ic_search, onClick = {
                            menu = false
                            on.findRecord(item.id)
                        })
                    }
                    AppMenuItem("Move to another list", icon = Res.drawable.ic_layers, enabled = state.lists.count { it.canEdit } > 1, onClick = {
                        menu = false
                        moving = true
                    })
                    AppMenuDivider()
                    AppMenuItem("Delete", icon = Res.drawable.ic_delete, destructive = true, onClick = {
                        menu = false
                        deleting = true
                    })
                }
            }
            CloseButton(onClick = onBack)
        }
        Header(item, list, tint, onOpen = { url -> openUri(context, url) }, on = on)
        if (kind != null) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Label("Status")
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    kind.states.forEach { itemState ->
                        PickChip(
                            itemState.label,
                            onClick = { on.status(item.id, itemState.key) },
                            active = item.status == itemState.key,
                            icon = if (item.status == itemState.key) Res.drawable.ic_check else null,
                            modifier = Modifier.testTag("state-${itemState.key}"),
                        )
                    }
                }
                item.doneOn?.takeIf { item.status == STATE_DONE }?.let { day ->
                    isoDateOrNull(day)?.let {
                        Text("${kind.itemState(STATE_DONE)?.label} on ${shortDate(it)}", color = TextTertiary, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Label("Your rating")
                RatingRow(item.rating) { on.rating(item.id, it) }
            }
            kind.unit?.let { unit -> ProgressRow(unit, item, onChange = { on.progress(item.id, it) }) }
        } else {
            DoneButton(item.done) { on.toggle(item.id) }
        }
        var note by remember(item.id) { mutableStateOf(item.note) }
        OutlinedTextField(
            value = note,
            onValueChange = {
                note = it
                on.note(item.id, it)
            },
            label = { Text("Notes") },
            readOnly = !canEdit,
            placeholder = { Text(if (kind != null) "What you thought, who you watched it with…" else "Quantity, brand, where to buy…") },
            minLines = 2,
            shape = RoundedCornerShape(20.dp),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth().testTag("item-notes"),
        )
        record?.synopsis?.let { Synopsis(it) }
        if (kind != null && record == null && canEdit) {
            Surface(shape = RoundedCornerShape(24.dp), color = CardColor, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("No details", color = TextPrimary, style = MaterialTheme.typography.titleSmall)
                    Text(
                        "Search for “${item.title}” to add the cover, year and synopsis.",
                        color = TextSecondary,
                        style = MaterialTheme.typography.bodySmall,
                    )
                    GlowButton(onClick = { on.findRecord(item.id) }, modifier = Modifier.testTag("find-record")) {
                        Text("Find details")
                    }
                }
            }
        }
        Text(
            listOfNotNull(
                isoDateOrNull(item.addedOn)?.let { "Added on ${shortDate(it)}" },
                record?.takeIf { it.source != SOURCE_LINK }?.let { "Details from ${sourceLabel(it.source)}" },
            ).joinToString(" · "),
            color = TextTertiary,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(start = 4.dp),
        )
    }
    if (moving) {
        MoveDialog(state.lists.filter { it.id != list.id && it.canEdit }, onDismiss = { moving = false }) { target ->
            moving = false
            on.moveItem(item.id, target)
        }
    }
    if (deleting) {
        DeleteDialog(
            title = "Delete?",
            body = "“${item.title.ifBlank { "Item" }}” is removed from “${list.name}”.",
            onDismiss = { deleting = false },
            onConfirm = {
                deleting = false
                on.deleteItem(item.id)
            },
        )
    }
}

/** The cover beside the title, the year and who made it, the genres and the way to the site. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Header(item: Item, list: UserList, tint: Color, onOpen: (String) -> Unit, on: ListsActions) {
    val record = item.record
    val collection = list.listKind != null
    // A record found later (a link read, a record joined) brings its own title.
    var title by remember(item.id, item.record) { mutableStateOf(item.title) }
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
        if (collection || record?.image != null) {
            Cover(
                record,
                item.title,
                tint,
                RoundedCornerShape(18.dp),
                Modifier.width(if (collection) 120.dp else 88.dp).aspectRatio(if (collection) 2f / 3f else 1f),
            )
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (list.canEdit) {
                PlainField(
                    value = title,
                    onValueChange = {
                        title = it
                        on.rename(item.id, it)
                    },
                    placeholder = "Name",
                    style = MaterialTheme.typography.headlineSmall,
                    color = if (item.done) TextSecondary else TextPrimary,
                    modifier = Modifier.fillMaxWidth().testTag("item-name"),
                )
            } else {
                Text(
                    item.title.ifBlank { "Untitled" },
                    style = MaterialTheme.typography.headlineSmall,
                    color = if (item.done) TextSecondary else TextPrimary,
                    modifier = Modifier.fillMaxWidth().testTag("item-name"),
                )
            }
            record?.originalTitle?.let { Text(it, color = TextTertiary, style = MaterialTheme.typography.bodySmall) }
            val line = listOfNotNull(record?.year?.toString(), record?.subtitle).joinToString(" · ")
            if (line.isNotEmpty()) Text(line, color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
            record?.total?.let { total ->
                list.listKind?.let { kind ->
                    val word = when (kind) {
                        ListKind.SERIES, ListKind.ANIME -> if (total == 1) "episode" else "episodes"
                        ListKind.BOOKS -> if (total == 1) "page" else "pages"
                        ListKind.MUSIC -> if (total == 1) "track" else "tracks"
                        else -> null
                    }
                    if (word != null) Text("$total $word", color = TextTertiary, style = MaterialTheme.typography.bodySmall)
                }
            }
            if (record != null && record.genres.isNotEmpty()) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    record.genres.take(3).forEach { genre ->
                        Text(
                            genre,
                            color = TextSecondary,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.clip(ChipShape).background(SurfaceHigh).padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }
            record?.url?.let { url ->
                Surface(
                    onClick = { onOpen(url) },
                    shape = ChipShape,
                    color = Color.Transparent,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f)),
                    modifier = Modifier.heightIn(min = 40.dp).testTag("open-site"),
                ) {
                    Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            if (record.source == SOURCE_LINK) hostOf(url) else "Open on ${sourceLabel(record.source)}",
                            color = TextPrimary,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Icon(painterResource(ListsRes.drawable.ic_open), contentDescription = null, tint = TextSecondary, modifier = Modifier.padding(start = 6.dp).size(16.dp))
                    }
                }
            }
        }
    }
}

@Composable
private fun Label(text: String) {
    Text(text, color = TextSecondary, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 4.dp))
}

/** Five stars: a tap gives that many, a tap on the last one given takes them away. */
@Composable
private fun RatingRow(rating: Int?, onRate: (Int?) -> Unit) {
    Row(Modifier.testTag("rating")) {
        (1..5).forEach { star ->
            val lit = rating != null && star <= rating
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button) { onRate(if (rating == star) null else star) }
                    .semantics { contentDescription = if (star == 1) "1 star" else "$star stars" },
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(if (lit) ListsRes.drawable.ic_star else ListsRes.drawable.ic_star_outline),
                    contentDescription = null,
                    tint = if (lit) FoodStart else TextTertiary,
                    modifier = Modifier.size(30.dp),
                )
            }
        }
    }
}

/** "Episode 5 of 28" with − and +; reaching the last one finishes it. */
@Composable
private fun ProgressRow(unit: String, item: Item, onChange: (Int) -> Unit) {
    val value = item.progress ?: 0
    val total = item.record?.total
    Surface(shape = RoundedCornerShape(24.dp), color = CardColor, modifier = Modifier.fillMaxWidth().testTag("progress")) {
        Row(Modifier.padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f).padding(start = 8.dp)) {
                Text(unit, color = TextSecondary, style = MaterialTheme.typography.labelLarge)
                Text(
                    if (total != null && total > 0) "$value of $total" else if (value == 0) "Not started yet" else value.toString(),
                    color = TextPrimary,
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            StepButton(ListsRes.drawable.ic_remove, "One less", enabled = value > 0) { onChange(value - 1) }
            Spacer(Modifier.width(8.dp))
            StepButton(Res.drawable.ic_add, "One more", enabled = total == null || value < total, primary = true) { onChange(value + 1) }
        }
    }
}

@Composable
private fun StepButton(
    icon: org.jetbrains.compose.resources.DrawableResource,
    label: String,
    enabled: Boolean,
    primary: Boolean = false,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = if (primary && enabled) Accent else SurfaceHigh,
        modifier = Modifier.size(48.dp).semantics { contentDescription = label },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painterResource(icon),
                contentDescription = null,
                tint = when {
                    !enabled -> TextTertiary
                    primary -> Ink
                    else -> TextPrimary
                },
                modifier = Modifier.size(22.dp),
            )
        }
    }
}

/** A simple item's tick, as a pill: an outline that asks, orange once done. */
@Composable
private fun DoneButton(done: Boolean, onToggle: () -> Unit) {
    Surface(
        onClick = onToggle,
        shape = ChipShape,
        color = if (done) Accent else Color.Transparent,
        border = if (done) null else BorderStroke(1.dp, TextTertiary),
        modifier = Modifier.heightIn(min = 44.dp).testTag("item-done"),
    ) {
        Row(
            Modifier.padding(start = 12.dp, end = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(painterResource(Res.drawable.ic_check), contentDescription = null, tint = if (done) Ink else TextSecondary, modifier = Modifier.size(18.dp))
            Text(if (done) "Done" else "Mark as done", color = if (done) Ink else TextPrimary, style = MaterialTheme.typography.labelLarge)
        }
    }
}

/** The synopsis: six lines, all of it on a tap. */
@Composable
private fun Synopsis(text: String) {
    var open by remember(text) { mutableStateOf(false) }
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).clickable(onClickLabel = if (open) "Show less" else "Show all") { open = !open },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Label("Synopsis")
        Text(
            text,
            color = TextSecondary,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = if (open) Int.MAX_VALUE else 6,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

/** The search for an item's record, in its own page: its title already typed. */
@Composable
private fun RecordSearch(state: ListsUi, item: Item, list: UserList, on: ListsActions) {
    Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 8.dp).testTag("find-record-page")) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Details for “${item.title}”", color = TextPrimary, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text("Tap the right result to add it to this item.", color = TextSecondary, style = MaterialTheme.typography.bodySmall)
            }
            CloseButton(onClick = on::cancelRecord)
        }
        AddField(
            query = state.searchUi.query,
            hint = list.listKind?.hint ?: "Search",
            simple = false,
            loading = state.searchUi.loading,
            onChange = on::search,
            onAdd = {},
            onClear = { on.search("") },
            modifier = Modifier.padding(top = 12.dp),
        )
        SearchResults(state, list, on, forItem = item)
    }
}

@Composable
private fun MoveDialog(lists: List<UserList>, onDismiss: () -> Unit, onPick: (String) -> Unit) {
    DismissDialog(
        onDismiss = onDismiss,
        title = "Move to",
        dismiss = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    ) {
        Column(Modifier.heightIn(max = 360.dp).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            lists.forEach { target ->
                ChoiceRow(
                    title = target.name,
                    detail = target.listKind?.label ?: "Simple list",
                    leading = { ListTile(target, size = 32.dp) },
                    onClick = { onPick(target.id) },
                )
            }
        }
    }
}

/** A text field with no box around it: the text sits in the page, with a hint while it is empty. */
@Composable
private fun PlainField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
) {
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        textStyle = style.copy(color = color),
        cursorBrush = SolidColor(Accent),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
        modifier = modifier.semantics { contentDescription = placeholder },
        decorationBox = { inner ->
            Box {
                if (value.isEmpty()) Text(placeholder, color = TextTertiary, style = style, maxLines = 1)
                inner()
            }
        },
    )
}
