package com.myselfmanager.app.network

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.myselfmanager.app.network.resources.Res
import com.myselfmanager.app.network.resources.ic_network
import com.myselfmanager.app.platform.LocalPlatformContext
import com.myselfmanager.app.platform.stripAccents
import com.myselfmanager.app.ui.theme.AccentChip
import com.myselfmanager.app.ui.theme.CloseButton
import com.myselfmanager.app.ui.theme.EmptyState
import com.myselfmanager.app.ui.theme.GlowButton
import com.myselfmanager.app.ui.theme.Ink
import com.myselfmanager.app.ui.theme.Muted
import com.myselfmanager.app.ui.theme.TextPrimary
import com.myselfmanager.app.ui.theme.TextSecondary
import com.myselfmanager.app.ui.theme.AccentSoft

/** Contacts shown for [state]: the search, and on Android the WhatsApp filter. */
fun shownContacts(state: ImportUi): List<PhoneContact> {
    val needle = stripAccents(state.query.trim().lowercase())
    val digits = needle.filter { it.isDigit() }
    return state.contacts.filter { contact ->
        (!state.whatsOnly || contact.hasWhatsApp) &&
            (needle.isEmpty() || stripAccents(contact.name.lowercase()).contains(needle) ||
                (digits.length >= 3 && contact.phones.any { phoneDigits(it).contains(digits) }) ||
                contact.emails.any { it.lowercase().contains(needle) })
    }
}

/** "Import contacts": pick people from the phone's address book into Network. */
@Composable
fun ContactImportScreen(
    state: ImportUi,
    people: List<Person>,
    onAccess: (Boolean) -> Unit,
    onQuery: (String) -> Unit,
    onWhatsOnly: (Boolean) -> Unit,
    onToggle: (String) -> Unit,
    onToggleAll: (List<PhoneContact>) -> Unit,
    onImport: () -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalPlatformContext.current
    val ask = rememberContactsAccessRequest(onAccess)
    LaunchedEffect(Unit) {
        if (PhoneContacts.hasAccess(context)) onAccess(true) else ask()
    }
    val shown = remember(state.contacts, state.query, state.whatsOnly) { shownContacts(state) }
    // Who is in Network already: once per address book and people, not on every tick.
    val known = remember(state.contacts, people) { state.contacts.filter { alreadyInNetwork(it, people) }.mapTo(HashSet()) { it.id } }
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("Import contacts", color = TextPrimary, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
            CloseButton(onClick = onBack)
        }
        when {
            state.denied -> Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                EmptyState(
                    "No access to contacts",
                    "To pick people from your address book, Myself Manager needs to read your contacts. Nothing leaves the phone.",
                    icon = Res.drawable.ic_network,
                    action = "Ask for access",
                    onAction = ask,
                )
            }
            state.loading -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = AccentSoft)
            }
            state.contacts.isEmpty() -> Column(Modifier.weight(1f), verticalArrangement = Arrangement.Center) {
                EmptyState("No contacts", "There are no contacts with a phone number or email on this phone.", icon = Res.drawable.ic_network)
            }
            else -> {
                OutlinedTextField(
                    value = state.query,
                    onValueChange = onQuery,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = RoundedCornerShape(24.dp),
                    label = { Text("Search") },
                )
                if (PhoneContacts.detectsWhatsApp && state.contacts.any { it.hasWhatsApp }) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .toggleable(value = state.whatsOnly, role = Role.Switch, onValueChange = onWhatsOnly),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("Only people on WhatsApp", color = TextPrimary, modifier = Modifier.weight(1f))
                        Switch(
                            checked = state.whatsOnly,
                            onCheckedChange = null,
                            colors = SwitchDefaults.colors(checkedTrackColor = AccentSoft, checkedThumbColor = Ink),
                        )
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (shown.size == 1) "1 contact" else "${shown.size} contacts", color = Muted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.weight(1f))
                    TextButton(onClick = { onToggleAll(shown) }) {
                        val open = shown.filterNot { it.id in known }
                        Text(if (open.isNotEmpty() && state.selected.containsAll(open.map { it.id })) "None" else "All", color = AccentSoft)
                    }
                }
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    items(shown, key = { it.id }) { contact ->
                        val inNetwork = contact.id in known
                        val checked = contact.id in state.selected
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .testTag("contact-${contact.id}")
                                .toggleable(value = checked, enabled = !inNetwork, role = Role.Checkbox) { onToggle(contact.id) }
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Checkbox(
                                checked = checked || inNetwork,
                                onCheckedChange = null,
                                enabled = !inNetwork,
                                colors = CheckboxDefaults.colors(checkedColor = AccentSoft, checkmarkColor = Ink),
                            )
                            Column(Modifier.weight(1f)) {
                                Text(contact.name, color = TextPrimary, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                val detail = (contact.phones + contact.emails).firstOrNull().orEmpty()
                                if (detail.isNotEmpty()) {
                                    Text(detail, color = TextSecondary, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                            when {
                                inNetwork -> Text("Already in network", color = Muted, style = MaterialTheme.typography.labelSmall)
                                contact.hasWhatsApp -> AccentChip("WhatsApp", AccentSoft)
                            }
                        }
                    }
                }
                GlowButton(
                    onClick = onImport,
                    enabled = state.selected.isNotEmpty(),
                    modifier = Modifier.fillMaxWidth().height(52.dp),
                ) {
                    val count = state.selected.size
                    Text(if (count == 0) "Choose who to import" else "Import $count", style = MaterialTheme.typography.titleMedium)
                }
            }
        }
    }
}
