package com.myselfmanager.app.lists

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.myselfmanager.app.lists.resources.Res as ListsRes
import com.myselfmanager.app.lists.resources.ic_sort
import com.myselfmanager.app.lists.resources.ic_star
import com.myselfmanager.app.resources.Res
import com.myselfmanager.app.resources.ic_add
import com.myselfmanager.app.resources.ic_check
import com.myselfmanager.app.resources.ic_close
import com.myselfmanager.app.resources.ic_delete
import com.myselfmanager.app.resources.ic_edit
import com.myselfmanager.app.resources.ic_group
import com.myselfmanager.app.resources.ic_more
import com.myselfmanager.app.resources.ic_search
import com.myselfmanager.app.server.SharedBadge
import com.myselfmanager.app.ui.theme.AppMenu
import com.myselfmanager.app.ui.theme.AppMenuDivider
import com.myselfmanager.app.ui.theme.AppMenuItem
import com.myselfmanager.app.ui.theme.CheckCircle
import com.myselfmanager.app.ui.theme.ChipShape
import com.myselfmanager.app.ui.theme.CloseButton
import com.myselfmanager.app.ui.theme.DeleteDialog
import com.myselfmanager.app.ui.theme.EmptyState
import com.myselfmanager.app.ui.theme.FoodStart
import com.myselfmanager.app.ui.theme.GroupHeader
import com.myselfmanager.app.ui.theme.GroupSlice
import com.myselfmanager.app.ui.theme.groupShape
import com.myselfmanager.app.ui.theme.ReorderableColumn
import com.myselfmanager.app.ui.theme.HeartStart
import com.myselfmanager.app.ui.theme.Ink
import com.myselfmanager.app.ui.theme.Accent
import com.myselfmanager.app.ui.theme.LingerEffects
import com.myselfmanager.app.ui.theme.LoadingCard
import com.myselfmanager.app.ui.theme.NameColorDialog
import com.myselfmanager.app.ui.theme.PickChip
import com.myselfmanager.app.ui.theme.Surface as CardColor
import com.myselfmanager.app.ui.theme.TextPrimary
import com.myselfmanager.app.ui.theme.TextSecondary
import com.myselfmanager.app.ui.theme.TextTertiary
import com.myselfmanager.app.ui.theme.swatchColor
import org.jetbrains.compose.resources.painterResource

/**
 * One list. On top, the one field: in a collection it finds what the list already has and searches
 * its sites (a tap on a result adds it with its cover); in a simple list Enter adds the line. In both, a link is looked up.
 */
@Composable
internal fun ListPage(state: ListsUi, list: UserList?, on: ListsActions, onBack: () -> Unit) {
    if (list == null) {
        NotFound("List not found.", onBack)
        return
    }
    var menu by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    val kind = list.listKind
    val count = state.items.count { it.listId == list.id }
    Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 8.dp).testTag("list-page")) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            ListTile(list, size = 44.dp)
            Column(Modifier.weight(1f).padding(start = 12.dp)) {
                Text(list.name, color = TextPrimary, style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (count > 0) {
                    Text(listSummary(list, state.items), color = TextSecondary, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (list.shared) SharedBadge(list.role, Modifier.padding(top = 4.dp))
            }
            Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.size(48.dp)) {
                    Icon(painterResource(Res.drawable.ic_more), contentDescription = "List options", tint = TextPrimary)
                }
                AppMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    AppMenuItem(
                        if (list.shared) "Shared with…" else "Share…",
                        icon = Res.drawable.ic_group,
                        detail = when {
                            state.sharing -> "Sharing it…"
                            list.shared -> "People and invites"
                            else -> "Invite someone to it"
                        },
                        enabled = !state.sharing,
                        onClick = {
                            menu = false
                            on.share(list.id)
                        },
                    )
                    if (list.canEdit) {
                        AppMenuDivider()
                        AppMenuItem("Edit list", icon = Res.drawable.ic_edit, detail = "Name and colour", onClick = {
                            menu = false
                            editing = true
                        })
                    }
                    if (kind != null && list.canEdit) {
                        AppMenuDivider()
                        SORTS.forEach { (key, label) ->
                            val current = (list.sort ?: "recent") == key
                            AppMenuItem(
                                label,
                                icon = if (current) Res.drawable.ic_check else ListsRes.drawable.ic_sort,
                                detail = if (current) "Current order" else null,
                                onClick = {
                                    menu = false
                                    on.sortList(list.id, key)
                                },
                            )
                        }
                    }
                    // A shared list goes by leaving it, or by no longer sharing it (its share page).
                    if (!list.shared) {
                        AppMenuDivider()
                        AppMenuItem("Delete list", icon = Res.drawable.ic_delete, destructive = true, onClick = {
                            menu = false
                            deleting = true
                        })
                    }
                }
            }
            CloseButton(onClick = onBack)
        }
        if (list.canEdit) {
            AddField(
                query = state.searchUi.query,
                hint = kind?.hint ?: "Add an item or paste a link",
                simple = kind == null,
                loading = state.searchUi.loading,
                onChange = on::search,
                onAdd = on::addText,
                onClear = on::clearSearch,
                modifier = Modifier.padding(top = 12.dp),
            )
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                state.searchUi.query.isNotBlank() && (kind != null || isLink(state.searchUi.query)) -> SearchResults(state, list, on)
                kind != null -> Collection(state, list, kind, on)
                else -> SimpleList(state, list, on)
            }
        }
    }
    if (editing) {
        NameColorDialog(
            title = "Edit list",
            label = "List name",
            confirm = "Save",
            initialName = list.name,
            initialColor = list.color,
            onDismiss = { editing = false },
            onConfirm = { name, color ->
                editing = false
                on.editList(list.id, name, color)
            },
        )
    }
    if (deleting) {
        DeleteDialog(
            title = "Delete this list?",
            body = if (count == 0) "“${list.name}” is removed from this phone." else "“${list.name}” and its ${itemCount(count)} are removed from this phone.",
            onDismiss = { deleting = false },
            onConfirm = {
                deleting = false
                on.deleteList(list.id)
            },
        )
    }
}

@Composable
internal fun NotFound(message: String, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(message, color = TextPrimary, modifier = Modifier.weight(1f))
        CloseButton(onClick = onBack)
    }
}

/**
 * The one field of a list. In a simple list Enter adds the line and keeps the keyboard up for the
 * next one; in a collection it only searches (the results do the adding).
 */
@Composable
internal fun AddField(
    query: String,
    hint: String,
    simple: Boolean,
    loading: Boolean,
    onChange: (String) -> Unit,
    onAdd: (String) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
    autoFocus: Boolean = false,
) {
    // The field shows what is typed at once; the model follows.
    var text by remember { mutableStateOf(query) }
    LaunchedEffect(query) { if (query != text) text = query }
    val focus = remember { FocusRequester() }
    val keyboard = LocalFocusManager.current
    if (autoFocus) LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    OutlinedTextField(
        value = text,
        onValueChange = {
            text = it
            onChange(it)
        },
        placeholder = { Text(hint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        leadingIcon = {
            Icon(
                painterResource(if (simple) Res.drawable.ic_add else Res.drawable.ic_search),
                contentDescription = null,
                tint = TextSecondary,
                modifier = Modifier.size(20.dp),
            )
        },
        trailingIcon = when {
            loading -> ({ CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp, color = Accent) })
            text.isNotEmpty() -> ({
                IconButton(onClick = {
                    text = ""
                    onClear()
                }) {
                    Icon(painterResource(Res.drawable.ic_close), contentDescription = "Clear", tint = TextSecondary, modifier = Modifier.size(18.dp))
                }
            })
            else -> null
        },
        singleLine = true,
        shape = RoundedCornerShape(24.dp),
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            keyboardType = KeyboardType.Text,
            imeAction = if (simple) ImeAction.Done else ImeAction.Search,
        ),
        keyboardActions = KeyboardActions(
            onDone = {
                if (simple && text.isNotBlank()) {
                    onAdd(text)
                    text = ""
                }
            },
            onSearch = { keyboard.clearFocus() },
        ),
        modifier = modifier.fillMaxWidth().focusRequester(focus).testTag("list-field"),
    )
}

// ---------------------------------------------------------------- Collection

/** The state chips and the grid of covers. */
@Composable
private fun Collection(state: ListsUi, list: UserList, kind: ListKind, on: ListsActions) {
    val mine = remember(state.items, list.id) { state.items.filter { it.listId == list.id } }
    if (mine.isEmpty()) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
            EmptyState(
                "${list.name}: nothing yet",
                "Type a name above: tapping a result adds the cover, year and synopsis. You can also paste a link, " +
                    "or share a page from another app to Myself Manager.",
                icon = kindIcon(kind),
            )
        }
        return
    }
    val filter = state.filter?.takeIf { kind.itemState(it) != null }
    val shown = collection(state.items, list, filter)
    val tint = swatchColor(list.color)
    LazyVerticalGrid(
        columns = GridCells.Fixed(3),
        modifier = Modifier.fillMaxSize().testTag("collection"),
        contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(span = { GridItemSpan(maxLineSpan) }, key = "filters") {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PickChip("All ${mine.size}", onClick = { on.filter(null) }, active = filter == null, modifier = Modifier.testTag("filter-all"))
                kind.states.forEach { itemState ->
                    val n = mine.count { it.status == itemState.key }
                    if (n > 0 || filter == itemState.key) {
                        PickChip("${itemState.label} $n", onClick = { on.filter(itemState.key) }, active = filter == itemState.key, modifier = Modifier.testTag("filter-${itemState.key}"))
                    }
                }
            }
        }
        if (shown.isEmpty()) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "nothing") {
                Text("Nothing in “${kind.itemState(filter)?.label}”.", color = TextSecondary, modifier = Modifier.padding(top = 24.dp))
            }
        }
        items(shown, key = { it.id }) { item ->
            Poster(item, kind, tint, showState = filter == null, fetching = item.id in state.fetching, onClick = { on.openItem(item.id) })
        }
    }
}

/** One cover of the grid: the title under it, the year or your stars, and what is under way. */
@Composable
private fun Poster(item: Item, kind: ListKind, tint: Color, showState: Boolean, fetching: Boolean, onClick: () -> Unit) {
    Column(
        // No clip on the cell: a rounded corner would cut the year under the cover.
        Modifier.clickable(onClickLabel = "Open", onClick = onClick).testTag("item-${item.id}"),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f)) {
            Cover(item.record, item.title, tint, RoundedCornerShape(14.dp), Modifier.fillMaxSize())
            val badge = stateBadge(item, kind, showState)
            if (badge != null) {
                Text(
                    badge.first,
                    color = if (badge.second == Accent) Ink else TextPrimary,
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(6.dp)
                        .clip(ChipShape)
                        .background(badge.second)
                        .padding(horizontal = 8.dp, vertical = 3.dp),
                )
            }
            if (fetching) {
                CircularProgressIndicator(
                    Modifier.align(Alignment.TopEnd).padding(6.dp).size(16.dp),
                    strokeWidth = 2.dp,
                    color = TextPrimary,
                )
            }
        }
        Text(item.title, color = TextPrimary, style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
        val rating = item.rating
        if (rating != null) {
            Stars(rating, size = 12)
        } else {
            item.record?.year?.let { Text(it.toString(), color = TextTertiary, style = MaterialTheme.typography.labelMedium) }
        }
    }
}

/** The small label on a cover: what is under way (orange, with the episode) or given up (red). */
private fun stateBadge(item: Item, kind: ListKind, showState: Boolean): Pair<String, Color>? {
    val itemState = kind.itemState(item.status) ?: return null
    return when (itemState.key) {
        STATE_ONGOING -> {
            val total = item.record?.total
            val progress = item.progress?.takeIf { it > 0 }
            val text = when {
                progress != null && total != null -> "${itemState.label} $progress/$total"
                progress != null -> "${itemState.label} · $progress"
                else -> itemState.label
            }
            text to Accent
        }
        STATE_DROPPED -> if (showState) itemState.label to HeartStart.copy(alpha = 0.85f) else null
        STATE_WANTED -> if (showState) itemState.label to Color.Black.copy(alpha = 0.6f) else null
        else -> null
    }
}

@Composable
internal fun Stars(rating: Int, size: Int = 14) {
    Row(horizontalArrangement = Arrangement.spacedBy(1.dp)) {
        repeat(5) { index ->
            Icon(
                painterResource(ListsRes.drawable.ic_star),
                contentDescription = null,
                tint = if (index < rating) FoodStart else TextTertiary.copy(alpha = 0.4f),
                modifier = Modifier.size(size.dp),
            )
        }
    }
}

// ---------------------------------------------------------------- Search results

/**
 * What the list already has with these words (at once, even offline), then what the sites found. A
 * result already in this list opens; any other adds with one tap, also when another list has it.
 * In a collection the state new items get sits above the results; at the end the words can be added
 * as they are. [forItem]: the results give that item its record instead of adding.
 */
@Composable
internal fun SearchResults(state: ListsUi, list: UserList, on: ListsActions, forItem: Item? = null, modifier: Modifier = Modifier) {
    val searchUi = state.searchUi
    val query = searchUi.query.trim()
    val kind = list.listKind
    val link = isLink(query)
    val tint = swatchColor(list.color)
    // Found once per query: a result just added shows its tick where it is, and nothing moves under the finger.
    val foundIds = remember(query, list.id) { findInList(state.items, list.id, query).map { it.id } }
    LazyColumn(
        modifier.fillMaxSize().testTag("results"),
        contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (kind != null && forItem == null) {
            // One item for both: with its own key, a match that appears while typing would stay scrolled off the top.
            item(key = "top") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    val found = foundIds.mapNotNull { id -> state.items.firstOrNull { it.id == id } }
                    if (found.isNotEmpty()) InThisList(found, kind, tint, query, onOpen = on::openItem)
                    Row(
                        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("Add as", color = TextSecondary, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 4.dp))
                        kind.states.filter { it.key != STATE_DROPPED }.forEach { itemState ->
                            PickChip(
                                itemState.label,
                                onClick = { on.addAs(list.id, itemState.key) },
                                active = list.newItemState() == itemState.key,
                                modifier = Modifier.testTag("add-as-${itemState.key}"),
                            )
                        }
                    }
                }
            }
        }
        if (searchUi.loading && searchUi.results.isEmpty()) {
            item(key = "loading") { LoadingCard(lines = 2) }
        }
        val file = state.file
        // What "In this list" shows above is not said twice.
        val results = if (kind == null || forItem != null) searchUi.results else searchUi.results.filterNot { findDuplicate(file, list.id, it.title, it.record)?.item?.id in foundIds }
        itemsIndexed(results, key = { index, it -> "${it.record.source}-${it.record.sourceId}-$index" }) { _, hit ->
            val kept = if (forItem == null) findDuplicate(file, list.id, hit.title, hit.record) else null
            val here = kept?.list?.id == list.id
            ResultRow(
                hit = hit,
                tint = tint,
                kept = kept,
                here = here,
                onClick = { if (kept != null && here) on.openItem(kept.item.id) else on.addFound(hit) },
            )
        }
        val finished = !searchUi.loading && searchUi.answered == query
        if (searchUi.error != null) {
            item(key = "error") { Text(searchUi.error, color = HeartStart, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(horizontal = 4.dp)) }
        } else if (finished && searchUi.results.isEmpty()) {
            item(key = "nothing") {
                Text(
                    if (link) "Couldn't read that link." else "Nothing found for “$query”.",
                    color = TextSecondary,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 4.dp),
                )
            }
        }
        if (forItem == null && query.isNotEmpty()) {
            item(key = "no-record") {
                Surface(
                    onClick = { on.addText(query) },
                    shape = RoundedCornerShape(20.dp),
                    color = Color.Transparent,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f)),
                    modifier = Modifier.fillMaxWidth().testTag("add-text"),
                ) {
                    Row(Modifier.heightIn(min = 52.dp).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(Res.drawable.ic_add), contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp))
                        Text(
                            when {
                                link -> "Add just the link"
                                kind == null -> "Add “$query”"
                                else -> "Add “$query” without details"
                            },
                            color = TextSecondary,
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.padding(start = 10.dp),
                        )
                    }
                }
            }
        }
    }
}

/** How many of the list's own matches show before "Show all". */
private const val FOUND_SHOWN = 3

/** "In this list": the items it already has with the words typed, the first few until asked for all. */
@Composable
private fun InThisList(found: List<Item>, kind: ListKind, tint: Color, query: String, onOpen: (String) -> Unit) {
    var all by remember(query) { mutableStateOf(false) }
    val shown = if (all) found else found.take(FOUND_SHOWN)
    val rows = if (shown.size < found.size) shown.size + 1 else shown.size
    Column(Modifier.testTag("in-this-list")) {
        Text("In this list", color = TextSecondary, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(start = 4.dp, bottom = 8.dp))
        shown.forEachIndexed { index, item ->
            GroupSlice(index, rows) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clickable(onClickLabel = "Open") { onOpen(item.id) }
                        .padding(horizontal = 10.dp, vertical = 8.dp)
                        .testTag("found-${item.id}"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Cover(item.record, item.title, tint, RoundedCornerShape(8.dp), Modifier.width(32.dp).aspectRatio(2f / 3f))
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(item.title, color = TextPrimary, style = MaterialTheme.typography.titleSmall)
                        val line = listOfNotNull(kind.itemState(item.status)?.label, item.record?.year?.toString()).joinToString(" · ")
                        if (line.isNotEmpty()) Text(line, color = TextSecondary, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        if (rows > shown.size) {
            GroupSlice(rows - 1, rows) {
                Box(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable(role = Role.Button) { all = true }.testTag("found-all"),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("Show all ${found.size}", color = Accent, style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

/** One result, and where it is already kept: with a tick in this list ([here]), still with a + in another. */
@Composable
private fun ResultRow(hit: Hit, tint: Color, kept: Duplicate?, here: Boolean, onClick: () -> Unit) {
    val record = hit.record
    Surface(onClick = onClick, shape = RoundedCornerShape(20.dp), color = CardColor, modifier = Modifier.fillMaxWidth().testTag("result")) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Cover(record, hit.title, tint, RoundedCornerShape(10.dp), Modifier.width(56.dp).aspectRatio(2f / 3f))
            Column(Modifier.weight(1f).padding(horizontal = 12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(hit.title, color = TextPrimary, style = MaterialTheme.typography.titleSmall)
                val line = listOfNotNull(record.year?.toString(), record.subtitle).joinToString(" · ")
                if (line.isNotEmpty()) {
                    Text(line, color = TextSecondary, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                if (kept != null) {
                    val where = kept.list.listKind?.itemState(kept.item.status)?.label ?: if (kept.item.done) "Done" else null
                    Text(
                        listOfNotNull(if (here) "Already here" else "Also in ${kept.list.name}", where).joinToString(" · "),
                        color = if (here) Accent else TextSecondary,
                        style = MaterialTheme.typography.labelMedium,
                    )
                } else {
                    record.originalTitle?.let {
                        Text(it, color = TextTertiary, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            Box(
                Modifier.size(36.dp).clip(CircleShape).background(if (here) Accent.copy(alpha = 0.16f) else Accent),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    painterResource(if (here) Res.drawable.ic_check else Res.drawable.ic_add),
                    contentDescription = if (here) "Open" else "Add",
                    tint = if (here) Accent else Ink,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}

// ---------------------------------------------------------------- Simple list

/**
 * What is still open, in its order (held, an item is dragged to another place), then "Done"
 * (folded away by a tap).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SimpleList(state: ListsUi, list: UserList, on: ListsActions) {
    // A line just ticked stays a moment, so the tick is seen before it moves down.
    val kept = remember { mutableStateListOf<String>() }
    LingerEffects(kept)
    var showDone by remember { mutableStateOf(true) }
    val done = simpleList(state.items, list.id).second
    // The open ones and those lingering, in the list's order.
    val open = state.items.filter { it.listId == list.id && (!it.done || it.id in kept) }
    val finished = done.filterNot { it.id in kept }
    if (open.isEmpty() && finished.isEmpty()) {
        Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
            EmptyState(
                "Empty list",
                "Type above and press Enter: each line is an item, and the keyboard stays open for the next. A link shows its preview.",
                icon = kindIcon(null),
            )
        }
        return
    }
    val toggle = { item: Item ->
        if (list.canEdit) {
            if (!item.done) kept.add(item.id) else kept.remove(item.id)
        }
        on.toggle(item.id)
    }
    LazyColumn(
        Modifier.fillMaxSize().testTag("simple-list"),
        contentPadding = PaddingValues(top = 12.dp, bottom = 32.dp),
    ) {
        item(key = "open-items") {
            if (!list.canEdit) {
                // Only to see: in its order, nothing to drag.
                Column(Modifier.animateItem()) {
                    open.forEachIndexed { index, item ->
                        GroupSlice(index, open.size) {
                            SimpleRow(item, swatchColor(list.color), false, onOpen = { on.openItem(item.id) }, onToggle = { toggle(item) })
                        }
                    }
                }
                return@item
            }
            ReorderableColumn(
                items = open,
                key = { it.id },
                label = { it.title.ifBlank { "Untitled" } },
                onMove = { from, to -> on.reorder(open[from].id, open[to].id) },
                modifier = Modifier.animateItem(),
                liftedShape = groupShape(0, 1),
            ) { item, lifted, _ ->
                // Lifted, the row is a card of its own.
                val index = open.indexOfFirst { it.id == item.id }
                GroupSlice(if (lifted) 0 else index, if (lifted) 1 else open.size) {
                    SimpleRow(item, swatchColor(list.color), item.id in state.fetching, onOpen = { on.openItem(item.id) }, onToggle = { toggle(item) })
                }
            }
        }
        if (finished.isNotEmpty()) {
            item(key = "done-items") {
                GroupHeader("Done", finished.size, showDone, onToggle = { showDone = !showDone }, modifier = Modifier.padding(top = 12.dp))
            }
            if (showDone) {
                itemsIndexed(finished, key = { _, it -> it.id }) { index, item ->
                    GroupSlice(index, finished.size, Modifier.animateItem()) {
                        SimpleRow(item, swatchColor(list.color), false, onOpen = { on.openItem(item.id) }, onToggle = { toggle(item) })
                    }
                }
            }
        }
    }
}

@Composable
private fun SimpleRow(item: Item, tint: Color, fetching: Boolean, onOpen: () -> Unit, onToggle: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClickLabel = "Open", onClick = onOpen)
            .padding(start = 4.dp, end = 12.dp)
            .testTag("item-${item.id}"),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CheckCircle(item.done, if (item.done) "Untick ${item.title}" else "Tick ${item.title}", onToggle)
        Column(Modifier.weight(1f).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                item.title.ifBlank { "Untitled" },
                color = if (item.done) TextTertiary else TextPrimary,
                style = MaterialTheme.typography.bodyLarge,
                textDecoration = if (item.done) TextDecoration.LineThrough else null,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val url = item.record?.url
            if (url != null) {
                Text(hostOf(url), color = TextTertiary, style = MaterialTheme.typography.labelMedium, maxLines = 1)
            }
        }
        if (fetching) {
            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = TextSecondary)
        } else if (item.record?.image != null) {
            Cover(item.record, item.title, tint, RoundedCornerShape(10.dp), Modifier.size(44.dp), initials = false)
        }
    }
}
