package com.myself.app.vitals

import com.myself.app.export.HealthDayDocument
import com.myself.app.export.decodeHealthDay
import com.myself.app.export.encode
import com.myself.app.export.healthFileName
import com.myself.app.health.healthGateway
import com.myself.app.migration.migrateLegacyFiles
import com.myself.app.nas.NasHttp
import com.myself.app.nas.SynologyClient
import com.myself.app.nas.normalizeNasBaseUrl
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.filesPath
import com.myself.app.platform.isFile
import com.myself.app.platform.mkdirs
import com.myself.app.platform.readText
import com.myself.app.platform.writeText
import com.myself.app.settings.NasSettings
import com.myself.app.settings.SettingsRepository
import com.myself.app.store.LocalHealthStore
import com.myself.app.workout.WorkoutStore
import kotlinx.datetime.LocalDate
import okio.Path

class VitalsCache(root: Path) {
    init {
        migrateLegacyFiles(root)
    }

    private val dir = root / "vitals-cache"

    fun read(name: String): String? = (dir / name).takeIf { it.isFile }?.readText()

    fun write(name: String, body: String) {
        dir.mkdirs()
        (dir / name).writeText(body)
    }
}

data class VitalsLoad(val days: List<VitalsDay>, val note: String?)

fun HealthDayDocument.worthKeeping(): Boolean =
    summary.steps > 0 ||
        summary.distanceMeters > 0.0 ||
        summary.activeCaloriesKcal > 0.0 ||
        summary.sleep.asleepMinutes > 0.0 ||
        summary.sleep.sessionCount > 0 ||
        summary.restingHeartRateBpm != null ||
        summary.latestWeightKg != null ||
        summary.latestBodyFatPercent != null ||
        records.sleepSessions.isNotEmpty() ||
        records.heartRate.isNotEmpty() ||
        records.oxygenSaturation.isNotEmpty() ||
        records.weight.isNotEmpty()

suspend fun loadVitals(context: PlatformContext, dates: List<LocalDate>): VitalsLoad {
    val cache = VitalsCache(context.filesPath)
    val queue = LocalHealthStore(context.filesPath)
    val manual = WorkoutStore(context.filesPath).list()
        .mapNotNull { session -> session.hrvMs?.let { session.date to it } }
        .toMap()
    val health = mutableMapOf<LocalDate, HealthDayDocument>()
    val food = mutableMapOf<LocalDate, FoodView>()
    for (date in dates) {
        val healthText = cache.read(healthFileName(date)) ?: queue.existingFile(date)?.readText()
        healthText?.let { text ->
            runCatching { decodeHealthDay(text) }.getOrNull()?.takeIf { it.worthKeeping() }?.let { health[date] = it }
        }
        cache.read(foodFileName(date))?.let { text ->
            val parsed = parseFoodLog(text)
            if (parsed.logged) food[date] = parsed
        }
    }
    val gateway = healthGateway(context)
    if (gateway.isAvailable()) {
        for (date in dates) {
            if (health[date]?.worthKeeping() == true) continue
            val document = runCatching { gateway.readDay(date) }.getOrNull() ?: continue
            if (!document.worthKeeping()) continue
            health[date] = document
            cache.write(healthFileName(date), document.encode())
        }
    }
    val settings = SettingsRepository(context).get()
    var note: String? = null
    val healthMissing = dates.filter { health[it]?.worthKeeping() != true }
    val foodMissing = dates.filter { it !in food }
    if (healthMissing.isNotEmpty() || foodMissing.isNotEmpty()) {
        if (!settings.isComplete) {
            note = "Falta configurar o NAS para ler o histórico."
        } else {
            val fetchedHealth = downloadMissing(settings, healthMissing, ::healthFileName, cache) { text ->
                runCatching { decodeHealthDay(text) }.getOrNull()?.takeIf { it.worthKeeping() }
            }
            fetchedHealth.values.forEach { (date, document) -> health[date] = document }
            val fetchedFood = downloadMissing(settings, foodMissing, ::foodFileName, cache, settings.foodFolder()) { text ->
                parseFoodLog(text).takeIf { it.logged }
            }
            fetchedFood.values.forEach { (date, parsed) -> food[date] = parsed }
            note = fetchedHealth.error ?: fetchedFood.error
            if (note != null && (fetchedHealth.values.isNotEmpty() || fetchedFood.values.isNotEmpty())) {
                note = null
            }
        }
    }
    return VitalsLoad(
        days = dates.map { date ->
        val manualHrv = manual[date.toString()]
        val base = health[date]?.let { vitalsFromHealth(it, manualHrv) } ?: VitalsDay.empty(date)
        base.copy(
            food = food[date] ?: FoodView(),
            heart = base.heart.copy(
                hrvMs = manualHrv ?: base.heart.hrvMs,
                hrvManual = manualHrv != null,
            ),
        )
    },
        note = note,
    )
}

private data class NasFetch<T>(val values: Map<LocalDate, T>, val error: String?)

private suspend fun <T> downloadMissing(
    settings: NasSettings,
    dates: List<LocalDate>,
    nameOf: (LocalDate) -> String,
    cache: VitalsCache,
    folder: String = settings.healthFolder(),
    parse: (String) -> T?,
): NasFetch<T> {
    if (dates.isEmpty()) return NasFetch(emptyMap(), null)
    return try {
        val base = normalizeNasBaseUrl(settings.baseUrl)
        val client = SynologyClient(base, NasHttp.client(base, settings.trustSelfSigned))
        val session = client.openSession(settings.username, settings.password, folder, settings.deviceId, deviceName = settings.deviceName)
        val found = mutableMapOf<LocalDate, T>()
        var firstError: String? = null
        try {
            val listed = runCatching { session.listNames().toSet() }.getOrDefault(emptySet())
            for (date in dates) {
                val name = nameOf(date)
                if (listed.isNotEmpty() && name !in listed) continue
                try {
                    val body = session.download(name)
                    val parsed = parse(body) ?: continue
                    cache.write(name, body)
                    found[date] = parsed
                } catch (error: Exception) {
                    if (firstError == null) firstError = com.myself.app.workout.simpleMessage(error.message)
                }
            }
        } finally {
            runCatching { session.close() }
        }
        NasFetch(found, if (found.isEmpty()) firstError else null)
    } catch (error: Exception) {
        NasFetch(
            emptyMap(),
            com.myself.app.workout.simpleMessage(error.message)
                .ifBlank { "Não consegui ler o histórico no NAS." },
        )
    }
}
