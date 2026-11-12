package com.myself.app.mente

import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BreathSceneTest {
    private fun near(expected: Float, actual: Float) = assertTrue(abs(expected - actual) < 0.001f, "expected $expected, was $actual")

    @Test
    fun breathFillsInFourSecondsAndEmptiesInSix() {
        near(0f, breathLevel(0f))
        near(0.5f, breathLevel(2f))
        near(1f, breathLevel(4f))
        near(0.5f, breathLevel(7f))
        near(0f, breathLevel(10f))
        near(breathLevel(1.3f), breathLevel(11.3f))
    }

    @Test
    fun levelNeverJumps() {
        var previous = breathLevel(0f)
        var t = 0f
        while (t < 30f) {
            t += 0.05f
            val now = breathLevel(t)
            assertTrue(abs(now - previous) < 0.04f, "jump at $t")
            previous = now
        }
    }

    @Test
    fun phases() {
        val first = breathPhase(1f)
        assertTrue(first.inhale)
        near(0.25f, first.progress)
        assertEquals(3, first.secondsLeft)
        val out = breathPhase(7f)
        assertFalse(out.inhale)
        near(0.5f, out.progress)
        assertEquals(3, out.secondsLeft)
        assertTrue(breathPhase(10.2f).inhale)
    }
}
