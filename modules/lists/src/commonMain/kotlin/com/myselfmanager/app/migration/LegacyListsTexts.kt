package com.myselfmanager.app.migration

/**
 * Portuguese Wikipedia words, read by Lists before December 2026, when its searches went to the
 * Portuguese Wikipedia. Records saved then keep a "pt:" id, and refreshing one still asks
 * pt.wikipedia.org for it (as does a pasted pt.wikipedia.org link), so its descriptions are still read.
 */
object LegacyWikipediaWords {
    /** "filme de 1972 dirigido por Francis Ford Coppola": the word before who made it. */
    const val BY = "por"

    /** "álbum de 2013 de Daft Punk": the word on either side of the year. */
    const val OF = "de"

    /** Descriptions that only say what a page is. */
    val GENERIC_KINDS: Set<String> = setOf(
        "filme", "jogo eletrônico", "jogo eletrónico", "jogo de vídeo", "videojogo", "jogo",
        "série de televisão", "álbum", "álbum de estúdio", "romance", "livro",
    )

    /** The release titles in the first line of a film's page, "(bra: Duna; prt: Dune – Duna)", left out of the synopsis. */
    val RELEASE_TITLES = Regex("""\s*\((?:[^()]*\b(?:bra|prt|no Brasil|em Portugal)\b[^()]*)\)""")
}
