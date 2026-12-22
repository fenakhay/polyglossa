import Foundation
import Testing

/// `spec/expectations.json`: what every package must answer from the same `catalog.tsv`.
struct Spec: Decodable, Sendable {
    struct Counts: Decodable, Sendable {
        let languages: Int
        let families: Int
        let scripts: Int
    }

    struct LanguageCase: Decodable, Sendable, CustomTestStringConvertible {
        let code: String
        let name: String
        let type: String
        let wikidata: String?
        let family: String?
        let scripts: [String]
        let ancestors: [String]
        let lineage: [String]
        let descendants: Int
        let aliases: [String]
        let parent: String?
        let full: String
        let etymologyOnlyVarieties: [String]
        let varieties: [[String]]

        var testDescription: String { code }
    }

    struct FamilyCase: Decodable, Sendable, CustomTestStringConvertible {
        let code: String
        let name: String
        let wikidata: String?
        let parent: String?
        let protoLanguage: String?
        let aliases: [String]
        let languages: [String]
        let subfamilies: [String]
        let allLanguages: Int

        var testDescription: String { code }
    }

    struct ScriptCase: Decodable, Sendable, CustomTestStringConvertible {
        let code: String
        let name: String
        let wikidata: String?
        let system: String?
        let aliases: [String]
        let parent: String?
        let direction: String
        let localNames: [String: String]
        let characters: Int
        let ranges: Int
        let marks: Int

        var testDescription: String { code }
    }

    struct DescentCase: Decodable, Sendable, CustomTestStringConvertible {
        let language: String
        let ancestor: String
        let descends: Bool

        var testDescription: String { "\(language) from \(ancestor)" }
    }

    struct WithinCase: Decodable, Sendable, CustomTestStringConvertible {
        let family: String
        let other: String
        let within: Bool

        var testDescription: String { "\(family) in \(other)" }
    }

    /// A small catalog with the links real data does not have, and what each of its entries leads to.
    struct Tree: Decodable, Sendable {
        struct LanguageLinks: Decodable, Sendable, Equatable {
            let lineage: [String]
            let descendants: [String]
            let varieties: [String]
        }

        struct FamilyLinks: Decodable, Sendable, Equatable {
            let subfamilies: [String]
            let allLanguages: [String]
            let within: [String]
        }

        let catalog: String
        let languages: [String: LanguageLinks]
        let families: [String: FamilyLinks]
    }

    /// A catalog of one language, and searches that find it by accented letters alone.
    struct Accents: Decodable, Sendable {
        let catalog: String
        let searches: [String: [String]]
    }

    struct DetectionCase: Decodable, Sendable, CustomTestStringConvertible {
        let language: String?
        let text: String
        let script: String?

        var testDescription: String { "\(language ?? "no language"): \(text)" }
    }

    struct TitleCase: Decodable, Sendable, CustomTestStringConvertible {
        let language: String
        let text: String
        let stripped: String
        let title: String

        var testDescription: String { "\(language): \(text)" }
    }

    /// A small catalog with every form a rule for titles can take, and catalogs with rules that must not be read.
    struct Rules: Decodable, Sendable {
        let catalog: String
        let titles: [TitleCase]
        let unreadable: [String]
    }

    let date: String
    let counts: Counts
    let languages: [LanguageCase]
    let families: [FamilyCase]
    let scripts: [ScriptCase]
    let named: [String: String?]
    let searches: [String: [String]]
    let accents: Accents
    let missing: [String]
    let descents: [DescentCase]
    let within: [WithinCase]
    let tree: Tree
    let detections: [DetectionCase]
    let titles: [TitleCase]
    let normalized: [String: String]
    let categories: [String: String]
    let rules: Rules

    /// The spec, read once from the repository; `nil` when it cannot be read, which ``SpecTests`` reports.
    static let loaded: Spec? = {
        let root = URL(fileURLWithPath: #filePath)
            .deletingLastPathComponent().deletingLastPathComponent().deletingLastPathComponent()
            .deletingLastPathComponent()
        guard let data = try? Data(contentsOf: root.appendingPathComponent("spec/expectations.json")) else { return nil }
        return try? JSONDecoder().decode(Spec.self, from: data)
    }()
}
