package com.myselfmanager.app.settings

import com.myselfmanager.app.platform.isFile
import com.myselfmanager.app.platform.mkdirs
import com.myselfmanager.app.platform.readText
import com.myselfmanager.app.platform.writeText
import kotlinx.atomicfu.locks.SynchronizedObject
import kotlinx.atomicfu.locks.synchronized
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okio.Path
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow

@Serializable
data class UserProfile(
    val name: String = "",
    val sex: String = "",
    val birthDate: String = "",
    val heightCm: String = "",
    val weightKg: String = "",
    val goal: String = "",
    val onboarded: Boolean = false,
) {
    /** What a module that [com.myselfmanager.app.modules.AppModule.needsAboutYou] can't do without. */
    val knowsYou: Boolean get() = birthDate.isNotBlank() && heightCm.isNotBlank() && weightKg.isNotBlank()
}

class ProfileStore(root: Path) {
    private val file = root / "profile.json"
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
    private val lock = SynchronizedObject()

    fun read(): UserProfile = synchronized(lock) {
        if (!file.isFile) return@synchronized UserProfile()
        runCatching { json.decodeFromString<UserProfile>(file.readText()) }.getOrDefault(UserProfile())
    }

    fun write(profile: UserProfile) {
        synchronized(lock) {
            file.parent?.mkdirs()
            file.writeText(json.encodeToString(profile))
        }
        _changes.update { it + 1 }
    }

    companion object {
        private val _changes = MutableStateFlow(0)

        /** Ticks whenever the profile is saved. */
        val changes: StateFlow<Int> = _changes.asStateFlow()
    }
}
