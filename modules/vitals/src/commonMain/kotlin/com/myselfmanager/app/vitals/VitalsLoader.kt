package com.myselfmanager.app.vitals

import com.myselfmanager.app.export.HealthDayDocument
import com.myselfmanager.app.export.LisbonTime
import com.myselfmanager.app.export.ReadErrorJson
import com.myselfmanager.app.export.decodeHealthDay
import com.myselfmanager.app.export.encode
import com.myselfmanager.app.export.healthFileName
import com.myselfmanager.app.migration.migrateLegacyFiles
import com.myselfmanager.app.sync.simpleMessage
import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.platform.delete
import com.myselfmanager.app.platform.filesPath
import com.myselfmanager.app.platform.isFile
import com.myselfmanager.app.platform.mkdirs
import com.myselfmanager.app.platform.plusDays
import com.myselfmanager.app.platform.readText
import com.myselfmanager.app.platform.writeText
import com.myselfmanager.app.server.serverClient
import com.myselfmanager.app.server.withModuleServer
import com.myselfmanager.app.store.LocalHealthStore
import com.myselfmanager.app.workout.WorkoutStore
import kotlin.time.Clock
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
private fun HealthDayDocument.settled(date: LocalDate): Boolean = LisbonTime.today(exported()) > date.plusDays(1)

private fun HealthDayDocument.exported(): Instant = runCatching { Instant.parse(exportedAt) }.getOrDefault(Instant.fromEpochSeconds(0))

/** The types that couldn't be read. */
private fun HealthDayDocument.failed(): Set<String> = readErrors.map { it.type }.toSet()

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
    // What the server may know better: the days the phone hasn't, and those that may still change.
    val ask = dates.filter { health[it]?.settled(it) != true }.toMutableSet()
    // The days the phone's own store has nothing of, with the types that couldn't be read.
    val nothingHere = mutableMapOf<LocalDate, List<ReadErrorJson>>()
    val gateway = HealthServer.gateway(context)
    if (gateway.isAvailable()) {
        // What fails today too (a type not allowed) would fail again: no reason to read an old day again.
        var failing: Set<String>? = null
        for (date in dates.sortedDescending()) {
            val saved = health[date]
            if (saved != null && saved.settled(date) && failing.orEmpty().containsAll(saved.failed())) continue
            val document = runCatching { gateway.readDay(date) }.getOrNull() ?: continue
            val failed = document.failed()
            if (failing == null) failing = failed
            if (document.worthKeeping()) {
                // Never one that lacks what the saved one has.
                if (saved != null && !saved.failed().containsAll(failed)) continue
                health[date] = document
                cache.write(healthFileName(date), document.encode())
                ask -= date
            } else if (failing.containsAll(failed)) {
                nothingHere[date] = document.readErrors
                ask += date
            }
        }
    } else {
        ask.forEach { nothingHere[it] = emptyList() }
    }
    val food = { date: LocalDate -> cache.read(foodFileName(date))?.let(::parseFoodLog)?.takeIf { it.logged } }
    var note: String? = null
    if (ask.isNotEmpty() || dates.any { food(it) == null }) {
        note = try {
            val fetched = fromServer(context, ask)
            for (date in if (fetched == null) emptySet() else ask) {
                val saved = health[date]
                val there = fetched?.get(date)?.takeIf { saved == null || it.exported() > saved.exported() }
                val best = there ?: saved ?: continue
                // Late enough, and nothing more to come from this phone: it needs no other look.
                val errors = nothingHere[date].takeIf { LisbonTime.today() > date.plusDays(1) }
                val kept = if (errors == null) best else best.copy(exportedAt = LisbonTime.format(Clock.System.now()), readErrors = errors)
                if (kept == saved) continue
                health[date] = kept
                cache.write(healthFileName(date), kept.encode())
            }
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
 * days), and the days of [ask] it has. Null when Health has no server to ask (off, or no one
 * signed in).
 */
private suspend fun fromServer(context: PlatformContext, ask: Set<LocalDate>): Map<LocalDate, HealthDayDocument>? =
    if (context.serverClient(VitalsModule) == null) null else withModuleServer(context, VitalsModule) { session ->
        val own = session.personalSpace(VitalsModule.id)
        pullFood(context, session.client, session.account, own)
        ask.mapNotNull { date ->
            val entry = session.client.entry(own, ENTRY_DAY, date.toString())?.takeIf { !it.deleted }
            entry?.data?.let { runCatching { decodeHealthDay(it.toString()) }.getOrNull() }?.takeIf { it.worthKeeping() }?.let { date to it }
        }.toMap()
    }
