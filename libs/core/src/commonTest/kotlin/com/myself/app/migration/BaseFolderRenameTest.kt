package com.myself.app.migration

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** The base folder's old name, MyHealth, read as its new one, Myself. */
class BaseFolderRenameTest {
    @Test
    fun theOldNameAsTheLastPartTakesTheNewOne() {
        assertEquals("/Myself", renamedBaseFolder("/MyHealth"))
        assertEquals("/share/Myself", renamedBaseFolder("/share/MyHealth"))
        assertEquals("/share/Myself", renamedBaseFolder(" /share/MyHealth/ "))
    }

    @Test
    fun otherFoldersAreLeftAlone() {
        assertNull(renamedBaseFolder("/Myself"))
        assertNull(renamedBaseFolder("/Health"))
        assertNull(renamedBaseFolder("/MyHealthy"))
        assertNull(renamedBaseFolder("/myhealth"))
        assertNull(renamedBaseFolder("/MyHealth/Samsung Health"))
    }
}
