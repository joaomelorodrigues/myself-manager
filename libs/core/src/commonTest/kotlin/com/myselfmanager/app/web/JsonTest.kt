package com.myselfmanager.app.web

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** A site's JSON, read leniently and walked without casts. */
class JsonTest {
    @Test
    fun jsonIsWalkedWithoutCasts() {
        val json = parseJson("""{"name": " Dune ", "year": 2021, "tags": ["a", "b"], "blank": " ", "none": null, "extra": true}""")
        assertEquals("Dune", json["name"].str)
        assertEquals("2021", json["year"].str)
        assertEquals(listOf("a", "b"), json["tags"].arr?.mapNotNull { it.str })
        assertNull(json["blank"].str)
        assertNull(json["none"].str)
        assertNull(json["missing"].str)
        assertNull(json["name"]["deeper"])
        assertNull(json["name"].arr)
        assertNull(parseJson("""{"name": """))
    }
}
