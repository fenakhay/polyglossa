plugins {
    id("polyglossa.kotlin-multiplatform")
    id("polyglossa.kotlin-serialization")
    id("polyglossa.published")
}

val languageData = rootProject.layout.projectDirectory.file("data/catalog.tsv")
val normalizationData = rootProject.layout.projectDirectory.file("data/normalization.tsv")
val generatedLanguageSource = layout.buildDirectory.dir("generated/languages/kotlin")

val generateLanguageData =
    tasks.register("generateLanguageData") {
        description =
            "Writes data/catalog.tsv, English Wiktionary's languages as catalogDump recorded them, and " +
                "data/normalization.tsv, Unicode's normalization data, out as Kotlin."
        group = "build"

        val input = languageData
        val normalization = normalizationData
        val output = generatedLanguageSource
        val chunk = 16_000
        inputs.file(input).withPathSensitivity(PathSensitivity.NONE).withPropertyName("languages")
        inputs.file(normalization).withPathSensitivity(PathSensitivity.NONE).withPropertyName("normalization")
        outputs.dir(output)

        doLast {
            val literal = { text: String ->
                buildString {
                    append('"')
                    for (char in text) {
                        when (char) {
                            '\\',
                            '"',
                            '$' -> append('\\').append(char)
                            '\n' -> append("\\n")
                            '\r' -> append("\\r")
                            '\t' -> append("\\t")
                            else -> append(char)
                        }
                    }
                    append('"')
                }
            }
            val text = input.asFile.readText()
            if (!text.startsWith("polyglossa\t1")) {
                throw GradleException("data/catalog.tsv is not what catalogDump writes")
            }
            val written = { name: String, about: String, data: String ->
                val chunks = data.chunked(chunk).joinToString(",\n") { "        ${literal(it)}" }
                "\n/** $about, in pieces short enough for every platform's string constants. */\n" +
                    "internal val $name: List<String> =\n    listOf(\n$chunks,\n    )\n"
            }
            val target = output.get().asFile.resolve("com/fenakhay/polyglossa")
            target.mkdirs()
            target
                .resolve("BundledLanguages.kt")
                .writeText(
                    "package com.fenakhay.polyglossa\n" +
                        written("BUNDLED_LANGUAGES", "data/catalog.tsv", text) +
                        written(
                            "BUNDLED_NORMALIZATION",
                            "data/normalization.tsv",
                            normalization.asFile.readText(),
                        )
                )
        }
    }

kotlin {
    sourceSets {
        commonMain {
            kotlin.srcDir(generateLanguageData)
            dependencies { implementation(libs.kotlinx.serialization.json) }
        }
    }
}

// ParityTest reads the spec by its path, so a change to it alone has to run the tests again.
tasks.withType<Test>().configureEach {
    inputs
        .file(rootProject.layout.projectDirectory.file("spec/expectations.json"))
        .withPathSensitivity(PathSensitivity.NONE)
        .withPropertyName("spec")
}

dokka { moduleName = "polyglossa" }
