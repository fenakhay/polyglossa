package com.fenakhay.polyglossa

/**
 * The names and aliases of a catalog's languages, for [Catalog.search] to find in any case and without
 * accents.
 */
internal class NameSearch(catalog: Catalog) {

    private class Entry(val name: String, val language: Language)

    /** Every name, then every alias, in lower case, by what is left of it without accents. */
    private val entries: Map<String, List<Entry>> =
        catalog.languages
            .sortedWith(compareBy({ it.isEtymologyOnly }, { it.code }))
            .let { languages ->
                languages.map { Entry(it.name.lowercase(), it) } +
                    languages.flatMap { language ->
                        language.aliases.map { Entry(it.lowercase(), language) }
                    }
            }
            .groupBy { withoutAccents(it.name) }

    /** The languages that go by [name], those that spell it so before those that differ in accents. */
    fun find(name: String): List<Language> {
        val typed = name.trim().lowercase()
        val [same, others] = entries[withoutAccents(typed)].orEmpty().partition { it.name == typed }
        return (same + others).map { it.language }.distinctBy { it.code }
    }

    private companion object {
        /** The combining marks an accented letter can be written with, after the letter. */
        private val MARKS = '\u0300'..'\u036F'

        /**
         * Each lower-case Latin letter that Unicode takes to be another with an accent, after that other. It
         * is the same in every package, as Go, Rust and Kotlin cannot all ask Unicode, and
         * `spec/expectations.json` has them all.
         */
        private const val ACCENTED =
            "aàáâãäåāăąǎǟǡǻȁȃȧḁạảấầẩẫậắằẳẵặ bḃḅḇ cçćĉċčḉ dďḋḍḏḑḓ eèéêëēĕėęěȅȇȩḕḗḙḛḝẹẻẽếềểễệ fḟ " +
                "gĝğġģǧǵḡ hĥȟḣḥḧḩḫẖ iìíîïĩīĭįǐȉȋḭḯỉị jĵǰ kķǩḱḳḵ lĺļľḷḹḻḽ mḿṁṃ nñńņňǹṅṇṉṋ " +
                "oòóôõöōŏőơǒǫǭȍȏȫȭȯȱṍṏṑṓọỏốồổỗộớờởỡợ pṕṗ rŕŗřȑȓṙṛṝṟ sśŝşšșṡṣṥṧṩ tţťțṫṭṯṱẗ " +
                "uùúûüũūŭůűųưǔǖǘǚǜȕȗṳṵṷṹṻụủứừửữự vṽṿ wŵẁẃẅẇẉẘ xẋẍ yýÿŷȳẏẙỳỵỷỹ zźżžẑẓẕ æǣǽ øǿ ʒǯ"

        private val PLAIN: Map<Char, Char> =
            ACCENTED.split(' ').flatMap { letters -> letters.drop(1).map { it to letters.first() } }.toMap()

        /** [name], in lower case, with its accents left out. */
        private fun withoutAccents(name: String): String =
            name.filterNot { it in MARKS }.map { PLAIN[it] ?: it }.joinToString("")
    }
}
