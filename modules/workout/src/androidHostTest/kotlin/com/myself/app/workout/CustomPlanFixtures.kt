package com.myself.app.workout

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

/** Test helpers for creating your own plan on Robolectric: the real catalogue, no network. */
object CustomPlanFixtures {
    private val resources: File by lazy {
        listOf("../../core/src/commonMain/composeResources/files", "core/src/commonMain/composeResources/files").map(::File).first { it.isDirectory }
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

    /**
     * A plan of yours with the workouts, exercises and week-1 doses of [program] (the gym or home
     * plan that left the app), in the same order, keeping their day ids.
     */
    fun copyOf(program: TrainingProgram, id: String = "my-copy"): CustomPlan = CustomPlan(
        id = id,
        name = program.name,
        weeks = program.weeks,
        days = program.days.map { day ->
            CustomDay(
                id = day.id,
                label = day.label,
                easy = day.zone2,
                items = exercisesFor(program, day.id, 1).distinctBy { it.id }.map { exercise ->
                    val rx = prescriptionFor(program, 1, exercise, light = false)
                    CustomItem(
                        exerciseId = exercise.id,
                        name = exercise.title,
                        datasetName = exercise.name,
                        target = exercise.target,
                        secondary = exercise.secondary,
                        equip = exercise.equip,
                        steps = exercise.steps,
                        gif = exercise.gif,
                        legs = exercise.legs,
                        sets = rx.sets,
                        reps = rx.reps,
                        rest = rx.rest,
                        rpe = rx.rpe,
                        note = exercise.note.orEmpty(),
                    )
                },
            )
        },
    )

    /** Saves [plan] on the phone and makes it the active plan from [start]. */
    fun activate(context: PlatformContext, plan: CustomPlan, start: kotlinx.datetime.LocalDate) {
        CustomPlanStore(context.filesPath).save(plan)
        WorkoutStore(context.filesPath).writeActive(ActivePlan(plan.id, start.toString()))
    }

    /** Downloads succeed at once ([online]) or fail as without a connection. */
    fun installGifs(context: PlatformContext, online: Boolean): GifCache {
        val engine = MockEngine { request ->
            if (!online) throw IOException("No network")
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

    /** Three workouts from the catalogue, some animations bundled and some not (goblet squats, swing). */
    fun plan(catalog: ExerciseCatalog = catalog()): CustomPlan = CustomPlan(
        id = "my-strength3d",
        name = "Strength 3 days",
        weeks = 8,
        days = listOf(
            CustomDay(
                "Uforca1", "Workout A",
                listOf(
                    item(catalog, "0534", 4, "8–10", "90 s", note = "Go down until your hips pass your knees."),
                    item(catalog, "0025", 3, "8–10", "2 min"),
                    item(catalog, "0861", 3, "10–12", "90 s"),
                    item(catalog, "0334", 3, "12–15", "60 s"),
                ),
            ),
            CustomDay(
                "Uforca2", "Workout B",
                listOf(
                    item(catalog, "1459", 3, "8–10", "2 min"),
                    item(catalog, "0198", 3, "10–12", "90 s"),
                    item(catalog, "0549", 4, "30 s", "45 s"),
                ),
            ),
            CustomDay(
                "Uforca3", "Workout C",
                listOf(
                    item(catalog, "0314", 3, "8–10", "90 s"),
                    item(catalog, "1760", 3, "10–12", "90 s"),
                    item(catalog, "0313", 3, "10–12", "60 s"),
                ),
            ),
        ),
    )
}
