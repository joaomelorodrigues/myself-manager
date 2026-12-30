package com.myselfmanager.app

import android.app.Application
import com.myselfmanager.app.modules.Modules
import com.myselfmanager.app.vitals.VitalsModule

/** The app as Robolectric starts it for Health's tests: with only Health installed, as `HealthSyncApp` installs every module. */
class TestApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Modules.install(listOf(VitalsModule))
    }
}
