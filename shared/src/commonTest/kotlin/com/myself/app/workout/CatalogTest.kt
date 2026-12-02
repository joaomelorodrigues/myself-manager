package com.myself.app.workout

import com.myself.app.platform.readBundledTextBlocking
import com.myself.app.platform.systemFileSystem
import okio.Path.Companion.toPath
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** A few dataset records, the shape tools/catalog/build_catalog.py writes. */
internal const val SAMPLE_CATALOG = """
{"mediaBase":"https://example.com/videos/","exercises":[
 {"id":"0025","name":"barbell bench press","bodyPart":"chest","equipment":"barbell","target":"pectorals","secondary":["triceps","shoulders"],"steps":["Lie on the bench.","Press the bar up."],"media":"0025-EIeI8Vf"},
 {"id":"0043","name":"barbell full squat","bodyPart":"upper legs","equipment":"barbell","target":"glutes","secondary":["quadriceps","hamstrings","calves","core"],"steps":["Bar on the traps.","Sit back and down."],"media":"0043-qXTaZnJ"},
 {"id":"0289","name":"dumbbell bench press","bodyPart":"chest","equipment":"dumbbell","target":"pectorals","secondary":["triceps","shoulders"],"steps":["Lie down with dumbbells.","Press them up."],"media":"0289-SpYC0Kp"},
 {"id":"1368","name":"ez barbell curl","bodyPart":"upper arms","equipment":"ez barbell","target":"biceps","secondary":["forearms"],"steps":["Hold the bar.","Curl it up."],"media":"1368-AAAAAAA"},
 {"id":"1372","name":"barbell standing calf raise","bodyPart":"lower legs","equipment":"barbell","target":"calves","secondary":["ankles"],"steps":["Bar on the back.","Rise on your toes."],"media":"1372-BBBBBBB"},
 {"id":"0464","name":"front plank","bodyPart":"waist","equipment":"body weight","target":"abs","secondary":["shoulders","glutes"],"steps":["Forearms down.","Hold a straight line."],"media":"0464-CCCCCCC"},
 {"id":"3666","name":"walking on incline treadmill","bodyPart":"cardio","equipment":"leverage machine","target":"cardiovascular system","secondary":["quadriceps"],"steps":["Walk briskly."],"media":"3666-rjiM4L3"},
 {"id":"9999","name":"squat jump","bodyPart":"upper legs","equipment":"body weight","target":"quads","secondary":["glutes"],"steps":["Squat and jump."],"media":"9999-DDDDDDD"}
]}
"""

class CatalogTest {
    private val catalog = parseCatalog(SAMPLE_CATALOG)

    private fun ids(filter: CatalogFilter) = catalog.search(filter).map { it.id }

    @Test
    fun parsesTheFieldsTheAppNeeds() {
        assertEquals(8, catalog.size)
        assertEquals("https://example.com/videos/", catalog.mediaBase)
        val squat = assertNotNull(catalog.byId("0043"))
        assertEquals("Barbell full squat", squat.title)
        assertEquals("0043-qXTaZnJ.gif", squat.gif)
        assertEquals(listOf("Bar on the traps.", "Sit back and down."), squat.steps)
        assertEquals("0043", catalog.byGif("0043-qXTaZnJ.gif")?.id)
        assertNull(catalog.byId("nope"))
    }

    @Test
    fun portugueseLabelsForBodyPartEquipmentAndMuscles() {
        val squat = catalog.byId("0043")!!
        assertEquals("Pernas", bodyPartLabel(squat.bodyPart))
        assertEquals("Barra", equipmentLabel(squat.equipment))
        assertEquals("Glúteos", targetLabel(squat.target))
        assertEquals("quadríceps, isquiotibiais, gémeos, core", squat.secondaryLabel())
        assertEquals("Glúteos · Barra", squat.subtitle())
        // A value a newer dataset might bring shows as it comes.
        assertEquals("Sandbag", equipmentLabel("sandbag"))
    }

    @Test
    fun searchByEnglishName() {
        // "squat jump" starts with the word, "barbell full squat" only contains it.
        assertEquals(listOf("9999", "0043"), ids(CatalogFilter(query = "squat")))
        assertEquals(listOf("0025", "0289"), ids(CatalogFilter(query = "bench press")))
    }

    @Test
    fun searchByPortugueseWordsWithOrWithoutAccents() {
        assertEquals(listOf("0025", "0289"), ids(CatalogFilter(query = "peito")))
        assertEquals(listOf("0289"), ids(CatalogFilter(query = "halteres")))
        // Calves are the calf raise's target and one of the squat's other muscles.
        assertEquals(listOf("0043", "1372"), ids(CatalogFilter(query = "gemeos")))
        assertEquals(ids(CatalogFilter(query = "gemeos")), ids(CatalogFilter(query = "Gémeos")))
        assertEquals(listOf("0464"), ids(CatalogFilter(query = "abdominais")))
        // The app's own Portuguese name of a dataset exercise finds it too.
        assertTrue("0043" in ids(CatalogFilter(query = "agachamento com barra")))
    }

    @Test
    fun portugueseMovementNamesFindTheEnglishOnes() {
        // Every squat, not only the one the app's plans name in Portuguese.
        assertEquals(listOf("0043", "9999"), ids(CatalogFilter(query = "agachamento")))
        assertEquals(listOf("0464"), ids(CatalogFilter(query = "prancha")))
        assertEquals(listOf("0025", "0289"), ids(CatalogFilter(query = "supino")))
        assertEquals(listOf("1372"), ids(CatalogFilter(query = "gemeos em pe")))
        assertEquals(listOf(listOf("peso morto", "deadlift"), listOf("romeno")), searchWords("Peso morto romeno"))
        assertEquals(listOf(listOf("remada", "row"), listOf("sentado", "seated")), searchWords("remada sentado"))
    }

    @Test
    fun chipsOnlyOfferWhatTheOtherChoicesLeave() {
        assertEquals(listOf("Peito"), catalog.bodyPartOptions(CatalogFilter(equipment = "Halteres")).map { it.label })
        assertEquals(listOf("Glúteos", "Quadríceps", "Gémeos"), catalog.targetOptions(CatalogFilter(bodyPart = "Pernas")).map { it.label })
        // A chosen chip stays, even when the search leaves nothing for it.
        assertTrue("Kettlebell" !in catalog.equipmentOptions(CatalogFilter()).map { it.label })
        assertEquals(listOf("Barra"), catalog.equipmentOptions(CatalogFilter(query = "calf", equipment = "Barra")).map { it.label })
        assertEquals(listOf("Peito"), catalog.bodyPartOptions(CatalogFilter(query = "kettlebell", bodyPart = "Peito")).map { it.label })
    }

    @Test
    fun thousandsHaveASpace() {
        assertEquals("1 324", groupThousands(1324))
        assertEquals("324", groupThousands(324))
        assertEquals("12 000", groupThousands(12000))
    }

    @Test
    fun everyWordMustMatch() {
        assertEquals(listOf("0025"), ids(CatalogFilter(query = "peito barra")))
        assertTrue(ids(CatalogFilter(query = "peito kettlebell")).isEmpty())
    }

    @Test
    fun namesStartingWithTheQueryComeFirst() {
        val found = catalog.search(CatalogFilter(query = "barbell")).map { it.id }
        assertEquals("0025", found.first())
        assertTrue(found.indexOf("1368") > found.indexOf("1372"), "ez barbell curl only contains the word: $found")
    }

    @Test
    fun bodyPartChipsGroupUpperAndLower() {
        assertEquals(listOf("0043", "1372", "9999"), ids(CatalogFilter(bodyPart = "Pernas")).sorted())
        assertEquals(listOf("1368"), ids(CatalogFilter(bodyPart = "Braços")))
        assertEquals(listOf("3666"), ids(CatalogFilter(bodyPart = "Cardio")))
    }

    @Test
    fun equipmentChipsGroupTheBars() {
        assertEquals(listOf("0025", "0043", "1368", "1372"), ids(CatalogFilter(equipment = "Barra")).sorted())
        assertEquals(listOf("0464", "9999"), ids(CatalogFilter(equipment = "Peso corporal")).sorted())
        assertEquals(listOf("3666"), ids(CatalogFilter(equipment = "Máquina")))
    }

    @Test
    fun chipsAndSearchCombine() {
        assertEquals(listOf("0043"), ids(CatalogFilter(query = "squat", equipment = "Barra")))
        assertEquals(listOf("1372"), ids(CatalogFilter(bodyPart = "Pernas", equipment = "Barra", target = "Gémeos")))
        assertTrue(ids(CatalogFilter(bodyPart = "Peito", target = "Glúteos")).isEmpty())
        assertTrue(CatalogFilter(target = "Bíceps").active)
        assertTrue(!CatalogFilter().active)
    }

    @Test
    fun optionsOnlyListChipsWithExercises() {
        val bodies = catalog.bodyPartOptions().map { it.label }
        assertTrue("Pescoço" !in bodies)
        assertTrue("Pernas" in bodies)
        assertTrue("Kettlebell" !in catalog.equipmentOptions().map { it.label })
    }

    @Test
    fun aCatalogueExerciseBecomesAPlanExerciseInPortugueseWithEnglishSteps() {
        val calf = catalog.byId("1372")!!.toPlanExercise()
        assertEquals("Barbell standing calf raise", calf.pt)
        assertEquals("Gémeos", calf.target)
        assertEquals("Barra", calf.equip)
        assertEquals("1372-BBBBBBB.gif", calf.gif)
        assertTrue(calf.legs)
        assertEquals(listOf("Bar on the back.", "Rise on your toes."), calf.steps)
        assertTrue(!catalog.byId("0025")!!.toPlanExercise().legs)
    }

    @Test
    fun theBundledCatalogueHasEveryExerciseWithAThumbnail() {
        val onDisk = listOf(
            "src/commonMain/composeResources/files/catalog",
            "shared/src/commonMain/composeResources/files/catalog",
        ).map { it.toPath() }.firstOrNull { systemFileSystem.exists(it / "exercises.json") }
        val text = onDisk?.let { dir -> systemFileSystem.read(dir / "exercises.json") { readUtf8() } }
            ?: readBundledTextBlocking(CATALOG_PATH)
        val bundled = parseCatalog(text)
        assertEquals(1324, bundled.size)
        assertEquals(1324, bundled.exercises.map { it.id }.toSet().size)
        assertEquals(DATASET_MEDIA_BASE, bundled.mediaBase)
        bundled.exercises.forEach { exercise ->
            assertTrue(exercise.steps.isNotEmpty(), exercise.id)
            assertTrue(exercise.name.isNotBlank(), exercise.id)
            // Every value has its Portuguese label (none falls back to English).
            assertTrue(EQUIPMENT_FILTERS.any { exercise.equipment in it.values }, exercise.equipment)
            assertTrue(BODY_PART_FILTERS.any { exercise.bodyPart in it.values }, exercise.bodyPart)
            assertTrue(TARGET_FILTERS.any { exercise.target in it.values }, exercise.target)
            exercise.secondary.forEach { assertTrue(muscleLabel(it) != it || it == "core", it) }
            if (onDisk != null) assertTrue(systemFileSystem.exists(onDisk / "thumbs" / "${exercise.media}.jpg"), exercise.media)
        }
        // Every animation the plans bundle is in the catalogue, under the same file name.
        val planned = ALL_PROGRAMS.flatMap { p -> p.days.flatMap { it.allExercises() } }.map { it.gif }.filter { it.isNotBlank() }.toSet()
        planned.forEach { gif -> assertNotNull(bundled.byGif(gif), gif) }
    }
}
