package polyglossa

import (
	"errors"
	"fmt"
	"math"
	"slices"
	"strconv"
	"strings"
)

// titleSteps are replacements made in a text one after another, as catalog.tsv writes them and the Kotlin
// library's TitleSteps describes: how Wiktionary turns a word as it is written into the title of its page.
//
// A step is alternatives, tried in order at each character from the start of the text: the first that matches is
// replaced, and the search goes on after it.
type titleSteps [][]alternative

// alternative is one pattern and what replaces it. A pattern's parts are what is between its brackets, counted
// from 1, and 0 is all of what matched.
type alternative struct {
	pieces      []piece
	replacement []replacement
	parts       int
}

// replacement is one character, or when part is not negative that part of what matched.
type replacement struct {
	char rune
	part int
}

type pieceKind int

const (
	pieceRun pieceKind = iota
	pieceStart
	pieceEnd
	pieceBound
	pieceEdge
)

// piece is one unit of a pattern: a run of least to most characters of set, as few as will do when isLazy; the
// start or the end of the text; the start or the end of a part, its place in the bounds at bound; or an edge,
// where the character before is outside set and the one after is in it, the ends of the text counting as 0.
type piece struct {
	kind   pieceKind
	set    characters
	least  int
	most   int
	isLazy bool
	bound  int
}

type characters struct {
	isNegated      bool
	hasSpaces      bool
	hasPunctuation bool
	ranges         []Range
}

func (c *characters) contains(r rune) bool {
	isIn := holds(c.ranges, r) || (c.hasSpaces && isSpace(r)) || (c.hasPunctuation && isPunctuation(r))
	return isIn != c.isNegated
}

func readTitleSteps(cell string) (titleSteps, error) {
	if cell == "" {
		return nil, nil
	}
	var steps titleSteps
	for _, written := range strings.Split(cell, "/") {
		var step []alternative
		for _, one := range strings.Split(written, "|") {
			choice, err := readAlternative(one)
			if err != nil {
				return nil, err
			}
			step = append(step, choice)
		}
		steps = append(steps, step)
	}
	return steps, nil
}

func readAlternative(written string) (alternative, error) {
	var choice alternative
	pattern, into, isAlternative := strings.Cut(written, ">")
	if !isAlternative {
		return choice, fmt.Errorf("no title steps %q", written)
	}
	for _, unit := range strings.Split(pattern, " ") {
		if unit == "(" {
			choice.parts++
		}
		piece, err := readPiece(unit, choice.parts)
		if err != nil {
			return choice, err
		}
		choice.pieces = append(choice.pieces, piece)
	}
	if !slices.ContainsFunc(choice.pieces, func(p piece) bool { return p.kind == pieceRun && p.least > 0 }) {
		return choice, fmt.Errorf("a pattern that nothing matches %q", written)
	}
	for _, unit := range strings.Fields(into) {
		one := replacement{part: -1}
		var err error
		if number, isPart := strings.CutPrefix(unit, "%"); isPart {
			one.part, err = strconv.Atoi(number)
		} else {
			one.char, err = codePoint(unit)
		}
		if err != nil || one.part > choice.parts {
			return choice, fmt.Errorf("no title steps %q", written)
		}
		choice.replacement = append(choice.replacement, one)
	}
	return choice, nil
}

// readPiece is the unit written is, where part is the part that was opened last.
func readPiece(written string, part int) (piece, error) {
	switch written {
	case "^":
		return piece{kind: pieceStart}, nil
	case "$":
		return piece{kind: pieceEnd}, nil
	case "(":
		return piece{kind: pieceBound, bound: 2 * part}, nil
	case ")":
		return piece{kind: pieceBound, bound: 2*part + 1}, nil
	}
	if edge, isEdge := strings.CutPrefix(written, "%"); isEdge {
		set, err := readCharacters(edge)
		return piece{kind: pieceEdge, set: set}, err
	}
	bare := strings.TrimRight(written, "?*+~")
	set, err := readCharacters(bare)
	unit := piece{kind: pieceRun, set: set, least: 1, most: 1}
	switch written[len(bare):] {
	case "?":
		unit.least = 0
	case "*":
		unit.least, unit.most = 0, math.MaxInt
	case "+":
		unit.most = math.MaxInt
	case "~":
		unit.least, unit.most, unit.isLazy = 0, math.MaxInt, true
	}
	return unit, err
}

func readCharacters(written string) (characters, error) {
	var set characters
	written, set.isNegated = strings.CutPrefix(written, "!")
	if written == "" {
		return set, errors.New("no characters")
	}
	var points []string
	for _, member := range strings.Split(written, ",") {
		switch member {
		case "s":
			set.hasSpaces = true
		case "p":
			set.hasPunctuation = true
		default:
			points = append(points, member)
		}
	}
	var err error
	set.ranges, err = codePointRanges(strings.Join(points, ","))
	next := rune(0)
	for _, r := range set.ranges {
		if r.First < next || r.Last < r.First {
			return set, fmt.Errorf("characters out of order: %q", written)
		}
		next = r.Last + 1
	}
	return set, err
}

// apply is text after every step, with prepare done to it before each.
func (s titleSteps) apply(text []rune, prepare func([]rune) []rune) []rune {
	for _, step := range s {
		text = replaceAll(prepare(text), step)
	}
	return text
}

func replaceAll(text []rune, step []alternative) []rune {
	result := make([]rune, 0, len(text))
	for at := 0; at < len(text); {
		end := -1
		for index := range step {
			if result, end = step[index].replace(text, at, result); end >= 0 {
				break
			}
		}
		if end < 0 {
			result = append(result, text[at])
			end = at + 1
		}
		at = end
	}
	return result
}

// replace adds what replaces a match at start to result, and gives the end of the match, or -1 when none is there.
func (a *alternative) replace(text []rune, start int, result []rune) ([]rune, int) {
	bounds := make([]int, 2*(a.parts+1))
	end := a.match(0, start, text, bounds)
	if end < 0 {
		return result, -1
	}
	bounds[0], bounds[1] = start, end
	for _, one := range a.replacement {
		if one.part < 0 {
			result = append(result, one.char)
		} else {
			result = append(result, text[bounds[2*one.part]:bounds[2*one.part+1]]...)
		}
	}
	return result, end
}

// match is where a match of the pieces from index on that starts at at ends, or -1; bounds get where each part
// starts and ends.
func (a *alternative) match(index, at int, text []rune, bounds []int) int {
	if index == len(a.pieces) {
		return at
	}
	unit := &a.pieces[index]
	switch unit.kind {
	case pieceStart:
		if at != 0 {
			return -1
		}
	case pieceEnd:
		if at != len(text) {
			return -1
		}
	case pieceBound:
		bounds[unit.bound] = at
	case pieceEdge:
		var before, after rune
		if at > 0 {
			before = text[at-1]
		}
		if at < len(text) {
			after = text[at]
		}
		if unit.set.contains(before) || !unit.set.contains(after) {
			return -1
		}
	default:
		return a.matchRun(index, at, text, bounds)
	}
	return a.match(index+1, at, text, bounds)
}

func (a *alternative) matchRun(index, at int, text []rune, bounds []int) int {
	unit := &a.pieces[index]
	most := 0
	for most < unit.most && at+most < len(text) && unit.set.contains(text[at+most]) {
		most++
	}
	for tried := range most - unit.least + 1 {
		count := most - tried
		if unit.isLazy {
			count = unit.least + tried
		}
		if end := a.match(index+1, at+count, text, bounds); end >= 0 {
			return end
		}
	}
	return -1
}

// titleRules is how one language's words become titles: the steps for each script it names, by its code, and
// under "" those for any script.
type titleRules map[string]titleSteps

func readTitleRules(cell string) (titleRules, error) {
	if cell == "" {
		return nil, nil
	}
	rules := titleRules{}
	for _, variant := range strings.Split(cell, ";") {
		script, written, isVariant := strings.Cut(variant, ":")
		if !isVariant {
			return nil, fmt.Errorf("no title steps for a script: %q", variant)
		}
		steps, err := readTitleSteps(written)
		if err != nil {
			return nil, err
		}
		rules[script] = steps
	}
	return rules, nil
}

// forScript is the steps for a word in script, which may be nil, and whether there are any: those for the script,
// or for Han if it is a variety of it, then those for any script.
func (r titleRules) forScript(script *Script) (titleSteps, bool) {
	var steps titleSteps
	isFound := false
	if script != nil {
		if steps, isFound = r[script.code]; !isFound && strings.HasPrefix(script.code, "Han") {
			steps, isFound = r[hanCodes[0]]
		}
	}
	common, isCommon := r[""]
	return slices.Concat(steps, common), isFound || isCommon
}
