package com.myselfmanager.wear.workout

import com.myselfmanager.wear.core.Lisbon

import com.myselfmanager.app.wearlink.WearDay
import com.myselfmanager.app.wearlink.WearExercise
import com.myselfmanager.app.wearlink.WearLogged
import com.myselfmanager.app.wearlink.WearPlan
import com.myselfmanager.app.wearlink.WearSession
import com.myselfmanager.app.wearlink.WearSet
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WorkoutTest {
    private val bench = WearExercise(
        id = "0025",
        name = "Bench press",
        reps = "8–10",
        rest = "2 min",
        restSeconds = 120,
        sets = listOf(WearSet(60.0, 10), WearSet(60.0, 9), WearSet(60.0, 8)),
    )
    private val plank = WearExercise(id = "0464", name = "Plank", reps = "30 s per side", rest = "60 s", restSeconds = 60, timedSeconds = 60, sides = 2, load = false, sets = listOf(WearSet(), WearSet()))
    private val pushUps = WearExercise(id = "0662", name = "Push-ups", reps = "12", load = false, sets = listOf(WearSet(reps = 12)))
    private val day = WearDay("UA", "Workout A", exercises = listOf(bench, plank, pushUps))
    private val plan = WearPlan(generatedAt = "2026-11-25T08:00:00+00:00", date = "2026-11-25", planId = "my-1", planName = "Gym", week = 3, days = listOf(day))
    private val t0 = 1_000_000L

    private fun fresh(recent: List<WearSession> = emptyList()) =
        startWorkout(plan, day, "2026-11-25", "2026-11-25T18:00:00+00:00", recent)

    @Test
    fun startsFromThePhonesCopy() {
        val workout = fresh()
        assertEquals("UA", workout.dayId)
        assertEquals(3, workout.week)
        assertEquals(listOf(WearSet(60.0, 10), WearSet(60.0, 9), WearSet(60.0, 8)), workout.exercises[0].sets)
        assertEquals(0, workout.current)
        assertEquals(6, workout.openSets)
    }

    @Test
    fun aWorkoutFinishedOnTheWatchAfterTheCopyIsNewer() {
        val later = WearSession(
            date = "2026-11-25", day = "UA", planId = "my-1", startedAt = "2026-11-25T09:00:00+00:00", finishedAt = "2026-11-25T10:00:00+00:00",
            exercises = listOf(WearLogged("0025", "Bench press", sets = listOf(WearSet(62.5, 10, true), WearSet(62.5, 10, true), WearSet(62.5, 7, false)))),
        )
        val older = later.copy(finishedAt = "2026-11-24T10:00:00+00:00", exercises = listOf(WearLogged("0025", "Bench press", sets = listOf(WearSet(40.0, 5, true)))))
        val sets = fresh(listOf(later, older)).exercises[0].sets
        // Sets done then are taken; the one not done keeps the phone's.
        assertEquals(listOf(WearSet(62.5, 10), WearSet(62.5, 10), WearSet(60.0, 8)), sets)
        assertEquals(WearSet(60.0, 10), fresh(listOf(older)).exercises[0].sets[0])
    }

    @Test
    fun theBezelMovesTheNextSetAndTheOnesLeftFollow() {
        var workout = fresh().adjustKg(2.5)
        assertEquals(listOf(62.5, 62.5, 62.5), workout.exercises[0].sets.map { it.kg })
        workout = workout.adjustReps(-1)
        assertEquals(listOf(9, 9, 9), workout.exercises[0].sets.map { it.reps })
        workout = workout.completeSet(t0).adjustKg(-5.0).adjustReps(-1)
        // The set done keeps its load and reps; the ones left move.
        assertEquals(listOf(62.5, 57.5, 57.5), workout.exercises[0].sets.map { it.kg })
        assertEquals(listOf(9, 8, 8), workout.exercises[0].sets.map { it.reps })
        // Reps not filled in yet are filled in as you turn.
        val blank = fresh().let { w -> w.copy(exercises = w.exercises.toMutableList().also { it[2] = it[2].copy(sets = List(3) { WearSet() }) }) }
        assertEquals(listOf(5, 5, 5), blank.focus(2).adjustReps(5).exercises[2].sets.map { it.reps })
        // Never below zero: zero is no load.
        assertNull(workout.adjustKg(-100.0).exercises[0].sets[1].kg)
        assertNull(workout.adjustReps(-100).exercises[0].sets[1].reps)
    }

    @Test
    fun doneTicksTheSetAndStartsTheRest() {
        val workout = fresh().completeSet(t0)
        assertTrue(workout.exercises[0].sets[0].done)
        assertEquals(Rest(t0 + 120_000, 120), workout.rest)
        assertEquals(120, workout.restLeft(t0))
        assertEquals(1, workout.restLeft(t0 + 119_800))
        assertEquals(SetRef(0, 0), workout.lastDone)
        assertEquals(0, workout.current)

        assertNull(workout.tick(t0 + 120_000).rest)
        assertEquals(workout, workout.tick(t0 + 119_000))
        assertEquals(workout.addRest(30, t0).rest, Rest(t0 + 150_000, 150))
        assertNull(workout.skipRest().rest)
    }

    @Test
    fun theLastSetStaysOnTheExerciseForYouToPickTheNext() {
        var workout = fresh()
        assertFalse(workout.underWay)
        workout = workout.completeSet(t0)
        assertTrue(workout.underWay)
        repeat(2) { workout = workout.completeSet(t0) }
        assertTrue(workout.exercises[0].done)
        assertEquals(0, workout.current)
        assertTrue(workout.focusOver)
        assertFalse(workout.underWay)
        // Its rest still counts, for whichever exercise you pick.
        assertEquals(Rest(t0 + 120_000, 120), workout.rest)
        assertEquals(workout, workout.completeSet(t0))
        // Any one, in any order.
        workout = workout.focus(2).completeSet(t0)
        assertEquals(2, workout.current)
        assertTrue(workout.exercises[2].done)
    }

    @Test
    fun aCancelledExerciseIsLeftOut() {
        val started = fresh().completeSet(t0)
        val cancelled = started.cancelExercise()
        assertTrue(cancelled.exercises[0].cancelled)
        assertEquals(0, cancelled.current)
        assertTrue(cancelled.focusOver)
        // The set done stays; the two left stop counting.
        assertEquals(listOf(true, false, false), cancelled.exercises[0].sets.map { it.done })
        assertEquals(3, cancelled.openSets)
        assertEquals(started.rest, cancelled.rest)
        // Picking it again brings it back.
        val back = cancelled.focus(0)
        assertFalse(back.exercises[0].cancelled)
        assertEquals(5, back.openSets)
    }

    @Test
    fun cancellingWhatIsLeftEndsTheWorkoutsSets() {
        var workout = fresh()
        repeat(3) { workout = workout.focus(it).cancelExercise() }
        assertTrue(workout.allDone)
        assertNull(workout.rest)
        assertEquals(listOf(true, true, true), workout.exercises.map { it.cancelled })
        assertEquals(workout, workout.cancelExercise())
    }

    @Test
    fun anExerciseIsTickedFromTheListAndUntickedAgain() {
        val started = fresh().completeSet(t0)
        // Ticked whole: the sets left are done with the kg and reps they show; the focus and the rest stay.
        val ticked = started.checkExercise(0)
        assertEquals(listOf(WearSet(60.0, 10, true), WearSet(60.0, 9, true), WearSet(60.0, 8, true)), ticked.exercises[0].sets)
        assertEquals(started.rest, ticked.rest)
        assertEquals(0, ticked.current)
        assertNull(ticked.lastDone)
        assertEquals(ticked, ticked.checkExercise(0))
        // A timed one records its seconds; one left out comes back done; its countdown stops.
        val plankDone = fresh().focus(1).startTimer(t0).cancelExercise().checkExercise(1)
        assertEquals(List(2) { WearSet(done = true, seconds = 60) }, plankDone.exercises[1].sets)
        assertFalse(plankDone.exercises[1].cancelled)
        assertNull(plankDone.timer)
        // Unticked: every set back to not done.
        val unticked = ticked.uncheckExercise(0)
        assertEquals(listOf(WearSet(60.0, 10), WearSet(60.0, 9), WearSet(60.0, 8)), unticked.exercises[0].sets)
        assertEquals(6, unticked.openSets)
        assertNull(plankDone.uncheckExercise(1).exercises[1].sets.firstNotNullOfOrNull { it.seconds })
        assertEquals(unticked, unticked.uncheckExercise(0))
        // The last exercise ticked ends the rest: nothing is left to rest for.
        val all = ticked.checkExercise(1).checkExercise(2)
        assertTrue(all.allDone)
        assertNull(all.rest)
    }

    @Test
    fun cancellingATimedSetStopsItsClock() {
        val workout = fresh().focus(1).startTimer(t0).cancelExercise()
        assertNull(workout.timer)
        assertEquals(1, workout.current)
    }

    @Test
    fun undoPutsTheSetBack() {
        val workout = fresh().completeSet(t0).completeSet(t0).undoLast()
        assertEquals(listOf(true, false, false), workout.exercises[0].sets.map { it.done })
        assertNull(workout.rest)
        assertNull(workout.lastDone)
        assertEquals(workout, workout.undoLast())
    }

    @Test
    fun theExercisesUndoGoesBackOneSetAtATime() {
        val two = fresh().completeSet(t0).skipRest().completeSet(t0)
        assertTrue(two.canUndoSet)
        // The set just done, and the rest it started.
        val one = two.undoSet()
        assertEquals(listOf(true, false, false), one.exercises[0].sets.map { it.done })
        assertNull(one.rest)
        assertNull(one.lastDone)
        // And again, back to the first.
        val none = one.undoSet()
        assertEquals(listOf(false, false, false), none.exercises[0].sets.map { it.done })
        assertFalse(none.canUndoSet)
        assertEquals(none, none.undoSet())
    }

    @Test
    fun theExercisesUndoLeavesTheOthersAlone() {
        // Bench's set done, then Push-ups' last one: back on Bench, its undo takes only Bench's.
        val workout = fresh().completeSet(t0).focus(2).completeSet(t0).focus(0).undoSet()
        assertEquals(listOf(false, false, false), workout.exercises[0].sets.map { it.done })
        assertEquals(listOf(true), workout.exercises[2].sets.map { it.done })
        // Push-ups' set is still the last done, for the list's "Undo last set".
        assertEquals(SetRef(2, 0), workout.lastDone)
    }

    @Test
    fun aTimedSetCountsDownAndTicksItself() {
        val started = fresh().focus(1).startTimer(t0)
        assertEquals(WorkTimer(1, 0, t0 + 60_000, 60, sides = 2), started.timer)
        assertEquals(60, started.timerLeft(t0))
        assertTrue(started.counting)
        assertEquals(started, started.tick(t0 + 30_000))

        val done = started.tick(t0 + 60_000)
        assertNull(done.timer)
        assertEquals(WearSet(done = true, seconds = 60), done.exercises[1].sets[0])
        assertEquals(Rest(t0 + 60_000 + 60_000, 60), done.rest)
    }

    @Test
    fun aTimedSetSeenLateRestsFromWhenItEnded() {
        val started = fresh().focus(1).startTimer(t0)
        // The watch slept with the screen off and looks again 20 s after the set ended.
        assertEquals(Rest(t0 + 60_000 + 60_000, 60), started.tick(t0 + 80_000).rest)
        // Or after the rest too.
        assertNull(started.tick(t0 + 125_000).rest)
    }

    @Test
    fun aPausedTimerHoldsItsTime() {
        val paused = fresh().focus(1).startTimer(t0).toggleTimer(t0 + 10_000)
        assertEquals(50, paused.timerLeft(t0 + 40_000))
        assertFalse(paused.counting)
        assertEquals(paused, paused.tick(t0 + 90_000))
        val resumed = paused.toggleTimer(t0 + 40_000)
        assertEquals(50, resumed.timerLeft(t0 + 40_000))
        assertNull(fresh().focus(1).startTimer(t0).focus(0).timer)
    }

    @Test
    fun noRestAfterTheLastSetOfTheWorkout() {
        var workout = fresh()
        repeat(3) { workout = workout.completeSet(t0) }
        workout = workout.focus(1)
        repeat(2) { workout = workout.copy(rest = null).completeSet(t0) }
        workout = workout.focus(2).completeSet(t0)
        assertTrue(workout.allDone)
        assertNull(workout.rest)
    }

    @Test
    fun oneMoreSetCopiesTheLastOne() {
        val workout = fresh().addSet()
        assertEquals(4, workout.exercises[0].sets.size)
        assertEquals(WearSet(60.0, 8), workout.exercises[0].sets[3])
    }

    @Test
    fun theSessionForThePhone() {
        val session = fresh().completeSet(t0).toSession("2026-11-25T18:50:00+00:00")
        assertEquals("UA", session.day)
        assertEquals("my-1", session.planId)
        assertEquals("2026-11-25T18:00:00+00:00", session.startedAt)
        assertEquals(WearSet(60.0, 10, done = true), session.exercises[0].sets[0])
        assertEquals(1, session.doneSets())
        assertEquals(600.0, session.volumeKg(), 0.0)
    }

    @Test
    fun theStartScreenMovesTheSuggestionOn() {
        val twoDays = plan.copy(days = listOf(day, WearDay("UB", "Workout B")), suggestedDay = "UA", doneToday = emptyList())
        assertEquals(listOf(true, false), dayRows(twoDays, emptyList(), "2026-11-25").map { it.suggested })
        val doneHere = Finished(fresh().toSession("2026-11-25T19:00:00+00:00"), "Workout A")
        val rows = dayRows(twoDays, listOf(doneHere), "2026-11-25")
        assertEquals(listOf(false, true), rows.map { it.suggested })
        assertEquals(listOf(true, false), rows.map { it.doneToday })
        // The phone's "done today" counts only on its own day.
        val yesterday = twoDays.copy(date = "2026-11-24", doneToday = listOf("UB"))
        assertEquals(listOf(false, false), dayRows(yesterday, emptyList(), "2026-11-25").map { it.doneToday })
    }

    @Test
    fun lisbonTimesAreWrittenLikeThePhones() {
        // 25 Nov 2026 18:00 UTC is 18:00 in Lisbon (winter, +00:00); July is +01:00.
        assertEquals("2026-11-25T18:00:00+00:00", Lisbon.format(1795629600000L))
        assertEquals("2026-07-01T13:00:00+01:00", Lisbon.format(1782907200000L))
        assertEquals("2026-11-25", Lisbon.today(1795629600000L))
        assertEquals(52, Lisbon.minutes("2026-11-25T18:00:10+00:00", "2026-11-25T18:52:30+00:00"))
        assertEquals("1:05", clockText(65))
        assertEquals("62.5", formatKg(62.5))
    }
}
