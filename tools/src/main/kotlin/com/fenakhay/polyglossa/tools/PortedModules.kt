package com.fenakhay.polyglossa.tools

/**
 * Wiktionary's modules that strip diacritics by code of their own, which the library has as steps written by
 * hand, `LuaRules.MODULES`, and so would not follow when that code changes.
 */
internal object PortedModules {
    /** The revision of each module its steps were written from. */
    private val REVISIONS =
        mapOf(
            "ar-stripdiacritics" to 91615920L,
            "Syrc-stripdiacritics" to 88659719L,
            "Mand-stripdiacritics" to 88659701L,
            "ket-utils" to 96334177L,
            "lt-common" to 95995224L,
            "Hebr-common" to 88907885L,
            "Grek-common" to 91483024L,
            "Polyt-stripdiacritics" to 88659821L,
        )

    /** A warning for each module Wiktionary, which [expand] asks, has another revision of. */
    fun warnings(expand: (String) -> String): List<String> {
        val current =
            expand(REVISIONS.keys.joinToString(",") { "{{REVISIONID:Module:$it}}" }).split(',').map {
                it.trim().toLongOrNull()
            }
        return REVISIONS.entries.zip(current).mapNotNull { [module, revision] ->
            if (revision == null || revision == module.value) null
            else
                "Module:${module.key} is at revision $revision, and its steps in LuaRules.kt were written " +
                    "from ${module.value}: see whether they still do what it does"
        }
    }
}
