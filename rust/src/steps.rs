use std::collections::HashMap;
use std::ops::RangeInclusive;

use crate::handle::holds;
use crate::normalization::is_punctuation;
use crate::read;

/// Replacements made in a text one after another, as `catalog.tsv` writes them and the Kotlin library's
/// `TitleSteps` describes: how Wiktionary turns a word as it is written into the title of its page.
///
/// A step is alternatives, tried in order at each character from the start of the text: the first that matches
/// is replaced, and the search goes on after it.
#[derive(Debug, Default)]
pub(crate) struct TitleSteps(Vec<Vec<Alternative>>);

/// One pattern and what replaces it. A pattern's parts are what is between its brackets, counted from 1, and 0
/// is all of what matched.
#[derive(Debug)]
struct Alternative {
    pieces: Vec<Piece>,
    replacement: Vec<Replacement>,
    parts: usize,
}

#[derive(Debug)]
enum Replacement {
    Character(char),
    Part(usize),
}

/// One unit of a pattern.
#[derive(Debug)]
enum Piece {
    Start,
    End,
    /// The start or the end of a part, whose place goes there in the bounds.
    Bound(usize),
    /// Where the character before is outside the set and the one after is in it, the ends of the text counting
    /// as U+0000.
    Edge(Characters),
    /// From `least` to `most` characters of `set`, as few as will do when it is `lazy`.
    Run {
        set: Characters,
        least: usize,
        most: usize,
        lazy: bool,
    },
}

#[derive(Debug)]
struct Characters {
    negated: bool,
    spaces: bool,
    punctuation: bool,
    ranges: Vec<RangeInclusive<u32>>,
}

impl TitleSteps {
    pub(crate) fn read(cell: &str) -> Result<Self, String> {
        if cell.is_empty() {
            return Ok(TitleSteps::default());
        }
        cell.split('/')
            .map(|step| step.split('|').map(Alternative::read).collect())
            .collect::<Result<_, _>>()
            .map(TitleSteps)
    }

    /// `text` after every step, with `prepare` done to it before each.
    pub(crate) fn apply(
        &self,
        text: Vec<char>,
        prepare: impl Fn(Vec<char>) -> Vec<char>,
    ) -> Vec<char> {
        self.0
            .iter()
            .fold(text, |text, step| replace_all(&prepare(text), step))
    }
}

fn replace_all(text: &[char], step: &[Alternative]) -> Vec<char> {
    let mut result = Vec::with_capacity(text.len());
    let mut at = 0;
    while at < text.len() {
        let end = step
            .iter()
            .find_map(|choice| choice.replace(text, at, &mut result));
        at = end.unwrap_or_else(|| {
            result.push(text[at]);
            at + 1
        });
    }
    result
}

impl Alternative {
    fn read(written: &str) -> Result<Self, String> {
        let broken = || format!("no title steps {written}");
        let (pattern, into) = written.split_once('>').ok_or_else(broken)?;
        let mut parts = 0;
        let pieces = pattern
            .split(' ')
            .map(|unit| {
                parts += usize::from(unit == "(");
                Piece::read(unit, parts)
            })
            .collect::<Result<Vec<_>, _>>()?;
        if !pieces.iter().any(Piece::needs_a_character) {
            return Err(format!("a pattern that nothing matches {written}"));
        }
        let replacement = into
            .split(' ')
            .filter(|unit| !unit.is_empty())
            .map(|unit| match unit.strip_prefix('%') {
                Some(part) => part
                    .parse()
                    .ok()
                    .filter(|&part| part <= parts)
                    .map(Replacement::Part)
                    .ok_or_else(broken),
                None => read::character(unit).map(Replacement::Character),
            })
            .collect::<Result<_, _>>()?;
        Ok(Alternative {
            pieces,
            replacement,
            parts,
        })
    }

    /// Adds what replaces a match in `text` at `start` to `result`, and gives the end of the match.
    fn replace(&self, text: &[char], start: usize, result: &mut Vec<char>) -> Option<usize> {
        let mut bounds = vec![0; 2 * (self.parts + 1)];
        let end = matched(&self.pieces, text, start, &mut bounds)?;
        bounds[0] = start;
        bounds[1] = end;
        for one in &self.replacement {
            match *one {
                Replacement::Character(character) => result.push(character),
                Replacement::Part(part) => {
                    result.extend_from_slice(&text[bounds[2 * part]..bounds[2 * part + 1]]);
                }
            }
        }
        Some(end)
    }
}

/// Where a match of `pieces` in `text` that starts at `at` ends; `bounds` get where each part starts and ends.
fn matched(pieces: &[Piece], text: &[char], at: usize, bounds: &mut [usize]) -> Option<usize> {
    let Some((piece, rest)) = pieces.split_first() else {
        return Some(at);
    };
    match piece {
        Piece::Start if at != 0 => return None,
        Piece::End if at != text.len() => return None,
        Piece::Start | Piece::End => {}
        Piece::Bound(bound) => bounds[*bound] = at,
        Piece::Edge(set) => {
            let before = at.checked_sub(1).map_or('\0', |before| text[before]);
            let after = text.get(at).copied().unwrap_or('\0');
            if set.contains(before) || !set.contains(after) {
                return None;
            }
        }
        Piece::Run {
            set,
            least,
            most,
            lazy,
        } => {
            let there = text[at..]
                .iter()
                .take(*most)
                .take_while(|&&it| set.contains(it))
                .count();
            let mut end = |count| matched(rest, text, at + count, bounds);
            return if *lazy {
                (*least..=there).find_map(&mut end)
            } else {
                (*least..=there).rev().find_map(&mut end)
            };
        }
    }
    matched(rest, text, at, bounds)
}

impl Piece {
    fn needs_a_character(&self) -> bool {
        matches!(self, Piece::Run { least: 1.., .. })
    }

    /// The unit `written` is, where `part` is the part that was opened last.
    fn read(written: &str, part: usize) -> Result<Self, String> {
        match written {
            "^" => return Ok(Piece::Start),
            "$" => return Ok(Piece::End),
            "(" => return Ok(Piece::Bound(2 * part)),
            ")" => return Ok(Piece::Bound(2 * part + 1)),
            _ => {}
        }
        if let Some(edge) = written.strip_prefix('%') {
            return Characters::read(edge).map(Piece::Edge);
        }
        let bare = written.trim_end_matches(['?', '*', '+', '~']);
        let (least, most, lazy) = match &written[bare.len()..] {
            "?" => (0, 1, false),
            "*" => (0, usize::MAX, false),
            "+" => (1, usize::MAX, false),
            "~" => (0, usize::MAX, true),
            _ => (1, 1, false),
        };
        Ok(Piece::Run {
            set: Characters::read(bare)?,
            least,
            most,
            lazy,
        })
    }
}

impl Characters {
    fn read(written: &str) -> Result<Self, String> {
        let (negated, members) = match written.strip_prefix('!') {
            Some(members) => (true, members),
            None => (false, written),
        };
        let mut set = Characters {
            negated,
            spaces: false,
            punctuation: false,
            ranges: Vec::new(),
        };
        for member in members.split(',') {
            match member {
                "" => return Err("no characters".to_owned()),
                "s" => set.spaces = true,
                "p" => set.punctuation = true,
                range => set.ranges.extend(read::ranges(range)?),
            }
        }
        let ordered = set.ranges.iter().all(|it| !it.is_empty())
            && set
                .ranges
                .is_sorted_by(|one, next| one.end() < next.start());
        if ordered {
            Ok(set)
        } else {
            Err(format!("characters out of order: {written}"))
        }
    }

    fn contains(&self, character: char) -> bool {
        let within = holds(&self.ranges, u32::from(character))
            || (self.spaces && is_space(character))
            || (self.punctuation && is_punctuation(character));
        within != self.negated
    }
}

/// Whether `character` is a space, a separator or tab to carriage return, which leaves out U+0085.
pub(crate) fn is_space(character: char) -> bool {
    character != '\u{85}' && character.is_whitespace()
}

/// How one language's words become titles: the steps for each script it names, by its code, and under none those
/// for any script.
#[derive(Debug)]
pub(crate) struct TitleRules(HashMap<String, TitleSteps>);

impl TitleRules {
    pub(crate) fn read(cell: &str) -> Result<Option<Self>, String> {
        if cell.is_empty() {
            return Ok(None);
        }
        cell.split(';')
            .map(|variant| {
                let (script, steps) = variant
                    .split_once(':')
                    .ok_or_else(|| format!("no title steps for a script: {variant}"))?;
                Ok((script.to_owned(), TitleSteps::read(steps)?))
            })
            .collect::<Result<_, _>>()
            .map(|steps| Some(TitleRules(steps)))
    }

    /// The steps for any script.
    pub(crate) fn common(&self) -> Option<&TitleSteps> {
        self.0.get("")
    }

    /// The steps for the script with `code`; Traditional and Simplified Han have those of Han.
    pub(crate) fn for_script(&self, code: &str) -> Option<&TitleSteps> {
        let han = || self.0.get("Hani").filter(|_| code.starts_with("Han"));
        self.0.get(code).or_else(han)
    }
}
