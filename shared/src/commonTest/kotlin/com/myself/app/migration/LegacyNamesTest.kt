package com.myself.app.migration

import com.myself.app.installModules
import com.myself.app.lists.ListsBackup
import com.myself.app.lists.ListsStore
import com.myself.app.lists.SOURCE_TMDB_MOVIE
import com.myself.app.lists.STATE_DONE
import com.myself.app.lists.STATE_ONGOING
import com.myself.app.mind.MindBackup
import com.myself.app.mind.MindStore
import com.myself.app.nas.NamedBytes
import com.myself.app.nas.NasUploadSession
import com.myself.app.nas.SynologyUploadFailed
import com.myself.app.nas.UploadOneResult
import com.myself.app.network.NetworkBackup
import com.myself.app.network.NetworkStore
import com.myself.app.nutri.FREE_MODE
import com.myself.app.nutri.NutriBackupSection
import com.myself.app.platform.MemoryPrefs
import com.myself.app.platform.exists
import com.myself.app.platform.mkdirs
import com.myself.app.platform.writeText
import com.myself.app.settings.encodeBackup
import com.myself.app.settings.parseBackup
import com.myself.app.tasks.TasksBackup
import com.myself.app.tasks.TasksStore
import com.myself.app.testing.restoreFileSystem
import com.myself.app.testing.useFakeFileSystem
import com.myself.app.workout.CustomPlanRegistry
import com.myself.app.workout.CustomPlanStore
import com.myself.app.workout.HOME_PLAN_ID
import com.myself.app.workout.WorkoutBackupSection
import com.myself.app.workout.WorkoutStore
import com.myself.app.workout.programById
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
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
        assertEquals(FREE_MODE, old.valueOf(NutriBackupSection)?.choices?.values?.single()?.mode)
        assertEquals(listOf("2026-11-16|free|0|r1"), old.valueOf(NutriBackupSection)?.eaten)

        val text = encodeBackup(old)
        listOf("\"workouts\"", "\"mind\"", "\"network\"", "\"tasks\"", "\"lists\"", "\"kind\"").forEach { assertTrue(it in text, it) }
        listOf("\"treinos\"", "\"mente\"", "\"rede\"", "\"tarefas\"", "\"listas\"", "\"modelo\"").forEach { assertFalse(it in text, it) }
        assertEquals(old, parseBackup(text))
    }

    @Test
    fun reminderAndNutritionPreferencesTakeTheirNewNames() {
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

        val nutri = MemoryPrefs()
        nutri.edit()
            .putStringSet("eaten", setOf("2026-11-16|livre|0|r1", "2026-11-17|14:10|0|r2"))
            .putString("choices", """{"2026-11-16":{"mode":"livre","start":"12:00"}}""")
            .commit()
        migrateNutriPrefs(nutri, "eaten", "choices")
        assertEquals(setOf("2026-11-16|free|0|r1", "2026-11-17|14:10|0|r2"), nutri.getStringSet("eaten", null))
        assertFalse(nutri.getString("choices", null).orEmpty().contains("livre"))
    }

    @Test
    fun theNasFoldersAndTheirFilesTakeTheirNewNames() = runTest {
        val nas = FakeNas(
            mutableMapOf(
                "Treinos" to mutableListOf("treino_2026-11-16_A.json", "notes.txt"),
                "Mente" to mutableListOf("mente_2026-11-16.json"),
                "Nutricao" to mutableListOf("plano_nutricao.json", "fasting_choices.json"),
                "Nutrition" to mutableListOf(),
                "Samsung Health" to mutableListOf("health_2026-11-16.json"),
            ),
        )
        renameNasFolders(nas)
        assertEquals<List<String>?>(listOf("workout_2026-11-16_A.json", "notes.txt"), nas.folders["Workouts"])
        assertEquals<List<String>?>(listOf("mind_2026-11-16.json"), nas.folders["Mind"])
        assertNull(nas.folders["Treinos"])
        assertNull(nas.folders["Mente"])
        // Nutrition was already there: the old folder stays, and its plan is still read from it.
        assertEquals<List<String>?>(listOf("plano_nutricao.json", "fasting_choices.json"), nas.folders["Nutricao"])
        assertEquals(listOf("Nutricao/plano_nutricao.json"), legacyNasFiles(nas, NUTRI_NAS_RENAME))
        assertEquals(emptyList(), legacyNasFiles(nas, WORKOUT_NAS_RENAME))
        assertEquals<List<String>?>(listOf("health_2026-11-16.json"), nas.folders["Samsung Health"])
    }

    @Test
    fun aRenameTheNasRefusesIsSkipped() = runTest {
        val nas = FakeNas(mutableMapOf("Treinos" to mutableListOf("treino_a.json")), refuse = setOf("Treinos"))
        renameNasFolders(nas)
        assertEquals<List<String>?>(listOf("treino_a.json"), nas.folders["Treinos"])
        assertEquals(listOf("Treinos/treino_a.json"), legacyNasFiles(nas, WORKOUT_NAS_RENAME))
    }

    /** A base folder on the NAS: its subfolders and their files. */
    private class FakeNas(
        val folders: MutableMap<String, MutableList<String>>,
        private val refuse: Set<String> = emptySet(),
    ) : NasUploadSession {
        override val deviceId: String? = null
        override suspend fun upload(file: NamedBytes) = UploadOneResult(file.fileName, success = true)
        override suspend fun listNames(): List<String> = emptyList()
        override suspend fun listNames(subfolder: String): List<String> = folders[subfolder].orEmpty().toList()
        override suspend fun listFolders(): List<String> = folders.keys.toList()
        override suspend fun download(name: String): String = error("not used")
        override suspend fun close() = Unit

        override suspend fun rename(path: String, newName: String) {
            if (path in refuse) throw SynologyUploadFailed(105, "refused", transient = false)
            val folder = path.substringBefore('/', "")
            if (folder.isEmpty()) {
                if (newName in folders) throw SynologyUploadFailed(414, "exists", transient = false)
                folders[newName] = folders.remove(path)!!
            } else {
                val files = folders.getValue(folder)
                files[files.indexOf(path.substringAfter('/'))] = newName
            }
        }
    }
}
