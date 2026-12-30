package com.myselfmanager.app

import com.myselfmanager.app.lists.ListsModule
import com.myselfmanager.app.meals.MealsModule
import com.myselfmanager.app.mind.MindModule
import com.myselfmanager.app.modules.Modules
import com.myselfmanager.app.network.NetworkModule
import com.myselfmanager.app.tasks.TasksModule
import com.myselfmanager.app.vitals.VitalsModule
import com.myselfmanager.app.workout.WorkoutModule

/**
 * The modules this build of the app has, in the order Home shows them until another is chosen:
 * the one place that names them. Android's `HealthSyncApp` and iOS's `IosApp.onLaunch` install
 * them first thing.
 */
val appModules = listOf(WorkoutModule, MealsModule, TasksModule, ListsModule, NetworkModule, MindModule, VitalsModule)

fun installModules() = Modules.install(appModules)
