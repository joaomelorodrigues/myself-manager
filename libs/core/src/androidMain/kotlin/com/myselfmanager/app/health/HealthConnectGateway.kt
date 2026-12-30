package com.myselfmanager.app.health

import android.content.Context
import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.platform.minusDays
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.HealthConnectFeatures
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.BloodPressureRecord
import androidx.health.connect.client.records.BodyFatRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseRouteResult
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.HeartRateVariabilityRmssdRecord
import androidx.health.connect.client.records.HeightRecord
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.LeanBodyMassRecord
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.RespiratoryRateRecord
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.AggregateRequest
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import com.myselfmanager.app.backfill.EarliestScan
import com.myselfmanager.app.export.AggregateTotals
import com.myselfmanager.app.export.nightSleepHours
import com.myselfmanager.app.export.BloodPressureInput
import com.myselfmanager.app.export.CaloriesInput
import com.myselfmanager.app.export.DistanceInput
import com.myselfmanager.app.export.ExerciseLapInput
import com.myselfmanager.app.export.ExerciseSegmentInput
import com.myselfmanager.app.export.ExerciseSessionInput
import com.myselfmanager.app.export.HealthDayDocument
import com.myselfmanager.app.export.HealthDayInputs
import com.myselfmanager.app.export.HeartRateInput
import com.myselfmanager.app.export.HeartRateSampleInput
import com.myselfmanager.app.export.HrvInput
import com.myselfmanager.app.export.HydrationInput
import com.myselfmanager.app.export.InstantMeasureInput
import com.myselfmanager.app.export.LisbonTime
import com.myselfmanager.app.export.NutrientInput
import com.myselfmanager.app.export.NutritionInput
import com.myselfmanager.app.export.OriginInput
import com.myselfmanager.app.export.ReadErrorInput
import com.myselfmanager.app.export.RestingHeartRateInput
import com.myselfmanager.app.export.SleepSessionInput
import com.myselfmanager.app.export.SleepStageInput
import com.myselfmanager.app.export.StepsInput
import com.myselfmanager.app.export.buildHealthDay
import kotlinx.datetime.LocalDate
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.Instant
import kotlin.time.toJavaInstant
import kotlin.time.toKotlinInstant
import kotlin.reflect.KClass
import kotlinx.coroutines.CancellationException

/** Android: Health Connect (Samsung Health syncs into it). */
actual fun healthGateway(context: PlatformContext): HealthGateway = HealthConnectGateway(context.applicationContext)

class HealthConnectGateway(private val context: Context) : HealthGateway {
    override val storeName: String = "Health Connect"

    override val recordTypeNames: List<String> = HealthPermissions.recordTypes.map { it.first }

    fun sdkStatus(): Int = HealthConnectClient.getSdkStatus(context)

    override fun status(): HealthStoreStatus = when (sdkStatus()) {
        HealthConnectClient.SDK_AVAILABLE -> HealthStoreStatus.AVAILABLE
        HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthStoreStatus.NEEDS_UPDATE
        else -> HealthStoreStatus.NOT_INSTALLED
    }

    override fun isAvailable(): Boolean = sdkStatus() == HealthConnectClient.SDK_AVAILABLE

    private fun client(): HealthConnectClient = HealthConnectClient.getOrCreate(context)

    suspend fun grantedPermissions(): Set<String> {
        if (!isAvailable()) return emptySet()
        return client().permissionController.getGrantedPermissions()
    }

    /** Each read permission as Health Connect reports it; nothing while it is unavailable. */
    override suspend fun access(): HealthAccess {
        val granted = if (isAvailable()) {
            try {
                grantedPermissions()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                emptySet()
            }
        } else {
            emptySet()
        }
        val recordPermissions = HealthPermissions.dataPermissions() -
            HealthPermissions.backgroundPermission() -
            HealthPermissions.historyPermission()
        return HealthAccess(
            grantedCount = HealthPermissions.all().count { it in granted },
            requiredCount = HealthPermissions.all().size,
            dataGranted = recordPermissions.any { it in granted },
            backgroundGranted = HealthPermissions.backgroundPermission() in granted,
            historyGranted = HealthPermissions.historyPermission() in granted,
        )
    }

    /** False when this Health Connect build cannot grant past-data reads. */
    override fun historyFeatureAvailable(): Boolean {
        if (!isAvailable()) return false
        return try {
            client().features.getFeatureStatus(HealthConnectFeatures.FEATURE_READ_HEALTH_DATA_HISTORY) ==
                HealthConnectFeatures.FEATURE_STATUS_AVAILABLE
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Earliest Lisbon day per record type, from [floor] forward.
     * One page of size 1, oldest first. Types with no rows are [EarliestScan.absent].
     */
    override suspend fun findEarliest(floor: LocalDate): EarliestScan {
        if (!isAvailable()) {
            throw HealthPermissionException(
                "Health Connect is not available, so nothing was read.",
                blocksSync = true,
            )
        }
        val start = LisbonTime.dayRange(floor).first.toJavaInstant()
        val end = java.time.Instant.now().plusSeconds(48 * 3600)
        val hc = client()
        val dates = linkedMapOf<String, LocalDate>()
        val absent = linkedSetOf<String>()
        val errors = mutableListOf<String>()
        var securityFailures = 0
        for ((name, recordType) in HealthPermissions.recordTypes) {
            try {
                val instant = HealthQuota.retrying {
                    earliestInstant(hc, recordType, start, end)
                }
                if (instant == null) {
                    absent += name
                } else {
                    val day = instant.toKotlinInstant().toLocalDateTime(LisbonTime.zone).date
                    dates[name] = if (day < floor) floor else day
                }
            } catch (e: SecurityException) {
                securityFailures += 1
                absent += name
                errors += "$name: ${securityMessage(name, e)}"
            } catch (e: Exception) {
                errors += "$name: ${e.message ?: e.javaClass.simpleName}"
            }
        }
        if (securityFailures == HealthPermissions.recordTypes.size) {
            throw HealthPermissionException(
                "Health Connect blocked every read. Grant read permission for each data type, " +
                    "plus history and background read. History is required to backfill more than 30 days. " +
                    "Nothing was uploaded.",
                blocksSync = true,
            )
        }
        return EarliestScan(dates, absent, errors)
    }

    override suspend fun readTodaySteps(date: LocalDate): Long? {
        if (!isAvailable()) return null
        val (start, end) = javaDayRange(date)
        return try {
            val result = HealthQuota.retrying {
                client().aggregate(
                    AggregateRequest(
                        metrics = setOf(StepsRecord.COUNT_TOTAL),
                        timeRangeFilter = TimeRangeFilter.between(start, end),
                    ),
                )
            }
            result[StepsRecord.COUNT_TOTAL]
        } catch (_: Exception) {
            null
        }
    }

    /** Sleep hours from 18:00 the previous Lisbon day until 14:00 on [morning]. */
    override suspend fun readNightSleepHours(morning: LocalDate): Double? {
        if (!isAvailable()) return null
        val start = LocalDateTime(morning.minusDays(1), LocalTime(18, 0)).toInstant(LisbonTime.zone)
        val end = LocalDateTime(morning, LocalTime(14, 0)).toInstant(LisbonTime.zone)
        return try {
            val records = HealthQuota.retrying {
                readAll(client(), SleepSessionRecord::class, start.toJavaInstant(), end.toJavaInstant())
            }
            nightSleepHours(records.map { it.toInput() }, start, end).takeIf { it > 0.0 }
        } catch (_: Exception) {
            null
        }
    }

    override suspend fun readDay(
        date: LocalDate,
        exportedAt: Instant,
        activeTypes: Set<String>?,
    ): HealthDayDocument {
        if (!isAvailable()) {
            throw HealthPermissionException(
                "Health Connect is not available, so nothing was read.",
                blocksSync = true,
            )
        }
        val (start, end) = javaDayRange(date)
        val hc = client()
        val errors = mutableListOf<ReadErrorInput>()
        var securityFailures = 0
        val attempted = HealthPermissions.recordTypes.size

        suspend fun <T : Record> read(typeName: String, recordType: KClass<T>): List<T> {
            if (activeTypes != null && typeName !in activeTypes) return emptyList()
            return try {
                readAll(hc, recordType, start, end)
            } catch (e: SecurityException) {
                securityFailures += 1
                errors += ReadErrorInput(typeName, securityMessage(typeName, e))
                emptyList()
            } catch (e: Exception) {
                errors += ReadErrorInput(typeName, e.message ?: e.javaClass.simpleName)
                emptyList()
            }
        }

        val steps = read("steps", StepsRecord::class)
        val distance = read("distance", DistanceRecord::class)
        val active = read("activeCalories", ActiveCaloriesBurnedRecord::class)
        val total = read("totalCalories", TotalCaloriesBurnedRecord::class)
        val exercise = read("exerciseSessions", ExerciseSessionRecord::class)
        val heart = read("heartRate", HeartRateRecord::class)
        val resting = read("restingHeartRate", RestingHeartRateRecord::class)
        val hrv = read("heartRateVariabilityRmssd", HeartRateVariabilityRmssdRecord::class)
        val sleep = read("sleepSessions", SleepSessionRecord::class)
        val weight = read("weight", WeightRecord::class)
        val bodyFat = read("bodyFat", BodyFatRecord::class)
        val lean = read("leanBodyMass", LeanBodyMassRecord::class)
        val height = read("height", HeightRecord::class)
        val oxygen = read("oxygenSaturation", OxygenSaturationRecord::class)
        val pressure = read("bloodPressure", BloodPressureRecord::class)
        val respiratory = read("respiratoryRate", RespiratoryRateRecord::class)
        val nutrition = read("nutrition", NutritionRecord::class)
        val hydration = read("hydration", HydrationRecord::class)

        if (securityFailures == attempted) {
            throw HealthPermissionException(
                "Health Connect blocked every read. Grant read permission for each data type, " +
                    "plus history and background read. Background read is required for the " +
                    "6-hour and 06:00 syncs. History is required to backfill more than 30 days. " +
                    "Nothing was uploaded.",
                blocksSync = true,
            )
        }

        val aggregateTypes = setOf("steps", "distance", "activeCalories", "totalCalories")
        val aggregates = if (activeTypes == null || activeTypes.any { it in aggregateTypes }) {
            readAggregates(hc, start, end, errors)
        } else {
            AggregateTotals()
        }
        return buildHealthDay(
            date = date,
            exportedAt = exportedAt,
            inputs = HealthDayInputs(
                steps = steps.map { it.toInput() },
                distance = distance.map { it.toInput() },
                activeCalories = active.map { it.toInput() },
                totalCalories = total.map { it.toInput() },
                exerciseSessions = exercise.map { it.toInput() },
                heartRate = heart.map { it.toInput() },
                restingHeartRate = resting.map { it.toInput() },
                heartRateVariabilityRmssd = hrv.map { it.toInput() },
                sleepSessions = sleep.map { it.toInput() },
                weight = weight.map { it.toInput() },
                bodyFat = bodyFat.map { it.toInput() },
                leanBodyMass = lean.map { it.toInput() },
                height = height.map { it.toInput() },
                oxygenSaturation = oxygen.map { it.toInput() },
                bloodPressure = pressure.map { it.toInput() },
                respiratoryRate = respiratory.map { it.toInput() },
                nutrition = nutrition.map { it.toInput() },
                hydration = hydration.map { it.toInput() },
            ),
            aggregates = aggregates,
            readErrors = errors,
        )
    }

    private suspend fun readAggregates(
        client: HealthConnectClient,
        start: java.time.Instant,
        end: java.time.Instant,
        errors: MutableList<ReadErrorInput>,
    ): AggregateTotals {
        return try {
            val result = HealthQuota.retrying {
                client.aggregate(
                    AggregateRequest(
                        metrics = setOf(
                            StepsRecord.COUNT_TOTAL,
                            DistanceRecord.DISTANCE_TOTAL,
                            ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL,
                            TotalCaloriesBurnedRecord.ENERGY_TOTAL,
                        ),
                        timeRangeFilter = TimeRangeFilter.between(start, end),
                    ),
                )
            }
            AggregateTotals(
                steps = result[StepsRecord.COUNT_TOTAL],
                distanceMeters = result[DistanceRecord.DISTANCE_TOTAL]?.inMeters,
                activeCaloriesKcal = result[ActiveCaloriesBurnedRecord.ACTIVE_CALORIES_TOTAL]?.inKilocalories,
                totalCaloriesKcal = result[TotalCaloriesBurnedRecord.ENERGY_TOTAL]?.inKilocalories,
            )
        } catch (e: SecurityException) {
            errors += ReadErrorInput("aggregate", securityMessage("aggregate", e))
            AggregateTotals()
        } catch (e: Exception) {
            errors += ReadErrorInput("aggregate", e.message ?: "Aggregate read failed")
            AggregateTotals()
        }
    }

    private suspend fun <T : Record> readAll(
        client: HealthConnectClient,
        recordType: KClass<T>,
        start: java.time.Instant,
        end: java.time.Instant,
    ): List<T> {
        val out = mutableListOf<T>()
        var token: String? = null
        do {
            val response = HealthQuota.retrying {
                client.readRecords(
                    ReadRecordsRequest(
                        recordType = recordType,
                        timeRangeFilter = TimeRangeFilter.between(start, end),
                        ascendingOrder = true,
                        pageSize = 1000,
                        pageToken = token,
                    ),
                )
            }
            out += response.records
            token = response.pageToken
        } while (!token.isNullOrEmpty())
        return out
    }

    private suspend fun <T : Record> earliestInstant(
        client: HealthConnectClient,
        recordType: KClass<T>,
        start: java.time.Instant,
        end: java.time.Instant,
    ): java.time.Instant? {
        val response = client.readRecords(
            ReadRecordsRequest(
                recordType = recordType,
                timeRangeFilter = TimeRangeFilter.between(start, end),
                ascendingOrder = true,
                pageSize = 1,
            ),
        )
        val record = response.records.firstOrNull() ?: return null
        return recordInstant(record)
    }

    private fun recordInstant(record: Record): java.time.Instant = when (record) {
        is StepsRecord -> record.startTime
        is DistanceRecord -> record.startTime
        is ActiveCaloriesBurnedRecord -> record.startTime
        is TotalCaloriesBurnedRecord -> record.startTime
        is ExerciseSessionRecord -> record.startTime
        is HeartRateRecord -> record.startTime
        is SleepSessionRecord -> record.startTime
        is NutritionRecord -> record.startTime
        is HydrationRecord -> record.startTime
        is RestingHeartRateRecord -> record.time
        is HeartRateVariabilityRmssdRecord -> record.time
        is WeightRecord -> record.time
        is BodyFatRecord -> record.time
        is LeanBodyMassRecord -> record.time
        is HeightRecord -> record.time
        is OxygenSaturationRecord -> record.time
        is BloodPressureRecord -> record.time
        is RespiratoryRateRecord -> record.time
        else -> record.metadata.lastModifiedTime
    }

    /** The Lisbon day as the java.time instants Health Connect takes. */
    private fun javaDayRange(date: LocalDate): Pair<java.time.Instant, java.time.Instant> {
        val (start, end) = LisbonTime.dayRange(date)
        return start.toJavaInstant() to end.toJavaInstant()
    }

    private fun securityMessage(type: String, error: SecurityException): String {
        val detail = error.message?.takeIf { it.isNotBlank() } ?: "permission denied"
        return "No read access for $type ($detail)."
    }
}

private fun Metadata.toOrigin() = OriginInput(
    recordId = id,
    sourcePackage = dataOrigin.packageName,
    recordingMethod = recordingMethodName(recordingMethod),
    lastModified = lastModifiedTime.toKotlinInstant(),
    device = deviceLabel(device),
)

private fun StepsRecord.toInput() = StepsInput(startTime.toKotlinInstant(), endTime.toKotlinInstant(), count, metadata.toOrigin())

private fun DistanceRecord.toInput() = DistanceInput(
    startTime.toKotlinInstant(),
    endTime.toKotlinInstant(),
    distance.inMeters,
    metadata.toOrigin(),
)

private fun ActiveCaloriesBurnedRecord.toInput() = CaloriesInput(
    startTime.toKotlinInstant(),
    endTime.toKotlinInstant(),
    energy.inKilocalories,
    metadata.toOrigin(),
)

private fun TotalCaloriesBurnedRecord.toInput() = CaloriesInput(
    startTime.toKotlinInstant(),
    endTime.toKotlinInstant(),
    energy.inKilocalories,
    metadata.toOrigin(),
)

private fun ExerciseSessionRecord.toInput(): ExerciseSessionInput {
    val route = try {
        when (exerciseRouteResult) {
            is ExerciseRouteResult.Data -> "omitted"
            is ExerciseRouteResult.ConsentRequired -> "consent_required"
            else -> "none"
        }
    } catch (_: SecurityException) {
        "consent_required"
    }
    return ExerciseSessionInput(
        start = startTime.toKotlinInstant(),
        end = endTime.toKotlinInstant(),
        exerciseType = exerciseTypeName(exerciseType),
        title = title,
        notes = notes,
        segments = segments.map {
            ExerciseSegmentInput(
                start = it.startTime.toKotlinInstant(),
                end = it.endTime.toKotlinInstant(),
                segmentType = segmentTypeName(it.segmentType),
                repetitions = it.repetitions,
            )
        },
        laps = laps.map {
            ExerciseLapInput(
                start = it.startTime.toKotlinInstant(),
                end = it.endTime.toKotlinInstant(),
                lengthMeters = it.length?.inMeters,
            )
        },
        route = route,
        origin = metadata.toOrigin(),
    )
}

private fun HeartRateRecord.toInput() = HeartRateInput(
    start = startTime.toKotlinInstant(),
    end = endTime.toKotlinInstant(),
    samples = samples.map { HeartRateSampleInput(it.time.toKotlinInstant(), it.beatsPerMinute) },
    origin = metadata.toOrigin(),
)

private fun RestingHeartRateRecord.toInput() = RestingHeartRateInput(
    time.toKotlinInstant(),
    beatsPerMinute,
    metadata.toOrigin(),
)

private fun HeartRateVariabilityRmssdRecord.toInput() = HrvInput(
    time.toKotlinInstant(),
    heartRateVariabilityMillis,
    metadata.toOrigin(),
)

private fun SleepSessionRecord.toInput() = SleepSessionInput(
    start = startTime.toKotlinInstant(),
    end = endTime.toKotlinInstant(),
    title = title,
    notes = notes,
    stages = stages.map {
        SleepStageInput(
            start = it.startTime.toKotlinInstant(),
            end = it.endTime.toKotlinInstant(),
            stage = sleepStageName(it.stage),
        )
    },
    origin = metadata.toOrigin(),
)

private fun WeightRecord.toInput() = InstantMeasureInput(time.toKotlinInstant(), weight.inKilograms, metadata.toOrigin())

private fun BodyFatRecord.toInput() = InstantMeasureInput(time.toKotlinInstant(), percentage.value, metadata.toOrigin())

private fun LeanBodyMassRecord.toInput() = InstantMeasureInput(time.toKotlinInstant(), mass.inKilograms, metadata.toOrigin())

private fun HeightRecord.toInput() = InstantMeasureInput(time.toKotlinInstant(), height.inMeters * 100.0, metadata.toOrigin())

private fun OxygenSaturationRecord.toInput() =
    InstantMeasureInput(time.toKotlinInstant(), percentage.value, metadata.toOrigin())

private fun BloodPressureRecord.toInput() = BloodPressureInput(
    time = time.toKotlinInstant(),
    systolicMmHg = systolic.inMillimetersOfMercury,
    diastolicMmHg = diastolic.inMillimetersOfMercury,
    bodyPosition = bodyPositionName(bodyPosition),
    measurementLocation = measurementLocationName(measurementLocation),
    origin = metadata.toOrigin(),
)

private fun RespiratoryRateRecord.toInput() = InstantMeasureInput(time.toKotlinInstant(), rate, metadata.toOrigin())

private fun NutritionRecord.toInput(): NutritionInput {
    val nutrients = linkedMapOf<String, NutrientInput>()
    fun mass(name: String, value: androidx.health.connect.client.units.Mass?) {
        if (value != null) nutrients[name] = NutrientInput(value.inGrams, "g")
    }
    fun energy(name: String, value: androidx.health.connect.client.units.Energy?) {
        if (value != null) nutrients[name] = NutrientInput(value.inKilocalories, "kcal")
    }
    mass("biotin", biotin)
    mass("caffeine", caffeine)
    mass("calcium", calcium)
    energy("energy", energy)
    energy("energyFromFat", energyFromFat)
    mass("chloride", chloride)
    mass("cholesterol", cholesterol)
    mass("chromium", chromium)
    mass("copper", copper)
    mass("dietaryFiber", dietaryFiber)
    mass("folate", folate)
    mass("folicAcid", folicAcid)
    mass("iodine", iodine)
    mass("iron", iron)
    mass("magnesium", magnesium)
    mass("manganese", manganese)
    mass("molybdenum", molybdenum)
    mass("monounsaturatedFat", monounsaturatedFat)
    mass("niacin", niacin)
    mass("pantothenicAcid", pantothenicAcid)
    mass("phosphorus", phosphorus)
    mass("polyunsaturatedFat", polyunsaturatedFat)
    mass("potassium", potassium)
    mass("protein", protein)
    mass("riboflavin", riboflavin)
    mass("saturatedFat", saturatedFat)
    mass("selenium", selenium)
    mass("sodium", sodium)
    mass("sugar", sugar)
    mass("thiamin", thiamin)
    mass("totalCarbohydrate", totalCarbohydrate)
    mass("totalFat", totalFat)
    mass("transFat", transFat)
    mass("unsaturatedFat", unsaturatedFat)
    mass("vitaminA", vitaminA)
    mass("vitaminB12", vitaminB12)
    mass("vitaminB6", vitaminB6)
    mass("vitaminC", vitaminC)
    mass("vitaminD", vitaminD)
    mass("vitaminE", vitaminE)
    mass("vitaminK", vitaminK)
    mass("zinc", zinc)
    return NutritionInput(
        start = startTime.toKotlinInstant(),
        end = endTime.toKotlinInstant(),
        name = name,
        mealType = mealTypeName(mealType),
        nutrients = nutrients,
        origin = metadata.toOrigin(),
    )
}

private fun HydrationRecord.toInput() = HydrationInput(
    start = startTime.toKotlinInstant(),
    end = endTime.toKotlinInstant(),
    milliliters = volume.inMilliliters,
    origin = metadata.toOrigin(),
)
