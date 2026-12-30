package com.myselfmanager.app.meals

import com.myselfmanager.app.platform.PlatformContext
import com.myselfmanager.app.platform.pad2
import com.myselfmanager.app.platform.playPcm
import com.myselfmanager.app.platform.vibrate
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * Cooking: the times written in a recipe's steps ("bake for 25–30 minutes", "deixe cozer 1 hora")
 * become timers a tap starts. They count down while the app is open, and ring with a beep and a
 * buzz when they end.
 */

/** A time written in a step: how long (the shorter end of "25–30 minutes"), as the step says it, and where. */
data class StepTime(val seconds: Int, val label: String, val range: IntRange)

private const val AMOUNT = """\d+(?:[.,]\d+)?|½|¼|¾|a half|an?|one|two|three|four|five|ten|fifteen|twenty|thirty|forty|forty-five|sixty|um|uma|dois|duas|três|tres|cinco|dez|quinze|vinte|trinta"""

private val TIME_IN_TEXT = Regex(
    """(?<![\w.,])($AMOUNT)(?:\s*(?:-|–|to|a|ou|or)\s*($AMOUNT))?\s*""" +
        """(hours?|hrs?|h|minutes?|mins?|seconds?|secs?|horas?|minutos?|segundos?)(?![a-zA-Zà-ú])""",
    RegexOption.IGNORE_CASE,
)

private val WORD_NUMBERS = mapOf(
    "a" to 1.0, "an" to 1.0, "one" to 1.0, "two" to 2.0, "three" to 3.0, "four" to 4.0, "five" to 5.0, "ten" to 10.0,
    "fifteen" to 15.0, "twenty" to 20.0, "thirty" to 30.0, "forty" to 40.0, "forty-five" to 45.0, "sixty" to 60.0,
    "a half" to 0.5, "½" to 0.5, "¼" to 0.25, "¾" to 0.75,
    "um" to 1.0, "uma" to 1.0, "dois" to 2.0, "duas" to 2.0, "três" to 3.0, "tres" to 3.0, "cinco" to 5.0,
    "dez" to 10.0, "quinze" to 15.0, "vinte" to 20.0, "trinta" to 30.0,
)

/** Every time written in [text], in order. "1 hour 30 minutes" is two of them; [durationMinutes] adds them up. */
fun durationsIn(text: String): List<StepTime> = TIME_IN_TEXT.findAll(text).mapNotNull { match ->
    val amount = amountOf(match.groupValues[1]) ?: return@mapNotNull null
    val unit = match.groupValues[3].lowercase()
    val perUnit = when {
        unit.startsWith("h") -> 3600
        unit.startsWith("s") -> 1
        else -> 60
    }
    val seconds = (amount * perUnit).roundToInt()
    if (seconds <= 0 || seconds > 24 * 3600) return@mapNotNull null
    StepTime(seconds, timerText(seconds), match.range)
}.toList()

private fun amountOf(text: String): Double? = WORD_NUMBERS[text.lowercase()] ?: text.replace(',', '.').toDoubleOrNull()

/** "25 min", "1 h 30 min", "45 s". */
fun timerText(seconds: Int): String {
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    val rest = seconds % 60
    return listOfNotNull(
        hours.takeIf { it > 0 }?.let { "$it h" },
        minutes.takeIf { it > 0 }?.let { "$it min" },
        rest.takeIf { it > 0 }?.let { "$it s" },
    ).joinToString(" ").ifEmpty { "0 s" }
}

/** A clock for what is left: "4:05", "1:02:30". */
fun countdownText(seconds: Long): String {
    val left = seconds.coerceAtLeast(0)
    val hours = left / 3600
    val minutes = (left % 3600) / 60
    val rest = left % 60
    return if (hours > 0) "$hours:${pad2(minutes)}:${pad2(rest)}" else "$minutes:${pad2(rest)}"
}

/** A timer running: what it is for ("Step 3 · 25 min"), and when it ends (epoch millis). */
data class CookTimer(val id: String, val label: String, val endsAt: Long, val seconds: Int)

/** Three short beeps and a buzz: a timer has ended. */
fun ringTimer(context: PlatformContext) {
    context.vibrate(600)
    playPcm(context, BEEPS, SAMPLE_RATE)
}

private const val SAMPLE_RATE = 22_050

private val BEEPS: FloatArray by lazy {
    val beep = (SAMPLE_RATE * 0.18).toInt()
    val gap = (SAMPLE_RATE * 0.12).toInt()
    FloatArray((beep + gap) * 3) { index ->
        val at = index % (beep + gap)
        if (at >= beep) {
            0f
        } else {
            // A soft start and end, so the beep does not click.
            val edge = minOf(at, beep - at).coerceAtMost(400) / 400f
            (sin(2 * PI * 880 * at / SAMPLE_RATE) * 0.6 * edge).toFloat()
        }
    }
}
