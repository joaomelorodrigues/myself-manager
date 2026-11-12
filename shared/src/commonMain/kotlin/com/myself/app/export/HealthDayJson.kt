package com.myself.app.export

import kotlinx.datetime.LocalDate
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlin.math.pow
import kotlin.math.round
import kotlin.time.Instant

private val json = Json {
    prettyPrint = true
    encodeDefaults = true
    explicitNulls = true
}

fun HealthDayDocument.encode(): String = json.encodeToString(this)

fun decodeHealthDay(text: String): HealthDayDocument = json.decodeFromString(text)

fun buildHealthDay(
    date: LocalDate,
    exportedAt: Instant,
    inputs: HealthDayInputs,
    aggregates: AggregateTotals = AggregateTotals(),
    readErrors: List<ReadErrorInput> = emptyList(),
): HealthDayDocument {
    val (dayStart, dayEnd) = LisbonTime.dayRange(date)
    val stepsFromRecords = inputs.steps.sumOf { it.count }
    val distanceFromRecords = inputs.distance.sumOf { it.meters }.round3()
    val activeFromRecords = inputs.activeCalories.sumOf { it.kilocalories }.round3()
    val totalFromRecords = inputs.totalCalories.sumOf { it.kilocalories }.round3()

    val summary = DaySummaryJson(
        steps = aggregates.steps ?: stepsFromRecords,
        stepsSource = if (aggregates.steps != null) "health_connect_aggregate" else "sum_of_records",
        distanceMeters = (aggregates.distanceMeters ?: distanceFromRecords).round3(),
        distanceSource = if (aggregates.distanceMeters != null) "health_connect_aggregate" else "sum_of_records",
        activeCaloriesKcal = (aggregates.activeCaloriesKcal ?: activeFromRecords).round3(),
        activeCaloriesSource = if (aggregates.activeCaloriesKcal != null) "health_connect_aggregate" else "sum_of_records",
        totalCaloriesKcal = (aggregates.totalCaloriesKcal ?: totalFromRecords).round3(),
        totalCaloriesSource = if (aggregates.totalCaloriesKcal != null) "health_connect_aggregate" else "sum_of_records",
        sleep = sleepSummary(inputs.sleepSessions, dayStart, dayEnd),
        restingHeartRateBpm = inputs.restingHeartRate.maxByOrNull { it.time }?.beatsPerMinute,
        avgHeartRateVariabilityRmssdMs = averageHrv(inputs.heartRateVariabilityRmssd),
        workouts = inputs.exerciseSessions
            .sortedBy { it.start }
            .map { session ->
                WorkoutSummaryJson(
                    exerciseType = session.exerciseType,
                    start = LisbonTime.format(session.start),
                    end = LisbonTime.format(session.end),
                    durationMinutes = minutesBetween(session.start, session.end),
                    title = session.title,
                    sourcePackage = session.origin.sourcePackage,
                )
            },
        latestWeightKg = inputs.weight.maxByOrNull { it.time }?.value?.round3(),
        latestBodyFatPercent = inputs.bodyFat.maxByOrNull { it.time }?.value?.round3(),
    )

    return HealthDayDocument(
        date = date.toString(),
        timeZone = LisbonTime.zone.id,
        dayStart = LisbonTime.format(dayStart),
        dayEndExclusive = LisbonTime.format(dayEnd),
        exportedAt = LisbonTime.format(exportedAt),
        summary = summary,
        records = HealthRecordsJson(
            steps = inputs.steps.sortedBy { it.start }.map { it.toJson() },
            distance = inputs.distance.sortedBy { it.start }.map { it.toJson() },
            activeCalories = inputs.activeCalories.sortedBy { it.start }.map { it.toJson() },
            totalCalories = inputs.totalCalories.sortedBy { it.start }.map { it.toJson() },
            exerciseSessions = inputs.exerciseSessions.sortedBy { it.start }.map { it.toJson() },
            heartRate = inputs.heartRate.sortedBy { it.start }.map { it.toJson() },
            restingHeartRate = inputs.restingHeartRate.sortedBy { it.time }.map { it.toJson() },
            heartRateVariabilityRmssd = inputs.heartRateVariabilityRmssd.sortedBy { it.time }.map { it.toJson() },
            sleepSessions = inputs.sleepSessions.sortedBy { it.start }.map { it.toJson() },
            weight = inputs.weight.sortedBy { it.time }.map { it.toJson("kg") },
            bodyFat = inputs.bodyFat.sortedBy { it.time }.map { it.toJson("percent") },
            leanBodyMass = inputs.leanBodyMass.sortedBy { it.time }.map { it.toJson("kg") },
            height = inputs.height.sortedBy { it.time }.map { it.toJson("cm") },
            oxygenSaturation = inputs.oxygenSaturation.sortedBy { it.time }.map { it.toJson("percent") },
            bloodPressure = inputs.bloodPressure.sortedBy { it.time }.map { it.toJson() },
            respiratoryRate = inputs.respiratoryRate.sortedBy { it.time }.map { it.toJson("breaths_per_minute") },
            nutrition = inputs.nutrition.sortedBy { it.start }.map { it.toJson() },
            hydration = inputs.hydration.sortedBy { it.start }.map { it.toJson() },
        ),
        readErrors = readErrors.map { ReadErrorJson(it.type, it.message) },
    )
}

private fun sleepSummary(
    sessions: List<SleepSessionInput>,
    windowStart: Instant,
    windowEnd: Instant,
): SleepSummaryJson {
    var awake = 0.0
    var awakeInBed = 0.0
    var sleeping = 0.0
    var light = 0.0
    var deep = 0.0
    var rem = 0.0
    var outOfBed = 0.0
    var unknown = 0.0
    var timeInBed = 0.0
    for (session in sessions) {
        timeInBed += overlapMinutes(session.start, session.end, windowStart, windowEnd)
        if (session.stages.isEmpty()) {
            unknown += overlapMinutes(session.start, session.end, windowStart, windowEnd)
            continue
        }
        for (stage in session.stages) {
            val minutes = overlapMinutes(stage.start, stage.end, windowStart, windowEnd)
            when (stage.stage) {
                "awake" -> awake += minutes
                "awake_in_bed" -> awakeInBed += minutes
                "sleeping" -> sleeping += minutes
                "light" -> light += minutes
                "deep" -> deep += minutes
                "rem" -> rem += minutes
                "out_of_bed" -> outOfBed += minutes
                else -> unknown += minutes
            }
        }
    }
    return SleepSummaryJson(
        sessionCount = sessions.size,
        timeInBedMinutes = timeInBed.round1(),
        asleepMinutes = (sleeping + light + deep + rem).round1(),
        stagesMinutes = StageMinutesJson(
            awake = awake.round1(),
            awakeInBed = awakeInBed.round1(),
            sleeping = sleeping.round1(),
            light = light.round1(),
            deep = deep.round1(),
            rem = rem.round1(),
            outOfBed = outOfBed.round1(),
            unknown = unknown.round1(),
        ),
    )
}

/** Hours asleep in [windowStart, windowEnd). Sessions without stages count the whole overlap. */
fun nightSleepHours(
    sessions: List<SleepSessionInput>,
    windowStart: Instant,
    windowEnd: Instant,
): Double {
    var minutes = 0.0
    for (session in sessions) {
        if (session.stages.isEmpty()) {
            minutes += overlapMinutes(session.start, session.end, windowStart, windowEnd)
            continue
        }
        for (stage in session.stages) {
            if (stage.stage == "awake" || stage.stage == "awake_in_bed" || stage.stage == "out_of_bed") continue
            minutes += overlapMinutes(stage.start, stage.end, windowStart, windowEnd)
        }
    }
    return (minutes / 60.0 * 10.0).let { kotlin.math.round(it) / 10.0 }
}

internal fun overlapMinutes(
    start: Instant,
    end: Instant,
    windowStart: Instant,
    windowEnd: Instant,
): Double {
    val clippedStart = if (start > windowStart) start else windowStart
    val clippedEnd = if (end < windowEnd) end else windowEnd
    if (clippedEnd <= clippedStart) return 0.0
    return millisBetween(clippedStart, clippedEnd) / 60_000.0
}

/**
 * Whole milliseconds from [start] to [end], rounded down like
 * `java.time.Duration.between(start, end).toMillis()`, so the minutes in the day
 * files stay the same as before.
 */
internal fun millisBetween(start: Instant, end: Instant): Long {
    val seconds = end.epochSeconds - start.epochSeconds
    val nanos = end.nanosecondsOfSecond - start.nanosecondsOfSecond
    return seconds * 1000 + nanos.floorDiv(1_000_000)
}

private fun averageHrv(samples: List<HrvInput>): Double? {
    if (samples.isEmpty()) return null
    return samples.map { it.rmssdMillis }.average().round2()
}

private fun minutesBetween(start: Instant, end: Instant): Double =
    (millisBetween(start, end) / 60_000.0).round1()

private fun OriginInput.toJson(): OriginJson = OriginJson(
    recordId = recordId,
    sourcePackage = sourcePackage,
    recordingMethod = recordingMethod,
    lastModified = LisbonTime.format(lastModified),
    device = device,
)

private fun StepsInput.toJson() = StepsJson(
    start = LisbonTime.format(start),
    end = LisbonTime.format(end),
    count = count,
    origin = origin.toJson(),
)

private fun DistanceInput.toJson() = DistanceJson(
    start = LisbonTime.format(start),
    end = LisbonTime.format(end),
    meters = meters.round3(),
    origin = origin.toJson(),
)

private fun CaloriesInput.toJson() = CaloriesJson(
    start = LisbonTime.format(start),
    end = LisbonTime.format(end),
    kilocalories = kilocalories.round3(),
    origin = origin.toJson(),
)

private fun HeartRateInput.toJson() = HeartRateJson(
    start = LisbonTime.format(start),
    end = LisbonTime.format(end),
    samples = samples.sortedBy { it.time }.map {
        HeartRateSampleJson(time = LisbonTime.format(it.time), beatsPerMinute = it.beatsPerMinute)
    },
    origin = origin.toJson(),
)

private fun RestingHeartRateInput.toJson() = RestingHeartRateJson(
    time = LisbonTime.format(time),
    beatsPerMinute = beatsPerMinute,
    origin = origin.toJson(),
)

private fun HrvInput.toJson() = HrvJson(
    time = LisbonTime.format(time),
    rmssdMillis = rmssdMillis.round3(),
    origin = origin.toJson(),
)

private fun SleepSessionInput.toJson() = SleepSessionJson(
    start = LisbonTime.format(start),
    end = LisbonTime.format(end),
    durationMinutes = minutesBetween(start, end),
    title = title,
    notes = notes,
    stages = stages.map {
        SleepStageJson(
            start = LisbonTime.format(it.start),
            end = LisbonTime.format(it.end),
            stage = it.stage,
            durationMinutes = minutesBetween(it.start, it.end),
        )
    },
    origin = origin.toJson(),
)

private fun ExerciseSessionInput.toJson() = ExerciseSessionJson(
    start = LisbonTime.format(start),
    end = LisbonTime.format(end),
    exerciseType = exerciseType,
    durationMinutes = minutesBetween(start, end),
    title = title,
    notes = notes,
    segments = segments.map {
        ExerciseSegmentJson(
            start = LisbonTime.format(it.start),
            end = LisbonTime.format(it.end),
            segmentType = it.segmentType,
            repetitions = it.repetitions,
        )
    },
    laps = laps.map {
        ExerciseLapJson(
            start = LisbonTime.format(it.start),
            end = LisbonTime.format(it.end),
            lengthMeters = it.lengthMeters?.round3(),
        )
    },
    route = route,
    origin = origin.toJson(),
)

private fun InstantMeasureInput.toJson(unit: String) = MeasureJson(
    time = LisbonTime.format(time),
    value = value.round3(),
    unit = unit,
    origin = origin.toJson(),
)

private fun BloodPressureInput.toJson() = BloodPressureJson(
    time = LisbonTime.format(time),
    systolicMmHg = systolicMmHg.round3(),
    diastolicMmHg = diastolicMmHg.round3(),
    bodyPosition = bodyPosition,
    measurementLocation = measurementLocation,
    origin = origin.toJson(),
)

private fun NutritionInput.toJson() = NutritionJson(
    start = LisbonTime.format(start),
    end = LisbonTime.format(end),
    name = name,
    mealType = mealType,
    nutrients = nutrients.mapValues { (_, nutrient) ->
        NutrientJson(value = nutrient.value.round3(), unit = nutrient.unit)
    },
    origin = origin.toJson(),
)

private fun HydrationInput.toJson() = HydrationJson(
    start = LisbonTime.format(start),
    end = LisbonTime.format(end),
    milliliters = milliliters.round3(),
    origin = origin.toJson(),
)

private fun Double.round1(): Double = roundTo(1)
private fun Double.round2(): Double = roundTo(2)
private fun Double.round3(): Double = roundTo(3)

private fun Double.roundTo(places: Int): Double {
    if (!isFinite()) return this
    val factor = 10.0.pow(places)
    return round(this * factor) / factor
}
