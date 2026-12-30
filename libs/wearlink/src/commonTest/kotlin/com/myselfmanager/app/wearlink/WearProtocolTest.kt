package com.myselfmanager.app.wearlink

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class WearProtocolTest {
    @Test
    fun planRoundTrip() {
        val plan = WearPlan(
            generatedAt = "2026-11-25T18:00:00+00:00",
            date = "2026-11-25",
            planId = "my-1",
            planName = "My plan",
            week = 3,
            suggestedDay = "U1",
            doneToday = listOf("U2"),
            days = listOf(
                WearDay(
                    id = "U1",
                    label = "Workout A",
                    minutes = 55,
                    exercises = listOf(
                        WearExercise(
                            id = "0025",
                            name = "Bench press",
                            reps = "8–10",
                            rest = "2 min",
                            restSeconds = 120,
                            sets = listOf(WearSet(kg = 60.0, reps = 10), WearSet(kg = 60.0, reps = 9)),
                            hint = "Stay at 60 kg and add reps.",
                        ),
                        WearExercise(id = "0001", name = "Plank", reps = "30 s per side", timedSeconds = 60, sides = 2, load = false),
                    ),
                ),
            ),
        )
        assertEquals(plan, WearJson.decodePlan(WearJson.encodePlan(plan)))
    }

    @Test
    fun sessionRoundTrip() {
        val session = WearSession(
            date = "2026-11-25",
            day = "U1",
            planId = "my-1",
            planName = "My plan",
            week = 3,
            startedAt = "2026-11-25T18:00:00+00:00",
            finishedAt = "2026-11-25T18:52:10+00:00",
            exercises = listOf(WearLogged("0025", "Bench press", "barbell bench press", listOf(WearSet(60.0, 10, done = true)))),
        )
        assertEquals(session, WearJson.decodeSession(WearJson.encodeSession(session)))
    }

    @Test
    fun unknownFieldsAndMissingOnesAreFine() {
        val plan = WearJson.decodePlan("""{"date":"2026-11-25","futureField":1}""")
        assertNull(plan.planId)
        assertEquals(emptyList(), plan.days)
    }

    @Test
    fun sessionPath() {
        assertEquals("/myself-manager/workout/session/2026-11-25_U1", WearPaths.session("2026-11-25", "U1"))
        assertEquals("2026-11-25" to "U1", WearPaths.sessionKey(WearPaths.session("2026-11-25", "U1")))
        // A workout an older watch app queued still reads.
        assertEquals("2026-11-25" to "U1", WearPaths.sessionKey("/myself/treino/sessao/2026-11-25_U1"))
        assertEquals(null, WearPaths.sessionKey(WearPaths.PLAN))
    }

    @Test
    fun modulesRoundTripAndSkipWhatTheWatchDoesNotKnow() {
        val modules = WearModules(on = listOf("workout", "lists"), accent = "teal")
        assertEquals(modules, WearJson.decodeModules(WearJson.encodeModules(modules)))
        // Fields a newer phone adds are skipped.
        assertEquals(listOf("mind"), WearJson.decodeModules("""{"on":["mind"],"titles":{}}""").on)
        // A phone from before the accent says none.
        assertEquals("", WearJson.decodeModules("""{"on":["mind"]}""").accent)
    }
}
