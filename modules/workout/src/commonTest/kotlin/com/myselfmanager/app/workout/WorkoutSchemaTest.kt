package com.myselfmanager.app.workout

import com.myselfmanager.app.sharelink.EntrySchemas
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals

/** What an assistant writes to Workout is checked against what Workout itself writes: every field, and no other. */
class WorkoutSchemaTest {
    @Test
    fun theSchemaIsWorkoutsOwnSession() {
        val session = WorkoutSession(
            date = "2026-12-14",
            week = 1,
            day = "home",
            walkInstead = false,
            startedAt = "2026-12-14T18:00:00Z",
            finishedAt = "2026-12-14T18:40:00Z",
            durationMinutes = 40,
            notes = "At home",
            sleepHours = 7.5,
            hrvMs = 42.0,
            restingHr = 58,
            exercises = listOf(
                LoggedExercise(
                    id = "0662",
                    name = "Push-up",
                    datasetName = "push-up",
                    substitute = false,
                    sets = listOf(LoggedSet(kg = 0.0, reps = 10, done = true, seconds = 30)),
                    leftOut = true,
                ),
            ),
            planId = HOME_PLAN_ID,
            planName = "Full body at home",
        )
        val change = session.entry()
        val data = change.data!!.jsonObject
        assertEquals("2026-12-14_home", change.id)
        assertEquals(emptyList(), EntrySchemas.check("workout", change.collection, change.id, data))
        assertEquals(EntrySchemas.fields("workout", "session"), data.keys)
        val exercise = data.getValue("exercises").jsonArray.single().jsonObject
        assertEquals(
            EntrySchemas.of("workout", "session")!!.getValue("properties").jsonObject
                .getValue("exercises").jsonObject.getValue("items").jsonObject.getValue("properties").jsonObject.keys,
            exercise.keys,
        )
        assertEquals(
            EntrySchemas.of("workout", "session")!!.getValue("properties").jsonObject
                .getValue("exercises").jsonObject.getValue("items").jsonObject.getValue("properties").jsonObject
                .getValue("sets").jsonObject.getValue("items").jsonObject.getValue("properties").jsonObject.keys,
            exercise.getValue("sets").jsonArray.single().jsonObject.keys,
        )
    }

    @Test
    fun theSchemaIsThePlansOwnWorkout() {
        val item = CustomItem(exerciseId = "0662", name = "Push-up", steps = listOf("Down", "Up"), gif = "0662-x.gif")
        val data = CustomDay(id = "Ua1", label = "Home", items = listOf(item), pos = 1.5).entry("my-1")
        assertEquals(emptyList(), EntrySchemas.check("workout", ENTRY_WORKOUT, "Ua1", data))
        assertEquals(EntrySchemas.fields("workout", ENTRY_WORKOUT), data.keys)
        assertEquals(
            EntrySchemas.of("workout", ENTRY_WORKOUT)!!.getValue("properties").jsonObject
                .getValue("items").jsonObject.getValue("items").jsonObject.getValue("properties").jsonObject.keys,
            data.getValue("items").jsonArray.single().jsonObject.keys,
        )
    }
}
