use std::sync::OnceLock;

use crate::handle::LanguageId;
use crate::{Catalog, Language, LanguageFamily};

/// What each language comes from, as Wiktionary's `Language:getAncestors` in `Module:languages` finds it: the
/// ancestors its data gives, or else those of the language it is a variety of, or else the proto-language of the
/// nearest family that has one.
#[derive(Debug)]
pub(crate) struct Ancestry {
    origins: Vec<Vec<LanguageId>>,
    descendants: OnceLock<Vec<Vec<LanguageId>>>,
}

impl Ancestry {
    pub(crate) fn new(catalog: &Catalog) -> Self {
        Ancestry {
            origins: catalog.languages().map(origins_of).collect(),
            descendants: OnceLock::new(),
        }
    }

    /// Everything `language` descends from, each once: what it comes from, then what those come from.
    pub(crate) fn lineage(&self, language: LanguageId) -> Vec<LanguageId> {
        let mut lineage = Vec::new();
        let mut generation = vec![language];
        while !generation.is_empty() {
            let mut following = Vec::new();
            for &origin in generation.iter().flat_map(|member| &self.origins[member.0]) {
                if origin != language && !lineage.contains(&origin) {
                    lineage.push(origin);
                    following.push(origin);
                }
            }
            generation = following;
        }
        lineage
    }

    /// The lineage of `language`, then the languages with a variety there, as Middle Persian has Late Middle
    /// Persian in Persian's. One that itself descends from the variety, as English does from Early Modern
    /// English, comes after it and is left out.
    pub(crate) fn forebears(&self, language: Language<'_>) -> Vec<LanguageId> {
        let lineage = self.lineage(language.0.id);
        let mut forebears = lineage.clone();
        for &ancestor in &lineage {
            for parent in Language::new(language.0.catalog, ancestor)
                .with_parents()
                .skip(1)
            {
                let id = parent.0.id;
                if parent == language || self.lineage(id).contains(&ancestor) {
                    break;
                }
                if !forebears.contains(&id) {
                    forebears.push(id);
                }
            }
        }
        forebears
    }

    /// The languages that have `language` among their forebears, sorted by code.
    pub(crate) fn descendants(&self, language: Language<'_>) -> &[LanguageId] {
        let descendants = self.descendants.get_or_init(|| {
            let mut descendants = vec![Vec::new(); self.origins.len()];
            for descendant in language.0.catalog.languages() {
                for forebear in self.forebears(descendant) {
                    descendants[forebear.0].push(descendant.0.id);
                }
            }
            descendants
        });
        &descendants[language.0.id.0]
    }
}

/// What `language` comes from directly. Of the ancestors it has from its parent, those that come from it are left
/// out, as Early Modern English, English's own ancestor, is for Early Modern English.
fn origins_of(language: Language<'_>) -> Vec<LanguageId> {
    let own = &language.record().ancestors;
    if !own.is_empty() {
        return own.clone();
    }
    let inherited: Vec<LanguageId> = recorded(language)
        .iter()
        .copied()
        .filter(|&id| {
            let ancestor = Language::new(language.0.catalog, id);
            ancestor != language && !reaches(ancestor, language)
        })
        .collect();
    if inherited.is_empty() {
        return proto_language_over(language)
            .map(|proto_language| proto_language.0.id)
            .into_iter()
            .collect();
    }
    inherited
}

/// The ancestors the data gives `language`, or else the nearest of its parents that is given any.
fn recorded(language: Language<'_>) -> &[LanguageId] {
    language
        .with_parents()
        .map(|current| current.record().ancestors.as_slice())
        .find(|ancestors| !ancestors.is_empty())
        .unwrap_or_default()
}

/// The proto-language of the nearest family over `language` that has one, leaving out `language` itself and, for
/// an etymology-only variety, one that descends from it.
fn proto_language_over(language: Language<'_>) -> Option<Language<'_>> {
    language
        .family()?
        .with_parents()
        .filter_map(LanguageFamily::proto_language)
        .find(|&proto_language| {
            proto_language != language
                && !(language.is_etymology_only() && reaches(proto_language, language))
        })
}

/// Whether recorded ancestors lead from `start` to `target`.
fn reaches(start: Language<'_>, target: Language<'_>) -> bool {
    let mut seen = vec![start.0.id];
    let mut at = 0;
    while let Some(&id) = seen.get(at) {
        for &ancestor in recorded(Language::new(start.0.catalog, id)) {
            if ancestor == target.0.id {
                return true;
            }
            if !seen.contains(&ancestor) {
                seen.push(ancestor);
            }
        }
        at += 1;
    }
    false
}
