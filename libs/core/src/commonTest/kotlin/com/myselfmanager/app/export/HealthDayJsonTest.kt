package com.myselfmanager.app.export

import com.myselfmanager.app.platform.minusDays
import kotlinx.datetime.LocalDate
import kotlinx.datetime.atTime
import kotlinx.datetime.toInstant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class HealthDayJsonTest {
    private val modified = Instant.parse("2026-10-21T18:00:00Z")

    @Test
    fun buildsLisbonDayFileWithGroupedRecordsUnitsAndSummary() {
        val date = LocalDate.parse("2026-10-21")
        val samsung = origin("com.sec.android.app.shealth")
        val phone = origin("com.google.android.apps.fitness")
        val dayStart = LisbonTime.dayRange(date).first

        val document = buildHealthDay(
            date = date,
            exportedAt = Instant.parse("2026-10-21T17:04:11Z"),
            aggregates = AggregateTotals(steps = 1400, distanceMeters = 6100.0, activeCaloriesKcal = 320.0),
            inputs = HealthDayInputs(
                steps = listOf(
                    StepsInput(dayStart.plusSeconds(8 * 3600), dayStart.plusSeconds(9 * 3600), 1000, samsung),
                    StepsInput(dayStart.plusSeconds(10 * 3600), dayStart.plusSeconds(11 * 3600), 500, phone),
                ),
                distance = listOf(
                    DistanceInput(dayStart.plusSeconds(8 * 3600), dayStart.plusSeconds(9 * 3600), 1500.5, samsung),
                ),
                activeCalories = listOf(
                    CaloriesInput(dayStart.plusSeconds(8 * 3600), dayStart.plusSeconds(9 * 3600), 120.0, samsung),
                ),
                totalCalories = listOf(
                    CaloriesInput(dayStart.plusSeconds(8 * 3600), dayStart.plusSeconds(12 * 3600), 900.0, samsung),
                ),
                exerciseSessions = listOf(
                    ExerciseSessionInput(
                        start = dayStart.plusSeconds(8 * 3600),
                        end = dayStart.plusSeconds(8 * 3600 + 32 * 60),
                        exerciseType = "running",
                        title = "Morning run",
                        notes = null,
                        segments = listOf(
                            ExerciseSegmentInput(
                                start = dayStart.plusSeconds(8 * 3600),
                                end = dayStart.plusSeconds(8 * 3600 + 32 * 60),
                                segmentType = "running",
                                repetitions = 0,
                            ),
                        ),
                        laps = listOf(
                            ExerciseLapInput(
                                start = dayStart.plusSeconds(8 * 3600),
                                end = dayStart.plusSeconds(8 * 3600 + 32 * 60),
                                lengthMeters = 5200.0,
                            ),
                        ),
                        route = "omitted",
                        origin = samsung,
                    ),
                ),
                heartRate = listOf(
                    HeartRateInput(
                        start = dayStart.plusSeconds(8 * 3600),
                        end = dayStart.plusSeconds(8 * 3600 + 60),
                        samples = listOf(
                            HeartRateSampleInput(dayStart.plusSeconds(8 * 3600), 72),
                            HeartRateSampleInput(dayStart.plusSeconds(8 * 3600 + 30), 110),
                        ),
                        origin = samsung,
                    ),
                ),
                restingHeartRate = listOf(
                    RestingHeartRateInput(dayStart.plusSeconds(7 * 3600), 60, samsung),
                    RestingHeartRateInput(dayStart.plusSeconds(21 * 3600), 54, samsung),
                ),
                heartRateVariabilityRmssd = listOf(
                    HrvInput(dayStart.plusSeconds(7 * 3600), 40.0, samsung),
                    HrvInput(dayStart.plusSeconds(21 * 3600), 50.0, samsung),
                ),
                sleepSessions = listOf(overnightSleep(date, samsung)),
                weight = listOf(
                    InstantMeasureInput(dayStart.plusSeconds(7 * 3600), 76.4, samsung),
                    InstantMeasureInput(dayStart.plusSeconds(20 * 3600), 75.2, samsung),
                ),
                bodyFat = listOf(
                    InstantMeasureInput(dayStart.plusSeconds(20 * 3600), 18.4, samsung),
                ),
                leanBodyMass = listOf(InstantMeasureInput(dayStart.plusSeconds(20 * 3600), 61.3, samsung)),
                height = listOf(InstantMeasureInput(dayStart.plusSeconds(20 * 3600), 178.0, samsung)),
                oxygenSaturation = listOf(InstantMeasureInput(dayStart.plusSeconds(7 * 3600), 98.0, samsung)),
                bloodPressure = listOf(
                    BloodPressureInput(
                        time = dayStart.plusSeconds(7 * 3600),
                        systolicMmHg = 118.0,
                        diastolicMmHg = 76.0,
                        bodyPosition = "sitting_down",
                        measurementLocation = "left_upper_arm",
                        origin = samsung,
                    ),
                ),
                respiratoryRate = listOf(InstantMeasureInput(dayStart.plusSeconds(3 * 3600), 14.0, samsung)),
                nutrition = listOf(
                    NutritionInput(
                        start = dayStart.plusSeconds(13 * 3600),
                        end = dayStart.plusSeconds(13 * 3600 + 20 * 60),
                        name = "Lunch",
                        mealType = "lunch",
                        nutrients = mapOf(
                            "energy" to NutrientInput(640.0, "kcal"),
                            "protein" to NutrientInput(32.5, "g"),
                        ),
                        origin = samsung,
                    ),
                ),
                hydration = listOf(
                    HydrationInput(
                        start = dayStart.plusSeconds(9 * 3600),
                        end = dayStart.plusSeconds(9 * 3600 + 60),
                        milliliters = 250.0,
                        origin = samsung,
                    ),
                ),
            ),
        )

        assertEquals("2026-10-21", document.date)
        assertEquals("Europe/Lisbon", document.timeZone)
        assertEquals("2026-10-21T00:00:00+01:00", document.dayStart)
        assertEquals("2026-10-22T00:00:00+01:00", document.dayEndExclusive)
        assertEquals("2026-10-21T18:04:11+01:00", document.exportedAt)
        assertEquals(healthFileName(date), "health_2026-10-21.json")

        assertEquals(1400L, document.summary.steps)
        assertEquals("health_connect_aggregate", document.summary.stepsSource)
        assertEquals(6100.0, document.summary.distanceMeters, 0.001)
        assertEquals(320.0, document.summary.activeCaloriesKcal, 0.001)
        assertEquals(900.0, document.summary.totalCaloriesKcal, 0.001)
        assertEquals("sum_of_records", document.summary.totalCaloriesSource)
        assertEquals(54L, document.summary.restingHeartRateBpm)
        assertEquals(45.0, document.summary.avgHeartRateVariabilityRmssdMs!!, 0.001)
        assertEquals(75.2, document.summary.latestWeightKg!!, 0.001)
        assertEquals(18.4, document.summary.latestBodyFatPercent!!, 0.001)
        assertEquals(1, document.summary.workouts.size)
        assertEquals("running", document.summary.workouts[0].exerciseType)
        assertEquals(32.0, document.summary.workouts[0].durationMinutes, 0.001)
        assertEquals("com.sec.android.app.shealth", document.summary.workouts[0].sourcePackage)
        assertEquals(420.0, document.summary.sleep.timeInBedMinutes, 0.001)
        assertEquals(420.0, document.summary.sleep.asleepMinutes, 0.001)
        assertEquals(60.0, document.summary.sleep.stagesMinutes.deep, 0.001)
        assertEquals(120.0, document.summary.sleep.stagesMinutes.rem, 0.001)
        assertEquals(240.0, document.summary.sleep.stagesMinutes.light, 0.001)

        assertEquals(2, document.records.steps.size)
        assertEquals("count", document.records.steps[0].unit)
        assertEquals("com.sec.android.app.shealth", document.records.steps[0].origin.sourcePackage)
        assertEquals("com.google.android.apps.fitness", document.records.steps[1].origin.sourcePackage)
        assertEquals("m", document.records.distance[0].unit)
        assertEquals("kcal", document.records.activeCalories[0].unit)
        assertEquals("bpm", document.records.heartRate[0].unit)
        assertEquals(110L, document.records.heartRate[0].samples[1].beatsPerMinute)
        assertEquals("ms", document.records.heartRateVariabilityRmssd[0].unit)
        assertEquals("omitted", document.records.exerciseSessions[0].route)
        assertEquals("running", document.records.exerciseSessions[0].segments[0].segmentType)
        assertEquals(5200.0, document.records.exerciseSessions[0].laps[0].lengthMeters!!, 0.001)
        assertEquals("kg", document.records.weight[0].unit)
        assertEquals("percent", document.records.bodyFat[0].unit)
        assertEquals("cm", document.records.height[0].unit)
        assertEquals("mmHg", document.records.bloodPressure[0].unit)
        assertEquals("breaths_per_minute", document.records.respiratoryRate[0].unit)
        assertEquals("ml", document.records.hydration[0].unit)
        assertEquals("g", document.records.nutrition[0].nutrients.getValue("protein").unit)
        assertEquals("kcal", document.records.nutrition[0].nutrients.getValue("energy").unit)
        assertEquals("deep", document.records.sleepSessions[0].stages[0].stage)

        val encoded = document.encode()
        assertTrue(encoded.contains("\"timeZone\": \"Europe/Lisbon\""))
        assertTrue(encoded.contains("\"sourcePackage\": \"com.sec.android.app.shealth\""))
        assertTrue(encoded.contains("2026-10-21T00:30:00+01:00") || encoded.contains("2026-10-21T08:00:00+01:00"))
        val decoded = decodeHealthDay(encoded)
        assertEquals(document.summary.steps, decoded.summary.steps)
        assertEquals(document.records.steps[0].origin.sourcePackage, decoded.records.steps[0].origin.sourcePackage)
        assertEquals(document.records.exerciseSessions[0].route, decoded.records.exerciseSessions[0].route)
    }

    @Test
    fun emptyDayStillHasEveryRecordGroupAndNullSummaryFields() {
        val document = buildHealthDay(
            date = LocalDate.parse("2026-01-02"),
            exportedAt = Instant.parse("2026-01-02T12:00:00Z"),
            inputs = HealthDayInputs(),
        )
        assertEquals(0, document.records.steps.size)
        assertEquals(0, document.records.sleepSessions.size)
        assertEquals(0, document.records.hydration.size)
        assertNull(document.summary.restingHeartRateBpm)
        assertNull(document.summary.avgHeartRateVariabilityRmssdMs)
        assertNull(document.summary.latestWeightKg)
        assertTrue(document.summary.workouts.isEmpty())
        assertEquals("sum_of_records", document.summary.stepsSource)
        assertEquals(0L, document.summary.steps)
        assertTrue(document.encode().contains("\"heartRateVariabilityRmssd\": ["))
    }

    @Test
    fun sleepThatCrossesMidnightIsClippedToTheLisbonDay() {
        val date = LocalDate.parse("2026-10-21")
        val document = buildHealthDay(
            date = date,
            exportedAt = Instant.parse("2026-10-21T10:00:00Z"),
            inputs = HealthDayInputs(sleepSessions = listOf(overnightSleep(date, origin("com.sec.android.app.shealth")))),
        )
        assertEquals(420.0, document.summary.sleep.timeInBedMinutes, 0.001)
        assertEquals(540.0, document.records.sleepSessions[0].durationMinutes, 0.001)
    }

    private fun overnightSleep(date: LocalDate, origin: OriginInput): SleepSessionInput {
        val start = date.minusDays(1).atTime(22, 0).toInstant(LisbonTime.zone)
        val deepEnd = date.atTime(1, 0).toInstant(LisbonTime.zone)
        val remEnd = date.atTime(3, 0).toInstant(LisbonTime.zone)
        val end = date.atTime(7, 0).toInstant(LisbonTime.zone)
        return SleepSessionInput(
            start = start,
            end = end,
            title = null,
            notes = null,
            stages = listOf(
                SleepStageInput(start, deepEnd, "deep"),
                SleepStageInput(deepEnd, remEnd, "rem"),
                SleepStageInput(remEnd, end, "light"),
            ),
            origin = origin,
        )
    }

    private fun origin(pkg: String) = OriginInput(
        recordId = "rec-$pkg",
        sourcePackage = pkg,
        recordingMethod = "automatically_recorded",
        lastModified = modified,
        device = "watch Samsung Galaxy Watch",
    )

    private fun Instant.plusSeconds(seconds: Int): Instant = this + seconds.seconds
}
