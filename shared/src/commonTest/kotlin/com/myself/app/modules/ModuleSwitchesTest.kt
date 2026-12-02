package com.myself.app.modules

import com.myself.app.lists.ListsModule
import com.myself.app.mind.MindModule
import com.myself.app.notify.ReminderScheduler
import com.myself.app.tasks.TasksModule
import com.myself.app.nutri.NutriModule
import com.myself.app.vitals.VitalsModule
import com.myself.app.workout.WorkoutModule
import com.myself.app.platform.MemoryPrefs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ModuleSwitchesTest {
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
        assertEquals(listOf("workout", "nutri", "tasks", "lists", "network", "mind", "vitals"), Modules.all.map { it.id })
        assertEquals(listOf("nutri", "tasks", "lists", "network", "mind"), Modules.backupSections.map { it.key })
        assertTrue(ListsModule.backup in Modules.backupSections)
    }

    @Test
    fun aModuleOffTakesItsRemindersWithIt() {
        assertEquals(emptySet(), Modules.remindersOf(emptySet()))
        assertEquals(setOf(ReminderScheduler.ACTION_MIND, ReminderScheduler.ACTION_WELLBEING), Modules.remindersOf(setOf(MindModule.id)))
        assertEquals(emptySet(), Modules.remindersOf(setOf(ListsModule.id, TasksModule.id)))
        assertEquals(
            setOf(ReminderScheduler.ACTION_TRAIN, ReminderScheduler.ACTION_MORNING, ReminderScheduler.ACTION_REST),
            Modules.remindersOf(setOf(WorkoutModule.id)),
        )
        // Bedtime belongs to no module: it stays with every module off.
        assertFalse(ReminderScheduler.ACTION_BED in Modules.remindersOf(Modules.all.map { it.id }.toSet()))
        // Nothing is owned twice.
        val owned = Modules.all.flatMap { it.reminders }
        assertEquals(owned.size, owned.toSet().size)
    }

    @Test
    fun eachModuleOwnsItsFoldersOnTheNas() {
        assertEquals(
            mapOf("Treinos" to "Workouts", "Mente" to "Mind", "Nutricao" to "Nutrition"),
            Modules.nasRenames.associate { it.old to it.new },
        )
        assertEquals(listOf("Workouts"), WorkoutModule.nas?.renames?.map { it.new })
        assertEquals(listOf("Mind"), MindModule.nas?.renames?.map { it.new })
        assertEquals(listOf("Nutrition"), NutriModule.nas?.renames?.map { it.new })
        // Only Health sends past days; Tasks, Lists and Network keep nothing on the NAS.
        assertEquals(listOf(VitalsModule.id), Modules.all.filter { it.nas?.sendsPastDays == true }.map { it.id })
        assertEquals(listOf("tasks", "lists", "network"), Modules.all.filter { it.nas == null }.map { it.id })
    }
}
