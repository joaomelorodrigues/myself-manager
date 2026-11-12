package com.myself.app.mente

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class MenteScoringTest {
    @Test
    fun decimalsUseAComma() {
        assertEquals("1,5", ptDecimal(1.5))
        assertEquals("0,0", ptDecimal(0.0))
    }

    @Test
    fun reactionCostNeedsBothSides() {
        assertNull(reactionCost(emptyList(), listOf(400)))
        assertNull(reactionCost(listOf(600), emptyList()))
        assertEquals(150.0, reactionCost(listOf(600, 700), listOf(500))!!, 0.001)
    }

    @Test
    fun cowanKSubtractsFalseAlarmsOnSameTrials() {
        assertEquals(4.0, cowanK(4, 5, 5, 0, 5), 0.001)
        assertEquals(2.4, cowanK(4, 4, 5, 1, 5), 0.001)
        assertEquals(0.0, cowanK(4, 0, 5, 5, 5), 0.001)
        assertEquals(0.0, cowanK(4, 0, 0, 0, 0), 0.001)
    }

    @Test
    fun typedRecallIgnoresAccentsCaseAndSpaces() {
        assertTrue(sameAnswer("  CAFÉ  ", "cafe"))
        assertTrue(sameAnswer("pão  de ló", "Pão de Ló"))
        assertFalse(sameAnswer("", ""))
        assertFalse(sameAnswer("chá", "café"))
    }

    @Test
    fun prospectiveCuesAreNeverFirstNorAdjacent() {
        repeat(50) { seed ->
            val cues = prospectiveCues(12, Random(seed))
            assertEquals(2, cues.size)
            assertFalse(0 in cues)
            val (a, b) = cues.sorted()
            assertTrue(b - a >= 2)
        }
        assertEquals(setOf(2), prospectiveCues(3, Random(1)))
    }

    @Test
    fun falseAlarmsLowerTheProspectiveScore() {
        assertEquals(100.0, prospectiveScore(2, 2, 0), 0.001)
        assertEquals(50.0, prospectiveScore(2, 2, 1), 0.001)
        assertEquals(0.0, prospectiveScore(1, 2, 3), 0.001)
        assertEquals(0.0, prospectiveScore(0, 0, 0), 0.001)
    }

    @Test
    fun pluralMatchesTheCount() {
        assertEquals("1 nota", plural(1, "nota", "notas"))
        assertEquals("0 notas", plural(0, "nota", "notas"))
    }

    @Test
    fun nBackScoresTheLevelPlayedNotTheNextOne() {
        assertEquals(2, nBackScore(2, 90))
        assertEquals(2, nBackScore(2, 70))
        assertEquals(1, nBackScore(2, 60))
        assertEquals(0, nBackScore(1, 10))
    }

    @Test
    fun blindSignalTapsCancelHits() {
        assertEquals(4, fairHits(4, 0))
        assertEquals(1, fairHits(4, 3))
        assertEquals(0, fairHits(2, 9))
        // Tapping non-stop catches every signal but must not give a zero cost.
        val blind = multitaskCost(fairHits(6, 0), 6, fairHits(6, 30), 6)
        assertEquals(100.0, blind, 0.001)
    }

    @Test
    fun laneHitFollowsTheDrawnLane() {
        assertTrue(laneHit(lane = 0.5f, ball = 0.5f))
        assertFalse(laneHit(lane = 0.05f, ball = 0.9f))
        assertTrue(laneHit(lane = 0.8f, ball = 0.9f))
    }

    @Test
    fun attemptsCountOnTheLisbonDay() {
        // 23:30 UTC in summer is 00:30 the next day in Lisbon.
        assertEquals("2026-07-11", attemptDay("2026-07-10T23:30:00Z"))
        assertEquals("2026-11-10", attemptDay("2026-11-10T23:30:00Z"))
        assertEquals("2026-11-10", attemptDay("2026-11-10"))
    }
}
