use crate::normalization::{compose, decompose, is_punctuation};
use crate::steps::{TitleSteps, is_space};
use crate::{Language, LanguageType, Script};

const SUBSTRATES: &str = "qfa-sub";

/// What ends a sentence in one script or another, which a title leaves out.
const CLOSING: &str = "؟?!;՛՜՞՟？！︖︕।॥။၊་།";

/// What [`Language::strip_diacritics`] gives.
pub(crate) fn strip(language: Language<'_>, text: &str) -> String {
    if text.is_empty() {
        return String::new();
    }
    let script = language.detect_script(text);
    let fix = |text| match script {
        Some(script) => script.record().title_fixes.apply(text, |text| text),
        None => text,
    };
    let mut stripped = decompose(fix(text.chars().collect()));
    for steps in steps(language, script) {
        stripped = steps.apply(stripped, decompose);
    }
    let composed = compose(decompose(fix(stripped)));
    without_ends(&composed).iter().collect()
}

/// The steps of `language`, or else of the nearest it is a variety of that has rules, for a word in `script`,
/// then those for any script; or if there are neither, those of the script itself.
fn steps<'cat>(
    language: Language<'cat>,
    script: Option<Script<'cat>>,
) -> impl Iterator<Item = &'cat TitleSteps> {
    let rules = language
        .with_parents()
        .find_map(|language| language.record().title_rules.as_ref());
    let own = rules.and_then(|rules| rules.for_script(script?.code()));
    let common = rules.and_then(|rules| rules.common());
    let general = match (own, common) {
        (None, None) => script.map(|script| &script.record().title_steps),
        _ => None,
    };
    [own, common, general].into_iter().flatten()
}

/// `text` without the spaces around it, an opening `¿` or `¡` and one closing mark with the spaces before it; all
/// of it when nothing but spaces and punctuation would be left.
fn without_ends(text: &[char]) -> &[char] {
    let trimmed = trim_end(text, |it| it.is_ascii() && is_space(it));
    let start = trimmed
        .iter()
        .position(|&it| !it.is_ascii() || !is_space(it));
    let Some(start) = start else {
        return text;
    };
    let mut trimmed = &trimmed[start..];
    if trimmed.iter().all(|&it| is_space(it) || is_punctuation(it)) {
        return trimmed;
    }
    if let ['¿' | '¡', rest @ ..] = trimmed {
        trimmed = rest;
    }
    if let [rest @ .., last] = trimmed {
        if CLOSING.contains(*last) {
            trimmed = rest;
        }
    }
    trim_end(trimmed, is_space)
}

fn trim_end(text: &[char], left_out: impl Fn(char) -> bool) -> &[char] {
    let kept = text.iter().rposition(|&it| !left_out(it));
    &text[..kept.map_or(0, |at| at + 1)]
}

/// What [`Language::entry_title`] gives.
pub(crate) fn entry(language: Language<'_>, term: &str) -> String {
    if term.is_empty() {
        return String::new();
    }
    let bare = term.strip_prefix('*').filter(|bare| !bare.is_empty());
    let page = supported(strip(language, bare.unwrap_or(term)));
    let full = language.full();
    if bare.is_some()
        || full.language_type() == LanguageType::Reconstructed
        || is_substrate(language)
    {
        format!("Reconstruction:{}/{page}", full.name())
    } else if full.language_type() == LanguageType::AppendixConstructed {
        format!("Appendix:{}/{page}", full.name())
    } else {
        page
    }
}

fn is_substrate(language: Language<'_>) -> bool {
    language
        .family()
        .is_some_and(|family| family.code() == SUBSTRATES)
}

/// `title`, or if `MediaWiki` allows no such title, the one Wiktionary has the page under: `C#` is at
/// ``Unsupported titles/C`num` ``.
fn supported(title: String) -> String {
    let relative = |segment: &str| matches!(segment, "." | "..");
    let allowed = !title.contains(['#', '<', '>', '[', ']', '_', '{', '|', '}', '\u{fffd}'])
        && !title.contains("~~~")
        && !title.split('/').any(relative);
    if allowed {
        return title;
    }
    let mut out = String::from("Unsupported titles");
    for segment in title.split('/') {
        out.push('/');
        if relative(segment) {
            out.push_str(&"`period`".repeat(segment.len()));
            continue;
        }
        let mut rest = segment;
        while let Some(character) = rest.chars().next() {
            let after = rest.trim_start_matches(character);
            let run = rest.len() - after.len();
            if character == '~' {
                out.push_str(&if run < 3 {
                    "~".repeat(run)
                } else {
                    "`tilde`".repeat(run)
                });
                rest = after;
                continue;
            }
            match unsupported(character) {
                Some(name) => {
                    out.push('`');
                    out.push_str(name);
                    out.push('`');
                }
                None => out.push(character),
            }
            rest = &rest[character.len_utf8()..];
        }
    }
    out
}

/// What Wiktionary writes in titles for the characters `MediaWiki` allows in none.
fn unsupported(character: char) -> Option<&'static str> {
    Some(match character {
        '#' => "num",
        '<' => "lt",
        '>' => "gt",
        '[' => "lsqb",
        ']' => "rsqb",
        '_' => "lowbar",
        '`' => "grave",
        '{' => "lcub",
        '|' => "vert",
        '}' => "rcub",
        '\u{fffd}' => "repl",
        _ => return None,
    })
}

/// What [`Language::category_name`] gives.
pub(crate) fn category(language: Language<'_>) -> String {
    let mut name = language.name();
    if is_substrate(language) {
        name = name.strip_prefix("the ").unwrap_or(name);
        name = name.strip_prefix("a ").unwrap_or(name);
    }
    let whole = language.is_etymology_only()
        || ["Language", "language", "Lect", "lect"]
            .iter()
            .any(|ending| name.ends_with(ending));
    let mut characters = name.chars();
    let first = characters.next().into_iter().flat_map(char::to_uppercase);
    first
        .chain(characters)
        .chain(if whole { "" } else { " language" }.chars())
        .collect()
}
