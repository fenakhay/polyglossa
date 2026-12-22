import Foundation

/// How a word becomes the title of its page: `stripDiacritics` in `Module:languages` and `get_link_page` in
/// `Module:links`, by the rules in `catalog.tsv`.
///
/// Swift compares characters, and takes a letter and its mark for one, so everything here is done to scalars.
enum PageTitles {
    private static let substrates = "qfa-sub"

    /// What ends a sentence in one script or another, which a title leaves out.
    private static let closing = Set("؟?!;՛՜՞՟？！︖︕।॥။၊་།".unicodeScalars)

    /// What Wiktionary writes in titles for the characters MediaWiki allows in none.
    private static let unsupported: [Unicode.Scalar: String] = [
        "#": "num", "<": "lt", ">": "gt", "[": "lsqb", "]": "rsqb", "_": "lowbar", "`": "grave", "{": "lcub",
        "|": "vert", "}": "rcub", "\u{FFFD}": "repl",
    ]

    /// `text` in `script`, by `rules`, with those of the script when they say nothing of it.
    static func strip(_ text: String, rules: TitleRules?, script: ScriptRecord?) -> String {
        guard !text.isEmpty else { return text }
        let fix = { (text: String) in script?.titleFixes.apply(to: text) ?? text }
        var steps = rules?.steps(for: script?.code) ?? []
        if steps.isEmpty, let script { steps = [script.titleSteps] }
        let stripped = steps.reduce(fix(text)) { $1.apply(to: $0, prepare: \.decomposedStringWithCanonicalMapping) }
        return withoutEnds(fix(stripped).precomposedStringWithCanonicalMapping)
    }

    /// `text` without the spaces around it, an opening `¿` or `¡` and one closing mark with the spaces before it; all
    /// of it when nothing but spaces and punctuation would be left.
    private static func withoutEnds(_ text: String) -> String {
        let isASCIISpace = { (scalar: Unicode.Scalar) in scalar.isASCII && scalar.isSpace }
        var trimmed = text.unicodeScalars.drop(while: isASCIISpace)
        while trimmed.last.map(isASCIISpace) == true { trimmed.removeLast() }
        guard !trimmed.isEmpty else { return text }
        guard !trimmed.allSatisfy({ $0.isSpace || $0.isPunctuation }) else { return String(trimmed) }
        if trimmed.first == "¿" || trimmed.first == "¡" { trimmed.removeFirst() }
        if trimmed.last.map(closing.contains) == true { trimmed.removeLast() }
        while trimmed.last?.isSpace == true { trimmed.removeLast() }
        return String(trimmed)
    }

    static func entry(_ language: Language, _ term: String) -> String {
        guard !term.isEmpty else { return term }
        let scalars = term.unicodeScalars
        let isStarred = scalars.count > 1 && scalars.first == "*"
        let page = supported(language.stripDiacritics(isStarred ? String(scalars.dropFirst()) : term))
        let full = language.full
        if isStarred || full.type == .reconstructed || isSubstrate(language) {
            return "Reconstruction:\(full.name)/\(page)"
        }
        return full.type == .appendixConstructed ? "Appendix:\(full.name)/\(page)" : page
    }

    private static func isSubstrate(_ language: Language) -> Bool { language.family?.code == substrates }

    /// `title`, or if MediaWiki allows no such title, the one Wiktionary has the page under: `C#` is at
    /// ``Unsupported titles/C`num` ``.
    private static func supported(_ title: String) -> String {
        var isSupported = true
        var escaped = "Unsupported titles"
        for segment in title.unicodeScalars.split(separator: "/", omittingEmptySubsequences: false) {
            escaped += "/"
            if (1...2).contains(segment.count), segment.allSatisfy({ $0 == "." }) {
                isSupported = false
                escaped += String(repeating: "`period`", count: segment.count)
                continue
            }
            var rest = segment
            while let scalar = rest.first {
                let run = scalar == "~" ? rest.prefix { $0 == "~" }.count : 1
                if let name = run > 2 ? "tilde" : unsupported[scalar] {
                    if scalar != "`" { isSupported = false }
                    escaped += String(repeating: "`\(name)`", count: run)
                } else {
                    escaped.unicodeScalars.append(contentsOf: rest.prefix(run))
                }
                rest = rest.dropFirst(run)
            }
        }
        return isSupported ? title : escaped
    }

    static func category(_ language: Language) -> String {
        var name = Substring(language.name)
        if isSubstrate(language) {
            for article in ["the ", "a "] where name.hasPrefix(article) { name = name.dropFirst(article.count) }
        }
        let isWhole = language.isEtymologyOnly || ["Language", "language", "Lect", "lect"].contains(where: name.hasSuffix)
        return name.prefix(1).uppercased() + name.dropFirst() + (isWhole ? "" : " language")
    }
}
