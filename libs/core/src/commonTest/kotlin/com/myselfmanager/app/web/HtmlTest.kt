package com.myselfmanager.app.web

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Reading bits of web pages: entities, plain text, meta tags, the title, JSON-LD and addresses. */
class HtmlTest {
    @Test
    fun entitiesAreReadWithTheirTable() {
        assertEquals("Café & 'bar' Évora", decodeEntities("Caf&eacute; &amp; &#39;bar&#x27; &Eacute;vora"))
        assertEquals("😀 & &zzz;", decodeEntities("&#128512; &AMP; &zzz;"))
        // The common table has no capitals, so "&Eacute;" is read as the small letter; "&deg;" stays.
        assertEquals("évora 20&deg;", decodeEntities("&Eacute;vora 20&deg;", COMMON_ENTITIES))
        assertEquals("Évora 20°", decodeEntities("&Eacute;vora 20&deg;"))
    }

    @Test
    fun plainTextFromAPagesHtml() {
        assertEquals("Chop\nFry it", stripHtml("<ul><li>Chop</li> <li>Fry&nbsp;it</li></ul><script>x()</script>"))
        assertEquals("One\nTwo\nThree", stripHtml("One<br>\nTwo<br/>Three"))
        assertEquals("a\n\nb", stripHtml("a<br><br><br><br>b"))
        assertEquals("Mum's pie", stripHtml("Mum&amp;#39;s pie"))
        assertEquals("a b", stripHtml("a b"))
        assertNull(stripHtml("<p> </p>"))
        assertNull(stripHtml(null))
    }

    @Test
    fun plainTextFromAnApisHtmlIsReadLessThoroughly() {
        assertEquals("ab", stripHtml("<li>a</li><li>b</li>", COMMON_ENTITIES, thorough = false))
        assertEquals("x()Hi", stripHtml("<script>x()</script>Hi", COMMON_ENTITIES, thorough = false))
        assertEquals("Mum&#39;s pie", stripHtml("Mum&amp;#39;s pie", COMMON_ENTITIES, thorough = false))
        assertEquals("a b", stripHtml("a b", COMMON_ENTITIES, thorough = false))
        assertEquals("Told in Kvothe's voice\nSecond", stripHtml("<p>Told in Kvothe&#39;s voice</p><p>Second</p>", COMMON_ENTITIES, thorough = false))
    }

    @Test
    fun oneLineJoinsTheLines() {
        assertEquals("a b c", oneLine("  a \n b\t c "))
    }

    @Test
    fun metaTagsTitleAndJsonLd() {
        val html = """
            <html><head><title lang="en"> Cod &ndash; Blog </title>
            <meta property="og:title" content="Dune"><meta name="Description" content='A desert'>
            <meta property="og:title" content="Other"><meta name="empty" content="">
            <meta itemprop=prepTime content=PT10M><meta property="og:site_name" content="Tom &amp; Jerry">
            <script type="application/ld+json"><!-- {"a":1} --></script>
            <script type='application/ld+json'>/* <![CDATA[ */ {"b":2} /* ]]> */</script>
            <script>var x = 1</script>
            </head></html>
        """.trimIndent()
        assertEquals(
            mapOf("og:title" to "Dune", "description" to "A desert", "preptime" to "PT10M", "og:site_name" to "Tom &amp; Jerry"),
            metaTags(html),
        )
        assertEquals(" Cod &ndash; Blog ", titleTag(html))
        assertNull(titleTag("<html></html>"))
        assertEquals(listOf("""{"a":1}""", """{"b":2}"""), jsonLdScripts(html).toList())
    }

    @Test
    fun addressesAreMadeWhole() {
        assertEquals("https://cdn.x.pt/a.jpg", absoluteUrl("//cdn.x.pt/a.jpg", "https://x.pt/p"))
        assertEquals("http://x.pt/img/a.jpg", absoluteUrl(" /img/a.jpg", "http://x.pt/recipes/cod"))
        assertEquals("https://x.pt/recipes/a.jpg", absoluteUrl("a.jpg", "https://x.pt/recipes/cod"))
        assertEquals("https://x.pt/a.jpg", absoluteUrl("a.jpg", "https://x.pt"))
        assertEquals("https://x.pt/a.jpg", absoluteUrl("a.jpg", "https://x.pt/cod?from=/b/c"))
        assertEquals("https://x.pt/a.jpg", absoluteUrl("/a.jpg", "https://x.pt?p=1"))
        assertEquals("https://x.pt/a.jpg?w=1&h=2", absoluteUrl("https://x.pt/a.jpg?w=1&amp;h=2", "https://x.pt/p"))
    }
}
