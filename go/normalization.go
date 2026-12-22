package polyglossa

import (
	_ "embed"
	"fmt"
	"slices"
	"strconv"
	"strings"
	"sync"
)

// Hangul's syllables, which Unicode composes by counting.
const (
	firstSyllable = 0xac00
	firstLead     = 0x1100
	firstVowel    = 0x1161
	noTrail       = 0x11a7
	leads         = 19
	vowels        = 21
	trails        = 28
	syllables     = leads * vowels * trails
)

// The first character that has a decomposition, and the first combining mark.
const (
	firstDecomposed = 0xc0
	firstMark       = 0x300
)

// normalizationText is what Unicode says of the characters that are others put together, as the Kotlin library's
// Normalization reads it: decompositions (D), combining classes (C), characters composition leaves apart (X) and
// punctuation (P). Go cannot ask Unicode without a dependency.
//
//go:embed normalization.tsv
var normalizationText string

type normalization struct {
	decompositions map[rune][]rune
	compositions   map[[2]rune]rune
	classes        map[rune]int
	punctuation    []Range
}

var unicodeData = sync.OnceValue(func() *normalization {
	data, err := readNormalization(normalizationText)
	if err != nil {
		panic("polyglossa: Unicode's normalization data cannot be read: " + err.Error())
	}
	return data
})

func readNormalization(text string) (*normalization, error) {
	data := &normalization{
		decompositions: map[rune][]rune{},
		compositions:   map[[2]rune]rune{},
		classes:        map[rune]int{},
	}
	var apart []Range
	for _, line := range strings.Split(text, "\n") {
		row := &cells{rest: line}
		var err error
		switch row.next() {
		case "D":
			err = data.addDecompositions(row.next(), row.next())
		case "C":
			err = data.addClass(row.next(), row.next())
		case "X":
			apart, err = codePointRanges(row.next())
		case "P":
			data.punctuation, err = codePointRanges(row.next())
		}
		if err != nil {
			return nil, err
		}
	}
	for composed, parts := range data.decompositions {
		if len(parts) == 2 && !holds(apart, composed) {
			data.compositions[[2]rune{parts[0], parts[1]}] = composed
		}
	}
	return data, nil
}

// addDecompositions adds those of first and the characters after it, one for each of written.
func (n *normalization) addDecompositions(first, written string) error {
	composed, err := codePoint(first)
	if err != nil {
		return err
	}
	for _, one := range codes(written) {
		var parts []rune
		for _, hex := range strings.Fields(one) {
			part, err := codePoint(hex)
			if err != nil {
				return err
			}
			parts = append(parts, part)
		}
		n.decompositions[composed] = parts
		composed++
	}
	return nil
}

func (n *normalization) addClass(class, written string) error {
	order, err := strconv.Atoi(class)
	if err != nil {
		return fmt.Errorf("no combining class %q", class)
	}
	marks, err := codePointRanges(written)
	for _, r := range marks {
		for mark := r.First; mark <= r.Last; mark++ {
			n.classes[mark] = order
		}
	}
	return err
}

func isPunctuation(r rune) bool { return holds(unicodeData().punctuation, r) }

// decompose is text in NFD: each character taken apart, and its marks in Unicode's order.
func decompose(text []rune) []rune {
	if !slices.ContainsFunc(text, func(r rune) bool { return r >= firstDecomposed }) {
		return text
	}
	data := unicodeData()
	apart := make([]rune, 0, len(text)*2)
	for _, r := range text {
		apart = data.appendParts(apart, r)
	}
	for at := 1; at < len(apart); at++ {
		order := data.classes[apart[at]]
		if order == 0 {
			continue
		}
		for to := at; to > 0 && data.classes[apart[to-1]] > order; to-- {
			apart[to-1], apart[to] = apart[to], apart[to-1]
		}
	}
	return apart
}

func (n *normalization) appendParts(apart []rune, r rune) []rune {
	if syllable := r - firstSyllable; syllable >= 0 && syllable < syllables {
		apart = append(apart, firstLead+syllable/(vowels*trails), firstVowel+syllable%(vowels*trails)/trails)
		if trail := syllable % trails; trail != 0 {
			apart = append(apart, noTrail+trail)
		}
		return apart
	}
	parts, isComposed := n.decompositions[r]
	if !isComposed {
		return append(apart, r)
	}
	for _, part := range parts {
		apart = n.appendParts(apart, part)
	}
	return apart
}

// compose is text, as decompose gives it, in NFC.
func compose(text []rune) []rune {
	if !slices.ContainsFunc(text, func(r rune) bool { return r >= firstMark }) {
		return text
	}
	data := unicodeData()
	composed := make([]rune, 0, len(text))
	starter, last := -1, 0
	for _, r := range text {
		order := data.classes[r]
		isNext := starter == len(composed)-1 || (last > 0 && last < order)
		if starter >= 0 && isNext {
			if whole, isWhole := data.pair(composed[starter], r); isWhole {
				composed[starter] = whole
				continue
			}
		}
		composed = append(composed, r)
		if order == 0 {
			starter = len(composed) - 1
		}
		last = order
	}
	return composed
}

// pair is the character first and second make together, if there is one.
func (n *normalization) pair(first, second rune) (rune, bool) {
	lead, vowel := first-firstLead, second-firstVowel
	if lead >= 0 && lead < leads && vowel >= 0 && vowel < vowels {
		return firstSyllable + (lead*vowels+vowel)*trails, true
	}
	syllable, trail := first-firstSyllable, second-noTrail
	if syllable >= 0 && syllable < syllables && syllable%trails == 0 && trail > 0 && trail < trails {
		return first + trail, true
	}
	whole, isWhole := n.compositions[[2]rune{first, second}]
	return whole, isWhole
}
