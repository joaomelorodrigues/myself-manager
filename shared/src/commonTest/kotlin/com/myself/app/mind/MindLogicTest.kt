package com.myself.app.mind

import kotlinx.datetime.LocalDate
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MindLogicTest {
    @Test
    fun nBackMatchesOnlyWhenCellAndLetterRepeat() {
        val cells = listOf(1, 4, 1, 4)
        val letters = listOf('A', 'B', 'A', 'C')
        assertFalse(nBackMatch(0, 2, cells, letters))
        assertTrue(nBackMatch(2, 2, cells, letters))
        assertFalse(nBackMatch(3, 2, cells, letters))
    }

    @Test
    fun plantedNBackIsNotAlmostAlwaysDifferent() {
        val (cells, letters) = nBackSequence(16, 2, Random(3))
        val matches = (2 until 16).count { nBackMatch(it, 2, cells, letters) }
        assertTrue(matches in 2..12)
    }

    @Test
    fun corsiAvoidsTheSameCellTwiceInARow() {
        val seq = corsiSequence(7, Random(1))
        assertEquals(7, seq.size)
        assertTrue(seq.zipWithNext().none { it.first == it.second })
    }

    @Test
    fun schulteAcceptsOnlyTheNextNumber() {
        assertTrue(schulteHit(4, 4))
        assertFalse(schulteHit(5, 4))
    }

    @Test
    fun aMirrorThatIsAlsoARotationIsRejected() {
        val line = listOf(0 to 0, 1 to 0, 2 to 0)
        assertTrue(mirrorIsRotation(line))
        val ell = listOf(0 to 0, 1 to 0, 2 to 0, 2 to 1)
        assertFalse(mirrorIsRotation(ell))
        assertFalse(sameCells(ell, mirrorOf(ell)))
    }

    @Test
    fun changeDetectionActuallyChangesTheMarkedColor() {
        val base = listOf(0, 1, 2, 3)
        assertEquals(base, probeColors(base, 2, changed = false, replacement = 5))
        assertEquals(listOf(0, 1, 5, 3), probeColors(base, 2, changed = true, replacement = 5))
    }

    @Test
    fun trackingComparesTheSetNotTheTapOrder() {
        assertTrue(motTargetsMatch(setOf(3, 1), setOf(1, 3)))
        assertFalse(motTargetsMatch(setOf(1, 2), setOf(1, 3)))
    }

    @Test
    fun fasterBallsTravelFarther() {
        val slow = stepBall(0.5f, 0.5f, 1f, 0f, 0.01f)
        val fast = stepBall(0.5f, 0.5f, 1f, 0f, 0.05f)
        assertTrue(fast[0] > slow[0])
    }

    @Test
    fun multitaskCostUsesTheSingleBlockAgainstTheDualBlock() {
        assertEquals(40.0, multitaskCost(8, 10, 4, 10), 0.01)
        assertEquals(0.0, multitaskCost(4, 10, 8, 10), 0.01)
    }

    @Test
    fun negativeScoresStayVisibleOnTheChart() {
        val shown = chartScores(listOf(-20f, 10f))
        assertTrue(shown.all { it > 0f })
        assertTrue(shown[1] > shown[0])
        assertEquals("-20", chartScoreLabel(shown[0], listOf(-20f, 10f)))
        assertEquals("10", chartScoreLabel(shown[1], listOf(-20f, 10f)))
    }

    @Test
    fun theDayFileSentToTheNasHasScoresOnly() {
        val data = MindFile(
            attempts = listOf(MindAttempt("nback", "2026-11-11T10:00:00Z", 2.0, "N 2", 2)),
            notes = listOf(PrivateNote("1", "gratitude", "2026-11-11T10:00:00Z", "segredo do diário", 3, 4)),
            intentions = listOf(Intention("1", "se chegar a casa então beber água", "2026-11-11")),
        )
        val body = mindDayPayload(data, LocalDate.parse("2026-11-11"))
        assertTrue(body.contains("nback"))
        assertFalse(body.contains("segredo"))
        assertFalse(body.contains("beber água"))
    }

    @Test
    fun sessionAdvanceStopsAfterTheLastExercise() {
        assertEquals(1 to "visual-field", nextSessionStep(listOf("breathe", "visual-field"), 0))
        assertEquals(null, nextSessionStep(listOf("breathe", "visual-field"), 1))
    }

    @Test
    fun stroopChecksTheInkNotTheWord() {
        assertTrue(stroopIsInk("Verde", "Verde"))
        assertFalse(stroopIsInk("Verde", "Vermelho"))
    }

    @Test
    fun theGreatestNameIsTheFirstOfTheChain() {
        assertEquals("Ana", greatestName(listOf("Ana", "Rui", "Lia")))
    }
}
