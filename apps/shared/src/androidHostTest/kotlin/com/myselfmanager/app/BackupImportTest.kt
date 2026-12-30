package com.myselfmanager.app

import androidx.test.core.app.ApplicationProvider
import com.myselfmanager.app.platform.filesPath
import com.myselfmanager.app.settings.ProfileStore
import com.myselfmanager.app.settings.UserProfile
import com.myselfmanager.app.settings.importBackup
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = TestApp::class)
class BackupImportTest {
    @Test
    fun aBackupWithoutAProfileKeepsThePhones() {
        val app = ApplicationProvider.getApplicationContext<android.app.Application>()
        val profiles = ProfileStore(app.filesPath)
        val mine = UserProfile(name = "Alex", heightCm = "180", onboarded = true)
        profiles.write(mine)
        importBackup(app, """{"version": 2, "network": []}""")
        assertEquals(mine, profiles.read())
        importBackup(app, """{"version": 2, "profile": {"name": "Sam"}}""")
        assertEquals(UserProfile(name = "Sam", onboarded = true), profiles.read())
    }
}
