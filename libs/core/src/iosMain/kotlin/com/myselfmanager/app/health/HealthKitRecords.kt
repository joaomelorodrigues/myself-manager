package com.myselfmanager.app.health

import com.myselfmanager.app.export.BloodPressureInput
import com.myselfmanager.app.export.ExerciseSessionInput
import com.myselfmanager.app.export.HeartRateInput
import com.myselfmanager.app.export.HeartRateSampleInput
import com.myselfmanager.app.export.LisbonTime
import com.myselfmanager.app.export.NutrientInput
import com.myselfmanager.app.export.NutritionInput
import com.myselfmanager.app.export.OriginInput
import com.myselfmanager.app.export.SleepSessionInput
import com.myselfmanager.app.export.SleepStageInput
import kotlinx.datetime.toLocalDateTime
import platform.Foundation.NSNumber
import platform.HealthKit.HKCategorySample
import platform.HealthKit.HKCategoryValueSleepAnalysisAsleepCore
import platform.HealthKit.HKCategoryValueSleepAnalysisAsleepDeep
import platform.HealthKit.HKCategoryValueSleepAnalysisAsleepREM
import platform.HealthKit.HKCategoryValueSleepAnalysisAsleepUnspecified
import platform.HealthKit.HKCategoryValueSleepAnalysisAwake
import platform.HealthKit.HKCategoryValueSleepAnalysisInBed
import platform.HealthKit.HKCorrelation
import platform.HealthKit.HKDevice
import platform.HealthKit.HKMetadataKeyFoodType
import platform.HealthKit.HKMetadataKeySwimmingLocationType
import platform.HealthKit.HKMetadataKeyWasUserEntered
import platform.HealthKit.HKObject
import platform.HealthKit.HKQuantitySample
import platform.HealthKit.HKSample
import platform.HealthKit.HKUnit
import platform.HealthKit.HKWorkout
import platform.HealthKit.HKWorkoutActivityTypeAmericanFootball
import platform.HealthKit.HKWorkoutActivityTypeArchery
import platform.HealthKit.HKWorkoutActivityTypeAustralianFootball
import platform.HealthKit.HKWorkoutActivityTypeBadminton
import platform.HealthKit.HKWorkoutActivityTypeBarre
import platform.HealthKit.HKWorkoutActivityTypeBaseball
import platform.HealthKit.HKWorkoutActivityTypeBasketball
import platform.HealthKit.HKWorkoutActivityTypeBowling
import platform.HealthKit.HKWorkoutActivityTypeBoxing
import platform.HealthKit.HKWorkoutActivityTypeCardioDance
import platform.HealthKit.HKWorkoutActivityTypeClimbing
import platform.HealthKit.HKWorkoutActivityTypeCooldown
import platform.HealthKit.HKWorkoutActivityTypeCoreTraining
import platform.HealthKit.HKWorkoutActivityTypeCricket
import platform.HealthKit.HKWorkoutActivityTypeCrossCountrySkiing
import platform.HealthKit.HKWorkoutActivityTypeCrossTraining
import platform.HealthKit.HKWorkoutActivityTypeCurling
import platform.HealthKit.HKWorkoutActivityTypeCycling
import platform.HealthKit.HKWorkoutActivityTypeDance
import platform.HealthKit.HKWorkoutActivityTypeDanceInspiredTraining
import platform.HealthKit.HKWorkoutActivityTypeDiscSports
import platform.HealthKit.HKWorkoutActivityTypeDownhillSkiing
import platform.HealthKit.HKWorkoutActivityTypeElliptical
import platform.HealthKit.HKWorkoutActivityTypeEquestrianSports
import platform.HealthKit.HKWorkoutActivityTypeFencing
import platform.HealthKit.HKWorkoutActivityTypeFishing
import platform.HealthKit.HKWorkoutActivityTypeFitnessGaming
import platform.HealthKit.HKWorkoutActivityTypeFlexibility
import platform.HealthKit.HKWorkoutActivityTypeFunctionalStrengthTraining
import platform.HealthKit.HKWorkoutActivityTypeGolf
import platform.HealthKit.HKWorkoutActivityTypeGymnastics
import platform.HealthKit.HKWorkoutActivityTypeHandCycling
import platform.HealthKit.HKWorkoutActivityTypeHandball
import platform.HealthKit.HKWorkoutActivityTypeHighIntensityIntervalTraining
import platform.HealthKit.HKWorkoutActivityTypeHiking
import platform.HealthKit.HKWorkoutActivityTypeHockey
import platform.HealthKit.HKWorkoutActivityTypeHunting
import platform.HealthKit.HKWorkoutActivityTypeJumpRope
import platform.HealthKit.HKWorkoutActivityTypeKickboxing
import platform.HealthKit.HKWorkoutActivityTypeLacrosse
import platform.HealthKit.HKWorkoutActivityTypeMartialArts
import platform.HealthKit.HKWorkoutActivityTypeMindAndBody
import platform.HealthKit.HKWorkoutActivityTypeMixedCardio
import platform.HealthKit.HKWorkoutActivityTypeMixedMetabolicCardioTraining
import platform.HealthKit.HKWorkoutActivityTypeOther
import platform.HealthKit.HKWorkoutActivityTypePaddleSports
import platform.HealthKit.HKWorkoutActivityTypePickleball
import platform.HealthKit.HKWorkoutActivityTypePilates
import platform.HealthKit.HKWorkoutActivityTypePlay
import platform.HealthKit.HKWorkoutActivityTypePreparationAndRecovery
import platform.HealthKit.HKWorkoutActivityTypeRacquetball
import platform.HealthKit.HKWorkoutActivityTypeRowing
import platform.HealthKit.HKWorkoutActivityTypeRugby
import platform.HealthKit.HKWorkoutActivityTypeRunning
import platform.HealthKit.HKWorkoutActivityTypeSailing
import platform.HealthKit.HKWorkoutActivityTypeSkatingSports
import platform.HealthKit.HKWorkoutActivityTypeSnowSports
import platform.HealthKit.HKWorkoutActivityTypeSnowboarding
import platform.HealthKit.HKWorkoutActivityTypeSoccer
import platform.HealthKit.HKWorkoutActivityTypeSocialDance
import platform.HealthKit.HKWorkoutActivityTypeSoftball
import platform.HealthKit.HKWorkoutActivityTypeSquash
import platform.HealthKit.HKWorkoutActivityTypeStairClimbing
import platform.HealthKit.HKWorkoutActivityTypeStairs
import platform.HealthKit.HKWorkoutActivityTypeStepTraining
import platform.HealthKit.HKWorkoutActivityTypeSurfingSports
import platform.HealthKit.HKWorkoutActivityTypeSwimBikeRun
import platform.HealthKit.HKWorkoutActivityTypeSwimming
import platform.HealthKit.HKWorkoutActivityTypeTableTennis
import platform.HealthKit.HKWorkoutActivityTypeTaiChi
import platform.HealthKit.HKWorkoutActivityTypeTennis
import platform.HealthKit.HKWorkoutActivityTypeTrackAndField
import platform.HealthKit.HKWorkoutActivityTypeTraditionalStrengthTraining
import platform.HealthKit.HKWorkoutActivityTypeTransition
import platform.HealthKit.HKWorkoutActivityTypeUnderwaterDiving
import platform.HealthKit.HKWorkoutActivityTypeVolleyball
import platform.HealthKit.HKWorkoutActivityTypeWalking
import platform.HealthKit.HKWorkoutActivityTypeWaterFitness
import platform.HealthKit.HKWorkoutActivityTypeWaterPolo
import platform.HealthKit.HKWorkoutActivityTypeWaterSports
import platform.HealthKit.HKWorkoutActivityTypeWheelchairRunPace
import platform.HealthKit.HKWorkoutActivityTypeWheelchairWalkPace
import platform.HealthKit.HKWorkoutActivityTypeWrestling
import platform.HealthKit.HKWorkoutActivityTypeYoga
import platform.HealthKit.HKWorkoutSwimmingLocationTypeOpenWater
import kotlin.math.roundToLong
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/*
 * HealthKit samples → the same input records Health Connect fills, so both platforms
 * write one `health_YYYY-MM-DD.json` format.
 */

internal val HKSample.start: Instant get() = startDate.asInstant()
internal val HKSample.end: Instant get() = endDate.asInstant()

internal fun HKQuantitySample.valueIn(unit: HKUnit): Double = quantity.doubleValueForUnit(unit)

private val HKObject.sourceId: String get() = sourceRevision.source.bundleIdentifier

private fun HKObject.metadataValue(key: String): Any? = metadata?.get(key)

private fun HKObject.metadataFlag(key: String): Boolean = when (val value = metadataValue(key)) {
    is Boolean -> value
    is NSNumber -> value.boolValue
    else -> false
}

private fun HKObject.metadataText(key: String): String? = (metadataValue(key) as? String)?.takeIf { it.isNotBlank() }

/**
 * HealthKit has no modification time, so [OriginInput.lastModified] is the sample end.
 * It only knows whether a value was typed in by hand, so the method is `manual_entry`
 * (Health Connect's name) or `unknown`.
 */
internal fun HKSample.origin(): OriginInput = OriginInput(
    recordId = UUID.UUIDString,
    sourcePackage = sourceId,
    recordingMethod = if (metadataFlag(HKMetadataKeyWasUserEntered)) "manual_entry" else "unknown",
    lastModified = end,
    device = device?.label(),
)

/** "Apple Watch Watch7,1", "iPhone iPhone16,2", or whatever the writing app set. */
private fun HKDevice.label(): String? =
    listOfNotNull(name ?: model, hardwareVersion)
        .filter { it.isNotBlank() }
        .distinct()
        .joinToString(" ")
        .ifBlank { null }

// Workouts

internal fun HKWorkout.toInput(): ExerciseSessionInput = ExerciseSessionInput(
    start = start,
    end = end,
    exerciseType = workoutTypeName(this),
    title = null,
    notes = null,
    segments = emptyList(),
    laps = emptyList(),
    // Routes are not read on iOS (they would need a separate route permission).
    route = "none",
    origin = origin(),
)

/** Health Connect's exercise names where one matches; otherwise the HealthKit name in snake_case. */
private val workoutTypes: Map<ULong, String> = mapOf(
    HKWorkoutActivityTypeAmericanFootball to "football_american",
    HKWorkoutActivityTypeArchery to "archery",
    HKWorkoutActivityTypeAustralianFootball to "football_australian",
    HKWorkoutActivityTypeBadminton to "badminton",
    HKWorkoutActivityTypeBarre to "barre",
    HKWorkoutActivityTypeBaseball to "baseball",
    HKWorkoutActivityTypeBasketball to "basketball",
    HKWorkoutActivityTypeBowling to "bowling",
    HKWorkoutActivityTypeBoxing to "boxing",
    HKWorkoutActivityTypeCardioDance to "dancing",
    HKWorkoutActivityTypeClimbing to "rock_climbing",
    HKWorkoutActivityTypeCooldown to "cooldown",
    HKWorkoutActivityTypeCoreTraining to "core_training",
    HKWorkoutActivityTypeCricket to "cricket",
    HKWorkoutActivityTypeCrossCountrySkiing to "skiing",
    HKWorkoutActivityTypeCrossTraining to "cross_training",
    HKWorkoutActivityTypeCurling to "curling",
    HKWorkoutActivityTypeCycling to "biking",
    HKWorkoutActivityTypeDance to "dancing",
    HKWorkoutActivityTypeDanceInspiredTraining to "dancing",
    HKWorkoutActivityTypeDiscSports to "frisbee_disc",
    HKWorkoutActivityTypeDownhillSkiing to "skiing",
    HKWorkoutActivityTypeElliptical to "elliptical",
    HKWorkoutActivityTypeEquestrianSports to "equestrian_sports",
    HKWorkoutActivityTypeFencing to "fencing",
    HKWorkoutActivityTypeFishing to "fishing",
    HKWorkoutActivityTypeFitnessGaming to "fitness_gaming",
    HKWorkoutActivityTypeFlexibility to "stretching",
    HKWorkoutActivityTypeFunctionalStrengthTraining to "strength_training",
    HKWorkoutActivityTypeGolf to "golf",
    HKWorkoutActivityTypeGymnastics to "gymnastics",
    HKWorkoutActivityTypeHandCycling to "hand_cycling",
    HKWorkoutActivityTypeHandball to "handball",
    HKWorkoutActivityTypeHighIntensityIntervalTraining to "high_intensity_interval_training",
    HKWorkoutActivityTypeHiking to "hiking",
    HKWorkoutActivityTypeHockey to "hockey",
    HKWorkoutActivityTypeHunting to "hunting",
    HKWorkoutActivityTypeJumpRope to "jump_rope",
    HKWorkoutActivityTypeKickboxing to "kickboxing",
    HKWorkoutActivityTypeLacrosse to "lacrosse",
    HKWorkoutActivityTypeMartialArts to "martial_arts",
    HKWorkoutActivityTypeMindAndBody to "mind_and_body",
    HKWorkoutActivityTypeMixedCardio to "mixed_cardio",
    HKWorkoutActivityTypeMixedMetabolicCardioTraining to "mixed_cardio",
    HKWorkoutActivityTypeOther to "other_workout",
    HKWorkoutActivityTypePaddleSports to "paddling",
    HKWorkoutActivityTypePickleball to "pickleball",
    HKWorkoutActivityTypePilates to "pilates",
    HKWorkoutActivityTypePlay to "play",
    HKWorkoutActivityTypePreparationAndRecovery to "preparation_and_recovery",
    HKWorkoutActivityTypeRacquetball to "racquetball",
    HKWorkoutActivityTypeRowing to "rowing",
    HKWorkoutActivityTypeRugby to "rugby",
    HKWorkoutActivityTypeRunning to "running",
    HKWorkoutActivityTypeSailing to "sailing",
    HKWorkoutActivityTypeSkatingSports to "skating",
    HKWorkoutActivityTypeSnowSports to "snow_sports",
    HKWorkoutActivityTypeSnowboarding to "snowboarding",
    HKWorkoutActivityTypeSoccer to "soccer",
    HKWorkoutActivityTypeSocialDance to "dancing",
    HKWorkoutActivityTypeSoftball to "softball",
    HKWorkoutActivityTypeSquash to "squash",
    HKWorkoutActivityTypeStairClimbing to "stair_climbing",
    HKWorkoutActivityTypeStairs to "stair_climbing",
    HKWorkoutActivityTypeStepTraining to "step_training",
    HKWorkoutActivityTypeSurfingSports to "surfing",
    HKWorkoutActivityTypeSwimBikeRun to "swim_bike_run",
    HKWorkoutActivityTypeTableTennis to "table_tennis",
    HKWorkoutActivityTypeTaiChi to "tai_chi",
    HKWorkoutActivityTypeTennis to "tennis",
    HKWorkoutActivityTypeTrackAndField to "track_and_field",
    HKWorkoutActivityTypeTraditionalStrengthTraining to "weightlifting",
    HKWorkoutActivityTypeTransition to "transition",
    HKWorkoutActivityTypeUnderwaterDiving to "scuba_diving",
    HKWorkoutActivityTypeVolleyball to "volleyball",
    HKWorkoutActivityTypeWalking to "walking",
    HKWorkoutActivityTypeWaterFitness to "water_fitness",
    HKWorkoutActivityTypeWaterPolo to "water_polo",
    HKWorkoutActivityTypeWaterSports to "water_sports",
    HKWorkoutActivityTypeWheelchairRunPace to "wheelchair",
    HKWorkoutActivityTypeWheelchairWalkPace to "wheelchair",
    HKWorkoutActivityTypeWrestling to "wrestling",
    HKWorkoutActivityTypeYoga to "yoga",
)

private fun workoutTypeName(workout: HKWorkout): String {
    val type = workout.workoutActivityType
    if (type == HKWorkoutActivityTypeSwimming) {
        val location = (workout.metadataValue(HKMetadataKeySwimmingLocationType) as? NSNumber)?.longValue
        return if (location == HKWorkoutSwimmingLocationTypeOpenWater) "swimming_open_water" else "swimming_pool"
    }
    return workoutTypes[type] ?: "exercise_type_hk_$type"
}

// Heart rate

/**
 * HealthKit stores one sample per reading. Health Connect groups readings into
 * records, so readings of one source and device are grouped per Lisbon hour.
 * A Watch series sample (count > 1) contributes its single summary value.
 */
internal fun heartRateRecords(samples: List<HKQuantitySample>): List<HeartRateInput> =
    samples
        .groupBy { sample ->
            val local = sample.start.toLocalDateTime(LisbonTime.zone)
            listOf(sample.sourceId, sample.device?.label(), local.date.toString(), local.hour.toString())
        }
        .values
        .map { group ->
            HeartRateInput(
                start = group.minOf { it.start },
                end = group.maxOf { it.end },
                samples = group.map { HeartRateSampleInput(it.start, it.valueIn(Units.perMinute).roundToLong()) },
                origin = group.first().origin(),
            )
        }

// Sleep

/** A gap longer than this between two samples of one source starts a new session. */
private val SESSION_GAP = 1.hours

/** Gaps between stages shorter than this are not reported as time awake in bed. */
private val MIN_IN_BED_GAP = 1.minutes

private class SleepPiece(val sample: HKCategorySample) {
    val start = sample.start
    val end = sample.end
    val inBed = sample.value == HKCategoryValueSleepAnalysisInBed
}

/**
 * HealthKit has no sleep sessions, only stage samples. Samples of one source become a
 * session until a gap of more than an hour, like a Health Connect `SleepSessionRecord`.
 *
 * Stages map to the Health Connect names: core → light, asleep (unspecified) →
 * sleeping, awake → awake. "In bed" only widens the session; the in-bed time not
 * covered by a stage becomes `awake_in_bed`. A night with only "in bed" samples (an
 * iPhone without a Watch) is a session without stages, which counts as sleep like a
 * Health Connect session without stage data.
 */
internal fun sleepSessions(samples: List<HKCategorySample>): List<SleepSessionInput> =
    samples
        .groupBy { it.sourceId }
        .values
        .flatMap { own -> clusters(own.map(::SleepPiece).sortedBy { it.start }) }
        .map { it.toSession() }

private fun clusters(pieces: List<SleepPiece>): List<List<SleepPiece>> {
    val out = mutableListOf<MutableList<SleepPiece>>()
    var clusterEnd: Instant? = null
    for (piece in pieces) {
        val currentEnd = clusterEnd
        if (currentEnd == null || piece.start - currentEnd > SESSION_GAP) {
            out += mutableListOf(piece)
            clusterEnd = piece.end
        } else {
            out.last() += piece
            if (piece.end > currentEnd) clusterEnd = piece.end
        }
    }
    return out
}

private fun List<SleepPiece>.toSession(): SleepSessionInput {
    val staged = filterNot { it.inBed }
    val stages = if (staged.isEmpty()) {
        emptyList()
    } else {
        val asleepOrAwake = staged.map { SleepStageInput(it.start, it.end, sleepStageName(it.sample.value)) }
        val awakeInBed = filter { it.inBed }
            .flatMap { uncovered(it.start, it.end, staged) }
            .map { (start, end) -> SleepStageInput(start, end, "awake_in_bed") }
        (asleepOrAwake + awakeInBed).sortedBy { it.start }
    }
    return SleepSessionInput(
        start = minOf { it.start },
        end = maxOf { it.end },
        title = null,
        notes = null,
        stages = stages,
        origin = first().sample.origin(),
    )
}

private fun sleepStageName(value: Long): String = when (value) {
    HKCategoryValueSleepAnalysisAsleepUnspecified -> "sleeping"
    HKCategoryValueSleepAnalysisAwake -> "awake"
    HKCategoryValueSleepAnalysisAsleepCore -> "light"
    HKCategoryValueSleepAnalysisAsleepDeep -> "deep"
    HKCategoryValueSleepAnalysisAsleepREM -> "rem"
    HKCategoryValueSleepAnalysisInBed -> "awake_in_bed"
    else -> "unknown"
}

/** Parts of [start, end) not covered by any of [covers] (sorted by start). */
private fun uncovered(start: Instant, end: Instant, covers: List<SleepPiece>): List<Pair<Instant, Instant>> {
    val gaps = mutableListOf<Pair<Instant, Instant>>()
    var cursor = start
    for (cover in covers) {
        if (cover.end <= cursor) continue
        if (cover.start >= end) break
        if (cover.start > cursor) gaps += cursor to cover.start
        cursor = cover.end
        if (cursor >= end) break
    }
    if (cursor < end) gaps += cursor to end
    return gaps.filter { (from, to) -> to - from >= MIN_IN_BED_GAP }
}

// Blood pressure

internal fun HKCorrelation.toBloodPressure(): BloodPressureInput? {
    val systolic = objectsForType(HealthKitTypes.systolic).firstOrNull() as? HKQuantitySample ?: return null
    val diastolic = objectsForType(HealthKitTypes.diastolic).firstOrNull() as? HKQuantitySample ?: return null
    return BloodPressureInput(
        time = start,
        systolicMmHg = systolic.valueIn(Units.mmHg),
        diastolicMmHg = diastolic.valueIn(Units.mmHg),
        // HealthKit has no standard body position or measurement location.
        bodyPosition = "unknown",
        measurementLocation = "unknown",
        origin = origin(),
    )
}

// Nutrition

/**
 * Each food correlation (a logged food with its nutrients) is one record. Nutrient
 * samples outside a food are grouped by start, end and source: that is how apps
 * write one meal as several samples.
 */
internal fun nutritionRecords(foods: List<HKCorrelation>, nutrients: List<HKQuantitySample>): List<NutritionInput> {
    val insideFoods = mutableSetOf<String>()
    val fromFoods = foods.map { food ->
        val parts = food.objects.filterIsInstance<HKQuantitySample>()
        parts.forEach { insideFoods += it.UUID.UUIDString }
        nutritionInput(food, food.metadataText(HKMetadataKeyFoodType), parts)
    }
    val loose = nutrients
        .filter { it.UUID.UUIDString !in insideFoods }
        .groupBy { Triple(it.start, it.end, it.sourceId) }
        .values
        .map { group -> nutritionInput(group.first(), group.firstNotNullOfOrNull { it.metadataText(HKMetadataKeyFoodType) }, group) }
    return fromFoods + loose
}

private fun nutritionInput(record: HKSample, name: String?, parts: List<HKQuantitySample>): NutritionInput {
    val byType = parts.groupBy { it.quantityType.identifier }
    val values = linkedMapOf<String, NutrientInput>()
    for (nutrient in HealthKitTypes.nutrients) {
        val samples = byType[nutrient.type.identifier] ?: continue
        val usable = samples.filter { it.quantity.isCompatibleWithUnit(nutrient.unit) }
        if (usable.isEmpty()) continue
        values[nutrient.name] = NutrientInput(usable.sumOf { it.valueIn(nutrient.unit) }, nutrient.unitLabel)
    }
    return NutritionInput(
        start = record.start,
        end = record.end,
        name = name,
        // HealthKit has no meal type.
        mealType = "unknown",
        nutrients = values,
        origin = record.origin(),
    )
}
