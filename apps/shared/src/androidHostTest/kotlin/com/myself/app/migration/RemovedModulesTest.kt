package com.myself.app.migration

import androidx.test.core.app.ApplicationProvider
import com.myself.app.platform.exists
import com.myself.app.platform.filesPath
import com.myself.app.platform.mkdirs
import com.myself.app.platform.preferences
import com.myself.app.platform.writeText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What Nutrition left on a phone goes the first time the app opens without it, and only then. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = com.myself.app.TestApp::class)
class RemovedModulesTest {
    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    @Test
    fun nutritionsFilesPreferencesAndRemindersGoOnce() {
        val folder = app.filesPath / "nutri"
        folder.mkdirs()
        (folder / "nutrition_plan.json").writeText("{}")
        app.preferences("myself_nutri").edit().putString("choices", "{}").commit()
        app.preferences("myself_reminders").edit().putBoolean("meal", true).putBoolean("fastWindow", true).putBoolean("training", false).commit()

        clearRemovedModules(app)
        assertFalse(folder.exists())
        assertFalse(app.preferences("myself_nutri").contains("choices"))
        val reminders = app.preferences("myself_reminders")
        assertFalse(reminders.contains("meal"))
        assertFalse(reminders.contains("fastWindow"))
        // The other modules' reminders stay as they were.
        assertEquals(false, reminders.getBoolean("training", true))

        // Once done, it is not done again.
        folder.mkdirs()
        clearRemovedModules(app)
        assertTrue(folder.exists())
    }
}
