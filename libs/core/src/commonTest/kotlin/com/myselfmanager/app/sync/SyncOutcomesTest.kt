package com.myselfmanager.app.sync

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** The modules' parts of one sync, told as one. */
class SyncOutcomesTest {
    private val health = SyncOutcome(success = true, retry = false, message = "Uploaded 1: 2026-12-01.", logged = true)
    private val workouts = SyncOutcome(success = true, retry = false, message = "Workouts uploaded: 2.")

    @Test
    fun noPartIsNothingToSyncAndTheRunWritesItsOwnLine() {
        val outcome = mergeSyncOutcomes(emptyList())
        assertTrue(outcome.success)
        assertFalse(outcome.logged)
        assertEquals(NOTHING_TO_SYNC, outcome.message)
    }

    @Test
    fun theLoggedPartComesFirstAndKeepsTheLine() {
        val outcome = mergeSyncOutcomes(listOf(workouts, health))
        assertEquals("Uploaded 1: 2026-12-01. Workouts uploaded: 2.", outcome.message)
        assertTrue(outcome.success)
        assertTrue(outcome.logged)
    }

    @Test
    fun aFailedPartFailsTheRunAndOneThatAsksRetriesIt() {
        val unreachable = SyncOutcome(success = false, retry = true, message = "Server unreachable", logged = true)
        val outcome = mergeSyncOutcomes(listOf(workouts, unreachable))
        assertFalse(outcome.success)
        assertTrue(outcome.retry)
        val refused = mergeSyncOutcomes(listOf(SyncOutcome(success = false, retry = false, message = "Synology login failed")))
        assertFalse(refused.retry)
    }
}
