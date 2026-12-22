package polyglossa

import (
	"slices"
	"strings"
	"sync"
)

// nameSearch is the names and aliases of a catalog's languages, for [Catalog.Search] to find in any case and
// without accents: every name, then every alias, in lower case, by what is left of it without accents.
type nameSearch map[string][]nameEntry

type nameEntry struct {
	name     string
	language *Language
}

// newNameSearch makes the names of languages, sorted by code, ready to search.
func newNameSearch(languages []*Language) nameSearch {
	isVariety := (*Language).IsEtymologyOnly
	isFull := func(l *Language) bool { return !l.IsEtymologyOnly() }
	ordered := slices.Concat(
		slices.DeleteFunc(slices.Clone(languages), isVariety),
		slices.DeleteFunc(slices.Clone(languages), isFull),
	)
	search := make(nameSearch, len(languages))
	for _, language := range ordered {
		search.add(language.name, language)
	}
	for _, language := range ordered {
		for _, alias := range language.aliases {
			search.add(alias, language)
		}
	}
	return search
}

func (s nameSearch) add(name string, language *Language) {
	name = lower(name)
	key := withoutAccents(name)
	s[key] = append(s[key], nameEntry{name, language})
}

// find is the languages that go by name, those that spell it so before those that differ in accents.
func (s nameSearch) find(name string) []*Language {
	typed := lower(strings.TrimSpace(name))
	entries := s[withoutAccents(typed)]
	found := make([]*Language, 0, len(entries))
	for _, isSame := range []bool{true, false} {
		for _, entry := range entries {
			if (entry.name == typed) == isSame && !slices.Contains(found, entry.language) {
				found = append(found, entry.language)
			}
		}
	}
	return found
}

// accented is each lower-case Latin letter that Unicode takes to be another with an accent, after that other. It is
// the same in every package, as Go cannot ask Unicode without a dependency, and spec/expectations.json has them all.
const accented = `
	aàáâãäåāăąǎǟǡǻȁȃȧḁạảấầẩẫậắằẳẵặ bḃḅḇ cçćĉċčḉ dďḋḍḏḑḓ eèéêëēĕėęěȅȇȩḕḗḙḛḝẹẻẽếềểễệ fḟ
	gĝğġģǧǵḡ hĥȟḣḥḧḩḫẖ iìíîïĩīĭįǐȉȋḭḯỉị jĵǰ kķǩḱḳḵ lĺļľḷḹḻḽ mḿṁṃ nñńņňǹṅṇṉṋ
	oòóôõöōŏőơǒǫǭȍȏȫȭȯȱṍṏṑṓọỏốồổỗộớờởỡợ pṕṗ rŕŗřȑȓṙṛṝṟ sśŝşšșṡṣṥṧṩ tţťțṫṭṯṱẗ
	uùúûüũūŭůűųưǔǖǘǚǜȕȗṳṵṷṹṻụủứừửữự vṽṿ wŵẁẃẅẇẉẘ xẋẍ yýÿŷȳẏẙỳỵỷỹ zźżžẑẓẕ æǣǽ øǿ ʒǯ
`

var plain = sync.OnceValue(func() map[rune]rune {
	plain := make(map[rune]rune)
	for _, letters := range strings.Fields(accented) {
		letters := []rune(letters)
		for _, letter := range letters[1:] {
			plain[letter] = letters[0]
		}
	}
	return plain
})

// withoutAccents is name, in lower case, with its accents left out, those written as marks after the letter too.
func withoutAccents(name string) string {
	plain := plain()
	return strings.Map(func(r rune) rune {
		if r >= 0x300 && r <= 0x36f {
			return -1
		}
		if letter, ok := plain[r]; ok {
			return letter
		}
		return r
	}, name)
}

// lower is name in lower case as every other package has it: the dot of "İ" is kept, which strings.ToLower drops.
func lower(name string) string { return strings.ToLower(strings.ReplaceAll(name, "İ", "i\u0307")) }
