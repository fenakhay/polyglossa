/// Replacements made in a text one after another, as `catalog.tsv` writes them and the Kotlin library's
/// `TitleSteps` describes: how Wiktionary turns a word as it is written into the title of its page.
///
/// A step is alternatives, tried in order at each scalar from the start of the text: the first that matches is
/// replaced, and the search goes on after it.
struct TitleSteps: Sendable, Equatable {
    /// One unit of a pattern.
    private enum Piece: Sendable, Equatable {
        case start
        case end
        /// The start or the end of a part, whose place goes there in the bounds.
        case bound(Int)
        /// Where the scalar before is outside the set and the one after is in it, the ends of the text counting as
        /// U+0000.
        case edge(ScalarSet)
        /// So many scalars of the set, as few as will do when it is lazy.
        case run(ScalarSet, least: Int, most: Int, isLazy: Bool)

        var needsAScalar: Bool {
            if case .run(_, least: 1..., most: _, isLazy: _) = self { return true }
            return false
        }
    }

    private enum Replacement: Sendable, Equatable {
        case scalar(Unicode.Scalar)
        case part(Int)
    }

    /// One pattern and what replaces it. A pattern's parts are what is between its brackets, counted from 1, and 0
    /// is all of what matched.
    private struct Alternative: Sendable, Equatable {
        let pieces: [Piece]
        let replacement: [Replacement]
        let parts: Int
    }

    private let steps: [[Alternative]]

    /// - Throws: ``CatalogReader/Unreadable`` when `cell` is not steps.
    init(_ cell: Substring) throws {
        steps = cell.isEmpty ? [] : try cell.pieces("/").map { step in try step.pieces("|").map(Self.alternative) }
    }

    /// `text` after every step, with `prepare` done to it before each.
    func apply(to text: String, prepare: (String) -> String = { $0 }) -> String {
        steps.reduce(text) { text, step in Self.replaceAll(in: Array(prepare(text).unicodeScalars), step) }
    }

    private static func replaceAll(in text: [Unicode.Scalar], _ step: [Alternative]) -> String {
        var result = String.UnicodeScalarView()
        var at = 0
        scan: while at < text.count {
            for alternative in step {
                var bounds = Array(repeating: 0, count: 2 * (alternative.parts + 1))
                guard let end = match(alternative.pieces[...], text, at, &bounds) else { continue }
                bounds[0] = at
                bounds[1] = end
                for one in alternative.replacement {
                    switch one {
                    case .scalar(let scalar): result.append(scalar)
                    case .part(let part): result.append(contentsOf: text[bounds[2 * part]..<bounds[2 * part + 1]])
                    }
                }
                at = end
                continue scan
            }
            result.append(text[at])
            at += 1
        }
        return String(result)
    }

    /// Where a match of `pieces` in `text` that starts at `at` ends, or `nil`; `bounds` get where each part starts
    /// and ends.
    private static func match(
        _ pieces: ArraySlice<Piece>, _ text: [Unicode.Scalar], _ at: Int, _ bounds: inout [Int]
    ) -> Int? {
        guard let piece = pieces.first else { return at }
        let rest = pieces.dropFirst()
        switch piece {
        case .start:
            guard at == 0 else { return nil }
        case .end:
            guard at == text.count else { return nil }
        case .bound(let bound):
            bounds[bound] = at
        case .edge(let set):
            guard !set.contains(at == 0 ? "\0" : text[at - 1]), set.contains(at == text.count ? "\0" : text[at])
            else { return nil }
        case .run(let set, let least, let most, let isLazy):
            var count = 0
            while count < most, at + count < text.count, set.contains(text[at + count]) { count += 1 }
            guard count >= least else { return nil }
            for step in 0...(count - least) {
                let taken = isLazy ? least + step : count - step
                if let end = match(rest, text, at + taken, &bounds) { return end }
            }
            return nil
        }
        return match(rest, text, at, &bounds)
    }

    private static func alternative(_ written: Substring) throws -> Alternative {
        guard let arrow = written.firstIndex(of: ">") else { throw CatalogReader.Unreadable("no title steps \(written)") }
        var parts = 0
        let pieces = try written[..<arrow].pieces(" ").map { unit in
            if unit == "(" { parts += 1 }
            return try piece(unit, inPart: parts)
        }
        guard pieces.contains(where: \.needsAScalar) else {
            throw CatalogReader.Unreadable("a pattern that nothing matches: \(written)")
        }
        let replacement = try written[written.index(after: arrow)...].split(separator: " ").map { unit -> Replacement in
            guard unit.hasPrefix("%") else { return .scalar(try ScalarSet.scalar(unit)) }
            guard let part = Int(unit.dropFirst()), (0...parts).contains(part) else {
                throw CatalogReader.Unreadable("no part \(unit) in \(written)")
            }
            return .part(part)
        }
        return Alternative(pieces: pieces, replacement: replacement, parts: parts)
    }

    /// The unit `written` is, where `part` is the part that was opened last.
    private static func piece(_ written: Substring, inPart part: Int) throws -> Piece {
        switch written {
        case "^": return .start
        case "$": return .end
        case "(": return .bound(2 * part)
        case ")": return .bound(2 * part + 1)
        default: break
        }
        if written.hasPrefix("%") { return .edge(try ScalarSet(written.dropFirst())) }
        switch written.last {
        case "?": return .run(try ScalarSet(written.dropLast()), least: 0, most: 1, isLazy: false)
        case "*": return .run(try ScalarSet(written.dropLast()), least: 0, most: .max, isLazy: false)
        case "+": return .run(try ScalarSet(written.dropLast()), least: 1, most: .max, isLazy: false)
        case "~": return .run(try ScalarSet(written.dropLast()), least: 0, most: .max, isLazy: true)
        default: return .run(try ScalarSet(written), least: 1, most: 1, isLazy: false)
        }
    }
}

/// The scalars one unit of a pattern stands for.
struct ScalarSet: Sendable, Equatable {
    private let isNegated: Bool
    private let hasSpaces: Bool
    private let hasPunctuation: Bool
    private let ranges: [ClosedRange<Int>]

    /// - Throws: ``CatalogReader/Unreadable`` when `written` is not ranges in order, spaces and punctuation.
    init(_ written: Substring) throws {
        isNegated = written.hasPrefix("!")
        let members = (isNegated ? written.dropFirst() : written).pieces(",")
        guard !members.contains("") else { throw CatalogReader.Unreadable("no characters") }
        hasSpaces = members.contains("s")
        hasPunctuation = members.contains("p")
        ranges = try members.filter { $0 != "s" && $0 != "p" }.flatMap(CatalogReader.codePoints)
        guard zip(ranges, ranges.dropFirst()).allSatisfy({ $0.upperBound < $1.lowerBound }) else {
            throw CatalogReader.Unreadable("characters out of order: \(written)")
        }
    }

    func contains(_ scalar: Unicode.Scalar) -> Bool {
        let isWithin = ranges.holds(Int(scalar.value)) || (hasSpaces && scalar.isSpace)
            || (hasPunctuation && scalar.isPunctuation)
        return isWithin != isNegated
    }

    /// The scalar with the hexadecimal code point `written`.
    static func scalar(_ written: Substring) throws -> Unicode.Scalar {
        guard let scalar = UInt32(written, radix: 16).flatMap(Unicode.Scalar.init) else {
            throw CatalogReader.Unreadable("no character \(written)")
        }
        return scalar
    }
}

/// How one language's words become titles: the steps for each script it names, by its code, and under none those
/// for any script.
struct TitleRules: Sendable, Equatable {
    private let steps: [String: TitleSteps]

    /// - Throws: ``CatalogReader/Unreadable`` when `cell` is not such rules.
    init(_ cell: Substring) throws {
        var steps: [String: TitleSteps] = [:]
        for variant in cell.pieces(";") {
            guard let colon = variant.firstIndex(of: ":") else {
                throw CatalogReader.Unreadable("no title steps for a script: \(variant)")
            }
            steps[String(variant[..<colon])] = try TitleSteps(variant[variant.index(after: colon)...])
        }
        self.steps = steps
    }

    /// The steps for a word in `script`, or in Han if it is a variety of it, then those for any script.
    func steps(for script: String?) -> [TitleSteps] {
        let own = script.flatMap { steps[$0] ?? ($0.hasPrefix("Han") ? steps["Hani"] : nil) }
        return [own, steps[""]].compactMap { $0 }
    }
}

extension Substring {
    /// What is between each `separator`, once at least.
    func pieces(_ separator: Character) -> [Substring] { split(separator: separator, omittingEmptySubsequences: false) }
}

extension Unicode.Scalar {
    /// Whether it is a space, a separator or tab to carriage return, which leaves out U+0085.
    var isSpace: Bool { self != "\u{85}" && properties.isWhitespace }

    var isPunctuation: Bool {
        switch properties.generalCategory {
        case .connectorPunctuation, .dashPunctuation, .openPunctuation, .closePunctuation, .initialPunctuation,
             .finalPunctuation, .otherPunctuation: true
        default: false
        }
    }
}
