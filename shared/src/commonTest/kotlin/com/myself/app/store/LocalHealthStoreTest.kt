package com.myself.app.store

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.file.Files
import java.time.LocalDate

class LocalHealthStoreTest {
    @Test
    fun pendingFilesStayUntilUploadIsConfirmedAndLogKeepsFifty() {
        val root = Files.createTempDirectory("health-sync").toFile()
        val store = LocalHealthStore(root)
        val date = LocalDate.parse("2026-10-21")
        val file = store.writeDay(date, """{"date":"2026-10-21"}""")
        store.markPending(date, "2026-10-21T18:00:00+01:00", "NAS unreachable")
        assertEquals(setOf(date), store.pendingDates())
        assertTrue(file.isFile)

        store.markUploaded(date, "2026-10-21T18:05:00+01:00", file.length())
        store.deleteDayFile(date)
        assertTrue(store.pendingDates().isEmpty())
        assertFalse(file.exists())
        assertEquals(LocalHealthStore.STATUS_UPLOADED, store.readLedger().days.getValue(date.toString()).status)

        repeat(60) { index ->
            store.appendLog(
                SyncLogEntry(
                    at = "2026-10-21T18:%02d:00+01:00".format(index % 60),
                    kind = "periodic",
                    success = index % 2 == 0,
                    message = "attempt $index",
                ),
            )
        }
        assertEquals(50, store.log().size)
        assertEquals("attempt 59", store.log().first().message)

        store.recordSuccess("2026-10-21T19:00:00+01:00")
        store.recordError("2026-10-21T19:05:00+01:00", "NAS unreachable")
        store.clearLog()
        assertTrue(store.log().isEmpty())
        val snapshot = store.snapshot()
        assertEquals("2026-10-21T19:00:00+01:00", snapshot.lastSuccessAt)
        assertEquals("NAS unreachable", snapshot.lastError)
    }
}
