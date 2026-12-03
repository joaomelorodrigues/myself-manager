package com.myself.app.store

import com.myself.app.platform.exists
import com.myself.app.platform.isFile
import com.myself.app.platform.length
import com.myself.app.platform.pad2
import com.myself.app.testing.restoreFileSystem
import com.myself.app.testing.useFakeFileSystem
import kotlinx.datetime.LocalDate
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class LocalHealthStoreTest {
    @AfterTest
    fun tearDown() {
        restoreFileSystem()
    }

    @Test
    fun pendingFilesStayUntilUploadIsConfirmedAndLogKeepsFifty() {
        val root = useFakeFileSystem()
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

        store.appendLog(SyncLogEntry("2026-10-21T17:00:00+01:00", "manual", true, "Workouts uploaded: 1.", module = "Workout"))
        repeat(60) { index ->
            store.appendLog(
                SyncLogEntry(
                    at = "2026-10-21T18:${pad2(index % 60)}:00+01:00",
                    kind = "periodic",
                    success = index % 2 == 0,
                    message = "attempt $index",
                    module = "Health",
                ),
            )
        }
        // Each module keeps its last 50: a busy Health does not push out Workout's line.
        assertEquals(50, store.log("Health").size)
        assertEquals("attempt 59", store.log("Health").first().message)
        assertEquals(listOf("Workouts uploaded: 1."), store.log("Workout").map { it.message })

        store.recordSuccess("2026-10-21T19:00:00+01:00")
        store.recordError("2026-10-21T19:05:00+01:00", "NAS unreachable")
        store.clearLog("Health")
        assertEquals(listOf("Workout"), store.log().map { it.module }, "only Health's lines go")
        val snapshot = store.snapshot()
        assertEquals("2026-10-21T19:00:00+01:00", snapshot.lastSuccessAt)
        assertEquals("NAS unreachable", snapshot.lastError)
    }

    @Test
    fun clearErrorKeepsTheLastSuccessAndALaterFailureIsRecordedAgain() {
        val store = LocalHealthStore(useFakeFileSystem())
        store.recordSuccess("2026-11-10T06:00:00+00:00")
        store.recordError("2026-11-11T06:00:00+00:00", "Synology rejected the username or password (error 400).")

        store.clearError()
        val cleared = store.snapshot()
        assertNull(cleared.lastError)
        assertNull(cleared.lastErrorAt)
        assertEquals("2026-11-10T06:00:00+00:00", cleared.lastSuccessAt)

        store.recordError("2026-11-12T06:00:00+00:00", "NAS unreachable")
        assertEquals("NAS unreachable", store.snapshot().lastError)
        assertEquals("2026-11-10T06:00:00+00:00", store.snapshot().lastSuccessAt)
    }

    @Test
    fun daysFoundOnTheNasAreMarkedUploadedInOneGo() {
        val store = LocalHealthStore(useFakeFileSystem())
        val old = LocalDate.parse("2020-01-01")
        val failed = LocalDate.parse("2020-01-02")
        store.markUploaded(old, "2020-01-02T06:00:00+00:00", 1234)
        store.markReadFailed(failed, "2020-01-03T06:00:00+00:00", "denied")

        store.markOnNas(listOf(old, failed, LocalDate.parse("2020-01-03")), "2026-11-12T10:00:00+00:00")
        store.markOnNas(emptyList(), "2026-11-12T10:00:00+00:00")

        val days = store.readLedger().days
        assertEquals(3, days.size)
        assertTrue(days.values.all { it.status == LocalHealthStore.STATUS_UPLOADED && it.error == null })
        assertEquals(1234L, days.getValue(old.toString()).bytes)
        assertNull(days.getValue(failed.toString()).bytes)
        assertTrue(store.pendingDates().isEmpty())
    }

    @Test
    fun aMessageSavedInPortugueseByAnOlderVersionReadsBackInEnglish() {
        val store = LocalHealthStore(useFakeFileSystem())
        val locked = "O Apple Health só pode ser lido com o iPhone desbloqueado. " +
            "Não foi enviado nada; tenta outra vez depois de desbloquear."
        store.recordError("2026-11-12T06:00:00+00:00", locked)
        store.appendLog(SyncLogEntry("2026-11-12T06:00:00+00:00", "periodic", false, "2026-11-11: $locked"))

        val english = "Apple Health can only be read while the iPhone is unlocked. Nothing was sent; try again after unlocking."
        assertEquals(english, store.snapshot().lastError)
        assertEquals("2026-11-11: $english", store.log().single().message)
    }
}
