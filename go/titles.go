package polyglossa

import (
	"slices"
	"strings"
	"unicode"
	"unicode/utf8"
)

const substrates = "qfa-sub"

// closing are what ends a sentence in one script or another, which a title leaves out.
var closing = []rune("؟?!;՛՜՞՟？！︖︕।॥။၊་།")

var languageEndings = []string{"Language", "language", "Lect", "lect"}

// unsupported are what Wiktionary writes in titles for the characters MediaWiki allows in none.
var unsupported = strings.NewReplacer(
	"#", "`num`",
	"<", "`lt`",
	">", "`gt`",
	"[", "`lsqb`",
	"]", "`rsqb`",
	"_", "`lowbar`",
	"`", "`grave`",
	"{", "`lcub`",
	"|", "`vert`",
	"}", "`rcub`",
	"\uFFFD", "`repl`",
)

// StripDiacritics is text as the title of its page has it: without the marks dictionaries and grammars add to this
// language and its own spelling leaves out, as Wiktionary's stripDiacritics leaves them out.
//
// Which ones go depends on the language and on the script of text, which [Language.DetectScript] tells: Latin loses
// its macrons, Russian its stress marks but not the dots of "ё", Arabic its vowels; French keeps every accent. One
// mark that ends a sentence goes too, with an opening "¿" or "¡", and so do the spaces around the text. An
// etymology-only variety with no rules of its own has its language's. The result is in Unicode's NFC, as titles
// are. Pass plain text: wiki markup counts as characters.
func (l *Language) StripDiacritics(text string) string {
	if text == "" {
		return text
	}
	script := l.DetectScript(text)
	fix := func(runes []rune) []rune {
		if script == nil {
			return runes
		}
		return script.titleFixes.apply(runes, func(runes []rune) []rune { return runes })
	}
	stripped := l.titleSteps(script).apply(decompose(fix([]rune(text))), decompose)
	return string(withoutEnds(compose(decompose(fix(stripped)))))
}

// titleSteps are those of this language, or else of the nearest it is a variety of that has any, for a word in
// script; or if there are none, those of the script itself.
func (l *Language) titleSteps(script *Script) titleSteps {
	for language := range l.withParents() {
		if language.titleRules == nil {
			continue
		}
		if steps, isFound := language.titleRules.forScript(script); isFound {
			return steps
		}
		break
	}
	if script == nil {
		return nil
	}
	return script.titleSteps
}

// withoutEnds is text without the spaces around it, an opening "¿" or "¡" and one closing mark with the spaces
// before it; all of it when nothing but spaces and punctuation would be left.
func withoutEnds(text []rune) []rune {
	isASCIISpace := func(r rune) bool { return r < utf8.RuneSelf && isSpace(r) }
	trimmed := trimEnd(text, isASCIISpace)
	for len(trimmed) > 0 && isASCIISpace(trimmed[0]) {
		trimmed = trimmed[1:]
	}
	if len(trimmed) == 0 {
		return text
	}
	if !slices.ContainsFunc(trimmed, func(r rune) bool { return !isSpace(r) && !isPunctuation(r) }) {
		return trimmed
	}
	if trimmed[0] == '¿' || trimmed[0] == '¡' {
		trimmed = trimmed[1:]
	}
	if slices.Contains(closing, trimmed[len(trimmed)-1]) {
		trimmed = trimmed[:len(trimmed)-1]
	}
	return trimEnd(trimmed, isSpace)
}

func trimEnd(text []rune, isLeftOut func(rune) bool) []rune {
	for len(text) > 0 && isLeftOut(text[len(text)-1]) {
		text = text[:len(text)-1]
	}
	return text
}

// EntryTitle is the title of the page English Wiktionary has term on, if it has it: term stripped as
// [Language.StripDiacritics] does, in the namespace its language's entries are in.
//
// A term that starts with "*" is reconstructed, and is under "Reconstruction:" and the name of its [Language.Full]
// language, without the "*"; so is any term of a reconstructed language or of a substrate, with the "*" or without.
// A term of an appendix-constructed language is under "Appendix:". A title MediaWiki does not allow, such as "C#",
// is under "Unsupported titles/".
//
// A few pages are too long to be one, and have most of their languages on pages under them, such as
// "a/languages A to L": this gives the title those are under, "a".
func (l *Language) EntryTitle(term string) string {
	if term == "" {
		return term
	}
	bare, isStarred := strings.CutPrefix(term, "*")
	if bare == "" {
		bare, isStarred = term, false
	}
	page := supported(l.StripDiacritics(bare))
	full := l.Full()
	family := l.Family()
	switch {
	case isStarred || full.languageType == Reconstructed || (family != nil && family.code == substrates):
		return "Reconstruction:" + full.name + "/" + page
	case full.languageType == AppendixConstructed:
		return "Appendix:" + full.name + "/" + page
	default:
		return page
	}
}

// supported is title, or if MediaWiki allows no such title, the one Wiktionary has the page under: "C#" is at
// "Unsupported titles/C`num`".
func supported(title string) string {
	segments := strings.Split(title, "/")
	isRelative := func(segment string) bool { return segment == "." || segment == ".." }
	if !strings.ContainsAny(title, "#<>[]_{|}\uFFFD") && !strings.Contains(title, "~~~") &&
		!slices.ContainsFunc(segments, isRelative) {
		return title
	}
	for at, segment := range segments {
		if isRelative(segment) {
			segments[at] = strings.Repeat("`period`", len(segment))
		} else {
			segments[at] = unsupported.Replace(segment)
		}
	}
	return "Unsupported titles/" + withoutTildes(strings.Join(segments, "/"))
}

// withoutTildes is title with "`tilde`" for each of three or more tildes in a row.
func withoutTildes(title string) string {
	var out strings.Builder
	for title != "" {
		rest := strings.TrimLeft(title, "~")
		if count := len(title) - len(rest); count >= 3 {
			out.WriteString(strings.Repeat("`tilde`", count))
		} else {
			out.WriteString(title[:count])
		}
		next := strings.IndexByte(rest, '~')
		if next < 0 {
			next = len(rest)
		}
		out.WriteString(rest[:next])
		title = rest[next:]
	}
	return out.String()
}

// CategoryName is the title, without "Category:", of the category Wiktionary keeps for it: "French language", or
// for an etymology-only variety its name alone, "American English".
func (l *Language) CategoryName() string {
	name := l.name
	if family := l.Family(); family != nil && family.code == substrates {
		name = strings.TrimPrefix(strings.TrimPrefix(name, "the "), "a ")
	}
	isWhole := func(ending string) bool { return strings.HasSuffix(name, ending) }
	if !l.IsEtymologyOnly() && !slices.ContainsFunc(languageEndings, isWhole) {
		name += " language"
	}
	first, size := utf8.DecodeRuneInString(name)
	return string(unicode.ToUpper(first)) + name[size:]
}
