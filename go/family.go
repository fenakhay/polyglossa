package polyglossa

import (
	"iter"
	"slices"
	"strings"
)

// LanguageFamily is one language family as English Wiktionary's Module:families describes it.
type LanguageFamily struct {
	code          string
	name          string
	wikidata      string
	aliases       []string
	parent        *LanguageFamily
	protoLanguage *Language
	languages     []*Language
	subfamilies   []*LanguageFamily
}

// Code is its code, as "gmw".
func (f *LanguageFamily) Code() string { return f.code }

// Name is its name.
func (f *LanguageFamily) Name() string { return f.name }

// Wikidata is its Wikidata item, or "" when it has none.
func (f *LanguageFamily) Wikidata() string { return f.wikidata }

// Aliases are the other names Wiktionary gives it.
func (f *LanguageFamily) Aliases() []string { return slices.Clone(f.aliases) }

// Parent is the family it belongs to, or nil.
func (f *LanguageFamily) Parent() *LanguageFamily { return f.parent }

// ProtoLanguage is the language it descends from: the one Wiktionary names, or else "<code>-pro" when there is
// one.
func (f *LanguageFamily) ProtoLanguage() *Language { return f.protoLanguage }

// Languages are the languages in it directly, not those of the families under it, which
// [LanguageFamily.AllLanguages] adds, sorted by code.
func (f *LanguageFamily) Languages() []*Language { return slices.Clone(f.languages) }

// Subfamilies are the families directly under it, sorted by code.
func (f *LanguageFamily) Subfamilies() []*LanguageFamily {
	return append([]*LanguageFamily{}, f.subfamilies...)
}

// AllLanguages are the languages in it and in the families under it, at every depth, sorted by code. Like
// [LanguageFamily.Languages], it leaves out an etymology-only variety that has its family from its language.
func (f *LanguageFamily) AllLanguages() []*Language {
	families := []*LanguageFamily{f}
	languages := []*Language{}
	for at := 0; at < len(families); at++ {
		languages = append(languages, families[at].languages...)
		for _, subfamily := range families[at].subfamilies {
			if !slices.Contains(families, subfamily) {
				families = append(families, subfamily)
			}
		}
	}
	slices.SortFunc(languages, func(a, b *Language) int { return strings.Compare(a.code, b.code) })
	return languages
}

// IsWithin is whether it is other, or a family under it at any depth.
func (f *LanguageFamily) IsWithin(other *LanguageFamily) bool {
	for family := range f.withParents() {
		if family == other {
			return true
		}
	}
	return false
}

// String is its name and code, as "West Germanic (gmw)".
func (f *LanguageFamily) String() string { return f.name + " (" + f.code + ")" }

// withParents is the family, then its parent, its parent's parent and so on, each once.
func (f *LanguageFamily) withParents() iter.Seq[*LanguageFamily] {
	return func(yield func(*LanguageFamily) bool) {
		var seen [16]*LanguageFamily
		visited := seen[:0]
		for family := f; family != nil && !slices.Contains(visited, family); family = family.parent {
			visited = append(visited, family)
			if !yield(family) {
				return
			}
		}
	}
}
