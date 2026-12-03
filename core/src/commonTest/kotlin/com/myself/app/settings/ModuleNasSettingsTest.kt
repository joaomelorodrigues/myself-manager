package com.myself.app.settings

import com.myself.app.platform.MemoryPrefs
import com.myself.app.platform.Prefs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Each module's own NAS, the one NAS of before taken by every module, and the trust kept per account. */
class ModuleNasSettingsTest {
    /** The phone's encrypted files, in memory. */
    private val files = mutableMapOf<String, Prefs>()
    private fun repository(moduleId: String) = SettingsRepository(moduleId) { name -> files.getOrPut(name) { MemoryPrefs() } }

    private val nas = NasSettings(
        baseUrl = "https://nas.example.com:5001",
        username = "alex",
        password = "secret",
        destinationFolder = "/MyHealth",
        trustSelfSigned = true,
    )

    @Test
    fun eachModuleKeepsItsOwnNas() {
        repository("workout").save(nas.copy(baseFolder = "/Training"))
        repository("vitals").save(nas.copy(baseUrl = "https://other.example.com", username = "sam", baseFolder = "/Health"))
        assertEquals("/Training", repository("workout").get().baseFolder)
        assertEquals("/Training/Workouts", repository("workout").get().folder("Workouts"))
        assertEquals("sam", repository("vitals").get().username)
        assertEquals("/Health", repository("vitals").get().baseFolder)
        // A module nobody set up has none.
        assertFalse(repository("mind").get().isComplete)
    }

    @Test
    fun theOneNasOfBeforeGoesToEveryModuleOnce() {
        files.getOrPut(SettingsRepository.SHARED_FILE) { MemoryPrefs() }.edit()
            .putString("base_url", "https://nas.example.com:5001")
            .putString("username", "alex")
            .putString("password", "secret")
            .putString("base_folder", "/Saude")
            .putString("device_id", "device-1")
            .putBoolean("otp_needed", false)
            .commit()
        listOf("workout", "vitals", "mind").forEach { id ->
            val settings = repository(id).get()
            assertTrue(settings.isComplete, id)
            assertEquals("/Saude", settings.baseFolder, id)
            assertEquals("device-1", settings.deviceId, id)
        }
        // Once taken, a module's NAS is its own: changing it does not bring the old one back.
        repository("mind").save(repository("mind").get().copy(baseUrl = "", username = "", password = ""))
        assertFalse(repository("mind").get().isComplete)
        assertTrue(repository("workout").get().isComplete)
    }

    @Test
    fun oneCodeTrustsThePhoneForEveryModuleOnThatAccount() {
        repository("workout").save(nas)
        // The same account, typed a little differently.
        repository("vitals").save(nas.copy(baseUrl = "https://NAS.example.com:5001/", username = "Alex", baseFolder = "/Health"))
        repository("mind").save(nas.copy(baseUrl = "https://other.example.com", username = "sam"))
        repository("workout").updateSession(deviceId = null, otpNeeded = true)
        assertTrue(repository("vitals").get().otpNeeded)
        assertFalse(repository("mind").get().otpNeeded)
        repository("vitals").updateSession(deviceId = "device-1", otpNeeded = false)
        assertEquals("device-1", repository("workout").get().deviceId)
        assertFalse(repository("workout").get().otpNeeded)
        assertNull(repository("mind").get().deviceId)
        // Another account for a module: its own trust, none yet.
        repository("workout").save(nas.copy(baseUrl = "https://third.example.com"))
        assertNull(repository("workout").get().deviceId)
    }

    @Test
    fun accountsAreTheAddressAndTheUser() {
        assertEquals(nasAccount("https://nas.example.com:5001", "alex"), nasAccount("https://NAS.example.com:5001/", " Alex "))
        assertNull(nasAccount("", "alex"))
        assertNull(nasAccount("https://nas.example.com", ""))
        assertFalse(nasAccount("https://nas.example.com", "alex") == nasAccount("https://nas.example.com", "sam"))
    }
}
