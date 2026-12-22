package com.fenakhay.polyglossa

/**
 * What each language comes from, as Wiktionary's `Language:getAncestors` in `Module:languages` finds it: the
 * ancestors its data gives, or else those of the language it is a variety of, or else the proto-language of
 * the nearest family that has one.
 *
 * @param catalog the catalog whose languages are followed.
 */
internal class Ancestry(private val catalog: Catalog) {
    private val origins: Map<String, List<Language>> =
        catalog.languages.associate { it.code to originsOf(it) }

    /** Everything [language] descends from, each once: what it comes from, then what those come from. */
    fun lineage(language: Language): List<Language> {
        val seen = mutableSetOf(language.code)
        val lineage = mutableListOf<Language>()
        var generation = listOf(language)
        while (generation.isNotEmpty()) {
            generation = generation.flatMap { origins[it.code].orEmpty() }.filter { seen.add(it.code) }
            lineage += generation
        }
        return lineage
    }

    /** Whether [other] is one of [language]'s [forebears]. */
    fun descends(language: Language, other: Language): Boolean = other in forebears(language)

    /** The languages that have [language] among their [forebears], sorted by code. */
    fun descendants(language: Language): List<Language> = descendantsByCode[language.code].orEmpty()

    private val descendantsByCode: Map<String, List<Language>> by lazy {
        catalog.languages
            .sortedBy { it.code }
            .flatMap { language -> forebears(language).map { it.code to language } }
            .groupBy({ it.first }, { it.second })
    }

    /**
     * The [lineage] of [language] and the languages with a variety there, as Middle Persian has Late Middle
     * Persian in Persian's. One that itself descends from the variety, as English does from Early Modern
     * English, comes after it and is left out.
     */
    private fun forebears(language: Language): Set<Language> {
        val lineage = lineage(language)
        return lineage.flatMapTo(lineage.toMutableSet()) { ancestor ->
            parents(ancestor).takeWhile { it.code != language.code && ancestor !in lineage(it) }
        }
    }

    /**
     * What [language] comes from directly. Of the ancestors it has from its parent, those that come from it
     * are left out, as Early Modern English, English's own ancestor, is for Early Modern English.
     */
    private fun originsOf(language: Language): List<Language> =
        language.ancestors
            .ifEmpty {
                recorded(language).filter { it.code != language.code && !reaches(it, language) }
            }
            .ifEmpty { listOfNotNull(protoLanguageOver(language)) }

    /** The ancestors the data gives [language], or else the nearest of its parents that is given any. */
    private fun recorded(language: Language): List<Language> =
        (sequenceOf(language) + parents(language))
            .map { it.ancestors }
            .firstOrNull { it.isNotEmpty() }
            .orEmpty()

    /**
     * The proto-language of the nearest family over [language] that has one, leaving out [language] itself
     * and, for an etymology-only variety, one that descends from it.
     */
    private fun protoLanguageOver(language: Language): Language? {
        val seen = mutableSetOf<String>()
        return generateSequence(language.family) { it.parent }
            .takeWhile { seen.add(it.code) }
            .mapNotNull { it.protoLanguage }
            .firstOrNull {
                it.code != language.code && !(language.isEtymologyOnly && reaches(it, language))
            }
    }

    /** Whether [recorded] ancestors lead from [start] to [target]. */
    private fun reaches(start: Language, target: Language): Boolean {
        val seen = mutableSetOf(start.code)
        val left = ArrayDeque(listOf(start))
        while (left.isNotEmpty()) {
            for (ancestor in recorded(left.removeFirst())) {
                if (ancestor.code == target.code) return true
                if (seen.add(ancestor.code)) left += ancestor
            }
        }
        return false
    }

    /** The parent of [language], that parent's parent and so on, each once. */
    private fun parents(language: Language): Sequence<Language> {
        val seen = mutableSetOf(language.code)
        return generateSequence(language.parent) { it.parent }.takeWhile { seen.add(it.code) }
    }
}
