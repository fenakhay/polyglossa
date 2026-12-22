use std::collections::HashMap;
use std::ops::RangeInclusive;
use std::sync::OnceLock;

use crate::handle::holds;
use crate::read;

/// What Unicode says of the characters that are others put together, as the Kotlin library's `Normalization`
/// reads it: decompositions (`D`), combining classes (`C`), characters composition leaves apart (`X`) and
/// punctuation (`P`). The standard library does not know them.
const NORMALIZATION_TSV: &str = include_str!("../normalization.tsv");

/// Hangul's syllables, which Unicode composes by counting.
const SYLLABLES: u32 = 0xAC00;
const LEADS: u32 = 0x1100;
const VOWELS: u32 = 0x1161;
const TRAILS: u32 = 0x11A7;
const LEAD_COUNT: u32 = 19;
const VOWEL_COUNT: u32 = 21;
const TRAIL_COUNT: u32 = 28;
const SYLLABLE_COUNT: u32 = LEAD_COUNT * VOWEL_COUNT * TRAIL_COUNT;

/// The first character that has a decomposition, and the first combining mark.
const FIRST_DECOMPOSED: char = '\u{c0}';
const FIRST_MARK: char = '\u{300}';

struct Normalization {
    decompositions: HashMap<char, Vec<char>>,
    compositions: HashMap<(char, char), char>,
    classes: HashMap<char, u8>,
    punctuation: Vec<RangeInclusive<u32>>,
}

fn data() -> &'static Normalization {
    static DATA: OnceLock<Normalization> = OnceLock::new();
    DATA.get_or_init(|| {
        Normalization::read(NORMALIZATION_TSV).expect("the crate's normalization data reads")
    })
}

impl Normalization {
    fn read(text: &str) -> Result<Self, String> {
        let mut data = Normalization {
            decompositions: HashMap::new(),
            compositions: HashMap::new(),
            classes: HashMap::new(),
            punctuation: Vec::new(),
        };
        let mut apart = Vec::new();
        for line in text.lines() {
            let cells: Vec<&str> = line.split('\t').collect();
            match cells[..] {
                ["D", first, written] => {
                    let first = u32::from(read::character(first)?);
                    for (composed, parts) in (first..).zip(written.split(',')) {
                        let parts = parts.split(' ').map(read::character);
                        data.decompositions
                            .insert(character(composed)?, parts.collect::<Result<_, _>>()?);
                    }
                }
                ["C", class, written] => {
                    let class = class
                        .parse()
                        .map_err(|_| format!("no combining class {class}"))?;
                    for mark in read::ranges(written)?.into_iter().flatten() {
                        data.classes.insert(character(mark)?, class);
                    }
                }
                ["X", written] => apart = read::ranges(written)?,
                ["P", written] => data.punctuation = read::ranges(written)?,
                _ => {}
            }
        }
        for (&composed, parts) in &data.decompositions {
            if let &[first, second] = &parts[..] {
                if !holds(&apart, u32::from(composed)) {
                    data.compositions.insert((first, second), composed);
                }
            }
        }
        Ok(data)
    }

    fn class(&self, character: char) -> u8 {
        if character < FIRST_MARK {
            return 0;
        }
        self.classes.get(&character).copied().unwrap_or_default()
    }

    fn decompose_into(&self, apart: &mut Vec<char>, whole: char) {
        let syllable = u32::from(whole).wrapping_sub(SYLLABLES);
        if syllable < SYLLABLE_COUNT {
            let trail = syllable % TRAIL_COUNT;
            let parts = [
                LEADS + syllable / (VOWEL_COUNT * TRAIL_COUNT),
                VOWELS + syllable % (VOWEL_COUNT * TRAIL_COUNT) / TRAIL_COUNT,
                TRAILS + trail,
            ];
            let count = if trail == 0 { 2 } else { 3 };
            apart.extend(parts[..count].iter().filter_map(|&it| char::from_u32(it)));
        } else if let Some(parts) = self.decompositions.get(&whole) {
            for &part in parts {
                self.decompose_into(apart, part);
            }
        } else {
            apart.push(whole);
        }
    }

    /// The character `first` and `second` make together.
    fn pair(&self, first: char, second: char) -> Option<char> {
        let (start, next) = (u32::from(first), u32::from(second));
        let (lead, vowel) = (start.wrapping_sub(LEADS), next.wrapping_sub(VOWELS));
        if lead < LEAD_COUNT && vowel < VOWEL_COUNT {
            return char::from_u32(SYLLABLES + (lead * VOWEL_COUNT + vowel) * TRAIL_COUNT);
        }
        let (syllable, trail) = (start.wrapping_sub(SYLLABLES), next.wrapping_sub(TRAILS));
        if syllable < SYLLABLE_COUNT
            && syllable % TRAIL_COUNT == 0
            && (1..TRAIL_COUNT).contains(&trail)
        {
            return char::from_u32(start + trail);
        }
        self.compositions.get(&(first, second)).copied()
    }
}

fn character(code_point: u32) -> Result<char, String> {
    char::from_u32(code_point).ok_or_else(|| format!("no character {code_point:X}"))
}

pub(crate) fn is_punctuation(character: char) -> bool {
    holds(&data().punctuation, u32::from(character))
}

/// `text` in NFD: each character taken apart, and its marks in Unicode's order.
pub(crate) fn decompose(text: Vec<char>) -> Vec<char> {
    if text.iter().all(|&it| it < FIRST_DECOMPOSED) {
        return text;
    }
    let data = data();
    let mut apart = Vec::with_capacity(text.len() * 2);
    for whole in text {
        data.decompose_into(&mut apart, whole);
    }
    apart
        .chunk_by_mut(|_, &next| data.class(next) != 0)
        .for_each(|marked| marked.sort_by_key(|&it| data.class(it)));
    apart
}

/// `text`, as [`decompose`] gives it, in NFC.
pub(crate) fn compose(text: Vec<char>) -> Vec<char> {
    if text.iter().all(|&it| it < FIRST_MARK) {
        return text;
    }
    let data = data();
    let mut composed: Vec<char> = Vec::with_capacity(text.len());
    let mut starter = None;
    let mut last = 0;
    for next in text {
        let class = data.class(next);
        let reached = starter
            .filter(|&at| at + 1 == composed.len() || (last != 0 && last < class))
            .and_then(|at: usize| Some((at, data.pair(composed[at], next)?)));
        if let Some((at, whole)) = reached {
            composed[at] = whole;
            continue;
        }
        if class == 0 {
            starter = Some(composed.len());
        }
        composed.push(next);
        last = class;
    }
    composed
}
