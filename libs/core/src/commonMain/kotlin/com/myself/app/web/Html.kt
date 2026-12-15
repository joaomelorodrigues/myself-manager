package com.myself.app.web

/*
 * Web pages read without a browser: asked for as a phone's browser would, and read for the text in
 * a bit of HTML, the page's meta tags, title and JSON-LD, and the addresses in it. Each reader is a
 * plain function of the HTML, tested with saved bits.
 */

/** Web pages and image hosts answer a phone's browser; some refuse anything else. */
const val BROWSER_USER_AGENT =
    "Mozilla/5.0 (Linux; Android 15) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/140.0 Mobile Safari/537.36"

/** The site could not be reached (no connection, or it timed out). */
class NoConnection(cause: Throwable?) : Exception("No connection.", cause)

/** The site answered with an error (often a site that refuses apps). */
class SiteFailed(val status: Int) : Exception("The site answered $status.")

// ---------------------------------------------------------------- Text

/** The named entities pages use most: markup, quotes and dashes, and the small accented letters of Portuguese. */
val COMMON_ENTITIES: Map<String, String> = mapOf(
    "amp" to "&", "lt" to "<", "gt" to ">", "quot" to "\"", "apos" to "'", "nbsp" to " ",
    "hellip" to "…", "mdash" to "—", "ndash" to "–", "rsquo" to "’", "lsquo" to "‘", "rdquo" to "”", "ldquo" to "“",
    "eacute" to "é", "aacute" to "á", "iacute" to "í", "oacute" to "ó", "uacute" to "ú", "ccedil" to "ç",
    "atilde" to "ã", "otilde" to "õ", "acirc" to "â", "ecirc" to "ê", "ocirc" to "ô", "agrave" to "à",
    "copy" to "©", "reg" to "®", "middot" to "·",
)

/** [COMMON_ENTITIES], the capitals among them, and the signs recipes write ("&deg;", "&frac12;"). */
val HTML_ENTITIES: Map<String, String> = COMMON_ENTITIES + mapOf(
    "Eacute" to "É", "Aacute" to "Á", "Ccedil" to "Ç", "Atilde" to "Ã", "Otilde" to "Õ",
    "deg" to "°", "frac12" to "½", "frac14" to "¼", "frac34" to "¾", "times" to "×",
    "trade" to "™", "egrave" to "è", "uuml" to "ü", "ouml" to "ö", "auml" to "ä",
)

private val ENTITY = Regex("""&(#x[0-9a-fA-F]+|#\d+|[a-zA-Z]+);""")

/**
 * `&amp;`, `&#39;`, `&#x27;` and the named entities of [names] as the characters they stand for. A
 * name is looked up as it is written, then in lower case; one [names] does not have stays as it is.
 */
fun decodeEntities(text: String, names: Map<String, String> = HTML_ENTITIES): String = ENTITY.replace(text) { match ->
    val name = match.groupValues[1]
    when {
        name.startsWith("#x") || name.startsWith("#X") -> name.drop(2).toIntOrNull(16)?.let(::codePointString)
        name.startsWith("#") -> name.drop(1).toIntOrNull()?.let(::codePointString)
        else -> names[name] ?: names[name.lowercase()]
    } ?: match.value
}

private fun codePointString(code: Int): String? = when {
    code < 0 || code > 0x10FFFF -> null
    code < 0x10000 -> code.toChar().toString()
    else -> {
        val v = code - 0x10000
        charArrayOf((0xD800 + (v shr 10)).toChar(), (0xDC00 + (v and 0x3FF)).toChar()).concatToString()
    }
}

// A <br> already followed by a line break is one break, not two.
private val LINE_BREAK = Regex("""<br\s*/?>\r?\n?|</p>\s*<p[^>]*>""", RegexOption.IGNORE_CASE)
private val LINE_BREAK_OR_ITEM = Regex("""<br\s*/?>\r?\n?|</p>\s*<p[^>]*>|</li>\s*<li[^>]*>""", RegexOption.IGNORE_CASE)
private val SCRIPT_OR_STYLE = Regex("""<(script|style)[^>]*>[\s\S]*?</\1>""", RegexOption.IGNORE_CASE)
private val TAG = Regex("""<[^>]+>""")
private val SPACES = Regex("""[ \t]+""")
private val WHITESPACE = Regex("""\s+""")
private val BLANK_LINES = Regex("""\n{3,}""")

/**
 * Plain text from a bit of HTML: line breaks kept, tags dropped, entities read with [names], spaces
 * tidied; null when nothing is left. [thorough] is for a page's own HTML: it also breaks the lines
 * between list items, drops scripts and styles, reads what a page encoded twice ("&amp;#39;") and
 * makes no-break spaces plain ones. The short HTML of an API's answer reads well without it.
 */
fun stripHtml(text: String?, names: Map<String, String> = HTML_ENTITIES, thorough: Boolean = true): String? {
    if (text.isNullOrBlank()) return null
    val plain = if (thorough) {
        text.replace(LINE_BREAK_OR_ITEM, "\n").replace(SCRIPT_OR_STYLE, "").replace(TAG, "")
    } else {
        text.replace(LINE_BREAK, "\n").replace(TAG, "")
    }
    val decoded = if (thorough) decodeEntities(decodeEntities(plain, names), names).replace('\u00A0', ' ') else decodeEntities(plain, names)
    return decoded
        .lines()
        .joinToString("\n") { it.replace(SPACES, " ").trim() }
        .replace(BLANK_LINES, "\n\n")
        .trim()
        .takeIf { it.isNotEmpty() }
}

/** Spaces and line breaks as single spaces. */
fun oneLine(text: String): String = text.replace(WHITESPACE, " ").trim()

// ---------------------------------------------------------------- The page

private val META_TAG = Regex("""<meta\b[^>]*>""", RegexOption.IGNORE_CASE)
private val ATTRIBUTE = Regex("""([a-zA-Z_:.-]+)\s*=\s*(?:"([^"]*)"|'([^']*)'|([^\s"'>]+))""")
private val TITLE_TAG = Regex("""<title[^>]*>([\s\S]*?)</title>""", RegexOption.IGNORE_CASE)
private val LD_SCRIPT = Regex("""<script[^>]*type\s*=\s*["']?application/ld\+json["']?[^>]*>([\s\S]*?)</script>""", RegexOption.IGNORE_CASE)

/** Every `<meta>` with a property, name or itemprop: its key in lower case to its first content, as written. */
fun metaTags(html: String): Map<String, String> {
    val found = linkedMapOf<String, String>()
    META_TAG.findAll(html).forEach { tag ->
        val attributes = ATTRIBUTE.findAll(tag.value).associate { m ->
            m.groupValues[1].lowercase() to (m.groups[2]?.value ?: m.groups[3]?.value ?: m.groups[4]?.value.orEmpty())
        }
        val key = (attributes["property"] ?: attributes["name"] ?: attributes["itemprop"])?.lowercase() ?: return@forEach
        val content = attributes["content"] ?: return@forEach
        if (key !in found && content.isNotBlank()) found[key] = content
    }
    return found
}

/** What the page's `<title>` holds, as written; null when it has none. */
fun titleTag(html: String): String? = TITLE_TAG.find(html)?.groupValues?.get(1)

/**
 * The text of each `<script type="application/ld+json">` on the page, without the CDATA marks some
 * pages wrap it in and, with [comments], the `<!--` and `-->` of older pages.
 */
fun jsonLdScripts(html: String, comments: Boolean = true): Sequence<String> = LD_SCRIPT.findAll(html).map { script ->
    val body = script.groupValues[1]
    (if (comments) body.replace("<!--", "").replace("-->", "") else body)
        .replace("/* <![CDATA[ */", "").replace("/* ]]> */", "")
        .replace("<![CDATA[", "").replace("]]>", "")
        .trim()
}

/** "//cdn/x.jpg" and "/x.jpg" made whole against the page's address, its entities read with [names]. */
fun absoluteUrl(src: String, pageUrl: String, names: Map<String, String> = HTML_ENTITIES): String {
    val clean = decodeEntities(src.trim(), names)
    val scheme = pageUrl.substringBefore("://", "https")
    return when {
        clean.startsWith("http://", ignoreCase = true) || clean.startsWith("https://", ignoreCase = true) -> clean
        clean.startsWith("//") -> "$scheme:$clean"
        clean.startsWith("/") -> "$scheme://${pageUrl.substringAfter("://").substringBefore('/')}$clean"
        else -> pageUrl.substringBeforeLast('/') + "/" + clean
    }
}
