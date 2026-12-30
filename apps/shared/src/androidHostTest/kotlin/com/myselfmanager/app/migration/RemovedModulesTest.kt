package com.myselfmanager.app.migration

import androidx.test.core.app.ApplicationProvider
import com.myselfmanager.app.platform.exists
import com.myselfmanager.app.platform.filesPath
import com.myselfmanager.app.platform.mkdirs
import com.myselfmanager.app.platform.preferences
import com.myselfmanager.app.platform.writeText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** What Nutrition and the NAS left on a phone goes the first time the app opens without them, and only then. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = com.myselfmanager.app.TestApp::class)
class RemovedModulesTest {
    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()

    @Test
    fun nutritionsFilesPreferencesAndRemindersGoOnce() {
        val folder = app.filesPath / "nutri"
        folder.mkdirs()
        (folder / "nutrition_plan.json").writeText("{}")
        app.preferences("myself_nutri").edit().putString("choices", "{}").commit()
        app.preferences("myself_manager_reminders").edit().putBoolean("meal", true).putBoolean("fastWindow", true).putBoolean("training", false).commit()

        clearRemovedModules(app)
        assertFalse(folder.exists())
        assertFalse(app.preferences("myself_nutri").contains("choices"))
        val reminders = app.preferences("myself_manager_reminders")
        assertFalse(reminders.contains("meal"))
        assertFalse(reminders.contains("fastWindow"))
        // The other modules' reminders stay as they were.
        assertEquals(false, reminders.getBoolean("training", true))

        // Once done, it is not done again.
        folder.mkdirs()
        clearRemovedModules(app)
        assertTrue(folder.exists())
    }

    @Test
    fun whatTheNasLeftGoesOnce() {
        app.preferences("nas_to_server").edit().putInt("workout", -1).commit()
        app.preferences("module_nas").edit().putBoolean("vitals", true).commit()
        val snapshot = app.filesPath / "sync-snapshot.json"
        snapshot.writeText("""{"lastError":"NAS unreachable"}""")

        clearRemovedModules(app)
        assertFalse(app.preferences("nas_to_server").contains("workout"))
        assertFalse(app.preferences("module_nas").contains("vitals"))
        assertFalse(snapshot.exists())

        app.preferences("module_nas").edit().putBoolean("vitals", true).commit()
        clearRemovedModules(app)
        assertTrue(app.preferences("module_nas").contains("vitals"))
    }
}
