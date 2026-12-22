package com.fenakhay.polyglossa.tools

import kotlin.io.path.Path
import kotlin.io.path.writeText

/** Writes Unicode's normalization data, downloaded from unicode.org, to the file [args] names. */
public fun main(args: Array<String>) {
    val data = Unihan.file("UnicodeData.txt").decodeToString()
    val exclusions = Unihan.file("CompositionExclusions.txt").decodeToString()
    Path(args.single()).writeText(Normalizations.write(data, exclusions))
}

/**
 * Unicode's normalization data as `data/normalization.tsv` has it, for the packages whose language has no
 * normalization of its own: Kotlin, Go and Rust.
 *
 * It is made once for each version of Unicode, not with the catalog: characters Unicode has already never
 * normalize otherwise than they do.
 */
internal object Normalizations {
    private const val HEX = 16
    private const val POINT = 0
    private const val CATEGORY = 2
    private const val COMBINING_CLASS = 3
    private const val DECOMPOSITION = 5

    /** The table for [data], `UnicodeData.txt`, and [exclusions], `CompositionExclusions.txt`. */
    fun write(data: String, exclusions: String): String {
        val rows = data.lines().filter { it.isNotEmpty() }.map { it.split(';') }
        val classes = rows.associate { point(it[POINT]) to it[COMBINING_CLASS].toInt() }
        val decompositions =
            rows
                .filter { it[DECOMPOSITION].isNotEmpty() && '<' !in it[DECOMPOSITION] }
                .associate { point(it[POINT]) to it[DECOMPOSITION] }
        val apart =
            exclusions
                .lines()
                .map { it.substringBefore('#').trim() }
                .filter { it.isNotEmpty() }
                .map(::point) +
                decompositions
                    .filter { [_, parts] -> (classes[point(parts.substringBefore(' '))] ?: 0) != 0 }
                    .keys
        val punctuation = rows.filter { it[CATEGORY].startsWith("P") }.map { point(it[POINT]) }
        return buildString {
            appendLine("unicode\t${Unihan.VERSION}")
            for (run in ranges(decompositions.keys)) {
                val parts =
                    run.joinToString(",") { point ->
                        decompositions.getValue(point).split(' ').joinToString(" ") { hex(point(it)) }
                    }
                appendLine("D\t${hex(run.first)}\t$parts")
            }
            classes.entries
                .filter { it.value != 0 }
                .groupBy({ it.value }, { it.key })
                .toSortedMap()
                .forEach { [order, points] -> appendLine("C\t$order\t${written(points)}") }
            appendLine("X\t${written(apart)}")
            appendLine("P\t${written(punctuation)}")
        }
    }

    private fun ranges(points: Collection<Int>): List<IntRange> =
        points.distinct().sorted().fold(mutableListOf()) { ranges, point ->
            val last = ranges.lastOrNull()
            if (last != null && last.last + 1 == point) ranges[ranges.lastIndex] = last.first..point
            else ranges += point..point
            ranges
        }

    private fun written(points: Collection<Int>): String =
        ranges(points).joinToString(",") {
            if (it.first == it.last) hex(it.first) else "${hex(it.first)}-${hex(it.last)}"
        }

    private fun point(written: String): Int = written.toInt(HEX)

    private fun hex(point: Int): String = point.toString(HEX).uppercase()
}
