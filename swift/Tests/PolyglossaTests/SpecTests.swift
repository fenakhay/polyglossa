import Testing
@testable import Polyglossa

/// The bundled catalog answers as `spec/expectations.json` says, as the Kotlin library and every other package do.
struct SpecTests {
    @Test func specIsRead() throws {
        let spec = try #require(Spec.loaded, "spec/expectations.json should be read and decoded")
        #expect(spec.languages.isEmpty == false)
        #expect(spec.detections.isEmpty == false)
    }

    @Test func countsAndDate() throws {
        let spec = try #require(Spec.loaded)
        let catalog = Catalog.bundled
        #expect(catalog.date == spec.date)
        #expect(catalog.languages.count == spec.counts.languages)
        #expect(catalog.families.count == spec.counts.families)
        #expect(catalog.scripts.count == spec.counts.scripts)
    }

    @Test(arguments: Spec.loaded?.missing ?? [])
    func missingLanguage(code: String) {
        #expect(Language[code] == nil)
    }

    @Test(arguments: Spec.loaded?.named.map { ($0.key, $0.value) } ?? [])
    func namedLanguage(name: String, code: String?) {
        #expect(Language.named(name)?.code == code)
    }

    @Test(arguments: Spec.loaded?.searches.map { ($0.key, $0.value) } ?? [])
    func search(name: String, codes: [String]) {
        #expect(Language.search(name).map(\.code) == codes)
    }

    @Test func accents() throws {
        let accents = try #require(Spec.loaded).accents
        let catalog = try Catalog(tsv: accents.catalog)
        #expect(accents.searches.isEmpty == false)
        for (name, codes) in accents.searches { #expect(catalog.search(name).map(\.code) == codes) }
    }

    @Test(arguments: Spec.loaded?.languages ?? [])
    func language(expected: Spec.LanguageCase) throws {
        let language = try Language.of(expected.code)
        #expect(language.name == expected.name)
        #expect(language.type.rawValue == expected.type)
        #expect(language.wikidata == expected.wikidata)
        #expect(language.family?.code == expected.family)
        #expect(language.scripts.map(\.code) == expected.scripts)
        #expect(language.ancestors.map(\.code) == expected.ancestors)
        #expect(language.lineage.map(\.code) == expected.lineage)
        #expect(language.descendants.count == expected.descendants)
        #expect(language.aliases == expected.aliases)
        #expect(language.parent?.code == expected.parent)
        #expect(language.full.code == expected.full)
        #expect(language.etymologyOnlyVarieties.map(\.code) == expected.etymologyOnlyVarieties)
        #expect(language.varieties.map { [$0.name] + $0.otherNames } == expected.varieties)
    }

    @Test(arguments: Spec.loaded?.families ?? [])
    func family(expected: Spec.FamilyCase) throws {
        let family = try LanguageFamily.of(expected.code)
        #expect(family.name == expected.name)
        #expect(family.wikidata == expected.wikidata)
        #expect(family.parent?.code == expected.parent)
        #expect(family.protoLanguage?.code == expected.protoLanguage)
        #expect(family.aliases == expected.aliases)
        #expect(family.languages.map(\.code) == expected.languages)
        #expect(family.subfamilies.map(\.code) == expected.subfamilies)
        #expect(family.allLanguages.count == expected.allLanguages)
    }

    @Test(arguments: Spec.loaded?.descents ?? [])
    func descent(expected: Spec.DescentCase) throws {
        let descends = try Language.of(expected.language).isDescended(from: Language.of(expected.ancestor))
        #expect(descends == expected.descends)
    }

    @Test(arguments: Spec.loaded?.within ?? [])
    func within(expected: Spec.WithinCase) throws {
        let within = try LanguageFamily.of(expected.family).isWithin(LanguageFamily.of(expected.other))
        #expect(within == expected.within)
    }

    @Test func treeOfItsOwn() throws {
        let tree = try #require(Spec.loaded).tree
        let catalog = try Catalog(tsv: tree.catalog)
        for language in catalog.languages {
            #expect(tree.languages[language.code] == Spec.Tree.LanguageLinks(
                lineage: language.lineage.map(\.code),
                descendants: language.descendants.map(\.code),
                varieties: language.etymologyOnlyVarieties.map(\.code)
            ), "\(language)")
            #expect(catalog.languages.filter { $0.isDescended(from: language) } == language.descendants)
        }
        for family in catalog.families {
            #expect(tree.families[family.code] == Spec.Tree.FamilyLinks(
                subfamilies: family.subfamilies.map(\.code),
                allLanguages: family.allLanguages.map(\.code),
                within: catalog.families.filter { family.isWithin($0) }.map(\.code)
            ), "\(family)")
        }
    }

    @Test(arguments: Spec.loaded?.scripts ?? [])
    func script(expected: Spec.ScriptCase) throws {
        let script = try Script.of(expected.code)
        #expect(script.name == expected.name)
        #expect(script.wikidata == expected.wikidata)
        #expect(script.system == expected.system)
        #expect(script.aliases == expected.aliases)
        #expect(script.parent?.code == expected.parent)
        #expect(script.direction.rawValue == expected.direction)
        #expect(Dictionary(uniqueKeysWithValues: script.localNames.map { ($0.key.code, $0.value) }) == expected.localNames)
        #expect(script.ranges.reduce(0) { $0 + $1.count } == expected.characters)
        #expect(script.ranges.count == expected.ranges)
        #expect(script.marks.reduce(0) { $0 + $1.count } == expected.marks)
    }

    @Test(arguments: Spec.loaded?.detections ?? [])
    func detection(expected: Spec.DetectionCase) throws {
        let script = try expected.language.map { try Language.of($0).detectScript(expected.text) }
            ?? Script.detect(expected.text)
        #expect(script?.code == expected.script)
    }

    @Test func titles() throws {
        try check(#require(Spec.loaded).titles, in: .bundled)
    }

    @Test func normalized() throws {
        let english = try Language.of("en")
        for (text, normalized) in try #require(Spec.loaded).normalized {
            #expect(english.stripDiacritics(text).unicodeScalars.elementsEqual(normalized.unicodeScalars))
        }
    }

    @Test func categories() throws {
        for (code, name) in try #require(Spec.loaded).categories { #expect(try Language.of(code).categoryName == name) }
    }

    @Test func titleRules() throws {
        let rules = try #require(Spec.loaded).rules
        try check(rules.titles, in: Catalog(tsv: rules.catalog))
        for text in rules.unreadable {
            #expect { try Catalog(tsv: text) } throws: { error in
                guard case PolyglossaError.notACatalog(let reason) = error else { return false }
                return reason.hasPrefix("line 2: ")
            }
        }
    }

    /// Scalars are compared, as Swift takes a letter and its mark to equal the two in one.
    private func check(_ titles: [Spec.TitleCase], in catalog: Catalog) throws {
        for expected in titles {
            let language = try #require(catalog[expected.language])
            let answers = [language.stripDiacritics(expected.text), language.entryTitle(for: expected.text)]
            #expect(answers.map { Array($0.unicodeScalars) } == [expected.stripped, expected.title].map { Array($0.unicodeScalars) },
                    "\(expected.testDescription)")
        }
    }
}
