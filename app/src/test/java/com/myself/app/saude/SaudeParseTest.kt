package com.myself.app.saude

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import com.myself.app.export.decodeHealthDay

class SaudeParseTest {
    @Test
    fun foodLogUsesPortugueseMealsAndSurvivesMissingFields() {
        val parsed = parseFoodLog(
            """
            {"date":"2026-10-22","timezone":"Europe/Lisbon","source":"log",
             "meals":[
               {"meal":"lunch","time":"14:45","description":"Grão",
                "items":[{"food":"cooked chickpeas","grams":280,"kcal":460,"protein_g":25,"carbs_g":76,"fat_g":7,"fiber_g":21}],
                "totals":{"kcal":809,"protein_g":36,"carbs_g":106,"fat_g":29,"fiber_g":27}},
               {"meal":"snack"}
             ],
             "day_totals":{"kcal":809,"protein_g":36,"carbs_g":106,"fat_g":29,"fiber_g":27}}
            """.trimIndent(),
        )
        assertEquals(809, parsed.kcal)
        assertEquals(36.0, parsed.proteinG!!, 0.01)
        assertEquals("Almoço", parsed.meals[0].meal)
        assertEquals("14:45", parsed.meals[0].time)
        assertEquals("Lanche", parsed.meals[1].meal)
        assertEquals(null, parsed.meals[1].kcal)
        assertEquals(FoodView(), parseFoodLog("{"))
    }

    @Test
    fun healthFileMapsSleepStepsAndFlagsLowOxygen() {
        val day = saudeFromHealth(decodeHealthDay(healthJson(spo2 = 86.0)))
        assertEquals(7.0, day.sleep.hours!!, 0.01)
        assertEquals("23:40", day.sleep.bedtime)
        assertEquals("07:10", day.sleep.wake)
        assertEquals(8420L, day.activity.steps)
        assertEquals(54, day.heart.restingBpm)
        assertTrue(day.heart.spo2Dip)
        assertEquals(62.0, saudeFromHealth(decodeHealthDay(healthJson(86.0)), manualHrv = 62.0).heart.hrvMs!!, 0.01)
        assertTrue(saudeFromHealth(decodeHealthDay(healthJson(86.0)), 62.0).heart.hrvManual)
        assertFalse(saudeFromHealth(decodeHealthDay(healthJson(97.0))).heart.spo2Dip)
        assertEquals("23:48 · 18 min depois das 23:30", bedtimeNote("23:48"))
        assertEquals("Pequeno-almoço", mealLabel("breakfast"))
        assertEquals("Jantar", mealLabel("dinner"))
        assertTrue(decodeHealthDay(healthJson(97.0)).worthKeeping())
    }

    private fun healthJson(spo2: Double) = """
        {
          "date":"2026-11-03","timeZone":"Europe/Lisbon",
          "dayStart":"2026-11-03T00:00:00+00:00","dayEndExclusive":"2026-11-04T00:00:00+00:00",
          "exportedAt":"2026-11-03T20:00:00+00:00",
          "summary":{
            "steps":8420,"stepsSource":"sum","distanceMeters":6100,"distanceSource":"sum",
            "activeCaloriesKcal":420,"activeCaloriesSource":"sum","totalCaloriesKcal":2400,"totalCaloriesSource":"sum",
            "sleep":{"sessionCount":1,"timeInBedMinutes":450,"asleepMinutes":420,
              "stagesMinutes":{"awake":20,"light":200,"deep":80,"rem":120}},
            "restingHeartRateBpm":54,"avgHeartRateVariabilityRmssdMs":58,
            "workouts":[],"latestWeightKg":75.2,"latestBodyFatPercent":16.4
          },
          "records":{
            "steps":[],"distance":[],"activeCalories":[],"totalCalories":[],"exerciseSessions":[],
            "heartRate":[],"restingHeartRate":[],"heartRateVariabilityRmssd":[],
            "sleepSessions":[{
              "start":"2026-11-02T23:40:00+00:00","end":"2026-11-03T07:10:00+00:00",
              "durationMinutes":450,"stages":[],
              "origin":{"recordId":"s","sourcePackage":"test","recordingMethod":"manual","lastModified":"2026-11-03T08:00:00+00:00"}
            }],
            "weight":[],"bodyFat":[],"leanBodyMass":[
              {"time":"2026-11-03T08:00:00+00:00","value":33.4,"unit":"kg",
               "origin":{"recordId":"m","sourcePackage":"test","recordingMethod":"manual","lastModified":"2026-11-03T08:00:00+00:00"}}
            ],
            "height":[],
            "oxygenSaturation":[
              {"time":"2026-11-03T03:00:00+00:00","value":$spo2,"unit":"%",
               "origin":{"recordId":"o","sourcePackage":"test","recordingMethod":"manual","lastModified":"2026-11-03T08:00:00+00:00"}}
            ],
            "bloodPressure":[],"respiratoryRate":[],"nutrition":[],"hydration":[]
          }
        }
    """.trimIndent()
}
