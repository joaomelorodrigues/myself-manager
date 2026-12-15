package com.myself.app.nas

import com.myself.app.migration.LegacySyncWords
import com.myself.app.platform.isIos

/** Health store named in [simpleMessage]: Health Connect on Android, Apple Health on iOS. */
private val HEALTH_STORE: String get() = if (isIos) "Apple Health" else "Health Connect"

/** Words of NAS and network errors: a line with one of them is not shown as it is. */
private val TECHNICAL_WORDS = listOf(
    "synology", "dsm", "error", "exception", "json", "http", "host", "upload", "session", "token",
    "timeout", "timed out", "refused", "socket", "ssl", "certif",
)

private fun String.hasAny(words: List<String>): Boolean = words.any { contains(it, ignoreCase = true) }

/**
 * A line the app wrote for people (a full sentence with no NAS or network jargon), shown as it is.
 * Old Portuguese lines count too.
 */
private fun plainLine(raw: String, head: String): Boolean =
    LegacySyncWords.isPortuguese(head) ||
        (head.trimEnd().lastOrNull()?.let { it in ".…!?" } == true && !raw.hasAny(TECHNICAL_WORDS))

/** Short plain line for banners. Technical NAS text stays out of the main screens. */
fun simpleMessage(raw: String?): String {
    if (raw.isNullOrBlank()) return "Nothing new."
    val head = raw
        .substringBefore(" DSM response:")
        .substringBefore(" Earlier attempt")
        .replace(Regex("\\(error \\d+\\)"), "")
        .replace(Regex("(?i)error \\d+"), "")
        .trim()
    return when {
        // The app's own progress lines ("Connected. …", "Talking to the NAS…") stay as they are.
        head.startsWith("Connected.") || head.endsWith("…") || head.contains("settings saved", true) ||
            LegacySyncWords.isProgressLine(head) ->
            head.take(180)
        head.hasAny(listOf("OpenVPN", "unreachable", "can't be reached") + LegacySyncWords.unreachable) ->
            "The NAS can't be reached. Your data stays on the phone."
        head.hasAny(listOf("revoked", "device token", "no longer recognises") + LegacySyncWords.revoked) ->
            "The NAS no longer recognises this phone. A new code is needed."
        head.hasAny(listOf("one-time", "authenticator code") + LegacySyncWords.oneTimeCode) ->
            "The NAS asked for the authenticator code."
        head.hasAny(listOf("password", "username") + LegacySyncWords.password) ->
            "The NAS didn't accept the username or password."
        head.hasAny(listOf("permission") + LegacySyncWords.permission) ->
            "Missing $HEALTH_STORE permission."
        head.hasAny(listOf("not installed", "not available", "isn't installed", "isn't available") + LegacySyncWords.notInstalled) ->
            "$HEALTH_STORE isn't available."
        head.contains("needs an update", true) ->
            "$HEALTH_STORE needs an update."
        head.hasAny(listOf("incomplete", "Save NAS", "isn't set up", "not set up") + LegacySyncWords.notSetUp) ->
            "The NAS isn't set up yet."
        // "Skipped 3 empty days." already says it plainly.
        head.contains("empty day", true) ->
            head.take(180)
        head.hasAny(listOf("history cleared") + LegacySyncWords.logCleared) ->
            "Sync history cleared."
        head.hasAny(listOf("Connected") + LegacySyncWords.connected) ->
            "Connected to the NAS."
        head.hasAny(listOf("Uploaded", "Workouts sent") + LegacySyncWords.finished) ->
            "Sync finished."
        head.hasAny(listOf("queued") + LegacySyncWords.queued) ->
            "Queued: it tries again when there's a connection."
        head.hasAny(listOf("Nothing to upload", "Nothing was uploaded", "Nothing new to send")) ->
            "Nothing new to send."
        head.contains("Sync finished", true) ->
            "Sync finished."
        head.contains("folder", true) ->
            "The NAS folder isn't valid. Check it in its settings, under NAS."
        head.hasAny(listOf("NAS URL", "NAS address")) ->
            if (head.contains("http")) "The NAS address must start with http:// or https://." else "The NAS address isn't valid."
        plainLine(raw, head) -> head.take(180)
        else -> "Couldn't finish. Your data stays on the phone."
    }
}
