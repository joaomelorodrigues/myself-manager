package com.myself.app.rede

import android.app.DatePickerDialog
import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.myself.app.R
import com.myself.app.ui.ptShortDate
import com.myself.app.ui.theme.AppCard
import com.myself.app.ui.theme.CloseButton
import com.myself.app.ui.theme.DismissDialog
import com.myself.app.ui.theme.GlowButton
import com.myself.app.ui.theme.Muted
import com.myself.app.ui.theme.TextPrimary
import com.myself.app.ui.theme.TextSecondary
import com.myself.app.ui.theme.Violet
import java.time.LocalDate

@Composable
fun RedeTab(onClose: (() -> Unit)? = null) {
    val model: RedeViewModel = viewModel()
    val state by model.ui.collectAsStateWithLifecycle()
    RedeScreen(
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
        onModo = model::modo,
        onClose = onClose,
    )
}

@Composable
fun RedeScreen(
    state: RedeUi,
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
    onModo: (String) -> Unit,
    onClose: (() -> Unit)? = null,
) {
    when (state.page) {
        "editar" -> PersonForm(state.draft, state.nameError, onDraft, onSave, onBack)
        "ficha" -> PersonDetail(
            person = state.people.firstOrNull { it.id == state.personId },
            confirmDelete = state.confirmDelete,
            onBack = onBack,
            onEdit = onEdit,
            onAskDelete = onAskDelete,
            onConfirmDelete = onConfirmDelete,
            onCancelDelete = onCancelDelete,
        )
        else -> PersonList(state.people, state.query, state.modo, onQuery, onOpen, onAdd, onModo, onClose)
    }
}

@Composable
private fun PersonList(
    people: List<Person>,
    query: String,
    modo: String,
    onQuery: (String) -> Unit,
    onOpen: (String) -> Unit,
    onAdd: () -> Unit,
    onModo: (String) -> Unit,
    onClose: (() -> Unit)? = null,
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
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ModeChip("Lista", modo == "lista") { onModo("lista") }
            ModeChip("Mapa", modo == "mapa") { onModo("mapa") }
        }
        if (modo == "mapa") {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (people.isEmpty()) Text("Ainda não há ninguém.", color = Muted)
                NetworkMap(people, onOpen, Modifier.weight(1f))
            }
        } else if (people.isEmpty()) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Ainda não há ninguém.", color = TextPrimary, style = MaterialTheme.typography.titleMedium)
            }
        } else {
            OutlinedTextField(
                value = query,
                onValueChange = onQuery,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("Procurar") },
            )
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (shown.isEmpty()) {
                    Text("Ninguém corresponde à pesquisa.", color = Muted)
                }
                shown.forEach { person ->
                    AppCard(onClick = { onOpen(person.id) }, accent = Violet, modifier = Modifier.fillMaxWidth()) {
                        Text(person.name, color = TextPrimary, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val subtitle = person.subtitle()
                        if (subtitle.isNotBlank()) Text(subtitle, color = TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        GlowButton(onClick = onAdd, modifier = Modifier.fillMaxWidth().height(52.dp)) {
            Text("Adicionar", style = MaterialTheme.typography.titleMedium)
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
    val context = LocalContext.current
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
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(person.name, color = TextPrimary, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            CloseButton(onClick = onBack)
        }
        if (person.role.isNotBlank()) Field("Empresa / cargo", person.role)
        if (person.met.isNotBlank()) Field("Como nos conhecemos", person.met)
        if (person.phone.isNotBlank()) {
            AppCard(onClick = { dial(context, person.phone) }, accent = Violet, modifier = Modifier.fillMaxWidth()) {
                Text("Telefone", color = Muted, style = MaterialTheme.typography.labelMedium)
                Text(person.phone, color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                Text("Ligar", color = Violet, style = MaterialTheme.typography.labelLarge)
            }
        }
        if (person.email.isNotBlank()) {
            AppCard(onClick = { mail(context, person.email) }, accent = Violet, modifier = Modifier.fillMaxWidth()) {
                Text("Email", color = Muted, style = MaterialTheme.typography.labelMedium)
                Text(person.email, color = TextPrimary, style = MaterialTheme.typography.titleMedium)
                Text("Enviar email", color = Violet, style = MaterialTheme.typography.labelLarge)
            }
        }
        contactDate(person.lastContact)?.let { date -> Field("Último contacto", ptShortDate(date)) }
        if (person.tags.isNotEmpty()) {
            Text("Etiquetas", color = Muted, style = MaterialTheme.typography.labelMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                person.tags.forEach { tag ->
                    Text(
                        tag,
                        color = TextPrimary,
                        modifier = Modifier
                            .padding(0.dp),
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }
        if (person.notes.isNotBlank()) Field("Notas", person.notes)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TextButton(onClick = onEdit) { Text("Editar") }
            TextButton(onClick = onAskDelete) { Text("Apagar", color = Color(0xFFF43F5E)) }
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
    val context = LocalContext.current
    val picked = contactDate(draft.lastContact)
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
        if (nameError) Text("O nome é obrigatório.", color = Color(0xFFF43F5E), style = MaterialTheme.typography.bodySmall)
        FieldInput("Empresa ou cargo", draft.role) { onDraft(draft.copy(role = it)) }
        FieldInput("Telefone", draft.phone, keyboard = KeyboardType.Phone) { onDraft(draft.copy(phone = it)) }
        FieldInput("Email", draft.email, keyboard = KeyboardType.Email) { onDraft(draft.copy(email = it)) }
        FieldInput("Como nos conhecemos", draft.met) { onDraft(draft.copy(met = it)) }
        FieldInput("Etiquetas", draft.tags) { onDraft(draft.copy(tags = it)) }
        Text("Separa as etiquetas com vírgulas.", color = Muted, style = MaterialTheme.typography.bodySmall)
        AppCard(
            onClick = {
                val start = picked ?: LocalDate.now()
                DatePickerDialog(context, { _, year, month, day ->
                    onDraft(draft.copy(lastContact = LocalDate.of(year, month + 1, day).toString()))
                }, start.year, start.monthValue - 1, start.dayOfMonth).show()
            },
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
            Text("Guardar", color = Color.White, style = MaterialTheme.typography.titleMedium)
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
            color = if (selected) Color.White else TextSecondary,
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

private fun dial(context: android.content.Context, phone: String) {
    val intent = Intent(Intent.ACTION_DIAL, Uri.parse("tel:${Uri.encode(phone)}"))
    runCatching { context.startActivity(intent) }
}

private fun mail(context: android.content.Context, email: String) {
    val intent = Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:${Uri.encode(email)}"))
    runCatching { context.startActivity(intent) }
}
