package com.myselfmanager.app.health

import com.myselfmanager.app.backfill.EarliestScan
import com.myselfmanager.app.emitWhenObserved
import com.myselfmanager.app.export.AggregateTotals
import com.myselfmanager.app.export.CaloriesInput
import com.myselfmanager.app.export.DistanceInput
import com.myselfmanager.app.export.HealthDayDocument
import com.myselfmanager.app.export.HealthDayInputs
import com.myselfmanager.app.export.HydrationInput
import com.myselfmanager.app.export.InstantMeasureInput
import com.myselfmanager.app.export.LisbonTime
import com.myselfmanager.app.export.ReadErrorInput
import com.myselfmanager.app.export.RestingHeartRateInput
import com.myselfmanager.app.export.SleepSessionInput
import com.myselfmanager.app.export.StepsInput
import com.myselfmanager.app.export.buildHealthDay
import com.myselfmanager.app.export.nightSleepHours
import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.platform.minusDays
import com.myselfmanager.app.platform.onMain
import com.myselfmanager.app.ui.AppEvents
import kotlinx.coroutines.CancellationException
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import platform.HealthKit.HKCategorySample
import platform.HealthKit.HKCorrelation
import platform.HealthKit.HKHealthStore
import platform.HealthKit.HKQuantitySample
import platform.HealthKit.HKQuantityType
import platform.HealthKit.HKSampleType
import platform.HealthKit.HKUnit
import platform.HealthKit.HKWorkout
import kotlin.math.roundToLong
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

/** Apple Health through HealthKit; one instance for the whole app. */
actual fun healthGateway(context: PlatformContext): HealthGateway = HealthKitGateway.shared

/**
 * Reads Apple Health into the same [HealthDayInputs] as Health Connect.
 *
 * HealthKit never tells an app whether read access was granted: a denied type simply
 * returns no samples. So "allowed" here means "the authorization sheet was answered".
 */
class HealthKitGateway private constructor() : HealthGateway {
    private val store = HKHealthStore()
    private val queries = HealthKitQueries(store)
    private val types = HealthKitTypes

    override val storeName: String = "Apple Health"

    override val recordTypeNames: List<String> = types.groups.map { it.first }

    override fun status(): HealthStoreStatus =
        if (HKHealthStore.isHealthDataAvailable()) HealthStoreStatus.AVAILABLE else HealthStoreStatus.UNSUPPORTED

    /** HealthKit reads any past date once access is given. */
    override fun historyFeatureAvailable(): Boolean = true

    override suspend fun access(): HealthAccess {
        val required = types.readTypes.size
        if (!isAvailable()) return HealthAccess(requiredCount = required)
        val answered = try {
            queries.authorizationAnswered(types.readTypes)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            false
        }
        return HealthAccess(
            grantedCount = if (answered) required else 0,
            requiredCount = required,
            dataGranted = answered,
            backgroundGranted = answered,
            historyGranted = answered,
        )
    }

    /**
     * Shows the Apple Health sheet for every type this app reads (only the first time;
     * afterwards iOS returns at once and changes are made in the Health app). Then the
     * screens refresh.
     */
    fun requestAuthorization(onDone: () -> Unit = {}) {
        if (!isAvailable()) {
            onDone()
            return
        }
        store.requestAuthorizationToShareTypes(typesToShare = null, readTypes = types.readTypes) { _, _ ->
            onMain(onDone)
            AppEvents.refresh.emitWhenObserved()
        }
    }

    override suspend fun findEarliest(floor: LocalDate): EarliestScan {
        if (!isAvailable()) throw HealthPermissionException(UNAVAILABLE, blocksSync = true)
        val start = LisbonTime.dayRange(floor).first
        val end = Clock.System.now() + 48.hours
        val dates = linkedMapOf<String, LocalDate>()
        val absent = linkedSetOf<String>()
        val errors = mutableListOf<String>()
        var locked = 0
        var notAuthorized = 0
        for ((name, groupTypes) in types.groups) {
            try {
                val first = queries.earliest(groupTypes, start, end)
                if (first == null) {
                    absent += name
                } else {
                    dates[name] = maxOf(first.toLocalDateTime(LisbonTime.zone).date, floor)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: HealthKitException) {
                if (e.locked) locked += 1
                if (e.notAuthorized) notAuthorized += 1
                if (e.locked || e.notAuthorized) absent += name
                errors += "$name: ${e.message}"
            } catch (e: Exception) {
                errors += "$name: ${e.message ?: e::class.simpleName}"
            }
        }
        if (locked > 0 && locked + notAuthorized == types.groups.size) throw HealthPermissionException(LOCKED, blocksSync = true)
        if (notAuthorized == types.groups.size) throw HealthPermissionException(NOT_ALLOWED, blocksSync = true)
        return EarliestScan(dates, absent, errors)
    }

    override suspend fun readTodaySteps(date: LocalDate): Long? {
        if (!isAvailable()) return null
        val (start, end) = LisbonTime.dayRange(date)
        return try {
            queries.sum(types.steps, Units.count, start, end)?.roundToLong()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    override suspend fun readNightSleepHours(morning: LocalDate): Double? {
        if (!isAvailable()) return null
        val start = LocalDateTime(morning.minusDays(1), LocalTime(18, 0)).toInstant(LisbonTime.zone)
        val end = LocalDateTime(morning, LocalTime(14, 0)).toInstant(LisbonTime.zone)
        return try {
            nightSleepHours(readSleep(start, end), start, end).takeIf { it > 0.0 }
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            null
        }
    }

    override suspend fun readDay(date: LocalDate, exportedAt: Instant, activeTypes: Set<String>?): HealthDayDocument {
        if (!isAvailable()) throw HealthPermissionException(UNAVAILABLE, blocksSync = true)
        val (start, end) = LisbonTime.dayRange(date)
        val reads = DayReads(activeTypes)

        suspend fun quantities(sampleTypes: List<HKSampleType>): List<HKQuantitySample> =
            queries.samples(sampleTypes, start, end).filterIsInstance<HKQuantitySample>()

        /** Point-in-time values (weight, SpO2…) inside [start, end), like Health Connect's instant records. */
        suspend fun measures(type: HKQuantityType, unit: HKUnit, scale: Double = 1.0): List<InstantMeasureInput> =
            quantities(listOf(type))
                .filter { it.start >= start && it.start < end }
                .map { InstantMeasureInput(it.start, it.valueIn(unit) * scale, it.origin()) }

        val steps = reads.group("steps") {
            quantities(listOf(types.steps)).map { StepsInput(it.start, it.end, it.valueIn(Units.count).roundToLong(), it.origin()) }
        }
        val distance = reads.group("distance") {
            quantities(types.distances).map { DistanceInput(it.start, it.end, it.valueIn(Units.meter), it.origin()) }
        }
        val active = reads.group("activeCalories") {
            quantities(listOf(types.activeEnergy)).map { CaloriesInput(it.start, it.end, it.valueIn(Units.kcal), it.origin()) }
        }
        val exercise = reads.group("exerciseSessions") {
            queries.samples(listOf(types.workout), start, end).filterIsInstance<HKWorkout>().map { it.toInput() }
        }
        val heart = reads.group("heartRate") {
            heartRateRecords(quantities(listOf(types.heartRate)))
        }
        val resting = reads.group("restingHeartRate") {
            quantities(listOf(types.restingHeartRate))
                .filter { it.start >= start && it.start < end }
                .map { RestingHeartRateInput(it.start, it.valueIn(Units.perMinute).roundToLong(), it.origin()) }
        }
        val sleep = reads.group("sleepSessions") { readSleep(start, end) }
        val weight = reads.group("weight") { measures(types.bodyMass, Units.kilogram) }
        val bodyFat = reads.group("bodyFat") { measures(types.bodyFat, Units.fraction, scale = 100.0) }
        val lean = reads.group("leanBodyMass") { measures(types.leanBodyMass, Units.kilogram) }
        val height = reads.group("height") { measures(types.height, Units.centimeter) }
        val oxygen = reads.group("oxygenSaturation") { measures(types.oxygenSaturation, Units.fraction, scale = 100.0) }
        val pressure = reads.group("bloodPressure") {
            queries.samples(listOf(types.bloodPressure), start, end)
                .filterIsInstance<HKCorrelation>()
                .filter { it.start >= start && it.start < end }
                .mapNotNull { it.toBloodPressure() }
        }
        val respiratory = reads.group("respiratoryRate") { measures(types.respiratoryRate, Units.perMinute) }
        val nutrition = reads.group("nutrition") {
            val foods = queries.samples(listOf(types.food), start, end).filterIsInstance<HKCorrelation>()
            nutritionRecords(foods, quantities(types.nutrients.map { it.type }))
        }
        val hydration = reads.group("hydration") {
            quantities(listOf(types.water)).map { HydrationInput(it.start, it.end, it.valueIn(Units.milliliter), it.origin()) }
        }
        reads.throwIfNothingReadable()

        val aggregates = if (activeTypes == null || activeTypes.any { it in AGGREGATE_GROUPS }) {
            readAggregates(start, end, reads.errors)
        } else {
            AggregateTotals()
        }
        return buildHealthDay(
            date = date,
            exportedAt = exportedAt,
            inputs = HealthDayInputs(
                steps = steps,
                distance = distance,
                activeCalories = active,
                // HealthKit has no total-energy records; the summary total is active + basal below.
                totalCalories = emptyList(),
                exerciseSessions = exercise,
                heartRate = heart,
                restingHeartRate = resting,
                // HealthKit only stores SDNN, a different measure than RMSSD, so this stays empty.
                heartRateVariabilityRmssd = emptyList(),
                sleepSessions = sleep,
                weight = weight,
                bodyFat = bodyFat,
                leanBodyMass = lean,
                height = height,
                oxygenSaturation = oxygen,
                bloodPressure = pressure,
                respiratoryRate = respiratory,
                nutrition = nutrition,
                hydration = hydration,
            ),
            aggregates = aggregates,
            readErrors = reads.errors,
        )
    }

    /**
     * Whole sessions overlapping [start, end): samples are read a day wider on each
     * side so a night that crosses midnight keeps all its stages, as Health Connect
     * returns the whole session record.
     */
    private suspend fun readSleep(start: Instant, end: Instant): List<SleepSessionInput> {
        val samples = queries.samples(listOf(types.sleep), start - 24.hours, end + 24.hours)
            .filterIsInstance<HKCategorySample>()
        return sleepSessions(samples).filter { it.end > start && it.start < end }
    }

    /**
     * Day totals from `HKStatisticsQuery`, which de-duplicates sources (iPhone and
     * Watch counting the same steps). Total calories = active + basal.
     */
    private suspend fun readAggregates(start: Instant, end: Instant, errors: MutableList<ReadErrorInput>): AggregateTotals {
        var failed = false

        suspend fun total(quantityTypes: List<HKQuantityType>, unit: HKUnit): Double? = try {
            quantityTypes.mapNotNull { queries.sum(it, unit, start, end) }.takeIf { it.isNotEmpty() }?.sum()
        } catch (e: CancellationException) {
            throw e
        } catch (e: HealthKitException) {
            if (e.locked) throw HealthPermissionException(LOCKED, blocksSync = true)
            if (!failed) errors += ReadErrorInput("aggregate", e.message ?: "Aggregate read failed")
            failed = true
            null
        }

        val steps = total(listOf(types.steps), Units.count)
        val distance = total(types.distances, Units.meter)
        val active = total(listOf(types.activeEnergy), Units.kcal)
        val basal = total(listOf(types.basalEnergy), Units.kcal)
        return AggregateTotals(
            steps = steps?.roundToLong(),
            distanceMeters = distance,
            activeCaloriesKcal = active,
            totalCaloriesKcal = if (active == null && basal == null) null else (active ?: 0.0) + (basal ?: 0.0),
            source = "healthkit_statistics",
        )
    }

    /** Reads one record group at a time and remembers why groups failed. */
    private class DayReads(private val activeTypes: Set<String>?) {
        val errors = mutableListOf<ReadErrorInput>()
        private var attempted = 0
        private var locked = 0
        private var notAuthorized = 0

        suspend fun <T> group(name: String, read: suspend () -> List<T>): List<T> {
            if (activeTypes != null && name !in activeTypes) return emptyList()
            attempted += 1
            return try {
                read()
            } catch (e: CancellationException) {
                throw e
            } catch (e: HealthKitException) {
                if (e.locked) locked += 1
                if (e.notAuthorized) notAuthorized += 1
                errors += ReadErrorInput(name, e.message ?: "HealthKit read failed")
                emptyList()
            } catch (e: Exception) {
                errors += ReadErrorInput(name, e.message ?: e::class.simpleName ?: "Read failed")
                emptyList()
            }
        }

        /**
         * A locked iPhone fails every read: sending that day would replace a good
         * day on the server with an empty one, so the day is not sent at all.
         */
        fun throwIfNothingReadable() {
            if (locked > 0) throw HealthPermissionException(LOCKED, blocksSync = true)
            if (attempted > 0 && notAuthorized == attempted) throw HealthPermissionException(NOT_ALLOWED, blocksSync = true)
        }
    }

    companion object {
        val shared: HealthKitGateway by lazy { HealthKitGateway() }

        private val AGGREGATE_GROUPS = setOf("steps", "distance", "activeCalories", "totalCalories")

        // Plain words on purpose: these reach the sync log and the server alert as they are.
        private const val UNAVAILABLE = "Apple Health is not available on this device."
        private const val LOCKED =
            "Apple Health can only be read while the iPhone is unlocked. Nothing was sent; try again after unlocking."
        private const val NOT_ALLOWED =
            "Apple Health access is missing. In Health → Sharing → Apps → Myself Manager, turn on the data and sync again."
    }
}
