package com.myself.app.backfill

import com.myself.app.export.HealthDayDocument
import com.myself.app.export.HealthDayInputs
import com.myself.app.export.OriginInput
import com.myself.app.export.ReadErrorInput
import com.myself.app.export.StepsInput
import com.myself.app.export.buildHealthDay
import com.myself.app.export.hasRecords
import com.myself.app.export.healthFileName
import com.myself.app.health.HealthQuota
import com.myself.app.platform.isAfter
import com.myself.app.platform.plusDays
import com.myself.app.platform.plusSeconds
import com.myself.app.platform.writeText
import com.myself.app.store.LocalHealthStore
import com.myself.app.testing.restoreFileSystem
import com.myself.app.testing.useFakeFileSystem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.atStartOfDayIn
import kotlinx.serialization.json.Json
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

class HistoryBackfillTest {
    @AfterTest
    fun tearDown() {
        restoreFileSystem()
    }

    private val day1 = LocalDate.parse("2020-01-01")
    private val day2 = LocalDate.parse("2020-01-02")
    private val day3 = LocalDate.parse("2020-01-03")
    private val yesterday = day3
    private val at = "2026-10-21T12:00:00+01:00"
    private val scan = EarliestScan(dates = mapOf("steps" to day1, "weight" to day3))

    @Test
    fun rangeStopsAtYesterdayAndSkipsTypesThatHaveNotStarted() {
        assertEquals(listOf(day1, day2, day3), datesThrough(day1, yesterday))
        assertEquals(3, inclusiveDayCount(day1, yesterday))
        assertTrue(datesThrough(day1, yesterday).none { it.isAfter(yesterday) })
        val all = setOf("steps", "weight", "heartRate")
        val early = typesForDay(scan, day1, all)
        assertTrue("steps" in early)
        assertFalse("weight" in early)
        assertTrue("heartRate" in early)
        val absent = EarliestScan(dates = mapOf("steps" to day1), absent = setOf("weight"))
        assertFalse("weight" in typesForDay(absent, day3, all))
        assertEquals(LocalDate(2015, 1, 1), HISTORY_FLOOR)
    }

    @Test
    fun emptyDaysAreCountedAndNotUploaded() = runTest {
        val uploads = mutableListOf<String>()
        val written = mutableListOf<LocalDate>()
        val discarded = mutableListOf<LocalDate>()
        val cursors = MemoryCursors()
        val result = backfill(
            cursors = cursors,
            uploads = uploads,
            written = written,
            discarded = discarded,
            days = mapOf(day1 to false, day2 to true, day3 to false),
        ).run(scan, yesterday, at)
        assertTrue(result.success)
        assertEquals(listOf("health_2020-01-02.json", BACKFILL_SUMMARY_NAME), uploads)
        assertEquals(listOf(day2), written)
        assertEquals(listOf(day1, day3), discarded)
        assertEquals(1, result.cursor.uploaded)
        assertEquals(2, result.cursor.emptyDays)
        assertEquals(0, result.cursor.errorCount)
        assertTrue(result.cursor.finished)
        assertTrue(result.cursor.summaryUploaded)
        assertEquals("2020-01-03", result.cursor.earliestByType.getValue("weight"))
        val summary = Json { ignoreUnknownKeys = true }.decodeFromString<BackfillSummaryDocument>(
            lastSummary,
        )
        assertEquals("2020-01-01", summary.earliestDate)
        assertEquals("2020-01-03", summary.throughDate)
        assertEquals(1, summary.daysUploaded)
        assertEquals(2, summary.daysEmpty)
        assertEquals("2020-01-03", summary.earliestByType.getValue("weight"))
        assertTrue(result.message.contains("skipped 2 empty"))
    }

    @Test
    fun readErrorsWithoutRecordsAreNotEmptyFiles() = runTest {
        val uploads = mutableListOf<String>()
        val written = mutableListOf<LocalDate>()
        val result = backfill(
            cursors = MemoryCursors(),
            uploads = uploads,
            written = written,
            days = mapOf(day1 to false),
            errorOn = setOf(day1),
        ).run(EarliestScan(dates = mapOf("steps" to day1)), day1, at)
        assertTrue(uploads.none { it.startsWith("health_") })
        assertTrue(written.isEmpty())
        assertEquals(0, result.cursor.emptyDays)
        assertEquals(1, result.cursor.errorCount)
        assertTrue(result.cursor.errors.single().contains("denied"))
    }

    @Test
    fun killedRunResumesAtTheCursorAndDoesNotRepeatUploads() = runTest {
        val uploads = mutableListOf<String>()
        val cursors = MemoryCursors()
        val killed = runCatching {
            backfill(
                cursors = cursors,
                uploads = uploads,
                days = mapOf(day1 to true, day2 to false, day3 to true),
                cancelOn = day3,
            ).run(scan, yesterday, at)
        }.exceptionOrNull()
        assertTrue(killed is CancellationException)
        assertEquals(day3.toString(), cursors.cursor!!.nextDate)
        assertEquals(1, cursors.cursor!!.uploaded)
        assertEquals(1, cursors.cursor!!.emptyDays)
        assertEquals(listOf("health_2020-01-01.json"), uploads)
        assertFalse(cursors.cursor!!.finished)

        val second = backfill(
            cursors = cursors,
            uploads = uploads,
            days = mapOf(day1 to true, day2 to false, day3 to true),
        ).run(scan, yesterday, at)
        assertTrue(second.success)
        assertEquals(
            listOf("health_2020-01-01.json", "health_2020-01-03.json", BACKFILL_SUMMARY_NAME),
            uploads,
        )
        assertEquals(2, second.cursor.uploaded)
        assertEquals(1, second.cursor.emptyDays)
        assertTrue(second.cursor.finished)
    }

    @Test
    fun transientUploadKeepsTheFileAndTheSameCursorDay() = runTest {
        val uploads = mutableListOf<String>()
        val kept = mutableListOf<LocalDate>()
        val removed = mutableListOf<LocalDate>()
        val cursors = MemoryCursors()
        var failOnce = true
        val first = backfill(
            cursors = cursors,
            uploads = uploads,
            written = kept,
            uploadedDays = removed,
            days = mapOf(day1 to true, day2 to true),
            upload = { name, bytes ->
                uploads += name
                if (name.startsWith("health_") && failOnce) {
                    failOnce = false
                    DayUpload(success = false, transient = true, error = "NAS unreachable")
                } else {
                    if (name == BACKFILL_SUMMARY_NAME) lastSummary = bytes.decodeToString()
                    DayUpload(success = true)
                }
            },
        ).run(EarliestScan(dates = mapOf("steps" to day1)), day2, at)
        assertFalse(first.success)
        assertTrue(first.retry)
        assertEquals(day1.toString(), first.cursor.nextDate)
        assertEquals(listOf(day1), kept)
        assertTrue(removed.isEmpty())
        assertFalse(first.cursor.summaryUploaded)

        val second = backfill(
            cursors = cursors,
            uploads = uploads,
            written = kept,
            uploadedDays = removed,
            days = mapOf(day1 to true, day2 to true),
        ).run(EarliestScan(dates = mapOf("steps" to day1)), day2, at)
        assertTrue(second.cursor.finished)
        assertEquals(2, second.cursor.uploaded)
        assertEquals(listOf(day1, day2), removed)
        assertEquals(day2.plusDays(1).toString(), second.cursor.nextDate)
    }

    @Test
    fun cursorRoundTripResumesInsteadOfRestarting() {
        val root = useFakeFileSystem()
        val store = LocalHealthStore(root)
        val original = freshCursor(
            earliest = day1,
            yesterday = yesterday,
            earliestByType = mapOf("steps" to day1.toString()),
            at = at,
        ).copy(nextDate = day2.toString(), doneDays = 1, uploaded = 1, emptyDays = 0)
        store.writeBackfill(original)
        val loaded = store.readBackfill()
        assertEquals(original, loaded)
        val planned = planCursor(
            existing = loaded,
            earliest = day1,
            yesterday = yesterday,
            earliestByType = mapOf("steps" to day1.toString()),
            at = "2026-10-22T08:00:00+01:00",
        )
        assertEquals(day2.toString(), planned.nextDate)
        assertEquals(1, planned.uploaded)
        assertFalse(planned.finished)
        val restarted = planCursor(
            existing = loaded!!.copy(finished = true, summaryUploaded = true),
            earliest = day1,
            yesterday = yesterday,
            earliestByType = mapOf("steps" to day1.toString()),
            at = at,
        )
        assertEquals(day1.toString(), restarted.nextDate)
        assertEquals(0, restarted.uploaded)
    }

    @Test
    fun rateLimitWaitsAndOtherErrorsDoNot() = runTest {
        val waits = mutableListOf<Long>()
        var calls = 0
        val value = HealthQuota.retrying(
            attempts = 4,
            initialDelayMillis = 10,
            maxDelayMillis = 40,
            sleep = { waits += it },
        ) {
            calls += 1
            if (calls < 3) throw IllegalStateException("Quota exceeded")
            "ok"
        }
        assertEquals("ok", value)
        assertEquals(listOf(10L, 20L), waits)

        var other = 0
        val error = runCatching {
            HealthQuota.retrying(attempts = 4, sleep = { error("should not wait") }) {
                other += 1
                throw IllegalStateException("parse")
            }
        }.exceptionOrNull()
        assertEquals(1, other)
        assertEquals("parse", error!!.message)
        assertTrue(HealthQuota.isRateLimit(IllegalStateException("rate limit from Health Connect")))
        assertFalse(HealthQuota.isRateLimit(IllegalStateException("parse")))
    }

    @Test
    fun daysAlreadyOnTheNasAreNotReadOrUploadedButYesterdayAndPendingDaysAre() = runTest {
        val days = (0 until 6).map { day1.plusDays(it) }
        val last = days.last()
        val uploads = mutableListOf<String>()
        val read = mutableListOf<LocalDate>()
        val onNasBatches = mutableListOf<List<LocalDate>>()
        val cursors = MemoryCursors()
        // Everything is on the NAS except days[3]. days[1] is still pending on the phone,
        // and days[5] is yesterday: both are sent anyway.
        val listed = (days - days[3]).map(::healthFileName).toSet() + "notes.txt"
        val result = backfill(
            cursors = cursors,
            uploads = uploads,
            days = days.associateWith { true },
            read = read,
            nasNames = listed,
            pendingDays = setOf(days[1]),
            onAlreadyOnNas = { onNasBatches += it },
        ).run(EarliestScan(dates = mapOf("steps" to day1)), last, at)

        assertTrue(result.success, result.message)
        assertEquals(listOf(days[1], days[3], days[5]), read)
        assertEquals(
            listOf(days[1], days[3], days[5]).map(::healthFileName) + BACKFILL_SUMMARY_NAME,
            uploads,
        )
        assertEquals(listOf(listOf(days[0]), listOf(days[2]), listOf(days[4])), onNasBatches)
        assertEquals(3, result.cursor.uploaded)
        assertEquals(3, result.cursor.alreadyOnNas)
        assertEquals(6, result.cursor.doneDays)
        assertEquals(0, result.cursor.errorCount)
        assertEquals(0, result.cursor.emptyDays)
        assertTrue(result.cursor.finished)
        assertTrue(result.message.contains("Uploaded 3, 3 already on the NAS, skipped 0 empty days"), result.message)
        val summary = Json { ignoreUnknownKeys = true }.decodeFromString<BackfillSummaryDocument>(lastSummary)
        assertEquals(3, summary.daysAlreadyOnNas)
        assertEquals(3, summary.daysUploaded)
        assertEquals(0, summary.daysWithErrors)
        assertTrue(lastSummary.contains("\"daysAlreadyOnNas\": 3"))
    }

    @Test
    fun aLongRunOfDaysOnTheNasIsOneLedgerWriteAndTheLedgerSaysUploaded() = runTest {
        val root = useFakeFileSystem()
        val store = LocalHealthStore(root)
        val start = LocalDate.parse("2016-01-01")
        val last = LocalDate.parse("2020-12-31")
        val listed = datesThrough(start, last.plusDays(-1)).map(::healthFileName).toSet()
        val uploads = mutableListOf<String>()
        val read = mutableListOf<LocalDate>()
        var batches = 0
        val result = backfill(
            cursors = MemoryCursors(),
            uploads = uploads,
            days = emptyMap(),
            filled = true,
            read = read,
            nasNames = listed,
            onAlreadyOnNas = {
                batches += 1
                store.markOnNas(it, at)
            },
        ).run(EarliestScan(dates = mapOf("steps" to start)), last, at)

        assertTrue(result.success, result.message)
        assertEquals(1, batches)
        assertEquals(listOf(last), read)
        assertEquals(listOf(healthFileName(last), BACKFILL_SUMMARY_NAME), uploads)
        assertEquals(inclusiveDayCount(start, last) - 1, result.cursor.alreadyOnNas)
        assertEquals(inclusiveDayCount(start, last), result.cursor.doneDays)
        val ledger = store.readLedger().days
        assertEquals(inclusiveDayCount(start, last) - 1, ledger.size)
        assertTrue(ledger.values.all { it.status == LocalHealthStore.STATUS_UPLOADED })
        assertTrue(store.pendingDates().isEmpty())
    }

    @Test
    fun whenTheNasCouldNotBeListedEveryDayIsSent() = runTest {
        val uploads = mutableListOf<String>()
        val result = backfill(
            cursors = MemoryCursors(),
            uploads = uploads,
            days = mapOf(day1 to true, day2 to true, day3 to true),
            nasNames = null,
        ).run(EarliestScan(dates = mapOf("steps" to day1)), yesterday, at)
        assertTrue(result.success)
        assertEquals(
            listOf(day1, day2, day3).map(::healthFileName) + BACKFILL_SUMMARY_NAME,
            uploads,
        )
        assertEquals(0, result.cursor.alreadyOnNas)
        assertFalse(result.message.contains("already on the NAS"))
    }

    @Test
    fun aKilledRunThatSkippedNasDaysResumesWithoutCountingThemTwice() = runTest {
        val days = (0 until 5).map { day1.plusDays(it) }
        val listed = setOf(days[0], days[1], days[3]).map(::healthFileName).toSet()
        val cursors = MemoryCursors()
        val uploads = mutableListOf<String>()
        val killed = runCatching {
            backfill(
                cursors = cursors,
                uploads = uploads,
                days = days.associateWith { true },
                cancelOn = days[2],
                nasNames = listed,
            ).run(EarliestScan(dates = mapOf("steps" to day1)), days.last(), at)
        }.exceptionOrNull()
        assertTrue(killed is CancellationException)
        assertEquals(days[2].toString(), cursors.cursor!!.nextDate)
        assertEquals(2, cursors.cursor!!.alreadyOnNas)
        assertTrue(uploads.isEmpty())

        val second = backfill(
            cursors = cursors,
            uploads = uploads,
            days = days.associateWith { true },
            nasNames = listed,
        ).run(EarliestScan(dates = mapOf("steps" to day1)), days.last(), at)
        assertTrue(second.cursor.finished)
        assertEquals(3, second.cursor.alreadyOnNas)
        assertEquals(2, second.cursor.uploaded)
        assertEquals(5, second.cursor.doneDays)
        assertEquals(listOf(days[2], days[4]).map(::healthFileName) + BACKFILL_SUMMARY_NAME, uploads)
    }

    @Test
    fun cursorsAndSummariesWrittenBeforeTheNasCheckStillLoad() {
        val oldCursor = """{"earliest":"2020-01-01","lastInclusive":"2020-01-03","nextDate":"2020-01-02",""" +
            """"totalDays":3,"doneDays":1,"uploaded":1,"startedAt":"$at","updatedAt":"$at"}"""
        val root = useFakeFileSystem()
        (root / "backfill-cursor.json").writeText(oldCursor)
        val loaded = LocalHealthStore(root).readBackfill()!!
        assertEquals(0, loaded.alreadyOnNas)
        assertEquals(1, loaded.uploaded)
        val oldSummary = """{"generatedAt":"$at","earliestDate":"2020-01-01","throughDate":"2020-01-03",""" +
            """"earliestByType":{},"daysInRange":3,"daysUploaded":2,"daysEmpty":1,"daysWithErrors":0,"errors":[]}"""
        val summary = Json { ignoreUnknownKeys = true }.decodeFromString<BackfillSummaryDocument>(oldSummary)
        assertEquals(0, summary.daysAlreadyOnNas)
        assertEquals(2, summary.daysUploaded)
    }

    @Test
    fun documentWithNoRecordsIsEmpty() {
        val empty = dayDocument(day1, withStep = false)
        val filled = dayDocument(day1, withStep = true)
        val errored = buildHealthDay(
            day1,
            Instant.parse("2026-10-21T10:00:00Z"),
            HealthDayInputs(),
            readErrors = listOf(ReadErrorInput("steps", "denied")),
        )
        assertFalse(empty.records.hasRecords())
        assertEquals(DayOutcome.EMPTY, emptyDayOutcome(empty))
        assertNull(emptyDayOutcome(filled))
        assertTrue(filled.records.hasRecords())
        assertEquals(DayOutcome.ERROR, emptyDayOutcome(errored))
    }

    private var lastSummary: String = ""

    private fun backfill(
        cursors: MemoryCursors,
        uploads: MutableList<String>,
        written: MutableList<LocalDate> = mutableListOf(),
        discarded: MutableList<LocalDate> = mutableListOf(),
        uploadedDays: MutableList<LocalDate> = mutableListOf(),
        days: Map<LocalDate, Boolean>,
        errorOn: Set<LocalDate> = emptySet(),
        cancelOn: LocalDate? = null,
        upload: (suspend (String, ByteArray) -> DayUpload)? = null,
        filled: Boolean = false,
        read: MutableList<LocalDate> = mutableListOf(),
        nasNames: Set<String>? = null,
        pendingDays: Set<LocalDate> = emptySet(),
        onAlreadyOnNas: (List<LocalDate>) -> Unit = {},
    ): HistoryBackfill = HistoryBackfill(
        cursors = cursors,
        nasNames = nasNames,
        pendingDays = pendingDays,
        onAlreadyOnNas = onAlreadyOnNas,
        readDay = { date, _ ->
            read += date
            if (date == cancelOn) throw CancellationException("killed")
            if (date in errorOn) {
                buildHealthDay(
                    date,
                    Instant.parse("2026-10-21T10:00:00Z"),
                    HealthDayInputs(),
                    readErrors = listOf(ReadErrorInput("steps", "denied")),
                )
            } else {
                dayDocument(date, withStep = if (filled) true else days.getValue(date))
            }
        },
        upload = upload ?: { name, bytes ->
            uploads += name
            if (name == BACKFILL_SUMMARY_NAME) lastSummary = bytes.decodeToString()
            DayUpload(success = true)
        },
        onFileWritten = { date, _ -> written += date },
        onUploaded = { uploadedDays += it },
        onDiscard = { discarded += it },
        allTypes = setOf("steps", "weight", "heartRate"),
    )

    private fun dayDocument(date: LocalDate, withStep: Boolean): HealthDayDocument {
        val origin = OriginInput(
            recordId = "r",
            sourcePackage = "com.sec.android.app.shealth",
            recordingMethod = "automatic",
            lastModified = Instant.parse("2020-01-01T00:00:00Z"),
        )
        val inputs = if (withStep) {
            val start = date.atStartOfDayIn(com.myself.app.export.LisbonTime.zone)
            HealthDayInputs(
                steps = listOf(StepsInput(start, start.plusSeconds(60), 12, origin)),
            )
        } else {
            HealthDayInputs()
        }
        return buildHealthDay(date, Instant.parse("2026-10-21T10:00:00Z"), inputs)
    }

    private class MemoryCursors : BackfillCursorStore {
        var cursor: BackfillCursor? = null
        override fun load(): BackfillCursor? = cursor
        override fun save(cursor: BackfillCursor) {
            this.cursor = cursor
        }
    }
}
