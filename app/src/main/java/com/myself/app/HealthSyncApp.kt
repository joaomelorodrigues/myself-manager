package com.myself.app

import android.app.Application
import com.myself.app.notify.ReminderScheduler
import com.myself.app.sync.SyncScheduler

class HealthSyncApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // First: every part of the app (a reminder, a sync, the watch) asks for the modules.
        installModules()
        SyncScheduler.ensurePeriodic(this)
        ReminderScheduler.reschedule(this)
    }
}
