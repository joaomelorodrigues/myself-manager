package com.myselfmanager.app.vitals

import com.myselfmanager.app.platform.minusDays
import kotlinx.datetime.LocalDate

fun sampleVitals(end: LocalDate = LocalDate.parse("2026-11-09")): List<VitalsDay> =
    (29 downTo 0).map { ago ->
        val index = 29 - ago
        val date = end.minusDays(ago.toLong())
        val emptyFood = index % 11 == 4
        VitalsDay(
            date = date,
            sleep = SleepView(
                hours = 6.5 + (index % 5) * 0.28,
                bedtime = if (index % 4 == 0) "23:40" else "23:05",
                wake = "07:06",
                deepMin = 78.0,
                lightMin = 190.0,
                remMin = 96.0,
                awakeMin = 16.0,
            ),
            activity = ActivityView(
                steps = 6400L + (index * 380L) % 4800L,
                activeKcal = 310.0 + (index % 4) * 45,
                distanceKm = 4.1 + (index % 3) * 0.7,
            ),
            heart = HeartView(
                restingBpm = 51 + index % 6,
                sleepBpm = 47 + index % 4,
                minBpm = 44,
                maxBpm = 148,
                spo2 = if (index == 12) 86.0 else 97.0,
                spo2Dip = index == 12,
                hrvMs = if (index % 3 == 0) 47.0 else 64.0,
                hrvManual = index % 3 == 0,
            ),
            body = BodyView(
                weightKg = 70.0 - index * 0.02,
                fatPercent = 20.0 - index * 0.01,
                muscleKg = 30.0 + index * 0.02,
            ),
            food = if (emptyFood) {
                FoodView()
            } else {
                FoodView(
                    kcal = 2050 + (index % 5) * 90,
                    proteinG = 128.0 + (index % 4) * 9,
                    carbsG = 230.0,
                    fatG = 68.0,
                    fiberG = 31.0,
                    meals = listOf(
                        MealView("Breakfast", "08:10", 420, "Yoghurt, oats and fruit"),
                        MealView("Lunch", "13:40", 809, "Chickpeas, rice and vegetables"),
                        MealView("Dinner", "20:20", 760, "Lentils and salad"),
                    ),
                )
            },
        )
    }
