package com.myselfmanager.app

import android.app.Application
import com.myselfmanager.app.notify.Notifier
import com.myselfmanager.app.notify.ReminderScheduler
import com.myselfmanager.app.sync.SyncScheduler

class HealthSyncApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // First: every part of the app (a reminder, a sync, the watch) asks for the modules.
        installModules()
        // The notification channels, and none of an older version's or a removed module's.
        Notifier.ensure(this)
        SyncScheduler.ensurePeriodic(this)
        ReminderScheduler.reschedule(this)
    }
}
