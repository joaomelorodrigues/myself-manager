package com.myself.app.settings

import android.content.Context
import com.myself.app.mente.MenteFile
import com.myself.app.mente.MenteStore
import com.myself.app.rede.Person
import com.myself.app.rede.RedeStore
import com.myself.app.treino.TennisPrefs
import com.myself.app.treino.TreinoSession
import com.myself.app.treino.TreinoStore
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

/**
 * One JSON file the person keeps. It is not uploaded.
 * The NAS password is left out; type it again after import.
 */
@Serializable
data class BackupFile(
    val version: Int = 1,
    val profile: UserProfile = UserProfile(),
    val tennisDays: List<Int> = emptyList(),
    val nasBaseUrl: String = "",
    val nasUsername: String = "",
    val nasBaseFolder: String = NasSettings.DEFAULT_BASE_FOLDER,
    val nasDeviceName: String = NasSettings.DEFAULT_DEVICE_NAME,
    val nasTrustSelfSigned: Boolean = true,
    val treinos: List<TreinoSession> = emptyList(),
    val mente: MenteFile = MenteFile(),
    val rede: List<Person> = emptyList(),
)

private val backupJson = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }

fun exportBackup(context: Context): String {
    val settings = SettingsRepository(context).get()
    val file = BackupFile(
        profile = ProfileStore(context.filesDir).read(),
        tennisDays = TennisPrefs.days(context).map { it.value }.sorted(),
        nasBaseUrl = settings.baseUrl,
        nasUsername = settings.username,
        nasBaseFolder = settings.baseFolder,
        nasDeviceName = settings.deviceName,
        nasTrustSelfSigned = settings.trustSelfSigned,
        treinos = TreinoStore(context.filesDir).list(),
        mente = MenteStore(context.filesDir).read(),
        rede = RedeStore(context.filesDir).list(),
    )
    return backupJson.encodeToString(file)
}

fun importBackup(context: Context, text: String) {
    val file = backupJson.decodeFromString<BackupFile>(text)
    ProfileStore(context.filesDir).write(file.profile.copy(onboarded = true))
    TennisPrefs.save(context, file.tennisDays.mapNotNull { day ->
        runCatching { java.time.DayOfWeek.of(day) }.getOrNull()
    }.toSet())
    val settings = SettingsRepository(context)
    val current = settings.get()
    settings.save(
        current.copy(
            baseUrl = file.nasBaseUrl,
            username = file.nasUsername,
            baseFolder = file.nasBaseFolder.ifBlank { NasSettings.DEFAULT_BASE_FOLDER },
            deviceName = file.nasDeviceName.ifBlank { NasSettings.DEFAULT_DEVICE_NAME },
            trustSelfSigned = file.nasTrustSelfSigned,
            destinationFolder = file.nasBaseFolder.ifBlank { NasSettings.DEFAULT_BASE_FOLDER },
        ),
    )
    TreinoStore(context.filesDir).replaceAll(file.treinos)
    MenteStore(context.filesDir).write(file.mente)
    RedeStore(context.filesDir).replaceAll(file.rede)
}
