package com.myselfmanager.app.lists

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.myselfmanager.app.lists.resources.Res as ListsRes
import com.myselfmanager.app.lists.resources.ic_album
import com.myselfmanager.app.lists.resources.ic_book
import com.myselfmanager.app.lists.resources.ic_checklist
import com.myselfmanager.app.lists.resources.ic_collections
import com.myselfmanager.app.lists.resources.ic_game
import com.myselfmanager.app.lists.resources.ic_link
import com.myselfmanager.app.lists.resources.ic_movie
import com.myselfmanager.app.lists.resources.ic_sparkle
import com.myselfmanager.app.lists.resources.ic_tv
import com.myselfmanager.app.platform.LocalPlatformContext
import com.myselfmanager.app.platform.PlatformBackHandler
import com.myselfmanager.app.platform.appContext
import com.myselfmanager.app.server.JoinCodeDialog
import com.myselfmanager.app.server.SharePage
import com.myselfmanager.app.resources.Res
import com.myselfmanager.app.resources.ic_check
import com.myselfmanager.app.resources.ic_group
import com.myselfmanager.app.resources.ic_more
import com.myselfmanager.app.resources.ic_tune
import com.myselfmanager.app.ui.theme.AddFab
import com.myselfmanager.app.ui.theme.AppMenu
import com.myselfmanager.app.ui.theme.AppMenuItem
import com.myselfmanager.app.ui.theme.CloseButton
import com.myselfmanager.app.ui.theme.DismissDialog
import com.myselfmanager.app.ui.theme.EmptyState
import com.myselfmanager.app.ui.theme.GlowButton
import com.myselfmanager.app.ui.theme.Ink
import com.myselfmanager.app.ui.theme.PickChip
import com.myselfmanager.app.ui.theme.SWATCHES
import com.myselfmanager.app.ui.theme.Surface as CardColor
import com.myselfmanager.app.ui.theme.SurfaceHigh
import com.myselfmanager.app.ui.theme.SettingsButton
import com.myselfmanager.app.ui.theme.TextPrimary
import com.myselfmanager.app.ui.theme.TextSecondary
import com.myselfmanager.app.ui.theme.TextTertiary
import com.myselfmanager.app.ui.theme.Toast
import com.myselfmanager.app.ui.theme.swatchColor
import org.jetbrains.compose.resources.DrawableResource
import org.jetbrains.compose.resources.painterResource

/** The pink of Lists in More. */
val ListsTint = Color(0xFFF2A0C8)

/** The Lists model: one for the whole app, so More and a share from another app see the same lists. */
@Composable
fun listsModel(): ListsViewModel {
    val context = LocalPlatformContext.current.appContext
    return viewModel { ListsViewModel(context) }
}

/** Lists, as opened from More. [onClose] leaves the section. */
@Composable
fun ListsTab(onClose: (() -> Unit)? = null, onSettings: (() -> Unit)? = null) {
    val model = listsModel()
    val state by model.ui.collectAsStateWithLifecycle()
    val open = state.stack.isNotEmpty() || state.searchUi.query.isNotEmpty() || state.shared != null || state.recordFor != null
    PlatformBackHandler(enabled = open) { model.back() }
    ListsScreen(state = state, on = model, onBack = { model.back() }, onClose = onClose, onSettings = onSettings)
}

/**
 * Every list, with a list or an item open above it. One page is drawn at a time; the ones
 * underneath keep their scroll positions for when they come back.
 */
@Composable
fun ListsScreen(
    state: ListsUi,
    on: ListsActions,
    onBack: () -> Unit,
    onClose: (() -> Unit)? = null,
    onSettings: (() -> Unit)? = null,
) {
    val pages = rememberSaveableStateHolder()
    val open = listOf(START_PAGE) + state.stack.map { it.key }
    var known by remember { mutableStateOf(open) }
    LaunchedEffect(open) {
        (known - open.toSet()).forEach { pages.removeState(it) }
        known = open
    }
    Box(Modifier.fillMaxSize().testTag("lists")) {
        val page = state.page
        pages.SaveableStateProvider(page?.key ?: START_PAGE) {
            when (page) {
                is ListsPage.OpenItem -> {
                    val item = state.items.firstOrNull { it.id == page.id }
                    ItemPage(state, item, state.lists.firstOrNull { it.id == item?.listId }, on, onBack)
                }
                is ListsPage.OpenList -> ListPage(state, state.lists.firstOrNull { it.id == page.id }, on, onBack)
                is ListsPage.Share -> {
                    val list = state.lists.firstOrNull { it.id == page.listId }
                    val spaceId = list?.spaceId
                    if (list == null || spaceId == null) {
                        NotFound("List not found.", onBack)
                    } else {
                        SharePage(
                            ListsModule,
                            spaceId,
                            onClose = onBack,
                            onLeft = { stopped, keepCopy -> on.leftShare(list.id, stopped, keepCopy) },
                            copyLabel = "Keep a copy of the list",
                        )
                    }
                }
                null -> StartPage(state, on, onClose, onSettings)
            }
        }
        state.shared?.let { text -> ShareSheet(state, text, on) }
        if (state.shared == null) {
            Toast(
                state.note,
                onDismiss = on::clearNote,
                autoHideMillis = 3000,
                modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 16.dp),
            )
        }
    }
}

private const val START_PAGE = "start"

fun kindIcon(kind: ListKind?): DrawableResource = when (kind) {
    null -> ListsRes.drawable.ic_checklist
    ListKind.FILMS -> ListsRes.drawable.ic_movie
    ListKind.SERIES -> ListsRes.drawable.ic_tv
    ListKind.ANIME -> ListsRes.drawable.ic_sparkle
    ListKind.BOOKS -> ListsRes.drawable.ic_book
    ListKind.GAMES -> ListsRes.drawable.ic_game
    ListKind.MUSIC -> ListsRes.drawable.ic_album
    ListKind.OTHER -> ListsRes.drawable.ic_link
}

/** The list's coloured square with the icon of its kind. */
@Composable
internal fun ListTile(list: UserList, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    Box(
        modifier.size(size).clip(RoundedCornerShape(size * 0.3f)).background(swatchColor(list.color)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(kindIcon(list.listKind)), contentDescription = null, tint = Ink, modifier = Modifier.size(size * 0.5f))
    }
}

@Composable
private fun StartPage(state: ListsUi, on: ListsActions, onClose: (() -> Unit)?, onSettings: (() -> Unit)?) {
    var creating by remember { mutableStateOf(false) }
    var sources by remember { mutableStateOf(false) }
    var joining by remember { mutableStateOf(false) }
    var menu by remember { mutableStateOf(false) }
    Column(Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Lists", color = TextPrimary, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
            Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.size(48.dp)) {
                    Icon(painterResource(Res.drawable.ic_more), contentDescription = "List options", tint = TextPrimary)
                }
                AppMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    AppMenuItem(
                        "Search sources",
                        icon = Res.drawable.ic_tune,
                        detail = if (state.tmdb) "Films and series from TMDB" else "Public sites, no account",
                        onClick = {
                            menu = false
                            sources = true
                        },
                    )
                    AppMenuItem(
                        "Join a shared list",
                        icon = Res.drawable.ic_group,
                        detail = "With the link or code you were sent",
                        onClick = {
                            menu = false
                            joining = true
                        },
                    )
                }
            }
            if (onSettings != null) SettingsButton(onClick = onSettings, contentDescription = "Lists settings")
            if (onClose != null) CloseButton(onClick = onClose)
        }
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (state.lists.isEmpty()) {
                Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center) {
                    EmptyState(
                        "No lists yet",
                        "A simple list to tick off, or a collection of films, series, anime, books, games or albums: " +
                            "type the name and the cover, year and synopsis come by themselves.",
                        icon = ListsRes.drawable.ic_collections,
                        action = "New list",
                        onAction = { creating = true },
                    )
                }
            } else {
                LazyVerticalStaggeredGrid(
                    columns = StaggeredGridCells.Fixed(2),
                    modifier = Modifier.fillMaxSize().testTag("lists-grid"),
                    contentPadding = PaddingValues(top = 12.dp, bottom = 96.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalItemSpacing = 10.dp,
                ) {
                    items(state.lists, key = { it.id }) { list ->
                        ListCard(list, state.items, onClick = { on.open(list.id) })
                    }
                }
                AddFab(
                    label = "New list",
                    onClick = { creating = true },
                    modifier = Modifier.align(Alignment.BottomEnd).padding(bottom = 16.dp).testTag("new-list"),
                )
            }
        }
    }
    if (creating) {
        NewListSheet(
            colorHint = state.lists.size,
            onDismiss = { creating = false },
            onCreate = { name, kind, color ->
                creating = false
                on.createList(name, kind, color)
            },
        )
    }
    if (sources) SourcesDialog(state.tmdb, on, onDismiss = { sources = false })
    if (joining) JoinCodeDialog(ListsModule, onDismiss = { joining = false })
}

/** One list on the start page: a collection shows its latest covers; a simple list its first open items. */
@Composable
private fun ListCard(list: UserList, items: List<Item>, onClick: () -> Unit) {
    val color = swatchColor(list.color)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(24.dp),
        color = CardColor,
        border = BorderStroke(1.dp, color.copy(alpha = 0.22f)),
        modifier = Modifier.fillMaxWidth().testTag("list-${list.id}"),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ListTile(list, size = 28.dp)
                Text(
                    list.name,
                    color = TextPrimary,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.padding(start = 10.dp).weight(1f),
                )
                if (list.shared) {
                    Icon(
                        painterResource(Res.drawable.ic_group),
                        contentDescription = "Shared",
                        tint = TextTertiary,
                        modifier = Modifier.padding(start = 6.dp).size(16.dp),
                    )
                }
            }
            if (list.listKind != null) {
                val latest = collection(items, list.copy(sort = null), null).take(3)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    repeat(3) { index ->
                        val item = latest.getOrNull(index)
                        if (item != null) {
                            Cover(item.record, item.title, color, RoundedCornerShape(10.dp), Modifier.weight(1f).aspectRatio(2f / 3f))
                        } else {
                            Box(
                                Modifier.weight(1f).aspectRatio(2f / 3f).clip(RoundedCornerShape(10.dp)).background(SurfaceHigh.copy(alpha = 0.6f)),
                            )
                        }
                    }
                }
            } else {
                val (open, done) = simpleList(items, list.id)
                if (open.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        open.take(6).forEach { item ->
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(14.dp).clip(CircleShape).border(1.5.dp, TextTertiary, CircleShape))
                                Text(
                                    item.title,
                                    color = TextSecondary,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(start = 8.dp),
                                )
                            }
                        }
                        if (open.size > 6) Text("+ ${open.size - 6}", color = TextTertiary, style = MaterialTheme.typography.labelMedium)
                    }
                }
                if (done.isNotEmpty()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(Res.drawable.ic_check), contentDescription = null, tint = TextTertiary, modifier = Modifier.size(14.dp))
                        Text("${done.size} done", color = TextTertiary, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(start = 6.dp))
                    }
                }
            }
            if (list.listKind != null || items.none { it.listId == list.id }) {
                Text(listSummary(list, items), color = TextSecondary, style = MaterialTheme.typography.bodySmall, maxLines = 2)
            }
        }
    }
}

/** "New list": its name, a simple list or a collection kind, and its colour. Drawn in the screen, over the lists. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NewListSheet(colorHint: Int, onDismiss: () -> Unit, onCreate: (String, ListKind?, Int) -> Unit) {
    var name by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf<ListKind?>(ListKind.FILMS) }
    var color by remember { mutableStateOf(colorHint) }
    BottomSheet(onDismiss, Modifier.testTag("new-list-sheet")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("New list", color = TextPrimary, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            CloseButton(onClick = onDismiss)
        }
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            placeholder = { Text(kind?.label ?: "Shopping, ideas, packing list…") },
            singleLine = true,
            shape = RoundedCornerShape(20.dp),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth().testTag("new-list-name"),
        )
        Text("What it holds", color = TextSecondary, style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PickChip("Simple list", onClick = { kind = null }, active = kind == null, icon = kindIcon(null), modifier = Modifier.testTag("kind-simple"))
            ListKind.entries.forEach { option ->
                PickChip(option.label, onClick = { kind = option }, active = kind == option, icon = kindIcon(option), modifier = Modifier.testTag("kind-${option.key}"))
            }
        }
        Text(
            kind?.about ?: "To tick off: type and press Enter. A link shows its preview.",
            color = TextSecondary,
            style = MaterialTheme.typography.bodySmall,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            SWATCHES.forEachIndexed { index, swatch ->
                val on = index == color.mod(SWATCHES.size)
                Box(
                    Modifier
                        .size(32.dp)
                        .clip(CircleShape)
                        .then(if (on) Modifier.border(2.dp, TextPrimary, CircleShape) else Modifier)
                        .padding(4.dp)
                        .clip(CircleShape)
                        .background(swatch)
                        .toggleable(value = on, role = Role.RadioButton, onValueChange = { color = index })
                        .semantics { contentDescription = "Colour ${index + 1}" },
                )
            }
        }
        GlowButton(
            onClick = { onCreate(name, kind, color) },
            modifier = Modifier.fillMaxWidth().height(52.dp).testTag("new-list-create"),
        ) {
            Text("Create list", style = MaterialTheme.typography.titleMedium)
        }
    }
}

/**
 * Something shared from another app: which list it goes into. Lists of the kind the link looks like
 * come first; a new list of that kind is offered too.
 */
@Composable
private fun ShareSheet(state: ListsUi, text: String, on: ListsActions) {
    val url = firstUrl(text)
    val guess = url?.let { kindOfLink(it) }
    val ordered = state.lists.filter { it.canEdit }.sortedByDescending { guess != null && it.listKind == guess }
    BottomSheet(on::dismissShared, Modifier.testTag("share-sheet")) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("Save to…", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                Text(
                    url?.let { hostOf(it) } ?: text,
                    color = TextSecondary,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            CloseButton(onClick = on::dismissShared)
        }
        Column(
            Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ordered.forEach { list ->
                ChoiceRow(
                    title = list.name,
                    detail = listSummary(list, state.items),
                    leading = { ListTile(list, size = 36.dp) },
                    onClick = { on.shareTo(list.id) },
                    modifier = Modifier.testTag("share-${list.id}"),
                )
            }
            if (guess != null && state.lists.none { it.listKind == guess }) {
                ChoiceRow(
                    title = "New list of ${guess.label.lowercase()}",
                    detail = guess.about,
                    leading = { NewTile(guess) },
                    onClick = { on.shareToNew(guess) },
                )
            }
            ChoiceRow(
                title = "New simple list",
                detail = "To tick off, with the link's preview",
                leading = { NewTile(null) },
                onClick = { on.shareToNew(null) },
            )
        }
    }
}

@Composable
private fun NewTile(kind: ListKind?) {
    Box(
        Modifier.size(36.dp).clip(RoundedCornerShape(11.dp)).border(1.dp, TextTertiary, RoundedCornerShape(11.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(painterResource(kindIcon(kind)), contentDescription = null, tint = TextSecondary, modifier = Modifier.size(18.dp))
    }
}

@Composable
internal fun ChoiceRow(
    title: String,
    detail: String?,
    leading: @Composable () -> Unit,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(onClick = onClick, shape = RoundedCornerShape(20.dp), color = CardColor, modifier = modifier.fillMaxWidth()) {
        Row(
            Modifier.heightIn(min = 60.dp).padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            leading()
            Column(Modifier.weight(1f)) {
                Text(title, color = TextPrimary, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (detail != null) {
                    Text(detail, color = TextSecondary, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
    }
}

/** The sites searched, and the optional TMDB key. */
@Composable
private fun SourcesDialog(tmdb: Boolean, on: ListsActions, onDismiss: () -> Unit) {
    var key by remember { mutableStateOf("") }
    DismissDialog(
        onDismiss = onDismiss,
        title = "Search sources",
        confirm = {
            TextButton(
                onClick = {
                    on.setTmdbKey(key)
                    onDismiss()
                },
                enabled = key.isNotBlank(),
            ) { Text("Save") }
        },
        dismiss = {
            if (tmdb) {
                TextButton(onClick = {
                    on.setTmdbKey(null)
                    onDismiss()
                }) { Text("Remove the key") }
            } else {
                TextButton(onClick = onDismiss) { Text("Close") }
            }
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                "No account needed: anime from AniList, series from TVmaze, films, games and the rest from Wikipedia, " +
                    "games also from Steam, books from Open Library and albums from Deezer. A link from any other site " +
                    "shows a preview of the page.",
                color = TextSecondary,
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                if (tmdb) {
                    "You have a TMDB key: films and series come from there."
                } else {
                    "With a TMDB key (free at themoviedb.org, Settings → API), films and series come from there instead."
                },
                color = TextSecondary,
                style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedTextField(
                value = key,
                onValueChange = { key = it.trim() },
                label = { Text(if (tmdb) "Another TMDB key" else "TMDB key") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("tmdb-key"),
            )
        }
    }
}

/** A sheet over the page, from the bottom, above the keyboard. A tap outside closes it. */
@Composable
internal fun BottomSheet(onDismiss: () -> Unit, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize()) {
        Box(
            Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.6f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClickLabel = "Close",
                    onClick = onDismiss,
                ),
        )
        Surface(
            shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
            color = SurfaceHigh,
            modifier = modifier.align(Alignment.BottomCenter).fillMaxWidth(),
        ) {
            Column(
                Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) { content() }
        }
    }
}
