package com.fenakhay.polyglossa

/**
 * The titles of Wiktionary's pages, as `stripDiacritics` in `Module:languages` and `get_link_page` in
 * `Module:links` work them out.
 */
internal object PageTitles {
    private const val SUBSTRATES = "qfa-sub"
    private val OPENING = setOf('¿'.code, '¡'.code)

    /** What ends a sentence in one script or another, which a title leaves out. */
    private val CLOSING = "؟?!;՛՜՞՟？！︖︕।॥။၊་།".map { it.code }.toSet()
    private val ASCII_SPACES = setOf(0x9, 0xA, 0xB, 0xC, 0xD, 0x20)

    /** What Wiktionary writes in titles for the characters MediaWiki allows in none. */
    private val UNSUPPORTED =
        mapOf(
            '#' to "num",
            '<' to "lt",
            '>' to "gt",
            '[' to "lsqb",
            ']' to "rsqb",
            '_' to "lowbar",
            '{' to "lcub",
            '|' to "vert",
            '}' to "rcub",
            '\uFFFD' to "repl",
        )
    private val TILDES = Regex("~{3,}")

    fun strip(language: Language, text: String): String {
        if (text.isEmpty()) return text
        val script = language.detectScript(text)
        val fix = { points: List<Int> -> script?.titleFixes?.apply(points) { it } ?: points }
        val points = buildList { text.forEachCodePoint { add(it) } }
        val stripped = substituted(language, script, Normalization.decompose(fix(points)))
        val composed = Normalization.compose(Normalization.decompose(fix(stripped)))
        return buildString { withoutEnds(composed).forEach { appendCodePoint(it) } }
    }

    /**
     * [text] after the steps of [language] for [script] and for any script, or if it has neither those of the
     * script itself.
     */
    private fun substituted(language: Language, script: Script?, text: List<Int>): List<Int> {
        val rules = rules(language)
        val own = listOfNotNull(script?.let { rules?.forScript(it.code) }, rules?.common)
        return own.ifEmpty { listOfNotNull(script?.titleSteps) }
            .fold(text) { points, steps -> steps.apply(points, Normalization::decompose) }
    }

    /** The rules of [language], or else of the nearest language it is a variety of that has any. */
    private fun rules(language: Language): TitleRules? {
        val seen = mutableSetOf<String>()
        return generateSequence(language) { it.parent }
            .takeWhile { seen.add(it.code) }
            .firstNotNullOfOrNull { it.titleRules }
    }

    /**
     * [text] without the spaces around it, an opening `¿` or `¡` and one closing mark with the spaces before
     * it; all of it when nothing but spaces and punctuation would be left.
     */
    private fun withoutEnds(text: List<Int>): List<Int> {
        val trimmed = text.dropWhile { it in ASCII_SPACES }.dropLastWhile { it in ASCII_SPACES }
        if (trimmed.isEmpty()) return text
        if (trimmed.all { isSpace(it) || Normalization.isPunctuation(it) }) return trimmed
        val from = if (trimmed.first() in OPENING) 1 else 0
        val to = if (trimmed.last() in CLOSING) trimmed.size - 1 else trimmed.size
        return trimmed.subList(from, to).dropLastWhile(::isSpace)
    }

    fun entry(language: Language, term: String): String {
        if (term.isEmpty()) return term
        val starred = term.length > 1 && term.startsWith('*')
        val page = supported(strip(language, if (starred) term.drop(1) else term))
        val full = language.full
        return when {
            starred || full.type == LanguageType.RECONSTRUCTED || language.family?.code == SUBSTRATES ->
                "Reconstruction:${full.name}/$page"
            full.type == LanguageType.APPENDIX_CONSTRUCTED -> "Appendix:${full.name}/$page"
            else -> page
        }
    }

    /**
     * [title], or if MediaWiki allows no such title, the one Wiktionary has the page under: `C#` is at
     * `Unsupported titles/C`num``.
     */
    private fun supported(title: String): String {
        val segments = title.split('/')
        val allowed =
            title.none { it in UNSUPPORTED } && segments.none { it == "." || it == ".." } && TILDES !in title
        if (allowed) return title
        val escaped =
            segments.joinToString("/") { segment ->
                if (segment == "." || segment == "..") "`period`".repeat(segment.length)
                else
                    segment
                        .map {
                            if (it == '`') "`grave`" else UNSUPPORTED[it]?.let { name -> "`$name`" } ?: it
                        }
                        .joinToString("")
            }
        return "Unsupported titles/" + TILDES.replace(escaped) { "`tilde`".repeat(it.value.length) }
    }

    fun category(language: Language): String {
        val named =
            if (language.family?.code == SUBSTRATES) language.name.removePrefix("the ").removePrefix("a ")
            else language.name
        val whole = language.isEtymologyOnly || LANGUAGE_ENDINGS.any { named.endsWith(it) }
        return (if (whole) named else "$named language").replaceFirstChar { it.uppercaseChar() }
    }

    private val LANGUAGE_ENDINGS = listOf("Language", "language", "Lect", "lect")
}
