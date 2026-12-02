package com.myself.app.modules

import com.myself.app.lists.ListsModule
import com.myself.app.migration.NasFolderRename
import com.myself.app.mind.MindModule
import com.myself.app.network.NetworkModule
import com.myself.app.nutri.NutriModule
import com.myself.app.platform.PlatformContext
import com.myself.app.settings.BackupSection
import com.myself.app.tasks.TasksModule
import com.myself.app.vitals.VitalsModule
import com.myself.app.workout.WorkoutModule

/**
 * The modules this build of the app has, in the order Home and Settings → Modules show them until
 * another is chosen there ([ModuleOrder]). This is the one place that names them; everything else goes through [AppModule]. Leaving one
 * out of [all] takes it out of the app.
 */
object Modules {
    val all: List<AppModule> = listOf(WorkoutModule, NutriModule, TasksModule, ListsModule, NetworkModule, MindModule, VitalsModule)

    /** Every module's field in the backup, whether the module is on or off. */
    val backupSections: List<BackupSection<*>> get() = all.mapNotNull { it.backup }

    /** Every module's older NAS folder names, whether the module is on or off: renamed once per phone. */
    val nasRenames: List<NasFolderRename> get() = all.flatMap { it.nas?.renames.orEmpty() }

    /** The reminders of the modules in [off]. */
    fun remindersOf(off: Set<String>): Set<String> = all.filter { it.id in off }.flatMapTo(mutableSetOf()) { it.reminders }
}

/** The reminders that must not fire: those of the modules turned off on this phone. */
fun PlatformContext.remindersOff(): Set<String> = Modules.remindersOf(moduleSwitches().off.value)

/** The modules turned on on this phone, in the order chosen in Settings → Modules ([ModuleOrder]). */
fun PlatformContext.modulesOn(): List<AppModule> {
    val off = moduleSwitches().off.value
    return inOrder(Modules.all, moduleOrder().ids.value).filter { it.id !in off }
}
