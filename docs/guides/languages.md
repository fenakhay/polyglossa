# Languages

A language is one entry of Wiktionary's `Module:languages`, or one etymology-only variety from
`Module:etymology languages`. There are {{ languages }} of them in the bundled catalog: {{ regular }} regular,
{{ reconstructed }} reconstructed, {{ appendix_constructed }} appendix-constructed and {{ etymology_only }}
etymology-only.

## Looking one up

By code, which is what Wiktionary's templates take, or by name, which is the heading of a language's
section in an entry:

=== "Kotlin"

    ```kotlin
    Language.of("en")                  // English (en); throws IllegalArgumentException for an unknown code
    Language["xx"]                     // null
    "ang" in Language                  // true
    Language.named("Old English")      // Old English (ang)
    Language.all.size                  // {{ language_count }}
    ```

=== "Java"

    ```java
    Language.of("en");                   // English (en); throws IllegalArgumentException for an unknown code
    Language.get("xx");                  // null
    Language.contains("ang");            // true
    Language.named("Old English");       // Old English (ang)
    Language.getAll().size();            // {{ language_count }}
    ```

=== "Swift"

    ```swift
    try Language.of("en")              // English (en); throws PolyglossaError.unknownLanguage
    Language["xx"]                     // nil
    Language.contains("ang")           // true
    Language.named("Old English")      // Old English (ang)
    Language.all.count                 // {{ language_count }}
    ```

=== "Python"

    ```python
    Language.of("en").code             # 'en'; raises UnknownLanguageError, as Language["xx"] does
    Language.get("xx")                 # None
    "ang" in Language                  # True
    Language.named("Old English").code # 'ang'
    len(Language.all())                # {{ language_count }}
    ```

=== "TypeScript"

    ```ts
    Language.of("en").code              // "en"; throws UnknownLanguageError for "xx"
    Language.get("xx")                  // null
    Language.has("ang")                 // true
    Language.named("Old English")?.code // "ang"
    Language.all.length                 // {{ language_count }}
    ```

=== "Go"

    ```go
    english, err := polyglossa.LanguageOf("en")   // English (en); err wraps ErrUnknownLanguage for "xx"
    polyglossa.LookupLanguage("xx")               // nil
    polyglossa.LookupLanguage("ang") != nil       // true
    polyglossa.LanguageNamed("Old English").Code()   // "ang"
    len(polyglossa.Languages())                   // {{ language_count }}
    ```

=== "Rust"

    ```rust
    Language::of("en")?.code()                          // "en"; Err(Error::UnknownLanguage("xx")) for "xx"
    Language::get("xx")                                 // None
    Language::get("ang").is_some()                      // true
    Language::named("Old English").map(|l| l.code())    // Some("ang")
    Language::all().len()                               // {{ language_count }}
    ```

`named` takes the name exactly as Wiktionary writes it, with spaces around it trimmed. When a full language
and an etymology-only variety share a name, the full language wins.

## Searching by any name

`named` knows only the name Wiktionary uses, so it does not find Farsi, which Wiktionary calls Persian. `search`
looks through the `aliases` too, in upper or lower case and with or without accents, and gives every language that
goes by the name:

=== "Kotlin"

    ```kotlin
    Language.named("Farsi")            // null
    Language.search("farsi")           // [Persian (fa)]
    Language.search("Volapuk")         // [Volapük (vo)]
    Language.search("Basa")            // [Basa (bzw), Basaa (bas)]
    Language.search("Fars")            // []
    ```

=== "Java"

    ```java
    Language.named("Farsi");             // null
    Language.search("farsi");            // [Persian (fa)]
    Language.search("Volapuk");          // [Volapük (vo)]
    Language.search("Basa");             // [Basa (bzw), Basaa (bas)]
    Language.search("Fars");             // []
    ```

=== "Swift"

    ```swift
    Language.named("Farsi")            // nil
    Language.search("farsi")           // [Persian (fa)]
    Language.search("Volapuk")         // [Volapük (vo)]
    Language.search("Basa")            // [Basa (bzw), Basaa (bas)]
    Language.search("Fars")            // []
    ```

=== "Python"

    ```python
    Language.named("Farsi")                      # None
    [l.code for l in Language.search("farsi")]   # ['fa']
    [l.code for l in Language.search("Volapuk")] # ['vo']
    [l.code for l in Language.search("Basa")]    # ['bzw', 'bas']
    Language.search("Fars")                      # []
    ```

=== "TypeScript"

    ```ts
    Language.named("Farsi")                          // null
    Language.search("farsi").map((it) => it.code)    // ["fa"]
    Language.search("Volapuk").map((it) => it.code)  // ["vo"]
    Language.search("Basa").map((it) => it.code)     // ["bzw", "bas"]
    Language.search("Fars")                          // []
    ```

=== "Go"

    ```go
    polyglossa.LanguageNamed("Farsi")             // nil
    polyglossa.SearchLanguages("farsi")           // [Persian (fa)]
    polyglossa.SearchLanguages("Volapuk")         // [Volapük (vo)]
    polyglossa.SearchLanguages("Basa")            // [Basa (bzw) Basaa (bas)]
    polyglossa.SearchLanguages("Fars")            // []
    ```

=== "Rust"

    ```rust
    Language::named("Farsi")                                              // None
    Language::search("farsi").map(|l| l.code()).collect::<Vec<_>>()       // ["fa"]
    Language::search("Volapuk").map(|l| l.code()).collect::<Vec<_>>()     // ["vo"]
    Language::search("Basa").map(|l| l.code()).collect::<Vec<_>>()        // ["bzw", "bas"]
    Language::search("Fars").len()                                        // 0
    ```

Most names lead to one language, but some are shared. Names spelled as you typed them come first, then those that
differ in accents: `Aruá` finds Aruá, then Arua, and `Arua` finds them the other way round. In each, the languages
that have the name as their own come before those that have it as an alias, full languages before etymology-only
varieties, and then they are sorted by code.

It must be the whole name. Accents are the marks Unicode can write apart from their letter, so letters such as `ł`
and `ŋ` count as themselves: `Aton` does not find Atoŋ. The `varieties` without a code are not searched.

## What a language holds

| Kotlin | Java | Swift | Python | TypeScript | Go | Rust | What it is |
|---|---|---|---|---|---|---|---|
| `code` | `getCode()` | `code` | `code` | `code` | `Code()` | `code()` | Its code: `en`, `ine-pro`, `oc-lim` |
| `name` | `getName()` | `name` | `name` | `name` | `Name()` | `name()` | Its name, the heading of its section in an entry |
| `type` | `getType()` | `type` | `type` | `type` | `Type()` | `language_type()` | Regular, reconstructed, appendix-constructed or etymology-only |
| `wikidata` | `getWikidata()` | `wikidata` | `wikidata` | `wikidata` | `Wikidata()` | `wikidata()` | Its Wikidata item, `Q1860`, or none |
| `aliases` | `getAliases()` | `aliases` | `aliases` | `aliases` | `Aliases()` | `aliases()` | Other names it goes by |
| `varieties` | `getVarieties()` | `varieties` | `varieties` | `varieties` | `Varieties()` | `varieties()` | Varieties Wiktionary names without a code |
| `family` | `getFamily()` | `family` | `family` | `family` | `Family()` | `family()` | Its family, or none |
| `scripts` | `getScripts()` | `scripts` | `scripts` | `scripts` | `Scripts()` | `scripts()` | Its scripts, most usual first |
| `ancestors` | `getAncestors()` | `ancestors` | `ancestors` | `ancestors` | `Ancestors()` | `ancestors()` | The languages the data says it comes from directly |
| `lineage` | `getLineage()` | `lineage` | `lineage` | `lineage` | `Lineage()` | `lineage()` | Every language it descends from, nearest first |
| `descendants` | `getDescendants()` | `descendants` | `descendants` | `descendants` | `Descendants()` | `descendants()` | Every language that descends from it |
| `isDescendedFrom(other)` | `isDescendedFrom(other)` | `isDescended(from: other)` | `is_descended_from(other)` | `isDescendedFrom(other)` | `IsDescendedFrom(other)` | `is_descended_from(other)` | Whether it descends from another language |
| `parent` | `getParent()` | `parent` | `parent` | `parent` | `Parent()` | `parent()` | For an etymology-only variety, the language it belongs to |
| `etymologyOnlyVarieties` | `getEtymologyOnlyVarieties()` | `etymologyOnlyVarieties` | `etymology_only_varieties` | `etymologyOnlyVarieties` | `EtymologyOnlyVarieties()` | `etymology_only_varieties()` | The etymology-only varieties whose parent it is |
| `full` | `getFull()` | `full` | `full` | `full` | `Full()` | `full()` | Itself, or the full language an etymology-only variety stands for |
| `isEtymologyOnly` | `isEtymologyOnly()` | `isEtymologyOnly` | `is_etymology_only` | `isEtymologyOnly` | `IsEtymologyOnly()` | `is_etymology_only()` | Whether it is named in etymologies only |
| `categoryName` | `getCategoryName()` | `categoryName` | `category_name` | `categoryName` | `CategoryName()` | `category_name()` | The title of its category: `French language` |

It also tells the script a text is in ([Detecting scripts](detecting-scripts.md)) and the page a word is on
([Page titles](page-titles.md)).

## Kinds of language

The type decides where a language's entries live on Wiktionary:

| Type | Example | Entries |
|---|---|---|
| Regular | English (`en`) | The main namespace |
| Reconstructed | Proto-Indo-European (`ine-pro`) | `Reconstruction:Proto-Indo-European/…` |
| Appendix-constructed | Belter Creole (`art-bel`) | `Appendix:Belter Creole/…` |
| Etymology-only | American English (`en-US`) | None: it is named in etymologies only |

`entryTitle` works out [the page of a word](page-titles.md#the-page-of-a-word) from it.

=== "Kotlin"

    ```kotlin
    Language.of("ine-pro").type        // RECONSTRUCTED
    Language.of("en-US").isEtymologyOnly // true
    ```

=== "Java"

    ```java
    Language.of("ine-pro").getType();          // RECONSTRUCTED
    Language.of("en-US").isEtymologyOnly();    // true
    ```

=== "Swift"

    ```swift
    try Language.of("ine-pro").type    // .reconstructed
    try Language.of("en-US").isEtymologyOnly   // true
    ```

=== "Python"

    ```python
    Language["ine-pro"].type           # <LanguageType.RECONSTRUCTED: 'reconstructed'>
    Language["en-US"].is_etymology_only   # True
    ```

=== "TypeScript"

    ```ts
    Language.of("ine-pro").type            // "reconstructed"
    Language.of("en-US").isEtymologyOnly   // true
    ```

=== "Go"

    ```go
    polyglossa.LookupLanguage("ine-pro").Type()            // polyglossa.Reconstructed, "reconstructed"
    polyglossa.LookupLanguage("en-US").IsEtymologyOnly()   // true
    ```

=== "Rust"

    ```rust
    Language::of("ine-pro")?.language_type()     // LanguageType::Reconstructed
    Language::of("en-US")?.is_etymology_only()   // true
    ```

## Etymology-only varieties

An etymology-only variety, such as American English or Limousin, belongs to a language through its
`parent`, which may itself be another variety. `full` follows the parents to the language whose section the
term would go in:

=== "Kotlin"

    ```kotlin
    val american = Language.of("en-US")
    american.parent                    // North American English (en-NNN)
    american.full                      // English (en)
    american.family                    // Anglic (gmw-ang), its language's
    ```

=== "Java"

    ```java
    Language american = Language.of("en-US");
    american.getParent();                // North American English (en-NNN)
    american.getFull();                  // English (en)
    american.getFamily();                // Anglic (gmw-ang), its language's
    ```

=== "Swift"

    ```swift
    let american = try Language.of("en-US")
    american.parent                    // North American English (en-NNN)
    american.full                      // English (en)
    american.family                    // Anglic (gmw-ang), its language's
    ```

=== "Python"

    ```python
    american = Language["en-US"]
    american.parent.code               # 'en-NNN'
    american.full.code                 # 'en'
    american.family.code               # 'gmw-ang', its language's
    ```

=== "TypeScript"

    ```ts
    const american = Language.of("en-US");
    american.parent?.code              // "en-NNN"
    american.full.code                 // "en"
    american.family?.code              // "gmw-ang", its language's
    ```

=== "Go"

    ```go
    american := polyglossa.LookupLanguage("en-US")
    american.Parent().Code()           // "en-NNN"
    american.Full().Code()             // "en"
    american.Family().Code()           // "gmw-ang", its language's
    ```

=== "Rust"

    ```rust
    let american = Language::of("en-US")?;
    american.parent().map(|l| l.code())   // Some("en-NNN")
    american.full().code()                // "en"
    american.family().map(|f| f.code())   // Some("gmw-ang"), its language's
    ```

A variety with no family of its own has that of the nearest of its parents that has one, and one with no
scripts of its own is detected in its language's scripts.

`etymologyOnlyVarieties` goes the other way, one step at a time: English's has North American English, whose own
has American English.

## Ancestors and descendants

`ancestors` are the languages Wiktionary's data says a language comes from directly. Most languages are given
none, as their family says enough. `lineage` reads both, as Wiktionary's `getAncestors` does, and goes all the way
back. A language comes from, in this order:

1. its `ancestors`;
2. for an etymology-only variety given none, those of the language it belongs to;
3. the proto-language of the nearest family over it that has one.

`descendants` goes the other way, and `isDescendedFrom` asks about one language:

=== "Kotlin"

    ```kotlin
    Language.of("fi").ancestors                  // []
    Language.of("fi").lineage                    // [Proto-Finnic (urj-fin-pro), Proto-Uralic (urj-pro)]
    Language.of("en").lineage.map { it.name }    // [Early Modern English, Middle English, Old English, …]

    val latin = Language.of("la")
    Language.of("fr").isDescendedFrom(latin)     // true
    Language.of("fr") in latin.descendants       // true
    ```

=== "Java"

    ```java
    Language.of("fi").getAncestors();                // []
    Language.of("fi").getLineage();                  // [Proto-Finnic (urj-fin-pro), Proto-Uralic (urj-pro)]

    Language latin = Language.of("la");
    Language.of("fr").isDescendedFrom(latin);        // true
    latin.getDescendants().contains(Language.of("fr"));    // true
    ```

=== "Swift"

    ```swift
    try Language.of("fi").ancestors                  // []
    try Language.of("fi").lineage                    // [Proto-Finnic (urj-fin-pro), Proto-Uralic (urj-pro)]
    try Language.of("en").lineage.map(\.name)        // ["Early Modern English", "Middle English", "Old English", …]

    let latin = try Language.of("la")
    let french = try Language.of("fr")
    french.isDescended(from: latin)                  // true
    latin.descendants.contains(french)               // true
    ```

=== "Python"

    ```python
    Language["fi"].ancestors                       # []
    [l.name for l in Language["fi"].lineage]       # ['Proto-Finnic', 'Proto-Uralic']
    [l.name for l in Language["en"].lineage]       # ['Early Modern English', 'Middle English', 'Old English', …]

    latin = Language["la"]
    Language["fr"].is_descended_from(latin)        # True
    Language["fr"] in latin.descendants            # True
    ```

=== "TypeScript"

    ```ts
    Language.of("fi").ancestors                          // []
    Language.of("fi").lineage.map((it) => it.name)       // ["Proto-Finnic", "Proto-Uralic"]
    Language.of("en").lineage.map((it) => it.name)       // ["Early Modern English", "Middle English", "Old English", …]

    const latin = Language.of("la");
    Language.of("fr").isDescendedFrom(latin)             // true
    latin.descendants.includes(Language.of("fr"))        // true
    ```

=== "Go"

    ```go
    polyglossa.LookupLanguage("fi").Ancestors()          // []
    polyglossa.LookupLanguage("fi").Lineage()            // [Proto-Finnic (urj-fin-pro) Proto-Uralic (urj-pro)]

    latin := polyglossa.LookupLanguage("la")
    french := polyglossa.LookupLanguage("fr")
    french.IsDescendedFrom(latin)                        // true
    slices.Contains(latin.Descendants(), french)         // true
    ```

=== "Rust"

    ```rust
    Language::of("fi")?.ancestors().len()                                 // 0
    Language::of("fi")?.lineage().map(|l| l.name()).collect::<Vec<_>>()   // ["Proto-Finnic", "Proto-Uralic"]

    let latin = Language::of("la")?;
    let french = Language::of("fr")?;
    french.is_descended_from(latin)                                       // true
    latin.descendants().any(|l| l == french)                              // true
    ```

A creole, a pidgin or a mixed language can have several ancestors. `lineage` then has the nearest first: all the
ancestors, then all of theirs, each language once.

A language also descends from the one an ancestor is a variety of. Persian's `lineage` has Late Middle Persian, a
variety of Middle Persian, so Persian descends from Middle Persian. Being a variety of a language is not enough
to descend from it: American English does not descend from English. Some varieties do have their own language in
their `lineage`, as Kentish Old English has Old English, the proto-language of its family.

This differs from Wiktionary in one way. Its `hasAncestor` also counts every variety of an ancestor, and so has
French descend from New Latin, a later variety of Latin. polyglossa does not.

## Varieties without a code

Wiktionary names some varieties of a language, such as dialects, without giving them a code. They are
`varieties`, each a name and the other names it goes by:

=== "Kotlin"

    ```kotlin
    Language.of("de").varieties.take(3).map { it.name }   // [Alsatian German, American German, Bavarian German]
    ```

=== "Java"

    ```java
    Language.of("de").getVarieties().subList(0, 3).stream().map(Variety::getName).toList();   // [Alsatian German, American German, Bavarian German]
    ```

=== "Swift"

    ```swift
    try Language.of("de").varieties.prefix(3).map(\.name)   // ["Alsatian German", "American German", "Bavarian German"]
    ```

=== "Python"

    ```python
    [v.name for v in Language["de"].varieties[:3]]   # ['Alsatian German', 'American German', 'Bavarian German']
    ```

=== "TypeScript"

    ```ts
    Language.of("de").varieties.slice(0, 3).map((v) => v.name)   // ["Alsatian German", "American German", "Bavarian German"]
    ```

=== "Go"

    ```go
    polyglossa.LookupLanguage("de").Varieties()[0].Name   // "Alsatian German", then American and Bavarian German
    ```

=== "Rust"

    ```rust
    Language::of("de")?.varieties()[..3].iter().map(|v| v.name.as_str()).collect::<Vec<_>>()   // ["Alsatian German", "American German", "Bavarian German"]
    ```
