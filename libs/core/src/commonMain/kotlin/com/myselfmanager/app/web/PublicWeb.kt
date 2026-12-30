package com.myselfmanager.app.web

import io.ktor.client.plugins.api.Send
import io.ktor.client.plugins.api.createClientPlugin
import kotlinx.io.IOException

/**
 * For the clients that open addresses other people wrote (a shared recipe's photo, a pasted link):
 * only the public web, each redirect included, never this phone or the network it is on.
 */
val PublicWebOnly = createClientPlugin("PublicWebOnly") {
    on(Send) { request ->
        val url = request.url
        if (url.protocol.name !in setOf("http", "https") || !isPublicHost(url.host)) throw NotPublic()
        proceed(request)
    }
}

/** The address is on this phone or its network. The message is for the person. */
class NotPublic : IOException("That address is on a private network.")

private val LOCAL_NAMES = setOf("localhost", "local", "internal", "lan", "home", "arpa")

/** One of the groups of an IPv4 address in any way systems read it: 127, 0x7f, 0177. */
private val NUMBER = Regex("""\d+|0x[0-9a-f]*""")

/** How the last part of a public name is written: plainly, or in the letters of another alphabet ("рф", "みんな"). */
private val PLAIN = Regex("[a-z0-9-]+")
private val VOWEL_SIGNS = setOf(CharCategory.NON_SPACING_MARK, CharCategory.COMBINING_SPACING_MARK)
private fun isForeign(part: String) = part.all { (it.isLetter() || it.category in VOWEL_SIGNS) && (it in '\u0370'..'\u10ff' || it in '\u3041'..'\u9fff' || it in '\uac00'..'\ud7a3') }

/**
 * [host] is a name or an address of the public internet.
 * shortcut: a public name that resolves to a private address passes; check the resolved address
 * (OkHttp's Dns) if the phone ever shows someone else what it fetched.
 */
internal fun isPublicHost(host: String): Boolean {
    val name = host.lowercase().removePrefix("[").removeSuffix("]").removeSuffix(".")
    // IPv6: the public ones are 2000::/3.
    if (':' in name) return Regex("[23][0-9a-f]{3}:.*").matches(name)
    val parts = name.split('.')
    // "%31", "１" and "。" are other ways to write "1" and "." that end up in the same place.
    if (!PLAIN.matches(parts.last()) && !isForeign(parts.last())) return false
    if (!NUMBER.matches(parts.last())) return parts.size > 1 && parts.last() !in LOCAL_NAMES
    // Only the plain form of an IPv4 address: "127.1" and "2130706433" are ways round the check.
    val ip = parts.map { part -> part.toIntOrNull()?.takeIf { it in 0..255 && it.toString() == part } ?: return false }
    if (ip.size != 4) return false
    val (a, b) = ip
    return !(a == 0 || a == 10 || a == 127 || a >= 224 || (a == 100 && b in 64..127) || (a == 169 && b == 254) || (a == 172 && b in 16..31) || (a == 192 && b == 168))
}
