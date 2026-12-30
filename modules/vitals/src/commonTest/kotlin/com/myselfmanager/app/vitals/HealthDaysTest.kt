package com.myselfmanager.app.vitals

import com.myselfmanager.app.export.encode
import com.myselfmanager.app.platform.fileSystem
import com.myselfmanager.app.platform.minusDays
import com.myselfmanager.app.server.RecordQueue
import com.myselfmanager.app.store.LocalHealthStore
import com.myselfmanager.app.testing.FakeHealth
import com.myselfmanager.app.testing.restoreFileSystem
import com.myselfmanager.app.testing.stepDay
import com.myselfmanager.app.testing.useFakeFileSystem
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import okio.Path
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

/** Health's days on their way to the server: read from Health Connect, queued once, and what an older version left taken along. */
class HealthDaysTest {
    private val now = Instant.parse("2026-11-12T10:00:00Z")
    private val today = LocalDate.parse("2026-11-12")
    private val yesterday = today.minusDays(1)
    private lateinit var root: Path
    private lateinit var store: LocalHealthStore
    private lateinit var queue: RecordQueue

    @BeforeTest
    fun setUp() {
        root = useFakeFileSystem()
        store = LocalHealthStore(root)
        queue = RecordQueue(fileSystem, root / "server" / "vitals" / "queue")
    }

    @AfterTest
    fun tearDown() {
        restoreFileSystem()
    }

    @Test
    fun aSyncReadsYesterdayAndTodayAndHandsThemOver() = runTest {
        val health = FakeHealth()
        val run = HealthDays(health, store, queue).read(null, now)
        assertEquals(listOf(yesterday, today), health.reads)
        assertEquals(listOf(yesterday, today), run.queued)
        assertEquals(2, queue.size())
        assertEquals(setOf(yesterday, today).map { it.toString() }.toSet(), store.readLedger().days.filterValues { it.status == LocalHealthStore.STATUS_UPLOADED }.keys)
        assertEquals("Read 2 days: $yesterday, $today.", run.said())
    }

    @Test
    fun pastDaysLeaveAloneTheDaysHandedOverAlready() = runTest {
        val missing = today.minusDays(4)
        (2..6).map { today.minusDays(it) }.filter { it != missing }.forEach { store.markUploaded(it, "2026-11-01T10:00:00+00:00", 1) }
        val health = FakeHealth()
        val run = HealthDays(health, store, queue).read(7, now)
        assertEquals(listOf(missing, yesterday, today), health.reads)
        assertEquals(4, run.alreadySent)
        assertTrue(run.said()!!.endsWith("4 days were already sent."), run.said())
    }

    @Test
    fun theDaysAnOlderVersionLeftOnThePhoneGoToTheServer() = runTest {
        val left = today.minusDays(3)
        store.writeDay(left, stepDay(left).encode())
        store.markPending(left, "2026-11-09T10:00:00+00:00", "Unreachable")
        queueLeftovers(store, queue, "2026-11-12T10:00:00+00:00")
        assertEquals(1, queue.size())
        assertNull(store.existingFile(left))
        assertTrue(store.pendingDates().isEmpty())
    }
}

/** The food an assistant logs, as the server checks it, is what Health's page reads. */
class FoodSchemaTest {
    @Test
    fun aDaysFoodTheServerTakesIsReadByThePage() {
        val text = """{"date":"2026-11-10","meals":[{"meal":"lunch","time":"13:00","description":"Leek soup","totals":{"kcal":420,"protein_g":20}}],"day_totals":{"kcal":420,"protein_g":20,"carbs_g":50,"fat_g":10,"fiber_g":8}}"""
        assertEquals(emptyList(), com.myselfmanager.app.sharelink.EntrySchemas.check("vitals", ENTRY_FOOD, "2026-11-10", kotlinx.serialization.json.Json.parseToJsonElement(text)))
        val food = parseFoodLog(text)
        assertEquals(420, food.kcal)
        assertEquals(20.0, food.proteinG)
        assertEquals("Leek soup", food.meals.single().description)
    }
}
