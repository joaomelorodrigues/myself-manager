package com.myselfmanager.app.sync

import com.myselfmanager.app.migration.LegacySyncWords
import com.myselfmanager.app.platform.isIos
import com.myselfmanager.app.server.OUT_OF_REACH

/** Health store named in [simpleMessage]: Health Connect on Android, Apple Health on iOS. */
private val HEALTH_STORE: String get() = if (isIos) "Apple Health" else "Health Connect"

/** Words of network and server errors: a line with one of them is not shown as it is. */
private val TECHNICAL_WORDS = listOf(
    "error", "exception", "json", "http", "host", "upload", "session", "token",
    "timeout", "timed out", "refused", "socket", "ssl", "certif",
)

private fun String.hasAny(words: List<String>): Boolean = words.any { contains(it, ignoreCase = true) }

/**
 * A line the app wrote for people (a full sentence with no network jargon), shown as it is. Old
 * Portuguese lines count too, and so do the lines older versions wrote about the NAS.
 */
private fun plainLine(raw: String, head: String): Boolean =
    LegacySyncWords.isPortuguese(head) ||
        (head.trimEnd().lastOrNull()?.let { it in ".…!?" } == true && !raw.hasAny(TECHNICAL_WORDS))

/** Short plain line for banners and a module's history. Technical text stays out of the screens. */
fun simpleMessage(raw: String?): String {
    if (raw.isNullOrBlank()) return "Nothing new."
    val head = raw
        .substringBefore(" Earlier attempt")
        .replace(Regex("\\(error \\d+\\)"), "")
        .replace(Regex("(?i)error \\d+"), "")
        .trim()
    return when {
        // The app's own progress lines ("Sending…") stay as they are.
        head.endsWith("…") -> head.take(180)
        head.hasAny(listOf("unreachable", "can't be reached")) -> OUT_OF_REACH
        head.hasAny(listOf("permission") + LegacySyncWords.permission) ->
            "Missing $HEALTH_STORE permission."
        head.hasAny(listOf("not installed", "not available", "isn't installed", "isn't available") + LegacySyncWords.notInstalled) ->
            "$HEALTH_STORE isn't available."
        head.contains("needs an update", true) ->
            "$HEALTH_STORE needs an update."
        // "Skipped 3 empty days." already says it plainly.
        head.contains("empty day", true) ->
            head.take(180)
        head.hasAny(listOf("history cleared") + LegacySyncWords.logCleared) ->
            "Sync history cleared."
        head.hasAny(listOf("Uploaded", "Workouts sent") + LegacySyncWords.finished) ->
            "Sync finished."
        head.hasAny(listOf("queued") + LegacySyncWords.queued) ->
            "Queued: it tries again when there's a connection."
        head.hasAny(listOf("Nothing to upload", "Nothing was uploaded", "Nothing new to send")) ->
            "Nothing new to send."
        head.contains("Sync finished", true) ->
            "Sync finished."
        plainLine(raw, head) -> head.take(180)
        else -> "Couldn't finish. Your data stays on the phone."
    }
}

/** [message] fit to keep in the sync log: no password, code or token in it, and not too long. */
fun redacted(message: String?): String {
    if (message.isNullOrBlank()) return "Unknown error"
    return message.replace(SECRETS, "$1=***").take(2000)
}

private val SECRETS = Regex("(?i)\\b(password|passwd|code|access_token|refresh_token|id_token)=[^&\\s]*")
