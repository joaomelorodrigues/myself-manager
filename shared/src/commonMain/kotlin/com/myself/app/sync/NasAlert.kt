package com.myself.app.sync

import com.myself.app.workout.simpleMessage

/**
 * A NAS problem the person has to act on (code, password, folder, address), in plain words.
 * Null when there is no NAS, nothing is wrong, or the NAS is only out of reach for now:
 * that one retries by itself and the data waits on the phone, so it is not worth a warning.
 */
fun nasAlert(configured: Boolean, lastError: String?, otpNeeded: Boolean): String? {
    if (!configured) return null
    if (otpNeeded) return simpleMessage("Synology needs a one-time code.")
    if (lastError.isNullOrBlank()) return null
    val plain = simpleMessage(lastError)
    val quiet = QUIET_RESULTS.map { shape(simpleMessage(it)) }
    return plain.takeUnless { text -> quiet.any { shape(text).contains(it, ignoreCase = true) } }
}

/**
 * Sync results that need nothing from the person: the NAS is out of reach for now, a sync
 * finished or had nothing new, empty days were skipped, the sign-in worked, or the files wait
 * in the queue. A last error whose plain line ([simpleMessage]) contains one of theirs is not
 * an alert, whatever words [simpleMessage] uses for them.
 */
private val QUIET_RESULTS = listOf(
    "NAS unreachable",
    "Uploaded",
    "Sync finished.",
    "Nothing to upload.",
    "Skipped 1 empty days.",
    "Connected",
    "queued",
)

/** The counts vary ("3 empty days"), so lines are compared with each number as `#`. */
private fun shape(line: String): String = line.replace(Regex("\\d+"), "#")

/** Notify once per new problem: a background run that fails the same way again stays quiet. */
fun shouldNotifyNas(before: String?, after: String?): Boolean = after != null && after != before
