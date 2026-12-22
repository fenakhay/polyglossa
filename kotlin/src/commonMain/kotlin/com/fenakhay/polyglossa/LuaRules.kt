package com.fenakhay.polyglossa

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

/**
 * Turns the rules Wiktionary strips diacritics by, `strip_diacritics` in its data modules, into [TitleRules]
 * and [TitleSteps].
 *
 * A rule there is a table of Lua patterns, `from`, with what replaces each, `to`, and of the characters to
 * leave out, `remove_diacritics`, but for some, `remove_exceptions`; or a table of those by script; or the
 * name of a module, whose code [MODULES] has as steps. A rule this cannot read is an error, so that no title
 * is ever worked out by half a rule.
 */
internal object LuaRules {
    /** Every mark of Arabic that `Module:ar-stripdiacritics` leaves out. */
    private const val ARABIC = "64B-652,656,657,670,6DF-6E1,8F0-8F2"
    private const val HEBREW = "307,308,34F,591-5BD,5BF,5C1,5C2,5C4,5C5,5C7,200C,200D,FB1E"
    private const val HEBREW_PUNCTUATION = "27>5F3|22>5F4|2D>5BE|7C>5C0"
    private const val WORD = "!s,p"
    private const val GREEK =
        "2B9,2BC,1FBD,1FBF,2019>27|303>342|312>314|251>3B1|A7B5>3B2|263>3B3|1E9F>3B4|25B>3B5|2C75>370|" +
            "2C76>371|196>399|269>3B9|138>3BA|A7DB>3BB|B5>3BC|1A9>3A3|28A,28B>3C5|278>3C6|A7B3>3A7|" +
            "AB53>3C7|A7B7>3C9|DE>3F7|FE>3F8"

    /**
     * What the code of each module does, as steps. A module that has changed since this was written from it
     * is reported by the tool that records the catalog, which knows the revision of each.
     */
    val MODULES: Map<String, String> =
        mapOf(
            "ar-stripdiacritics" to "^ 671 $>%0|671>627/^ 640? $ARABIC $>%0|640,$ARABIC>",
            "Syrc-stripdiacritics" to "303,304,307,308,323,32E,330,331,711,730-74A>",
            "Mand-stripdiacritics" to "2D,640,859-85B>",
            "ket-utils" to
                "410,415,416,418,423,430,435,436,438,443 306>%0|413,41A,433,43A 301>%0|B7,300,301,304,306>/" +
                    "44C 438 306>%0|44C ( 435,438,44A,44B )>%1/28 0-10FFFF~ 29>",
            "lt-common" to "300,301,303>/( 69,6A 328? ) 307>%1|131 ( 328? ) 307>69 %1|237 ( 328? ) 307>6A %1",
            "Hebr-common" to "$HEBREW>/$HEBREW_PUNCTUATION",
            "Grek-common" to GREEK,
            "Polyt-stripdiacritics" to
                "$GREEK/304,306,35C>/300 $WORD* s+ $WORD>%0|300>301/" +
                    "( 3A1,3C1 ) 313? ( 3A1,3C1 ) 314?>%1 %2",
        )

    /** The languages whose Hebrew `Module:Hebr-common` leaves pointed, and what it does to it instead. */
    private val POINTED = setOf("yi", "itk", "lad", "lsd", "fro", "und")
    private const val POINTED_HEBREW =
        "$HEBREW_PUNCTUATION|5B0 5B6>5B1|5B0 5B7>5B2|5B0 5B8,5C7>5B3|59C 59C>59E|5A5 5A5>5A6|5A0 5A9>59F/" +
            "5D5 $HEBREW* 5BA>%0|5BA>5B9"

    /** The rules of the language with [code], where [scripts] are the codes of the scripts there are. */
    fun language(code: String, rule: JsonElement?, scripts: Set<String>): TitleRules? =
        reading("language $code") {
            val variants = mutableMapOf<String, String>()
            if (rule is JsonObject) {
                require("1" !in rule) { "it has steps for scripts it does not name" }
                rule.filterKeys { it in scripts }.forEach { [script, own] -> variants[script] = steps(own) }
            }
            if (rule !is JsonObject || rule.keys.any { it in FIELDS }) {
                if (rule != null && rule !is JsonNull) variants[""] = steps(rule)
            }
            if (code in POINTED && "" !in variants && "Hebr" !in variants) variants["Hebr"] = POINTED_HEBREW
            if (variants.isEmpty()) null
            else
                TitleRules(variants.entries.sortedBy { it.key }.joinToString(";") { "${it.key}:${it.value}" })
        }

    /** The steps of the script with [code] for a language that has none for it. */
    fun script(code: String, rule: JsonElement?): TitleSteps? =
        reading("script $code") {
            if (rule == null || rule is JsonNull) null
            else steps(rule).takeIf { it.isNotEmpty() }?.let(::TitleSteps)
        }

    /** The replacements the script with [code] wants made whatever the language: its `normalizationFixes`. */
    fun fixes(code: String, rule: JsonElement?): TitleSteps? =
        reading("script $code") {
            (rule as? JsonObject)
                ?.let { replacements(it) { text -> text } }
                ?.takeIf { it.isNotEmpty() }
                ?.let { TitleSteps(it.joinToString("/")) }
        }

    private fun <T> reading(what: String, read: () -> T): T =
        try {
            read()
        } catch (e: IllegalArgumentException) {
            throw IllegalArgumentException("cannot read how the $what strips diacritics: ${e.message}", e)
        }

    private fun steps(rule: JsonElement): String =
        when {
            rule is JsonObject ->
                (replacements(rule, ::decomposed) + listOfNotNull(removal(rule))).joinToString("/")
            rule is JsonPrimitive && rule.isString ->
                requireNotNull(MODULES[rule.content]) { "Module:${rule.content} is code nobody has ported" }
            rule is JsonPrimitive && rule.booleanOrNull == false -> ""
            else -> throw IllegalArgumentException("not a rule: $rule")
        }

    private fun replacements(rule: JsonObject, normalize: (String) -> String): List<String> {
        val into = rule["to"]
        return strings(rule["from"]).mapIndexed { at, from ->
            val pattern = LuaPattern(normalize(from)).units
            when (val to = item(into, at)) {
                null -> "$pattern>"
                is JsonObject -> {
                    require(' ' !in pattern) { "a table replaces more than one character: $from" }
                    to.entries
                        .groupBy({ content(it.value) }, { points(normalize(it.key)).single() })
                        .entries
                        .joinToString("|") { [text, keys] ->
                            "${CatalogTable.hex(rangesOf(keys))}>${hex(text)}"
                        }
                }
                else -> "$pattern>${replacement(normalize(content(to)))}"
            }
        }
    }

    private fun removal(rule: JsonObject): String? {
        val marks = rule["remove_diacritics"]?.let(::content) ?: return null
        val kept = strings(rule["remove_exceptions"]).map { "${LuaPattern(decomposed(it)).units}>%0" }
        return (kept + "${LuaPattern("[$marks]").units}>").joinToString("|")
    }

    /**
     * The item of a Lua list at [at], counted from 0: `Module:JSON data` writes one with gaps as an object.
     */
    private fun item(list: JsonElement?, at: Int): JsonElement? =
        when (list) {
            is JsonArray -> list.getOrNull(at)
            is JsonObject -> list["${at + 1}"]
            else -> null
        }

    private fun strings(list: JsonElement?): List<String> = (list as? JsonArray).orEmpty().map(::content)

    private fun content(element: JsonElement): String {
        require(element is JsonPrimitive && element.isString) { "not text: $element" }
        return element.content
    }

    /** [text], which replaces a match and may have parts of it in, as `%1`, in the form of [TitleSteps]. */
    private fun replacement(text: String): String {
        val points = points(text)
        val parts = mutableListOf<String>()
        var at = 0
        while (at < points.size) {
            val next = points.getOrNull(at + 1)?.toChar()
            if (points[at] == '%'.code && next != null) {
                parts += if (next.isDigit()) "%$next" else hex(next.toString())
                at += 2
            } else {
                parts += points[at++].toString(HEX).uppercase()
            }
        }
        return parts.joinToString(" ")
    }

    private fun hex(text: String): String = points(text).joinToString(" ") { it.toString(HEX).uppercase() }

    private fun points(text: String): List<Int> = buildList { text.forEachCodePoint { add(it) } }

    private fun decomposed(text: String): String = buildString {
        Normalization.decompose(points(text)).forEach { appendCodePoint(it) }
    }

    private val FIELDS = setOf("from", "to", "remove_diacritics", "remove_exceptions")
    private const val HEX = 16
}

/**
 * A Lua pattern as [units] of [TitleSteps].
 *
 * @throws IllegalArgumentException when [pattern] has something that form has not, such as `%b()`.
 */
internal class LuaPattern(private val pattern: String) {
    private val points = buildList { pattern.forEachCodePoint { add(it) } }
    private var at = 0

    val units: String = buildList { while (at < points.size) add(unit()) }.joinToString(" ")

    private fun unit(): String {
        val first = at
        val char = take()
        return when {
            char == '^'.code && first == 0 -> "^"
            char == '$'.code && at == points.size -> "$"
            char == '('.code -> {
                require(peek() != ')'.code) { "a part for a place: $pattern" }
                "("
            }
            char == ')'.code -> ")"
            char == '%'.code && peek() == 'f'.code -> {
                at++
                require(take() == '['.code) { "no set after %f: $pattern" }
                "%${set()}"
            }
            else -> {
                val set =
                    when (char) {
                        '['.code -> set()
                        '.'.code -> ANY
                        '%'.code -> escaped().ifEmpty { throw unknown() }
                        else -> hex(char)
                    }
                set + quantifier()
            }
        }
    }

    private fun quantifier(): String {
        val written = peek().toChar()
        if (peek() < 0 || written !in "?*+-") return ""
        at++
        return if (written == '-') "~" else written.toString()
    }

    /** What stands for the escape that is read next: a class or the character itself. */
    private fun escaped(): String =
        when (val char = take().toChar()) {
            's' -> "s"
            'p' -> "p"
            'z' -> "0"
            'w' -> "!s,p"
            in 'a'..'z',
            in 'A'..'Z',
            in '0'..'9' -> throw unknown()
            else -> hex(char.code)
        }

    /** The set read next, its opening bracket behind. */
    private fun set(): String {
        val negated = peek() == '^'.code
        if (negated) at++
        val classes = mutableListOf<String>()
        val members = mutableListOf<IntRange>()
        do {
            val char = take()
            if (char == '%'.code) {
                val member = escaped()
                if (member == "s" || member == "p") classes += member
                else
                    members +=
                        CatalogTable.ranges(member.also { require('!' !in it) { "%w in a set: $pattern" } })
            } else if (peek() == '-'.code && points.getOrNull(at + 1) != ']'.code) {
                at++
                members += char..take()
            } else {
                members += char..char
            }
        } while (peek() != ']'.code)
        at++
        return (if (negated) "!" else "") +
            (listOf(CatalogTable.hex(Catalog.joined(members))) + classes)
                .filter { it.isNotEmpty() }
                .joinToString(",")
    }

    private fun peek(): Int = points.getOrElse(at) { -1 }

    private fun take(): Int =
        points.getOrElse(at++) { throw IllegalArgumentException("a pattern cut short: $pattern") }

    private fun unknown() = IllegalArgumentException("a pattern nobody has ported: $pattern")

    private fun hex(point: Int): String = point.toString(HEX).uppercase()

    private companion object {
        const val HEX = 16
        const val ANY = "0-10FFFF"
    }
}
