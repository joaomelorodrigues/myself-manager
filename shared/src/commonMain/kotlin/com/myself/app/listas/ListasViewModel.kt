package com.myself.app.listas

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.filesPath
import com.myself.app.platform.localDateNow
import com.myself.app.platform.plainHttpClient
import com.myself.app.platform.randomUuid
import io.ktor.client.plugins.HttpTimeout
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** A page above the start page (every list). */
sealed interface ListasPage {
    /** Names the page's saved scroll position. */
    val key: String

    data class Aberta(val id: String) : ListasPage {
        override val key get() = "lista-$id"
    }

    data class Detalhe(val id: String) : ListasPage {
        override val key get() = "item-$id"
    }
}

/** The search of the open list: what is typed and what the sites found for it. */
data class Busca(
    val query: String = "",
    val loading: Boolean = false,
    val results: List<Achado> = emptyList(),
    /** Why nothing could be found ("Sem ligação…"). */
    val error: String? = null,
    /** The last query the sites answered, so "Nada encontrado" is not said while typing. */
    val answered: String? = null,
)

data class ListasUi(
    val lists: List<Lista> = emptyList(),
    val items: List<Item> = emptyList(),
    /** The pages open above the start page; the last one shows. */
    val stack: List<ListasPage> = emptyList(),
    val busca: Busca = Busca(),
    /** The state the open collection shows: a key of its [Modelo.estados], or null for all. */
    val filter: String? = null,
    /** A short confirmation ("Adicionado a Visto."). */
    val note: String? = null,
    /** Text shared from another app, waiting for a list to go into. */
    val shared: String? = null,
    /** A TMDB key is set. */
    val tmdb: Boolean = false,
    /** The item whose record is being searched for, from its own page. */
    val fichaFor: String? = null,
    /** Items whose record is being fetched in the background. */
    val fetching: Set<String> = emptySet(),
) {
    val page: ListasPage? get() = stack.lastOrNull()
    val file: ListasFile get() = ListasFile(lists, items)

    /** The list the search adds to: the open one, or the one of the open item. */
    val currentList: Lista?
        get() = when (val p = page) {
            is ListasPage.Aberta -> lists.firstOrNull { it.id == p.id }
            is ListasPage.Detalhe -> items.firstOrNull { it.id == p.id }?.let { item -> lists.firstOrNull { it.id == item.listId } }
            null -> null
        }
}

/**
 * What the Listas screens can do. Every action defaults to nothing, so a screenshot passes
 * `object : ListasActions {}`; [ListasViewModel] does them for real.
 */
interface ListasActions {
    fun open(listId: String) {}
    fun openItem(id: String) {}
    fun clearNote() {}

    fun createList(name: String, modelo: Modelo?, color: Int) {}
    fun editList(id: String, name: String, color: Int) {}
    fun deleteList(id: String) {}
    fun sortList(id: String, sort: String) {}
    fun addAs(listId: String, status: String) {}
    fun filter(status: String?) {}

    fun search(text: String) {}
    fun clearSearch() {}
    fun addFound(achado: Achado) {}
    fun addText(text: String) {}

    fun toggle(id: String) {}
    fun status(id: String, status: String) {}
    fun rating(id: String, stars: Int?) {}
    fun progress(id: String, value: Int) {}
    fun note(id: String, text: String) {}
    fun rename(id: String, title: String) {}
    fun moveItem(id: String, listId: String) {}
    fun deleteItem(id: String) {}

    fun findFicha(id: String) {}
    fun cancelFicha() {}
    fun refreshFicha(id: String) {}

    fun shareTo(listId: String) {}
    fun shareToNew(modelo: Modelo?) {}
    fun dismissShared() {}

    fun setTmdbKey(key: String?) {}
}

/**
 * Keeps the lists, the items and where the person is in Listas. Changes are saved at once; typing
 * (a note, a name) is saved when it pauses. Searches wait for the typing to pause, and a record
 * found is completed in the background after the item is already in its list.
 */
class ListasViewModel(
    private val app: PlatformContext,
    fontes: Fontes? = null,
    private val today: () -> String = { localDateNow().toString() },
    private val newId: () -> String = { randomUuid() },
) : ViewModel(), ListasActions {
    private val store = ListasStore(app.filesPath)
    private val fontes: Fontes = fontes ?: Fontes(
        plainHttpClient {
            expectSuccess = false
            install(HttpTimeout) {
                requestTimeoutMillis = 15_000
                connectTimeoutMillis = 10_000
            }
        },
        tmdbKey = { ListasPrefs.tmdbKey(app) },
    )
    private val _ui = MutableStateFlow(
        store.read().let { ListasUi(lists = it.lists, items = it.items, tmdb = ListasPrefs.tmdbKey(app) != null) },
    )
    val ui: StateFlow<ListasUi> = _ui.asStateFlow()

    private var pending: Job? = null
    private var searching: Job? = null

    private fun change(typing: Boolean = false, block: (ListasFile) -> ListasFile) {
        val before = _ui.value.file
        val after = block(before)
        if (after == before) return
        _ui.update { it.copy(lists = after.lists, items = after.items) }
        pending?.cancel()
        if (typing) {
            pending = viewModelScope.launch {
                delay(TYPING_SAVE_MS)
                save()
            }
        } else {
            save()
        }
    }

    private fun save() {
        pending = null
        store.write(_ui.value.file)
    }

    override fun onCleared() {
        if (pending?.isActive == true) save()
    }

    /** Re-reads the file, for example after a backup import. */
    fun reload() {
        pending?.cancel()
        pending = null
        val file = store.read()
        _ui.update { it.copy(lists = file.lists, items = file.items, stack = emptyList(), busca = Busca(), fichaFor = null) }
    }

    // ------------------------------------------------------------------ Where the person is

    /** Coming in from Mais: the start page, nothing left open from last time. */
    fun openStart() {
        searching?.cancel()
        _ui.update { it.copy(stack = emptyList(), busca = Busca(), fichaFor = null, filter = null) }
    }

    /** Closes the search, else the page on top. False when there was nothing to close. */
    fun back(): Boolean {
        val state = _ui.value
        when {
            state.fichaFor != null -> cancelFicha()
            state.busca.query.isNotEmpty() && state.page is ListasPage.Aberta -> clearSearch()
            state.shared != null -> dismissShared()
            state.stack.isNotEmpty() -> {
                searching?.cancel()
                _ui.update {
                    val stack = it.stack.dropLast(1)
                    it.copy(stack = stack, busca = Busca(), filter = if (stack.isEmpty()) null else it.filter)
                }
            }
            else -> return false
        }
        return true
    }

    override fun open(listId: String) {
        searching?.cancel()
        _ui.update { it.copy(stack = listOf(ListasPage.Aberta(listId)), busca = Busca(), filter = null, fichaFor = null) }
    }

    override fun openItem(id: String) {
        val item = _ui.value.items.firstOrNull { it.id == id } ?: return
        searching?.cancel()
        _ui.update { state ->
            // From a search result: the item's own list goes underneath, so closing it lands there.
            val base = state.stack.filterIsInstance<ListasPage.Aberta>().lastOrNull()?.takeIf { it.id == item.listId }
                ?: ListasPage.Aberta(item.listId)
            state.copy(stack = listOf(base, ListasPage.Detalhe(id)), busca = Busca(), fichaFor = null)
        }
    }

    override fun clearNote() = _ui.update { it.copy(note = null) }

    private fun note(text: String) = _ui.update { it.copy(note = text) }

    // ------------------------------------------------------------------ Lists

    override fun createList(name: String, modelo: Modelo?, color: Int) {
        val list = novaLista(newId(), name, modelo, color, today())
        change { it.copy(lists = it.lists + list) }
        open(list.id)
    }

    override fun editList(id: String, name: String, color: Int) = change { file ->
        file.updateList(id) { it.copy(name = name.trim().ifBlank { it.name }, color = color) }
    }

    override fun deleteList(id: String) {
        val name = _ui.value.lists.firstOrNull { it.id == id }?.name ?: return
        change { it.deleteList(id) }
        _ui.update { state -> state.copy(stack = emptyList(), busca = Busca(), note = "Lista «$name» apagada.") }
    }

    override fun sortList(id: String, sort: String) = change { file -> file.updateList(id) { it.copy(sort = sort) } }

    override fun addAs(listId: String, status: String) = change { file -> file.updateList(listId) { it.copy(addAs = status) } }

    override fun filter(status: String?) = _ui.update { it.copy(filter = status) }

    // ------------------------------------------------------------------ Search and adding

    override fun search(text: String) {
        _ui.update { it.copy(busca = it.busca.copy(query = text, error = null)) }
        searching?.cancel()
        val query = text.trim()
        val list = _ui.value.currentList
        if (query.isEmpty() || list == null) {
            _ui.update { it.copy(busca = Busca(query = text)) }
            return
        }
        val modelo = list.tipo
        val link = isLink(query)
        // A simple list only looks a link up; its typing is the item itself.
        if (modelo == null && !link) {
            _ui.update { it.copy(busca = Busca(query = text)) }
            return
        }
        if (!link && query.length < 2) return
        searching = viewModelScope.launch {
            delay(if (link) 0 else SEARCH_PAUSE_MS)
            _ui.update { it.copy(busca = it.busca.copy(loading = true)) }
            val outcome = try {
                Result.success(if (link) listOfNotNull(fontes.link(query)) else fontes.procurar(modelo!!, query))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Result.failure(e)
            }
            _ui.update { state ->
                if (state.busca.query.trim() != query) return@update state
                state.copy(
                    busca = state.busca.copy(
                        loading = false,
                        results = outcome.getOrDefault(emptyList()),
                        error = outcome.exceptionOrNull()?.let { mensagem(it, link) },
                        answered = query,
                    ),
                )
            }
        }
    }

    override fun clearSearch() {
        searching?.cancel()
        _ui.update { it.copy(busca = Busca()) }
    }

    /** A result tapped: into the open list (or onto the item whose record was being looked for). */
    override fun addFound(achado: Achado) {
        val state = _ui.value
        state.fichaFor?.let { id ->
            attach(id, achado)
            return
        }
        val list = state.currentList ?: return
        val item = novoItem(newId(), list, achado.title, achado.ficha, today())
        change { it.copy(items = it.items + item) }
        clearSearch()
        val where = list.tipo?.estado(item.status)?.label
        note(if (where != null) "«${item.title}» em $where." else "«${item.title}» adicionado.")
        complete(item.id, achado)
    }

    /**
     * What was typed, as it is: a simple item, or an item of a collection without a record. A link
     * becomes an item at once and gets its title and picture when the page answers.
     */
    override fun addText(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val list = _ui.value.currentList ?: return
        val link = isLink(clean)
        val url = if (link) asUrl(clean) else null
        val item = novoItem(newId(), list, if (url != null) hostOf(url) else clean, url?.let { Ficha(FONTE_LINK, url = it) }, today())
        change { it.copy(items = it.items + item) }
        clearSearch()
        // A link's record follows in a moment; only typed words stay without one.
        if (list.tipo != null && url == null) note("«${item.title}» adicionado sem ficha.")
        if (url != null) resolveLink(item.id, url)
    }

    private fun complete(id: String, achado: Achado) {
        mark(id, true)
        viewModelScope.launch {
            val more = runCatching { fontes.completar(achado) }.getOrNull()
            if (more != null) {
                change { file -> file.updateItem(id) { item -> item.copy(ficha = (item.ficha ?: more.ficha).mergedWith(more.ficha)) } }
            }
            mark(id, false)
        }
    }

    private fun resolveLink(id: String, url: String) {
        mark(id, true)
        viewModelScope.launch {
            val found = runCatching { fontes.link(url) }.getOrNull()
            if (found != null) {
                change { file ->
                    file.updateItem(id) { item ->
                        // Only a title nobody typed yet (the site's name) is replaced.
                        val title = if (item.title == hostOf(url)) found.title else item.title
                        item.copy(title = title, ficha = found.ficha.copy(url = found.ficha.url ?: url))
                    }
                }
            }
            mark(id, false)
        }
    }

    private fun mark(id: String, on: Boolean) = _ui.update {
        it.copy(fetching = if (on) it.fetching + id else it.fetching - id)
    }

    // ------------------------------------------------------------------ Items

    override fun toggle(id: String) = change { it.updateItem(id) { item -> item.toggled(today()) } }

    override fun status(id: String, status: String) = change { it.updateItem(id) { item -> item.withStatus(status, today()) } }

    override fun rating(id: String, stars: Int?) = change { file ->
        file.updateItem(id) { it.copy(rating = stars?.coerceIn(1, 5)) }
    }

    override fun progress(id: String, value: Int) = change { file ->
        val item = file.items.firstOrNull { it.id == id } ?: return@change file
        val list = file.lists.firstOrNull { it.id == item.listId } ?: return@change file
        file.updateItem(id) { it.withProgress(value, list, today()) }
    }

    override fun note(id: String, text: String) = change(typing = true) { it.updateItem(id) { item -> item.copy(note = text) } }

    override fun rename(id: String, title: String) = change(typing = true) { it.updateItem(id) { item -> item.copy(title = title) } }

    override fun moveItem(id: String, listId: String) {
        val target = _ui.value.lists.firstOrNull { it.id == listId } ?: return
        change { it.updateItem(id) { item -> item.movedTo(target, today()) } }
        _ui.update { state ->
            state.copy(stack = listOf(ListasPage.Aberta(listId), ListasPage.Detalhe(id)), note = "Movido para «${target.name}».")
        }
    }

    override fun deleteItem(id: String) {
        val item = _ui.value.items.firstOrNull { it.id == id } ?: return
        change { file -> file.copy(items = file.items.filterNot { it.id == id }) }
        _ui.update { state ->
            state.copy(
                stack = state.stack.filterNot { it is ListasPage.Detalhe && it.id == id },
                note = "«${item.title.ifBlank { "Item" }}» apagado.",
            )
        }
    }

    // ------------------------------------------------------------------ Records

    /** "Procurar ficha" on an item without one: the search opens on its page with its title. */
    override fun findFicha(id: String) {
        val item = _ui.value.items.firstOrNull { it.id == id } ?: return
        _ui.update { it.copy(fichaFor = id) }
        search(item.title)
    }

    override fun cancelFicha() {
        searching?.cancel()
        _ui.update { it.copy(fichaFor = null, busca = Busca()) }
    }

    private fun attach(id: String, achado: Achado) {
        change { file -> file.updateItem(id) { it.copy(title = achado.title, ficha = achado.ficha) } }
        _ui.update { it.copy(fichaFor = null, busca = Busca(), note = "Ficha de «${achado.title}» junta.") }
        complete(id, achado)
    }

    /** The record fetched again from its site: new values win, what the site no longer says stays. */
    override fun refreshFicha(id: String) {
        val ficha = _ui.value.items.firstOrNull { it.id == id }?.ficha ?: return
        mark(id, true)
        viewModelScope.launch {
            val outcome = runCatching { fontes.deNovo(ficha) }
            val found = outcome.getOrNull()
            if (found != null) {
                change { file -> file.updateItem(id) { item -> item.copy(ficha = found.ficha.mergedWith(item.ficha ?: found.ficha)) } }
                note("Ficha atualizada.")
            } else {
                note(outcome.exceptionOrNull()?.let { mensagem(it, link = false) } ?: "O site já não tem esta ficha.")
            }
            mark(id, false)
        }
    }

    // ------------------------------------------------------------------ Shared from another app

    /** Text or a link shared from another app: Listas asks which list it goes into. */
    fun receiveShared(text: String) {
        if (text.isBlank()) return
        searching?.cancel()
        _ui.update { it.copy(shared = text.trim(), stack = emptyList(), busca = Busca(), fichaFor = null) }
    }

    override fun shareTo(listId: String) {
        val text = _ui.value.shared ?: return
        _ui.update { it.copy(shared = null) }
        open(listId)
        val list = _ui.value.currentList ?: return
        val url = firstUrl(text)
        when {
            url != null -> addText(url)
            // Words into a collection: look them up, the person picks the right one.
            list.tipo != null -> search(text)
            else -> addText(text)
        }
    }

    override fun shareToNew(modelo: Modelo?) {
        if (_ui.value.shared == null) return
        val list = novaLista(newId(), "", modelo, _ui.value.lists.size, today())
        change { it.copy(lists = it.lists + list) }
        shareTo(list.id)
    }

    override fun dismissShared() = _ui.update { it.copy(shared = null) }

    // ------------------------------------------------------------------ Settings

    override fun setTmdbKey(key: String?) {
        ListasPrefs.setTmdbKey(app, key)
        val on = ListasPrefs.tmdbKey(app) != null
        _ui.update { it.copy(tmdb = on, note = if (on) "Filmes e séries passam a vir do TMDB." else "Sem chave: filmes da Wikipédia, séries do TVmaze.") }
    }

    private fun mensagem(error: Throwable, link: Boolean): String = when (error) {
        is SemLigacao -> "Sem ligação: tenta de novo quando houver internet."
        is FonteFalhou -> if (error.status == 401) "A chave do TMDB foi recusada. Vê-a em Fontes." else "O site não respondeu. Tenta daqui a pouco."
        else -> if (link) "Não consegui ler esse link." else "Não consegui procurar agora."
    }

    private companion object {
        const val TYPING_SAVE_MS = 600L
        const val SEARCH_PAUSE_MS = 350L
    }
}
