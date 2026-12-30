package com.myselfmanager.app.vitals

import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.platform.filesPath
import com.myselfmanager.app.platform.preferences
import com.myselfmanager.app.server.withModuleServer
import com.myselfmanager.app.settings.ProfileStore
import com.myselfmanager.app.settings.UserProfile
import com.myselfmanager.app.sharelink.EntryChange
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The person's measurements and goal: `profile/me`, in Health's own space. */
const val ENTRY_PROFILE = "profile"
private const val ME = "me"

/** The part of the profile Health needs, as the server keeps it. */
@Serializable
internal data class AboutYou(val sex: String = "", val birthDate: String = "", val heightCm: String = "", val weightKg: String = "", val goal: String = "") {
    val blank: Boolean get() = this == AboutYou()
}

private val UserProfile.aboutYou get() = AboutYou(sex, birthDate, heightCm, weightKg, goal)

private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

/**
 * Keeps the phone's and the server's the same: what changed since they last agreed wins, the phone's
 * when both did. It goes up only with the person's yes to their health data ([HealthConsent]); what
 * is there already comes to a phone that has none, so a new one doesn't ask again.
 */
internal suspend fun syncAboutYou(context: PlatformContext) {
    withModuleServer(context, VitalsModule) { session ->
        val own = session.personalSpace(VitalsModule.id)
        val profiles = ProfileStore(context.filesPath)
        val prefs = context.preferences("health_about_you")
        val key = "${session.account.server}|${session.account.userId}"
        val there = session.client.entry(own, ENTRY_PROFILE, ME)?.data?.let { json.decodeFromJsonElement(AboutYou.serializer(), it) }
        val profile = profiles.read()
        val here = profile.aboutYou
        val agreed = prefs.getString(key, null)?.let { json.decodeFromString(AboutYou.serializer(), it) }
        val keep = when {
            here == there -> here
            there != null && (here == agreed || agreed == null && here.blank) -> {
                profiles.write(profile.copy(sex = there.sex, birthDate = there.birthDate, heightCm = there.heightCm, weightKg = there.weightKg, goal = there.goal))
                there
            }
            !HealthConsent.given(context) || there == null && here.blank -> return@withModuleServer
            else -> {
                session.client.push(own, listOf(EntryChange(ENTRY_PROFILE, ME, json.encodeToJsonElement(AboutYou.serializer(), here))))
                here
            }
        }
        prefs.edit().putString(key, json.encodeToString(AboutYou.serializer(), keep)).commit()
    }
}
