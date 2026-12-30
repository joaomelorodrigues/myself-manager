package com.myselfmanager.app.watch

import com.myselfmanager.app.testing.restoreFileSystem
import com.myselfmanager.app.testing.useFakeFileSystem
import com.myselfmanager.app.workout.ActivePlan
import com.myselfmanager.app.workout.CustomDay
import com.myselfmanager.app.workout.CustomItem
import com.myselfmanager.app.workout.CustomPlan
import com.myselfmanager.app.workout.CustomPlanRegistry
import com.myselfmanager.app.workout.CustomPlanStore
import com.myselfmanager.app.workout.LoggedExercise
import com.myselfmanager.app.workout.LoggedSet
import com.myselfmanager.app.workout.WorkoutSession
import com.myselfmanager.app.wearlink.WearLogged
import com.myselfmanager.app.wearlink.WearSession
import com.myselfmanager.app.wearlink.WearSet
import kotlinx.datetime.LocalDate
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** The plan the watch trains from, and a workout coming back from it. */
class WatchWorkoutTest {
    private val plan = CustomPlan(
        id = "my-watch1",
        name = "Gym",
        weeks = 12,
        days = listOf(
            CustomDay(
                "UA",
                "Workout A",
                listOf(
                    CustomItem(
                        "0025", "Barbell bench press", datasetName = "barbell bench press", target = "Chest", secondary = "triceps, shoulders",
                        equip = "Barbell", steps = listOf("Lower it slowly.", "Press."), gif = "0025-EIeI8Vf.gif",
                        sets = 3, reps = "8–10", rest = "2 min", rpe = "7", note = "Medium grip",
                    ),
                    CustomItem("0464", "Plank", equip = "Body weight", sets = 2, reps = "30 s per side", rest = "60 s"),
                    CustomItem("0662", "Push-ups", equip = "Body weight", sets = 3, reps = "12", rest = "—"),
                ),
            ),
            CustomDay("UB", "Workout B", listOf(CustomItem("0293", "Dumbbell row", equip = "Dumbbells", sets = 3, reps = "10–12", rest = "90 s"))),
        ),
    )
    private val active = ActivePlan(plan.id, "2026-11-09")
    private val today = LocalDate.parse("2026-11-25")

    @BeforeTest
    fun setUp() {
        val root = useFakeFileSystem()
        CustomPlanStore(root).save(plan)
    }

    @AfterTest
    fun tearDown() {
        CustomPlanRegistry.clear()
        restoreFileSystem()
    }

    private fun benchA(date: String, kg: Double, reps: Int, finishedAt: String = "${date}T19:00:00+00:00") = WorkoutSession(
        date = date,
        week = 1,
        day = "UA",
        planId = plan.id,
        planName = plan.name,
        startedAt = "${date}T18:00:00+00:00",
        finishedAt = finishedAt,
        exercises = listOf(LoggedExercise("0025", "Barbell bench press", "barbell bench press", sets = List(3) { LoggedSet(kg = kg, reps = reps, done = true) })),
    )

    @Test
    fun withoutAPlanTheWatchIsToldSo() {
        val sent = wearPlanFor(null, emptyList(), today, "2026-11-25T08:00:00+00:00")
        assertNull(sent.planId)
        assertEquals("2026-11-25", sent.date)
        assertTrue(sent.days.isEmpty())
    }

    @Test
    fun everyWorkoutOfThePlanWithItsDoses() {
        val sent = wearPlanFor(active, emptyList(), today, "2026-11-25T08:00:00+00:00")
        assertEquals(plan.id, sent.planId)
        assertEquals("Gym", sent.planName)
        assertEquals(3, sent.week)
        assertEquals(listOf("UA", "UB"), sent.days.map { it.id })
        assertEquals(listOf("Workout A", "Workout B"), sent.days.map { it.label })
        assertEquals("UA", sent.suggestedDay)
        assertTrue(sent.doneToday.isEmpty())
        assertTrue((sent.days[0].minutes ?: 0) > 0)

        val (bench, plank, pushUps) = sent.days[0].exercises
        assertEquals("8–10", bench.reps)
        assertEquals(120, bench.restSeconds)
        assertEquals("Effort 7/10", bench.effort)
        assertEquals("Medium grip", bench.note)
        assertTrue(bench.load)
        assertNull(bench.timedSeconds)
        assertEquals(3, bench.sets.size)
        assertEquals("0025-EIeI8Vf.gif", bench.gif)
        assertEquals("Chest · triceps, shoulders", bench.muscles)
        assertEquals(listOf("Lower it slowly.", "Press."), bench.steps)

        // "30 s per side": one minute per set, buzz halfway; nothing to load.
        assertEquals(60, plank.timedSeconds)
        assertEquals(2, plank.sides)
        assertFalse(plank.load)
        assertEquals(2, plank.sets.size)
        assertNull(plank.effort)
        assertNull(plank.gif)
        assertNull(plank.muscles)

        // Body weight: reps only. No rest written: none.
        assertFalse(pushUps.load)
        assertNull(pushUps.restSeconds)
    }

    @Test
    fun setsStartFromLastTimeWithTheHint() {
        val history = listOf(benchA("2026-11-23", kg = 60.0, reps = 10))
        val sent = wearPlanFor(active, history, today, "2026-11-25T08:00:00+00:00")
        val bench = sent.days[0].exercises[0]
        assertEquals(List(3) { WearSet(kg = 60.0, reps = 10) }, bench.sets)
        assertEquals("Go up to 62.5 kg (+2.5).", bench.hint)
        assertEquals("UB", sent.suggestedDay)
        assertTrue(sent.doneToday.isEmpty())

        val doneToday = history + benchA("2026-11-25", kg = 62.5, reps = 8).copy(day = "UB", exercises = emptyList())
        val later = wearPlanFor(active, doneToday, today, "2026-11-25T20:00:00+00:00")
        assertEquals(listOf("UB"), later.doneToday)
        assertEquals("UA", later.suggestedDay)
    }

    @Test
    fun repsAreFilledInFromTheStart() {
        // Never trained: no load yet, the reps at the bottom of the plan's range; timed sets have none.
        val first = wearPlanFor(active, emptyList(), today, "2026-11-25T08:00:00+00:00").days[0].exercises
        assertEquals(List(3) { WearSet(reps = 8) }, first[0].sets)
        assertEquals(List(2) { WearSet() }, first[1].sets)
        assertEquals(List(3) { WearSet(reps = 12) }, first[2].sets)

        // Last time only the first set had its reps, and there was one set fewer: the sets after
        // take the one before them, kg and reps.
        val patchy = benchA("2026-11-23", kg = 60.0, reps = 10).let { session ->
            session.copy(exercises = listOf(session.exercises[0].copy(sets = listOf(LoggedSet(60.0, 10, true), LoggedSet(60.0, null, true)))))
        }
        val bench = wearPlanFor(active, listOf(patchy), today, "2026-11-25T08:00:00+00:00").days[0].exercises[0]
        assertEquals(List(3) { WearSet(kg = 60.0, reps = 10) }, bench.sets)
    }

    private fun fromWatch(finishedAt: String = "2026-11-25T18:52:30+00:00") = WearSession(
        date = "2026-11-25",
        day = "UA",
        planId = plan.id,
        planName = "Gym (watch)",
        week = 1,
        startedAt = "2026-11-25T18:00:10+00:00",
        finishedAt = finishedAt,
        exercises = listOf(
            WearLogged("0025", "Barbell bench press", "barbell bench press", listOf(WearSet(62.5, 10, true), WearSet(62.5, 9, true), WearSet(62.5, 8, false))),
            WearLogged("0464", "Plank", "", listOf(WearSet(seconds = 60, done = true), WearSet(done = false))),
        ),
    )

    @Test
    fun aWorkoutFromTheWatchIsSavedLikeOneFromThePhone() {
        val saved = assertNotNull(sessionFromWatch(fromWatch(), existing = null, active = active))
        assertEquals("workout_2026-11-25_UA.json", saved.fileName())
        assertEquals(3, saved.week, "the week counts from the plan's start, not the watch's copy")
        assertEquals("Gym", saved.planName)
        assertEquals(52, saved.durationMinutes)
        assertEquals("2026-11-25T18:52:30+00:00", saved.finishedAt)
        assertFalse(saved.uploaded)
        assertEquals(listOf(LoggedSet(62.5, 10, true), LoggedSet(62.5, 9, true), LoggedSet(62.5, 8, false)), saved.exercises[0].sets)
        assertEquals(LoggedSet(seconds = 60, done = true), saved.exercises[1].sets[0])
    }

    @Test
    fun whatThePhoneAlreadyHadIsKeptOrWins() {
        val open = WorkoutSession(date = "2026-11-25", week = 3, day = "UA", planId = plan.id, notes = "Left shoulder", hrvMs = 61.0, startedAt = "2026-11-25T17:00:00+00:00")
        val merged = assertNotNull(sessionFromWatch(fromWatch(), existing = open, active = active))
        assertEquals("Left shoulder", merged.notes)
        assertEquals(61.0, merged.hrvMs)

        // Finished on the phone at the same time or later: the phone's stays.
        val phoneLater = benchA("2026-11-25", 60.0, 10, finishedAt = "2026-11-25T19:10:00+00:00")
        assertNull(sessionFromWatch(fromWatch(), existing = phoneLater, active = active))
        assertNull(sessionFromWatch(fromWatch(finishedAt = "2026-11-25T19:10:00+00:00"), existing = phoneLater, active = active))
        // Finished on the phone earlier: the watch's is the newer one.
        val phoneEarlier = benchA("2026-11-25", 60.0, 10, finishedAt = "2026-11-25T18:10:00+00:00")
        assertNotNull(sessionFromWatch(fromWatch(), existing = phoneEarlier, active = active))
    }

    @Test
    fun aPlanThatIsNoLongerActiveKeepsTheWatchsWeekAndName() {
        val gone = fromWatch().copy(planId = "my-deleted", planName = "Old plan", week = 5)
        val saved = assertNotNull(sessionFromWatch(gone, existing = null, active = active))
        assertEquals(5, saved.week)
        assertEquals("Old plan", saved.planName)
    }
}
