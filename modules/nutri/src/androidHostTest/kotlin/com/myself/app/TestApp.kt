package com.myself.app

import android.app.Application
import com.myself.app.modules.Modules
import com.myself.app.nutri.NutriModule

/** The app as Robolectric starts it for Nutrition's tests: with only Nutrition installed, as `HealthSyncApp` installs every module. */
class TestApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Modules.install(listOf(NutriModule))
    }
}
