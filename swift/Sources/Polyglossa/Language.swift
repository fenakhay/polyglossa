/// One language as English Wiktionary's `Module:languages` and `Module:etymology languages` describe it.
///
/// A language is a value that points into its catalog. Two are equal when they say the same, whatever catalog
/// each comes from.
///
/// ```swift
/// let english = try Language.of("en")
/// Language["xx"]                       // nil: no such language
/// Language.named("Old English")?.code  // "ang"
/// Language.search("farsi")             // [Persian (fa)]
/// english.family?.name                 // "Anglic"
/// ```
public struct Language: Hashable, Sendable, CustomStringConvertible {
    let storage: CatalogStorage
    let place: Int

    var record: LanguageRecord { storage.languages[place] }

    /// Its code, such as `en`, `ine-pro` or the etymology-only `oc-lim`.
    public var code: String { record.code }
    /// Its name as Wiktionary writes it, which is the heading of its section in an entry.
    public var name: String { record.name }
    /// What kind of language it is.
    public var type: LanguageType { record.type }
    /// Its Wikidata item, such as `Q1860`, or `nil`.
    public var wikidata: String? { record.wikidata }
    /// Other names it goes by.
    public var aliases: [String] { record.aliases }
    /// The varieties of it Wiktionary names, such as dialects, which have no code of their own.
    public var varieties: [Variety] { record.varieties }

    /// Whether it is named in etymologies only, with no section of its own in an entry.
    public var isEtymologyOnly: Bool { record.type == .etymologyOnly }

    /// The family it belongs to, or `nil`; an etymology-only variety with none of its own has that of the nearest
    /// of its parents that has one, as American English has English's through North American English.
    public var family: LanguageFamily? {
        guard let link = withParents.lazy.compactMap({ $0.record.family }).first, let place = link.place else { return nil }
        return LanguageFamily(storage: storage, place: place)
    }

    /// The scripts it is written in, most usual first, those the catalog knows.
    public var scripts: [Script] { record.scripts.compactMap { $0.place.map { Script(storage: storage, place: $0) } } }

    /// The languages Wiktionary's data says it comes from directly, those the catalog knows. Most languages are given
    /// none, as their family says enough: ``lineage`` reads it too.
    public var ancestors: [Language] { record.ancestors.map { Language(storage: storage, place: $0) } }

    /// Every language it descends from, each once: what it comes from, then what those come from, as far back as
    /// Wiktionary's `getAncestors` leads.
    ///
    /// A language comes from its ``ancestors``; or, given none, from those of the language it is a variety of; or
    /// else from the proto-language of the nearest family over it that has one.
    ///
    /// ```swift
    /// try Language.of("fi").lineage.map(\.name)    // ["Proto-Finnic", "Proto-Uralic"]
    /// ```
    public var lineage: [Language] {
        storage.ancestry.lineage(of: place).map { Language(storage: storage, place: $0) }
    }

    /// Every language that descends from it, sorted by code: those that say so by ``isDescended(from:)``.
    public var descendants: [Language] {
        storage.descendants[place].map { Language(storage: storage, place: $0) }
    }

    /// Whether it descends from `other`: whether `other` is in its ``lineage``, or has a variety there, as Middle
    /// Persian has Late Middle Persian in Persian's. Being a variety of `other` is not enough: American
    /// English does not descend from English.
    ///
    /// Wiktionary's `hasAncestor` also counts every variety of an ancestor, and so has French descend from New
    /// Latin; this does not.
    public func isDescended(from other: Language) -> Bool {
        storage.ancestry.forebears(of: place).contains { Language(storage: storage, place: $0) == other }
    }

    /// The language an etymology-only variety belongs to, or `nil` for any other.
    public var parent: Language? { record.parent.map { Language(storage: storage, place: $0) } }

    /// The etymology-only varieties that have it as their ``parent``, sorted by code. One may have varieties of its
    /// own, as North American English has American English. ``varieties`` are those with no code.
    public var etymologyOnlyVarieties: [Language] {
        record.etymologyOnlyVarieties.map { Language(storage: storage, place: $0) }
    }

    /// The full language this stands for: itself, or for an etymology-only variety the one it belongs to.
    public var full: Language {
        let languages = withParents
        return languages.first { !$0.isEtymologyOnly } ?? languages.last ?? self
    }

    /// Finds the script `text` is written in, among this language's ``scripts``, as Wiktionary's
    /// `findBestScript` finds it.
    ///
    /// Spaces and ASCII punctuation are left out, and the scripts are tried in order: the first that has every
    /// character wins, or else the one with the most of them, the earlier on a tie. Chinese and the other
    /// languages written in Han give Traditional or Simplified Han when more of the characters mark one than the
    /// other, and Han when as many mark each. A language written in every script finds it as
    /// ``Catalog/detectScript(_:)`` does, and an etymology-only variety with no scripts of its own uses its
    /// language's.
    ///
    /// ```swift
    /// try Language.of("sh").detectScript("Москва")?.code   // "Cyrl"
    /// try Language.of("zh").detectScript("語言")?.code      // "Hant"
    /// try Language.of("en").detectScript("123")            // nil
    /// ```
    ///
    /// - Parameter text: Plain text; wiki markup counts as characters.
    /// - Returns: The script, or `nil` when none of the language's scripts has any of its characters.
    public func detectScript(_ text: String) -> Script? {
        storage.detection.detect(record, withParents: withParents.map(\.record), text)
            .map { Script(storage: storage, place: $0) }
    }

    /// `text` as the title of its page has it: without the marks dictionaries and grammars add to this language and
    /// its own spelling leaves out, as Wiktionary's `stripDiacritics` leaves them out.
    ///
    /// Which ones go depends on the language and on the script of `text`, which ``detectScript(_:)`` tells: Latin
    /// loses its macrons, Russian its stress marks but not the dots of `ё`, Arabic its vowels; French keeps every
    /// accent. One mark that ends a sentence goes too, with an opening `¿` or `¡`, and so do the spaces around the
    /// text. An etymology-only variety with no rules of its own has its language's.
    ///
    /// ```swift
    /// try Language.of("la").stripDiacritics("amō")        // "amo"
    /// try Language.of("ru").stripDiacritics("ёлка моя́")   // "ёлка моя"
    /// try Language.of("fr").stripDiacritics("été")        // "été"
    /// ```
    ///
    /// - Parameter text: Plain text; wiki markup counts as characters.
    /// - Returns: The text left, in Unicode's NFC, as titles are.
    public func stripDiacritics(_ text: String) -> String {
        let rules = withParents.lazy.compactMap { $0.record.titleRules }.first
        return PageTitles.strip(text, rules: rules, script: detectScript(text).map { storage.scripts[$0.place] })
    }

    /// The title of the page English Wiktionary has `term` on, if it has it: `term` stripped as
    /// ``stripDiacritics(_:)`` does, in the namespace its language's entries are in.
    ///
    /// A term that starts with `*` is reconstructed, and is under `Reconstruction:` and the name of its ``full``
    /// language, without the `*`; so is any term of a reconstructed language or of a substrate, with the `*` or
    /// without. A term of an appendix-constructed language is under `Appendix:`. A title MediaWiki does not allow,
    /// such as `C#`, is under `Unsupported titles/`.
    ///
    /// A few pages are too long to be one, and have most of their languages on pages under them, such as
    /// `a/languages A to L`: this gives the title those are under, `a`.
    ///
    /// ```swift
    /// try Language.of("la").entryTitle(for: "amō")       // "amo"
    /// try Language.of("la").entryTitle(for: "*amō")      // "Reconstruction:Latin/amo"
    /// try Language.of("tlh").entryTitle(for: "Qapla'")   // "Appendix:Klingon/Qapla'"
    /// ```
    public func entryTitle(for term: String) -> String { PageTitles.entry(self, term) }

    /// The title, without `Category:`, of the category Wiktionary keeps for it: `French language`, or for an
    /// etymology-only variety its name alone, `American English`.
    public var categoryName: String { PageTitles.category(self) }

    /// Itself, then its parent, its parent's parent and so on, each once.
    private var withParents: [Language] {
        var languages: [Language] = []
        var current: Language? = self
        while let language = current, !languages.contains(where: { $0.place == language.place }) {
            languages.append(language)
            current = language.parent
        }
        return languages
    }

    /// Whether `left` and `right` say the same, whatever catalog each comes from.
    public static func == (left: Language, right: Language) -> Bool {
        (left.storage === right.storage && left.place == right.place) || left.record.says(right.record)
    }

    /// Hashes its code and name.
    public func hash(into hasher: inout Hasher) {
        hasher.combine(code)
        hasher.combine(name)
    }

    /// Its name and code, as `English (en)`.
    public var description: String { "\(name) (\(code))" }

    /// The language with `code`, or `nil` when Wiktionary has none.
    public static subscript(code: String) -> Language? { Catalog.bundled[code] }

    /// The language with `code`.
    ///
    /// - Throws: ``PolyglossaError/unknownLanguage(_:)`` when Wiktionary has none.
    public static func of(_ code: String) throws -> Language {
        guard let language = Catalog.bundled[code] else { throw PolyglossaError.unknownLanguage(code) }
        return language
    }

    /// The language called `name`, as its section in an entry is headed, or `nil`.
    public static func named(_ name: String) -> Language? { Catalog.bundled.named(name) }

    /// Every language that goes by `name`, as its own name or an alias, in upper or lower case and with or without its
    /// accents; see ``Catalog/search(_:)``.
    public static func search(_ name: String) -> [Language] { Catalog.bundled.search(name) }

    /// Whether Wiktionary has a language with `code`.
    public static func contains(_ code: String) -> Bool { Catalog.bundled.contains(code) }

    /// Every language and etymology-only variety, sorted by code.
    public static var all: [Language] { Catalog.bundled.languages }
}
