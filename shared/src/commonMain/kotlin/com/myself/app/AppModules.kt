package com.myself.app

import com.myself.app.lists.ListsModule
import com.myself.app.meals.MealsModule
import com.myself.app.mind.MindModule
import com.myself.app.modules.Modules
import com.myself.app.network.NetworkModule
import com.myself.app.nutri.NutriModule
import com.myself.app.tasks.TasksModule
import com.myself.app.vitals.VitalsModule
import com.myself.app.workout.WorkoutModule

/**
 * The modules this build of the app has, in the order Home shows them until another is chosen:
 * the one place that names them. Android's `HealthSyncApp` and iOS's `IosApp.onLaunch` install
 * them first thing.
 */
val appModules = listOf(WorkoutModule, NutriModule, MealsModule, TasksModule, ListsModule, NetworkModule, MindModule, VitalsModule)

fun installModules() = Modules.install(appModules)
