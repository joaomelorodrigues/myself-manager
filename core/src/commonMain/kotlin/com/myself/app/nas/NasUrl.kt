package com.myself.app.nas

/**
 * Trims the NAS address the person typed and checks it the way the Android app always
 * did with `java.net.URI`: http or https, and a host. A trailing `/` or `/webapi` is
 * dropped. The scheme may be typed in any case ("Https://", which phone keyboards
 * produce by capitalising the first letter) and comes back in lowercase.
 */
fun normalizeNasBaseUrl(raw: String): String {
    val trimmed = lowercaseScheme(raw.trim()).removeSuffix("/")
    val withoutApi = if (trimmed.endsWith("/webapi")) trimmed.removeSuffix("/webapi") else trimmed
    val parts = parseNasUrl(withoutApi) ?: throw IllegalArgumentException("NAS URL is not valid.")
    if (parts.scheme != "http" && parts.scheme != "https") {
        throw IllegalArgumentException("NAS URL must start with http:// or https://.")
    }
    if (parts.host.isNullOrBlank()) {
        throw IllegalArgumentException("NAS URL needs a host.")
    }
    return withoutApi
}

/** Host of the NAS address. An IPv6 literal keeps its brackets, as `URI.getHost` did. */
fun nasHost(baseUrl: String): String =
    parseNasUrl(normalizeNasBaseUrl(baseUrl))?.host ?: throw IllegalArgumentException("NAS URL needs a host.")

/** Case-insensitive host match that ignores IPv6 brackets. */
internal fun sameNasHost(left: String, right: String): Boolean =
    left.removePrefix("[").removeSuffix("]").equals(right.removePrefix("[").removeSuffix("]"), ignoreCase = true)

/**
 * "Https :// nas" → "https://nas": the scheme before `://` in lowercase, without the
 * spaces a keyboard may leave around `://`. Anything else (no `://`, or text before it
 * that is not a scheme) is returned as it was, for [parseNasUrl] to judge.
 */
private fun lowercaseScheme(text: String): String {
    val separator = text.indexOf("://")
    if (separator <= 0) return text
    val scheme = text.substring(0, separator).trimEnd()
    if (scheme.isEmpty() || !scheme[0].isAsciiLetter() || scheme.any { !(it.isAsciiLetterOrDigit() || it in "+-.") }) return text
    return scheme.lowercase() + "://" + text.substring(separator + 3).trimStart()
}

private class NasUrlParts(val scheme: String?, val host: String?)

/**
 * Scheme and host read with the rules of `java.net.URI` (RFC 2396), so addresses that
 * were accepted or refused before still are. Null means URI would have thrown; a null
 * host means URI parsed the text but found no server host (an opaque or registry-based
 * address such as `http:nas` or `http://my_nas`).
 */
private fun parseNasUrl(text: String): NasUrlParts? {
    for ((index, c) in text.withIndex()) {
        if (c.isWhitespace() || c.isISOControl() || c in ILLEGAL) return null
        if (c == '%' && !(index + 2 < text.length && text[index + 1].isHex() && text[index + 2].isHex())) return null
    }
    val stop = text.indexOfFirst { it == '/' || it == '?' || it == '#' }.let { if (it < 0) text.length else it }
    val colon = text.indexOf(':')
    if (colon < 0 || colon >= stop) {
        return if (text.any { it == '[' || it == ']' }) null else NasUrlParts(null, null)
    }
    if (colon == 0) return null
    val scheme = text.substring(0, colon)
    if (!scheme[0].isAsciiLetter() || scheme.any { !(it.isAsciiLetter() || it.isAsciiDigit() || it in "+-.") }) return null
    val rest = text.substring(colon + 1)
    if (rest.isEmpty()) return null
    if (!rest.startsWith("//")) {
        return if (rest.any { it == '[' || it == ']' }) null else NasUrlParts(scheme, null)
    }
    val afterSlashes = rest.substring(2)
    val end = afterSlashes.indexOfFirst { it == '/' || it == '?' || it == '#' }
        .let { if (it < 0) afterSlashes.length else it }
    if (afterSlashes.substring(end).any { it == '[' || it == ']' }) return null
    val authority = afterSlashes.substring(0, end)
    if (authority.isEmpty()) {
        return if (end < afterSlashes.length) NasUrlParts(scheme, null) else null
    }
    val host = serverHost(authority)
    if (host == null && authority.any { it == '[' || it == ']' }) return null
    return NasUrlParts(scheme, host)
}

/** `[userinfo@]host[:port]`, or null when this is not a server-based authority. */
private fun serverHost(authority: String): String? {
    val at = authority.indexOf('@')
    val userInfo = if (at >= 0) authority.substring(0, at) else ""
    if (userInfo.any { !(it.isUnreserved() || it == '%' || it in ";:&=+$,") }) return null
    val hostAndPort = authority.substring(at + 1)
    val host: String
    val portPart: String?
    if (hostAndPort.startsWith("[")) {
        val close = hostAndPort.indexOf(']')
        if (close < 0) return null
        val literal = hostAndPort.substring(1, close)
        if (literal.isEmpty() || ':' !in literal || literal.any { !(it.isHex() || it == ':' || it == '.') }) return null
        host = hostAndPort.substring(0, close + 1)
        val after = hostAndPort.substring(close + 1)
        portPart = when {
            after.isEmpty() -> null
            after.startsWith(":") -> after.substring(1)
            else -> return null
        }
    } else {
        val portColon = hostAndPort.indexOf(':')
        host = if (portColon >= 0) hostAndPort.substring(0, portColon) else hostAndPort
        portPart = if (portColon >= 0) hostAndPort.substring(portColon + 1) else null
        if (!isIpv4(host) && !isHostname(host)) return null
    }
    if (portPart != null && portPart.isNotEmpty()) {
        if (portPart.any { !it.isAsciiDigit() } || portPart.toIntOrNull() == null) return null
    }
    return host
}

private fun isIpv4(host: String): Boolean {
    val parts = host.split('.')
    if (parts.size != 4) return false
    return parts.all { part -> part.isNotEmpty() && part.all { it.isAsciiDigit() } && (part.toIntOrNull() ?: 256) <= 255 }
}

/**
 * RFC 2396 hostname: labels of letters, digits and inner dashes, an optional trailing
 * dot, and (when there is more than one label) a last label that starts with a letter.
 */
private fun isHostname(host: String): Boolean {
    if (host.isEmpty() || host.startsWith(".")) return false
    val labels = host.removeSuffix(".").split('.')
    for (label in labels) {
        if (label.isEmpty()) return false
        if (!label.first().isAsciiLetterOrDigit() || label.last() == '-') return false
        if (label.any { !(it.isAsciiLetterOrDigit() || it == '-') }) return false
    }
    return labels.size == 1 || labels.last().first().isAsciiLetter()
}

private const val ILLEGAL = "\"<>\\^`{|}"

private fun Char.isHex(): Boolean = this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'
private fun Char.isAsciiLetter(): Boolean = this in 'a'..'z' || this in 'A'..'Z'
private fun Char.isAsciiDigit(): Boolean = this in '0'..'9'
private fun Char.isAsciiLetterOrDigit(): Boolean = isAsciiLetter() || isAsciiDigit()
private fun Char.isUnreserved(): Boolean =
    isAsciiLetterOrDigit() || this in "-_.!~*'()" || (code > 127 && !isWhitespace() && !isISOControl())
