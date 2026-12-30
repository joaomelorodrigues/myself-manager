package com.myselfmanager.app.export

import kotlin.time.Instant

data class OriginInput(
    val recordId: String,
    val sourcePackage: String,
    val recordingMethod: String,
    val lastModified: Instant,
    val device: String? = null,
)

data class StepsInput(
    val start: Instant,
    val end: Instant,
    val count: Long,
    val origin: OriginInput,
)

data class DistanceInput(
    val start: Instant,
    val end: Instant,
    val meters: Double,
    val origin: OriginInput,
)

data class CaloriesInput(
    val start: Instant,
    val end: Instant,
    val kilocalories: Double,
    val origin: OriginInput,
)

data class HeartRateSampleInput(
    val time: Instant,
    val beatsPerMinute: Long,
)

data class HeartRateInput(
    val start: Instant,
    val end: Instant,
    val samples: List<HeartRateSampleInput>,
    val origin: OriginInput,
)

data class RestingHeartRateInput(
    val time: Instant,
    val beatsPerMinute: Long,
    val origin: OriginInput,
)

data class HrvInput(
    val time: Instant,
    val rmssdMillis: Double,
    val origin: OriginInput,
)

data class SleepStageInput(
    val start: Instant,
    val end: Instant,
    val stage: String,
)

data class SleepSessionInput(
    val start: Instant,
    val end: Instant,
    val title: String?,
    val notes: String?,
    val stages: List<SleepStageInput>,
    val origin: OriginInput,
)

data class ExerciseSegmentInput(
    val start: Instant,
    val end: Instant,
    val segmentType: String,
    val repetitions: Int,
)

data class ExerciseLapInput(
    val start: Instant,
    val end: Instant,
    val lengthMeters: Double?,
)

data class ExerciseSessionInput(
    val start: Instant,
    val end: Instant,
    val exerciseType: String,
    val title: String?,
    val notes: String?,
    val segments: List<ExerciseSegmentInput>,
    val laps: List<ExerciseLapInput>,
    val route: String,
    val origin: OriginInput,
)

data class InstantMeasureInput(
    val time: Instant,
    val value: Double,
    val origin: OriginInput,
)

data class BloodPressureInput(
    val time: Instant,
    val systolicMmHg: Double,
    val diastolicMmHg: Double,
    val bodyPosition: String,
    val measurementLocation: String,
    val origin: OriginInput,
)

data class NutrientInput(
    val value: Double,
    val unit: String,
)

data class NutritionInput(
    val start: Instant,
    val end: Instant,
    val name: String?,
    val mealType: String,
    val nutrients: Map<String, NutrientInput>,
    val origin: OriginInput,
)

data class HydrationInput(
    val start: Instant,
    val end: Instant,
    val milliliters: Double,
    val origin: OriginInput,
)

data class HealthDayInputs(
    val steps: List<StepsInput> = emptyList(),
    val distance: List<DistanceInput> = emptyList(),
    val activeCalories: List<CaloriesInput> = emptyList(),
    val totalCalories: List<CaloriesInput> = emptyList(),
    val exerciseSessions: List<ExerciseSessionInput> = emptyList(),
    val heartRate: List<HeartRateInput> = emptyList(),
    val restingHeartRate: List<RestingHeartRateInput> = emptyList(),
    val heartRateVariabilityRmssd: List<HrvInput> = emptyList(),
    val sleepSessions: List<SleepSessionInput> = emptyList(),
    val weight: List<InstantMeasureInput> = emptyList(),
    val bodyFat: List<InstantMeasureInput> = emptyList(),
    val leanBodyMass: List<InstantMeasureInput> = emptyList(),
    val height: List<InstantMeasureInput> = emptyList(),
    val oxygenSaturation: List<InstantMeasureInput> = emptyList(),
    val bloodPressure: List<BloodPressureInput> = emptyList(),
    val respiratoryRate: List<InstantMeasureInput> = emptyList(),
    val nutrition: List<NutritionInput> = emptyList(),
    val hydration: List<HydrationInput> = emptyList(),
)

data class AggregateTotals(
    val steps: Long? = null,
    val distanceMeters: Double? = null,
    val activeCaloriesKcal: Double? = null,
    val totalCaloriesKcal: Double? = null,
    /** Written as `summary.*Source` when a total comes from the store's own de-duplicated sum. */
    val source: String = "health_connect_aggregate",
)

data class ReadErrorInput(
    val type: String,
    val message: String,
)
