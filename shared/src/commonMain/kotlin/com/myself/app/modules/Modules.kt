package com.myself.app.modules

import com.myself.app.lists.ListsModule
import com.myself.app.settings.BackupSection

/**
 * The modules this build of the app has, in the order More and Settings → Modules show them.
 * This is the one place that names them; everything else goes through [AppModule]. Leaving one
 * out of [all] takes it out of the app.
 */
object Modules {
    val all: List<AppModule> = listOf(ListsModule)

    /** Every module's field in the backup, whether the module is on or off. */
    val backupSections: List<BackupSection<*>> get() = all.mapNotNull { it.backup }
}
