package com.myself.app.vitals

import com.myself.app.export.HealthDayDocument
import com.myself.app.export.LisbonTime
import com.myself.app.export.decodeHealthDay
import com.myself.app.export.encode
import com.myself.app.export.healthFileName
import com.myself.app.migration.migrateLegacyFiles
import com.myself.app.sync.simpleMessage
import com.myself.app.platform.PlatformContext
import com.myself.app.platform.delete
import com.myself.app.platform.filesPath
import com.myself.app.platform.isFile
import com.myself.app.platform.mkdirs
import com.myself.app.platform.plusDays
import com.myself.app.platform.readText
import com.myself.app.platform.writeText
import com.myself.app.server.serverClient
import com.myself.app.server.withModuleServer
import com.myself.app.store.LocalHealthStore
import com.myself.app.workout.WorkoutStore
import kotlinx.coroutines.CancellationException
import kotlinx.datetime.LocalDate
import okio.Path
import kotlin.time.Instant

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

    fun delete(name: String) {
        (dir / name).delete()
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

/** Read once the day after it was over too: until then Samsung Health may still write to it. */
private fun HealthDayDocument.settled(date: LocalDate): Boolean =
    runCatching { LisbonTime.today(Instant.parse(exportedAt)) > date.plusDays(1) }.getOrDefault(false)

/**
 * Health's days in [dates]: each from the page's copy, from Health Connect or Apple Health, or else
 * from the server (the days the phone no longer has), with the food an assistant logged.
 */
suspend fun loadVitals(context: PlatformContext, dates: List<LocalDate>): VitalsLoad {
    val cache = VitalsCache(context.filesPath)
    val queue = LocalHealthStore(context.filesPath)
    val manual = WorkoutStore(context.filesPath).list()
        .mapNotNull { session -> session.hrvMs?.let { session.date to it } }
        .toMap()
    // Only days worth keeping go in: a day missing here is read from the next place.
    val health = mutableMapOf<LocalDate, HealthDayDocument>()
    for (date in dates) {
        val healthText = cache.read(healthFileName(date)) ?: queue.existingFile(date)?.readText()
        healthText?.let { text ->
            runCatching { decodeHealthDay(text) }.getOrNull()?.takeIf { it.worthKeeping() }?.let { health[date] = it }
        }
    }
    val gateway = HealthServer.gateway(context)
    if (gateway.isAvailable()) {
        for (date in dates) {
            if (health[date]?.settled(date) == true) continue
            val document = runCatching { gateway.readDay(date) }.getOrNull() ?: continue
            if (!document.worthKeeping()) continue
            health[date] = document
            cache.write(healthFileName(date), document.encode())
        }
    }
    val food = { date: LocalDate -> cache.read(foodFileName(date))?.let(::parseFoodLog)?.takeIf { it.logged } }
    var note: String? = null
    val healthMissing = dates.filter { it !in health }
    if (healthMissing.isNotEmpty() || dates.any { food(it) == null }) {
        note = try {
            val fetched = fromServer(context, healthMissing, cache)
            fetched?.forEach { (date, document) -> health[date] = document }
            if (fetched == null) "Sign in to the server in Health's settings to read the history." else null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            simpleMessage(e.message).ifBlank { "Couldn't read the history on the server." }
        }
    }
    return VitalsLoad(
        days = dates.map { date ->
            val manualHrv = manual[date.toString()]
            val base = health[date]?.let { vitalsFromHealth(it, manualHrv) } ?: VitalsDay.empty(date)
            base.copy(
                food = food(date) ?: FoodView(),
                heart = base.heart.copy(
                    hrvMs = manualHrv ?: base.heart.hrvMs,
                    hrvManual = manualHrv != null,
                ),
            )
        },
        note = note,
    )
}

/**
 * From Health's own space on the server: the food logged since the last look (kept beside the
 * days), and the days of [missing] it has, kept too. Null when Health has no server to ask (off,
 * or no one signed in).
 */
private suspend fun fromServer(context: PlatformContext, missing: List<LocalDate>, cache: VitalsCache): Map<LocalDate, HealthDayDocument>? =
    if (context.serverClient(VitalsModule) == null) null else withModuleServer(context, VitalsModule) { session ->
        val own = session.personalSpace(VitalsModule.id)
        pullFood(context, session.client, session.account, own)
        missing.mapNotNull { date ->
            val entry = session.client.entry(own, ENTRY_DAY, date.toString())?.takeIf { !it.deleted } ?: return@mapNotNull null
            val text = entry.data?.toString() ?: return@mapNotNull null
            val document = runCatching { decodeHealthDay(text) }.getOrNull()?.takeIf { it.worthKeeping() } ?: return@mapNotNull null
            cache.write(healthFileName(date), text)
            date to document
        }.toMap()
    }
