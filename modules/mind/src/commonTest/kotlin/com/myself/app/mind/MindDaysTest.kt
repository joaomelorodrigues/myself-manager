package com.myself.app.mind

import com.myself.app.sharelink.Entry
import kotlinx.datetime.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Mind's days as records on the Myself Server: one per Lisbon day, scores only, and back again. */
class MindDaysTest {
    private fun attempt(at: String, score: Double) = MindAttempt("nback", at, score, "N 2", 2)

    @Test
    fun aDayIsTheExercisesOfThatDayInLisbon() {
        // 23:30 UTC in summer is already the next day in Lisbon.
        val file = MindFile(attempts = listOf(attempt("2026-07-01T10:00:00Z", 1.0), attempt("2026-07-01T23:30:00Z", 2.0)))
        val days = file.dayEntries()
        assertEquals(listOf("2026-07-01", "2026-07-02"), days.map { it.id })
        assertTrue(days.all { it.collection == ENTRY_DAY })
    }

    @Test
    fun daysBroughtBackJoinThoseHereOnceEach() {
        val here = MindFile(attempts = listOf(attempt("2026-12-14T10:00:00Z", 3.0)))
        val back = MindFile(attempts = listOf(attempt("2026-12-13T10:00:00Z", 1.0), attempt("2026-12-14T10:00:00Z", 3.0))).dayEntries()
            .map { Entry(it.collection, it.id, it.data, seq = 1, deleted = false, by = "alex", at = "2026-12-14T10:00:00Z") }
        assertEquals(listOf(1.0, 3.0), here.withDays(back).attempts.map { it.score })
    }

    @Test
    fun theDaySentToTheServerHasScoresOnly() {
        val data = MindFile(
            attempts = listOf(MindAttempt("nback", "2026-11-11T10:00:00Z", 2.0, "N 2", 2)),
            notes = listOf(PrivateNote("1", "gratitude", "2026-11-11T10:00:00Z", "journal secret", 3, 4)),
            intentions = listOf(Intention("1", "if I get home then drink water", "2026-11-11")),
        )
        val body = data.dayEntry(LocalDate.parse("2026-11-11"))?.data.toString()
        assertTrue(body.contains("nback"))
        assertFalse(body.contains("secret"))
        assertFalse(body.contains("drink water"))
        assertNull(data.dayEntry(LocalDate.parse("2026-11-12")))
    }

    @Test
    fun aDaysFileOnTheNasByEitherNameIsItsEntry() {
        val text = """{"date":"2026-11-16","attempts":[{"exercise":"nback","at":"2026-11-16T10:00:00Z","score":2.0,"detail":"N 2","level":2}]}"""
        assertEquals(listOf("2026-11-16"), nasDay("mind_2026-11-16.json", text).map { it.id })
        assertEquals(listOf("2026-11-16"), nasDay("mente_2026-11-16.json", text).map { it.id })
        assertEquals(emptyList(), nasDay("summary.json", text))
        assertEquals(emptyList(), nasDay("mind_2026-11-17.json", """{"date":"2026-11-17","attempts":[]}"""))
    }
}
