package com.myself.app.rede

import androidx.lifecycle.ViewModel
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.filesPath
import com.myself.app.platform.randomUuid
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class RedeUi(
    val people: List<Person> = emptyList(),
    val query: String = "",
    val page: String = "lista",
    val personId: String? = null,
    val draft: PersonDraft = PersonDraft(),
    val nameError: Boolean = false,
    val confirmDelete: Boolean = false,
    val modo: String = "lista",
)

class RedeViewModel(app: PlatformContext) : ViewModel() {
    private val store = RedeStore(app.filesPath)
    private val _ui = MutableStateFlow(RedeUi(people = store.list()))
    val ui: StateFlow<RedeUi> = _ui.asStateFlow()

    /** Re-reads the list, for example after a backup import. */
    fun reload() = _ui.update { it.copy(people = store.list()) }

    fun search(value: String) = _ui.update { it.copy(query = value) }
    fun modo(value: String) = _ui.update { it.copy(modo = value, page = "lista") }

    fun add() = _ui.update { it.copy(page = "editar", personId = null, draft = PersonDraft(), nameError = false) }

    fun open(id: String) = _ui.update { it.copy(page = "ficha", personId = id, confirmDelete = false) }

    fun editCurrent() {
        val state = _ui.value
        val person = state.people.firstOrNull { it.id == state.personId } ?: return
        _ui.update { it.copy(page = "editar", draft = person.toDraft(), nameError = false) }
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
        _ui.update { it.copy(people = store.list(), page = "ficha", personId = person.id, nameError = false) }
    }

    fun askDelete() = _ui.update { it.copy(confirmDelete = true) }
    fun cancelDelete() = _ui.update { it.copy(confirmDelete = false) }

    fun confirmDelete() {
        val id = _ui.value.personId ?: return
        store.delete(id)
        _ui.update { it.copy(people = store.list(), page = "lista", personId = null, confirmDelete = false) }
    }

    fun back() = _ui.update { state ->
        when (state.page) {
            "editar" -> if (state.personId == null) state.copy(page = "lista") else state.copy(page = "ficha", nameError = false)
            else -> state.copy(page = "lista", personId = null, confirmDelete = false)
        }
    }
}
