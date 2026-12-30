package com.myselfmanager.app.store

import com.myselfmanager.app.platform.minusDays
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SyncLogFormatTest {
    private val today = LocalDate.parse("2026-10-21")

    @Test
    fun timesAreLisbonTodayYesterdayOrDayMonth() {
        assertEquals("Today 16:00", formatSyncTime("2026-10-21T16:00:00+01:00", today))
        assertEquals("Yesterday 06:02", formatSyncTime("2026-10-20T06:02:00+01:00", today))
        assertEquals("18 Oct 06:00", formatSyncTime("2026-10-18T06:00:00+01:00", today))
        assertEquals("Today 00:30", formatSyncTime("2026-10-20T23:30:00Z", today))
    }

    @Test
    fun backfillIsOneSummaryRowAndDsmStaysInTheDetail() {
        val dates = (0 until 3).map { today.minusDays(it.toLong()).toString() }
        val entry = SyncLogEntry(
            at = "2026-10-21T16:00:00+01:00",
            kind = "backfill",
            success = false,
            message = "Uploaded 2: ${dates[0]}, ${dates[1]}. Kept 1 on this phone to retry: ${dates[2]}. " +
                "Synology upload failed (error 401). DSM response: {\"error\":{\"code\":401},\"success\":false}",
            uploaded = dates.take(2),
            queued = listOf(dates[2]),
        )
        val row = presentSyncLog(listOf(entry), today).single()
        assertEquals("Backfill", row.trigger)
        assertEquals(SyncLogStatus.PARTIAL, row.status)
        assertEquals("2 days uploaded, 1 still on this phone", row.summary)
        assertTrue(row.detail!!.contains("DSM response:"))
        assertTrue(row.detail!!.contains(dates[0]))
        assertEquals(1, presentSyncLog(listOf(entry), today).size)
    }

    @Test
    fun historySummaryStaysASingleBackfillRow() {
        val entry = SyncLogEntry(
            at = "2026-10-21T18:00:00+01:00",
            kind = "history",
            success = true,
            message = "Earliest record 2019-03-02, through 2026-10-20. Uploaded 500, skipped 200 empty days, 0 errors.",
        )
        val row = presentSyncLog(listOf(entry), today).single()
        assertEquals("Backfill", row.trigger)
        assertEquals(SyncLogStatus.SUCCESS, row.status)
        assertEquals(entry.message, row.summary)
        assertNull(row.detail)
    }

    @Test
    fun backfillRowCountsTheDaysAlreadySent() {
        val sent = SyncLogEntry(
            at = "2026-12-14T16:00:00+00:00",
            kind = "backfill",
            success = true,
            message = "Uploaded 1: 2026-12-13. 3 days were already sent.",
            uploaded = listOf("2026-12-13"),
        )
        assertEquals("1 day uploaded, 3 already sent", presentSyncLog(listOf(sent), today).single().summary)

        // An older version's lines, from the NAS's time.
        val entry = SyncLogEntry(
            at = "2026-10-21T16:00:00+01:00",
            kind = "backfill",
            success = true,
            message = "Uploaded 2: 2026-10-20, 2026-10-21. 28 days were already on the NAS.",
            uploaded = listOf("2026-10-20", "2026-10-21"),
        )
        val row = presentSyncLog(listOf(entry), today).single()
        assertEquals(SyncLogStatus.SUCCESS, row.status)
        assertEquals("2 days uploaded, 28 already sent", row.summary)

        val nothingNew = SyncLogEntry(
            at = "2026-10-21T16:00:00+01:00",
            kind = "backfill",
            success = true,
            message = "Nothing to upload. 1 day was already on the NAS.",
        )
        assertEquals(nothingNew.message, presentSyncLog(listOf(nothingNew), today).single().summary)
    }

    @Test
    fun consecutiveIdenticalFailuresCollapse() {
        val failure = SyncLogEntry(
            at = "2026-10-21T16:00:00+01:00",
            kind = "periodic",
            success = false,
            message = "Could not reach the NAS. DSM response: {\"error\":{\"code\":401},\"success\":false}",
        )
        val older = failure.copy(at = "2026-10-21T10:00:00+01:00")
        val oldest = failure.copy(at = "2026-10-20T06:02:00+01:00")
        val manual = SyncLogEntry(
            at = "2026-10-21T17:00:00+01:00",
            kind = "manual",
            success = true,
            message = "Uploaded 2: 2026-10-21, 2026-10-20.",
            uploaded = listOf("2026-10-21", "2026-10-20"),
        )
        val rows = presentSyncLog(listOf(manual, failure, older, oldest), today)
        assertEquals(2, rows.size)
        assertEquals(SyncLogStatus.SUCCESS, rows[0].status)
        assertEquals("Manual", rows[0].trigger)
        assertEquals("2 days uploaded", rows[0].summary)
        assertEquals("Today 16:00", rows[1].timeLabel)
        assertEquals("Scheduled", rows[1].trigger)
        assertEquals(SyncLogStatus.FAILED, rows[1].status)
        assertEquals(3, rows[1].count)
        assertTrue(rows[1].detail!!.contains("DSM response:"))
        assertTrue(!rows[1].summary.contains("DSM response"))
    }

    @Test
    fun differentFailuresStaySeparateAndTheListStopsAtFifty() {
        val entries = (0 until 60).map { index ->
            SyncLogEntry(
                at = "2026-10-21T12:00:00+01:00",
                kind = "daily",
                success = false,
                message = "attempt $index",
            )
        }
        assertEquals(50, presentSyncLog(entries, today).size)
        val mixed = listOf(
            SyncLogEntry("2026-10-21T16:00:00+01:00", "periodic", false, "NAS unreachable"),
            SyncLogEntry("2026-10-21T15:00:00+01:00", "periodic", false, "bad password"),
        )
        val rows = presentSyncLog(mixed, today)
        assertEquals(2, rows.size)
        assertEquals(1, rows[0].count)
        assertEquals(1, rows[1].count)
    }
}
