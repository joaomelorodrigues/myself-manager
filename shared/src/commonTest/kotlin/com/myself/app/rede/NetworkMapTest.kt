package com.myself.app.rede

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import kotlin.math.hypot

class NetworkMapTest {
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
        assertEquals("eu", layout.nodes.first().kind)
    }

    @Test
    fun storeRoundTripKeepsContactsOnDisk() {
        val root = File.createTempFile("rede", "dir").apply { delete(); mkdirs() }
        val store = RedeStore(root)
        store.save(Person("a", "Alex Rivera", met = "Northwind", tags = listOf("trabalho")))
        store.save(Person("b", "Sam Ortiz"))
        assertEquals(listOf("Alex Rivera", "Sam Ortiz"), store.list().map { it.name }.sorted())
        store.delete("a")
        assertEquals(listOf("Sam Ortiz"), store.list().map { it.name })
        root.deleteRecursively()
    }

    private fun distance(a: MapNode, b: MapNode) = hypot((a.x - b.x).toDouble(), (a.y - b.y).toDouble())
}
