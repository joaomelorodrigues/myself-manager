package com.myself.app.mind

import com.myself.app.platform.exists
import com.myself.app.platform.readText
import com.myself.app.testing.restoreFileSystem
import com.myself.app.testing.useFakeFileSystem
import kotlinx.datetime.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class MindStoreTest {
    @AfterTest
    fun tearDown() = restoreFileSystem()

    @Test
    fun historyRoundTripsUnderTheSameFile() {
        val root = useFakeFileSystem()
        val store = MindStore(root)
        assertEquals(MindFile(), store.read())
        val data = MindFile(
            attempts = listOf(MindAttempt("nback", "2026-11-11T10:00:00Z", 2.0, "N 2", 2)),
            places = listOf("front door"),
            cards = listOf(RecallCard("a", "Capital", "Lisbon", 1, "2026-11-12")),
        )
        store.write(data)
        assertEquals(data, store.read())
        assertEquals(1, store.attempts("nback").size)
        assertTrue((root / "mind" / "history.json").readText().contains("\"exercise\":\"nback\""))
        assertFalse((root / "mind" / "history.json.tmp").exists())
    }

    @Test
    fun cardsAreDueOnOrBeforeToday() {
        val today = LocalDate(2026, 11, 12)
        val cards = listOf(
            RecallCard("a", "p", "r", 0, "2026-11-11"),
            RecallCard("b", "p", "r", 0, "2026-11-12"),
            RecallCard("c", "p", "r", 0, "2026-11-13"),
            RecallCard("d", "p", "r", 0, "not a date"),
        )
        assertEquals(listOf("a", "b", "d"), dueCards(cards, today).map { it.id })
    }
}
