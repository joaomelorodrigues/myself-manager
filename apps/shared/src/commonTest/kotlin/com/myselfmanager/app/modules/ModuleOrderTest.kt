package com.myselfmanager.app.modules

import com.myselfmanager.app.installModules
import com.myselfmanager.app.lists.ListsModule
import com.myselfmanager.app.meals.MealsModule
import com.myselfmanager.app.mind.MindModule
import com.myselfmanager.app.network.NetworkModule
import com.myselfmanager.app.platform.MemoryPrefs
import com.myselfmanager.app.tasks.TasksModule
import com.myselfmanager.app.vitals.VitalsModule
import com.myselfmanager.app.workout.WorkoutModule
import kotlin.test.Test
import kotlin.test.assertEquals

class ModuleOrderTest {
    // The app installs its modules as it starts; a test without the app does it here.
    init {
        installModules()
    }

    @Test
    fun untilItIsChangedItIsTheAppsOrder() {
        val order = ModuleOrder(MemoryPrefs())
        assertEquals(emptyList(), order.ids.value)
        assertEquals(Modules.all, inOrder(Modules.all, order.ids.value))
    }

    @Test
    fun aMoveIsKeptAndStopsAtEitherEnd() {
        val prefs = MemoryPrefs()
        val order = ModuleOrder(prefs)
        order.move(ListsModule.id, -1)
        order.move(ListsModule.id, -1)
        order.move(ListsModule.id, -1)
        // Already first: it stays.
        order.move(ListsModule.id, -1)
        // Already last: it stays.
        order.move(VitalsModule.id, 1)
        order.move(WorkoutModule.id, 1)
        val expected = listOf(ListsModule, MealsModule, WorkoutModule, TasksModule, NetworkModule, MindModule, VitalsModule).map { it.id }
        assertEquals(expected, order.ids.value)
        // Read again, as the next start of the app does.
        assertEquals(expected, ModuleOrder(prefs).ids.value)
        assertEquals(expected, inOrder(Modules.all, ModuleOrder(prefs).ids.value).map { it.id })
    }

    @Test
    fun aModuleTheOrderDoesNotNameGoesAfterThePlacedOnes() {
        // An order saved before Meal Planner, Network and Health were in the app, say.
        val placed = listOf(MindModule, ListsModule, WorkoutModule, TasksModule).map { it.id }
        assertEquals(
            listOf(MindModule, ListsModule, WorkoutModule, TasksModule, MealsModule, NetworkModule, VitalsModule),
            inOrder(Modules.all, placed),
        )
        // And a module no longer in the app (Nutrition) is left out of it.
        assertEquals(Modules.all, inOrder(Modules.all, listOf("nutri") + Modules.all.map { it.id }))
    }

    @Test
    fun anUnknownModuleDoesNotMove() {
        val order = ModuleOrder(MemoryPrefs())
        order.move("gone", -1)
        assertEquals(emptyList(), order.ids.value)
    }
}
