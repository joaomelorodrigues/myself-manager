package com.myselfmanager.app.network

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.myselfmanager.app.export.LisbonTime
import com.myselfmanager.app.network.resources.Res
import com.myselfmanager.app.network.resources.ic_network
import com.myselfmanager.app.platform.LocalPlatformContext
import com.myselfmanager.app.platform.PlatformBackHandler
import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.platform.isoDateOrNull
import com.myselfmanager.app.platform.openUri
import com.myselfmanager.app.platform.uriEncode
import com.myselfmanager.app.resources.Res as CoreRes
import com.myselfmanager.app.resources.ic_add
import com.myselfmanager.app.resources.ic_check
import com.myselfmanager.app.resources.ic_delete
import com.myselfmanager.app.resources.ic_edit
import com.myselfmanager.app.resources.ic_event
import com.myselfmanager.app.resources.ic_group
import com.myselfmanager.app.resources.ic_more
import com.myselfmanager.app.ui.shortDate
import com.myselfmanager.app.ui.theme.Accent
import com.myselfmanager.app.ui.theme.AccentSoft
import com.myselfmanager.app.ui.theme.AddFab
import com.myselfmanager.app.ui.theme.AppCard
import com.myselfmanager.app.ui.theme.AppMenu
import com.myselfmanager.app.ui.theme.AppMenuItem
import com.myselfmanager.app.ui.theme.CardShape
import com.myselfmanager.app.ui.theme.CloseButton
import com.myselfmanager.app.ui.theme.DateDialog
import com.myselfmanager.app.ui.theme.DeleteDialog
import com.myselfmanager.app.ui.theme.FoldRow
import com.myselfmanager.app.ui.theme.GlowButton
import com.myselfmanager.app.ui.theme.Muted
import com.myselfmanager.app.ui.theme.PickChip
import com.myselfmanager.app.ui.theme.SectionLabel
import com.myselfmanager.app.ui.theme.TextPrimary
import com.myselfmanager.app.ui.theme.TextSecondary
import kotlinx.datetime.LocalDate
import org.jetbrains.compose.resources.painterResource

@Composable
fun NetworkTab(onClose: (() -> Unit)? = null) {
    val model = networkModel()
    val state by model.ui.collectAsStateWithLifecycle()
    val today = LisbonTime.today()
    androidx.compose.runtime.LaunchedEffect(Unit) { model.reload() }
    PlatformBackHandler(enabled = state.page != "list" || state.confirmDelete) {
        if (state.confirmDelete) model.cancelDelete() else model.back()
    }
    NetworkScreen(
        state = state,
        onQuery = model::search,
        onOpen = model::open,
        onAdd = model::add,
        onEdit = model::editCurrent,
        onDraft = model::draft,
        onSave = model::save,
        onAskDelete = model::askDelete,
        onConfirmDelete = model::confirmDelete,
        onCancelDelete = model::cancelDelete,
        onBack = model::back,
        onMode = model::mode,
        onClose = onClose,
        onOpenImport = model::openImport,
        onContactsAccess = model::loadContacts,
        onImportQuery = model::importQuery,
        onWhatsOnly = model::whatsOnly,
        onToggleContact = model::toggleContact,
        onToggleAllContacts = model::toggleAll,
        onImport = model::importSelected,
        onClearNote = model::clearNote,
        onContacted = { id -> model.markContacted(id, today) },
        today = today,
    )
}

@Composable
fun NetworkScreen(
    state: NetworkUi,
    onQuery: (String) -> Unit,
    onOpen: (String) -> Unit,
    onAdd: () -> Unit,
    onEdit: () -> Unit,
    onDraft: (PersonDraft) -> Unit,
    onSave: () -> Unit,
    onAskDelete: () -> Unit,
    onConfirmDelete: () -> Unit,
    onCancelDelete: () -> Unit,
    onBack: () -> Unit,
    onMode: (String) -> Unit,
    onClose: (() -> Unit)? = null,
    onOpenImport: () -> Unit = {},
    onContactsAccess: (Boolean) -> Unit = {},
    onImportQuery: (String) -> Unit = {},
    onWhatsOnly: (Boolean) -> Unit = {},
    onToggleContact: (String) -> Unit = {},
    onToggleAllContacts: (List<PhoneContact>) -> Unit = {},
    onImport: () -> Unit = {},
    onClearNote: () -> Unit = {},
    onContacted: (String) -> Unit = {},
    today: LocalDate = LisbonTime.today(),
) {
    when (state.page) {
        "import" -> ContactImportScreen(
            state = state.import,
            people = state.people,
            onAccess = onContactsAccess,
            onQuery = onImportQuery,
            onWhatsOnly = onWhatsOnly,
            onToggle = onToggleContact,
            onToggleAll = onToggleAllContacts,
            onImport = onImport,
            onBack = onBack,
        )
        "edit" -> PersonForm(state.draft, state.nameError, today, onDraft, onSave, onBack)
        "person" -> PersonDetail(
            person = state.people.firstOrNull { it.id == state.personId },
            today = today,
            confirmDelete = state.confirmDelete,
            onContacted = onContacted,
            onBack = onBack,
            onEdit = onEdit,
            onAskDelete = onAskDelete,
            onConfirmDelete = onConfirmDelete,
            onCancelDelete = onCancelDelete,
        )
        else -> Box(Modifier.fillMaxSize()) {
            PersonList(state.people, state.query, state.mode, today, onQuery, onOpen, onAdd, onMode, onClose, onOpenImport)
            com.myselfmanager.app.ui.theme.Toast(
                state.note,
                onDismiss = onClearNote,
                modifier = Modifier.align(Alignment.BottomCenter).padding(start = 16.dp, end = 16.dp, bottom = 88.dp),
            )
        }
    }
}

@Composable
private fun PersonList(
    people: List<Person>,
    query: String,
    mode: String,
    today: LocalDate,
    onQuery: (String) -> Unit,
    onOpen: (String) -> Unit,
    onAdd: () -> Unit,
    onMode: (String) -> Unit,
    onClose: (() -> Unit)?,
    onOpenImport: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 8.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Network", color = TextPrimary, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
            Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.size(48.dp)) {
                    Icon(painterResource(CoreRes.drawable.ic_more), contentDescription = "Network options", tint = TextPrimary)
                }
                AppMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    AppMenuItem("Import from contacts", icon = CoreRes.drawable.ic_group, onClick = {
                        menu = false
                        onOpenImport()
                    })
                }
            }
            if (onClose != null) CloseButton(onClick = onClose)
        }
        if (people.isEmpty()) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                com.myselfmanager.app.ui.theme.EmptyState(
                    "No one here yet",
                    "Keep track of who you know, how you met and when you last talked. It stays on this phone.",
                    icon = Res.drawable.ic_network,
                    action = "Import from contacts",
                    onAction = onOpenImport,
                )
                TextButton(onClick = onAdd, modifier = Modifier.height(48.dp)) { Text("Add person") }
            }
            return@Column
        }
        com.myselfmanager.app.ui.theme.SegmentedTabs(
            items = listOf("List", "Map"),
            selected = if (mode == "map") 1 else 0,
            onSelect = { onMode(if (it == 1) "map" else "list") },
        )
        Box(Modifier.weight(1f).fillMaxWidth()) {
            if (mode == "map") NetworkMap(people, onOpen) else People(people, query, today, onQuery, onOpen)
            AddFab("Add person", onAdd, Modifier.align(Alignment.BottomEnd).padding(bottom = 16.dp))
        }
    }
}

/** The search and who it finds: those to get back in touch with first, then the others by name. */
@Composable
private fun People(people: List<Person>, query: String, today: LocalDate, onQuery: (String) -> Unit, onOpen: (String) -> Unit) {
    val (due, others) = splitDue(people.filter { matchesQuery(it, query) }, today)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        OutlinedTextField(
            value = query,
            onValueChange = onQuery,
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            shape = RoundedCornerShape(24.dp),
            label = { Text("Search") },
            trailingIcon = if (query.isNotEmpty()) {
                { CloseButton(onClick = { onQuery("") }) }
            } else {
                null
            },
        )
        Column(
            // Room at the end for the last person to clear the add button.
            Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(bottom = 88.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (due.isEmpty() && others.isEmpty()) {
                com.myselfmanager.app.ui.theme.EmptyState("No one found", "Try another name, company or tag.")
            }
            if (due.isNotEmpty()) {
                SectionLabel("Get back in touch")
                due.forEach { PersonRow(it, today, onOpen) }
                if (others.isNotEmpty()) SectionLabel("Everyone else")
            }
            others.forEach { PersonRow(it, today, onOpen) }
        }
    }
}

@Composable
private fun PersonRow(person: Person, today: LocalDate, onOpen: (String) -> Unit) {
    AppCard(onClick = { onOpen(person.id) }, modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Avatar(person.name)
            Column(Modifier.weight(1f)) {
                Text(person.name, color = TextPrimary, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val subtitle = person.subtitle()
                if (subtitle.isNotBlank()) Text(subtitle, color = TextSecondary, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            isoDateOrNull(person.lastContact)?.let {
                Text(contactLabel(it, today), color = Muted, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PersonDetail(
    person: Person?,
    today: LocalDate,
    confirmDelete: Boolean,
    onContacted: (String) -> Unit,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onAskDelete: () -> Unit,
    onConfirmDelete: () -> Unit,
    onCancelDelete: () -> Unit,
) {
    val context = LocalPlatformContext.current
    if (person == null) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Person not found.", color = TextPrimary, modifier = Modifier.weight(1f))
            CloseButton(onClick = onBack)
        }
        return
    }
    val lastContact = isoDateOrNull(person.lastContact)
    var menu by remember { mutableStateOf(false) }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            IconButton(onClick = onEdit, modifier = Modifier.size(48.dp)) {
                Icon(painterResource(CoreRes.drawable.ic_edit), contentDescription = "Edit person", tint = TextPrimary)
            }
            Box {
                IconButton(onClick = { menu = true }, modifier = Modifier.size(48.dp)) {
                    Icon(painterResource(CoreRes.drawable.ic_more), contentDescription = "Person options", tint = TextPrimary)
                }
                AppMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    AppMenuItem("Delete person", icon = CoreRes.drawable.ic_delete, destructive = true, onClick = {
                        menu = false
                        onAskDelete()
                    })
                }
            }
            CloseButton(onClick = onBack)
        }
        AppCard(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Avatar(person.name)
                Column(Modifier.weight(1f)) {
                    Text(person.name, color = TextPrimary, style = MaterialTheme.typography.headlineSmall)
                    if (person.role.isNotBlank()) Text(person.role, color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
                }
            }
            if (person.phone.isBlank() && person.email.isBlank()) {
                PickChip("Add phone", onEdit, icon = CoreRes.drawable.ic_add)
            } else {
                // A long press selects the number or the address, to copy it.
                SelectionContainer {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        listOf(person.phone, person.email).filter { it.isNotBlank() }.forEach {
                            Text(it, color = TextSecondary, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                Row(Modifier.padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (person.phone.isNotBlank()) ContactButton("Call", Modifier.weight(1f)) { dial(context, person.phone) }
                    whatsAppNumber(person.phone)?.let { number ->
                        ContactButton("WhatsApp", Modifier.weight(1f)) { openUri(context, "https://wa.me/$number") }
                    }
                    if (person.email.isNotBlank()) ContactButton("Email", Modifier.weight(1f)) { mail(context, person.email) }
                }
            }
        }
        TalkedToday(done = lastContact == today) { onContacted(person.id) }
        val talkedBefore = lastContact?.takeIf { it != today }
        if (talkedBefore != null || person.met.isNotBlank() || person.tags.isNotEmpty() || person.notes.isNotBlank()) {
            AppCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    talkedBefore?.let { date ->
                        Field("Last contact", listOf(contactLabel(date, today), shortDate(date)).distinct().joinToString(" · "))
                    }
                    if (person.met.isNotBlank()) Field("How we met", person.met)
                    if (person.tags.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Tags", color = Muted, style = MaterialTheme.typography.labelMedium)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                person.tags.forEach { tag ->
                                    com.myselfmanager.app.ui.theme.AccentChip(tag, com.myselfmanager.app.ui.theme.SurfaceHigh)
                                }
                            }
                        }
                    }
                    if (person.notes.isNotBlank()) Field("Notes", person.notes)
                }
            }
        }
    }
    if (confirmDelete) {
        DeleteDialog(
            title = "Delete this person?",
            body = "Their name and notes are removed from this phone.",
            onDismiss = onCancelDelete,
            onConfirm = onConfirmDelete,
        )
    }
}

/** Marks today as the last contact; once it is, the same words with a tick. */
@Composable
private fun TalkedToday(done: Boolean, onClick: () -> Unit) {
    if (!done) {
        GlowButton(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
            Text("Talked today", style = MaterialTheme.typography.titleMedium)
        }
        return
    }
    Row(
        Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(28.dp))
            .background(Accent.copy(alpha = 0.16f))
            .semantics(mergeDescendants = true) { stateDescription = "Done" },
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(painterResource(CoreRes.drawable.ic_check), contentDescription = null, tint = Accent, modifier = Modifier.size(20.dp))
        Text("Talked today", color = Accent, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun PersonForm(
    draft: PersonDraft,
    nameError: Boolean,
    today: LocalDate,
    onDraft: (PersonDraft) -> Unit,
    onSave: () -> Unit,
    onBack: () -> Unit,
) {
    val picked = isoDateOrNull(draft.lastContact)
    var picking by remember { mutableStateOf(false) }
    var more by rememberSaveable { mutableStateOf(draft.hasMore()) }
    if (picking) {
        DateDialog(
            initial = picked ?: today,
            title = "Last contact",
            onPick = { onDraft(draft.copy(lastContact = it.toString())) },
            onDismiss = { picking = false },
            latest = today,
            onClear = if (picked != null) ({ onDraft(draft.copy(lastContact = null)) }) else null,
        )
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (draft.id == null) "New person" else "Edit person",
                color = TextPrimary,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.weight(1f),
            )
            CloseButton(onClick = onBack)
        }
        FieldInput("Name", draft.name, nameError) { onDraft(draft.copy(name = it)) }
        if (nameError) Text("A name is required.", color = com.myselfmanager.app.ui.theme.HeartStart, style = MaterialTheme.typography.bodySmall)
        FieldInput("Phone", draft.phone, keyboard = KeyboardType.Phone) { onDraft(draft.copy(phone = it)) }
        FoldRow("More details", more, { more = !more })
        if (more) {
            FieldInput("Company or role", draft.role) { onDraft(draft.copy(role = it)) }
            FieldInput("Email", draft.email, keyboard = KeyboardType.Email) { onDraft(draft.copy(email = it)) }
            FieldInput("How we met", draft.met) { onDraft(draft.copy(met = it)) }
            FieldInput("Tags, separated by commas", draft.tags) { onDraft(draft.copy(tags = it)) }
            PickChip(
                picked?.let { "Last contact · ${shortDate(it)}" } ?: "Last contact",
                onClick = { picking = true },
                active = picked != null,
                icon = CoreRes.drawable.ic_event,
            )
            OutlinedTextField(
                value = draft.notes,
                onValueChange = { onDraft(draft.copy(notes = it)) },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Notes") },
                minLines = 3,
                // The corners of the one-line fields; the default shape rounds a tall field into a pill.
                shape = CardShape,
            )
        }
        GlowButton(onClick = onSave, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Text("Save", style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun Field(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, color = Muted, style = MaterialTheme.typography.labelMedium)
        Text(value, color = TextPrimary, style = MaterialTheme.typography.bodyLarge)
    }
}

@Composable
private fun FieldInput(
    label: String,
    value: String,
    error: Boolean = false,
    keyboard: KeyboardType = KeyboardType.Text,
    onChange: (String) -> Unit,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        isError = error,
        label = { Text(label) },
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
    )
}

private fun dial(context: PlatformContext, phone: String) {
    openUri(context, "tel:${uriEncode(phone)}")
}

private fun mail(context: PlatformContext, email: String) {
    openUri(context, "mailto:${uriEncode(email)}")
}

@Composable
private fun Avatar(name: String) {
    val initials = name.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }
    Box(
        Modifier
            .size(44.dp)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(AccentSoft.copy(alpha = 0.2f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(initials.ifBlank { "?" }, color = AccentSoft, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun ContactButton(label: String, modifier: Modifier, onClick: () -> Unit) {
    androidx.compose.material3.Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = com.myselfmanager.app.ui.theme.SurfaceHigh,
        modifier = modifier.height(48.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(label, color = TextPrimary, style = MaterialTheme.typography.labelLarge)
        }
    }
}
