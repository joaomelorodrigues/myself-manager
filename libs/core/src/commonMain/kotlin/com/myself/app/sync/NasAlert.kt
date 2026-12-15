package com.myself.app.sync

import com.myself.app.modules.modulesOn
import com.myself.app.modules.nasProblems
import com.myself.app.notify.NoticeChannel
import com.myself.app.notify.Notifier
import com.myself.app.notify.ReminderPrefs
import com.myself.app.platform.PlatformContext
import com.myself.app.server.OUT_OF_REACH
import com.myself.app.server.serverSettings

/** Notify once per new problem: a background run that fails the same way again stays quiet. */
fun shouldNotifyNas(before: String?, after: String?): Boolean = after != null && after != before

/**
 * Each module's problem the person has to act on, by module id: only the modules that are on and
 * keep their data on the Myself Server ([serverAlert]), each with its own server and its own problem.
 */
fun nasAlerts(context: PlatformContext): Map<String, String> {
    val problems = context.nasProblems()
    val servers = context.serverSettings()
    return context.modulesOn().filter { it.server != null }.mapNotNull { module ->
        serverAlert(servers.get(module.id).isSet, problems.of(module.id))?.let { module.id to it }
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
 * the server needs you"), when that module's alerts are on. A problem it already had stays quiet;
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
                "${module.title}: the server needs you",
                "$line Open ${module.title}'s settings to fix it.",
                openWorkout = false,
                channel = NoticeChannel.NAS,
            )
        }
    }
    return result
}

/** Each module's alert has its own notification id, so one does not replace another's. */
internal fun nasAlertId(moduleId: String): Int = NAS_ALERT_BASE + (moduleId.hashCode() and 0x3FF)

private const val NAS_ALERT_BASE = 24_000
