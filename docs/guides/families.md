# Families

A family is one entry of Wiktionary's `Module:families`: Indo-European (`ine`), West Germanic (`gmw`),
Anglic (`gmw-ang`). There are {{ families }} of them. Families nest through `parent`, and a family leads to the
languages directly in it and to the language it descends from.

=== "Kotlin"

    ```kotlin
    import com.fenakhay.polyglossa.LanguageFamily

    val germanic = LanguageFamily.of("gmw")
    germanic.name                      // "West Germanic"
    germanic.parent                    // Germanic (gem)
    germanic.protoLanguage             // Proto-West Germanic (gmw-pro)
    LanguageFamily.of("gmw-ang").languages.take(3)   // [Old English (ang), English (en), Middle English (enm)]
    LanguageFamily["xx"]               // null
    ```

=== "Java"

    ```java
    import com.fenakhay.polyglossa.LanguageFamily;

    LanguageFamily germanic = LanguageFamily.of("gmw");
    germanic.getName();                      // "West Germanic"
    germanic.getParent();                    // Germanic (gem)
    germanic.getProtoLanguage();             // Proto-West Germanic (gmw-pro)
    LanguageFamily.of("gmw-ang").getLanguages().subList(0, 3);   // [Old English (ang), English (en), Middle English (enm)]
    LanguageFamily.get("xx");                // null
    ```

=== "Swift"

    ```swift
    import Polyglossa

    let germanic = try LanguageFamily.of("gmw")
    germanic.name                      // "West Germanic"
    germanic.parent                    // Germanic (gem)
    germanic.protoLanguage             // Proto-West Germanic (gmw-pro)
    try LanguageFamily.of("gmw-ang").languages.prefix(3)   // [Old English (ang), English (en), Middle English (enm)]
    LanguageFamily["xx"]               // nil
    ```

=== "Python"

    ```python
    from polyglossa import LanguageFamily

    germanic = LanguageFamily["gmw"]
    germanic.name                      # 'West Germanic'
    germanic.parent.code               # 'gem'
    germanic.proto_language.code       # 'gmw-pro'
    [l.code for l in LanguageFamily["gmw-ang"].languages[:3]]   # ['ang', 'en', 'enm']
    LanguageFamily.get("xx")           # None
    ```

=== "TypeScript"

    ```ts
    import { LanguageFamily } from "polyglossa";

    const germanic = LanguageFamily.of("gmw");
    germanic.name                      // "West Germanic"
    germanic.parent?.code              // "gem"
    germanic.protoLanguage?.code       // "gmw-pro"
    LanguageFamily.of("gmw-ang").languages.slice(0, 3).map((l) => l.code)   // ["ang", "en", "enm"]
    LanguageFamily.get("xx")           // null
    ```

=== "Go"

    ```go
    import "fenakhay.com/polyglossa/go"

    germanic := polyglossa.LookupFamily("gmw")
    germanic.Name()                    // "West Germanic"
    germanic.Parent().Code()           // "gem"
    germanic.ProtoLanguage().Code()    // "gmw-pro"
    polyglossa.LookupFamily("gmw-ang").Languages()[:3]   // [Old English (ang) English (en) Middle English (enm)]
    polyglossa.LookupFamily("xx")      // nil
    ```

=== "Rust"

    ```rust
    use polyglossa::LanguageFamily;

    let germanic = LanguageFamily::of("gmw")?;
    germanic.name()                                   // "West Germanic"
    germanic.parent().map(|f| f.code())               // Some("gem")
    germanic.proto_language().map(|l| l.code())       // Some("gmw-pro")
    LanguageFamily::of("gmw-ang")?.languages().take(3).map(Language::code).collect::<Vec<_>>()   // ["ang", "en", "enm"]
    LanguageFamily::get("xx")                         // None
    ```

| Kotlin | Java | Swift | Python | TypeScript | Go | Rust | What it is |
|---|---|---|---|---|---|---|---|
| `code`, `name`, `wikidata`, `aliases` | `getCode()`, `getName()`, `getWikidata()`, `getAliases()` | the same | the same | the same | `Code()`, `Name()`, `Wikidata()`, `Aliases()` | `code()`, `name()`, `wikidata()`, `aliases()` | As for a language |
| `parent` | `getParent()` | `parent` | `parent` | `parent` | `Parent()` | `parent()` | The family it belongs to, or none |
| `protoLanguage` | `getProtoLanguage()` | `protoLanguage` | `proto_language` | `protoLanguage` | `ProtoLanguage()` | `proto_language()` | The language it descends from, or none |
| `languages` | `getLanguages()` | `languages` | `languages` | `languages` | `Languages()` | `languages()` | The languages directly in it, not those of the families under it |
| `subfamilies` | `getSubfamilies()` | `subfamilies` | `subfamilies` | `subfamilies` | `Subfamilies()` | `subfamilies()` | The families directly under it |
| `allLanguages` | `getAllLanguages()` | `allLanguages` | `all_languages` | `allLanguages` | `AllLanguages()` | `all_languages()` | The languages in it and in the families under it, at every depth |
| `isWithin(other)` | `isWithin(other)` | `isWithin(other)` | `is_within(other)` | `isWithin(other)` | `IsWithin(other)` | `is_within(other)` | Whether it is another family or lies under it |

## The proto-language

Wiktionary names a family's proto-language when it has one. When it doesn't, polyglossa looks for a
language with the family's code and `-pro`, as `ine` has `ine-pro`. Some families descend from an attested
language instead: Arabic the family (`sem-arb`) descends from Arabic the language (`ar`).

=== "Kotlin"

    ```kotlin
    LanguageFamily.of("ine").protoLanguage      // Proto-Indo-European (ine-pro)
    LanguageFamily.of("sem-arb").protoLanguage  // Arabic (ar)
    ```

=== "Java"

    ```java
    LanguageFamily.of("ine").getProtoLanguage();      // Proto-Indo-European (ine-pro)
    LanguageFamily.of("sem-arb").getProtoLanguage();  // Arabic (ar)
    ```

=== "Swift"

    ```swift
    try LanguageFamily.of("ine").protoLanguage      // Proto-Indo-European (ine-pro)
    try LanguageFamily.of("sem-arb").protoLanguage  // Arabic (ar)
    ```

=== "Python"

    ```python
    LanguageFamily["ine"].proto_language.code      # 'ine-pro'
    LanguageFamily["sem-arb"].proto_language.code  # 'ar'
    ```

=== "TypeScript"

    ```ts
    LanguageFamily.of("ine").protoLanguage?.code      // "ine-pro"
    LanguageFamily.of("sem-arb").protoLanguage?.code  // "ar"
    ```

=== "Go"

    ```go
    polyglossa.LookupFamily("ine").ProtoLanguage().Code()       // "ine-pro"
    polyglossa.LookupFamily("sem-arb").ProtoLanguage().Code()   // "ar"
    ```

=== "Rust"

    ```rust
    LanguageFamily::of("ine")?.proto_language().map(|l| l.code())       // Some("ine-pro")
    LanguageFamily::of("sem-arb")?.proto_language().map(|l| l.code())   // Some("ar")
    ```

## Every language of a family, at every depth

`languages` holds a family's own languages, and `allLanguages` adds those of the families under it, however deep.
`subfamilies` are the families directly under it, and `isWithin` says whether a family is another or lies under it:

=== "Kotlin"

    ```kotlin
    val germanic = LanguageFamily.of("gem")
    germanic.subfamilies                              // [East Germanic (gme), North Germanic (gmq), West Germanic (gmw)]
    Language.of("en") in germanic.languages           // false
    Language.of("en") in germanic.allLanguages        // true
    LanguageFamily.of("gmw-ang").isWithin(germanic)   // true
    germanic.isWithin(germanic)                       // true
    ```

=== "Java"

    ```java
    LanguageFamily germanic = LanguageFamily.of("gem");
    germanic.getSubfamilies();                                  // [East Germanic (gme), North Germanic (gmq), West Germanic (gmw)]
    germanic.getLanguages().contains(Language.of("en"));        // false
    germanic.getAllLanguages().contains(Language.of("en"));     // true
    LanguageFamily.of("gmw-ang").isWithin(germanic);            // true
    ```

=== "Swift"

    ```swift
    let germanic = try LanguageFamily.of("gem")
    let english = try Language.of("en")
    germanic.subfamilies                              // [East Germanic (gme), North Germanic (gmq), West Germanic (gmw)]
    germanic.languages.contains(english)              // false
    germanic.allLanguages.contains(english)           // true
    try LanguageFamily.of("gmw-ang").isWithin(germanic)   // true
    ```

=== "Python"

    ```python
    germanic = LanguageFamily["gem"]
    [f.code for f in germanic.subfamilies]            # ['gme', 'gmq', 'gmw']
    Language["en"] in germanic.languages              # False
    Language["en"] in germanic.all_languages          # True
    LanguageFamily["gmw-ang"].is_within(germanic)     # True
    ```

=== "TypeScript"

    ```ts
    const germanic = LanguageFamily.of("gem");
    germanic.subfamilies.map((it) => it.code)             // ["gme", "gmq", "gmw"]
    germanic.languages.includes(Language.of("en"))        // false
    germanic.allLanguages.includes(Language.of("en"))     // true
    LanguageFamily.of("gmw-ang").isWithin(germanic)       // true
    ```

=== "Go"

    ```go
    germanic := polyglossa.LookupFamily("gem")
    english := polyglossa.LookupLanguage("en")
    germanic.Subfamilies()                                     // [East Germanic (gme) North Germanic (gmq) West Germanic (gmw)]
    slices.Contains(germanic.Languages(), english)             // false
    slices.Contains(germanic.AllLanguages(), english)          // true
    polyglossa.LookupFamily("gmw-ang").IsWithin(germanic)      // true
    ```

=== "Rust"

    ```rust
    let germanic = LanguageFamily::of("gem")?;
    let english = Language::of("en")?;
    germanic.subfamilies().map(|f| f.code()).collect::<Vec<_>>()   // ["gme", "gmq", "gmw"]
    germanic.languages().any(|l| l == english)                     // false
    germanic.all_languages().any(|l| l == english)                 // true
    LanguageFamily::of("gmw-ang")?.is_within(germanic)             // true
    ```

Like `languages`, `allLanguages` leaves out an etymology-only variety that has its family from its language, as
American English has. To have those too, keep every language whose `family` is within the one you want.

A family is a group by descent, so a creole is not in the family of the language it comes from. For everything
that comes from Germanic, creoles included, ask for its proto-language's
[`descendants`](languages.md#ancestors-and-descendants).
