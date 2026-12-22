package com.fenakhay.polyglossa

import kotlin.jvm.JvmStatic

/** What kind of language Wiktionary takes one to be, which decides where its entries may live. */
public enum class LanguageType {
    /** Attested, with entries in the main namespace. */
    REGULAR,

    /** Reconstructed, such as Proto-Indo-European, with entries in the Reconstruction namespace. */
    RECONSTRUCTED,

    /** Constructed and kept in the Appendix namespace, such as Klingon. */
    APPENDIX_CONSTRUCTED,

    /** A variety named in etymologies only, such as Limousin, which has no entries of its own. */
    ETYMOLOGY_ONLY,
}

/**
 * One language as English Wiktionary's `Module:languages` and `Module:etymology languages` describe it.
 *
 * The languages Wiktionary has are looked up on the type itself, from the copy built into the library:
 * ```
 * val english = Language.of("en")
 * Language["xx"]                       // null: no such language
 * Language.named("Old English")
 * Language.search("farsi")             // [Persian (fa)]
 * "ang" in Language
 * english.family?.name                 // "Anglic"
 * english.ancestors.map { it.name }
 * english.isDescendedFrom(Language.of("ine-pro"))    // true
 * english.scripts.first().name           // "Latin"
 * Language.of("de").varieties.map { it.name }    // [Alsatian German, American German, …]
 * Language.of("en-ear").full.name      // "English"
 * Language.of("sh").detectScript("Москва")      // Cyrillic (Cyrl)
 * Language.of("la").entryTitle("amō")    // "amo"
 * ```
 *
 * The links, [family], [ancestors], [parent] and [full], lead to the languages and families of the [Catalog]
 * the language came from, the built-in one unless another was read. A language is made only by a catalog, so
 * every link it has leads somewhere the catalog knows of or nowhere.
 *
 * @property code its code, such as `en`, `ine-pro` or the etymology-only `oc-lim`.
 * @property name its name as Wiktionary writes it, which is the heading of its section in an entry.
 * @property type what kind of language it is.
 * @property wikidata its Wikidata item, such as `Q1860`, or `null`.
 * @param familyCode the code of the family [family] leads to.
 * @param scriptCodes the codes of the scripts [scripts] lead to.
 * @param ancestorCodes the codes of the languages [ancestors] lead to.
 * @property aliases other names it goes by.
 * @param parentCode the code of the language [parent] leads to.
 * @property varieties the varieties of it Wiktionary names, such as dialects, which have no code of their
 *   own.
 * @param titleRules how [stripDiacritics] strips a word in it, or `null` when Wiktionary has no rule for it.
 * @param catalog the catalog whose languages and families its links lead to, or `null` for [Catalog.BUNDLED].
 */
public class Language
internal constructor(
    public val code: String,
    public val name: String,
    public val type: LanguageType = LanguageType.REGULAR,
    public val wikidata: String? = null,
    internal val familyCode: String? = null,
    internal val scriptCodes: List<String> = emptyList(),
    internal val ancestorCodes: List<String> = emptyList(),
    public val aliases: List<String> = emptyList(),
    internal val parentCode: String? = null,
    public val varieties: List<Variety> = emptyList(),
    internal val titleRules: TitleRules? = null,
    internal val catalog: Catalog? = null,
) {

    private val links: Catalog
        get() = catalog ?: Catalog.BUNDLED

    /**
     * Whether it is named in etymologies only, with no section of its own in an entry: `isEtymologyOnly()`
     * from Java.
     */
    public val isEtymologyOnly: Boolean
        get() = type == LanguageType.ETYMOLOGY_ONLY

    /**
     * The family it belongs to, or `null`; an etymology-only variety with none of its own has that of the
     * nearest of its parents that has one, as American English has English's through North American English.
     * Found once, on first use.
     */
    public val family: LanguageFamily? by lazy(LazyThreadSafetyMode.PUBLICATION) { nearestFamily() }

    private fun nearestFamily(): LanguageFamily? {
        var language: Language? = this
        val seen = mutableSetOf<String>()
        while (language != null && seen.add(language.code)) {
            language.familyCode?.let {
                return links.family(it)
            }
            language = language.parent
        }
        return null
    }

    /** The scripts it is written in, most usual first, those the catalog knows. */
    public val scripts: List<Script>
        get() = scriptCodes.mapNotNull { links.script(it) }

    /**
     * The languages Wiktionary's data says it comes from directly, those the catalog knows. Most languages
     * are given none, as their family says enough: [lineage] reads it too.
     */
    public val ancestors: List<Language>
        get() = ancestorCodes.mapNotNull { links[it] }

    /**
     * Every language it descends from, each once: what it comes from, then what those come from, as far back
     * as Wiktionary's `getAncestors` leads.
     *
     * A language comes from its [ancestors]; or, given none, from those of the language it is a variety of;
     * or else from the proto-language of the nearest family over it that has one.
     *
     * ```
     * Language.of("fi").lineage.map { it.name }    // [Proto-Finnic, Proto-Uralic]
     * ```
     */
    public val lineage: List<Language>
        get() = links.ancestry.lineage(this)

    /** Every language that descends from it, sorted by code: those that say so by [isDescendedFrom]. */
    public val descendants: List<Language>
        get() = links.ancestry.descendants(this)

    /**
     * Whether it descends from [other]: whether [other] is in its [lineage], or has a variety there, as
     * Middle Persian has Late Middle Persian in Persian's. Being a variety of [other] is not enough: American
     * English does not descend from English.
     *
     * Wiktionary's `hasAncestor` also counts every variety of an ancestor, and so has French descend from New
     * Latin; this does not.
     */
    public fun isDescendedFrom(other: Language): Boolean = links.ancestry.descends(this, other)

    /** The language an etymology-only variety belongs to, or `null` for any other. */
    public val parent: Language?
        get() = parentCode?.let { links[it] }

    /**
     * The etymology-only varieties that have it as their [parent], sorted by code. One may have varieties of
     * its own, as North American English has American English. [varieties] are those with no code.
     */
    public val etymologyOnlyVarieties: List<Language>
        get() = links.varietiesOf(code)

    /** The full language this stands for: itself, or for an etymology-only variety the one it belongs to. */
    public val full: Language
        get() {
            var language = this
            val seen = mutableSetOf(code)
            while (language.isEtymologyOnly) {
                val parent = language.parent?.takeIf { seen.add(it.code) } ?: return language
                language = parent
            }
            return language
        }

    /**
     * The script [text] is written in, among this language's [scripts], as Wiktionary's `findBestScript`
     * finds it, or `null` when none of them has any of its characters.
     *
     * Spaces and ASCII punctuation are left out, and the scripts are tried in order: the first that has every
     * character wins, or else the one with the most of them, the earlier on a tie. Chinese and the other
     * languages written in Han give Traditional or Simplified Han when more of the characters mark one than
     * the other, as Unihan tells them apart, and Han when as many mark each. A language written in every
     * script, as Translingual is, finds it as [Catalog.detectScript] does, and an etymology-only variety with
     * no scripts of its own uses its language's. Pass plain text: wiki markup counts as characters.
     *
     * ```
     * Language.of("sh").detectScript("Москва")     // Cyrillic (Cyrl)
     * Language.of("zh").detectScript("語言")        // Traditional Han (Hant)
     * Language.of("ja").detectScript("ひらがな")    // Japanese (Jpan)
     * Language.of("en").detectScript("123")        // null
     * ```
     */
    public fun detectScript(text: String): Script? = links.detectScript(this, text)

    /**
     * [text] as the title of its page has it: without the marks dictionaries and grammars add to this
     * language and its own spelling leaves out, as Wiktionary's `stripDiacritics` leaves them out.
     *
     * Which ones go depends on the language and on the script of [text], which [detectScript] tells: Latin
     * loses its macrons, Russian its stress marks but not the dots of `ё`, Arabic its vowels; French keeps
     * every accent. One mark that ends a sentence goes too, with an opening `¿` or `¡`, and so do the spaces
     * around the text. An etymology-only variety with no rules of its own has its language's. The result is
     * in Unicode's NFC, as titles are.
     *
     * Pass plain text: wiki markup counts as characters.
     *
     * ```
     * Language.of("la").stripDiacritics("amō")         // "amo"
     * Language.of("ru").stripDiacritics("ёлка моя́")    // "ёлка моя"
     * Language.of("ar").stripDiacritics("كِتَاب")         // "كتاب"
     * Language.of("fr").stripDiacritics("été")         // "été"
     * ```
     */
    public fun stripDiacritics(text: String): String = PageTitles.strip(this, text)

    /**
     * The title of the page English Wiktionary has [term] on, if it has it: [term] stripped as
     * [stripDiacritics] does, in the namespace its language's entries are in.
     *
     * A term that starts with `*` is reconstructed, and is under `Reconstruction:` and the name of its [full]
     * language, without the `*`; so is any term of a reconstructed language or of a substrate, with the `*`
     * or without. A term of an appendix-constructed language is under `Appendix:`. A title MediaWiki does not
     * allow, such as `C#`, is under `Unsupported titles/`.
     *
     * A few pages are too long to be one, and have most of their languages on pages under them, such as
     * `a/languages A to L`: this gives the title those are under, `a`.
     *
     * ```
     * Language.of("la").entryTitle("amō")          // "amo"
     * Language.of("la").entryTitle("*amō")         // "Reconstruction:Latin/amo"
     * Language.of("gem-pro").entryTitle("*fōr")    // "Reconstruction:Proto-Germanic/fōr"
     * Language.of("tlh").entryTitle("Qapla'")      // "Appendix:Klingon/Qapla'"
     * ```
     */
    public fun entryTitle(term: String): String = PageTitles.entry(this, term)

    /**
     * The title, without `Category:`, of the category Wiktionary keeps for it: `French language`, or for an
     * etymology-only variety its name alone, `American English`.
     */
    public val categoryName: String
        get() = PageTitles.category(this)

    /** A copy for [catalog], whose languages and families its links lead to. */
    internal fun copy(catalog: Catalog? = null): Language =
        Language(
            code,
            name,
            type,
            wikidata,
            familyCode,
            scriptCodes,
            ancestorCodes,
            aliases,
            parentCode,
            varieties,
            titleRules,
            catalog,
        )

    override fun equals(other: Any?): Boolean =
        other is Language &&
            code == other.code &&
            name == other.name &&
            type == other.type &&
            wikidata == other.wikidata &&
            familyCode == other.familyCode &&
            scriptCodes == other.scriptCodes &&
            ancestorCodes == other.ancestorCodes &&
            aliases == other.aliases &&
            parentCode == other.parentCode &&
            varieties == other.varieties &&
            titleRules == other.titleRules

    override fun hashCode(): Int = code.hashCode() * HASH + name.hashCode()

    /** Its name and code, as `English (en)`. */
    override fun toString(): String = "$name ($code)"

    /** The languages English Wiktionary has, as the library was built with them. */
    public companion object {
        /** The language with [code], or `null` when Wiktionary has none. */
        @JvmStatic public operator fun get(code: String): Language? = Catalog.BUNDLED[code]

        /**
         * The language with [code].
         *
         * @throws IllegalArgumentException when Wiktionary has none.
         */
        @JvmStatic
        public fun of(code: String): Language =
            Catalog.BUNDLED[code] ?: throw IllegalArgumentException("Wiktionary has no language $code")

        /** The language called [name], as its section in an entry is headed, or `null`. */
        @JvmStatic public fun named(name: String): Language? = Catalog.BUNDLED.named(name)

        /**
         * Every language that goes by [name], as its own name or an alias, in upper or lower case and with or
         * without its accents; see [Catalog.search].
         */
        @JvmStatic public fun search(name: String): List<Language> = Catalog.BUNDLED.search(name)

        /** Whether Wiktionary has a language with [code]. */
        @JvmStatic public operator fun contains(code: String): Boolean = code in Catalog.BUNDLED

        /** Every language and etymology-only variety. */
        @JvmStatic
        public val all: Collection<Language>
            get() = Catalog.BUNDLED.languages
    }
}

/**
 * A variety of a language Wiktionary names without giving it a code, such as a dialect.
 *
 * @property name its name, such as `Bavarian German`.
 * @property otherNames other names it goes by.
 */
public class Variety
internal constructor(public val name: String, public val otherNames: List<String> = emptyList()) {
    override fun equals(other: Any?): Boolean =
        other is Variety && name == other.name && otherNames == other.otherNames

    override fun hashCode(): Int = name.hashCode() * HASH + otherNames.hashCode()

    /** Its name, and its other names after it. */
    override fun toString(): String =
        if (otherNames.isEmpty()) name else "$name (${otherNames.joinToString()})"
}

/**
 * One language family as English Wiktionary's `Module:families` describes it.
 *
 * ```
 * val indoEuropean = LanguageFamily.of("ine")
 * indoEuropean.protoLanguage?.name     // "Proto-Indo-European"
 * LanguageFamily.of("gmw").parent?.name
 * LanguageFamily.of("gmw").isWithin(indoEuropean)    // true
 * ```
 *
 * @property code its code, such as `ine` or `gmw-fri`.
 * @property name its name, such as `Indo-European`.
 * @property wikidata its Wikidata item, or `null`.
 * @param parentCode the code of the family [parent] leads to.
 * @param protoLanguageCode the code of the language [protoLanguage] leads to, when Wiktionary names one.
 * @property aliases other names it goes by.
 * @param catalog the catalog whose languages and families its links lead to, or `null` for [Catalog.BUNDLED].
 */
public class LanguageFamily
internal constructor(
    public val code: String,
    public val name: String,
    public val wikidata: String? = null,
    internal val parentCode: String? = null,
    internal val protoLanguageCode: String? = null,
    public val aliases: List<String> = emptyList(),
    internal val catalog: Catalog? = null,
) {

    private val links: Catalog
        get() = catalog ?: Catalog.BUNDLED

    /** The family it belongs to, or `null`. */
    public val parent: LanguageFamily?
        get() = parentCode?.let { links.family(it) }

    /**
     * The language it descends from: the one Wiktionary names, or else `<code>-pro` when there is such a
     * language, as for `ine` and `ine-pro`. `null` when it has none.
     */
    public val protoLanguage: Language?
        get() = links[protoLanguageCode ?: "$code-pro"]

    /** The languages in it directly, not those of the families under it, which [allLanguages] adds. */
    public val languages: List<Language>
        get() = links.inFamily(code)

    /** The families directly under it, sorted by code. */
    public val subfamilies: List<LanguageFamily>
        get() = links.familiesUnder(code)

    /**
     * The [languages] in it and in the families under it, at every depth, sorted by code. Like [languages],
     * it leaves out an etymology-only variety that has its family from its language.
     */
    public val allLanguages: List<Language>
        get() {
            val seen = mutableSetOf(code)
            val families = mutableListOf(this)
            var at = 0
            while (at < families.size) families += families[at++].subfamilies.filter { seen.add(it.code) }
            return families.flatMap { it.languages }.sortedBy { it.code }
        }

    /** Whether it is [other], or a family under it at any depth. */
    public fun isWithin(other: LanguageFamily): Boolean {
        val seen = mutableSetOf<String>()
        return generateSequence(this) { it.parent }.takeWhile { seen.add(it.code) }.any { it == other }
    }

    /** A copy for [catalog], whose languages and families its links lead to. */
    internal fun copy(catalog: Catalog? = null): LanguageFamily =
        LanguageFamily(code, name, wikidata, parentCode, protoLanguageCode, aliases, catalog)

    override fun equals(other: Any?): Boolean =
        other is LanguageFamily &&
            code == other.code &&
            name == other.name &&
            wikidata == other.wikidata &&
            parentCode == other.parentCode &&
            protoLanguageCode == other.protoLanguageCode &&
            aliases == other.aliases

    override fun hashCode(): Int = code.hashCode() * HASH + name.hashCode()

    /** Its name and code, as `Indo-European (ine)`. */
    override fun toString(): String = "$name ($code)"

    /** The language families English Wiktionary has, as the library was built with them. */
    public companion object {
        /** The family with [code], or `null` when Wiktionary has none. */
        @JvmStatic public operator fun get(code: String): LanguageFamily? = Catalog.BUNDLED.family(code)

        /**
         * The family with [code].
         *
         * @throws IllegalArgumentException when Wiktionary has none.
         */
        @JvmStatic
        public fun of(code: String): LanguageFamily =
            Catalog.BUNDLED.family(code) ?: throw IllegalArgumentException("Wiktionary has no family $code")

        /** Whether Wiktionary has a family with [code]. */
        @JvmStatic public operator fun contains(code: String): Boolean = Catalog.BUNDLED.family(code) != null

        /** Every family. */
        @JvmStatic
        public val all: Collection<LanguageFamily>
            get() = Catalog.BUNDLED.families
    }
}

private const val HASH = 31
