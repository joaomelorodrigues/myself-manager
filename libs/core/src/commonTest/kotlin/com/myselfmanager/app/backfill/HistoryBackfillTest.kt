package com.myselfmanager.app.backfill

import com.myselfmanager.app.export.HealthDayDocument
import com.myselfmanager.app.export.HealthDayInputs
import com.myselfmanager.app.export.OriginInput
import com.myselfmanager.app.export.ReadErrorInput
import com.myselfmanager.app.export.StepsInput
import com.myselfmanager.app.export.buildHealthDay
import com.myselfmanager.app.export.hasRecords
import com.myselfmanager.app.export.healthFileName
import com.myselfmanager.app.health.HealthQuota
import com.myselfmanager.app.platform.isAfter
import com.myselfmanager.app.platform.plusDays
import com.myselfmanager.app.platform.plusSeconds
import com.myselfmanager.app.platform.writeText
import com.myselfmanager.app.store.LocalHealthStore
import com.myselfmanager.app.testing.restoreFileSystem
import com.myselfmanager.app.testing.useFakeFileSystem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlinx.datetime.atStartOfDayIn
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
        val discarded = mutableListOf<LocalDate>()
        val cursors = MemoryCursors()
        val result = backfill(
            cursors = cursors,
            uploads = uploads,
            discarded = discarded,
            days = mapOf(day1 to false, day2 to true, day3 to false),
        ).run(scan, yesterday, at)
        assertTrue(result.success)
        assertEquals(listOf("health_2020-01-02.json"), uploads)
        assertEquals(listOf(day1, day3), discarded)
        assertEquals(1, result.cursor.uploaded)
        assertEquals(2, result.cursor.emptyDays)
        assertEquals(0, result.cursor.errorCount)
        assertTrue(result.cursor.finished)
        assertEquals(cursors.cursor, result.cursor)
        assertEquals("2020-01-03", result.cursor.earliestByType.getValue("weight"))
        assertTrue(result.message.contains("skipped 2 empty"))
    }

    @Test
    fun readErrorsWithoutRecordsAreNotEmptyFiles() = runTest {
        val uploads = mutableListOf<String>()
        val result = backfill(
            cursors = MemoryCursors(),
            uploads = uploads,
            days = mapOf(day1 to false),
            errorOn = setOf(day1),
        ).run(EarliestScan(dates = mapOf("steps" to day1)), day1, at)
        assertTrue(uploads.isEmpty())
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
            listOf("health_2020-01-01.json", "health_2020-01-03.json"),
            uploads,
        )
        assertEquals(2, second.cursor.uploaded)
        assertEquals(1, second.cursor.emptyDays)
        assertTrue(second.cursor.finished)
    }

    @Test
    fun transientUploadKeepsTheFileAndTheSameCursorDay() = runTest {
        val uploads = mutableListOf<String>()
        val removed = mutableListOf<LocalDate>()
        val cursors = MemoryCursors()
        var failOnce = true
        val first = backfill(
            cursors = cursors,
            uploads = uploads,
            uploadedDays = removed,
            days = mapOf(day1 to true, day2 to true),
            upload = { date, _ ->
                uploads += healthFileName(date)
                if (failOnce) {
                    failOnce = false
                    DayUpload(success = false, transient = true, error = "Server unreachable")
                } else {
                    DayUpload(success = true)
                }
            },
        ).run(EarliestScan(dates = mapOf("steps" to day1)), day2, at)
        assertFalse(first.success)
        assertTrue(first.retry)
        assertEquals(day1.toString(), first.cursor.nextDate)
        assertEquals(listOf("health_2020-01-01.json"), uploads)
        assertTrue(removed.isEmpty())
        assertFalse(first.cursor.finished)

        val second = backfill(
            cursors = cursors,
            uploads = uploads,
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
            existing = loaded!!.copy(finished = true),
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
    fun daysAlreadySentAreNotReadOrSentAgainButYesterdayAndPendingDaysAre() = runTest {
        val days = (0 until 6).map { day1.plusDays(it) }
        val last = days.last()
        val uploads = mutableListOf<String>()
        val read = mutableListOf<LocalDate>()
        val cursors = MemoryCursors()
        // Everything was sent except days[3]. days[1] is still pending on the phone,
        // and days[5] is yesterday: both are sent anyway.
        val result = backfill(
            cursors = cursors,
            uploads = uploads,
            days = days.associateWith { true },
            read = read,
            sentDays = (days - days[3]).toSet(),
            pendingDays = setOf(days[1]),
        ).run(EarliestScan(dates = mapOf("steps" to day1)), last, at)

        assertTrue(result.success, result.message)
        assertEquals(listOf(days[1], days[3], days[5]), read)
        assertEquals(listOf(days[1], days[3], days[5]).map(::healthFileName), uploads)
        assertEquals(3, result.cursor.uploaded)
        assertEquals(3, result.cursor.alreadySent)
        assertEquals(6, result.cursor.doneDays)
        assertEquals(0, result.cursor.errorCount)
        assertEquals(0, result.cursor.emptyDays)
        assertTrue(result.cursor.finished)
        assertTrue(result.message.contains("Uploaded 3, 3 already sent, skipped 0 empty days"), result.message)
    }

    @Test
    fun aLongRunOfDaysAlreadySentIsOneCursorSave() = runTest {
        val start = LocalDate.parse("2016-01-01")
        val last = LocalDate.parse("2020-12-31")
        val uploads = mutableListOf<String>()
        val read = mutableListOf<LocalDate>()
        val cursors = MemoryCursors()
        val result = backfill(
            cursors = cursors,
            uploads = uploads,
            days = emptyMap(),
            filled = true,
            read = read,
            sentDays = datesThrough(start, last.plusDays(-1)).toSet(),
        ).run(EarliestScan(dates = mapOf("steps" to start)), last, at)

        assertTrue(result.success, result.message)
        assertEquals(listOf(last), read)
        assertEquals(listOf(healthFileName(last)), uploads)
        assertEquals(inclusiveDayCount(start, last) - 1, result.cursor.alreadySent)
        assertEquals(inclusiveDayCount(start, last), result.cursor.doneDays)
        // The plan, the skipped run, the day read, the day sent and the end.
        assertTrue(cursors.saves < 10, "${cursors.saves} saves")
    }

    @Test
    fun withNothingSentYetEveryDayIsSent() = runTest {
        val uploads = mutableListOf<String>()
        val result = backfill(
            cursors = MemoryCursors(),
            uploads = uploads,
            days = mapOf(day1 to true, day2 to true, day3 to true),
        ).run(EarliestScan(dates = mapOf("steps" to day1)), yesterday, at)
        assertTrue(result.success)
        assertEquals(listOf(day1, day2, day3).map(::healthFileName), uploads)
        assertEquals(0, result.cursor.alreadySent)
        assertFalse(result.message.contains("already sent"))
    }

    @Test
    fun aKilledRunThatSkippedSentDaysResumesWithoutCountingThemTwice() = runTest {
        val days = (0 until 5).map { day1.plusDays(it) }
        val sent = setOf(days[0], days[1], days[3])
        val cursors = MemoryCursors()
        val uploads = mutableListOf<String>()
        val killed = runCatching {
            backfill(
                cursors = cursors,
                uploads = uploads,
                days = days.associateWith { true },
                cancelOn = days[2],
                sentDays = sent,
            ).run(EarliestScan(dates = mapOf("steps" to day1)), days.last(), at)
        }.exceptionOrNull()
        assertTrue(killed is CancellationException)
        assertEquals(days[2].toString(), cursors.cursor!!.nextDate)
        assertEquals(2, cursors.cursor!!.alreadySent)
        assertTrue(uploads.isEmpty())

        val second = backfill(
            cursors = cursors,
            uploads = uploads,
            days = days.associateWith { true },
            sentDays = sent,
        ).run(EarliestScan(dates = mapOf("steps" to day1)), days.last(), at)
        assertTrue(second.cursor.finished)
        assertEquals(3, second.cursor.alreadySent)
        assertEquals(2, second.cursor.uploaded)
        assertEquals(5, second.cursor.doneDays)
        assertEquals(listOf(days[2], days[4]).map(::healthFileName), uploads)
    }

    @Test
    fun cursorsOlderVersionsSavedStillLoad() {
        val root = useFakeFileSystem()
        val file = root / "backfill-cursor.json"
        val older = """{"earliest":"2020-01-01","lastInclusive":"2020-01-03","nextDate":"2020-01-02",""" +
            """"totalDays":3,"doneDays":1,"uploaded":1,"startedAt":"$at","updatedAt":"$at""""
        // Before days already sent were counted.
        file.writeText("$older}")
        val loaded = LocalHealthStore(root).readBackfill()!!
        assertEquals(0, loaded.alreadySent)
        assertEquals(1, loaded.uploaded)
        // With the count under its name from the NAS's time, and the summary the NAS got then.
        file.writeText("""$older,"alreadyOnNas":4,"summaryUploaded":false}""")
        assertEquals(4, LocalHealthStore(root).readBackfill()!!.alreadySent)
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

    private fun backfill(
        cursors: MemoryCursors,
        uploads: MutableList<String>,
        discarded: MutableList<LocalDate> = mutableListOf(),
        uploadedDays: MutableList<LocalDate> = mutableListOf(),
        days: Map<LocalDate, Boolean>,
        errorOn: Set<LocalDate> = emptySet(),
        cancelOn: LocalDate? = null,
        upload: (suspend (LocalDate, String) -> DayUpload)? = null,
        filled: Boolean = false,
        read: MutableList<LocalDate> = mutableListOf(),
        sentDays: Set<LocalDate> = emptySet(),
        pendingDays: Set<LocalDate> = emptySet(),
    ): HistoryBackfill = HistoryBackfill(
        cursors = cursors,
        sentDays = sentDays,
        pendingDays = pendingDays,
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
        upload = upload ?: { date, _ ->
            uploads += healthFileName(date)
            DayUpload(success = true)
        },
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
            val start = date.atStartOfDayIn(com.myselfmanager.app.export.LisbonTime.zone)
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
        var saves = 0
        override fun load(): BackfillCursor? = cursor
        override fun save(cursor: BackfillCursor) {
            this.cursor = cursor
            saves += 1
        }
    }
}
