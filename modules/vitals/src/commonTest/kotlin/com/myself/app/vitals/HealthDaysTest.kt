package com.myself.app.vitals

import com.myself.app.export.encode
import com.myself.app.platform.fileSystem
import com.myself.app.platform.minusDays
import com.myself.app.server.RecordQueue
import com.myself.app.store.LocalHealthStore
import com.myself.app.testing.FakeHealth
import com.myself.app.testing.restoreFileSystem
import com.myself.app.testing.stepDay
import com.myself.app.testing.useFakeFileSystem
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import okio.Path
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

/** Health's days on their way to the server: read from Health Connect, queued once, and the NAS's taken along. */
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
        store.markOnNas((2..6).map { today.minusDays(it) }.filter { it != missing }, "2026-11-01T10:00:00+00:00")
        val health = FakeHealth()
        val run = HealthDays(health, store, queue).read(7, now)
        assertEquals(listOf(missing, yesterday, today), health.reads)
        assertEquals(4, run.alreadySent)
        assertTrue(run.said()!!.endsWith("4 days were already sent."), run.said())
    }

    @Test
    fun theDaysTheNasNeverTookGoToTheServerInstead() = runTest {
        val left = today.minusDays(3)
        store.writeDay(left, stepDay(left).encode())
        store.markPending(left, "2026-11-09T10:00:00+00:00", "NAS unreachable")
        queueLeftovers(store, queue, "2026-11-12T10:00:00+00:00")
        assertEquals(1, queue.size())
        assertNull(store.existingFile(left))
        assertTrue(store.pendingDates().isEmpty())
    }

    @Test
    fun theNasFilesAreReadAsDaysAndFood() {
        val day = nasRecord("health_2026-11-10.json", stepDay(LocalDate.parse("2026-11-10")).encode()).single()
        assertEquals(ENTRY_DAY to "2026-11-10", day.collection to day.id)
        val food = nasRecord("food_2026-11-10.json", """{"date":"2026-11-10","meals":[{"meal":"lunch"}]}""").single()
        assertEquals(ENTRY_FOOD to "2026-11-10", food.collection to food.id)
        assertEquals(JsonPrimitive("2026-11-10"), food.data!!.jsonObject["date"])
        // A run's summary, a day that isn't one, a name with no date: none.
        assertTrue(nasRecord("backfill_summary.json", "{}").isEmpty())
        assertTrue(nasRecord("health_2026-11-11.json", "not json").isEmpty())
        assertTrue(nasRecord("food_latest.json", "{}").isEmpty())
    }
}

/** The food an assistant logs, as the server checks it, is what Health's page reads. */
class FoodSchemaTest {
    @Test
    fun aDaysFoodTheServerTakesIsReadByThePage() {
        val text = """{"date":"2026-11-10","meals":[{"meal":"lunch","time":"13:00","description":"Leek soup","totals":{"kcal":420,"protein_g":20}}],"day_totals":{"kcal":420,"protein_g":20,"carbs_g":50,"fat_g":10,"fiber_g":8}}"""
        assertEquals(emptyList(), com.myself.app.sharelink.EntrySchemas.check("vitals", ENTRY_FOOD, "2026-11-10", kotlinx.serialization.json.Json.parseToJsonElement(text)))
        val food = parseFoodLog(text)
        assertEquals(420, food.kcal)
        assertEquals(20.0, food.proteinG)
        assertEquals("Leek soup", food.meals.single().description)
    }
}
