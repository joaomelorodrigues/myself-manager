package com.myselfmanager.app.ui

import com.myselfmanager.app.ui.theme.shiftOf
import com.myselfmanager.app.ui.theme.slotOffset
import com.myselfmanager.app.ui.theme.targetIndex
import kotlin.test.Test
import kotlin.test.assertEquals

/** Where a row dragged with a finger drops, and how the others make room. */
class ReorderTest {
    private val rows = listOf(100, 100, 100, 100)

    @Test
    fun aRowTakesAnothersPlaceOnceItsEdgePassesTheMiddle() {
        assertEquals(1, targetIndex(rows, from = 1, offset = 49f))
        assertEquals(2, targetIndex(rows, from = 1, offset = 51f))
        assertEquals(3, targetIndex(rows, from = 1, offset = 160f))
        assertEquals(0, targetIndex(rows, from = 1, offset = -51f))
        // Never past either end.
        assertEquals(3, targetIndex(rows, from = 3, offset = 900f))
        assertEquals(0, targetIndex(rows, from = 0, offset = -900f))
    }

    @Test
    fun rowsOfOtherHeightsCountTheirOwnMiddle() {
        val mixed = listOf(60, 140, 60)
        // The first row, dragged down, takes the tall one's place once its bottom passes the tall
        // one's middle, 140 / 2 = 70 below; and the last row's 30 further.
        assertEquals(0, targetIndex(mixed, from = 0, offset = 69f))
        assertEquals(1, targetIndex(mixed, from = 0, offset = 71f))
        assertEquals(1, targetIndex(mixed, from = 0, offset = 169f))
        assertEquals(2, targetIndex(mixed, from = 0, offset = 171f))
    }

    @Test
    fun theDroppedRowSettlesInItsSlotAndTheOthersStepAside() {
        assertEquals(200f, slotOffset(rows, from = 0, to = 2))
        assertEquals(-100f, slotOffset(rows, from = 2, to = 1))
        assertEquals(0f, slotOffset(rows, from = 2, to = 2))
        // Row 0 over row 2: rows 1 and 2 go up by its height; row 3 stays.
        assertEquals(listOf(0f, -100f, -100f, 0f), (0..3).map { shiftOf(it, from = 0, to = 2, height = 100) })
        // Row 3 over row 1: rows 1 and 2 go down.
        assertEquals(listOf(0f, 100f, 100f, 0f), (0..3).map { shiftOf(it, from = 3, to = 1, height = 100) })
    }
}
