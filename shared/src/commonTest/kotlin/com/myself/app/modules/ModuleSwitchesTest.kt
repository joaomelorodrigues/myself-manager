package com.myself.app.modules

import com.myself.app.lists.ListsModule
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
    fun idsAreUniqueAndListsIsAModule() {
        assertEquals(Modules.all.size, Modules.all.map { it.id }.toSet().size)
        assertTrue(ListsModule in Modules.all)
        assertTrue(ListsModule.backup in Modules.backupSections)
    }
}
