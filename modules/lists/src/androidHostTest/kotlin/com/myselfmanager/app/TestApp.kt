package com.myselfmanager.app

import android.app.Application
import com.myselfmanager.app.lists.ListsModule
import com.myselfmanager.app.modules.Modules

/** The app as Robolectric starts it for Lists's tests: with only Lists installed, as `HealthSyncApp` installs every module. */
class TestApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Modules.install(listOf(ListsModule))
    }
}
