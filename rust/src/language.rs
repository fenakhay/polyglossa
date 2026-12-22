use std::fmt;

use crate::handle::{FamilyId, LanguageId, Link, Ref, ScriptId};
use crate::steps::TitleRules;
use crate::{Catalog, Error, LanguageFamily, Script, titles};

/// What kind of language Wiktionary takes one to be, which decides where its entries may live.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Hash)]
pub enum LanguageType {
    /// A language with entries of its own.
    Regular,
    /// A reconstructed language, whose entries live in the Reconstruction namespace.
    Reconstructed,
    /// A constructed language whose entries live in the Appendix namespace.
    AppendixConstructed,
    /// A variety named in etymologies only.
    EtymologyOnly,
}

impl LanguageType {
    /// Wiktionary's word for it: `regular`, `reconstructed`, `appendix-constructed` or `etymology-only`.
    #[must_use]
    pub fn as_str(self) -> &'static str {
        match self {
            LanguageType::Regular => "regular",
            LanguageType::Reconstructed => "reconstructed",
            LanguageType::AppendixConstructed => "appendix-constructed",
            LanguageType::EtymologyOnly => "etymology-only",
        }
    }
}

impl fmt::Display for LanguageType {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        f.write_str(self.as_str())
    }
}

/// A variety of a language Wiktionary names without giving it a code, such as a dialect.
#[derive(Debug, Clone, PartialEq, Eq, Hash)]
pub struct Variety {
    /// Its name.
    pub name: String,
    /// The other names it goes by.
    pub other_names: Vec<String>,
}

#[derive(Debug)]
pub(crate) struct LanguageRecord {
    pub(crate) code: String,
    pub(crate) name: String,
    pub(crate) language_type: LanguageType,
    pub(crate) wikidata: Option<String>,
    pub(crate) aliases: Vec<String>,
    pub(crate) varieties: Vec<Variety>,
    pub(crate) family: Option<Link<FamilyId>>,
    pub(crate) scripts: Vec<Link<ScriptId>>,
    pub(crate) ancestors: Vec<LanguageId>,
    pub(crate) parent: Option<LanguageId>,
    pub(crate) etymology_only_varieties: Vec<LanguageId>,
    pub(crate) title_rules: Option<TitleRules>,
}

/// One language as English Wiktionary's `Module:languages` and `Module:etymology languages` describe it.
#[derive(Clone, Copy, PartialEq, Eq, Hash)]
pub struct Language<'cat>(pub(crate) Ref<'cat, LanguageId>);

impl<'cat> Language<'cat> {
    pub(crate) fn new(catalog: &'cat Catalog, id: LanguageId) -> Self {
        Language(Ref { catalog, id })
    }

    pub(crate) fn record(self) -> &'cat LanguageRecord {
        &self.0.catalog.languages[self.0.id.0]
    }

    /// Its code, as `en` or `en-US`.
    #[must_use]
    pub fn code(self) -> &'cat str {
        &self.record().code
    }

    /// Its name, as its section in an entry is headed.
    #[must_use]
    pub fn name(self) -> &'cat str {
        &self.record().name
    }

    /// What kind of language it is.
    #[must_use]
    pub fn language_type(self) -> LanguageType {
        self.record().language_type
    }

    /// Its Wikidata item, as `Q1860`.
    #[must_use]
    pub fn wikidata(self) -> Option<&'cat str> {
        self.record().wikidata.as_deref()
    }

    /// The other names Wiktionary gives it.
    #[must_use]
    pub fn aliases(self) -> &'cat [String] {
        &self.record().aliases
    }

    /// The varieties Wiktionary names without a code of their own.
    #[must_use]
    pub fn varieties(self) -> &'cat [Variety] {
        &self.record().varieties
    }

    /// Whether it is named in etymologies only, with no section of its own in an entry.
    #[must_use]
    pub fn is_etymology_only(self) -> bool {
        self.record().language_type == LanguageType::EtymologyOnly
    }

    /// The family it belongs to; an etymology-only variety with none of its own has that of the nearest of its
    /// parents that has one, as American English has English's through North American English.
    #[must_use]
    pub fn family(self) -> Option<LanguageFamily<'cat>> {
        let catalog = self.0.catalog;
        self.with_parents()
            .find_map(|language| language.record().family.as_ref())
            .and_then(Link::known)
            .map(|id| LanguageFamily::new(catalog, id))
    }

    /// The scripts it is written in, most usual first, those the catalog knows.
    pub fn scripts(self) -> impl Iterator<Item = Script<'cat>> {
        let catalog = self.0.catalog;
        self.record()
            .scripts
            .iter()
            .filter_map(Link::known)
            .map(move |id| Script::new(catalog, id))
    }

    /// The languages Wiktionary's data says it comes from directly, those the catalog knows. Most languages are
    /// given none, as their family says enough: [`lineage`](Self::lineage) reads it too.
    #[must_use = "iterators are lazy and do nothing unless consumed"]
    pub fn ancestors(self) -> impl ExactSizeIterator<Item = Language<'cat>> + DoubleEndedIterator {
        let catalog = self.0.catalog;
        self.record()
            .ancestors
            .iter()
            .map(move |&id| Language::new(catalog, id))
    }

    /// Every language it descends from, each once: what it comes from, then what those come from, as far back as
    /// Wiktionary's `getAncestors` leads.
    ///
    /// A language comes from its [`ancestors`](Self::ancestors); or, given none, from those of the language it is
    /// a variety of; or else from the proto-language of the nearest family over it that has one.
    ///
    /// ```
    /// use polyglossa::Language;
    ///
    /// let lineage: Vec<_> = Language::of("fi")?.lineage().map(|l| l.name()).collect();
    /// assert_eq!(lineage, ["Proto-Finnic", "Proto-Uralic"]);
    /// # Ok::<(), polyglossa::Error>(())
    /// ```
    #[must_use = "iterators are lazy and do nothing unless consumed"]
    pub fn lineage(self) -> impl ExactSizeIterator<Item = Language<'cat>> + DoubleEndedIterator {
        let catalog = self.0.catalog;
        catalog
            .ancestry()
            .lineage(self.0.id)
            .into_iter()
            .map(move |id| Language::new(catalog, id))
    }

    /// Every language that descends from it, sorted by code: those that say so by
    /// [`is_descended_from`](Self::is_descended_from).
    #[must_use = "iterators are lazy and do nothing unless consumed"]
    pub fn descendants(
        self,
    ) -> impl ExactSizeIterator<Item = Language<'cat>> + DoubleEndedIterator {
        let catalog = self.0.catalog;
        catalog
            .ancestry()
            .descendants(self)
            .iter()
            .map(move |&id| Language::new(catalog, id))
    }

    /// Whether it descends from `other`: whether `other` is in its [`lineage`](Self::lineage), or has a variety
    /// there, as Middle Persian has Late Middle Persian in Persian's. Being a variety of `other` is not
    /// enough: American English does not descend from English.
    ///
    /// Wiktionary's `hasAncestor` also counts every variety of an ancestor, and so has French descend from New
    /// Latin; this does not.
    #[must_use]
    pub fn is_descended_from(self, other: Language<'_>) -> bool {
        let catalog = self.0.catalog;
        catalog
            .ancestry()
            .forebears(self)
            .into_iter()
            .any(|id| Language::new(catalog, id) == other)
    }

    /// The language an etymology-only variety belongs to; none for any other.
    #[must_use]
    pub fn parent(self) -> Option<Language<'cat>> {
        self.record()
            .parent
            .map(|id| Language::new(self.0.catalog, id))
    }

    /// The etymology-only varieties that have it as their [`parent`](Self::parent), sorted by code. One may have
    /// varieties of its own, as North American English has American English. [`varieties`](Self::varieties) are
    /// those with no code.
    #[must_use = "iterators are lazy and do nothing unless consumed"]
    pub fn etymology_only_varieties(
        self,
    ) -> impl ExactSizeIterator<Item = Language<'cat>> + DoubleEndedIterator {
        let catalog = self.0.catalog;
        self.record()
            .etymology_only_varieties
            .iter()
            .map(move |&id| Language::new(catalog, id))
    }

    /// The full language this stands for: itself, or for an etymology-only variety the one it belongs to.
    #[must_use]
    pub fn full(self) -> Language<'cat> {
        self.with_parents()
            .find(|language| !language.is_etymology_only() || language.parent().is_none())
            .or_else(|| self.with_parents().last())
            .unwrap_or(self)
    }

    /// The script `text` is written in, among this language's [`scripts`](Self::scripts), as Wiktionary's
    /// `findBestScript` finds it, or none when none of them has any of its characters.
    ///
    /// Spaces and ASCII punctuation are left out, and the scripts are tried in order: the first that has every
    /// character wins, or else the one with the most of them, the earlier on a tie. Chinese and the other
    /// languages written in Han give Traditional or Simplified Han when more of the characters mark one than the
    /// other, and Han when as many mark each. A language written in every script finds it as
    /// [`Catalog::detect_script`] does, and an etymology-only variety with no scripts of its own uses its
    /// language's. Pass plain text: wiki markup counts as characters.
    ///
    /// ```
    /// use polyglossa::Language;
    ///
    /// assert_eq!(Language::of("sh")?.detect_script("Москва").map(|s| s.code()), Some("Cyrl"));
    /// assert_eq!(Language::of("zh")?.detect_script("語言").map(|s| s.code()), Some("Hant"));
    /// # Ok::<(), polyglossa::Error>(())
    /// ```
    #[must_use]
    pub fn detect_script(self, text: &str) -> Option<Script<'cat>> {
        self.0.catalog.detection().detect_in(self, text)
    }

    /// `text` as the title of its page has it: without the marks dictionaries and grammars add to this language
    /// and its own spelling leaves out, as Wiktionary's `stripDiacritics` leaves them out.
    ///
    /// Which ones go depends on the language and on the script of `text`, which
    /// [`detect_script`](Self::detect_script) tells: Latin loses its macrons, Russian its stress marks but not the
    /// dots of `ё`, Arabic its vowels; French keeps every accent. One mark that ends a sentence goes too, with an
    /// opening `¿` or `¡`, and so do the spaces around the text. An etymology-only variety with no rules of its
    /// own has its language's. The result is in Unicode's NFC, as titles are. Pass plain text: wiki markup counts
    /// as characters.
    ///
    /// ```
    /// use polyglossa::Language;
    ///
    /// assert_eq!(Language::of("la")?.strip_diacritics("amō"), "amo");
    /// assert_eq!(Language::of("ru")?.strip_diacritics("ёлка моя́"), "ёлка моя");
    /// assert_eq!(Language::of("fr")?.strip_diacritics("été"), "été");
    /// # Ok::<(), polyglossa::Error>(())
    /// ```
    #[must_use]
    pub fn strip_diacritics(self, text: &str) -> String {
        titles::strip(self, text)
    }

    /// The title of the page English Wiktionary has `term` on, if it has it: `term` stripped as
    /// [`strip_diacritics`](Self::strip_diacritics) does, in the namespace its language's entries are in.
    ///
    /// A term that starts with `*` is reconstructed, and is under `Reconstruction:` and the name of its
    /// [`full`](Self::full) language, without the `*`; so is any term of a reconstructed language or of a
    /// substrate, with the `*` or without. A term of an appendix-constructed language is under `Appendix:`. A
    /// title `MediaWiki` does not allow, such as `C#`, is under `Unsupported titles/`.
    ///
    /// A few pages are too long to be one, and have most of their languages on pages under them, such as
    /// `a/languages A to L`: this gives the title those are under, `a`.
    ///
    /// ```
    /// use polyglossa::Language;
    ///
    /// assert_eq!(Language::of("la")?.entry_title("amō"), "amo");
    /// assert_eq!(Language::of("la")?.entry_title("*amō"), "Reconstruction:Latin/amo");
    /// assert_eq!(Language::of("tlh")?.entry_title("Qapla'"), "Appendix:Klingon/Qapla'");
    /// # Ok::<(), polyglossa::Error>(())
    /// ```
    #[must_use]
    pub fn entry_title(self, term: &str) -> String {
        titles::entry(self, term)
    }

    /// The title, without `Category:`, of the category Wiktionary keeps for it: `French language`, or for an
    /// etymology-only variety its name alone, `American English`.
    #[must_use]
    pub fn category_name(self) -> String {
        titles::category(self)
    }

    /// Itself, then its parent, its parent's parent and so on, each once.
    pub(crate) fn with_parents(self) -> impl Iterator<Item = Language<'cat>> {
        let mut seen = Vec::new();
        std::iter::successors(Some(self), |language| language.parent()).take_while(
            move |language| {
                let first = !seen.contains(&language.0.id);
                seen.push(language.0.id);
                first
            },
        )
    }
}

impl Language<'static> {
    /// The language with `code`.
    ///
    /// # Errors
    ///
    /// [`Error::UnknownLanguage`] when Wiktionary has none.
    pub fn of(code: &str) -> Result<Self, Error> {
        Catalog::bundled().of(code)
    }

    /// The language with `code`, or none when Wiktionary has none.
    #[must_use]
    pub fn get(code: &str) -> Option<Self> {
        Catalog::bundled().get(code)
    }

    /// The language called `name`, as its section in an entry is headed.
    #[must_use]
    pub fn named(name: &str) -> Option<Self> {
        Catalog::bundled().named(name)
    }

    /// Every language that goes by `name`, as its own name or an alias, in upper or lower case and with or without
    /// its accents; see [`Catalog::search`].
    ///
    /// ```
    /// use polyglossa::Language;
    ///
    /// let found: Vec<_> = Language::search("farsi").map(|l| l.name()).collect();
    /// assert_eq!(found, ["Persian"]);
    /// ```
    #[must_use = "iterators are lazy and do nothing unless consumed"]
    pub fn search(name: &str) -> impl ExactSizeIterator<Item = Self> + DoubleEndedIterator + use<> {
        Catalog::bundled().search(name)
    }

    /// Every language and etymology-only variety, sorted by code.
    #[must_use = "iterators are lazy and do nothing unless consumed"]
    pub fn all() -> impl ExactSizeIterator<Item = Self> + DoubleEndedIterator {
        Catalog::bundled().languages()
    }
}

impl fmt::Debug for Language<'_> {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        write!(f, "Language({})", self.code())
    }
}

impl fmt::Display for Language<'_> {
    fn fmt(&self, f: &mut fmt::Formatter<'_>) -> fmt::Result {
        write!(f, "{} ({})", self.name(), self.code())
    }
}
