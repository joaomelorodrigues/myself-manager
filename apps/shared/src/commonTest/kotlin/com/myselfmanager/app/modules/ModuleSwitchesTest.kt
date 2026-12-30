package com.myselfmanager.app.modules

import com.myselfmanager.app.installModules
import com.myselfmanager.app.vitals.VitalsReminders
import com.myselfmanager.app.workout.WorkoutReminders
import com.myselfmanager.app.mind.MindReminders
import com.myselfmanager.app.lists.ListsModule
import com.myselfmanager.app.mind.MindModule
import com.myselfmanager.app.tasks.TasksModule
import com.myselfmanager.app.vitals.VitalsModule
import com.myselfmanager.app.workout.WorkoutModule
import com.myselfmanager.app.platform.MemoryPrefs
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
    fun everyModuleThatKeepsDataIsOnTheServer() {
        // Only Network keeps nothing anywhere but on the phone.
        assertEquals(listOf("workout", "meals", "tasks", "lists", "mind", "vitals"), Modules.all.filter { it.server != null }.map { it.id })
    }
}
