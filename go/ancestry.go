package polyglossa

import (
	"slices"
	"sync"
)

// ancestry is what each language comes from, as Wiktionary's Language:getAncestors in Module:languages finds it:
// the ancestors its data gives, or else those of the language it is a variety of, or else the proto-language of
// the nearest family that has one.
type ancestry struct {
	origins     map[*Language][]*Language
	descendants func() map[*Language][]*Language
}

func newAncestry(c *Catalog) *ancestry {
	a := &ancestry{origins: make(map[*Language][]*Language, len(c.languages))}
	for _, language := range c.languages {
		a.origins[language] = originsOf(language)
	}
	a.descendants = sync.OnceValue(func() map[*Language][]*Language {
		descendants := make(map[*Language][]*Language)
		for _, language := range c.languages {
			for _, forebear := range a.forebears(language) {
				descendants[forebear] = append(descendants[forebear], language)
			}
		}
		return descendants
	})
	return a
}

// lineage is everything language descends from, each once: what it comes from, then what those come from.
func (a *ancestry) lineage(language *Language) []*Language {
	lineage := []*Language{}
	generation := []*Language{language}
	for len(generation) > 0 {
		var following []*Language
		for _, member := range generation {
			for _, origin := range a.origins[member] {
				if origin != language && !slices.Contains(lineage, origin) {
					lineage = append(lineage, origin)
					following = append(following, origin)
				}
			}
		}
		generation = following
	}
	return lineage
}

// forebears is the lineage of language, then the languages with a variety there, as Middle Persian has Late
// Middle Persian in Persian's. One that itself descends from the variety, as English does from Early Modern
// English, comes after it and is left out.
func (a *ancestry) forebears(language *Language) []*Language {
	lineage := a.lineage(language)
	forebears := slices.Clone(lineage)
	for _, ancestor := range lineage {
		for parent := range ancestor.parents() {
			if parent == language || slices.Contains(a.lineage(parent), ancestor) {
				break
			}
			if !slices.Contains(forebears, parent) {
				forebears = append(forebears, parent)
			}
		}
	}
	return forebears
}

// originsOf is what language comes from directly. Of the ancestors it has from its parent, those that come from
// it are left out, as Early Modern English, English's own ancestor, is for Early Modern English.
func originsOf(language *Language) []*Language {
	if len(language.ancestors) > 0 {
		return language.ancestors
	}
	var inherited []*Language
	for _, ancestor := range recorded(language) {
		if ancestor != language && !reaches(ancestor, language) {
			inherited = append(inherited, ancestor)
		}
	}
	if len(inherited) > 0 {
		return inherited
	}
	if protoLanguage := protoLanguageOver(language); protoLanguage != nil {
		return []*Language{protoLanguage}
	}
	return nil
}

// recorded is the ancestors the data gives language, or else the nearest of its parents that is given any.
func recorded(language *Language) []*Language {
	for current := range language.withParents() {
		if len(current.ancestors) > 0 {
			return current.ancestors
		}
	}
	return nil
}

// protoLanguageOver is the proto-language of the nearest family over language that has one, or nil, leaving out
// language itself and, for an etymology-only variety, one that descends from it.
func protoLanguageOver(language *Language) *Language {
	family := language.Family()
	if family == nil {
		return nil
	}
	for current := range family.withParents() {
		protoLanguage := current.protoLanguage
		if protoLanguage == nil || protoLanguage == language {
			continue
		}
		if !language.IsEtymologyOnly() || !reaches(protoLanguage, language) {
			return protoLanguage
		}
	}
	return nil
}

// reaches is whether recorded ancestors lead from start to target.
func reaches(start, target *Language) bool {
	seen := []*Language{start}
	for at := 0; at < len(seen); at++ {
		for _, ancestor := range recorded(seen[at]) {
			if ancestor == target {
				return true
			}
			if !slices.Contains(seen, ancestor) {
				seen = append(seen, ancestor)
			}
		}
	}
	return false
}
