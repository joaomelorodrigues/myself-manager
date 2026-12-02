package com.myself.app.vitals

import com.myself.app.backfill.alreadyOnNas
import com.myself.app.backfill.splitByNas
import com.myself.app.export.datesForRun
import com.myself.app.export.healthFileName
import com.myself.app.nas.NamedBytes
import com.myself.app.nas.NasUploadSession
import com.myself.app.nas.UploadOneResult
import com.myself.app.nas.uploadFailure
import com.myself.app.platform.minusDays
import com.myself.app.platform.plusDays
import com.myself.app.store.LocalHealthStore
import com.myself.app.store.presentSyncLog
import com.myself.app.sync.nasAlert
import com.myself.app.testing.FakeHealth
import com.myself.app.testing.FakeNas
import com.myself.app.testing.MemoryProfile
import com.myself.app.testing.restoreFileSystem
import com.myself.app.testing.useFakeFileSystem
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.LocalDate
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant

/**
 * "Backfill N dias" lists the NAS folder once and leaves alone the days that are
 * already there. Today, yesterday and days pending on the phone are always sent.
 */
class BackfillSkipsNasDaysTest {
    private val now = Instant.parse("2026-11-12T10:00:00Z")
    private val today = LocalDate.parse("2026-11-12")
    private val yesterday = today.minusDays(1)
    private lateinit var store: LocalHealthStore

    @BeforeTest
    fun setUp() {
        store = LocalHealthStore(useFakeFileSystem())
    }

    @AfterTest
    fun tearDown() {
        restoreFileSystem()
    }

    @Test
    fun theRuleKeepsTodayYesterdayAndPendingDays() {
        val week = datesForRun(today, emptySet(), 7)
        val listed = week.map(::healthFileName).toSet()
        val pending = setOf(today.minusDays(4))
        assertFalse(alreadyOnNas(today, listed, today))
        assertFalse(alreadyOnNas(yesterday, listed, today))
        assertTrue(alreadyOnNas(today.minusDays(2), listed, today))
        assertFalse(alreadyOnNas(today.minusDays(4), listed, today, pending))
        assertFalse(alreadyOnNas(today.minusDays(3), emptySet(), today))

        val split = splitByNas(week, listed, today, pending)
        assertEquals(listOf(today.minusDays(4), yesterday, today), split.toRead)
        assertEquals(listOf(6, 5, 3, 2).map { today.minusDays(it) }, split.onNas)

        val unknown = splitByNas(week, listed = null, today = today)
        assertEquals(week, unknown.toRead)
        assertTrue(unknown.onNas.isEmpty())
    }

    @Test
    fun backfillReadsAndSendsOnlyTheDaysMissingFromTheNas() = runTest {
        // Years of files, so the listing takes three pages, and one day of the week missing.
        val missing = today.minusDays(4)
        val history = generateSequence(LocalDate.parse("2019-01-01")) { it.plusDays(1) }
            .takeWhile { it <= today }
            .filter { it != missing }
            .map(::healthFileName)
            .toList()
        val nas = FakeNas(history, folders = listOf("old"))
        val health = FakeHealth()
        val profile = MemoryProfile()

        val outcome = HealthSync(health, profile, store) { _, _ -> nas.client() }.run("backfill", 7, now)

        assertTrue(outcome.success, outcome.message)
        assertEquals(listOf(missing, yesterday, today), health.reads)
        assertEquals(listOf(missing, yesterday, today).map(::healthFileName), nas.uploads)
        assertEquals(1, nas.logins.size, "one login lists and uploads")
        assertEquals(1, nas.logouts)
        assertEquals(listOf(0 to 1000, 1000 to 1000, 2000 to 1000), nas.listings)
        assertTrue(outcome.message.contains("4 days were already on the NAS."), outcome.message)

        val ledger = store.readLedger().days
        for (offset in 0..6) {
            assertEquals(LocalHealthStore.STATUS_UPLOADED, ledger.getValue(today.minusDays(offset).toString()).status)
        }
        assertTrue(store.pendingDates().isEmpty())
        assertNull(store.snapshot().lastError)
        val entry = store.log().single()
        assertEquals(listOf(missing, yesterday, today).map { it.toString() }, entry.uploaded)
        assertEquals("3 days uploaded, 4 already on the NAS", presentSyncLog(store.log(), today).single().summary)
    }

    @Test
    fun aDayStillPendingOnThePhoneIsSentEvenWhenTheNasHasIt() = runTest {
        val pendingDay = today.minusDays(5)
        store.writeDay(pendingDay, "{}")
        store.markPending(pendingDay, "2026-11-08T10:00:00+00:00", "NAS unreachable")
        val nas = FakeNas(datesForRun(today, emptySet(), 7).map(::healthFileName))
        val health = FakeHealth()

        val outcome = HealthSync(health, MemoryProfile(), store) { _, _ -> nas.client() }.run("backfill", 7, now)

        assertTrue(outcome.success, outcome.message)
        assertEquals(listOf(pendingDay, yesterday, today), health.reads)
        assertEquals(listOf(pendingDay, yesterday, today).map(::healthFileName), nas.uploads)
        assertTrue(store.pendingDates().isEmpty())
    }

    @Test
    fun whenTheListingFailsEveryDayIsSentAsBeforeAndTheLogSaysSo() = runTest {
        val week = datesForRun(today, emptySet(), 7)
        val nas = FakeNas(
            week.map(::healthFileName),
            listError = """{"success":false,"error":{"code":407}}""",
        )
        val health = FakeHealth()

        val outcome = HealthSync(health, MemoryProfile(), store) { _, _ -> nas.client() }.run("backfill", 7, now)

        assertTrue(outcome.success, outcome.message)
        assertEquals(week, health.reads)
        assertEquals(week.map(::healthFileName), nas.uploads)
        assertEquals(1, nas.logins.size)
        assertTrue(outcome.message.contains("Could not list the NAS first, so no day was skipped"), outcome.message)
        assertFalse(outcome.message.contains("already on the NAS"))
    }

    @Test
    fun aRegularRunDoesNotListTheNasAndSendsTodayYesterdayAndPendingDays() = runTest {
        val pendingDay = today.minusDays(9)
        store.writeDay(pendingDay, "{}")
        store.markPending(pendingDay, "2026-11-03T10:00:00+00:00", "NAS unreachable")
        val nas = FakeNas(datesForRun(today, emptySet(), 30).map(::healthFileName))
        val health = FakeHealth()

        val outcome = HealthSync(health, MemoryProfile(), store) { _, _ -> nas.client() }.run("periodic", null, now)

        assertTrue(outcome.success, outcome.message)
        assertTrue(nas.listings.isEmpty())
        assertEquals(listOf(pendingDay, yesterday, today), health.reads)
        assertEquals(listOf(pendingDay, yesterday, today).map(::healthFileName), nas.uploads)
        assertEquals("Uploaded 3: $pendingDay, $yesterday, $today.", outcome.message)
    }

    @Test
    fun aBackfillThatCannotSignInKeepsEveryDayAndDoesNotTryTheLoginTwice() = runTest {
        val week = datesForRun(today, emptySet(), 7)
        val nas = FakeNas(
            week.map(::healthFileName),
            login = """{"success":false,"error":{"code":400}}""",
        )
        val health = FakeHealth()
        val profile = MemoryProfile()

        val outcome = HealthSync(health, profile, store) { _, _ -> nas.client() }.run("backfill", 7, now)

        assertFalse(outcome.success)
        assertFalse(outcome.retry)
        assertEquals(week, health.reads)
        assertTrue(nas.uploads.isEmpty())
        assertEquals(1, nas.logins.size, "a wrong password is not sent twice")
        assertEquals(week.toSet(), store.pendingDates())
        assertTrue(store.snapshot().lastError!!.contains("username or password"))
        assertFalse(profile.settings.otpNeeded)
    }

    @Test
    fun aBackfillThatNeedsACodeFlagsItAndKeepsTheFiles() = runTest {
        val nas = FakeNas(login = """{"success":false,"error":{"code":403}}""")
        val profile = MemoryProfile()

        val outcome = HealthSync(FakeHealth(), profile, store) { _, _ -> nas.client() }.run("backfill", 7, now)

        assertFalse(outcome.success)
        assertTrue(profile.settings.otpNeeded)
        assertEquals(7, store.pendingDates().size)
        assertEquals(1, nas.logins.size)
    }

    @Test
    fun aSuccessfulSyncLoginClearsTheCodeFlagAndALaterFailureIsRecordedAgain() = runTest {
        store.recordSuccess("2026-11-10T06:00:00+00:00")
        store.recordError("2026-11-11T06:00:00+00:00", "Synology needs a one-time code for this account (error 403).")
        val profile = MemoryProfile(MemoryProfile().settings.copy(otpNeeded = true))
        val nas = FakeNas()

        val ok = HealthSync(FakeHealth(), profile, store) { _, _ -> nas.client() }.run("manual", null, now)
        assertTrue(ok.success, ok.message)
        assertFalse(profile.settings.otpNeeded)
        assertEquals("DID-PHONE", profile.settings.deviceId)
        assertNull(store.snapshot().lastError)
        assertNull(nasAlert(true, store.snapshot().lastError, profile.settings.otpNeeded))

        nas.login = """{"success":false,"error":{"code":400}}"""
        val later = HealthSync(FakeHealth(), profile, store) { _, _ -> nas.client() }
            .run("periodic", null, Instant.parse("2026-11-12T16:00:00Z"))
        assertFalse(later.success)
        assertEquals(
            "The NAS didn't accept the username or password.",
            nasAlert(true, store.snapshot().lastError, profile.settings.otpNeeded),
        )
    }

    @Test
    fun aListingThatThrowsBecomesAFallbackNotAFailure() = runTest {
        val session = object : NasUploadSession {
            override val deviceId: String? = null
            override suspend fun upload(file: NamedBytes) = UploadOneResult(file.fileName, success = true)
            override suspend fun listNames(): List<String> = throw uploadFailure(105, """{"error":{"code":105},"success":false}""")
            override suspend fun download(name: String): String = ""
            override suspend fun close() = Unit
        }
        val check = checkNasFolder(session)
        assertNull(check.names)
        assertTrue(check.note!!.startsWith("Could not list the NAS first, so no day was skipped:"))
        assertTrue(check.failure!!.contains("error 105"))
    }
}
