package com.myselfmanager.app.server

import kotlin.math.nextUp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame

/** Places that keep an order entry by entry, and a page's changes put onto a file a sync changed. */
class RanksTest {
    private data class Thing(val id: String, val group: String = "a", val pos: Double? = null, val name: String = id)

    private fun List<Thing>.ranked() = ranked({ it.group }, { it.pos }) { thing, pos -> thing.copy(pos = pos) }

    @Test
    fun theLongestRunInOrderKeepsItsPlacesAndTheRestGoBetween() {
        assertEquals(listOf(1.0, 1.5, 2.0, 3.0), placed(listOf(1.0, 4.0, 2.0, 3.0)))
        assertEquals(listOf(0.0, 1.0, 2.0), placed(listOf(3.0, 1.0, 2.0)))
        assertEquals(listOf(2.0, 3.0, 4.0), placed(listOf(2.0, 3.0, null)))
        assertEquals(listOf(1.0, 2.0, 3.0), placed(listOf(null, null, null)))
        assertEquals(listOf(1.0, 1.5, 2.0), placed(listOf(1.0, Double.NaN, 2.0)))
        // No room left between two: every place again.
        assertEquals(listOf(1.0, 2.0, 3.0), placed(listOf(1.0, null, 1.0.nextUp())))
    }

    @Test
    fun eachGroupIsPlacedOnItsOwnAndNothingChangesTwice() {
        val things = listOf(Thing("x"), Thing("y", "b"), Thing("z")).ranked()
        assertEquals(listOf(1.0, 1.0, 2.0), things.map { it.pos })
        assertSame(things, things.ranked())
    }

    @Test
    fun placesSetTheOrderAndTiesGoByIdOnEveryPhone() {
        val things = listOf(Thing("b", pos = 2.0), Thing("z", pos = 1.0), Thing("q", "other", pos = 1.0), Thing("a", pos = 1.0))
        assertEquals(listOf("a", "z", "b", "q"), things.inPlaceOrder({ it.group }, { it.pos }, { it.id }).map { it.id })
        val sorted = listOf(Thing("a", pos = 1.0), Thing("b", pos = 2.0))
        assertSame(sorted, sorted.inPlaceOrder({ it.group }, { it.pos }, { it.id }))
    }

    @Test
    fun thePagesChangesGoOntoWhatASyncLeft() {
        val base = listOf(Thing("milk"), Thing("eggs"), Thing("tea"))
        val mine = listOf(Thing("milk"), Thing("eggs", name = "Six eggs"), Thing("bread"))
        val now = listOf(Thing("milk", name = "Oat milk"), Thing("tea"), Thing("coffee"))
        assertEquals(
            listOf(Thing("milk", name = "Oat milk"), Thing("coffee"), Thing("eggs", name = "Six eggs"), Thing("bread")),
            mergeById(now, base, mine) { it.id },
        )
        assertSame(now, mergeById(now, base, base) { it.id })
    }
}
