package com.myselfmanager.app.mind

import com.myselfmanager.app.migration.englishMindDetail
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MindScoringTest {
    @Test
    fun decimalsUseAPoint() {
        assertEquals("1.5", oneDecimal(1.5))
        assertEquals("0.0", oneDecimal(0.0))
    }

    @Test
    fun oldPortugueseDetailsAreShownInEnglish() {
        assertEquals("N 2 · 80% · 12/16 right", englishMindDetail("N 2 · 80 % · 12/16 certas"))
        assertEquals("1,240 points · streak 6 · level 7 · 88%", englishMindDetail("1\u202F240 pontos · série 6 · nível 7 · 88 %"))
        assertEquals("12.3 s · 1 error", englishMindDetail("12,3 s · 1 erro"))
        assertEquals("K 2.4", englishMindDetail("K 2,4"))
        assertEquals("3 min · 1 distraction noticed", englishMindDetail("3 min · 1 distrações notadas"))
        assertEquals("3 min · 11 distractions noticed", englishMindDetail("3 min · 11 distrações notadas"))
        assertEquals("Red taps 1 · missed greens 2 · right 10/18", englishMindDetail("Erros no vermelho 1 · falhas no verde 2 · certos 10/18"))
        assertEquals("0.5 min · 1 note · 2 ideas", englishMindDetail("0,5 min · 1 nota · 2 ideias"))
        assertEquals("Mood 4", englishMindDetail("Humor 4"))
        // English lines, thousands commas included, come back as they are.
        assertEquals("1,240 points · streak 6 · level 7 · 88%", englishMindDetail("1,240 points · streak 6 · level 7 · 88%"))
        assertEquals("12.3 s · 2 errors", englishMindDetail("12.3 s · 2 errors"))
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
        assertTrue(sameAnswer("crème  brûlée", "Crème Brûlée"))
        assertFalse(sameAnswer("", ""))
        assertFalse(sameAnswer("tea", "café"))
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
        assertEquals("1 note", plural(1, "note", "notes"))
        assertEquals("0 notes", plural(0, "note", "notes"))
    }

    @Test
    fun timersShowMinutesAndTwoDigitSeconds() {
        assertEquals("3:00", minutesSeconds(180))
        assertEquals("0:05", minutesSeconds(5))
        assertEquals("10:00", minutesSeconds(600))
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
