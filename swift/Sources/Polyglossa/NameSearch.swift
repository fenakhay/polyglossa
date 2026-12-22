/// The names and aliases of a catalog's languages, for `Catalog.search` to find in any case and without accents.
/// Languages are their places in the catalog.
struct NameSearch: Sendable {
    /// Every name, then every alias, in lower case, by what is left of it without accents.
    private var entries: [String: [(name: String, language: Int)]] = [:]

    init(languages: [LanguageRecord]) {
        let isVariety = { languages[$0].type == .etymologyOnly }
        let ordered = languages.indices.filter { !isVariety($0) } + languages.indices.filter(isVariety)
        for place in ordered { add(languages[place].name, place) }
        for place in ordered {
            for alias in languages[place].aliases { add(alias, place) }
        }
    }

    private mutating func add(_ name: String, _ language: Int) {
        let name = name.lowercased()
        entries[Self.withoutAccents(name), default: []].append((name, language))
    }

    /// The languages that go by `name`, trimmed, those that spell it so before those that differ in accents.
    func find(_ name: String) -> [Int] {
        let typed = name.lowercased()
        let found = entries[Self.withoutAccents(typed)] ?? []
        // Swift takes a letter and its accent to equal the two in one; the other packages do not.
        let isSame = { (entry: (name: String, language: Int)) in
            entry.name.unicodeScalars.elementsEqual(typed.unicodeScalars)
        }
        var seen: Set<Int> = []
        return (found.filter(isSame) + found.filter { !isSame($0) }).map(\.language).filter { seen.insert($0).inserted }
    }

    /// Each lower-case Latin letter that Unicode takes to be another with an accent, after that other. It is the
    /// same in every package, as not all of them can ask Unicode, and `spec/expectations.json` has them all.
    private static let accented = """
        aàáâãäåāăąǎǟǡǻȁȃȧḁạảấầẩẫậắằẳẵặ bḃḅḇ cçćĉċčḉ dďḋḍḏḑḓ eèéêëēĕėęěȅȇȩḕḗḙḛḝẹẻẽếềểễệ fḟ
        gĝğġģǧǵḡ hĥȟḣḥḧḩḫẖ iìíîïĩīĭįǐȉȋḭḯỉị jĵǰ kķǩḱḳḵ lĺļľḷḹḻḽ mḿṁṃ nñńņňǹṅṇṉṋ
        oòóôõöōŏőơǒǫǭȍȏȫȭȯȱṍṏṑṓọỏốồổỗộớờởỡợ pṕṗ rŕŗřȑȓṙṛṝṟ sśŝşšșṡṣṥṧṩ tţťțṫṭṯṱẗ
        uùúûüũūŭůűųưǔǖǘǚǜȕȗṳṵṷṹṻụủứừửữự vṽṿ wŵẁẃẅẇẉẘ xẋẍ yýÿŷȳẏẙỳỵỷỹ zźżžẑẓẕ æǣǽ øǿ ʒǯ
        """

    private static let plain: [Unicode.Scalar: Unicode.Scalar] = {
        var plain: [Unicode.Scalar: Unicode.Scalar] = [:]
        for letters in accented.split(whereSeparator: \.isWhitespace) {
            guard let base = letters.unicodeScalars.first else { continue }
            for letter in letters.unicodeScalars.dropFirst() { plain[letter] = base }
        }
        return plain
    }()

    /// `name`, in lower case, with its accents left out, those written as marks after the letter too.
    private static func withoutAccents(_ name: String) -> String {
        var scalars = String.UnicodeScalarView()
        for scalar in name.unicodeScalars where !("\u{300}"..."\u{36F}").contains(scalar) {
            scalars.append(plain[scalar] ?? scalar)
        }
        return String(scalars)
    }
}
