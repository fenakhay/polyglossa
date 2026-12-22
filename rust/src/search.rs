use std::collections::HashMap;
use std::sync::OnceLock;

use crate::LanguageType;
use crate::handle::LanguageId;
use crate::language::LanguageRecord;

/// The names and aliases of a catalog's languages, for [`Catalog::search`](crate::Catalog::search) to find in any
/// case and without accents: every name, then every alias, in lower case, by what is left of it without accents.
#[derive(Debug)]
pub(crate) struct NameSearch {
    entries: HashMap<String, Vec<(String, LanguageId)>>,
}

impl NameSearch {
    /// Makes the names of `languages`, sorted by code, ready to search.
    pub(crate) fn new(languages: &[LanguageRecord]) -> Self {
        let is_variety = |at: &usize| languages[*at].language_type == LanguageType::EtymologyOnly;
        let (varieties, full): (Vec<usize>, Vec<usize>) =
            (0..languages.len()).partition(is_variety);
        let ordered = || full.iter().chain(&varieties).copied();
        let names = ordered().map(|at| (&languages[at].name, at));
        let aliases = ordered().flat_map(|at| languages[at].aliases.iter().map(move |it| (it, at)));
        let mut entries: HashMap<String, Vec<(String, LanguageId)>> = HashMap::new();
        for (name, at) in names.chain(aliases) {
            let name = name.to_lowercase();
            entries
                .entry(without_accents(&name))
                .or_default()
                .push((name, LanguageId(at)));
        }
        NameSearch { entries }
    }

    /// The languages that go by `name`, those that spell it so before those that differ in accents.
    pub(crate) fn find(&self, name: &str) -> Vec<LanguageId> {
        let typed = name.trim().to_lowercase();
        let entries = self.entries.get(&without_accents(&typed));
        let (same, others): (Vec<_>, Vec<_>) = entries
            .into_iter()
            .flatten()
            .partition(|(name, _)| *name == typed);
        let mut found = Vec::new();
        for &(_, id) in same.into_iter().chain(others) {
            if !found.contains(&id) {
                found.push(id);
            }
        }
        found
    }
}

/// Each lower-case Latin letter that Unicode takes to be another with an accent, after that other. It is the same in
/// every package, as Rust cannot ask Unicode without a dependency, and `spec/expectations.json` has them all.
const ACCENTED: &str = "
    aàáâãäåāăąǎǟǡǻȁȃȧḁạảấầẩẫậắằẳẵặ bḃḅḇ cçćĉċčḉ dďḋḍḏḑḓ eèéêëēĕėęěȅȇȩḕḗḙḛḝẹẻẽếềểễệ fḟ
    gĝğġģǧǵḡ hĥȟḣḥḧḩḫẖ iìíîïĩīĭįǐȉȋḭḯỉị jĵǰ kķǩḱḳḵ lĺļľḷḹḻḽ mḿṁṃ nñńņňǹṅṇṉṋ
    oòóôõöōŏőơǒǫǭȍȏȫȭȯȱṍṏṑṓọỏốồổỗộớờởỡợ pṕṗ rŕŗřȑȓṙṛṝṟ sśŝşšșṡṣṥṧṩ tţťțṫṭṯṱẗ
    uùúûüũūŭůűųưǔǖǘǚǜȕȗṳṵṷṹṻụủứừửữự vṽṿ wŵẁẃẅẇẉẘ xẋẍ yýÿŷȳẏẙỳỵỷỹ zźżžẑẓẕ æǣǽ øǿ ʒǯ
";

/// `name`, in lower case, with its accents left out, those written as marks after the letter too.
fn without_accents(name: &str) -> String {
    static PLAIN: OnceLock<HashMap<char, char>> = OnceLock::new();
    let plain = PLAIN.get_or_init(|| {
        ACCENTED
            .split_whitespace()
            .filter_map(|letters| letters.chars().next().map(|base| (base, letters)))
            .flat_map(|(base, letters)| letters.chars().skip(1).map(move |letter| (letter, base)))
            .collect()
    });
    name.chars()
        .filter(|character| !('\u{300}'..='\u{36f}').contains(character))
        .map(|character| plain.get(&character).copied().unwrap_or(character))
        .collect()
}
