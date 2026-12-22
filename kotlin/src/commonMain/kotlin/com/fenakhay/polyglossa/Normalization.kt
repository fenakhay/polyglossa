package com.fenakhay.polyglossa

/**
 * Unicode's canonical decomposition and composition, NFD and NFC, which not every platform Kotlin runs on
 * has, and which of its characters are punctuation, from `data/normalization.tsv`.
 *
 * That file has, tab-separated, runs of characters with their decompositions (`D`, the first character, then
 * the decomposition of it and each after it), combining classes (`C`, the class, then its characters), the
 * characters composition leaves apart (`X`) and punctuation (`P`), all in hexadecimal.
 */
internal object Normalization {
    private const val HEX = 16

    /** The first character that has a decomposition, and the first combining mark. */
    private const val FIRST_DECOMPOSED = 0xC0
    private const val FIRST_MARK = 0x300

    private const val SYLLABLES = 0xAC00
    private const val LEADS = 0x1100
    private const val VOWELS = 0x1161
    private const val TRAILS = 0x11A7
    private const val LEAD_COUNT = 19
    private const val VOWEL_COUNT = 21
    private const val TRAIL_COUNT = 28
    private const val SYLLABLE_COUNT = LEAD_COUNT * VOWEL_COUNT * TRAIL_COUNT

    private class Table(text: String) {
        val decompositions = mutableMapOf<Int, List<Int>>()
        val classes = mutableMapOf<Int, Int>()
        val compositions = mutableMapOf<Pair<Int, Int>, Int>()
        var punctuation = emptyList<IntRange>()

        init {
            var apart = emptyList<IntRange>()
            for (line in text.lineSequence()) {
                val cells = line.split('\t')
                when (cells.first()) {
                    "D" -> {
                        val first = cells[1].toInt(HEX)
                        cells[2].split(',').forEachIndexed { at, written ->
                            decompositions[first + at] = written.split(' ').map { it.toInt(HEX) }
                        }
                    }
                    "C" ->
                        CatalogTable.ranges(cells[2]).forEach { range ->
                            range.forEach { classes[it] = cells[1].toInt() }
                        }
                    "X" -> apart = CatalogTable.ranges(cells[1])
                    "P" -> punctuation = CatalogTable.ranges(cells[1])
                }
            }
            for ([composed, parts] in decompositions) {
                if (parts.size == 2 && !apart.holds(composed)) compositions[parts[0] to parts[1]] = composed
            }
        }
    }

    private val table by lazy { Table(BUNDLED_NORMALIZATION.joinToString("")) }

    /** Whether [point] is punctuation, in one of Unicode's categories in `P`. */
    fun isPunctuation(point: Int): Boolean = table.punctuation.holds(point)

    /** [points] in NFD: each character taken apart, and its marks in Unicode's order. */
    fun decompose(points: List<Int>): List<Int> {
        if (points.all { it < FIRST_DECOMPOSED }) return points
        val apart = mutableListOf<Int>()
        points.forEach { decomposeInto(apart, it) }
        for (at in 1 until apart.size) {
            val point = apart[at]
            val order = classOf(point)
            var to = at
            while (order > 0 && to > 0 && classOf(apart[to - 1]) > order) {
                apart[to] = apart[to - 1]
                to--
            }
            apart[to] = point
        }
        return apart
    }

    private fun decomposeInto(apart: MutableList<Int>, point: Int) {
        val syllable = point - SYLLABLES
        val parts = table.decompositions[point]
        when {
            syllable in 0 until SYLLABLE_COUNT -> {
                apart += LEADS + syllable / (VOWEL_COUNT * TRAIL_COUNT)
                apart += VOWELS + syllable % (VOWEL_COUNT * TRAIL_COUNT) / TRAIL_COUNT
                if (syllable % TRAIL_COUNT != 0) apart += TRAILS + syllable % TRAIL_COUNT
            }
            parts != null -> parts.forEach { decomposeInto(apart, it) }
            else -> apart += point
        }
    }

    /** [points], as [decompose] gives them, in NFC. */
    fun compose(points: List<Int>): List<Int> {
        if (points.all { it < FIRST_MARK }) return points
        val composed = mutableListOf<Int>()
        var starter = -1
        var last = 0
        for (point in points) {
            val order = classOf(point)
            val adjacent = starter == composed.lastIndex
            val whole =
                if (starter >= 0 && (adjacent || (last in 1 until order))) pair(composed[starter], point)
                else null
            if (whole != null) {
                composed[starter] = whole
                continue
            }
            composed += point
            if (order == 0) starter = composed.lastIndex
            last = order
        }
        return composed
    }

    private fun pair(first: Int, second: Int): Int? {
        val lead = first - LEADS
        val vowel = second - VOWELS
        val syllable = first - SYLLABLES
        val trail = second - TRAILS
        return when {
            lead in 0 until LEAD_COUNT && vowel in 0 until VOWEL_COUNT ->
                SYLLABLES + (lead * VOWEL_COUNT + vowel) * TRAIL_COUNT
            syllable in 0 until SYLLABLE_COUNT &&
                syllable % TRAIL_COUNT == 0 &&
                trail in 1 until TRAIL_COUNT -> first + trail
            else -> table.compositions[first to second]
        }
    }

    private fun classOf(point: Int): Int = if (point < FIRST_MARK) 0 else table.classes[point] ?: 0
}
