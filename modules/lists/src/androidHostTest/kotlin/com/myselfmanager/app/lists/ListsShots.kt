package com.myselfmanager.app.lists

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import com.github.takahirom.roborazzi.captureRoboImage
import com.myselfmanager.app.ui.theme.HealthSyncTheme
import com.myselfmanager.app.web.LocalWebImages
import com.myselfmanager.app.web.WebImages
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Covers for screenshots: a gradient per address, drawn here instead of downloaded. */
internal object FakeCovers : WebImages {
    private val cache = mutableMapOf<String, ImageBitmap>()
    private val palette = listOf(
        Color(0xFF3B5BDB) to Color(0xFFE8590C),
        Color(0xFF2B8A3E) to Color(0xFF0B7285),
        Color(0xFF862E9C) to Color(0xFFD6336C),
        Color(0xFF5F3DC4) to Color(0xFF1864AB),
        Color(0xFFE67700) to Color(0xFF862E9C),
        Color(0xFF0B7285) to Color(0xFF212529),
        Color(0xFFC92A2A) to Color(0xFF343A40),
    )

    override fun peek(url: String): ImageBitmap = cache.getOrPut(url) { draw(url) }

    override suspend fun load(url: String, alt: String?): ImageBitmap = peek(url)

    private fun draw(url: String): ImageBitmap {
        val (a, b) = palette[(url.hashCode() and 0x7fffffff) % palette.size]
        val image = ImageBitmap(200, 300)
        val canvas = Canvas(image)
        val paint = Paint().apply { shader = LinearGradientShader(Offset.Zero, Offset(200f, 300f), listOf(a, b)) }
        canvas.drawRect(Rect(0f, 0f, 200f, 300f), paint)
        val band = Paint().apply { color = Color.White.copy(alpha = 0.18f) }
        canvas.drawRect(Rect(0f, 200f, 200f, 230f), band)
        canvas.drawCircle(Offset(140f, 90f), 46f, Paint().apply { color = Color.Black.copy(alpha = 0.18f) })
        return image
    }
}

private fun cover(name: String) = "https://covers.test/$name.jpg"

/** Films, anime, books and a shopping list: every kind of card on the start page. */
internal fun sampleLists(): ListsFile {
    val films = UserList("movies", "Films", kind = "movies", color = 5, addAs = STATE_DONE)
    val anime = UserList("anime", "Anime", kind = "anime", color = 2)
    val books = UserList("books", "Books 2026", kind = "books", color = 4)
    val shopping = UserList("shopping", "Shopping", color = 3)
    val games = UserList("games", "Games", kind = "games", color = 0)
    fun film(id: String, title: String, year: Int, by: String, status: String, rating: Int? = null, added: String) = Item(
        id, "movies", title, status = status, rating = rating, addedOn = added, doneOn = if (status == STATE_DONE) added else null,
        record = SiteRecord(SOURCE_WIKIPEDIA, "en:$id", image = cover(id), year = year, subtitle = by),
    )
    return ListsFile(
        lists = listOf(films, anime, shopping, books, games),
        items = listOf(
            film("f1", "Dune: Part Two", 2024, "Denis Villeneuve", STATE_DONE, 5, "2026-11-28"),
            film("f2", "Perfect Days", 2023, "Wim Wenders", STATE_DONE, 4, "2026-11-20"),
            film("f3", "Aftersun", 2022, "Charlotte Wells", STATE_WANTED, added = "2026-11-18"),
            film("f4", "Past Lives", 2023, "Celine Song", STATE_DONE, 5, "2026-11-02"),
            film("f5", "The Godfather", 1972, "Francis Ford Coppola", STATE_DONE, 5, "2026-10-21"),
            film("f6", "Anatomy of a Fall", 2023, "Justine Triet", STATE_WANTED, added = "2026-10-12"),
            Item("f7", "movies", "That film Rita mentioned", status = STATE_WANTED, addedOn = "2026-10-02"),
            Item(
                "a1", "anime", "Frieren: Beyond Journey’s End", status = STATE_ONGOING, progress = 19, addedOn = "2026-11-25",
                record = SiteRecord(
                    SOURCE_ANILIST, "154587", url = "https://anilist.co/anime/154587", image = cover("a1"), year = 2023,
                    subtitle = "Series · MADHOUSE", originalTitle = "Sousou no Frieren", total = 28,
                    genres = listOf("Adventure", "Drama", "Fantasy"),
                    synopsis = "The adventure is over but life goes on for an elf mage just beginning to learn what living is all about. " +
                        "Elf mage Frieren and her courageous fellow adventurers have defeated the Demon King and brought peace to the land. " +
                        "But Frieren will long outlive the rest of her former party.",
                ),
            ),
            Item("a2", "anime", "Mob Psycho 100", status = STATE_DONE, rating = 5, addedOn = "2026-10-01", record = SiteRecord(SOURCE_ANILIST, "21507", image = cover("a2"), year = 2016, total = 12)),
            Item("a3", "anime", "Vinland Saga", status = STATE_WANTED, addedOn = "2026-09-01", record = SiteRecord(SOURCE_ANILIST, "101348", image = cover("a3"), year = 2019, total = 24)),
            Item("c1", "shopping", "Milk"),
            Item("c2", "shopping", "Sliced bread"),
            Item("c3", "shopping", "Coffee beans"),
            Item(
                "c4", "shopping", "Cast iron pot", addedOn = "2026-11-30",
                record = SiteRecord(SOURCE_LINK, url = "https://www.ikea.com/gb/en/p/pot", image = cover("c4"), subtitle = "IKEA"),
            ),
            Item("c5", "shopping", "Eggs", done = true, doneOn = "2026-11-30"),
            Item("c6", "shopping", "Olive oil", done = true, doneOn = "2026-11-29"),
            Item("l1", "books", "The Name of the Wind", status = STATE_ONGOING, progress = 212, addedOn = "2026-11-01", record = SiteRecord(SOURCE_OPENLIBRARY, "OL8479867W", image = cover("l1"), year = 2007, subtitle = "Patrick Rothfuss", total = 736)),
            Item("l2", "books", "Pedro Páramo", status = STATE_DONE, rating = 4, addedOn = "2026-10-01", record = SiteRecord(SOURCE_OPENLIBRARY, "OL1W", image = cover("l2"), year = 1955, subtitle = "Juan Rulfo")),
        ),
    )
}

internal fun sampleListsUi(file: ListsFile = sampleLists()) = ListsUi(lists = file.lists, items = file.items)

private val animeResults = listOf(
    Hit("Frieren: Beyond Journey’s End", SiteRecord(SOURCE_ANILIST, "154587", image = cover("a1"), year = 2023, subtitle = "Series · MADHOUSE", originalTitle = "Sousou no Frieren", total = 28)),
    Hit("Sousou no Frieren 2nd Season", SiteRecord(SOURCE_ANILIST, "182255", image = cover("r2"), year = 2026, subtitle = "Series · MADHOUSE")),
    Hit("Frieren: ●● no Mahou", SiteRecord(SOURCE_ANILIST, "170068", image = cover("r3"), year = 2023, subtitle = "Short series")),
)

/** Screenshots of Lists. Images land in modules/lists/build/outputs/roborazzi. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi", application = com.myselfmanager.app.TestApp::class)
class ListsShots {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun empty() = shot("lists-empty", ListsUi())

    @Test
    fun start() = shot("lists-start", sampleListsUi())

    @Test
    fun collection() = shot("lists-collection", sampleListsUi().copy(stack = listOf(ListsPage.OpenList("movies"))))

    @Test
    fun collectionFiltered() = shot("lists-collection-watched", sampleListsUi().copy(stack = listOf(ListsPage.OpenList("movies")), filter = STATE_DONE))

    @Test
    fun collectionEmpty() = shot("lists-collection-empty", sampleListsUi().copy(stack = listOf(ListsPage.OpenList("games"))))

    @Test
    fun searching() = shot(
        "lists-search",
        sampleListsUi().copy(
            stack = listOf(ListsPage.OpenList("anime")),
            searchUi = SearchUi(query = "frieren", results = animeResults, answered = "frieren"),
        ),
    )

    /** Typed in a list that lacks them: results kept in another list, and a very long title. */
    @Test
    fun searchingInAnotherList() {
        val file = sampleLists()
        val top = UserList("top", "Top 3 anime of all time, ever", kind = "anime", color = 1)
        val long = "That Time I Got Reincarnated as a Slime the Movie: Scarlet Bond and the Tears of the Azure Sea"
        shot(
            "lists-search-other",
            sampleListsUi(
                file.copy(
                    lists = file.lists.map { if (it.id == "anime") it.copy(name = "Anime I watched with Rita and Ana") else it } + top,
                    items = file.items + (1..5).map { Item("t$it", "top", "Mob film $it", status = STATE_DONE) } +
                        Item("t6", "top", long, status = STATE_ONGOING, record = SiteRecord(SOURCE_ANILIST, "9", originalTitle = "Mob")),
                ),
            ).copy(
                stack = listOf(ListsPage.OpenList("top")),
                searchUi = SearchUi(
                    query = "mob",
                    results = listOf(
                        Hit("Mob Psycho 100", SiteRecord(SOURCE_ANILIST, "21507", image = cover("a2"), year = 2016, subtitle = "Series · BONES")),
                        Hit(long, SiteRecord(SOURCE_ANILIST, "9", image = cover("r2"), year = 2022, subtitle = "Film · 8bit")),
                    ),
                    answered = "mob",
                ),
            ),
        )
    }

    @Test
    fun itemWatched() = shot("lists-item-watched", sampleListsUi().copy(stack = listOf(ListsPage.OpenList("anime"), ListsPage.OpenItem("a2"))))

    @Test
    fun searchingOffline() = shot(
        "lists-search-error",
        sampleListsUi().copy(
            stack = listOf(ListsPage.OpenList("movies")),
            searchUi = SearchUi(query = "dune", error = "No connection: try again when you're online.", answered = "dune"),
        ),
    )

    @Test
    fun simpleList() = shot("lists-simple", sampleListsUi().copy(stack = listOf(ListsPage.OpenList("shopping"))))

    @Test
    fun item() = shot("lists-item", sampleListsUi().copy(stack = listOf(ListsPage.OpenList("anime"), ListsPage.OpenItem("a1"))))

    @Test
    fun itemWithoutRecord() = shot("lists-item-no-record", sampleListsUi().copy(stack = listOf(ListsPage.OpenList("movies"), ListsPage.OpenItem("f7"))))

    @Test
    fun simpleItem() = shot("lists-item-simple", sampleListsUi().copy(stack = listOf(ListsPage.OpenList("shopping"), ListsPage.OpenItem("c4"))))

    @Test
    fun sharedText() = shot("lists-share", sampleListsUi().copy(shared = "Dune: Part Two (2024) https://letterboxd.com/film/dune-part-two/"))

    private fun shot(name: String, state: ListsUi) {
        rule.setContent { Screen(state) }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(File(dir, "$name.png"))
    }

    @Composable
    private fun Screen(state: ListsUi) {
        HealthSyncTheme {
            CompositionLocalProvider(LocalWebImages provides FakeCovers) {
                ListsScreen(state = state, on = object : ListsActions {}, onBack = {}, onClose = {})
            }
        }
    }

    companion object {
        private val dir = File("build/outputs/roborazzi")

        @JvmStatic
        @BeforeClass
        fun prepare() {
            dir.mkdirs()
        }
    }
}
