package com.myself.app.listas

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
import com.myself.app.ui.theme.HealthSyncTheme
import org.junit.BeforeClass
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Covers for screenshots: a gradient per address, drawn here instead of downloaded. */
internal object FakeCapas : CapaLoader {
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

private fun cover(name: String) = "https://capas.test/$name.jpg"

/** Films, anime, books and a shopping list: every kind of card on the start page. */
internal fun sampleListas(): ListasFile {
    val filmes = Lista("filmes", "Filmes", modelo = "filmes", color = 5, addAs = ESTADO_FEITO)
    val anime = Lista("anime", "Anime", modelo = "anime", color = 2)
    val livros = Lista("livros", "Livros 2026", modelo = "livros", color = 4)
    val compras = Lista("compras", "Compras", color = 3)
    val jogos = Lista("jogos", "Jogos", modelo = "jogos", color = 0)
    fun film(id: String, title: String, year: Int, by: String, status: String, rating: Int? = null, added: String) = Item(
        id, "filmes", title, status = status, rating = rating, addedOn = added, doneOn = if (status == ESTADO_FEITO) added else null,
        ficha = Ficha(FONTE_WIKIPEDIA, "pt:$id", image = cover(id), year = year, subtitle = by),
    )
    return ListasFile(
        lists = listOf(filmes, anime, compras, livros, jogos),
        items = listOf(
            film("f1", "Dune: Part Two", 2024, "Denis Villeneuve", ESTADO_FEITO, 5, "2026-11-28"),
            film("f2", "Perfect Days", 2023, "Wim Wenders", ESTADO_FEITO, 4, "2026-11-20"),
            film("f3", "Aftersun", 2022, "Charlotte Wells", ESTADO_QUERO, added = "2026-11-18"),
            film("f4", "Past Lives", 2023, "Celine Song", ESTADO_FEITO, 5, "2026-11-02"),
            film("f5", "O Padrinho", 1972, "Francis Ford Coppola", ESTADO_FEITO, 5, "2026-10-21"),
            film("f6", "Anatomia de uma Queda", 2023, "Justine Triet", ESTADO_QUERO, added = "2026-10-12"),
            Item("f7", "filmes", "Aquele filme que a Rita disse", status = ESTADO_QUERO, addedOn = "2026-10-02"),
            Item(
                "a1", "anime", "Frieren: Beyond Journey’s End", status = ESTADO_AGORA, progress = 19, addedOn = "2026-11-25",
                ficha = Ficha(
                    FONTE_ANILIST, "154587", url = "https://anilist.co/anime/154587", image = cover("a1"), year = 2023,
                    subtitle = "Série · MADHOUSE", originalTitle = "Sousou no Frieren", total = 28,
                    genres = listOf("Adventure", "Drama", "Fantasy"),
                    synopsis = "The adventure is over but life goes on for an elf mage just beginning to learn what living is all about. " +
                        "Elf mage Frieren and her courageous fellow adventurers have defeated the Demon King and brought peace to the land. " +
                        "But Frieren will long outlive the rest of her former party.",
                ),
            ),
            Item("a2", "anime", "Mob Psycho 100", status = ESTADO_FEITO, rating = 5, addedOn = "2026-10-01", ficha = Ficha(FONTE_ANILIST, "21507", image = cover("a2"), year = 2016, total = 12)),
            Item("a3", "anime", "Vinland Saga", status = ESTADO_QUERO, addedOn = "2026-09-01", ficha = Ficha(FONTE_ANILIST, "101348", image = cover("a3"), year = 2019, total = 24)),
            Item("c1", "compras", "Leite"),
            Item("c2", "compras", "Pão de forma"),
            Item("c3", "compras", "Café em grão"),
            Item(
                "c4", "compras", "Panela de ferro fundido", addedOn = "2026-11-30",
                ficha = Ficha(FONTE_LINK, url = "https://www.ikea.com/pt/pt/p/panela", image = cover("c4"), subtitle = "IKEA"),
            ),
            Item("c5", "compras", "Ovos", done = true, doneOn = "2026-11-30"),
            Item("c6", "compras", "Azeite", done = true, doneOn = "2026-11-29"),
            Item("l1", "livros", "The Name of the Wind", status = ESTADO_AGORA, progress = 212, addedOn = "2026-11-01", ficha = Ficha(FONTE_OPENLIBRARY, "OL8479867W", image = cover("l1"), year = 2007, subtitle = "Patrick Rothfuss", total = 736)),
            Item("l2", "livros", "Pedro Páramo", status = ESTADO_FEITO, rating = 4, addedOn = "2026-10-01", ficha = Ficha(FONTE_OPENLIBRARY, "OL1W", image = cover("l2"), year = 1955, subtitle = "Juan Rulfo")),
        ),
    )
}

internal fun sampleListasUi(file: ListasFile = sampleListas()) = ListasUi(lists = file.lists, items = file.items)

private val animeResults = listOf(
    Achado("Frieren: Beyond Journey’s End", Ficha(FONTE_ANILIST, "154587", image = cover("a1"), year = 2023, subtitle = "Série · MADHOUSE", originalTitle = "Sousou no Frieren", total = 28)),
    Achado("Sousou no Frieren 2nd Season", Ficha(FONTE_ANILIST, "182255", image = cover("r2"), year = 2026, subtitle = "Série · MADHOUSE")),
    Achado("Frieren: ●● no Mahou", Ficha(FONTE_ANILIST, "170068", image = cover("r3"), year = 2023, subtitle = "Série curta")),
)

/** Screenshots of Listas. Images land in shared/build/outputs/roborazzi. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w390dp-h844dp-xhdpi", application = android.app.Application::class)
class ListasShots {
    @get:Rule
    val rule = createComposeRule()

    @Test
    fun vazio() = shot("listas-vazio", ListasUi())

    @Test
    fun inicio() = shot("listas-inicio", sampleListasUi())

    @Test
    fun colecao() = shot("listas-colecao", sampleListasUi().copy(stack = listOf(ListasPage.Aberta("filmes"))))

    @Test
    fun colecaoFiltrada() = shot("listas-colecao-vistos", sampleListasUi().copy(stack = listOf(ListasPage.Aberta("filmes")), filter = ESTADO_FEITO))

    @Test
    fun colecaoVazia() = shot("listas-colecao-vazia", sampleListasUi().copy(stack = listOf(ListasPage.Aberta("jogos"))))

    @Test
    fun procurar() = shot(
        "listas-procurar",
        sampleListasUi().copy(
            stack = listOf(ListasPage.Aberta("anime")),
            busca = Busca(query = "frieren", results = animeResults, answered = "frieren"),
        ),
    )

    @Test
    fun procurarSemLigacao() = shot(
        "listas-procurar-erro",
        sampleListasUi().copy(
            stack = listOf(ListasPage.Aberta("filmes")),
            busca = Busca(query = "duna", error = "Sem ligação: tenta de novo quando houver internet.", answered = "duna"),
        ),
    )

    @Test
    fun simples() = shot("listas-simples", sampleListasUi().copy(stack = listOf(ListasPage.Aberta("compras"))))

    @Test
    fun item() = shot("listas-item", sampleListasUi().copy(stack = listOf(ListasPage.Aberta("anime"), ListasPage.Detalhe("a1"))))

    @Test
    fun itemSemFicha() = shot("listas-item-sem-ficha", sampleListasUi().copy(stack = listOf(ListasPage.Aberta("filmes"), ListasPage.Detalhe("f7"))))

    @Test
    fun itemSimples() = shot("listas-item-simples", sampleListasUi().copy(stack = listOf(ListasPage.Aberta("compras"), ListasPage.Detalhe("c4"))))

    @Test
    fun partilha() = shot("listas-partilha", sampleListasUi().copy(shared = "Dune: Part Two (2024) https://letterboxd.com/film/dune-part-two/"))

    private fun shot(name: String, state: ListasUi) {
        rule.setContent { Screen(state) }
        rule.waitForIdle()
        rule.onRoot().captureRoboImage(File(dir, "$name.png"))
    }

    @Composable
    private fun Screen(state: ListasUi) {
        HealthSyncTheme {
            CompositionLocalProvider(LocalCapas provides FakeCapas) {
                ListasScreen(state = state, on = object : ListasActions {}, onBack = {}, onClose = {})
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
