package com.myself.app.health

import androidx.health.connect.client.permission.HealthPermission
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.BloodPressureRecord
import androidx.health.connect.client.records.BodyFatRecord
import androidx.health.connect.client.records.DistanceRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.HeartRateVariabilityRmssdRecord
import androidx.health.connect.client.records.HeightRecord
import androidx.health.connect.client.records.HydrationRecord
import androidx.health.connect.client.records.LeanBodyMassRecord
import androidx.health.connect.client.records.NutritionRecord
import androidx.health.connect.client.records.OxygenSaturationRecord
import androidx.health.connect.client.records.RespiratoryRateRecord
import androidx.health.connect.client.records.RestingHeartRateRecord
import androidx.health.connect.client.records.SleepSessionRecord
import androidx.health.connect.client.records.StepsRecord
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.records.WeightRecord
import kotlin.reflect.KClass
import androidx.health.connect.client.records.Record

object HealthPermissions {
    val recordTypes: List<Pair<String, KClass<out Record>>> = listOf(
        "steps" to StepsRecord::class,
        "distance" to DistanceRecord::class,
        "activeCalories" to ActiveCaloriesBurnedRecord::class,
        "totalCalories" to TotalCaloriesBurnedRecord::class,
        "exerciseSessions" to ExerciseSessionRecord::class,
        "heartRate" to HeartRateRecord::class,
        "restingHeartRate" to RestingHeartRateRecord::class,
        "heartRateVariabilityRmssd" to HeartRateVariabilityRmssdRecord::class,
        "sleepSessions" to SleepSessionRecord::class,
        "weight" to WeightRecord::class,
        "bodyFat" to BodyFatRecord::class,
        "leanBodyMass" to LeanBodyMassRecord::class,
        "height" to HeightRecord::class,
        "oxygenSaturation" to OxygenSaturationRecord::class,
        "bloodPressure" to BloodPressureRecord::class,
        "respiratoryRate" to RespiratoryRateRecord::class,
        "nutrition" to NutritionRecord::class,
        "hydration" to HydrationRecord::class,
    )

    fun dataPermissions(): Set<String> =
        recordTypes.map { HealthPermission.getReadPermission(it.second) }.toSet() +
            HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY

    fun backgroundPermission(): String = HealthPermission.PERMISSION_READ_HEALTH_DATA_IN_BACKGROUND

    fun historyPermission(): String = HealthPermission.PERMISSION_READ_HEALTH_DATA_HISTORY

    fun all(): Set<String> = dataPermissions() + backgroundPermission()
}

class HealthPermissionException(
    message: String,
    val blocksSync: Boolean,
) : Exception(message)
