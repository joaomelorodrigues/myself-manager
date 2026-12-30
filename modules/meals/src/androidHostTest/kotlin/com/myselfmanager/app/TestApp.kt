package com.myselfmanager.app

import android.app.Application
import com.myselfmanager.app.meals.MealsModule
import com.myselfmanager.app.modules.Modules

/** The app as Robolectric starts it for Meal Planner's tests: with only Meal Planner installed, as `HealthSyncApp` installs every module. */
class TestApp : Application() {
    override fun onCreate() {
        super.onCreate()
        Modules.install(listOf(MealsModule))
    }
}
