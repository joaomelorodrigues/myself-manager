package com.myselfmanager.app.lists

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.platform.filesPath
import com.myselfmanager.app.platform.localDateNow
import com.myselfmanager.app.platform.plainHttpClient
import com.myselfmanager.app.platform.randomUuid
import com.myselfmanager.app.modules.ModuleController
import com.myselfmanager.app.modules.ModuleData
import com.myselfmanager.app.server.ServerException
import com.myselfmanager.app.server.ServerSyncs
import com.myselfmanager.app.server.serverClient
import com.myselfmanager.app.sharelink.NewSpace
import com.myselfmanager.app.sharelink.Role
import com.myselfmanager.app.web.NoConnection
import com.myselfmanager.app.web.NotPublic
import com.myselfmanager.app.web.PublicWebOnly
import com.myselfmanager.app.web.SiteFailed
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
sealed interface ListsPage {
    /** Names the page's saved scroll position. */
    val key: String

    data class OpenList(val id: String) : ListsPage {
        override val key get() = "list-$id"
    }

    data class OpenItem(val id: String) : ListsPage {
        override val key get() = "item-$id"
    }

    /** Who [listId] is shared with, its invites, and the way out ([com.myselfmanager.app.server.SharePage]). */
    data class Share(val listId: String) : ListsPage {
        override val key get() = "share-$listId"
    }
}

/** The search of the open list: what is typed and what the sites found for it. */
data class SearchUi(
    val query: String = "",
    val loading: Boolean = false,
    val results: List<Hit> = emptyList(),
    /** Why nothing could be found ("No connection…"). */
    val error: String? = null,
    /** The last query the sites answered, so "Nothing found" is not said while typing. */
    val answered: String? = null,
)

data class ListsUi(
    val lists: List<UserList> = emptyList(),
    val items: List<Item> = emptyList(),
    /** The pages open above the start page; the last one shows. */
    val stack: List<ListsPage> = emptyList(),
    val searchUi: SearchUi = SearchUi(),
    /** The state the open collection shows: a key of its [ListKind.states], or null for all. */
    val filter: String? = null,
    /** A short confirmation ("“Dune” added: Watched."). */
    val note: String? = null,
    /** Text shared from another app, waiting for a list to go into. */
    val shared: String? = null,
    /** A TMDB key is set. */
    val tmdb: Boolean = false,
    /** The item whose record is being searched for, from its own page. */
    val recordFor: String? = null,
    /** Items whose record is being fetched in the background. */
    val fetching: Set<String> = emptySet(),
    /** A list is being shared (its space made on the server). */
    val sharing: Boolean = false,
) {
    val page: ListsPage? get() = stack.lastOrNull()
    val file: ListsFile get() = ListsFile(lists, items)

    /** The list the search adds to: the open one, or the one of the open item. */
    val currentList: UserList?
        get() = when (val p = page) {
            is ListsPage.OpenList -> lists.firstOrNull { it.id == p.id }
            is ListsPage.OpenItem -> items.firstOrNull { it.id == p.id }?.let { item -> lists.firstOrNull { it.id == item.listId } }
            is ListsPage.Share, null -> null
        }
}

/**
 * What the Lists screens can do. Every action defaults to nothing, so a screenshot passes
 * `object : ListsActions {}`; [ListsViewModel] does them for real.
 */
interface ListsActions {
    fun open(listId: String) {}
    fun openItem(id: String) {}
    fun clearNote() {}

    fun createList(name: String, kind: ListKind?, color: Int) {}
    fun editList(id: String, name: String, color: Int) {}
    fun deleteList(id: String) {}
    fun sortList(id: String, sort: String) {}
    fun addAs(listId: String, status: String) {}
    fun filter(status: String?) {}

    fun search(text: String) {}
    fun clearSearch() {}
    fun addFound(hit: Hit) {}
    fun addText(text: String) {}

    fun toggle(id: String) {}
    fun status(id: String, status: String) {}
    fun rating(id: String, stars: Int?) {}
    fun progress(id: String, value: Int) {}
    fun note(id: String, text: String) {}
    fun rename(id: String, title: String) {}
    fun moveItem(id: String, listId: String) {}
    /** [id] dragged into [targetId]'s place, in its list. */
    fun reorder(id: String, targetId: String) {}
    fun deleteItem(id: String) {}

    fun findRecord(id: String) {}
    fun cancelRecord() {}
    fun refreshRecord(id: String) {}

    fun shareTo(listId: String) {}
    fun shareToNew(kind: ListKind?) {}
    fun dismissShared() {}

    /** Shares the list with others: on the Myself Manager Server, then its share page. */
    fun share(listId: String) {}
    /** Out of the shared list: it stopped being shared ([stopped]: it stays as the person's own), or they left, with a copy or not. */
    fun leftShare(listId: String, stopped: Boolean, keepCopy: Boolean) {}

    fun setTmdbKey(key: String?) {}
}

/**
 * Keeps the lists, the items and where the person is in Lists. Changes are saved at once; typing
 * (a note, a name) is saved when it pauses. Searches wait for the typing to pause, and a record
 * found is completed in the background after the item is already in its list.
 *
 * A sync may change the file at any time (someone else's change to a shared list): a save puts
 * only what changed on this page onto the file as it is then ([withChanges]), so neither is lost.
 * A list shared with the person as a viewer can't be changed here.
 */
class ListsViewModel(
    private val app: PlatformContext,
    sources: Sources? = null,
    private val today: () -> String = { localDateNow().toString() },
    private val newId: () -> String = { randomUuid() },
) : ViewModel(), ListsActions, ModuleController {
    private val store = ListsStore(app.filesPath)
    private val sources: Sources = sources ?: Sources(
        plainHttpClient {
            expectSuccess = false
            install(PublicWebOnly)
            install(HttpTimeout) {
                requestTimeoutMillis = 15_000
                connectTimeoutMillis = 10_000
            }
        },
        tmdbKey = { ListsPrefs.tmdbKey(app) },
    )
    /** The file as this page last read or saved it: what it changed since is what [save] puts on the file. */
    private var base = store.read()
    private val _ui = MutableStateFlow(ListsUi(lists = base.lists, items = base.items, tmdb = ListsPrefs.tmdbKey(app) != null))
    val ui: StateFlow<ListsUi> = _ui.asStateFlow()

    private var pending: Job? = null
    private var searching: Job? = null

    init {
        // Taken from the server (changed on another phone, or by someone it is shared with): the page reads it again, where it is.
        viewModelScope.launch {
            ModuleData.changes.collect { id -> if (id == ListsModule.id) takeFile() }
        }
        viewModelScope.launch { ListsSharing.joined.collect { openJoined() } }
        viewModelScope.launch {
            ListsSharing.notice.collect { text ->
                if (text != null) {
                    ListsSharing.notice.value = null
                    note(text)
                }
            }
        }
    }

    /** The file again, as a sync left it; what is being typed stays. */
    private fun takeFile() {
        val file = store.read()
        val shown = if (pending?.isActive == true) file.withChanges(base, _ui.value.file) else file
        base = file
        _ui.update { state ->
            val stack = state.stack.filter { page ->
                when (page) {
                    is ListsPage.OpenList -> shown.lists.any { it.id == page.id }
                    is ListsPage.OpenItem -> shown.items.any { it.id == page.id }
                    is ListsPage.Share -> shown.lists.any { it.id == page.listId && it.shared }
                }
            }
            state.copy(lists = shown.lists, items = shown.items, stack = stack)
        }
        openJoined()
    }

    /** A list just joined opens as soon as its first sync brought it. */
    private fun openJoined() {
        val spaceId = ListsSharing.joined.value ?: return
        val list = _ui.value.lists.firstOrNull { it.spaceId == spaceId } ?: return
        ListsSharing.joined.value = null
        open(list.id)
    }

    /**
     * [block] made to what the page shows, and saved. Nothing changes in a list the person may only
     * view, unless [always] (leaving it).
     */
    private fun change(typing: Boolean = false, always: Boolean = false, block: (ListsFile) -> ListsFile) {
        val before = _ui.value.file
        val after = block(before).ranked()
        if (after == before) return
        if (!always && !before.onlyEditable(after)) {
            note(VIEW_ONLY)
            return
        }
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
        val mine = _ui.value.file
        val saved = store.update { now -> now.withChanges(base, mine) }
        base = saved
        if (saved != mine) _ui.update { it.copy(lists = saved.lists, items = saved.items) }
        ServerSyncs.saved(app, ListsModule.id)
    }

    override fun onCleared() {
        if (pending?.isActive == true) save()
    }

    /** Re-reads the file, for example after a backup import. */
    override fun reload() {
        pending?.cancel()
        pending = null
        val file = store.read()
        base = file
        _ui.update { it.copy(lists = file.lists, items = file.items, stack = emptyList(), searchUi = SearchUi(), recordFor = null) }
    }

    // ------------------------------------------------------------------ Where the person is

    /** Opened from its card on Home: the start page, nothing left open from last time. */
    fun openStart() {
        searching?.cancel()
        _ui.update { it.copy(stack = emptyList(), searchUi = SearchUi(), recordFor = null, filter = null) }
    }

    /** Closes the search, else the page on top. False when there was nothing to close. */
    fun back(): Boolean {
        val state = _ui.value
        when {
            state.recordFor != null -> cancelRecord()
            state.searchUi.query.isNotEmpty() && state.page is ListsPage.OpenList -> clearSearch()
            state.shared != null -> dismissShared()
            state.stack.isNotEmpty() -> {
                // An item opened from a search closes back onto its results.
                _ui.update {
                    val stack = it.stack.dropLast(1)
                    it.copy(stack = stack, filter = if (stack.isEmpty()) null else it.filter)
                }
            }
            else -> return false
        }
        return true
    }

    override fun open(listId: String) {
        searching?.cancel()
        _ui.update { it.copy(stack = listOf(ListsPage.OpenList(listId)), searchUi = SearchUi(), filter = null, recordFor = null) }
    }

    override fun openItem(id: String) {
        val item = _ui.value.items.firstOrNull { it.id == id } ?: return
        _ui.update { state ->
            // From a search result: the search stays underneath, even when the item is in another list.
            val searched = state.page?.takeIf { it is ListsPage.OpenList && state.searchUi.query.isNotEmpty() }
            state.copy(stack = listOf(searched ?: ListsPage.OpenList(item.listId), ListsPage.OpenItem(id)), recordFor = null)
        }
    }

    override fun clearNote() = _ui.update { it.copy(note = null) }

    private fun note(text: String) = _ui.update { it.copy(note = text) }

    // ------------------------------------------------------------------ Lists

    override fun createList(name: String, kind: ListKind?, color: Int) {
        val list = newList(newId(), name, kind, color, today())
        change { it.copy(lists = it.lists + list) }
        open(list.id)
    }

    override fun editList(id: String, name: String, color: Int) = change { file ->
        file.updateList(id) { it.copy(name = name.trim().ifBlank { it.name }, color = color) }
    }

    override fun deleteList(id: String) {
        val list = _ui.value.lists.firstOrNull { it.id == id } ?: return
        val name = list.name
        // A shared list goes by leaving it, or by no longer sharing it: deleting it would delete it for everyone.
        if (list.shared) {
            openShare(id)
            return
        }
        change { it.deleteList(id) }
        _ui.update { state -> state.copy(stack = emptyList(), searchUi = SearchUi(), note = "List “$name” deleted.") }
    }

    override fun sortList(id: String, sort: String) = change { file -> file.updateList(id) { it.copy(sort = sort) } }

    override fun addAs(listId: String, status: String) = change { file -> file.updateList(listId) { it.copy(addAs = status) } }

    override fun filter(status: String?) = _ui.update { it.copy(filter = status) }

    // ------------------------------------------------------------------ Search and adding

    override fun search(text: String) {
        _ui.update { it.copy(searchUi = it.searchUi.copy(query = text, error = null)) }
        searching?.cancel()
        val query = text.trim()
        val list = _ui.value.currentList
        if (query.isEmpty() || list == null) {
            _ui.update { it.copy(searchUi = SearchUi(query = text)) }
            return
        }
        val kind = list.listKind
        val link = isLink(query)
        // A simple list only looks a link up; its typing is the item itself.
        if (kind == null && !link) {
            _ui.update { it.copy(searchUi = SearchUi(query = text)) }
            return
        }
        if (!link && query.length < 2) return
        searching = viewModelScope.launch {
            delay(if (link) 0 else SEARCH_PAUSE_MS)
            _ui.update { it.copy(searchUi = it.searchUi.copy(loading = true)) }
            val outcome = try {
                Result.success(if (link) listOfNotNull(sources.link(query)) else sources.search(kind!!, query))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                Result.failure(e)
            }
            _ui.update { state ->
                if (state.searchUi.query.trim() != query) return@update state
                state.copy(
                    searchUi = state.searchUi.copy(
                        loading = false,
                        results = outcome.getOrDefault(emptyList()),
                        error = outcome.exceptionOrNull()?.let { errorMessage(it, link) },
                        answered = query,
                    ),
                )
            }
        }
    }

    override fun clearSearch() {
        searching?.cancel()
        _ui.update { it.copy(searchUi = SearchUi()) }
    }

    /**
     * A result tapped: into the open list (or onto the item whose record was being looked for). The
     * search stays, so more of its results can be added; a link has only the one.
     */
    override fun addFound(hit: Hit) {
        val state = _ui.value
        state.recordFor?.let { id ->
            attach(id, hit)
            return
        }
        val list = state.currentList ?: return
        // A second tap before the result shows as added. In another list, it may be kept here too.
        if (findDuplicate(state.file, list.id, hit.title, hit.record)?.list?.id == list.id) return
        val item = newItem(newId(), list, hit.title, hit.record, today())
        change { it.copy(items = it.items + item) }
        if (isLink(state.searchUi.query)) clearSearch()
        val where = list.listKind?.itemState(item.status)?.label
        note(if (where != null) "“${item.title}” added: $where." else "“${item.title}” added.")
        complete(item.id, hit)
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
        val item = newItem(newId(), list, if (url != null) hostOf(url) else clean, url?.let { SiteRecord(SOURCE_LINK, url = it) }, today())
        change { it.copy(items = it.items + item) }
        clearSearch()
        // A link's record follows in a moment; only typed words stay without one.
        if (list.listKind != null && url == null) note("“${item.title}” added without details.")
        if (url != null) resolveLink(item.id, url)
    }

    private fun complete(id: String, hit: Hit) {
        mark(id, true)
        viewModelScope.launch {
            val more = runCatching { sources.complete(hit) }.getOrNull()
            if (more != null) {
                change { file -> file.updateItem(id) { item -> item.copy(record = (item.record ?: more.record).mergedWith(more.record)) } }
            }
            mark(id, false)
        }
    }

    private fun resolveLink(id: String, url: String) {
        mark(id, true)
        viewModelScope.launch {
            val found = runCatching { sources.link(url) }.getOrNull()
            if (found != null) {
                change { file ->
                    file.updateItem(id) { item ->
                        // Only a title nobody typed yet (the site's name) is replaced.
                        val title = if (item.title == hostOf(url)) found.title else item.title
                        item.copy(title = title, record = found.record.copy(url = found.record.url ?: url))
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
        val before = _ui.value.items.firstOrNull { it.id == id }?.listId
        change { it.updateItem(id) { item -> item.movedTo(target, today()) } }
        if (_ui.value.items.firstOrNull { it.id == id }?.listId == before) return
        clearSearch()
        _ui.update { state ->
            state.copy(stack = listOf(ListsPage.OpenList(listId), ListsPage.OpenItem(id)), note = "Moved to “${target.name}”.")
        }
    }

    override fun reorder(id: String, targetId: String) = change { it.reorder(id, targetId) }

    override fun deleteItem(id: String) {
        val item = _ui.value.items.firstOrNull { it.id == id } ?: return
        change { file -> file.copy(items = file.items.filterNot { it.id == id }) }
        _ui.update { state ->
            state.copy(
                stack = state.stack.filterNot { it is ListsPage.OpenItem && it.id == id },
                note = "“${item.title.ifBlank { "Item" }}” deleted.",
            )
        }
    }

    // ------------------------------------------------------------------ Records

    /** "Find details" on an item without a record: the search opens on its page with its title. */
    override fun findRecord(id: String) {
        val item = _ui.value.items.firstOrNull { it.id == id } ?: return
        _ui.update { it.copy(recordFor = id, searchUi = SearchUi()) }
        search(item.title)
    }

    override fun cancelRecord() {
        searching?.cancel()
        _ui.update { it.copy(recordFor = null, searchUi = SearchUi()) }
    }

    private fun attach(id: String, hit: Hit) {
        change { file -> file.updateItem(id) { it.copy(title = hit.title, record = hit.record) } }
        _ui.update { it.copy(recordFor = null, searchUi = SearchUi(), note = "Details for “${hit.title}” added.") }
        complete(id, hit)
    }

    /** The record fetched again from its site: new values win, what the site no longer says stays. */
    override fun refreshRecord(id: String) {
        val record = _ui.value.items.firstOrNull { it.id == id }?.record ?: return
        mark(id, true)
        viewModelScope.launch {
            val outcome = runCatching { sources.refetch(record) }
            val found = outcome.getOrNull()
            if (found != null) {
                change { file -> file.updateItem(id) { item -> item.copy(record = found.record.mergedWith(item.record ?: found.record)) } }
                note("Details updated.")
            } else {
                note(outcome.exceptionOrNull()?.let { errorMessage(it, link = false) } ?: "The site no longer has this item.")
            }
            mark(id, false)
        }
    }

    // ------------------------------------------------------------------ Shared from another app

    /** Text or a link shared from another app: Lists asks which list it goes into. */
    override fun receiveShared(text: String) {
        if (text.isBlank()) return
        searching?.cancel()
        _ui.update { it.copy(shared = text.trim(), stack = emptyList(), searchUi = SearchUi(), recordFor = null) }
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
            list.listKind != null -> search(text)
            else -> addText(text)
        }
    }

    override fun shareToNew(kind: ListKind?) {
        if (_ui.value.shared == null) return
        val list = newList(newId(), "", kind, _ui.value.lists.size, today())
        change { it.copy(lists = it.lists + list) }
        shareTo(list.id)
    }

    override fun dismissShared() = _ui.update { it.copy(shared = null) }

    // ------------------------------------------------------------------ Shared with others

    override fun share(listId: String) {
        val list = _ui.value.lists.firstOrNull { it.id == listId } ?: return
        if (list.shared) {
            openShare(listId)
            return
        }
        val client = app.serverClient(ListsModule)
        if (client == null) {
            note("To share a list, sign in to the server in Lists' settings.")
            return
        }
        if (_ui.value.sharing) return
        _ui.update { it.copy(sharing = true) }
        viewModelScope.launch {
            try {
                val space = client.createSpace(NewSpace(ListsModule.id, KIND_LIST, list.name))
                change(always = true) { file -> file.updateList(listId) { it.copy(spaceId = space.id, role = Role.OWNER) } }
                openShare(listId)
            } catch (e: CancellationException) {
                throw e
            } catch (e: ServerException) {
                note(e.message ?: "The list couldn't be shared. Try again shortly.")
            } finally {
                _ui.update { it.copy(sharing = false) }
            }
        }
    }

    private fun openShare(listId: String) = _ui.update { state ->
        if (state.page == ListsPage.Share(listId)) state else state.copy(stack = state.stack + ListsPage.Share(listId), searchUi = SearchUi())
    }

    override fun leftShare(listId: String, stopped: Boolean, keepCopy: Boolean) {
        val name = _ui.value.lists.firstOrNull { it.id == listId }?.name
        change(always = true) { file ->
            when {
                stopped -> file.updateList(listId) { it.copy(spaceId = null, role = null) }
                keepCopy -> file.keepingCopy(listId, newId)
                else -> file.deleteList(listId)
            }
        }
        _ui.update { state ->
            val stack = if (stopped) state.stack.filterNot { it is ListsPage.Share } else emptyList()
            val note = when {
                name == null -> null
                stopped -> "“$name” is no longer shared."
                keepCopy -> "You left “$name”. Your copy stays here."
                else -> "You left “$name”."
            }
            state.copy(stack = stack, note = note)
        }
    }

    // ------------------------------------------------------------------ Settings

    override fun setTmdbKey(key: String?) {
        ListsPrefs.setTmdbKey(app, key)
        val on = ListsPrefs.tmdbKey(app) != null
        _ui.update { it.copy(tmdb = on, note = if (on) "Films and series now come from TMDB." else "No key: films from Wikipedia, series from TVmaze.") }
    }

    private fun errorMessage(error: Throwable, link: Boolean): String = when (error) {
        is NoConnection -> "No connection: try again when you're online."
        is NotPublic -> error.message.orEmpty()
        is SiteFailed -> if (error.status == 401) "The TMDB key was refused. Check it in Search sources." else "The site didn't answer. Try again shortly."
        else -> if (link) "Couldn't read that link." else "Couldn't search right now."
    }

    private companion object {
        const val VIEW_ONLY = "You can only view this list."
        const val TYPING_SAVE_MS = 600L
        const val SEARCH_PAUSE_MS = 350L
    }
}
