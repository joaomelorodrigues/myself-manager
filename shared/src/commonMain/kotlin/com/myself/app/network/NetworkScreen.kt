package com.myself.app.network

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.background
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.myself.app.platform.LocalPlatformContext
import com.myself.app.platform.PlatformBackHandler
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.appContext
import com.myself.app.platform.epochDayToDate
import com.myself.app.platform.localDateNow
import com.myself.app.platform.openUri
import com.myself.app.platform.toEpochDay
import com.myself.app.platform.uriEncode
import com.myself.app.resources.Res
import com.myself.app.resources.ic_network
import com.myself.app.ui.ptShortDate
import com.myself.app.ui.theme.AppCard
import com.myself.app.ui.theme.CloseButton
import com.myself.app.ui.theme.DismissDialog
import com.myself.app.ui.theme.GlowButton
import com.myself.app.ui.theme.Muted
import com.myself.app.ui.theme.TextPrimary
import com.myself.app.ui.theme.TextSecondary
import com.myself.app.ui.theme.Violet
import kotlinx.datetime.LocalDate

@Composable
fun NetworkTab(onClose: (() -> Unit)? = null, openPersonId: String? = null) {
    val context = LocalPlatformContext.current.appContext
    val model: NetworkViewModel = viewModel { NetworkViewModel(context) }
    val state by model.ui.collectAsStateWithLifecycle()
    androidx.compose.runtime.LaunchedEffect(openPersonId) {
        model.reload()
        if (openPersonId != null) model.open(openPersonId)
    }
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
        "edit" -> PersonForm(state.draft, state.nameError, onDraft, onSave, onBack)
        "person" -> PersonDetail(
            person = state.people.firstOrNull { it.id == state.personId },
            confirmDelete = state.confirmDelete,
            onBack = onBack,
            onEdit = onEdit,
            onAskDelete = onAskDelete,
            onConfirmDelete = onConfirmDelete,
            onCancelDelete = onCancelDelete,
        )
        else -> Box(Modifier.fillMaxSize()) {
            PersonList(state.people, state.query, state.mode, onQuery, onOpen, onAdd, onMode, onClose, onOpenImport)
            com.myself.app.ui.theme.Toast(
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
    onQuery: (String) -> Unit,
    onOpen: (String) -> Unit,
    onAdd: () -> Unit,
    onMode: (String) -> Unit,
    onClose: (() -> Unit)? = null,
    onOpenImport: () -> Unit = {},
) {
    val shown = sortPeople(people.filter { matchesQuery(it, query) })
    Column(
        Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Rede", color = TextPrimary, style = MaterialTheme.typography.headlineMedium, modifier = Modifier.weight(1f))
            if (onClose != null) CloseButton(onClick = onClose)
        }
        com.myself.app.ui.theme.SegmentedTabs(
            items = listOf("Lista", "Mapa"),
            selected = if (mode == "map") 1 else 0,
            onSelect = { onMode(if (it == 1) "map" else "list") },
            accent = Violet,
        )
        if (people.isEmpty()) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                com.myself.app.ui.theme.EmptyState(
                    "Ainda não há ninguém",
                    "Guarda quem conheces, como se conheceram e quando falaram pela última vez. Fica só neste telemóvel.",
                    icon = Res.drawable.ic_network,
                    action = "Importar dos contactos",
                    onAction = onOpenImport,
                )
            }
        } else if (mode == "map") {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                NetworkMap(people, onOpen, Modifier.weight(1f))
            }
        } else {
            OutlinedTextField(
                value = query,
                onValueChange = onQuery,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                shape = RoundedCornerShape(24.dp),
                label = { Text("Procurar") },
                trailingIcon = if (query.isNotEmpty()) {
                    { CloseButton(onClick = { onQuery("") }) }
                } else {
                    null
                },
            )
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (shown.isEmpty()) {
                    com.myself.app.ui.theme.EmptyState("Ninguém encontrado", "Experimenta outro nome, empresa ou etiqueta.")
                }
                shown.forEach { person ->
                    AppCard(onClick = { onOpen(person.id) }, accent = Violet, modifier = Modifier.fillMaxWidth()) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                            Avatar(person.name)
                            Column(Modifier.weight(1f)) {
                                Text(person.name, color = TextPrimary, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val subtitle = person.subtitle()
                                if (subtitle.isNotBlank()) Text(subtitle, color = TextSecondary, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            contactDate(person.lastContact)?.let {
                                Text(ptShortDate(it), color = Muted, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            androidx.compose.material3.OutlinedButton(
                onClick = onOpenImport,
                modifier = Modifier.weight(1f).height(52.dp),
                shape = RoundedCornerShape(50),
            ) {
                Text("Importar", color = Violet, style = MaterialTheme.typography.titleMedium)
            }
            GlowButton(onClick = onAdd, modifier = Modifier.weight(1f).height(52.dp)) {
                Text("Adicionar", style = MaterialTheme.typography.titleMedium)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PersonDetail(
    person: Person?,
    confirmDelete: Boolean,
    onBack: () -> Unit,
    onEdit: () -> Unit,
    onAskDelete: () -> Unit,
    onConfirmDelete: () -> Unit,
    onCancelDelete: () -> Unit,
) {
    val context = LocalPlatformContext.current
    if (person == null) {
        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Pessoa não encontrada.", color = TextPrimary, modifier = Modifier.weight(1f))
            CloseButton(onClick = onBack)
        }
        return
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            CloseButton(onClick = onBack)
        }
        com.myself.app.ui.theme.AccentCard(color = Violet, modifier = Modifier.fillMaxWidth()) {
            Avatar(person.name, onAccent = true)
            Text(person.name, style = MaterialTheme.typography.headlineSmall)
            if (person.role.isNotBlank()) Text(person.role, style = MaterialTheme.typography.bodyMedium)
            if (person.phone.isNotBlank() || person.email.isNotBlank()) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (person.phone.isNotBlank()) ContactButton("Ligar", Modifier.weight(1f)) { dial(context, person.phone) }
                    whatsAppNumber(person.phone)?.let { number ->
                        ContactButton("WhatsApp", Modifier.weight(1f)) { openUri(context, "https://wa.me/$number") }
                    }
                    if (person.email.isNotBlank()) ContactButton("Email", Modifier.weight(1f)) { mail(context, person.email) }
                }
            }
        }
        if (person.phone.isNotBlank()) Field("Telefone", person.phone)
        if (person.email.isNotBlank()) Field("Email", person.email)
        if (person.met.isNotBlank()) Field("Como nos conhecemos", person.met)
        contactDate(person.lastContact)?.let { date -> Field("Último contacto", ptShortDate(date)) }
        if (person.tags.isNotEmpty()) {
            Text("Etiquetas", color = Muted, style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                person.tags.forEach { tag ->
                    com.myself.app.ui.theme.AccentChip(tag, com.myself.app.ui.theme.SurfaceHigh)
                }
            }
        }
        if (person.notes.isNotBlank()) Field("Notas", person.notes)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            androidx.compose.material3.OutlinedButton(onClick = onEdit, modifier = Modifier.weight(1f).height(48.dp)) { Text("Editar") }
            TextButton(onClick = onAskDelete, modifier = Modifier.weight(1f).height(48.dp)) { Text("Apagar", color = com.myself.app.ui.theme.HeartStart) }
        }
    }
    if (confirmDelete) {
        DismissDialog(
            onDismiss = onCancelDelete,
            title = "Apagar esta pessoa?",
            confirm = { TextButton(onClick = onConfirmDelete) { Text("Sim, apagar") } },
            dismiss = { TextButton(onClick = onCancelDelete) { Text("Cancelar") } },
        ) { Text("O nome e as notas saem deste telemóvel.", color = TextSecondary) }
    }
}

@Composable
private fun PersonForm(
    draft: PersonDraft,
    nameError: Boolean,
    onDraft: (PersonDraft) -> Unit,
    onSave: () -> Unit,
    onBack: () -> Unit,
) {
    val picked = contactDate(draft.lastContact)
    var picking by remember { mutableStateOf(false) }
    if (picking) {
        ContactDatePicker(
            start = picked ?: localDateNow(),
            onPick = { onDraft(draft.copy(lastContact = it.toString())) },
            onDismiss = { picking = false },
        )
    }
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (draft.id == null) "Nova pessoa" else "Editar",
                color = TextPrimary,
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.weight(1f),
            )
            CloseButton(onClick = onBack)
        }
        FieldInput("Nome", draft.name, nameError) { onDraft(draft.copy(name = it)) }
        if (nameError) Text("O nome é obrigatório.", color = com.myself.app.ui.theme.HeartStart, style = MaterialTheme.typography.bodySmall)
        FieldInput("Empresa ou cargo", draft.role) { onDraft(draft.copy(role = it)) }
        FieldInput("Telefone", draft.phone, keyboard = KeyboardType.Phone) { onDraft(draft.copy(phone = it)) }
        FieldInput("Email", draft.email, keyboard = KeyboardType.Email) { onDraft(draft.copy(email = it)) }
        FieldInput("Como nos conhecemos", draft.met) { onDraft(draft.copy(met = it)) }
        FieldInput("Etiquetas", draft.tags) { onDraft(draft.copy(tags = it)) }
        Text("Separa as etiquetas com vírgulas.", color = Muted, style = MaterialTheme.typography.bodySmall)
        AppCard(
            onClick = { picking = true },
            accent = Violet,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Último contacto", color = Muted, style = MaterialTheme.typography.labelMedium)
            Text(picked?.let(::ptShortDate) ?: "Escolher data", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
        }
        if (draft.lastContact != null) {
            TextButton(onClick = { onDraft(draft.copy(lastContact = null)) }) { Text("Limpar data") }
        }
        OutlinedTextField(
            value = draft.notes,
            onValueChange = { onDraft(draft.copy(notes = it)) },
            modifier = Modifier.fillMaxWidth().height(140.dp),
            label = { Text("Notas") },
        )
        GlowButton(onClick = onSave, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Text("Guardar", style = MaterialTheme.typography.titleMedium)
        }
        Box(Modifier.height(24.dp))
    }
}

@Composable
private fun ModeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    androidx.compose.material3.Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (selected) Violet else Color.Transparent,
        border = if (selected) null else androidx.compose.foundation.BorderStroke(1.dp, com.myself.app.ui.theme.Hairline),
    ) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
            color = if (selected) com.myself.app.ui.theme.Ink else TextSecondary,
            style = MaterialTheme.typography.titleSmall,
        )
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

/** Picks the "Último contacto" day. Material dates are UTC midnights, so the day number carries over unchanged. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ContactDatePicker(start: LocalDate, onPick: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    val state = androidx.compose.material3.rememberDatePickerState(initialSelectedDateMillis = start.toEpochDay() * MILLIS_PER_DAY)
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                state.selectedDateMillis?.let { onPick(epochDayToDate(it.floorDiv(MILLIS_PER_DAY))) }
                onDismiss()
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancelar") } },
    ) {
        DatePicker(state = state)
    }
}

private const val MILLIS_PER_DAY = 86_400_000L

private fun dial(context: PlatformContext, phone: String) {
    openUri(context, "tel:${uriEncode(phone)}")
}

private fun mail(context: PlatformContext, email: String) {
    openUri(context, "mailto:${uriEncode(email)}")
}

@Composable
private fun Avatar(name: String, onAccent: Boolean = false) {
    val initials = name.split(" ").filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }
    Box(
        Modifier
            .size(44.dp)
            .clip(androidx.compose.foundation.shape.CircleShape)
            .background(if (onAccent) com.myself.app.ui.theme.Ink else Violet.copy(alpha = 0.2f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(initials.ifBlank { "?" }, color = Violet, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun ContactButton(label: String, modifier: Modifier, onClick: () -> Unit) {
    androidx.compose.material3.Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = com.myself.app.ui.theme.Ink,
        modifier = modifier.height(48.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(label, color = Violet, style = MaterialTheme.typography.labelLarge)
        }
    }
}
