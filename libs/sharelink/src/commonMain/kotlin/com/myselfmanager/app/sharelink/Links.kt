package com.myselfmanager.app.sharelink

/** The app's own address scheme: invites (`myselfmanager://join?…`) and the sign-in's way back (`myselfmanager://auth/callback`). */
const val APP_SCHEME = "myselfmanager"

/** Where the identity provider sends the browser back after signing in. */
const val AUTH_REDIRECT = "$APP_SCHEME://auth/callback"

/** An invite as the app opens it: the server it is on and its code. */
data class JoinLink(val server: String, val code: String)

/** `myselfmanager://join?server=https%3A%2F%2Fapi.example.com&code=…` */
fun joinAppLink(server: String, code: String): String =
    "$APP_SCHEME://join?server=${percentEncode(server.trimEnd('/'))}&code=${percentEncode(code)}"

/**
 * An invite from what the person has: the app link, the page's link (`https://…/join/<code>`), or
 * text that holds either (a message pasted whole). Null when there is none.
 */
fun parseJoinLink(text: String): JoinLink? {
    val app = Regex("""$APP_SCHEME://join\?\S+""").find(text)?.value
    if (app != null) {
        val query = app.substringAfter('?').split('&').associate {
            percentDecode(it.substringBefore('=')) to percentDecode(it.substringAfter('=', ""))
        }
        val server = query["server"]?.takeIf { it.startsWith("http://") || it.startsWith("https://") }
        val code = query["code"]?.takeIf { it.isNotBlank() }
        if (server != null && code != null) return JoinLink(server.trimEnd('/'), code)
    }
    val page = Regex("""(https?://[^\s/]+(?:/[^\s]*?)?)/join/([A-Za-z0-9_-]+)""").find(text) ?: return null
    return JoinLink(page.groupValues[1].trimEnd('/'), page.groupValues[2])
}

private const val UNRESERVED = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-._~"

internal fun percentEncode(value: String): String = buildString {
    value.encodeToByteArray().forEach { byte ->
        val c = byte.toInt().toChar()
        if (byte >= 0 && c in UNRESERVED) {
            append(c)
        } else {
            append('%')
            append(HEX[(byte.toInt() shr 4) and 0xF])
            append(HEX[byte.toInt() and 0xF])
        }
    }
}

internal fun percentDecode(value: String): String {
    val bytes = ArrayList<Byte>(value.length)
    var i = 0
    while (i < value.length) {
        val c = value[i]
        if (c == '%' && i + 2 < value.length) {
            val hex = value.substring(i + 1, i + 3).toIntOrNull(16)
            if (hex != null) {
                bytes.add(hex.toByte())
                i += 3
                continue
            }
        }
        if (c == '+') bytes.add(' '.code.toByte()) else c.toString().encodeToByteArray().forEach(bytes::add)
        i++
    }
    return bytes.toByteArray().decodeToString()
}

private const val HEX = "0123456789ABCDEF"
