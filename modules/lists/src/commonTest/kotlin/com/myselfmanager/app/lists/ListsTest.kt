package com.myselfmanager.app.lists

import com.myselfmanager.app.modules.Modules
import com.myselfmanager.app.settings.BackupFile
import com.myselfmanager.app.settings.BackupPart
import com.myselfmanager.app.settings.BackupRejected
import com.myselfmanager.app.settings.encodeBackup
import com.myselfmanager.app.settings.importSummary
import com.myselfmanager.app.settings.parseBackup
import com.myselfmanager.app.testing.FakeModule
import com.myselfmanager.app.testing.restoreFileSystem
import com.myselfmanager.app.testing.standInBackup
import com.myselfmanager.app.testing.useFakeFileSystem
import com.myselfmanager.app.web.NoConnection
import com.myselfmanager.app.web.NotPublic
import com.myselfmanager.app.web.PublicWebOnly
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.engine.mock.toByteArray
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException

class ListsTest {
    // The app installs its modules as it starts; a test without the app installs Lists here, and a
    // stand-in for Workout, whose part ("workouts") the backups below also hold.
    init {
        Modules.install(listOf(ListsModule, FakeModule("workout", standInBackup("workouts"))))
    }

    @AfterTest
    fun tearDown() = restoreFileSystem()

    private val today = "2026-12-01"
    private val films = UserList("f", "Films", kind = "movies")
    private val anime = UserList("a", "Anime", kind = "anime")
    private val shopping = UserList("c", "Shopping")

    // ---------------------------------------------------------------- Lists and items

    @Test
    fun aListWithoutANameTakesItsKind() {
        assertEquals("Films", newList("1", "  ", ListKind.FILMS, 0, today).name)
        assertEquals("List", newList("1", "", null, 0, today).name)
        assertEquals("Watched in 2026", newList("1", " Watched in 2026 ", ListKind.FILMS, 0, today).name)
    }

    @Test
    fun aNewItemTakesTheStateTheListAddsAs() {
        assertEquals(STATE_WANTED, newItem("1", films, "Dune", null, today).status)
        val seen = newItem("1", films.copy(addAs = STATE_DONE), "Dune", null, today)
        assertEquals(STATE_DONE, seen.status)
        assertEquals(today, seen.doneOn)
        // A state the kind does not have falls back to its first.
        assertEquals(STATE_WANTED, newItem("1", films.copy(addAs = STATE_ONGOING), "Dune", null, today).status)
        assertNull(newItem("1", shopping, "Milk", null, today).status)
    }

    @Test
    fun finishingKeepsTheDayAndFillsTheProgress() {
        val item = Item("1", "a", "Frieren", status = STATE_ONGOING, progress = 10, record = SiteRecord(SOURCE_ANILIST, "1", total = 28))
        val done = item.withStatus(STATE_DONE, today)
        assertEquals(today, done.doneOn)
        assertEquals(28, done.progress)
        assertNull(done.withStatus(STATE_ONGOING, "2026-12-02").doneOn)
        // Finishing again keeps the first day.
        assertEquals(today, done.withStatus(STATE_DONE, "2026-12-09").doneOn)
    }

    @Test
    fun progressStartsAndFinishesTheItem() {
        val item = Item("1", "a", "Frieren", status = STATE_WANTED, record = SiteRecord(SOURCE_ANILIST, "1", total = 28))
        val started = item.withProgress(1, anime, today)
        assertEquals(STATE_ONGOING, started.status)
        assertEquals(1, started.progress)
        val last = started.withProgress(40, anime, today)
        assertEquals(28, last.progress)
        assertEquals(STATE_DONE, last.status)
        assertEquals(0, item.withProgress(-3, anime, today).progress)
        // Without a total the count just goes on.
        assertEquals(120, item.copy(record = null).withProgress(120, anime, today).progress)
    }

    @Test
    fun movingBetweenASimpleListAndACollectionKeepsWhatWasFinished() {
        val ticked = Item("1", "c", "Dune", done = true, doneOn = "2026-11-30")
        val inFilms = ticked.movedTo(films, today)
        assertEquals("f", inFilms.listId)
        assertEquals(STATE_DONE, inFilms.status)
        assertEquals("2026-11-30", inFilms.doneOn)
        assertFalse(inFilms.done)
        val back = inFilms.movedTo(shopping, today)
        assertTrue(back.done)
        assertNull(back.status)
        val open = Item("2", "c", "Alien").movedTo(films.copy(addAs = STATE_WANTED), today)
        assertEquals(STATE_WANTED, open.status)
        assertNull(open.doneOn)
    }

    @Test
    fun aRecordFetchedLaterOnlyFillsTheGaps() {
        val mine = SiteRecord(SOURCE_DEEZER, "1", year = 2013, subtitle = "Daft Punk")
        val more = SiteRecord(SOURCE_DEEZER, "1", year = 1999, genres = listOf("Pop"), total = 13, synopsis = "x")
        val merged = mine.mergedWith(more)
        assertEquals(2013, merged.year)
        assertEquals(listOf("Pop"), merged.genres)
        assertEquals(13, merged.total)
    }

    @Test
    fun theGridShowsTheNewestFirstOrTheChosenOrder() {
        val items = listOf(
            Item("1", "f", "Alien", status = STATE_DONE, addedOn = "2026-11-01", rating = 5, record = SiteRecord(SOURCE_WIKIPEDIA, "1", year = 1979)),
            Item("2", "f", "Ébano", status = STATE_WANTED, addedOn = "2026-11-20", record = SiteRecord(SOURCE_WIKIPEDIA, "2", year = 2016)),
            Item("3", "f", "dune", status = STATE_DONE, addedOn = "2026-11-20", rating = 3),
            Item("4", "c", "Milk"),
        )
        assertEquals(listOf("3", "2", "1"), collection(items, films, null).map { it.id })
        assertEquals(listOf("3", "1"), collection(items, films, STATE_DONE).map { it.id })
        assertEquals(listOf("1", "3", "2"), collection(items, films.copy(sort = "title"), null).map { it.id })
        assertEquals(listOf("2", "1", "3"), collection(items, films.copy(sort = "year"), null).map { it.id })
        assertEquals(listOf("1", "3", "2"), collection(items, films.copy(sort = "rating"), null).map { it.id })
    }

    @Test
    fun aSimpleListKeepsItsOrderAndTheTickedOnesGoBelow() {
        val items = listOf(
            Item("1", "c", "Milk", done = true, doneOn = "2026-11-29"),
            Item("2", "c", "Bread"),
            Item("3", "c", "Eggs", done = true, doneOn = "2026-11-30"),
            Item("4", "c", "Coffee"),
        )
        val (open, done) = simpleList(items, "c")
        assertEquals(listOf("2", "4"), open.map { it.id })
        assertEquals(listOf("3", "1"), done.map { it.id })
    }

    @Test
    fun aDraggedItemTakesAnothersPlaceInItsListOnly() {
        val file = ListsFile(
            items = listOf(
                Item("a", "s", "Milk"),
                Item("x", "other", "Elsewhere"),
                Item("b", "s", "Bread"),
                Item("done", "s", "Eggs", done = true, doneOn = "2026-12-01"),
                Item("c", "s", "Coffee"),
            ),
        )
        fun open(f: ListsFile) = simpleList(f.items, "s").first.map { it.id }
        assertEquals(listOf("b", "a", "c"), open(file.reorder("a", "b")))
        assertEquals(listOf("b", "c", "a"), open(file.reorder("a", "c")))
        val up = file.reorder("c", "a")
        assertEquals(listOf("c", "a", "b"), open(up))
        // The other list's item and the ticked one are where they were among their own.
        assertEquals(listOf("x"), up.items.filter { it.listId == "other" }.map { it.id })
        assertEquals(listOf("done"), simpleList(up.items, "s").second.map { it.id })
        // Not onto another list, itself, or an item that is not there.
        assertEquals(file, file.reorder("a", "x"))
        assertEquals(file, file.reorder("a", "a"))
        assertEquals(file, file.reorder("a", "gone"))
    }

    @Test
    fun theLineUnderAListCountsInItsOwnWords() {
        val items = listOf(
            Item("1", "f", "A", status = STATE_DONE),
            Item("2", "f", "B", status = STATE_DONE),
            Item("3", "f", "C", status = STATE_WANTED),
            Item("4", "a", "D", status = STATE_DONE),
            Item("5", "a", "E", status = STATE_ONGOING),
            Item("6", "c", "Milk"),
            Item("7", "c", "Bread", done = true),
        )
        assertEquals("2 watched · 1 to watch", listSummary(films, items))
        assertEquals("1 watched · 1 watching", listSummary(anime, items))
        assertEquals("1 to do · 1 done", listSummary(shopping, items))
        assertEquals("Empty", listSummary(UserList("x", "X", kind = "books"), items))
        assertEquals("2 read", listSummary(UserList("l", "Books", kind = "books"), listOf(Item("1", "l", "A", status = STATE_DONE), Item("2", "l", "B", status = STATE_DONE))))
        assertEquals("1 item", itemCount(1))
        assertEquals("3 items", itemCount(3))
    }

    @Test
    fun aResultAlreadyKeptIsFoundByItsRecordOrItsTitle() {
        val file = ListsFile(
            lists = listOf(films, anime, UserList("f2", "To watch with Ana", kind = "movies")),
            items = listOf(
                Item("1", "a", "Frieren", status = STATE_DONE, record = SiteRecord(SOURCE_ANILIST, "154587")),
                Item("2", "f2", "Dune: Part Two", record = SiteRecord(SOURCE_WIKIPEDIA, "pt:1", year = 2024)),
            ),
        )
        assertEquals("1", findDuplicate(file, "a", "Sousou no Frieren", SiteRecord(SOURCE_ANILIST, "154587"))?.item?.id)
        // The same title in another list of films, with the same year.
        val dune = findDuplicate(file, "f", "Dune - Part two", SiteRecord(SOURCE_WIKIPEDIA, "en:9", year = 2024))
        assertEquals("To watch with Ana", dune?.list?.name)
        assertNull(findDuplicate(file, "f", "Dune: Part Two", SiteRecord(SOURCE_WIKIPEDIA, "en:9", year = 1984)))
        // A title is only compared within lists of the same kind.
        assertNull(findDuplicate(file, "a", "Dune: Part Two", null))
        // Once in both lists, the one here is the one found.
        val both = file.copy(items = file.items + Item("3", "f", "Dune: Part Two"))
        assertEquals("3", findDuplicate(both, "f", "Dune: Part Two", SiteRecord(SOURCE_WIKIPEDIA, "pt:1", year = 2024))?.item?.id)
    }

    @Test
    fun aCollectionIsSearchedByEitherTitleWithoutAccentsOrCase() {
        val items = listOf(
            Item("1", "a", "The Tale of Pokémon"),
            Item("2", "a", "Frieren: Beyond Journey’s End", record = SiteRecord(SOURCE_ANILIST, "1", originalTitle = "Sousou no Frieren")),
            Item("3", "a", "POKEMON"),
            Item("4", "f", "Pokémon: The Movie"),
        )
        // What starts with the words first; another list's never.
        assertEquals(listOf("3", "1"), findInList(items, "a", "pokemon").map { it.id })
        assertEquals(listOf("2"), findInList(items, "a", "sousou NO").map { it.id })
        assertEquals(emptyList(), findInList(items, "a", "dune"))
        assertEquals(emptyList(), findInList(items, "a", " … "))
    }

    @Test
    fun somethingSharedGoesFirstToItsKindThenToTheLastUsed() {
        val file = ListsFile(
            lists = listOf(films, anime, shopping, UserList("new", "New", createdOn = "2026-12-03")),
            items = listOf(
                Item("1", "a", "Frieren", addedOn = "2026-12-01"),
                Item("2", "c", "Milk", done = true, addedOn = "2026-11-01", doneOn = "2026-12-02"),
            ),
        )
        assertEquals(listOf("new", "c", "a", "f"), shareTargets(file, null).map { it.id })
        assertEquals(listOf("f", "new", "c", "a"), shareTargets(file, ListKind.FILMS).map { it.id })
    }

    @Test
    fun linksAreFoundInSharedTextAndTellTheirKind() {
        assertEquals("https://letterboxd.com/film/dune-part-two/", firstUrl("Dune: Part Two (2024) https://letterboxd.com/film/dune-part-two/"))
        assertNull(firstUrl("just text"))
        assertTrue(isLink("https://myanimelist.net/anime/52991"))
        assertTrue(isLink("www.goodreads.com/book/show/1"))
        assertFalse(isLink("see https://x.pt later"))
        assertEquals("https://www.goodreads.com/book/show/1", asUrl("www.goodreads.com/book/show/1"))
        assertEquals("letterboxd.com", hostOf("https://www.letterboxd.com/film/x/"))
        assertEquals(ListKind.ANIME, kindOfLink("https://myanimelist.net/anime/52991/Sousou_no_Frieren"))
        assertEquals(ListKind.SERIES, kindOfLink("https://www.themoviedb.org/tv/95396"))
        assertEquals(ListKind.FILMS, kindOfLink("https://www.imdb.com/title/tt0816692/"))
        assertEquals(ListKind.GAMES, kindOfLink("https://store.steampowered.com/app/1245620/ELDEN_RING/"))
        assertNull(kindOfLink("https://www.publico.pt/"))
        assertNull(kindOfLink("https://notimdb.com/title/tt0816692/"))
        assertEquals("DP", initialsOf("Dune: Part Two"))
    }

    // ---------------------------------------------------------------- Sites

    @Test
    fun aniListGivesTheEnglishTitleTheEpisodesAndAPlainSynopsis() {
        val found = parseAniList(ANILIST)
        assertEquals(1, found.size)
        val frieren = found.single()
        assertEquals("Frieren: Beyond Journey’s End", frieren.title)
        assertEquals("Sousou no Frieren", frieren.record.originalTitle)
        assertEquals(2023, frieren.record.year)
        assertEquals(28, frieren.record.total)
        assertEquals("Series · MADHOUSE", frieren.record.subtitle)
        assertEquals("https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx154587.jpg", frieren.record.image)
        assertEquals("The adventure is over but life goes on.\nFrieren sets out.", frieren.record.synopsis)
        assertEquals(listOf("Adventure", "Drama"), frieren.record.genres)
        assertEquals(ListKind.ANIME, frieren.kind)
    }

    @Test
    fun tvmazeGivesTheChannelAndCountsEmbeddedEpisodes() {
        val severance = parseTvmazeSearch(TVMAZE).single()
        assertEquals("Severance", severance.title)
        assertEquals("Apple TV", severance.record.subtitle)
        assertEquals(2022, severance.record.year)
        assertEquals("Mark Scout leads a team at Lumon.", severance.record.synopsis)
        assertNull(severance.record.total)
        val withEpisodes = parseTvmazeShow("""{"id": 1, "name": "X", "_embedded": {"episodes": [{"id": 1}, {"id": 2}]}}""")
        assertEquals(2, withEpisodes?.record?.total)
    }

    @Test
    fun wikipediaPagesComeInSearchOrderWithoutTheirBrackets() {
        val found = parseWikipedia(WIKIPEDIA, "en")
        assertEquals(listOf("Dune", "Dune", "Jodorowsky's Dune"), found.map { it.title })
        val dune = found[1]
        assertEquals(2021, dune.record.year)
        assertEquals("Denis Villeneuve", dune.record.subtitle)
        assertEquals("en:55473963", dune.record.sourceId)
        assertEquals("https://upload.wikimedia.org/wikipedia/en/8/8e/Dune_2021.jpeg", dune.record.image)
        assertTrue(dune.record.synopsis!!.startsWith("Dune is a 2021"))
        assertNull(dune.record.originalTitle)
        assertNull(found[2].record.image)
    }

    @Test
    fun aWikipediaDescriptionNamesWhoMadeItOrNothingWhenItOnlySaysWhatItIs() {
        assertEquals("Francis Ford Coppola", wikiSubtitle("1972 film directed by Francis Ford Coppola"))
        assertEquals("Denis Villeneuve", wikiSubtitle("2024 film by Denis Villeneuve"))
        assertEquals("Daft Punk", wikiSubtitle("2013 studio album by Daft Punk"))
        assertNull(wikiSubtitle("2017 video game"))
        assertNull(wikiSubtitle("2003 film"))
        assertEquals("Capital of Portugal", wikiSubtitle("capital of Portugal"))
        assertEquals("Science fiction film", wikiSubtitle("2014 science fiction film"))
        // Records saved from the Portuguese Wikipedia before December 2026 still read theirs.
        assertEquals("Francis Ford Coppola", wikiSubtitle("filme de 1972 dirigido por Francis Ford Coppola"))
        assertEquals("Daft Punk", wikiSubtitle("álbum de 2013 de Daft Punk"))
        assertNull(wikiSubtitle("filme de 2003"))
        assertEquals("Dune" to 2021, wikiTitle("Dune (2021 film)"))
        assertEquals("Python" to null, wikiTitle("Python (programming language)"))
    }

    @Test
    fun openLibraryDeezerAndSteamReadTheirOwnAnswers() {
        val book = parseOpenLibrary(OPEN_LIBRARY).first()
        assertEquals("The Name of the Wind", book.title)
        assertEquals("Patrick Rothfuss, Marc Simonetti", book.record.subtitle)
        assertEquals("https://covers.openlibrary.org/b/id/11480483-L.jpg", book.record.image)
        assertEquals(736, book.record.total)
        assertEquals("OL8479867W", book.record.sourceId)
        assertNull(parseOpenLibrary(OPEN_LIBRARY)[1].record.image)
        assertEquals(
            "The Name of the Wind is a heroic fantasy novel.",
            parseOpenLibraryWork("""{"description": {"type": "/type/text", "value": "***The Name of the Wind*** is a heroic fantasy novel.\n----------\nSee also"}}""")?.synopsis,
        )

        val album = parseDeezerSearch(DEEZER).single()
        assertEquals("Random Access Memories", album.title)
        assertEquals("Daft Punk", album.record.subtitle)
        assertEquals(13, album.record.total)
        assertEquals(2013, parseDeezerAlbum("""{"id": 1, "title": "RAM", "release_date": "2013-05-17", "genres": {"data": [{"name": "Pop"}]}}""")?.record?.year)

        val game = parseSteamSearch(STEAM).single()
        assertEquals("ELDEN RING", game.title)
        assertEquals("https://shared.akamai.steamstatic.com/store_item_assets/steam/apps/1245620/library_600x900.jpg", game.record.image)
        assertEquals("https://shared.akamai.steamstatic.com/store_item_assets/steam/apps/1245620/header.jpg", game.record.imageAlt)
        val details = parseSteamDetails(STEAM_DETAILS, "1245620")!!
        assertEquals(2022, details.record.year)
        assertEquals("FromSoftware, Inc.", details.record.subtitle)
        assertEquals("THE NEW FANTASY ACTION RPG. Rise, Tarnished.", details.record.synopsis)
    }

    @Test
    fun tmdbGivesEnglishTitlesAndPosters() {
        val found = parseTmdbSearch(TMDB_MOVIES, tv = false).single()
        assertEquals("Spirited Away", found.title)
        assertEquals("千と千尋の神隠し", found.record.originalTitle)
        assertEquals(2001, found.record.year)
        assertEquals("https://image.tmdb.org/t/p/w500/abc.jpg", found.record.image)
        assertEquals(SOURCE_TMDB_MOVIE, found.record.source)
        val tv = parseTmdbFind("""{"movie_results": [], "tv_results": [{"id": 93405, "name": "Squid Game", "original_name": "오징어 게임", "first_air_date": "2021-09-17"}]}""")
        assertEquals("Squid Game", tv?.title)
        assertEquals("오징어 게임", tv?.record?.originalTitle)
        assertEquals(SOURCE_TMDB_SERIES, tv?.record?.source)
        val details = parseTmdbDetails(
            """{"id": 1, "title": "Dune", "release_date": "2021-09-15", "genres": [{"name": "Science Fiction"}], "credits": {"crew": [{"job": "Writer", "name": "X"}, {"job": "Director", "name": "Denis Villeneuve"}]}}""",
            tv = false,
        )
        assertEquals("Denis Villeneuve", details?.record?.subtitle)
    }

    // ---------------------------------------------------------------- Any page

    @Test
    fun aPageIsReadFromItsJsonLdFirst() {
        val found = parsePage(LETTERBOXD, "https://letterboxd.com/film/dune-part-two/")!!
        assertEquals("Dune: Part Two", found.title)
        assertEquals(2024, found.record.year)
        assertEquals("Denis Villeneuve", found.record.subtitle)
        assertEquals("https://a.ltrbxd.com/resized/film-poster/617443-0-600-0-900-crop.jpg", found.record.image)
        assertEquals("Follow the mythic journey of Paul Atreides.", found.record.synopsis)
        assertEquals(ListKind.FILMS, found.kind)
        assertEquals(SOURCE_LINK, found.record.source)
        assertEquals("https://letterboxd.com/film/dune-part-two/", found.record.url)
    }

    @Test
    fun aPageWithoutJsonLdUsesOpenGraphThenItsTitle() {
        val og = parsePage(
            """<html><head><title>Ignored</title>
              <meta property="og:title" content="The Name of the Wind (The Kingkiller Chronicle, #1)"/>
              <meta property="og:type" content="books.book"/>
              <meta content='/img/cover.jpg' property='og:image'>
              <meta name="description" content="Told in Kvothe&#x27;s own voice &amp; more."/>
              <meta property="og:site_name" content="Goodreads"></head></html>""",
            "https://www.goodreads.com/book/show/186074",
        )!!
        assertEquals("The Name of the Wind (The Kingkiller Chronicle, #1)", og.title)
        assertEquals("https://www.goodreads.com/img/cover.jpg", og.record.image)
        assertEquals("Told in Kvothe's own voice & more.", og.record.synopsis)
        assertEquals("Goodreads", og.record.subtitle)
        assertEquals(ListKind.BOOKS, og.kind)

        val plain = parsePage("<html><head><title> Cod recipe &ndash; Blog </title></head></html>", "https://blog.pt/recipe")!!
        assertEquals("Cod recipe – Blog", plain.title)
        assertEquals("blog.pt", plain.record.subtitle)
        assertNull(parsePage("<html><body>nothing</body></html>", "https://x.pt"))
    }

    @Test
    fun aFilmIsFoundInAnyWayItsJsonLdIsWritten() {
        fun page(ld: String) = parsePage("""<html><head><title>Site</title><script type="application/ld+json">$ld</script></head></html>""", "https://x.pt/f")!!
        val film = """{"@type":"https://schema.org/Movie","name":"Dune","director":{"name":"Denis Villeneuve"}}"""
        listOf(film, "<!-- $film -->", """{"@type":"WebPage","name":"Site","mainEntity":$film}""").forEach {
            assertEquals("Dune", page(it).title)
            assertEquals(ListKind.FILMS, page(it).kind)
        }
        // A page's questions are not what it is.
        assertEquals("Site", page("""{"@type":"FAQPage","mainEntity":[{"@type":"Question","name":"How long is it?"}]}""").title)
        assertEquals("Site", page("""{"@type":"https://schema.org/WebSite","name":"Letterboxd"}""").title)
    }

    // ---------------------------------------------------------------- Going to the sites

    private class Site(val answer: (String) -> Pair<HttpStatusCode, String>?) {
        val asked = mutableListOf<String>()
        val bodies = mutableListOf<String>()
        val sources = Sources(
            HttpClient(
                MockEngine { request ->
                    val url = request.url.toString()
                    asked += url
                    bodies += request.body.toByteArray().decodeToString()
                    val (status, body) = answer(url) ?: throw IOException("No network")
                    val type = if (body.trimStart().startsWith("<")) "text/html; charset=utf-8" else "application/json"
                    respond(body, status, headersOf(HttpHeaders.ContentType, type))
                },
            ) { expectSuccess = false },
        )
    }

    @Test
    fun aWikipediaLinkInCapitalsIsStillWikipedia() = runTest {
        val site = Site { url -> if (url.startsWith("https://en.wikipedia.org/w/api.php")) HttpStatusCode.OK to """{"query": {"pages": [{"pageid": 4, "title": "Dune", "description": "1965 novel", "fullurl": "https://en.wikipedia.org/wiki/Dune"}]}}""" else null }
        assertEquals("en:4", site.sources.link("https://EN.wikipedia.org/wiki/Dune")?.record?.sourceId)
    }

    @Test
    fun aPrivateAddressSaysSo() = runTest {
        val http = HttpClient(MockEngine { respond("") }) { install(PublicWebOnly) }
        assertEquals("That address is on a private network.", assertFailsWith<NotPublic> { Sources(http).link("http://192.168.1.10/x") }.message)
    }

    @Test
    fun aRecordsIdNeverChoosesTheHost() = runTest {
        val site = Site { HttpStatusCode.OK to "{}" }
        listOf("evil.com#:1", "127.0.0.1#:9", "evil.com/:1").forEach {
            assertNull(site.sources.refetch(SiteRecord(SOURCE_WIKIPEDIA, sourceId = it)))
        }
        assertTrue(site.asked.isEmpty())
    }

    @Test
    fun aLinkThatRedirectsHasItsPicturesFromWhereItEnds() = runTest {
        val http = HttpClient(MockEngine { request ->
            if (request.url.host == "short.pt") {
                respond("", HttpStatusCode.Found, headersOf(HttpHeaders.Location, "https://site.pt/posts/r"))
            } else {
                respond("""<html><head><title>Post</title><meta property="og:image" content="photo.jpg"></head></html>""", HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "text/html"))
            }
        }) { expectSuccess = false }
        val record = Sources(http).link("https://short.pt/r")!!.record
        assertEquals("https://site.pt/posts/photo.jpg", record.image)
        assertEquals("https://short.pt/r", record.url)
    }

    @Test
    fun aMyAnimeListLinkIsAskedOfAniListByItsMalId() = runTest {
        val site = Site { url -> if (url.startsWith("https://graphql.anilist.co")) HttpStatusCode.OK to ANILIST_ONE else null }
        val found = site.sources.link("https://myanimelist.net/anime/52991/Sousou_no_Frieren")
        assertEquals("Frieren: Beyond Journey’s End", found?.title)
        assertEquals(ListKind.ANIME, found?.kind)
        assertTrue(site.bodies.single().contains("idMal"))
        assertTrue(site.bodies.single().contains("52991"))
    }

    @Test
    fun anImdbLinkGoesThroughWikidataToWikipedia() = runTest {
        val site = Site { url ->
            when {
                url.contains("wikidata.org") && url.contains("list=search") -> HttpStatusCode.OK to """{"query": {"search": [{"title": "Q13417189"}]}}"""
                url.contains("wikidata.org") -> HttpStatusCode.OK to """{"entities": {"Q13417189": {"sitelinks": {"enwiki": {"title": "Interstellar (film)"}}}}}"""
                url.startsWith("https://en.wikipedia.org") -> HttpStatusCode.OK to
                    """{"query": {"pages": [{"pageid": 4, "title": "Interstellar (film)", "description": "2014 film directed by Christopher Nolan", "fullurl": "https://en.wikipedia.org/wiki/Interstellar_(film)"}]}}"""
                else -> null
            }
        }
        val found = site.sources.link("https://www.imdb.com/title/tt0816692/?ref_=x")!!
        assertEquals("Interstellar", found.title)
        assertEquals(2014, found.record.year)
        assertEquals("Christopher Nolan", found.record.subtitle)
        assertEquals("https://www.imdb.com/title/tt0816692/", found.record.url)
        assertEquals("en:4", found.record.sourceId)
        assertEquals(ListKind.FILMS, found.kind)
        assertTrue(site.asked.none { it.contains("imdb.com") })
        assertTrue(site.asked.any { it.contains("sitefilter=enwiki") })
    }

    @Test
    fun anyOtherLinkIsReadAsAPageAndAFailedPageIsNull() = runTest {
        val site = Site { url ->
            when {
                url.contains("letterboxd") -> HttpStatusCode.OK to LETTERBOXD
                url.contains("closed") -> HttpStatusCode.Forbidden to "<html></html>"
                else -> null
            }
        }
        assertEquals("Dune: Part Two", site.sources.link("https://letterboxd.com/film/dune-part-two/")?.title)
        assertNull(site.sources.link("https://closed.pt/x"))
        assertFailsWith<NoConnection> { site.sources.link("https://offline.pt/x") }
    }

    @Test
    fun filmsSearchTheEnglishWikipediaForFilmPages() = runTest {
        val site = Site { url -> if (url.startsWith("https://en.wikipedia.org")) HttpStatusCode.OK to WIKIPEDIA else null }
        val found = site.sources.search(ListKind.FILMS, "dune")
        assertEquals(listOf("Dune", "Dune", "Jodorowsky's Dune"), found.map { it.title })
        assertEquals(listOf(1984, 2021, 2013), found.map { it.record.year })
        assertTrue(site.asked.single().contains("hastemplate"))
    }

    @Test
    fun aRecordSavedFromThePortugueseWikipediaIsStillFetchedFromThere() = runTest {
        val site = Site { url ->
            if (url.startsWith("https://pt.wikipedia.org")) {
                HttpStatusCode.OK to """{"query": {"pages": [{"pageid": 6440213, "title": "Dune (2021)", "description": "filme de 2021 dirigido por Denis Villeneuve",
                  "extract": "Dune (bra: Duna; prt: Dune – Duna) é um filme épico.", "fullurl": "https://pt.wikipedia.org/wiki/Dune_(2021)"}]}}"""
            } else {
                null
            }
        }
        val found = site.sources.refetch(SiteRecord(SOURCE_WIKIPEDIA, "pt:6440213"))!!
        assertTrue(site.asked.single().contains("pageids=6440213"))
        assertEquals("pt:6440213", found.record.sourceId)
        assertEquals(2021, found.record.year)
        assertEquals("Denis Villeneuve", found.record.subtitle)
        assertEquals("Dune é um filme épico.", found.record.synopsis)
    }

    @Test
    fun aSearchFailsOnlyWhenNoSiteAnswered() = runTest {
        val half = Site { url -> if (url.contains("steampowered")) HttpStatusCode.OK to STEAM else null }
        assertEquals(listOf("ELDEN RING"), half.sources.search(ListKind.GAMES, "elden").map { it.title })
        val none = Site { null }
        assertFailsWith<NoConnection> { none.sources.search(ListKind.GAMES, "elden") }
        assertEquals(emptyList(), none.sources.search(ListKind.GAMES, "e"))
    }

    @Test
    fun aKeyFromTmdbSearchesThereInBritishEnglish() = runTest {
        val site = Site { url -> if (url.startsWith("https://api.themoviedb.org/3/search/movie")) HttpStatusCode.OK to TMDB_MOVIES else null }
        val keyed = Sources(
            HttpClient(MockEngine { request ->
                site.asked += request.url.toString()
                respond(TMDB_MOVIES, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
            }),
            tmdbKey = { "abc123" },
        )
        assertEquals("Spirited Away", keyed.search(ListKind.FILMS, "spirited").single().title)
        assertTrue(site.asked.single().contains("api_key=abc123"))
        assertTrue(site.asked.single().contains("language=en-GB"))
    }

    // ---------------------------------------------------------------- Phone and backup

    @Test
    fun listsAreKeptOnThePhone() {
        val root = useFakeFileSystem()
        val store = ListsStore(root)
        assertEquals(ListsFile(), store.read())
        val data = ListsFile(listOf(films), listOf(Item("1", "f", "Dune", status = STATE_DONE, rating = 5, record = SiteRecord(SOURCE_WIKIPEDIA, "pt:1", year = 2021))))
        store.write(data)
        // Read back with its place in the list, which an older file has none of.
        assertEquals(data.ranked(), ListsStore(root).read())
        assertEquals(1.0, ListsStore(root).read().items.single().pos)
    }

    @Test
    fun listsGoIntoTheBackupAndAnOldBackupLeavesThemAlone() {
        val data = ListsFile(listOf(films, shopping), listOf(Item("1", "f", "Dune")))
        val text = encodeBackup(BackupFile(parts = listOf(BackupPart(ListsBackup, data))))
        assertTrue("\"lists\"" in text)
        val parsed = parseBackup(text)
        assertEquals(data, parsed.valueOf(ListsBackup))
        // Only Lists in this file: the line counts only what it has.
        assertEquals("Backup imported: 2 lists.", importSummary(parsed))
        assertNull(parseBackup("""{"version": 2, "workouts": [], "network": []}""").valueOf(ListsBackup))
        assertNull(parseBackup("""{"version": 2, "workouts": [], "lists": null}""").valueOf(ListsBackup))
        assertNotNull(parseBackup("""{"version": 2, "listas": {"lists": [{"id": "x", "name": "One"}]}}""").valueOf(ListsBackup))
    }

    @Test
    fun aBackupWithOnlyListsIsNotEmptyAndBrokenListsChangeNothing() {
        assertEquals("One", parseBackup("""{"version": 2, "lists": {"lists": [{"id": "x", "name": "One"}]}}""").valueOf(ListsBackup)?.lists?.single()?.name)
        val refused = assertFailsWith<BackupRejected> { parseBackup("""{"version": 2, "workouts": [], "lists": "x"}""") }
        assertTrue(refused.message.orEmpty().contains("damaged"))
    }

    @Test
    fun aBuildWithoutListsKeepsTheRestOfTheBackup() {
        // Another module's part, in a build that has that module and not Lists.
        val workouts = standInBackup("workouts")
        val parsed = parseBackup("""{"version": 2, "workouts": [], "lists": {"lists": [{"id": "x", "name": "One"}]}}""", sections = listOf(workouts))
        assertEquals(listOf(workouts), parsed.parts.map { it.section })
        assertNull(parsed.valueOf(ListsBackup))
    }

    private companion object {
        val ANILIST = """{"data":{"Page":{"media":[{"id":154587,"idMal":52991,"siteUrl":"https://anilist.co/anime/154587",
            "title":{"romaji":"Sousou no Frieren","english":"Frieren: Beyond Journey’s End","native":"葬送のフリーレン"},
            "format":"TV","episodes":28,"seasonYear":2023,"startDate":{"year":2023},
            "coverImage":{"large":"https://s4.anilist.co/file/anilistcdn/media/anime/cover/medium/bx154587.jpg","extraLarge":"https://s4.anilist.co/file/anilistcdn/media/anime/cover/large/bx154587.jpg"},
            "genres":["Adventure","Drama"],"description":"The adventure is over but life goes on.<br>\nFrieren sets out.\n<br><br>\n(Source: Crunchyroll)",
            "studios":{"nodes":[{"name":"MADHOUSE"}]}}]}}}"""

        val ANILIST_ONE = ANILIST.replace("""{"Page":{"media":[""", """{"Media":""").replace("""}]}}}""", """}}}""")

        val TVMAZE = """[{"score":0.9,"show":{"id":44933,"url":"https://www.tvmaze.com/shows/44933/severance","name":"Severance",
            "genres":["Drama","Science-Fiction"],"premiered":"2022-02-18","network":null,"webChannel":{"id":310,"name":"Apple TV"},
            "image":{"medium":"https://static.tvmaze.com/m.jpg","original":"https://static.tvmaze.com/o.jpg"},
            "summary":"<p>Mark Scout leads a team at <b>Lumon</b>.</p>"}}]"""

        val WIKIPEDIA = """{"batchcomplete":true,"query":{"pages":[
            {"pageid":40335744,"index":3,"title":"Jodorowsky's Dune","description":"2013 documentary film by Frank Pavich","extract":"Jodorowsky's Dune is a 2013 documentary film.","fullurl":"https://en.wikipedia.org/wiki/Jodorowsky%27s_Dune"},
            {"pageid":172280,"index":1,"title":"Dune (1984 film)","thumbnail":{"source":"https://upload.wikimedia.org/wikipedia/en/5/51/Dune_1984_Poster.jpg"},"description":"1984 film by David Lynch","fullurl":"https://en.wikipedia.org/wiki/Dune_(1984_film)","extract":"Dune is a 1984 science fiction film."},
            {"pageid":55473963,"index":2,"title":"Dune (2021 film)","thumbnail":{"source":"https://upload.wikimedia.org/wikipedia/en/8/8e/Dune_2021.jpeg"},"description":"2021 film by Denis Villeneuve","fullurl":"https://en.wikipedia.org/wiki/Dune_(2021_film)","extract":"Dune is a 2021 epic science fiction film."}
            ]}}"""

        val OPEN_LIBRARY = """{"numFound":169,"docs":[
            {"author_name":["Patrick Rothfuss","Marc Simonetti"],"cover_i":11480483,"first_publish_year":2007,"key":"/works/OL8479867W","number_of_pages_median":736,"title":"The Name of the Wind"},
            {"author_name":["Ursula K. Le Guin"],"first_publish_year":1975,"key":"/works/OL59863W","title":"The Wind's Twelve Quarters"}]}"""

        val DEEZER = """{"data":[{"id":6575789,"title":"Random Access Memories","link":"https://www.deezer.com/album/6575789",
            "cover_medium":"https://cdn-images.dzcdn.net/250.jpg","cover_xl":"https://cdn-images.dzcdn.net/1000.jpg","nb_tracks":13,
            "record_type":"album","artist":{"id":27,"name":"Daft Punk"}}],"total":1}"""

        val STEAM = """{"total":1,"items":[{"type":"app","name":"ELDEN RING","id":1245620,"tiny_image":"https://x/capsule_231x87.jpg","metascore":"94"}]}"""

        val STEAM_DETAILS = """{"1245620":{"success":true,"data":{"name":"ELDEN RING","short_description":"THE NEW FANTASY ACTION RPG. Rise, Tarnished.",
            "developers":["FromSoftware, Inc."],"genres":[{"id":"1","description":"Action"}],"release_date":{"coming_soon":false,"date":"24 Feb, 2022"}}}}"""

        val TMDB_MOVIES = """{"page":1,"results":[{"id":129,"title":"Spirited Away","original_title":"千と千尋の神隠し","release_date":"2001-07-20","poster_path":"/abc.jpg","overview":"A girl wanders into a world of spirits."}]}"""

        val LETTERBOXD = """<!DOCTYPE html><html><head>
            <meta property="og:type" content="video.movie">
            <meta property="og:title" content="Dune: Part Two (2024)">
            <meta property="og:image" content="https://a.ltrbxd.com/resized/backdrop.jpg">
            <script type="application/ld+json">
            /* <![CDATA[ */
            {"image":"https://a.ltrbxd.com/resized/film-poster/617443-0-600-0-900-crop.jpg","@type":"Movie",
             "director":[{"@type":"Person","name":"Denis Villeneuve"}],"description":"Follow the mythic journey of Paul Atreides.",
             "@context":"https://schema.org","url":"https://letterboxd.com/film/dune-part-two/","name":"Dune: Part Two",
             "releasedEvent":[{"@type":"PublicationEvent","startDate":"2024"}]}
            /* ]]> */
            </script></head><body></body></html>"""
    }
}
