package com.myself.app

import android.app.Application
import com.myself.app.meals.MealsModule
import com.myself.app.modules.Modules

/** The app as Robolectric starts it for Meal Planner's tests: with only Meal Planner installed, as `HealthSyncApp` installs every module. */
class TestApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Modules.install(listOf(MealsModule))
    }
}
