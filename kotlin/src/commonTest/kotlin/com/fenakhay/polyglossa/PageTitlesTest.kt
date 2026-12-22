package com.fenakhay.polyglossa

import io.kotest.matchers.shouldBe
import io.kotest.matchers.string.shouldContain
import kotlin.test.Test
import kotlin.test.assertFailsWith

/** Words made into titles by Wiktionary's rules, and those rules read from what it exports. */
class PageTitlesTest {

    private fun catalog(
        languages: String,
        scripts: String = """{"Latn":{"1":"Latin","ranges":[65,90,97,122]}}""",
    ) = Catalog.fromExports(languages, "{}", "{}", "{}", scripts, "{}")

    /** What a language with [rule] as its `strip_diacritics` makes of [text]. */
    private fun stripped(rule: String, text: String): String =
        catalog("""{"xx":{"1":"Example","4":"Latn","strip_diacritics":$rule}}""")["xx"]!!.stripDiacritics(
            text
        )

    @Test
    fun `titles are worked out on every platform`() {
        Language.of("la").stripDiacritics("amō") shouldBe "amo"
        Language.of("la-new").stripDiacritics("amō") shouldBe "amo"
        Language.of("ru").stripDiacritics("ёлка моя\u0301") shouldBe "ёлка моя"
        Language.of("fr").stripDiacritics("e\u0301te\u0301") shouldBe "été"
        Language.of("ar").stripDiacritics("كِتَاب") shouldBe "كتاب"
        Language.of("es").stripDiacritics(" ¿Qué tal? ") shouldBe "Qué tal"
        Language.of("en").stripDiacritics("?!") shouldBe "?!"
        Language.of("ko").stripDiacritics("한국어") shouldBe "한국어"
        Language.of("la").entryTitle("*amō") shouldBe "Reconstruction:Latin/amo"
        Language.of("ine-pro").entryTitle("*wódr̥") shouldBe "Reconstruction:Proto-Indo-European/wódr̥"
        Language.of("tlh").entryTitle("Qapla'") shouldBe "Appendix:Klingon/Qapla'"
        Language.of("mul").entryTitle("C#") shouldBe "Unsupported titles/C`num`"
        Language.of("en").categoryName shouldBe "English language"
        Language.of("en-US").categoryName shouldBe "American English"
    }

    @Test
    fun `replacements and marks to leave out are read from an export`() {
        stripped("""{"from":["ā","x(.)"],"to":["a","%1%%"]}""", "bāxyz") shouldBe "bay%z"
        stripped("""{"from":["l'","^q"],"to":["l"]}""", "ql'q") shouldBe "lq"
        stripped("""{"from":["[cs]"],"to":[{"c":"k","s":"z"}]}""", "cats") shouldBe "katz"
        stripped("""{"from":["a","b","c"],"to":{"1":"x","3":"z"}}""", "abc") shouldBe "xz"
        stripped("""{"remove_diacritics":"\u0304\u0301","remove_exceptions":["é"]}""", "āéí") shouldBe "aéi"
        stripped("""{"Latn":{"from":["a"],"to":["b"]},"from":["b"],"to":["c"]}""", "ab") shouldBe "cc"
        stripped("""{"Cyrl":{"from":["a"],"to":["b"]}}""", "ab") shouldBe "ab"
        stripped("\"lt-common\"", "la\u0303bas") shouldBe "labas"
        stripped("false", "ā") shouldBe "ā"
        stripped("null", "ā") shouldBe "ā"
    }

    @Test
    fun `a script's own rules are for languages with none for it and its fixes for every one`() {
        val scripts =
            """{"Latn":{"1":"Latin","ranges":[65,90,97,122],"strip_diacritics":{"remove_diacritics":"\u0304"},
               "normalizationFixes":{"from":["vv"],"to":["w"]}}}"""
        val read =
            catalog(
                """{"a":{"1":"A","4":"Latn"},"b":{"1":"B","4":"Latn","strip_diacritics":{"from":["o"],"to":["u"]}},
                   "c":{"1":"C","4":"Latn","strip_diacritics":{"Latn":false}}}""",
                scripts,
            )

        for (catalog in listOf(read, Catalog.fromTsv(read.toTsv()))) {
            catalog["a"]?.stripDiacritics("vvōrd") shouldBe "word"
            catalog["b"]?.stripDiacritics("vvōrd") shouldBe "wūrd"
            catalog["c"]?.stripDiacritics("vvōrd") shouldBe "wōrd"
        }
        Catalog.fromTsv(read.toTsv()).languages shouldBe read.languages
        Catalog.fromTsv(read.toTsv()).scripts shouldBe read.scripts
    }

    @Test
    fun `a rule that cannot be read is an error that names its language`() {
        for ([rule, reason] in
            mapOf(
                "\"new-module\"" to "Module:new-module is code nobody has ported",
                "3" to "not a rule: 3",
                """{"from":["%b()"]}""" to "a pattern nobody has ported: %b()",
                """{"from":["%l"]}""" to "a pattern nobody has ported: %l",
                """{"from":["()a"]}""" to "a part for a place: ()a",
                """{"from":["[ab"]}""" to "a pattern cut short: [ab",
                """{"from":["a"],"to":["%1"]}""" to "%1",
                """{"from":["a*"],"to":["b"]}""" to "",
                """{"from":["ab"],"to":[{"ab":"c"}]}""" to "a table replaces more than one character: ab",
                """[{"from":["a"]}]""" to "not a rule",
            )) {
            val error = assertFailsWith<IllegalArgumentException>(rule) { stripped(rule, "a") }
            error.message.orEmpty() shouldContain "cannot read how the language xx strips diacritics"
            error.message.orEmpty() shouldContain reason
        }
    }

    @Test
    fun `patterns are read as units of steps`() {
        LuaPattern("^a+b-c?$").units shouldBe "^ 61+ 62~ 63? $"
        LuaPattern("a^\$b").units shouldBe "61 5E 24 62"
        LuaPattern("([^%s%p-])%.").units shouldBe "( !2D,s,p ) 2E"
        LuaPattern("[c-ea%-]").units shouldBe "2D,61,63-65"
        LuaPattern("%f[%z%s].*").units shouldBe "%0,s 0-10FFFF*"
        LuaPattern("[]a]%w").units shouldBe "5D,61 !s,p"
    }
}
