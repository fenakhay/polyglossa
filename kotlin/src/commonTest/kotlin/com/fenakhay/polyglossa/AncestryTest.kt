package com.fenakhay.polyglossa

import io.kotest.matchers.shouldBe
import kotlin.test.Test

/** What languages come from, what comes from them, and the families over and under one another. */
class AncestryTest {

    private val catalog =
        Catalog.fromTsv(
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
                .joinToString("\n")
        )

    private fun language(code: String): Language = checkNotNull(catalog[code])

    private fun family(code: String): LanguageFamily = checkNotNull(catalog.family(code))

    private fun lineage(code: String): List<String> = language(code).lineage.map { it.code }

    @Test
    fun `a language given no ancestors comes from the nearest proto-language over it`() {
        language("b").ancestors shouldBe emptyList()
        lineage("b") shouldBe listOf("a-pro")
        lineage("a-pro") shouldBe emptyList()
    }

    @Test
    fun `a variety comes from what its language comes from unless that is the variety itself`() {
        lineage("d") shouldBe listOf("d-ear", "b", "a-pro")
        lineage("d-far") shouldBe listOf("d-ear", "b", "a-pro")
        lineage("d-ear") shouldBe listOf("b", "a-pro")
        lineage("b-old") shouldBe listOf("a-pro")
    }

    @Test
    fun `a language with several ancestors lists each once with the nearest first`() {
        lineage("mix") shouldBe listOf("d", "c", "d-ear", "b-old", "b", "a-pro")
    }

    @Test
    fun `a recorded ancestor stands though its language comes from it`() {
        lineage("e") shouldBe listOf("e-old", "e-arc", "a-pro")
        lineage("e-old") shouldBe listOf("e-arc", "a-pro")
        lineage("e-arc") shouldBe listOf("a-pro")
    }

    @Test
    fun `languages that are each other's ancestors end where they began`() {
        lineage("x") shouldBe listOf("y")
        lineage("y") shouldBe listOf("x")
        language("x").isDescendedFrom(language("x")) shouldBe false
        language("x").descendants.map { it.code } shouldBe listOf("y")
    }

    @Test
    fun `a language descends from the one an ancestor is a variety of`() {
        ("b" in lineage("c")) shouldBe false
        language("c").isDescendedFrom(language("b")) shouldBe true
        language("d").isDescendedFrom(language("d-ear")) shouldBe true
        language("d-ear").isDescendedFrom(language("d")) shouldBe false
        language("d-far").isDescendedFrom(language("d")) shouldBe false
        language("d").isDescendedFrom(language("d")) shouldBe false
        language("d").isDescendedFrom(language("d-far")) shouldBe false
        language("c").isDescendedFrom(language("d")) shouldBe false
    }

    @Test
    fun `descendants are the languages that say they descend from it`() {
        language("b").descendants.map { it.code } shouldBe listOf("c", "d", "d-ear", "d-far", "mix")
        for (ancestor in catalog.languages) {
            ancestor.descendants shouldBe
                catalog.languages.filter { it.isDescendedFrom(ancestor) }.sortedBy { it.code }
        }
    }

    @Test
    fun `a language has the varieties whose parent it is`() {
        language("d").etymologyOnlyVarieties.map { it.code } shouldBe listOf("d-ear", "d-far")
        language("d-ear").etymologyOnlyVarieties shouldBe emptyList()
    }

    @Test
    fun `families hold the families and languages under them`() {
        family("a").subfamilies shouldBe listOf(family("a-b"))
        family("a").languages.map { it.code } shouldBe listOf("a-pro")
        family("a").allLanguages.map { it.code } shouldBe listOf("a-pro", "b", "c", "d", "e")
        family("a-b").isWithin(family("a")) shouldBe true
        family("a").isWithin(family("a")) shouldBe true
        family("a").isWithin(family("a-b")) shouldBe false
    }

    @Test
    fun `a family that is its own parent ends there`() {
        family("none").subfamilies shouldBe emptyList()
        family("none").allLanguages.map { it.code } shouldBe listOf("mix", "x", "y")
        family("none").isWithin(family("a")) shouldBe false
    }
}
