package com.myself.app.sync

import com.myself.app.modules.keepsNasCopy
import com.myself.app.modules.modulesOn
import com.myself.app.modules.nasProblems
import com.myself.app.nas.simpleMessage
import com.myself.app.notify.NoticeChannel
import com.myself.app.notify.Notifier
import com.myself.app.notify.ReminderPrefs
import com.myself.app.platform.PlatformContext
import com.myself.app.server.OUT_OF_REACH
import com.myself.app.server.serverSettings
import com.myself.app.settings.nasSettings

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

/**
 * Each module's problem the person has to act on, by module id: only the modules that are on and
 * keep their data on the Myself Server ([serverAlert]) or a copy on the NAS ([nasAlert]), each with
 * its own server or NAS and its own problem.
 */
fun nasAlerts(context: PlatformContext): Map<String, String> {
    val problems = context.nasProblems()
    val servers = context.serverSettings()
    return context.modulesOn().mapNotNull { module ->
        val line = when {
            module.server != null -> serverAlert(servers.get(module.id).isSet, problems.of(module.id))
            context.keepsNasCopy(module) -> {
                val settings = context.nasSettings(module.id).get()
                nasAlert(settings.isComplete, problems.of(module.id), settings.otpNeeded)
            }
            else -> null
        }
        line?.let { module.id to it }
    }.toMap()
}

/**
 * A server problem the person has to act on (sign in again, what the server refused). Null when
 * there is no server, nothing is wrong, or it is only out of reach for now: what changed waits on
 * the phone and goes up by itself.
 */
fun serverAlert(configured: Boolean, problem: String?): String? =
    problem?.takeIf { configured && it.isNotBlank() && it != OUT_OF_REACH }

/**
 * Runs a sync ([run]), then tells each module's new problem in its own notification ("Workout:
 * the NAS needs you"), when that module's NAS alerts are on. A problem it already had stays quiet;
 * [canNotify] false (an iPhone locked during the run) tells nothing.
 */
suspend fun <T> withNasAlerts(context: PlatformContext, canNotify: () -> Boolean = { true }, run: suspend () -> T): T {
    val before = runCatching { nasAlerts(context) }.getOrDefault(emptyMap())
    val result = run()
    val after = runCatching { nasAlerts(context) }.getOrDefault(emptyMap())
    if (!canNotify()) return result
    context.modulesOn().forEach { module ->
        val line = after[module.id]
        if (shouldNotifyNas(before[module.id], line) && ReminderPrefs.nasEnabled(context, module.id)) {
            Notifier.show(
                context,
                nasAlertId(module.id),
                "${module.title}: ${if (module.server != null) "the server" else "the NAS"} needs you",
                "$line Open ${module.title}'s settings to fix it.",
                openWorkout = false,
                channel = NoticeChannel.NAS,
            )
        }
    }
    return result
}

/** Each module's NAS notification has its own id, so one does not replace another's. */
internal fun nasAlertId(moduleId: String): Int = NAS_ALERT_BASE + (moduleId.hashCode() and 0x3FF)

private const val NAS_ALERT_BASE = 24_000
