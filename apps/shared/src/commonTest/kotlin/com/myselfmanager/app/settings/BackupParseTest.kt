package com.myselfmanager.app.settings

import com.myselfmanager.app.installModules
import com.myselfmanager.app.meals.MealsBackup
import com.myselfmanager.app.workout.WorkoutBackupSection
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail

class BackupParseTest {
    // The app installs its modules as it starts; a test without the app does it here.
    init {
        installModules()
    }

    private fun rejected(text: String): String {
        try {
            parseBackup(text)
        } catch (e: BackupRejected) {
            return e.message.orEmpty()
        }
        fail("expected the file to be refused")
    }

    @Test
    fun notJsonIsRefused() {
        assertTrue(rejected("hello").contains("not a Myself Manager backup"))
        assertTrue(rejected("[1,2]").contains("not a Myself Manager backup"))
    }

    @Test
    fun missingVersionIsRefused() {
        assertTrue(rejected("""{"workouts": []}""").contains("not a Myself Manager backup"))
    }

    @Test
    fun newerVersionAsksForAnUpdate() {
        assertTrue(rejected("""{"version": 99, "workouts": []}""").contains("Update"))
    }

    @Test
    fun emptyObjectIsRefused() {
        assertTrue(rejected("""{"version": 2}""").contains("empty"))
    }

    @Test
    fun brokenFieldIsRefused() {
        assertTrue(rejected("""{"version": 2, "workouts": "x"}""").contains("damaged"))
    }

    @Test
    fun versionOneKeepsPlanAndMealsUntouched() {
        val file = parseBackup("""{"version": 1, "profile": {"name": "Alex"}, "workouts": []}""")
        assertEquals("Alex", file.profile?.name)
        assertNull(file.valueOf(WorkoutBackupSection)?.activePlan)
        assertNull(file.valueOf(MealsBackup))
    }

    @Test
    fun oldBackupWithTennisDaysAndNutritionStillImports() {
        // Nutrition's field, from before the module was removed, is left out.
        val file = parseBackup(
            """{"version": 2, "profile": {"name": "Alex"}, "tennisDays": [3, 5], "workouts": [], "network": [], "nutri": {"choices": {}, "eaten": []}}""",
        )
        assertEquals("Alex", file.profile?.name)
        assertEquals(0, file.valueOf(WorkoutBackupSection)?.workouts?.size)
    }

    @Test
    fun summaryCountsWhatCameIn() {
        val file = parseBackup("""{"version": 2, "workouts": [], "network": []}""")
        assertEquals("Backup imported: 0 workouts, 0 contacts.", importSummary(file))
    }
}
