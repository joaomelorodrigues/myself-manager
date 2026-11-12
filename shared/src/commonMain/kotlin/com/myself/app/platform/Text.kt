package com.myself.app.platform

import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.pow
import kotlin.uuid.Uuid

/*
 * Replacements for JVM-only text helpers (`String.format`, `java.util.UUID`,
 * `java.text.Normalizer`, `Uri.encode`).
 */

/**
 * Fixed-point number with a dot, like `"%.Nf".format(Locale.US, value)`:
 * half-up rounding, a minus sign only when the rounded value is not zero.
 */
fun formatFixed(value: Double, decimals: Int): String {
    require(decimals in 0..9) { "decimals must be 0..9" }
    if (value.isNaN()) return "NaN"
    if (value.isInfinite()) return if (value > 0) "Infinity" else "-Infinity"
    val factor = 10.0.pow(decimals)
    val scaled = floor(abs(value) * factor + 0.5).toLong()
    val digits = scaled.toString().padStart(decimals + 1, '0')
    val whole = digits.dropLast(decimals).ifEmpty { "0" }
    val fraction = digits.takeLast(decimals)
    val sign = if (value < 0 && scaled != 0L) "-" else ""
    return if (decimals == 0) "$sign$whole" else "$sign$whole.$fraction"
}

fun formatFixed(value: Float, decimals: Int): String = formatFixed(value.toDouble(), decimals)

/** [formatFixed] with a Portuguese decimal comma. */
fun formatFixedPt(value: Double, decimals: Int): String = formatFixed(value, decimals).replace('.', ',')

/** Two digits with a leading zero, like `"%02d".format(n)`. */
fun pad2(value: Int): String = if (value in 0..9) "0$value" else value.toString()

fun pad2(value: Long): String = if (value in 0..9) "0$value" else value.toString()

/** Random UUID string, same format as `java.util.UUID.randomUUID().toString()`. */
fun randomUuid(): String = Uuid.random().toString()

/**
 * Removes accents the way `Normalizer.normalize(text, NFD)` followed by stripping
 * combining marks did. Covers Latin letters used in Portuguese, Spanish, French
 * and German, and drops any combining mark already present.
 */
fun stripAccents(text: String): String {
    val out = StringBuilder(text.length)
    for (ch in text) {
        if (ch in '̀'..'ͯ') continue
        out.append(ACCENTS[ch] ?: ch)
    }
    return out.toString()
}

private val ACCENTS: Map<Char, Char> = buildMap {
    fun map(from: String, to: Char) = from.forEach { put(it, to) }
    map("ÀÁÂÃÄÅĀĂĄ", 'A'); map("àáâãäåāăą", 'a')
    map("ÇĆĈĊČ", 'C'); map("çćĉċč", 'c')
    map("ÈÉÊËĒĔĖĘĚ", 'E'); map("èéêëēĕėęě", 'e')
    map("ÌÍÎÏĨĪĬĮİ", 'I'); map("ìíîïĩīĭį", 'i')
    map("Ñ", 'N'); map("ñ", 'n')
    map("ÒÓÔÕÖŌŎŐ", 'O'); map("òóôõöōŏő", 'o')
    map("ÙÚÛÜŨŪŬŮŰŲ", 'U'); map("ùúûüũūŭůűų", 'u')
    map("ÝŸ", 'Y'); map("ýÿ", 'y')
}

/** Percent-encodes everything except unreserved characters (RFC 3986), like `Uri.encode`. */
fun uriEncode(value: String): String {
    val out = StringBuilder()
    for (byte in value.encodeToByteArray()) {
        val c = byte.toInt().toChar()
        val unreserved = c in 'A'..'Z' || c in 'a'..'z' || c in '0'..'9' || c == '-' || c == '_' || c == '.' || c == '~'
        if (byte >= 0 && unreserved) {
            out.append(c)
        } else {
            val v = byte.toInt() and 0xFF
            out.append('%').append(HEX[v shr 4]).append(HEX[v and 0x0F])
        }
    }
    return out.toString()
}

private const val HEX = "0123456789ABCDEF"
