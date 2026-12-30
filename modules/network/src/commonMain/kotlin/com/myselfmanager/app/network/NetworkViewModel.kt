package com.myselfmanager.app.network

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.platform.filesPath
import com.myselfmanager.app.platform.randomUuid
import com.myselfmanager.app.modules.ModuleController
import kotlinx.datetime.LocalDate
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.IO
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** The "Import contacts" page. */
data class ImportUi(
    val loading: Boolean = true,
    val denied: Boolean = false,
    val contacts: List<PhoneContact> = emptyList(),
    val selected: Set<String> = emptySet(),
    /** Android: show only contacts that have WhatsApp. */
    val whatsOnly: Boolean = false,
    val query: String = "",
)

data class NetworkUi(
    val people: List<Person> = emptyList(),
    val query: String = "",
    val page: String = "list",
    val personId: String? = null,
    val draft: PersonDraft = PersonDraft(),
    val nameError: Boolean = false,
    val confirmDelete: Boolean = false,
    val mode: String = "list",
    val import: ImportUi = ImportUi(),
    /** Short confirmation shown on the list, e.g. after an import. */
    val note: String? = null,
)

class NetworkViewModel(private val app: PlatformContext) : ViewModel(), ModuleController {
    private val store = NetworkStore(app.filesPath)
    private val _ui = MutableStateFlow(NetworkUi(people = store.list()))
    val ui: StateFlow<NetworkUi> = _ui.asStateFlow()

    /** Re-reads the list, for example after a backup import. */
    override fun reload() = _ui.update { it.copy(people = store.list()) }

    /** Opened from its card on Home: back on the list. */
    fun openStart() = _ui.update { it.copy(page = "list", personId = null, confirmDelete = false) }

    /** Talked to [id] on [day]: from the card on Home. */
    fun markContacted(id: String, day: LocalDate) {
        store.list().firstOrNull { it.id == id }?.let { store.save(it.copy(lastContact = day.toString())) }
        reload()
    }

    fun search(value: String) = _ui.update { it.copy(query = value) }
    fun mode(value: String) = _ui.update { it.copy(mode = value, page = "list") }

    fun add() = _ui.update { it.copy(page = "edit", personId = null, draft = PersonDraft(), nameError = false) }

    fun open(id: String) = _ui.update { it.copy(page = "person", personId = id, confirmDelete = false) }

    fun editCurrent() {
        val state = _ui.value
        val person = state.people.firstOrNull { it.id == state.personId } ?: return
        _ui.update { it.copy(page = "edit", draft = person.toDraft(), nameError = false) }
    }

    fun draft(value: PersonDraft) = _ui.update { it.copy(draft = value, nameError = false) }

    fun save() {
        val draft = _ui.value.draft
        if (draft.name.isBlank()) {
            _ui.update { it.copy(nameError = true) }
            return
        }
        val person = Person(
            id = draft.id ?: randomUuid(),
            name = draft.name.trim(),
            role = draft.role.trim(),
            phone = draft.phone.trim(),
            email = draft.email.trim(),
            met = draft.met.trim(),
            tags = parseTags(draft.tags),
            lastContact = draft.lastContact,
            notes = draft.notes.trim(),
        )
        store.save(person)
        _ui.update { it.copy(people = store.list(), page = "person", personId = person.id, nameError = false) }
    }

    fun askDelete() = _ui.update { it.copy(confirmDelete = true) }
    fun cancelDelete() = _ui.update { it.copy(confirmDelete = false) }

    fun confirmDelete() {
        val id = _ui.value.personId ?: return
        store.delete(id)
        _ui.update { it.copy(people = store.list(), page = "list", personId = null, confirmDelete = false) }
    }

    fun clearNote() = _ui.update { it.copy(note = null) }

    fun openImport() = _ui.update { it.copy(page = "import", import = ImportUi()) }

    /** Reads the address book once access is known. */
    fun loadContacts(granted: Boolean) {
        if (!granted) {
            _ui.update { it.copy(import = it.import.copy(loading = false, denied = true)) }
            return
        }
        _ui.update { it.copy(import = it.import.copy(loading = true, denied = false)) }
        viewModelScope.launch {
            val contacts = withContext(Dispatchers.IO) { runCatching { PhoneContacts.read(app) }.getOrDefault(emptyList()) }
            _ui.update {
                it.copy(
                    import = it.import.copy(
                        loading = false,
                        contacts = contacts,
                        whatsOnly = PhoneContacts.detectsWhatsApp && contacts.any { c -> c.hasWhatsApp },
                    ),
                )
            }
        }
    }

    fun importQuery(value: String) = _ui.update { it.copy(import = it.import.copy(query = value)) }

    fun whatsOnly(value: Boolean) = _ui.update { it.copy(import = it.import.copy(whatsOnly = value)) }

    fun toggleContact(id: String) = _ui.update {
        val selected = it.import.selected
        it.copy(import = it.import.copy(selected = if (id in selected) selected - id else selected + id))
    }

    /** Selects every shown contact that isn't in Network yet, or clears them when all are selected. */
    fun toggleAll(shown: List<PhoneContact>) = _ui.update {
        val ids = shown.filterNot { c -> alreadyInNetwork(c, it.people) }.map { c -> c.id }.toSet()
        val selected = it.import.selected
        it.copy(import = it.import.copy(selected = if (ids.isNotEmpty() && selected.containsAll(ids)) selected - ids else selected + ids))
    }

    fun importSelected() {
        val state = _ui.value
        val chosen = state.import.contacts.filter { it.id in state.import.selected }
        val existing = store.list()
        val added = peopleFromContacts(chosen, existing) { randomUuid() }
        if (added.isNotEmpty()) store.replaceAll(existing + added)
        val note = when (added.size) {
            0 -> "Those people were already in your network."
            1 -> "1 person imported."
            else -> "${added.size} people imported."
        }
        _ui.update { it.copy(people = store.list(), page = "list", import = ImportUi(), note = note) }
    }

    fun back() = _ui.update { state ->
        when (state.page) {
            "edit" -> if (state.personId == null) state.copy(page = "list") else state.copy(page = "person", nameError = false)
            "import" -> state.copy(page = "list", import = ImportUi())
            else -> state.copy(page = "list", personId = null, confirmDelete = false)
        }
    }
}
