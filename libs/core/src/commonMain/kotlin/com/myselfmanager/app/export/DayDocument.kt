package com.myselfmanager.app.export

import kotlinx.serialization.Serializable

@Serializable
data class OriginJson(
    val recordId: String,
    val sourcePackage: String,
    val recordingMethod: String,
    val lastModified: String,
    val device: String? = null,
)

@Serializable
data class StepsJson(
    val start: String,
    val end: String,
    val count: Long,
    val unit: String = "count",
    val origin: OriginJson,
)

@Serializable
data class DistanceJson(
    val start: String,
    val end: String,
    val meters: Double,
    val unit: String = "m",
    val origin: OriginJson,
)

@Serializable
data class CaloriesJson(
    val start: String,
    val end: String,
    val kilocalories: Double,
    val unit: String = "kcal",
    val origin: OriginJson,
)

@Serializable
data class HeartRateSampleJson(
    val time: String,
    val beatsPerMinute: Long,
    val unit: String = "bpm",
)

@Serializable
data class HeartRateJson(
    val start: String,
    val end: String,
    val samples: List<HeartRateSampleJson>,
    val unit: String = "bpm",
    val origin: OriginJson,
)

@Serializable
data class RestingHeartRateJson(
    val time: String,
    val beatsPerMinute: Long,
    val unit: String = "bpm",
    val origin: OriginJson,
)

@Serializable
data class HrvJson(
    val time: String,
    val rmssdMillis: Double,
    val unit: String = "ms",
    val origin: OriginJson,
)

@Serializable
data class SleepStageJson(
    val start: String,
    val end: String,
    val stage: String,
    val durationMinutes: Double,
)

@Serializable
data class SleepSessionJson(
    val start: String,
    val end: String,
    val durationMinutes: Double,
    val title: String? = null,
    val notes: String? = null,
    val stages: List<SleepStageJson>,
    val origin: OriginJson,
)

@Serializable
data class ExerciseSegmentJson(
    val start: String,
    val end: String,
    val segmentType: String,
    val repetitions: Int,
)

@Serializable
data class ExerciseLapJson(
    val start: String,
    val end: String,
    val lengthMeters: Double? = null,
    val unit: String = "m",
)

@Serializable
data class ExerciseSessionJson(
    val start: String,
    val end: String,
    val exerciseType: String,
    val durationMinutes: Double,
    val title: String? = null,
    val notes: String? = null,
    val segments: List<ExerciseSegmentJson>,
    val laps: List<ExerciseLapJson>,
    val route: String,
    val origin: OriginJson,
)

@Serializable
data class MeasureJson(
    val time: String,
    val value: Double,
    val unit: String,
    val origin: OriginJson,
)

@Serializable
data class BloodPressureJson(
    val time: String,
    val systolicMmHg: Double,
    val diastolicMmHg: Double,
    val unit: String = "mmHg",
    val bodyPosition: String,
    val measurementLocation: String,
    val origin: OriginJson,
)

@Serializable
data class NutrientJson(
    val value: Double,
    val unit: String,
)

@Serializable
data class NutritionJson(
    val start: String,
    val end: String,
    val name: String? = null,
    val mealType: String,
    val nutrients: Map<String, NutrientJson>,
    val origin: OriginJson,
)

@Serializable
data class HydrationJson(
    val start: String,
    val end: String,
    val milliliters: Double,
    val unit: String = "ml",
    val origin: OriginJson,
)

@Serializable
data class HealthRecordsJson(
    val steps: List<StepsJson>,
    val distance: List<DistanceJson>,
    val activeCalories: List<CaloriesJson>,
    val totalCalories: List<CaloriesJson>,
    val exerciseSessions: List<ExerciseSessionJson>,
    val heartRate: List<HeartRateJson>,
    val restingHeartRate: List<RestingHeartRateJson>,
    val heartRateVariabilityRmssd: List<HrvJson>,
    val sleepSessions: List<SleepSessionJson>,
    val weight: List<MeasureJson>,
    val bodyFat: List<MeasureJson>,
    val leanBodyMass: List<MeasureJson>,
    val height: List<MeasureJson>,
    val oxygenSaturation: List<MeasureJson>,
    val bloodPressure: List<BloodPressureJson>,
    val respiratoryRate: List<MeasureJson>,
    val nutrition: List<NutritionJson>,
    val hydration: List<HydrationJson>,
)

@Serializable
data class StageMinutesJson(
    val awake: Double = 0.0,
    val awakeInBed: Double = 0.0,
    val sleeping: Double = 0.0,
    val light: Double = 0.0,
    val deep: Double = 0.0,
    val rem: Double = 0.0,
    val outOfBed: Double = 0.0,
    val unknown: Double = 0.0,
)

@Serializable
data class SleepSummaryJson(
    val sessionCount: Int,
    val timeInBedMinutes: Double,
    val asleepMinutes: Double,
    val stagesMinutes: StageMinutesJson,
)

@Serializable
data class WorkoutSummaryJson(
    val exerciseType: String,
    val start: String,
    val end: String,
    val durationMinutes: Double,
    val title: String? = null,
    val sourcePackage: String,
)

@Serializable
data class DaySummaryJson(
    val steps: Long,
    val stepsSource: String,
    val distanceMeters: Double,
    val distanceSource: String,
    val activeCaloriesKcal: Double,
    val activeCaloriesSource: String,
    val totalCaloriesKcal: Double,
    val totalCaloriesSource: String,
    val sleep: SleepSummaryJson,
    val restingHeartRateBpm: Long? = null,
    val avgHeartRateVariabilityRmssdMs: Double? = null,
    val workouts: List<WorkoutSummaryJson>,
    val latestWeightKg: Double? = null,
    val latestBodyFatPercent: Double? = null,
)

@Serializable
data class ReadErrorJson(
    val type: String,
    val message: String,
)

@Serializable
data class HealthDayDocument(
    val date: String,
    val timeZone: String,
    val dayStart: String,
    val dayEndExclusive: String,
    val exportedAt: String,
    val summary: DaySummaryJson,
    val records: HealthRecordsJson,
    val readErrors: List<ReadErrorJson> = emptyList(),
)

/** True when at least one Health Connect record was read for the day. */
fun HealthRecordsJson.hasRecords(): Boolean =
    steps.isNotEmpty() ||
        distance.isNotEmpty() ||
        activeCalories.isNotEmpty() ||
        totalCalories.isNotEmpty() ||
        exerciseSessions.isNotEmpty() ||
        heartRate.isNotEmpty() ||
        restingHeartRate.isNotEmpty() ||
        heartRateVariabilityRmssd.isNotEmpty() ||
        sleepSessions.isNotEmpty() ||
        weight.isNotEmpty() ||
        bodyFat.isNotEmpty() ||
        leanBodyMass.isNotEmpty() ||
        height.isNotEmpty() ||
        oxygenSaturation.isNotEmpty() ||
        bloodPressure.isNotEmpty() ||
        respiratoryRate.isNotEmpty() ||
        nutrition.isNotEmpty() ||
        hydration.isNotEmpty()
