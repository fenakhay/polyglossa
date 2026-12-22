import Foundation

/// What each language comes from, as Wiktionary's `Language:getAncestors` in `Module:languages` finds it: the
/// ancestors its data gives, or else those of the language it is a variety of, or else the proto-language of the
/// nearest family that has one. Languages are their places in the catalog.
struct Ancestry: Sendable {
    private let languages: [LanguageRecord]
    private let families: [FamilyRecord]
    private var origins: [[Int]] = []

    init(languages: [LanguageRecord], families: [FamilyRecord]) {
        self.languages = languages
        self.families = families
        origins = languages.indices.map(originsOf)
    }

    /// Everything `language` descends from, each once: what it comes from, then what those come from.
    func lineage(of language: Int) -> [Int] {
        var seen: Set = [language]
        var lineage: [Int] = []
        var generation = [language]
        while !generation.isEmpty {
            generation = generation.flatMap { origins[$0] }.filter { seen.insert($0).inserted }
            lineage += generation
        }
        return lineage
    }

    /// The lineage of `language` and the languages with a variety there, as Middle Persian has Late Middle Persian
    /// in Persian's. One that itself descends from the variety, as English does from Early Modern English, comes
    /// after it and is left out.
    func forebears(of language: Int) -> Set<Int> {
        let lineage = lineage(of: language)
        var forebears = Set(lineage)
        for ancestor in lineage {
            for parent in parents(of: ancestor) {
                if parent == language || self.lineage(of: parent).contains(ancestor) { break }
                forebears.insert(parent)
            }
        }
        return forebears
    }

    /// For each language, the languages that have it among their forebears, sorted by code.
    func descendants() -> [[Int]] {
        var descendants = [[Int]](repeating: [], count: languages.count)
        for language in languages.indices {
            for forebear in forebears(of: language) { descendants[forebear].append(language) }
        }
        return descendants
    }

    /// What `language` comes from directly. Of the ancestors it has from its parent, those that come from it are
    /// left out, as Early Modern English, English's own ancestor, is for Early Modern English.
    private func originsOf(_ language: Int) -> [Int] {
        if !languages[language].ancestors.isEmpty { return languages[language].ancestors }
        let inherited = recorded(language).filter { $0 != language && !reaches(from: $0, to: language) }
        return inherited.isEmpty ? protoLanguage(over: language).map { [$0] } ?? [] : inherited
    }

    /// The ancestors the data gives `language`, or else the nearest of its parents that is given any.
    private func recorded(_ language: Int) -> [Int] {
        ([language] + parents(of: language)).lazy.map { languages[$0].ancestors }.first { !$0.isEmpty } ?? []
    }

    /// The proto-language of the nearest family over `language` that has one, leaving out `language` itself and,
    /// for an etymology-only variety, one that descends from it.
    private func protoLanguage(over language: Int) -> Int? {
        let isVariety = languages[language].type == .etymologyOnly
        var seen: Set<Int> = []
        var family = ([language] + parents(of: language)).lazy.compactMap { languages[$0].family }.first?.place
        while let current = family, seen.insert(current).inserted {
            if let proto = families[current].protoLanguage, proto != language,
               !(isVariety && reaches(from: proto, to: language)) {
                return proto
            }
            family = families[current].parent
        }
        return nil
    }

    /// Whether recorded ancestors lead from `start` to `target`.
    private func reaches(from start: Int, to target: Int) -> Bool {
        var seen: Set = [start]
        var left = [start]
        while let language = left.popLast() {
            for ancestor in recorded(language) {
                if ancestor == target { return true }
                if seen.insert(ancestor).inserted { left.append(ancestor) }
            }
        }
        return false
    }

    /// The parent of `language`, that parent's parent and so on, each once.
    private func parents(of language: Int) -> [Int] {
        var parents: [Int] = []
        var current = languages[language].parent
        while let parent = current, parent != language, !parents.contains(parent) {
            parents.append(parent)
            current = languages[parent].parent
        }
        return parents
    }
}

/// A value worked out the first time it is asked for, once, whichever task asks first.
final class Once<Value: Sendable>: @unchecked Sendable {
    private let lock = NSLock()
    private var value: Value?

    func get(_ make: () -> Value) -> Value {
        lock.lock()
        defer { lock.unlock() }
        if let value { return value }
        let made = make()
        value = made
        return made
    }
}
