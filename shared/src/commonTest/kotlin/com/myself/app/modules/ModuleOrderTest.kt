package com.myself.app.modules

import com.myself.app.installModules
import com.myself.app.lists.ListsModule
import com.myself.app.meals.MealsModule
import com.myself.app.mind.MindModule
import com.myself.app.network.NetworkModule
import com.myself.app.nutri.NutriModule
import com.myself.app.platform.MemoryPrefs
import com.myself.app.tasks.TasksModule
import com.myself.app.vitals.VitalsModule
import com.myself.app.workout.WorkoutModule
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
        order.move(ListsModule.id, -1)
        // Already first: it stays.
        order.move(ListsModule.id, -1)
        // Already last: it stays.
        order.move(VitalsModule.id, 1)
        order.move(WorkoutModule.id, 1)
        val expected = listOf(ListsModule, NutriModule, WorkoutModule, MealsModule, TasksModule, NetworkModule, MindModule, VitalsModule).map { it.id }
        assertEquals(expected, order.ids.value)
        // Read again, as the next start of the app does.
        assertEquals(expected, ModuleOrder(prefs).ids.value)
        assertEquals(expected, inOrder(Modules.all, ModuleOrder(prefs).ids.value).map { it.id })
    }

    @Test
    fun aModuleTheOrderDoesNotNameGoesAfterThePlacedOnes() {
        // An order saved before Meal Planner, Network and Health were in the app, say.
        val placed = listOf(MindModule, ListsModule, WorkoutModule, NutriModule, TasksModule).map { it.id }
        assertEquals(
            listOf(MindModule, ListsModule, WorkoutModule, NutriModule, TasksModule, MealsModule, NetworkModule, VitalsModule),
            inOrder(Modules.all, placed),
        )
        // And a module no longer in the app is left out of it.
        assertEquals(Modules.all, inOrder(Modules.all, listOf("gone") + Modules.all.map { it.id }))
    }

    @Test
    fun anUnknownModuleDoesNotMove() {
        val order = ModuleOrder(MemoryPrefs())
        order.move("gone", -1)
        assertEquals(emptyList(), order.ids.value)
    }
}
