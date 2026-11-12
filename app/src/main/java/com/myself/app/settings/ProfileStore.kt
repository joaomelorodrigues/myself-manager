package com.myself.app.settings

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File

@Serializable
data class UserProfile(
    val name: String = "",
    val sex: String = "",
    val birthDate: String = "",
    val heightCm: String = "",
    val weightKg: String = "",
    val goal: String = "",
    val onboarded: Boolean = false,
)

class ProfileStore(root: File) {
    private val file = File(root, "profile.json")
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Synchronized
    fun read(): UserProfile {
        if (!file.isFile) return UserProfile()
        return runCatching { json.decodeFromString<UserProfile>(file.readText()) }.getOrDefault(UserProfile())
    }

    @Synchronized
    fun write(profile: UserProfile) {
        file.parentFile?.mkdirs()
        file.writeText(json.encodeToString(profile))
    }
}
