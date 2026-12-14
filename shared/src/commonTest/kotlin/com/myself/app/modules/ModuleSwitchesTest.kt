package com.myself.app.modules

import com.myself.app.installModules
import com.myself.app.vitals.VitalsReminders
import com.myself.app.workout.WorkoutReminders
import com.myself.app.mind.MindReminders
import com.myself.app.lists.ListsModule
import com.myself.app.mind.MindModule
import com.myself.app.tasks.TasksModule
import com.myself.app.vitals.VitalsModule
import com.myself.app.workout.WorkoutModule
import com.myself.app.platform.MemoryPrefs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ModuleSwitchesTest {
    // The app installs its modules as it starts; a test without the app does it here.
    init {
        installModules()
    }

    @Test
    fun everyModuleIsOnUntilItIsTurnedOff() {
        val switches = ModuleSwitches(MemoryPrefs())
        assertTrue(Modules.all.all { switches.isOn(it.id) })
        assertEquals(emptySet(), switches.off.value)
    }

    @Test
    fun aSwitchIsKeptAndCanBeTurnedBack() {
        val prefs = MemoryPrefs()
        ModuleSwitches(prefs).set(ListsModule.id, on = false)
        val again = ModuleSwitches(prefs)
        assertFalse(again.isOn(ListsModule.id))
        assertEquals(setOf(ListsModule.id), again.off.value)
        again.set(ListsModule.id, on = true)
        assertTrue(ModuleSwitches(prefs).isOn(ListsModule.id))
    }

    @Test
    fun idsAreUniqueAndEachModuleKeepsItsOwnBackupField() {
        assertEquals(listOf("workout", "meals", "tasks", "lists", "network", "mind", "vitals"), Modules.all.map { it.id })
        // Workout's part is the file's own `workouts`, `activePlan` and `customPlans`.
        assertEquals(listOf("workouts", "mealPlanner", "tasks", "lists", "network", "mind"), Modules.backupSections.map { it.key })
        assertTrue(ListsModule.backup in Modules.backupSections)
    }

    @Test
    fun aModuleOffTakesItsRemindersWithIt() {
        assertEquals(emptySet(), Modules.remindersOf(emptySet()))
        assertEquals(setOf(MindReminders.ACTION_MIND, MindReminders.ACTION_WELLBEING), Modules.remindersOf(setOf(MindModule.id)))
        assertEquals(emptySet(), Modules.remindersOf(setOf(ListsModule.id, TasksModule.id)))
        assertEquals(
            setOf(WorkoutReminders.ACTION_TRAIN, WorkoutReminders.ACTION_MORNING, WorkoutReminders.ACTION_REST),
            Modules.remindersOf(setOf(WorkoutModule.id)),
        )
        // Bedtime is Health's: it stops while Health is off.
        assertEquals(setOf(VitalsReminders.ACTION_BED), Modules.remindersOf(setOf(VitalsModule.id)))
        // Nothing is owned twice.
        val owned = Modules.all.flatMap { it.reminders }
        assertEquals(owned.size, owned.toSet().size)
    }

    @Test
    fun eachModuleOwnsItsFoldersOnTheNas() {
        assertEquals(
            mapOf("Treinos" to "Workouts", "Mente" to "Mind"),
            Modules.nasRenames.associate { it.old to it.new },
        )
        assertEquals(listOf("Workouts"), WorkoutModule.nas?.renames?.map { it.new })
        assertEquals(listOf("Mind"), MindModule.nas?.renames?.map { it.new })
        // Lists keeps its data on the Myself Server now; only Network keeps nothing anywhere.
        assertEquals(listOf("lists", "network"), Modules.all.filter { it.nas == null }.map { it.id })
        assertEquals(listOf("lists"), Modules.all.filter { it.server != null }.map { it.id })
        assertTrue(Modules.all.none { it.nas != null && it.server != null })
        // Meal Planner and Tasks keep their file there, in sync both ways, each in its own folder.
        assertEquals(
            listOf("meals" to "Meal Planner/meal_planner.json", "tasks" to "Tasks/tasks.json"),
            Modules.all.mapNotNull { module -> (module.nas as? NasJsonFile<*>)?.let { module.id to "${it.folder}/${it.name}" } },
        )
    }
}
