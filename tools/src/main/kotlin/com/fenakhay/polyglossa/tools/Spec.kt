package com.fenakhay.polyglossa.tools

import com.fenakhay.polyglossa.Catalog
import com.fenakhay.polyglossa.Language
import com.fenakhay.polyglossa.LanguageFamily
import com.fenakhay.polyglossa.Script
import java.text.Normalizer
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject

/**
 * What every implementation of polyglossa must answer from the same `catalog.tsv`: a sample of languages,
 * families and scripts with every field and link, lookups by name, codes that must miss, the counts, which
 * languages descend from which and which families are within which, the script detected for some texts, in a
 * language or in none, and the titles of the pages some words are on. `rules` is another small catalog, with
 * every form a rule for titles can take, and rules that must not be read. `tree` is a small catalog of its
 * own, with the links real data does not have, such as two languages that are each other's ancestors.
 *
 * Written from the Kotlin library whenever the catalog is, so the Swift, Python, TypeScript, Go and Rust
 * packages are held to what it reads.
 */
internal object Spec {
    private val LANGUAGES =
        listOf(
            "en",
            "en-ear",
            "en-US",
            "ang",
            "ine-pro",
            "art-top",
            "de",
            "ar",
            "xgm",
            "oc-lim",
            "mul",
            "cmn",
            "crp-rsn",
            "fa",
            "la",
        )
    private val FAMILIES = listOf("ine", "gmw-ang", "gmw", "sem-arb", "qfa-not")
    private val SCRIPTS = listOf("Latn", "Arab", "Aran", "Hans", "Deva", "Mong", "Hani")
    private val NAMES = listOf("English", "Old English", "Proto-Indo-European", "Arabic")

    /**
     * Names in either case and without their accents, or with them as marks of their own, several languages
     * with the same one, as their own or an alias, one with it twice, and four that find nothing: part of a
     * name, a letter that is no accented one, a code and none at all.
     */
    private val SEARCHES =
        listOf(
            "farsi",
            "CASTILIAN",
            " Old English ",
            "Awa",
            "basa",
            "Eastern Persian",
            "Tamasheq",
            "ARUÁ",
            "Ikota",
            "Arua",
            "volapuk",
            "Volapu\u0308k",
            "TURKİSH",
            "Fars",
            "Aton",
            "ang",
            "",
        )
    private val MISSING = listOf("xx-none", "", "EN")
    private val DESCENTS =
        listOf(
            "en" to "ine-pro",
            "en" to "en-ear",
            "en" to "en-US",
            "en" to "en",
            "en" to "fi",
            "en-US" to "en",
            "tpi" to "en",
            "crp-rsn" to "ru",
            "fa" to "pal",
            "fr" to "la",
            "fr" to "la-new",
        )
    private val WITHIN =
        listOf(
            "gmw-ang" to "ine",
            "ine" to "ine",
            "ine" to "gmw",
            "gmw-ang" to "qfa-not",
            "qfa-not" to "ine",
        )
    private val TREE =
        listOf(
                "polyglossa\t1",
                "L\ta-pro\tProto-Alpha\tr\t\ta",
                "L\tb\tBee\t\t\ta-b",
                "L\tb-old\tOld Bee\te\t\t\t\t\t\tb",
                "L\tc\tCee\t\t\ta-b\t\tb-old",
                "L\td\tDee\t\t\ta-b\t\td-ear",
                "L\td-ear\tEarly Dee\te\t\t\t\tb\t\td",
                "L\td-far\tFar Dee\te\t\t\t\t\t\td",
                "L\te\tEe\t\t\ta-b\t\te-old",
                "L\te-arc\tArchaic Ee\te\t\t\t\t\t\te",
                "L\te-old\tOld Ee\te\t\t\t\te-arc\t\te",
                "L\tmix\tMixed\t\t\tnone\t\td,c",
                "L\tx\tEx\t\t\tnone\t\ty",
                "L\ty\tWye\t\t\tnone\t\tx",
                "F\ta\tAlpha",
                "F\ta-b\tBeta\t\ta",
                "F\tnone\tNot a family\t\tnone",
            )
            .joinToString("\n", postfix = "\n")
    private val DETECTIONS =
        listOf(
            "sh" to "Moskva",
            "sh" to "Москва",
            "sh" to "Москва Moskva",
            "ru" to "«Москва»!",
            "ru" to "Moskva",
            "en" to "123",
            "en" to "",
            "en-ear" to "word",
            "ur" to "کتاب",
            "pa" to "پنجاب",
            "zh" to "語言",
            "zh" to "语言",
            "zh" to "中文",
            "zh" to "中abc",
            "ja" to "ひらがな",
            "ko" to "한국어",
            "grc" to "λόγος",
            "el" to "λόγος",
            "got" to "𐌲𐌿𐍄𐌰",
            "mul" to "ab12345",
            null to "Ελληνικά",
            null to "東京",
            null to "ひらがな漢字",
            null to "ひらがな",
            null to "한국어",
            null to "アbc",
            null to "Москва 2026",
            null to "𞤀𞤁",
            null to "123",
        )

    /**
     * Words as a text or a dictionary writes them, by language: those that lose marks and those that keep
     * them, in scripts the language has rules for, or only the script has, or neither; reconstructed ones;
     * sentences; and what no title can be.
     */
    private val WORDS =
        listOf(
            "la" to "amō",
            "la" to "*amō",
            "la" to "ăĕ",
            "la-new" to "Eurōpa",
            "fr" to "été",
            "ru" to "ёлка моя́",
            "ru" to "e\u0301",
            "sh" to "ра̀дост",
            "sh" to "rȁdōst",
            "ang" to "ċyriċe",
            "ar" to "كِتَاب",
            "ar" to "ٱلْكِتَاب",
            "ar" to "ٱ",
            "ar" to "ـَ",
            "ar" to "\u0673",
            "az" to "كۆز",
            "he" to "שָׁלוֹם",
            "he" to "צה\"ל",
            "yi" to "שבת־קודש",
            "yi" to "אִַי",
            "syc" to "ܡܰܠܟܳܐ",
            "myz" to "ࡌࡀࡋࡊࡀ࡙",
            "grc" to "ᾰ̓́νθρωπος",
            "grc" to "μῆνῐς",
            "grc" to "καὶ τὸ",
            "grc" to "Πύῤῥος",
            "el" to "άνθρωπος’",
            "ket" to "бо́й (дъ)",
            "lt" to "žõdis",
            "lt" to "i̇̀r j̇̃",
            "zlw-mpl" to "ćma mó",
            "ta" to "ஸ்ரீ",
            "hi" to "हिन्दी",
            "ko" to "한국어",
            "zh" to "語言",
            "ryu" to "うちなー～",
            "en" to "word",
            "en" to " really? ",
            "en" to "Oh, no !",
            "en" to "¡Ay!",
            "en" to "What?!",
            "en" to "?",
            "en" to "...",
            "en" to "",
            "en" to "  ",
            "en" to "*",
            "en" to "*word",
            "en" to "C#",
            "en" to "a/b",
            "en" to "a/../b",
            "en" to "..",
            "en" to "[`_`] {|} <>",
            "en" to "~~",
            "en" to "a~~~~b",
            "en" to "\uD835\uDC1A\u0301",
            "gem-pro" to "*fōr",
            "gem-pro" to "fōr",
            "ine-pro" to "*ḱwṓ",
            "qsb-grc" to "*κρᾱ-",
            "qsb-grc" to "κρᾱ-",
            "tlh" to "Qapla'",
            "art-top" to "x",
        )
    private val RULES =
        listOf(
                "polyglossa\t1",
                rules(
                    "all",
                    ":^ 61 62? $>7A|61 ( !s,p+ ) 62~ $>%1 21 %0|64 %s>65|64 %0>66/21+>2D/65 301>1F600",
                ),
                rules("part", ":( 61 ) 62* ( 63? )>%2 %1/!0-10FFFF>78/^ 78>79/p s>2E"),
                rules("script", "Hani:4E00>4E01;Latn:62>63;:7A>79", "Latn,Hani,Hant,Hans,Cyrl"),
                rules("other", "Cyrl:430>431", "Latn,Cyrl"),
                rules("blocked", "Latn:", "Latn"),
                rules("none", "", "Latn"),
                "S\tLatn\tLatin\t\t\t\t\t\t\t41-5A,61-7A\t\t78>71\t62>70",
                "S\tCyrl\tCyrillic\t\t\t\t\t\t\t400-4FF",
                "S\tHani\tHan\t\t\t\t\t\t\t4E00-9FFF",
                "S\tHans\tSimplified Han\t\t\t\tHani\t\t\t4E00-9FFF\t4E07",
                "S\tHant\tTraditional Han\t\t\t\tHani\t\t\t4E00-9FFF\t842C",
            )
            .joinToString("\n", postfix = "\n")
    private val RULED =
        listOf(
            "all" to "ab",
            "all" to "a",
            "all" to "xacdbb",
            "all" to "xa",
            "all" to "d dd",
            "all" to "!!a!",
            "all" to "é",
            "all" to "xe\u0301",
            "part" to "abbc",
            "part" to "xaxb",
            "part" to "x, y",
            "script" to "\u4E00",
            "script" to "\u4E00\u4E07",
            "script" to "\u4E00\u842C",
            "script" to "zb",
            "script" to "\u0437z",
            "other" to "abx",
            "other" to "\u0430",
            "blocked" to "abx",
            "none" to "abx",
        )
    private val UNREADABLE =
        listOf(
            "61>62",
            ":61",
            ":61>x",
            ":61>62>63",
            ":61>%1",
            ":x>62",
            ":63,61>62",
            ":63-61>62",
            ":>62",
            ":61;b",
            ":/",
            ":61*>62",
            ":^ $>62",
        )
    private val CATEGORIES =
        listOf("en", "en-US", "la", "la-new", "gem-pro", "ase", "qsb-bma", "qsb-grc", "mul-tax", "tlh")

    private val SURROGATES = 0xD800..0xDFFF

    /** The characters up to U+FFFF that Unicode takes apart, which it did before any version still in use. */
    private val DECOMPOSED =
        (0xC0..0xFFFF)
            .filterNot { it in SURROGATES }
            .map { it.toChar().toString() }
            .filter { Normalizer.normalize(it, Normalizer.Form.NFD) != it }
    private val SYLLABLES = '\uAC00'..'\uD7A3'
    private const val SYLLABLE_STEP = 97
    private const val SAMPLE_STEP = 9

    /**
     * The blocks of accented Latin letters: Latin-1 Supplement to Latin Extended-B, and Extended Additional.
     */
    private val LATIN = (0x00DF..0x024F) + (0x1E00..0x1EFF)
    private val MARKS = '\u0300'..'\u036F'

    /** A long s with a dot, whose capital is that of an s with one. */
    private const val LONG_S = 'ẛ'

    private val pretty = Json { prettyPrint = true }

    /**
     * A catalog of one language, named with the plain letter of every accented one Unicode has in [LATIN],
     * and the accented ones to search for, in either case: what a package leaves out as an accent, letter by
     * letter.
     */
    private fun accents(): JsonObject {
        val plain = { letter: Char ->
            Normalizer.normalize(letter.toString(), Normalizer.Form.NFD).filterNot { it in MARKS }
        }
        val accented =
            LATIN.map { it.toChar() }
                .filter { it.lowercase() == it.toString() && plain(it) != it.toString() && it != LONG_S }
        val name = accented.joinToString("")
        return buildJsonObject {
            put(
                "catalog",
                JsonPrimitive("polyglossa\t1\nL\txx\t${accented.joinToString("", transform = plain)}\n"),
            )
            put(
                "searches",
                buildJsonObject {
                    listOf(name, name.uppercase()).forEach { put(it, strings(listOf("xx"))) }
                },
            )
        }
    }

    fun write(catalog: Catalog): String =
        pretty.encodeToString(
            JsonElement.serializer(),
            buildJsonObject {
                put("date", text(catalog.date))
                put(
                    "counts",
                    buildJsonObject {
                        put("languages", JsonPrimitive(catalog.languages.size))
                        put("families", JsonPrimitive(catalog.families.size))
                        put("scripts", JsonPrimitive(catalog.scripts.size))
                    },
                )
                put("languages", JsonArray(LANGUAGES.mapNotNull { catalog[it] }.map(::language)))
                put("families", JsonArray(FAMILIES.mapNotNull { catalog.family(it) }.map(::family)))
                put("scripts", JsonArray(SCRIPTS.mapNotNull { catalog.script(it) }.map(::script)))
                put(
                    "named",
                    buildJsonObject { NAMES.forEach { name -> put(name, text(catalog.named(name)?.code)) } },
                )
                put(
                    "searches",
                    buildJsonObject {
                        SEARCHES.forEach { name -> put(name, strings(catalog.search(name).map { it.code })) }
                    },
                )
                put("accents", accents())
                put("missing", strings(MISSING.filter { catalog[it] == null }))
                put(
                    "descents",
                    JsonArray(DESCENTS.mapNotNull { [code, other] -> descent(catalog, code, other) }),
                )
                put("within", JsonArray(WITHIN.mapNotNull { [code, other] -> within(catalog, code, other) }))
                put("tree", tree(Catalog.fromTsv(TREE)))
                put("titles", JsonArray(WORDS.mapNotNull { title(catalog, it) }))
                put("normalized", normalized(catalog))
                put("rules", ruled(Catalog.fromTsv(RULES)))
                put(
                    "categories",
                    buildJsonObject {
                        CATEGORIES.forEach { code -> put(code, text(catalog[code]?.categoryName)) }
                    },
                )
                put(
                    "detections",
                    JsonArray(
                        DETECTIONS.map { [code, text] ->
                            val language = code?.let { catalog[it] }
                            val script =
                                if (language != null) language.detectScript(text)
                                else catalog.detectScript(text)
                            buildJsonObject {
                                put("language", text(code))
                                put("text", JsonPrimitive(text))
                                put("script", text(script?.code))
                            }
                        }
                    ),
                )
            },
        ) + "\n"

    /**
     * Texts and their NFC, which is all stripping an English word does to it: every character Unicode takes
     * apart, and a sample of them with marks out of order. The syllables of Korean are a sample too.
     */
    private fun normalized(catalog: Catalog): JsonObject {
        val letters =
            DECOMPOSED.filterNot { it.single() in SYLLABLES } +
                (SYLLABLES step SYLLABLE_STEP).map { it.toString() }
        val marked =
            letters.filterIndexed { at, _ -> at % SAMPLE_STEP == 0 }.map { "$it\u0315\u0301\u0323\u0327" }
        return buildJsonObject {
            for (sample in listOf(letters, marked)) {
                val text = sample.joinToString("x", prefix = "x")
                put(text, text(catalog["en"]?.stripDiacritics(text)))
            }
        }
    }

    /** The line of a language with [rules] for its titles, and [scripts] it is written in. */
    private fun rules(code: String, rules: String, scripts: String = ""): String =
        "L\t$code\t$code\t\t\t\t$scripts\t\t\t\t\t$rules"

    private fun ruled(catalog: Catalog): JsonObject = buildJsonObject {
        put("catalog", JsonPrimitive(RULES))
        put("titles", JsonArray(RULED.mapNotNull { title(catalog, it) }))
        put("unreadable", strings(UNREADABLE.map { "polyglossa\t1\n${rules("xx", it)}\n" }))
    }

    private fun title(catalog: Catalog, word: Pair<String, String>): JsonObject? {
        val [code, text] = word
        val language = catalog[code] ?: return null
        return buildJsonObject {
            put("language", JsonPrimitive(code))
            put("text", JsonPrimitive(text))
            put("stripped", JsonPrimitive(language.stripDiacritics(text)))
            put("title", JsonPrimitive(language.entryTitle(text)))
        }
    }

    private fun language(language: Language): JsonObject = buildJsonObject {
        put("code", JsonPrimitive(language.code))
        put("name", JsonPrimitive(language.name))
        put("type", JsonPrimitive(language.type.word))
        put("wikidata", text(language.wikidata))
        put("family", text(language.family?.code))
        put("scripts", strings(language.scripts.map { it.code }))
        put("ancestors", strings(language.ancestors.map { it.code }))
        put("lineage", strings(language.lineage.map { it.code }))
        put("descendants", JsonPrimitive(language.descendants.size))
        put("aliases", strings(language.aliases))
        put("parent", text(language.parent?.code))
        put("full", JsonPrimitive(language.full.code))
        put("etymologyOnlyVarieties", strings(language.etymologyOnlyVarieties.map { it.code }))
        put(
            "varieties",
            buildJsonArray {
                language.varieties.forEach { variety ->
                    add(strings(listOf(variety.name) + variety.otherNames))
                }
            },
        )
    }

    private fun family(family: LanguageFamily): JsonObject = buildJsonObject {
        put("code", JsonPrimitive(family.code))
        put("name", JsonPrimitive(family.name))
        put("wikidata", text(family.wikidata))
        put("parent", text(family.parent?.code))
        put("protoLanguage", text(family.protoLanguage?.code))
        put("aliases", strings(family.aliases))
        put("languages", strings(family.languages.map { it.code }.sorted()))
        put("subfamilies", strings(family.subfamilies.map { it.code }))
        put("allLanguages", JsonPrimitive(family.allLanguages.size))
    }

    private fun descent(catalog: Catalog, code: String, other: String): JsonObject? {
        val language = catalog[code] ?: return null
        val ancestor = catalog[other] ?: return null
        return buildJsonObject {
            put("language", JsonPrimitive(code))
            put("ancestor", JsonPrimitive(other))
            put("descends", JsonPrimitive(language.isDescendedFrom(ancestor)))
        }
    }

    private fun within(catalog: Catalog, code: String, other: String): JsonObject? {
        val family = catalog.family(code) ?: return null
        val over = catalog.family(other) ?: return null
        return buildJsonObject {
            put("family", JsonPrimitive(code))
            put("other", JsonPrimitive(other))
            put("within", JsonPrimitive(family.isWithin(over)))
        }
    }

    /** Every language and family of [catalog] with what it leads to, and the catalog itself as text. */
    private fun tree(catalog: Catalog): JsonObject = buildJsonObject {
        put("catalog", JsonPrimitive(TREE))
        put(
            "languages",
            buildJsonObject {
                catalog.languages.forEach { language ->
                    put(
                        language.code,
                        buildJsonObject {
                            put("lineage", strings(language.lineage.map { it.code }))
                            put("descendants", strings(language.descendants.map { it.code }))
                            put("varieties", strings(language.etymologyOnlyVarieties.map { it.code }))
                        },
                    )
                }
            },
        )
        put(
            "families",
            buildJsonObject {
                catalog.families.forEach { family ->
                    put(
                        family.code,
                        buildJsonObject {
                            put("subfamilies", strings(family.subfamilies.map { it.code }))
                            put("allLanguages", strings(family.allLanguages.map { it.code }))
                            put(
                                "within",
                                strings(catalog.families.filter { family.isWithin(it) }.map { it.code }),
                            )
                        },
                    )
                }
            },
        )
    }

    private fun script(script: Script): JsonObject = buildJsonObject {
        put("code", JsonPrimitive(script.code))
        put("name", JsonPrimitive(script.name))
        put("wikidata", text(script.wikidata))
        put("system", text(script.system))
        put("aliases", strings(script.aliases))
        put("parent", text(script.parent?.code))
        put("direction", JsonPrimitive(script.direction.word))
        put("characters", JsonPrimitive(script.ranges.sumOf { it.count() }))
        put("ranges", JsonPrimitive(script.ranges.size))
        put("marks", JsonPrimitive(script.marks.sumOf { it.count() }))
        put(
            "localNames",
            buildJsonObject {
                script.localNames.entries
                    .sortedBy { it.key.code }
                    .forEach { [language, name] ->
                        put(language.code, JsonPrimitive(name))
                    }
            },
        )
    }

    private fun text(value: String?): JsonElement = value?.let(::JsonPrimitive) ?: JsonNull

    private fun strings(values: List<String>): JsonArray = JsonArray(values.map(::JsonPrimitive))
}
