package com.myself.app.treino

import com.myself.app.platform.PlatformContext
import com.myself.app.platform.filesPath
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpStatusCode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking
import kotlinx.io.IOException
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.File
import javax.imageio.ImageIO

/** Test helpers for "Criar o meu plano" on Robolectric: the real catalogue, no network. */
object CustomPlanFixtures {
    private val resources: File by lazy {
        listOf("src/commonMain/composeResources/files", "shared/src/commonMain/composeResources/files").map(::File).first { it.isDirectory }
    }

    /** A GIF from the app, for a download whose still cannot be turned into one. */
    private val anyGif: ByteArray by lazy { File(resources, "gifs/0001-2gPfomN.gif").readBytes() }

    /**
     * What "GitHub" answers for `<media>.gif`: a one-frame GIF of that exercise's own thumbnail, so
     * the screenshots show the right exercise (the tests never reach GitHub).
     */
    private fun gifFor(url: String): ByteArray = runCatching {
        val media = url.substringAfterLast('/').substringBeforeLast('.')
        val still = ImageIO.read(File(resources, "catalog/thumbs/$media.jpg"))
        val rgb = BufferedImage(still.width, still.height, BufferedImage.TYPE_INT_RGB).also { it.graphics.drawImage(still, 0, 0, null) }
        ByteArrayOutputStream().also { out -> check(ImageIO.write(rgb, "gif", out)) }.toByteArray()
    }.getOrDefault(anyGif)

    fun catalog(): ExerciseCatalog = runBlocking { Catalog.get() }

    /** Downloads succeed at once ([online]) or fail as without a connection. */
    fun installGifs(context: PlatformContext, online: Boolean): GifCache {
        val engine = MockEngine { request ->
            if (!online) throw IOException("Sem rede")
            respond(gifFor(request.url.toString()), HttpStatusCode.OK)
        }
        val cache = GifCache(
            root = context.filesPath,
            client = HttpClient(engine) { expectSuccess = false },
            scope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
        )
        ExerciseGifs.install(cache)
        return cache
    }

    private fun item(catalog: ExerciseCatalog, id: String, sets: Int, reps: String, rest: String, note: String = "") =
        catalog.byId(id)!!.toCustomItem().copy(sets = sets, reps = reps, rest = rest, note = note)

    /** Three days from the catalogue, some animations bundled and some not (goblet squats, swing). */
    fun plan(catalog: ExerciseCatalog = catalog()): CustomPlan = CustomPlan(
        id = "meu-forca3d",
        name = "Força 3 dias",
        weeks = 8,
        days = listOf(
            CustomDay(
                "Uforca1", 1, "Treino A",
                listOf(
                    item(catalog, "0534", 4, "8–10", "90 s", note = "Desce até a anca passar os joelhos."),
                    item(catalog, "0025", 3, "8–10", "2 min"),
                    item(catalog, "0861", 3, "10–12", "90 s"),
                    item(catalog, "0334", 3, "12–15", "60 s"),
                ),
            ),
            CustomDay(
                "Uforca2", 3, "Treino B",
                listOf(
                    item(catalog, "1459", 3, "8–10", "2 min"),
                    item(catalog, "0198", 3, "10–12", "90 s"),
                    item(catalog, "0549", 4, "30 s", "45 s"),
                ),
            ),
            CustomDay(
                "Uforca3", 5, "Treino C",
                listOf(
                    item(catalog, "0314", 3, "8–10", "90 s"),
                    item(catalog, "1760", 3, "10–12", "90 s"),
                    item(catalog, "0313", 3, "10–12", "60 s"),
                ),
            ),
        ),
    )
}
