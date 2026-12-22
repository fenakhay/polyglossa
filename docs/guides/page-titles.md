# Page titles

Dictionaries write marks that a language's own spelling leaves out: Latin's macrons, the stress of a Russian
word, the vowels of an Arabic one. Wiktionary shows them, but leaves them out of its titles, so `amō` is on the
page `amo`. polyglossa works out the title as Wiktionary does, by the rules in its data, so a bot can find or link
the page of a word without asking the wiki.

## Without the marks

`stripDiacritics` gives a word as the title of its page has it:

=== "Kotlin"

    ```kotlin
    import com.fenakhay.polyglossa.Language

    Language.of("la").stripDiacritics("amō")          // "amo"
    Language.of("ru").stripDiacritics("ёлка моя́")     // "ёлка моя"
    Language.of("ar").stripDiacritics("كِتَاب")         // "كتاب"
    Language.of("fr").stripDiacritics("été")          // "été"
    Language.of("es").stripDiacritics("¿Qué tal?")    // "Qué tal"
    ```

=== "Java"

    ```java
    import com.fenakhay.polyglossa.Language;

    Language.of("la").stripDiacritics("amō");          // "amo"
    Language.of("ru").stripDiacritics("ёлка моя́");     // "ёлка моя"
    Language.of("ar").stripDiacritics("كِتَاب");         // "كتاب"
    Language.of("fr").stripDiacritics("été");          // "été"
    Language.of("es").stripDiacritics("¿Qué tal?");    // "Qué tal"
    ```

=== "Swift"

    ```swift
    import Polyglossa

    try Language.of("la").stripDiacritics("amō")          // "amo"
    try Language.of("ru").stripDiacritics("ёлка моя́")     // "ёлка моя"
    try Language.of("ar").stripDiacritics("كِتَاب")         // "كتاب"
    try Language.of("fr").stripDiacritics("été")          // "été"
    try Language.of("es").stripDiacritics("¿Qué tal?")    // "Qué tal"
    ```

=== "Python"

    ```python
    from polyglossa import Language

    Language["la"].strip_diacritics("amō")          # 'amo'
    Language["ru"].strip_diacritics("ёлка моя́")     # 'ёлка моя'
    Language["ar"].strip_diacritics("كِتَاب")         # 'كتاب'
    Language["fr"].strip_diacritics("été")          # 'été'
    Language["es"].strip_diacritics("¿Qué tal?")    # 'Qué tal'
    ```

=== "TypeScript"

    ```ts
    import { Language } from "polyglossa";

    Language.of("la").stripDiacritics("amō")          // "amo"
    Language.of("ru").stripDiacritics("ёлка моя́")     // "ёлка моя"
    Language.of("ar").stripDiacritics("كِتَاب")         // "كتاب"
    Language.of("fr").stripDiacritics("été")          // "été"
    Language.of("es").stripDiacritics("¿Qué tal?")    // "Qué tal"
    ```

=== "Go"

    ```go
    import "fenakhay.com/polyglossa/go"

    polyglossa.LookupLanguage("la").StripDiacritics("amō")          // "amo"
    polyglossa.LookupLanguage("ru").StripDiacritics("ёлка моя́")     // "ёлка моя"
    polyglossa.LookupLanguage("ar").StripDiacritics("كِتَاب")         // "كتاب"
    polyglossa.LookupLanguage("fr").StripDiacritics("été")          // "été"
    polyglossa.LookupLanguage("es").StripDiacritics("¿Qué tal?")    // "Qué tal"
    ```

=== "Rust"

    ```rust
    use polyglossa::Language;

    Language::of("la")?.strip_diacritics("amō")          // "amo"
    Language::of("ru")?.strip_diacritics("ёлка моя́")     // "ёлка моя"
    Language::of("ar")?.strip_diacritics("كِتَاب")         // "كتاب"
    Language::of("fr")?.strip_diacritics("été")          // "été"
    Language::of("es")?.strip_diacritics("¿Qué tal?")    // "Qué tal"
    ```

What goes depends on the language and on the script the word is in, which `detectScript` tells:

- The language's own rules come first. Russian loses its stress marks but keeps the dots of `ё`, and French, which
  has no rules, keeps every accent.
- An etymology-only variety with no rules has those of its language: New Latin loses its macrons as Latin does.
- Some scripts have rules for the languages that have none for them.
- One mark that ends a sentence goes, in any script, and so do an opening `¿` or `¡` and the spaces around the word.
  A word of nothing but punctuation keeps it: `?!` stays `?!`.

The result is in Unicode's NFC, as titles are, so an `e` with its accent apart comes back as one `é`. Pass plain
text: wiki markup counts as characters.

## The page of a word

`entryTitle` gives the whole title, with the namespace the language's entries are in:

=== "Kotlin"

    ```kotlin
    Language.of("la").entryTitle("amō")            // "amo"
    Language.of("la").entryTitle("*amō")           // "Reconstruction:Latin/amo"
    Language.of("ine-pro").entryTitle("*wódr̥")     // "Reconstruction:Proto-Indo-European/wódr̥"
    Language.of("tlh").entryTitle("Qapla'")        // "Appendix:Klingon/Qapla'"
    Language.of("mul").entryTitle("C#")            // "Unsupported titles/C`num`"
    ```

=== "Java"

    ```java
    Language.of("la").entryTitle("amō");            // "amo"
    Language.of("la").entryTitle("*amō");           // "Reconstruction:Latin/amo"
    Language.of("ine-pro").entryTitle("*wódr̥");     // "Reconstruction:Proto-Indo-European/wódr̥"
    Language.of("tlh").entryTitle("Qapla'");        // "Appendix:Klingon/Qapla'"
    Language.of("mul").entryTitle("C#");            // "Unsupported titles/C`num`"
    ```

=== "Swift"

    ```swift
    try Language.of("la").entryTitle(for: "amō")            // "amo"
    try Language.of("la").entryTitle(for: "*amō")           // "Reconstruction:Latin/amo"
    try Language.of("ine-pro").entryTitle(for: "*wódr̥")     // "Reconstruction:Proto-Indo-European/wódr̥"
    try Language.of("tlh").entryTitle(for: "Qapla'")        // "Appendix:Klingon/Qapla'"
    try Language.of("mul").entryTitle(for: "C#")            // "Unsupported titles/C`num`"
    ```

=== "Python"

    ```python
    Language["la"].entry_title("amō")            # 'amo'
    Language["la"].entry_title("*amō")           # 'Reconstruction:Latin/amo'
    Language["ine-pro"].entry_title("*wódr̥")     # 'Reconstruction:Proto-Indo-European/wódr̥'
    Language["tlh"].entry_title("Qapla'")        # "Appendix:Klingon/Qapla'"
    Language["mul"].entry_title("C#")            # 'Unsupported titles/C`num`'
    ```

=== "TypeScript"

    ```ts
    Language.of("la").entryTitle("amō")            // "amo"
    Language.of("la").entryTitle("*amō")           // "Reconstruction:Latin/amo"
    Language.of("ine-pro").entryTitle("*wódr̥")     // "Reconstruction:Proto-Indo-European/wódr̥"
    Language.of("tlh").entryTitle("Qapla'")        // "Appendix:Klingon/Qapla'"
    Language.of("mul").entryTitle("C#")            // "Unsupported titles/C`num`"
    ```

=== "Go"

    ```go
    polyglossa.LookupLanguage("la").EntryTitle("amō")            // "amo"
    polyglossa.LookupLanguage("la").EntryTitle("*amō")           // "Reconstruction:Latin/amo"
    polyglossa.LookupLanguage("ine-pro").EntryTitle("*wódr̥")     // "Reconstruction:Proto-Indo-European/wódr̥"
    polyglossa.LookupLanguage("tlh").EntryTitle("Qapla'")        // "Appendix:Klingon/Qapla'"
    polyglossa.LookupLanguage("mul").EntryTitle("C#")            // "Unsupported titles/C`num`"
    ```

=== "Rust"

    ```rust
    Language::of("la")?.entry_title("amō")            // "amo"
    Language::of("la")?.entry_title("*amō")           // "Reconstruction:Latin/amo"
    Language::of("ine-pro")?.entry_title("*wódr̥")     // "Reconstruction:Proto-Indo-European/wódr̥"
    Language::of("tlh")?.entry_title("Qapla'")        // "Appendix:Klingon/Qapla'"
    Language::of("mul")?.entry_title("C#")            // "Unsupported titles/C`num`"
    ```

| The word | Its page |
|---|---|
| Starts with `*` in any language | `Reconstruction:`, the name of its full language and the word without the `*` |
| Is in a reconstructed language or a substrate | The same, with the `*` or without |
| Is in an appendix-constructed language | `Appendix:`, the name of its full language and the word |
| Has something MediaWiki allows in no title, such as `#` or `[` | `Unsupported titles/`, with each such character by its name |
| Any other | The word itself |

It says where the page would be, and cannot know whether there is one. For a link to it, turn the spaces into
underscores and percent-encode the rest: `https://en.wiktionary.org/wiki/Reconstruction:Latin/amo`.

## A language's category

`categoryName` is the title, without `Category:`, of the category Wiktionary keeps for a language:

=== "Kotlin"

    ```kotlin
    Language.of("fr").categoryName       // "French language"
    Language.of("en-US").categoryName    // "American English"
    ```

=== "Java"

    ```java
    Language.of("fr").getCategoryName();       // "French language"
    Language.of("en-US").getCategoryName();    // "American English"
    ```

=== "Swift"

    ```swift
    try Language.of("fr").categoryName       // "French language"
    try Language.of("en-US").categoryName    // "American English"
    ```

=== "Python"

    ```python
    Language["fr"].category_name       # 'French language'
    Language["en-US"].category_name    # 'American English'
    ```

=== "TypeScript"

    ```ts
    Language.of("fr").categoryName       // "French language"
    Language.of("en-US").categoryName    // "American English"
    ```

=== "Go"

    ```go
    polyglossa.LookupLanguage("fr").CategoryName()       // "French language"
    polyglossa.LookupLanguage("en-US").CategoryName()    // "American English"
    ```

=== "Rust"

    ```rust
    Language::of("fr")?.category_name()       // "French language"
    Language::of("en-US")?.category_name()    // "American English"
    ```

## How close it is to Wiktionary

Checked against Wiktionary itself in December 2026:

| What was asked | Answers | Different |
|---|---|---|
| `stripDiacritics`, on texts made from the characters of 520 languages' rules and scripts | 5,370 | 10 |
| `entryTitle`, against the page a link by `{{m}}` goes to | 1,079 | 29 |
| `categoryName` | 800 | 0 |

The differences, all but the last of them on purpose:

- **Pages split by language.** Wiktionary has divided a few pages that were too long, and links Latin's `a` to
  `a/languages A to L`. polyglossa gives `a`.
- **Reconstructed terms of Undetermined.** Wiktionary makes no link for `*a` in Undetermined (`und`); polyglossa
  gives `Reconstruction:Undetermined/a`.
- **Texts of several scripts in Translingual or Undetermined.** These two are written in every script, and
  Wiktionary [breaks some ties between scripts](detecting-scripts.md#in-no-language) by the order of a Lua table.
  Where the two take a text to be in different scripts, the rules differ as well.

Wiktionary also refuses a term of a reconstructed language that has no `*`, which polyglossa takes. And it has a few
pages under names of their own, such as those of words too long for a title, which polyglossa does not know.
