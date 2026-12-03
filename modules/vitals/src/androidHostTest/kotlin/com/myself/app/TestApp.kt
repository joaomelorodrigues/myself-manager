package com.myself.app

import android.app.Application
import com.myself.app.modules.Modules
import com.myself.app.vitals.VitalsModule

/** The app as Robolectric starts it for Health's tests: with only Health installed, as `HealthSyncApp` installs every module. */
class TestApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Modules.install(listOf(VitalsModule))
    }
}
