package com.fenakhay.polyglossa

import io.kotest.assertions.throwables.shouldThrow
import io.kotest.matchers.shouldBe
import java.io.File
import kotlin.test.Test
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** The bundled catalog answers as `spec/expectations.json` says, as every other package must too. */
class ParityTest {

    private val spec = Json.parseToJsonElement(File("../spec/expectations.json").readText()).jsonObject
    private val catalog = Catalog.BUNDLED

    private fun JsonElement.text(): String? =
        (this as? JsonPrimitive)?.takeIf { this !is JsonNull }?.contentOrNull

    private fun JsonElement.texts(): List<String> = jsonArray.mapNotNull { it.text() }

    @Test
    fun `the counts the date the misses and the names are as the spec says`() {
        val counts = spec.getValue("counts").jsonObject
        catalog.date shouldBe spec.getValue("date").text()
        catalog.languages.size shouldBe counts.getValue("languages").jsonPrimitive.int
        catalog.families.size shouldBe counts.getValue("families").jsonPrimitive.int
        catalog.scripts.size shouldBe counts.getValue("scripts").jsonPrimitive.int
        spec.getValue("missing").texts().forEach { catalog[it] shouldBe null }
        spec.getValue("named").jsonObject.forEach { [name, code] ->
            catalog.named(name)?.code shouldBe code.text()
        }
        spec.getValue("searches").jsonObject.forEach { [name, codes] ->
            catalog.search(name).map { it.code } shouldBe codes.texts()
        }
        val accents = spec.getValue("accents").jsonObject
        val accented = Catalog.fromTsv(checkNotNull(accents.getValue("catalog").text()))
        accents.getValue("searches").jsonObject.forEach { [name, codes] ->
            accented.search(name).map { it.code } shouldBe codes.texts()
        }
    }

    @Test
    fun `every sampled language has the fields and links the spec gives it`() {
        for (expected in spec.getValue("languages").jsonArray.map { it.jsonObject }) {
            val language = checkNotNull(catalog[checkNotNull(expected.getValue("code").text())])
            language.name shouldBe expected.getValue("name").text()
            word(language.type) shouldBe expected.getValue("type").text()
            language.wikidata shouldBe expected.getValue("wikidata").text()
            language.family?.code shouldBe expected.getValue("family").text()
            language.scripts.map { it.code } shouldBe expected.getValue("scripts").texts()
            language.ancestors.map { it.code } shouldBe expected.getValue("ancestors").texts()
            language.lineage.map { it.code } shouldBe expected.getValue("lineage").texts()
            language.descendants.size shouldBe expected.getValue("descendants").jsonPrimitive.int
            language.aliases shouldBe expected.getValue("aliases").texts()
            language.parent?.code shouldBe expected.getValue("parent").text()
            language.full.code shouldBe expected.getValue("full").text()
            language.etymologyOnlyVarieties.map { it.code } shouldBe
                expected.getValue("etymologyOnlyVarieties").texts()
            language.varieties.map { listOf(it.name) + it.otherNames } shouldBe
                expected.getValue("varieties").jsonArray.map { it.texts() }
        }
    }

    @Test
    fun `every sampled family and script has the fields and links the spec gives it`() {
        for (expected in spec.getValue("families").jsonArray.map { it.jsonObject }) {
            val family = checkNotNull(catalog.family(checkNotNull(expected.getValue("code").text())))
            family.name shouldBe expected.getValue("name").text()
            family.wikidata shouldBe expected.getValue("wikidata").text()
            family.parent?.code shouldBe expected.getValue("parent").text()
            family.protoLanguage?.code shouldBe expected.getValue("protoLanguage").text()
            family.aliases shouldBe expected.getValue("aliases").texts()
            family.languages.map { it.code }.sorted() shouldBe expected.getValue("languages").texts()
            family.subfamilies.map { it.code } shouldBe expected.getValue("subfamilies").texts()
            family.allLanguages.size shouldBe expected.getValue("allLanguages").jsonPrimitive.int
        }
        for (expected in spec.getValue("scripts").jsonArray.map { it.jsonObject }) {
            val script = checkNotNull(catalog.script(checkNotNull(expected.getValue("code").text())))
            script.name shouldBe expected.getValue("name").text()
            script.wikidata shouldBe expected.getValue("wikidata").text()
            script.system shouldBe expected.getValue("system").text()
            script.aliases shouldBe expected.getValue("aliases").texts()
            script.parent?.code shouldBe expected.getValue("parent").text()
            word(script.direction) shouldBe expected.getValue("direction").text()
            script.localNames.mapKeys { it.key.code } shouldBe
                (expected.getValue("localNames") as JsonObject).mapValues { it.value.text() }
            script.ranges.sumOf { it.count() } shouldBe expected.getValue("characters").jsonPrimitive.int
            script.ranges.size shouldBe expected.getValue("ranges").jsonPrimitive.int
            script.marks.sumOf { it.count() } shouldBe expected.getValue("marks").jsonPrimitive.int
        }
    }

    @Test
    fun `languages descend and families lie within others as the spec says`() {
        for (expected in spec.getValue("descents").jsonArray.map { it.jsonObject }) {
            val language = checkNotNull(catalog[checkNotNull(expected.getValue("language").text())])
            val ancestor = checkNotNull(catalog[checkNotNull(expected.getValue("ancestor").text())])
            language.isDescendedFrom(ancestor) shouldBe expected.getValue("descends").jsonPrimitive.boolean
        }
        for (expected in spec.getValue("within").jsonArray.map { it.jsonObject }) {
            val family = checkNotNull(catalog.family(checkNotNull(expected.getValue("family").text())))
            val other = checkNotNull(catalog.family(checkNotNull(expected.getValue("other").text())))
            family.isWithin(other) shouldBe expected.getValue("within").jsonPrimitive.boolean
        }
    }

    @Test
    fun `every text is detected as in the script the spec gives it`() {
        for (expected in spec.getValue("detections").jsonArray.map { it.jsonObject }) {
            val text = checkNotNull(expected.getValue("text").text())
            val language = expected.getValue("language").text()?.let { checkNotNull(catalog[it]) }
            val script = if (language != null) language.detectScript(text) else catalog.detectScript(text)
            script?.code shouldBe expected.getValue("script").text()
        }
    }

    @Test
    fun `every word is stripped, titled and categorised as the spec says`() {
        assertTitles(catalog, spec.getValue("titles"))
        spec.getValue("normalized").jsonObject.forEach { [text, normalized] ->
            catalog["en"]?.stripDiacritics(text) shouldBe normalized.text()
        }
        spec.getValue("categories").jsonObject.forEach { [code, name] ->
            catalog[code]?.categoryName shouldBe name.text()
        }
    }

    @Test
    fun `every form of a rule for titles does what the spec says, and a broken one is not read`() {
        val rules = spec.getValue("rules").jsonObject
        assertTitles(
            Catalog.fromTsv(checkNotNull(rules.getValue("catalog").text())),
            rules.getValue("titles"),
        )
        rules.getValue("unreadable").texts().forEach { text ->
            shouldThrow<IllegalArgumentException> { Catalog.fromTsv(text) }
        }
    }

    private fun assertTitles(catalog: Catalog, titles: JsonElement) {
        for (expected in titles.jsonArray.map { it.jsonObject }) {
            val language = checkNotNull(catalog[checkNotNull(expected.getValue("language").text())])
            val text = checkNotNull(expected.getValue("text").text())
            language.stripDiacritics(text) shouldBe expected.getValue("stripped").text()
            language.entryTitle(text) shouldBe expected.getValue("title").text()
        }
    }

    private fun word(type: LanguageType): String =
        when (type) {
            LanguageType.REGULAR -> "regular"
            LanguageType.RECONSTRUCTED -> "reconstructed"
            LanguageType.APPENDIX_CONSTRUCTED -> "appendix-constructed"
            LanguageType.ETYMOLOGY_ONLY -> "etymology-only"
        }

    private fun word(direction: ScriptDirection): String =
        when (direction) {
            ScriptDirection.LEFT_TO_RIGHT -> "ltr"
            ScriptDirection.RIGHT_TO_LEFT -> "rtl"
            ScriptDirection.VERTICAL_LEFT_TO_RIGHT -> "vertical-ltr"
            ScriptDirection.VERTICAL_RIGHT_TO_LEFT -> "vertical-rtl"
        }
}
