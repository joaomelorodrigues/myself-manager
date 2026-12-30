package com.myselfmanager.app.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AccentPaletteTest {
    @Test
    fun savedIdsComeBackAndAnythingElseIsOrange() {
        AccentPalette.entries.forEach { assertEquals(it, AccentPalette.of(it.id)) }
        assertEquals(AccentPalette.ORANGE, AccentPalette.of(null))
        assertEquals(AccentPalette.ORANGE, AccentPalette.of(""))
        assertEquals(AccentPalette.ORANGE, AccentPalette.of("pink"))
    }

    @Test
    fun idsAreUnique() {
        assertEquals(AccentPalette.entries.size, AccentPalette.entries.map { it.id }.toSet().size)
    }

    /** Buttons put Ink on the accent, and rings and icons put the accent on the background: both must read. */
    @Test
    fun everyAccentReadsWithInkAndOnTheBackground() {
        AccentPalette.entries.forEach {
            assertTrue(contrast(Ink, it.main) >= 4.5, "Ink on ${it.label}: ${contrast(Ink, it.main)}")
            assertTrue(contrast(Ink, it.soft) >= 4.5, "Ink on soft ${it.label}: ${contrast(Ink, it.soft)}")
            assertTrue(contrast(it.main, Background) >= 3.0, "${it.label} on the background: ${contrast(it.main, Background)}")
        }
    }

    private fun contrast(a: Color, b: Color): Float {
        val (light, dark) = listOf(a.luminance(), b.luminance()).sortedDescending()
        return (light + 0.05f) / (dark + 0.05f)
    }
}
