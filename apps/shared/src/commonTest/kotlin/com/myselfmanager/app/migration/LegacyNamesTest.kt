package com.myselfmanager.app.migration

import com.myselfmanager.app.installModules
import com.myselfmanager.app.lists.ListsBackup
import com.myselfmanager.app.lists.ListsStore
import com.myselfmanager.app.lists.SOURCE_TMDB_MOVIE
import com.myselfmanager.app.lists.STATE_DONE
import com.myselfmanager.app.lists.STATE_ONGOING
import com.myselfmanager.app.mind.MindBackup
import com.myselfmanager.app.mind.MindStore
import com.myselfmanager.app.network.NetworkBackup
import com.myselfmanager.app.network.NetworkStore
import com.myselfmanager.app.platform.MemoryPrefs
import com.myselfmanager.app.platform.exists
import com.myselfmanager.app.platform.mkdirs
import com.myselfmanager.app.platform.writeText
import com.myselfmanager.app.settings.encodeBackup
import com.myselfmanager.app.settings.parseBackup
import com.myselfmanager.app.tasks.TasksBackup
import com.myselfmanager.app.tasks.TasksStore
import com.myselfmanager.app.testing.restoreFileSystem
import com.myselfmanager.app.testing.useFakeFileSystem
import com.myselfmanager.app.workout.CustomPlanRegistry
import com.myselfmanager.app.workout.CustomPlanStore
import com.myselfmanager.app.workout.HOME_PLAN_ID
import com.myselfmanager.app.workout.WorkoutBackupSection
import com.myselfmanager.app.workout.WorkoutStore
import com.myselfmanager.app.workout.programById
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.datetime.LocalDate

/** Data saved by a version from before December 2026, with its Portuguese names, still loads. */
class LegacyNamesTest {
    // The app installs its modules as it starts; a test without the app does it here.
    init {
        installModules()
    }

    @AfterTest
    fun tearDown() {
        restoreFileSystem()
        CustomPlanRegistry.clear()
    }

    @Test
    fun oldFilesMoveToTheirNewNamesAndTheirIdsReadInEnglish() {
        val root = useFakeFileSystem()
        (root / "treinos").mkdirs()
        (root / "treinos" / "treino_2026-11-16_U1.json").writeText(
            """{"date":"2026-11-16","week":1,"day":"U1","finishedAt":"x","planId":"meu-abc","planName":"O meu plano"}""",
        )
        (root / "treino-planos.json").writeText(
            """{"version":1,"plans":[{"id":"meu-abc","name":"O meu plano","days":[{"id":"U1","label":"Treino A","items":[]}]}]}""",
        )
        (root / "treino-active.json").writeText("""{"planId":"meu-abc","start":"2026-11-16"}""")
        (root / "tarefas").mkdirs()
        (root / "tarefas" / "tarefas.json").writeText(
            """{"tasks":[{"id":"t1","name":"Pagar","due":"2026-11-20","repeat":"semana","priority":"alta"}]}""",
        )
        (root / "listas").mkdirs()
        (root / "listas" / "listas.json").writeText(
            """{"lists":[{"id":"l1","name":"Filmes","modelo":"filmes","addAs":"agora","sort":"titulo"}],""" +
                """"items":[{"id":"i1","listId":"l1","title":"Dune","status":"feito","ficha":{"source":"tmdb-filme","sourceId":"1"}}]}""",
        )
        (root / "mente").mkdirs()
        (root / "mente" / "history.json").writeText(
            """{"attempts":[{"exercise":"jogo-tom","at":"2026-11-12T10:00:00Z","score":1.0,"detail":"","level":1}],""" +
                """"games":{"jogo-eco":{"points":3}},"notes":[{"id":"n1","kind":"gratidao","at":"2026-11-12","body":"sol"}]}""",
        )
        (root / "rede").mkdirs()
        (root / "rede" / "people.json").writeText("""{"people":[{"id":"p1","name":"Ana"}]}""")

        val workouts = WorkoutStore(root)
        assertEquals("my-abc", workouts.readActive(LocalDate(2026, 11, 20))?.planId)
        assertEquals(listOf("my-abc"), workouts.list().map { it.planId })
        assertTrue((root / "workouts" / "workout_2026-11-16_U1.json").exists())
        assertFalse((root / "treinos").exists())
        assertTrue((root / "workout-plans.json").exists())
        assertTrue((root / "workout-active.json").exists())

        val task = TasksStore(root).read().tasks.single()
        assertEquals("weekly" to "high", task.repeat to task.priority)

        val lists = ListsStore(root).read()
        assertEquals(Triple("movies", STATE_ONGOING, "title"), lists.lists.single().let { Triple(it.kind, it.addAs, it.sort) })
        assertEquals(STATE_DONE, lists.items.single().status)
        assertEquals(SOURCE_TMDB_MOVIE, lists.items.single().record?.source)

        val mind = MindStore(root).read()
        assertEquals("game-tone", mind.attempts.single().exercise)
        assertEquals(setOf("game-echo"), mind.games.keys)
        assertEquals("gratitude", mind.notes.single().kind)

        assertEquals(listOf("Ana"), NetworkStore(root).list().map { it.name })
        listOf("tarefas", "listas", "mente", "rede", "treino-active.json", "treino-planos.json").forEach {
            assertFalse((root / it).exists(), it)
        }
    }

    @Test
    fun aPlanAndWorkoutsSavedWithPortugueseTextReadInEnglish() {
        val root = useFakeFileSystem()
        (root / "workout-plans.json").writeText(
            """{"version":1,"plans":[{"id":"meu-abc","name":"O meu plano","days":[{"id":"U1","label":"Treino A","items":[""" +
                """{"exerciseId":"0001","name":"3/4 sit-up","datasetName":"3/4 sit-up","target":"Abdominais","secondary":"flexores da anca, lombar",""" +
                """"equip":"Peso corporal","reps":"30 s por lado","rest":"60 s"},""" +
                """{"exerciseId":"0314","name":"Supino inclinado com halteres","datasetName":"dumbbell incline bench press",""" +
                """"target":"Peitorais","secondary":"ombros, tríceps","equip":"Halteres","steps":["Deita-te no banco."],"reps":"8/lado"}]},""" +
                """{"id":"U2","label":"Pernas e glúteos","items":[]}]}]}""",
        )
        val plan = CustomPlanStore(root).all().single()
        assertEquals("My plan", plan.name)
        assertEquals(listOf("Workout A", "Pernas e glúteos"), plan.days.map { it.label })
        val (sitUp, press) = plan.days.first().items
        assertEquals(listOf("Abs", "hip flexors, lower back", "Body weight", "30 s per side"), listOf(sitUp.target, sitUp.secondary, sitUp.equip, sitUp.reps))
        // A catalogue exercise keeps its name and steps; one copied from a built-in plan takes the plan's English.
        assertEquals("3/4 sit-up", sitUp.name)
        assertEquals("Incline dumbbell press", press.name)
        assertTrue(press.steps.size > 1 && "Deita-te no banco." !in press.steps)
        assertEquals(listOf("Chest", "shoulders, triceps", "Dumbbells", "8/side"), listOf(press.target, press.secondary, press.equip, press.reps))

        (root / "workouts").mkdirs()
        (root / "workouts" / "workout_2026-11-13_GC.json").writeText(
            """{"date":"2026-11-13","week":1,"day":"GC","planId":"ginasio-12","planName":"Corpo inteiro no ginásio","exercises":[""" +
                """{"id":"0314","name":"Supino inclinado com halteres","datasetName":"dumbbell incline bench press","sets":[]},""" +
                """{"id":"0739","name":"Leg press 45°","datasetName":"sled 45° leg press","sets":[]}]}""",
        )
        (root / "workouts" / "workout_2026-11-25_U1.json").writeText(
            """{"date":"2026-11-25","week":1,"day":"U1","planId":"meu-abc","planName":"Plano do João","exercises":[""" +
                """{"id":"0001","name":"3/4 sit-up","datasetName":"3/4 sit-up","sets":[]}]}""",
        )
        val (gym, mine) = WorkoutStore(root).list().sortedBy { it.date }
        assertEquals("gym-12", gym.planId)
        assertEquals(programById("gym-12").name, gym.planName)
        assertEquals(listOf("Incline dumbbell press", "Leg press 45°"), gym.exercises.map { it.name })
        // A plan of yours keeps the name you gave it.
        assertEquals("Plano do João" to listOf("3/4 sit-up"), mine.planName to mine.exercises.map { it.name })
    }

    @Test
    fun aFileAlreadyUnderItsNewNameIsNeverOverwritten() {
        val root = useFakeFileSystem()
        (root / "treino-active.json").writeText("""{"planId":"meu-old","start":"2026-11-09"}""")
        (root / "workout-active.json").writeText("""{"planId":"my-new","start":"2026-11-16"}""")
        migrateLegacyFiles(root)
        assertTrue((root / "treino-active.json").exists())
        assertTrue((root / "workout-active.json").exists())
    }

    @Test
    fun retiredPlansAndYourPlansAnswerToTheirOldIds() {
        assertEquals("gym-12", englishPlanId("ginasio-12"))
        assertEquals("home-strength", englishPlanId("casa-forca"))
        assertEquals("my-x1", englishPlanId("meu-x1"))
        assertEquals("upper-lower", englishPlanId("upper-lower"))
        assertEquals("home-strength", programById("casa-forca").id)
        assertEquals(HOME_PLAN_ID, programById("casa-velho").id)
    }

    @Test
    fun anOldBackupImportsWithEnglishNamesAndANewOneIsWrittenInEnglish() {
        val old = parseBackup(
            """{"version":2,"treinos":[{"date":"2026-11-16","week":1,"day":"A","planId":"corpo-12"}],""" +
                """"mente":{"attempts":[{"exercise":"respirar","at":"2026-11-12T10:00:00Z","score":1.0,"detail":"","level":1}]},""" +
                """"rede":[{"id":"p1","name":"Ana"}],"activePlan":{"planId":"meu-abc","start":"2026-11-16"},""" +
                """"tarefas":{"tasks":[{"id":"t1","name":"x","repeat":"dia"}]},""" +
                """"listas":{"lists":[{"id":"l1","name":"Livros","modelo":"livros"}]},""" +
                """"nutri":{"choices":{"2026-11-16":{"mode":"livre"}},"eaten":["2026-11-16|livre|0|r1"]}}""",
        )
        assertEquals("full-body-12", old.valueOf(WorkoutBackupSection)?.workouts?.single()?.planId)
        assertEquals("breathe", old.valueOf(MindBackup)?.attempts?.single()?.exercise)
        assertEquals("Ana", old.valueOf(NetworkBackup)?.single()?.name)
        assertEquals("my-abc", old.valueOf(WorkoutBackupSection)?.activePlan?.planId)
        assertEquals("daily", old.valueOf(TasksBackup)?.tasks?.single()?.repeat)
        assertEquals("books", old.valueOf(ListsBackup)?.lists?.single()?.kind)

        val text = encodeBackup(old)
        listOf("\"workouts\"", "\"mind\"", "\"network\"", "\"tasks\"", "\"lists\"", "\"kind\"").forEach { assertTrue(it in text, it) }
        // Nutrition's field is left out: the module is gone.
        listOf("\"treinos\"", "\"mente\"", "\"rede\"", "\"tarefas\"", "\"listas\"", "\"modelo\"", "\"nutri\"").forEach { assertFalse(it in text, it) }
        assertEquals(old, parseBackup(text))
    }

    @Test
    fun reminderPreferencesTakeTheirNewNames() {
        val reminders = MemoryPrefs()
        reminders.edit().putBoolean("mente", true).putInt("menteHour", 7).putInt("bemestarMinute", 15).putBoolean("wellbeing", false)
            .putBoolean("bemestar", true).commit()
        migrateReminderPrefs(reminders)
        assertTrue(reminders.getBoolean("mind", false))
        assertEquals(7, reminders.getInt("mindHour", 0))
        assertEquals(15, reminders.getInt("wellbeingMinute", 0))
        // A value already under the new key wins.
        assertFalse(reminders.getBoolean("wellbeing", true))
        listOf("mente", "menteHour", "bemestar", "bemestarMinute").forEach { assertFalse(reminders.contains(it), it) }
    }
}
