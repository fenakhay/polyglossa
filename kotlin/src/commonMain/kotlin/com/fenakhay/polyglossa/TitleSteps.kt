package com.fenakhay.polyglossa

/**
 * Replacements made in a text one after another, as `catalog.tsv` writes them: how Wiktionary turns a word as
 * it is written into the title of its page.
 *
 * A step is one or more alternatives, tried in order at each character from the start of the text; the first
 * that matches is replaced, and the search goes on after it. Steps are joined by `/`, alternatives by `|`,
 * and an alternative is a pattern, `>` and what replaces it. A pattern is units joined by spaces:
 * - a set of characters in hexadecimal, in order, such as `41-5A,AA`, where `s` stands for every space and
 *   `p` for all punctuation, and which a `!` before it turns into every other character; then `?`, `*` or `+`
 *   for as many as there are, up to one, any number or at least one, or `~` for as few as will do;
 * - `^` and `$`, the start and the end of the text;
 * - `(` and `)` around a part the replacement can have;
 * - `%` and a set, where the character before is outside the set and the one after is in it, the ends of the
 *   text counting as the character `0`.
 *
 * A pattern needs at least one character to match. A replacement is characters, and `%1` for the first part
 * or `%0` for all of what matched.
 *
 * `300,301>` leaves out graves and acutes; `63 301>%0|301>` leaves out acutes but for the one on a `c`.
 *
 * @throws IllegalArgumentException when [written] is not of that form.
 */
internal class TitleSteps(val written: String) {
    private val steps: List<List<Alternative>> =
        if (written.isEmpty()) emptyList()
        else written.split('/').map { step -> step.split('|').map(::Alternative) }

    /** [text] after every step, with [prepare] done to it before each. */
    fun apply(text: List<Int>, prepare: (List<Int>) -> List<Int>): List<Int> =
        steps.fold(text) { points, step -> replaced(prepare(points), step) }

    private fun replaced(text: List<Int>, step: List<Alternative>): List<Int> {
        val result = mutableListOf<Int>()
        var at = 0
        while (at < text.size) {
            val end = step.firstNotNullOfOrNull { it.replace(text, at, result) }
            if (end == null) result += text[at++] else at = end
        }
        return result
    }

    override fun equals(other: Any?): Boolean = other is TitleSteps && written == other.written

    override fun hashCode(): Int = written.hashCode()

    /** One pattern and what replaces it. */
    private class Alternative(written: String) {
        private val units: List<Piece>
        private val replacement: List<String>
        private val parts: Int

        init {
            val [pattern, into] = written.split('>').also { require(it.size == 2) { "no steps: $written" } }
            var opened = 0
            units =
                pattern.split(' ').map { unit ->
                    if (unit == "(") opened++
                    Piece.of(unit, opened)
                }
            require(units.any { it is Piece.Run && it.least > 0 }) {
                "a pattern that nothing matches: $written"
            }
            parts = opened
            replacement = if (into.isEmpty()) emptyList() else into.split(' ')
            replacement.forEach { part ->
                val known =
                    if (part.startsWith('%')) part.drop(1).toIntOrNull()?.let { it <= parts } else null
                require(known ?: (part.toIntOrNull(HEX) != null)) { "no replacement: $written" }
            }
        }

        /** Adds what replaces a match in [text] at [start] to [result], and gives the end of the match. */
        fun replace(text: List<Int>, start: Int, result: MutableList<Int>): Int? {
            val bounds = IntArray(2 * (parts + 1))
            val end = Match(units, text, bounds).end(0, start)
            if (end == NONE) return null
            bounds[0] = start
            bounds[1] = end
            for (part in replacement) {
                if (part.startsWith('%')) {
                    val at = 2 * part.drop(1).toInt()
                    result += text.subList(bounds[at], bounds[at + 1])
                } else {
                    result += part.toInt(HEX)
                }
            }
            return end
        }
    }

    /** One try at matching [units] in [text], which writes where each part starts and ends in [bounds]. */
    private class Match(val units: List<Piece>, val text: List<Int>, val bounds: IntArray) {

        /** Where a match of the units from [index] on that starts at [at] ends, or -1. */
        fun end(index: Int, at: Int): Int {
            val unit = units.getOrNull(index) ?: return at
            return when (unit) {
                is Piece.Start -> if (at == 0) end(index + 1, at) else NONE
                is Piece.End -> if (at == text.size) end(index + 1, at) else NONE
                is Piece.Bound -> {
                    bounds[unit.at] = at
                    end(index + 1, at)
                }
                is Piece.Edge -> {
                    val before = if (at == 0) 0 else text[at - 1]
                    val after = if (at == text.size) 0 else text[at]
                    if (before !in unit.set && after in unit.set) end(index + 1, at) else NONE
                }
                is Piece.Run -> run(unit, index, at)
            }
        }

        private fun run(unit: Piece.Run, index: Int, at: Int): Int {
            var most = 0
            while (most < unit.most && at + most < text.size && text[at + most] in unit.set) most++
            val counts = if (unit.lazy) unit.least..most else most downTo unit.least
            return counts.firstNotNullOfOrNull { count -> end(index + 1, at + count).takeIf { it != NONE } }
                ?: NONE
        }
    }

    /** One unit of a pattern. */
    private sealed interface Piece {
        data object Start : Piece

        data object End : Piece

        /** The start or the end of a part, the place of which goes [at] in the bounds. */
        class Bound(val at: Int) : Piece

        class Edge(val set: Characters) : Piece

        class Run(val set: Characters, val least: Int, val most: Int, val lazy: Boolean) : Piece

        companion object {
            /** The unit [written] is, where [part] is the part that was opened last. */
            fun of(written: String, part: Int): Piece =
                when {
                    written == "^" -> Start
                    written == "$" -> End
                    written == "(" -> Bound(2 * part)
                    written == ")" -> Bound(2 * part + 1)
                    written.startsWith('%') -> Edge(Characters(written.drop(1)))
                    else -> {
                        val set = Characters(written.trimEnd('?', '*', '+', '~'))
                        when (written.lastOrNull()) {
                            '?' -> Run(set, 0, 1, lazy = false)
                            '*' -> Run(set, 0, Int.MAX_VALUE, lazy = false)
                            '+' -> Run(set, 1, Int.MAX_VALUE, lazy = false)
                            '~' -> Run(set, 0, Int.MAX_VALUE, lazy = true)
                            else -> Run(set, 1, 1, lazy = false)
                        }
                    }
                }
        }
    }

    /** A set of characters. */
    private class Characters(written: String) {
        private val negated = written.startsWith('!')
        private val spaces: Boolean
        private val punctuation: Boolean
        private val ranges: List<IntRange>

        init {
            val members = written.removePrefix("!").split(',')
            require(members != listOf("")) { "no characters" }
            spaces = SPACES in members
            punctuation = PUNCTUATION in members
            ranges =
                CatalogTable.ranges(members.filter { it != SPACES && it != PUNCTUATION }.joinToString(","))
            require(
                ranges.all { it.first <= it.last } && ranges.zipWithNext().all { [a, b] -> a.last < b.first }
            ) {
                "characters out of order: $written"
            }
        }

        operator fun contains(point: Int): Boolean =
            negated !=
                (ranges.holds(point) ||
                    (spaces && isSpace(point)) ||
                    (punctuation && Normalization.isPunctuation(point)))
    }

    private companion object {
        const val HEX = 16
        const val NONE = -1
        const val SPACES = "s"
        const val PUNCTUATION = "p"
    }
}

/**
 * How one language's words become titles: [TitleSteps] for the scripts it names, and others for any script.
 *
 * It is written as those of each script after its code and a colon, those for any script after a colon alone,
 * joined by semicolons: `Cyrl:300,301>;Latn:304>`.
 *
 * @throws IllegalArgumentException when [written] is not of that form.
 */
internal class TitleRules(val written: String) {
    private val steps: Map<String, TitleSteps> =
        written.split(';').associate { variant ->
            require(':' in variant) { "no steps for a script: $variant" }
            variant.substringBefore(':') to TitleSteps(variant.substringAfter(':'))
        }

    /** The steps for any script, if there are any. */
    val common: TitleSteps?
        get() = steps[""]

    /**
     * The steps for the script with [code], if there are any; Traditional and Simplified Han have those of
     * Han.
     */
    fun forScript(code: String): TitleSteps? =
        steps[code].takeIf { code.isNotEmpty() } ?: steps[HAN].takeIf { code.startsWith("Han") }

    override fun equals(other: Any?): Boolean = other is TitleRules && written == other.written

    override fun hashCode(): Int = written.hashCode()

    private companion object {
        const val HAN = "Hani"
    }
}
