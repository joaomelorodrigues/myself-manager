package com.myselfmanager.app.network

import com.myselfmanager.app.testing.restoreFileSystem
import com.myselfmanager.app.testing.useFakeFileSystem
import kotlin.math.hypot
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NetworkMapTest {
    @AfterTest
    fun tearDown() = restoreFileSystem()

    @Test
    fun peopleWhoMetTheSameWaySitCloser() {
        val people = listOf(
            Person("1", "Alex Rivera", met = "Northwind"),
            Person("2", "Sam Ortiz", met = "Northwind"),
            Person("3", "Riley Chen", met = "Workshop"),
        )
        val layout = layoutNetwork(people)
        val ana = layout.nodes.first { it.title == "Alex Rivera" }
        val rui = layout.nodes.first { it.title == "Sam Ortiz" }
        val ines = layout.nodes.first { it.title == "Riley Chen" }
        assertTrue(distance(ana, rui) < distance(ana, ines))
        assertEquals(NODE_ME, layout.nodes.first().kind)
        assertEquals("Me", layout.nodes.first().title)
    }

    @Test
    fun storeRoundTripKeepsContactsOnDisk() {
        val root = useFakeFileSystem()
        val store = NetworkStore(root)
        store.save(Person("a", "Alex Rivera", met = "Northwind", tags = listOf("work")))
        store.save(Person("b", "Sam Ortiz"))
        assertEquals(listOf("Alex Rivera", "Sam Ortiz"), store.list().map { it.name }.sorted())
        store.delete("a")
        assertEquals(listOf("Sam Ortiz"), store.list().map { it.name })
    }

    private fun distance(a: MapNode, b: MapNode) = hypot((a.x - b.x).toDouble(), (a.y - b.y).toDouble())
}
