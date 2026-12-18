package com.myself.wear

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.myself.wear.core.WatchModules
import com.myself.wear.core.WatchShell
import com.myself.wear.core.ui.WatchAccent
import com.myself.wear.core.ui.WatchTheme
import com.myself.wear.workout.WorkoutWatch

/**
 * The app's one screen: the skeleton's main list with the modules this build has. No ambient mode:
 * while a workout is under way Workout keeps the screen on; otherwise, when the watch dims, it shows
 * the watch face, and a workout left running goes on in its module's service, whose icon on the watch
 * face (or raising the wrist) brings the app back.
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        WatchModules.install(this, MODULES)
        WatchAccent.load(this)
        setContent {
            WatchTheme { WatchShell() }
        }
    }

    private companion object {
        /** The modules with a side on the watch. */
        val MODULES = listOf(WorkoutWatch)
    }
}
