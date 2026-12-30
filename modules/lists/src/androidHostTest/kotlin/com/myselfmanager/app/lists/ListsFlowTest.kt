package com.myselfmanager.app.lists

import android.os.Looper
import androidx.lifecycle.ViewModelStore
import androidx.test.core.app.ApplicationProvider
import com.myselfmanager.app.platform.deleteRecursively
import com.myselfmanager.app.platform.filesPath
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.CompletableDeferred
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Adding to a collection through the model, with the sites answered here. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = com.myselfmanager.app.TestApp::class)
class ListsFlowTest {
    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    private val page = """<!DOCTYPE html><html><head>
        <meta property="og:title" content="Dune: Part Two (2024)">
        <meta property="og:type" content="video.movie">
        <meta property="og:image" content="https://a.ltrbxd.com/dune-part-two.jpg">
        </head><body></body></html>"""

    /** The page answers only once a test has looked at the item without it. */
    private val pageMayAnswer = CompletableDeferred<Unit>()

    private val models = ViewModelStore()

    @Before
    fun setUp() {
        (app.filesPath / "lists").deleteRecursively()
    }

    @After
    fun tearDown() = models.clear()

    private fun model(): ListsViewModel {
        val sources = Sources(
            HttpClient(
                MockEngine {
                    pageMayAnswer.await()
                    respond(page, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "text/html; charset=utf-8"))
                },
            ) { expectSuccess = false },
        )
        var next = 0
        return models.listsModel { ListsViewModel(app, sources, today = { "2026-12-01" }, newId = { "id${next++}" }) }.also { model ->
            model.createList("Films", ListKind.FILMS, color = 0)
            model.open(model.ui.value.lists.single().id)
        }
    }

    @Test
    fun aLinkInACollectionGetsItsRecordWithoutSayingItHasNone() {
        val model = model()
        val url = "https://letterboxd.com/film/dune-part-two/"
        model.addText(url)
        // Until the page answers, the item carries the site's name and the link.
        assertNull(model.ui.value.note)
        assertEquals(hostOf(url), model.ui.value.items.single().title)

        pageMayAnswer.complete(Unit)
        waitUntil { model.ui.value.fetching.isEmpty() }
        val item = model.ui.value.items.single()
        assertEquals("Dune: Part Two", item.title)
        assertEquals(2024, item.record?.year)
        assertEquals("https://a.ltrbxd.com/dune-part-two.jpg", item.record?.image)
        assertNull(model.ui.value.note)
        assertEquals("Dune: Part Two", ListsStore(app.filesPath).read().items.single().title)
    }

    @Test
    fun wordsTypedIntoACollectionSayTheyHaveNoRecord() {
        val model = model()
        model.addText("That film Rita mentioned")
        assertEquals("“That film Rita mentioned” added without details.", model.ui.value.note)
        assertNull(model.ui.value.items.single().record)
    }

    @Test
    fun aSearchStaysWhileItsResultsAreAddedAndOpened() {
        val model = model()
        val films = model.ui.value.lists.single().id
        val hits = listOf("Dune", "Dune: Part Two").map { Hit(it, SiteRecord("tmdb", sourceId = it)) }
        model.search("dune")
        hits.forEach(model::addFound)
        model.addFound(hits.first())
        assertEquals(hits.map { it.title }, model.ui.value.items.map { it.title })
        assertEquals("dune", model.ui.value.searchUi.query)

        // Opened from another list's search, the item closes back onto that search.
        model.createList("Seen", ListKind.FILMS, color = 1)
        val seen = model.ui.value.lists.first { it.id != films }.id
        model.search("dune")
        model.openItem(model.ui.value.items.first().id)
        model.back()
        assertEquals(ListsPage.OpenList(seen), model.ui.value.page)
        assertEquals("dune", model.ui.value.searchUi.query)
        model.back()
        assertEquals("", model.ui.value.searchUi.query)
        assertEquals(ListsPage.OpenList(seen), model.ui.value.page)
    }

    @Test
    fun aFilmInAnotherListIsAddedHereTooOnceAndFresh() {
        val model = model()
        val hit = Hit("Dune", SiteRecord("tmdb", sourceId = "1"))
        model.addFound(hit)
        val first = model.ui.value.items.single().id
        model.status(first, STATE_DONE)
        model.rating(first, 5)
        model.note(first, "With Rita")

        model.createList("Top 3", ListKind.FILMS, color = 1)
        model.search("dune")
        model.addFound(hit)
        model.addFound(hit)
        val added = model.ui.value.items.single { it.id != first }
        assertEquals(model.ui.value.currentList?.id, added.listId)
        assertEquals(listOf(STATE_WANTED, null, ""), listOf(added.status, added.rating, added.note))
        assertEquals(5, model.ui.value.items.first { it.id == first }.rating)
    }

    @Test
    fun aLinkAddedFromItsResultClosesTheSearch() {
        val model = model()
        model.search("https://letterboxd.com/film/dune-part-two/")
        model.addFound(Hit("Dune: Part Two", SiteRecord("tmdb", sourceId = "1")))
        assertEquals("", model.ui.value.searchUi.query)
    }

    /** Lets the model's coroutines run on the main looper until [done], or fails after ~4 s. */
    private fun waitUntil(done: () -> Boolean) {
        repeat(400) {
            shadowOf(Looper.getMainLooper()).idle()
            if (done()) return
            Thread.sleep(10)
        }
        fail("the model never finished")
    }
}
