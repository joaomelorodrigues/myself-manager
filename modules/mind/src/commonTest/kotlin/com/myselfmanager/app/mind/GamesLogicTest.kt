package com.myselfmanager.app.mind

import com.myselfmanager.app.platform.exists
import com.myselfmanager.app.platform.readText
import com.myselfmanager.app.platform.writeText
import com.myselfmanager.app.testing.restoreFileSystem
import com.myselfmanager.app.testing.useFakeFileSystem
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.random.Random
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GamesLogicTest {
    @AfterTest
    fun tearDown() = restoreFileSystem()

    // --- Colour ------------------------------------------------------------------------------

    @Test
    fun ciede2000MatchesSharmasReferencePairs() {
        // Sharma, Wu and Dalal (2005), test data pairs 1, 7, 17 and 25.
        assertEquals(2.0425, deltaE00(Lab(50.0, 2.6772, -79.7751), Lab(50.0, 0.0, -82.7485)), 1e-4)
        assertEquals(2.3669, deltaE00(Lab(50.0, 0.0, 0.0), Lab(50.0, -1.0, 2.0)), 1e-4)
        assertEquals(27.1492, deltaE00(Lab(50.0, 2.5, 0.0), Lab(73.0, 25.0, -18.0)), 1e-4)
        assertEquals(1.2644, deltaE00(Lab(60.2574, -34.0099, 36.2677), Lab(60.4626, -34.1751, 39.4387)), 1e-4)
        assertEquals(0.0, deltaE00(Lab(40.0, 10.0, -5.0), Lab(40.0, 10.0, -5.0)), 1e-9)
    }

    @Test
    fun hsvConvertsToLabAtTheEnds() {
        val white = Hsv(0f, 0f, 1f).toLab()
        assertEquals(100.0, white.l, 0.01)
        assertEquals(0.0, white.a, 0.01)
        assertEquals(0.0, white.b, 0.01)
        assertEquals(0.0, Hsv(200f, 0.5f, 0f).toLab().l, 0.01)
        // sRGB red is about L 53.2, a 80.1, b 67.2.
        val red = Hsv(0f, 1f, 1f).toLab()
        assertEquals(53.24, red.l, 0.05)
        assertEquals(80.09, red.a, 0.05)
        assertEquals(67.20, red.b, 0.05)
    }

    @Test
    fun colourAccuracyLosesFourPointsPerDeltaE() {
        val target = Hsv(210f, 0.6f, 0.8f)
        assertEquals(100, colourAccuracy(target, target))
        val near = Hsv(214f, 0.6f, 0.8f)
        val expected = (100 - 4 * deltaE(target, near)).let { kotlin.math.round(it).toInt() }
        assertEquals(expected, colourAccuracy(target, near))
        assertEquals(0, colourAccuracy(target, Hsv(30f, 0.9f, 0.3f)))
    }

    // --- Verdicts ----------------------------------------------------------------------------

    @Test
    fun accuracyVerdictsFollowTheThresholds() {
        val cases = listOf(
            100 to "Bullseye.", 97 to "Bullseye.", 96 to "Surgical.", 90 to "Surgical.",
            89 to "Eagle eye.", 80 to "Eagle eye.", 79 to "Very close.", 65 to "Very close.",
            64 to "Almost.", 50 to "Almost.", 49 to "Off target.", 25 to "Off target.",
            24 to "Miles off.", 0 to "Miles off.",
        )
        cases.forEach { (accuracy, text) -> assertEquals(text, accuracyVerdict(accuracy).text, "accuracy $accuracy") }
        assertEquals(Tone.TOP, accuracyVerdict(92).tone)
        assertEquals(Tone.GOOD, accuracyVerdict(85).tone)
        assertEquals(Tone.OK, accuracyVerdict(55).tone)
        assertEquals(Tone.MISS, accuracyVerdict(30).tone)
    }

    @Test
    fun hitVerdictsRewardStreaksAndSpeed() {
        assertEquals("Unstoppable.", hitVerdict(0.1f, 5, 4).text)
        assertEquals("Unstoppable.", hitVerdict(null, 10, 9).text)
        assertEquals("Lightning.", hitVerdict(0.8f, 2, 1).text)
        assertEquals(Tone.GOOD, hitVerdict(0.3f, 2, 1).tone)
        val words = (0 until 4).map { hitVerdict(null, 1, it).text }.toSet()
        assertEquals(4, words.size)
        assertEquals("So close.", missVerdict(Miss.CLOSE).text)
        assertEquals("Time's up.", missVerdict(Miss.TIMEOUT).text)
        assertTrue(Miss.entries.all { missVerdict(it).tone == Tone.MISS })
    }

    // --- Points, streak, level, lives -----------------------------------------------------------

    @Test
    fun streakBonusAddsTenPercentPerHitUpToHalf() {
        assertEquals(100, streakBonus(100, 0))
        assertEquals(130, streakBonus(100, 3))
        assertEquals(150, streakBonus(100, 5))
        assertEquals(150, streakBonus(100, 12))
    }

    @Test
    fun hitsBuildTheStreakAndAMissCostsALife() {
        var run = newRun(game("game-odd-one-out"))
        assertEquals(3, run.lives)
        run = run.record(20, good = true)
        run = run.record(20, good = true)
        run = run.record(20, good = true)
        assertEquals(3, run.streak)
        assertEquals(4, run.level)
        assertEquals(20 + 22 + 24, run.points)
        run = run.record(0, good = false, levelUp = false)
        assertEquals(0, run.streak)
        assertEquals(3, run.bestStreak)
        assertEquals(2, run.lives)
        assertEquals(4, run.level)
        assertFalse(run.over)
        run = run.record(0, good = false, levelUp = false)
        assertTrue(run.lastLife)
        run = run.record(0, good = false, levelUp = false)
        assertEquals(0, run.lives)
        assertTrue(run.over)
        assertEquals(3, run.hits)
        assertEquals(6, run.played)
    }

    @Test
    fun accuracyRoundsKeepTheStreakFromEightyAndEndAfterTheLastRound() {
        var run = newRun(game("game-tone"))
        assertEquals(null, run.lives)
        run = run.recordAccuracy(92)
        run = run.recordAccuracy(85)
        assertEquals(2, run.streak)
        assertEquals(92 + 93, run.points)
        run = run.recordAccuracy(70)
        assertEquals(0, run.streak)
        assertEquals(92 + 93 + 70, run.points)
        run = run.recordAccuracy(100).recordAccuracy(40)
        assertTrue(run.over)
        assertEquals(5, run.level)
        val outcome = run.outcome("game-tone", scoredByAccuracy = true)
        assertEquals((92 + 85 + 70 + 100 + 40) / 5, outcome.accuracy)
        assertEquals(5, outcome.level)
        assertEquals(2, outcome.bestStreak)
    }

    @Test
    fun bestsKeepTheHighestOfEachAndCountPlays() {
        val first = GameOutcome("game-echo", 120, 3, 4, 6, 3, null)
        val one = null.updatedWith(first)
        assertEquals(GameBest(120, 3, 4, 1), one)
        val two = one.updatedWith(GameOutcome("game-echo", 90, 5, 3, 5, 2, null))
        assertEquals(GameBest(120, 5, 4, 2), two)
    }

    @Test
    fun recordLabelNamesFirstAndBeatenRecordsOnly() {
        assertEquals("First record!", recordLabel(null, 10))
        assertNull(recordLabel(null, 0))
        assertEquals("New record!", recordLabel(GameBest(100, 2, 3, 4), 101))
        assertNull(recordLabel(GameBest(100, 2, 3, 4), 100))
        assertNull(recordLabel(GameBest(100, 2, 3, 4), 60))
    }

    @Test
    fun detailAndTitlesReadWell() {
        val outcome = GameOutcome("game-odd-one-out", 1240, 6, 7, 9, 6, null)
        assertEquals("1,240 points · streak 6 · level 7", gameDetail(outcome))
        assertEquals("1 point · streak 1 · level 1 · 88%", gameDetail(GameOutcome("game-tone", 1, 1, 1, 1, 1, 88)))
        assertEquals("Good game.", resultsTitle(outcome))
        assertEquals("Good warm-up.", resultsTitle(outcome.copy(level = 2)))
        assertEquals("What a run.", resultsTitle(outcome.copy(level = 12)))
        assertEquals("Watchmaker's precision.", resultsTitle(GameOutcome("game-tone", 460, 5, 5, 5, 5, 92)))
        assertEquals("Nice aim.", resultsTitle(GameOutcome("game-tone", 400, 3, 5, 5, 3, 80)))
        assertEquals("More tomorrow.", resultsTitle(GameOutcome("game-tone", 100, 0, 5, 5, 0, 20)))
        assertEquals("1,234,567", formatPoints(1234567))
        assertEquals("0", formatPoints(0))
        assertEquals("999", formatPoints(999))
        assertEquals("-1,000", formatPoints(-1000))
    }

    // --- Levels ----------------------------------------------------------------------------------

    @Test
    fun toneGetsHarderWithEachRound() {
        assertEquals(listOf(Dial.HUE), toneDials(1))
        assertEquals(listOf(Dial.HUE, Dial.SAT), toneDials(3))
        assertEquals(listOf(Dial.HUE, Dial.SAT, Dial.VAL), toneDials(5))
        assertTrue((1..4).all { toneMemorizeMs(it) >= toneMemorizeMs(it + 1) })
        repeat(30) { seed ->
            val round = toneRound(1, Random(seed))
            assertEquals(round.target.s, round.start.s)
            assertEquals(round.target.v, round.start.v)
            val hueGap = abs(round.target.h - round.start.h).let { minOf(it, 360f - it) }
            assertTrue(hueGap >= 59.9f, "seed $seed gap $hueGap")
            assertTrue(round.target.h in 0f..360f && round.target.s in 0.45f..0.9f && round.target.v in 0.55f..0.95f)
        }
        assertEquals(toneRound(4, Random(9)), toneRound(4, Random(9)))
    }

    @Test
    fun oddOneOutGrowsTheGridAndShrinksTheDifference() {
        assertEquals(listOf(3, 3, 4, 4, 4, 5, 5, 5, 5, 6), (1..10).map { oddOneOutSide(it) })
        assertTrue((1..20).zipWithNext().all { (a, b) -> oddOneOutTarget(a) >= oddOneOutTarget(b) })
        assertEquals(22.0, oddOneOutTarget(1), 1e-9)
        assertEquals(1.5, oddOneOutTarget(40), 1e-9)
        for (level in 1..14) {
            repeat(6) { seed ->
                val board = oddOneOutBoard(level, Random(level * 100 + seed))
                assertTrue(board.oddIndex in 0 until board.side * board.side)
                assertTrue(abs(board.deltaE - oddOneOutTarget(level)) < 0.15, "level $level seed $seed ΔE ${board.deltaE}")
                assertEquals(board.deltaE, deltaE(board.base, board.odd), 1e-9)
            }
        }
        assertEquals(oddOneOutBoard(6, Random(3)), oddOneOutBoard(6, Random(3)))
        assertEquals(10 + 5 * 3 + 10, oddOneOutPoints(3, 1f))
        assertEquals(10 + 5 * 3, oddOneOutPoints(3, 0f))
    }

    @Test
    fun rainRoundsCountRightAndGetBusier() {
        assertEquals(4..7, rainCountRange(1))
        assertTrue((1..12).zipWithNext().all { (a, b) -> rainIntervalMs(a) >= rainIntervalMs(b) })
        assertEquals(150L, rainIntervalMs(30))
        assertEquals(0, rainDecoys(3))
        assertEquals(1, rainDecoys(4))
        assertEquals(6, rainDecoys(20))
        assertEquals(listOf(3, 3, 2, 2, 2, 1), (1..6).map { rainGap(it) })
        for (level in 1..12) {
            repeat(5) { seed ->
                val round = rainRound(level, Random(seed))
                assertTrue(round.answer in rainCountRange(level))
                assertEquals(round.answer + rainDecoys(level), round.drops.size)
                assertEquals(round.answer, round.drops.count { it.counted })
                assertTrue(round.drops.first().counted)
                assertTrue(round.drops.all { it.x in 0f..1f && it.y in 0f..1f })
                assertTrue(round.answer in round.options)
                assertEquals(4, round.options.toSet().size)
                assertTrue(round.options.all { it >= 1 })
                assertTrue(round.options.zipWithNext().all { (a, b) -> b - a == rainGap(level) })
            }
        }
    }

    @Test
    fun rainOptionsStayPositiveAndMoveAround() {
        assertEquals(listOf(1, 4, 7, 10), rainOptions(1, 3, Random(1)))
        val places = (0 until 40).map { seed -> rainOptions(12, 2, Random(seed)).indexOf(12) }.toSet()
        assertEquals(setOf(0, 1, 2, 3), places)
    }

    @Test
    fun scatterKeepsDotsApart() {
        val spots = scatter(14, 0.12f, Random(4))
        assertEquals(14, spots.size)
        spots.forEachIndexed { i, a ->
            spots.drop(i + 1).forEach { b -> assertTrue(hypot((a.first - b.first).toDouble(), (a.second - b.second).toDouble()) >= 0.12 - 1e-6) }
        }
        assertEquals(36, scatter(36, 0.3f, Random(1)).size)
    }

    @Test
    fun echoChainsGrowAndNeverRepeatAKeyBackToBack() {
        assertEquals(listOf(4, 4, 4, 6, 6, 6, 6, 9), (1..8).map { echoPads(it) })
        assertEquals(3, echoLength(1))
        assertTrue((1..15).zipWithNext().all { (a, b) -> echoOnMs(a) >= echoOnMs(b) && echoGapMs(a) >= echoGapMs(b) })
        repeat(20) { seed ->
            val chain = echoChain(9, 4, Random(seed))
            assertEquals(9, chain.size)
            assertTrue(chain.all { it in 0 until 4 })
            assertTrue(chain.zipWithNext().none { (a, b) -> a == b })
        }
        assertEquals(70, echoPoints(7))
    }

    @Test
    fun clockHandMeasuresTiltModuloHalfATurn() {
        assertEquals(20f, angleOff(10f, 170f), 1e-4f)
        assertEquals(90f, angleOff(0f, 90f), 1e-4f)
        assertEquals(0f, angleOff(5f, 185f), 1e-4f)
        assertEquals(15f, angleOff(175f, 10f), 1e-4f)
        assertEquals(100, angleAccuracy(0f))
        assertEquals(80, angleAccuracy(5f))
        assertEquals(0, angleAccuracy(40f))
        assertEquals(0f, dragAngle(1f, 0f), 1e-3f)
        assertEquals(90f, dragAngle(0f, -1f), 1e-3f)
        assertEquals(45f, dragAngle(1f, -1f), 1e-3f)
        assertEquals(135f, dragAngle(-1f, -1f), 1e-3f)
        assertEquals(45f, dragAngle(-1f, 1f), 1e-3f)
    }

    @Test
    fun clockHandRoundsDropTheHelpAsTheyGo() {
        repeat(30) { seed ->
            val easy = clockHandRound(1, Random(seed))
            assertTrue(easy.guides)
            assertEquals(0f, easy.frameTilt)
            assertTrue(angleOff(easy.start, easy.target) >= 30f)
            val hard = clockHandRound(5, Random(seed))
            assertFalse(hard.guides)
            assertTrue(abs(hard.frameTilt) in 8f..20f)
            assertTrue(angleOff(hard.target, 0f) >= 6f && angleOff(hard.target, 90f) >= 6f)
            assertTrue(hard.target in 0f..180f)
        }
        assertTrue((1..4).all { clockHandMemorizeMs(it) >= clockHandMemorizeMs(it + 1) })
    }

    // --- Sound -----------------------------------------------------------------------------------

    @Test
    fun synthesisedSoundsAreShortQuietAndClickFree() {
        Blip.entries.forEach { blip ->
            val notes = blipNotes(blip)
            val clip = synthesize(notes, 22050, volume = 0.16f)
            assertEquals(notes.sumOf { it.ms * 22050 / 1000 }, clip.size)
            assertTrue(clip.size < 22050, "$blip under a second")
            assertTrue(clip.all { abs(it) <= 0.16f + 1e-6f })
            assertTrue(abs(clip.first()) < 1e-3f && abs(clip.last()) < 1e-3f)
        }
        assertEquals(synthesize(padNotes(2)).size, synthesize(padNotes(11)).size)
    }

    // --- Storage and navigation ------------------------------------------------------------------

    @Test
    fun gameBestsRoundTripAndOldFilesStillRead() {
        val root = useFakeFileSystem()
        val store = MindStore(root)
        val data = MindFile(
            attempts = listOf(MindAttempt("game-echo", "2026-11-12T10:00:00Z", 120.0, "120 points · streak 3 · level 4", 4)),
            games = mapOf("game-echo" to GameBest(120, 3, 4, 1)),
        )
        store.write(data)
        assertEquals(data, store.read())
        assertTrue((root / "mind" / "history.json").readText().contains("\"games\""))
        assertFalse((root / "mind" / "history.json.tmp").exists())
        // A file from before the games has no "games" key.
        (root / "mind" / "history.json").writeText("{\"attempts\":[],\"places\":[\"front door\"]}")
        assertEquals(MindFile(places = listOf("front door")), store.read())
    }

    @Test
    fun theDayUploadKeepsItsShapeWithGames() {
        val data = MindFile(
            attempts = listOf(MindAttempt("game-tone", "2026-11-12T10:00:00Z", 431.0, "431 points · streak 3 · level 5 · 86%", 5)),
            games = mapOf("game-tone" to GameBest(431, 3, 5, 1)),
        )
        val body = data.dayEntry(kotlinx.datetime.LocalDate(2026, 11, 12))?.data.toString()
        assertEquals(
            "{\"date\":\"2026-11-12\",\"attempts\":[{\"exercise\":\"game-tone\",\"at\":\"2026-11-12T10:00:00Z\",\"score\":431.0,\"detail\":\"431 points · streak 3 · level 5 · 86%\",\"level\":5}]}",
            body,
        )
    }

    @Test
    fun backDuringAGameAsksAndOtherwiseReturnsToTheList() {
        val playing = MindPlace("game", exerciseId = "game-echo", engaged = true)
        assertEquals(MindBack.Update(playing.copy(confirmLeave = true)), mindBack(playing))
        val idle = MindPlace("game", exerciseId = "game-echo", engaged = false)
        val back = mindBack(idle) as MindBack.Update
        assertEquals("hub", back.place.page)
        assertNull(back.place.exerciseId)
        assertTrue(isGame("game-echo"))
        assertFalse(isGame("nback"))
        assertFalse(isGame(null))
        assertEquals(5, GAMES.size)
        assertEquals(GAMES.size, GAMES.map { it.id }.toSet().size)
    }
}
