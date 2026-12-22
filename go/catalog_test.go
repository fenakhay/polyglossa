package polyglossa_test

import (
	"encoding/json"
	"errors"
	"os"
	"reflect"
	"slices"
	"sync"
	"testing"

	"fenakhay.com/polyglossa/go"
)

type title struct {
	Language string `json:"language"`
	Text     string `json:"text"`
	Stripped string `json:"stripped"`
	Title    string `json:"title"`
}

type spec struct {
	Date      string              `json:"date"`
	Counts    map[string]int      `json:"counts"`
	Languages []map[string]any    `json:"languages"`
	Families  []map[string]any    `json:"families"`
	Scripts   []map[string]any    `json:"scripts"`
	Named     map[string]*string  `json:"named"`
	Searches  map[string][]string `json:"searches"`
	Accents   struct {
		Catalog  string              `json:"catalog"`
		Searches map[string][]string `json:"searches"`
	} `json:"accents"`
	Missing  []string `json:"missing"`
	Descents []struct {
		Language string `json:"language"`
		Ancestor string `json:"ancestor"`
		Descends bool   `json:"descends"`
	} `json:"descents"`
	Within []struct {
		Family string `json:"family"`
		Other  string `json:"other"`
		Within bool   `json:"within"`
	} `json:"within"`
	Tree struct {
		Catalog   string         `json:"catalog"`
		Languages map[string]any `json:"languages"`
		Families  map[string]any `json:"families"`
	} `json:"tree"`
	Detections []map[string]*string `json:"detections"`
	Titles     []title              `json:"titles"`
	Normalized map[string]string    `json:"normalized"`
	Categories map[string]string    `json:"categories"`
	Rules      struct {
		Catalog    string   `json:"catalog"`
		Titles     []title  `json:"titles"`
		Unreadable []string `json:"unreadable"`
	} `json:"rules"`
}

var loadSpec = sync.OnceValues(func() (spec, error) {
	var expected spec
	data, err := os.ReadFile("../spec/expectations.json")
	if err != nil {
		return expected, err
	}
	return expected, json.Unmarshal(data, &expected)
})

func expectations(t *testing.T) spec {
	t.Helper()
	expected, err := loadSpec()
	if err != nil {
		t.Fatalf("reading the spec: %v", err)
	}
	return expected
}

type coded interface{ Code() string }

func codeOf[T coded](it T) any {
	if reflect.ValueOf(it).IsNil() {
		return nil
	}
	return it.Code()
}

func codesOf[T coded](items []T) []any {
	codes := make([]any, 0, len(items))
	for _, it := range items {
		codes = append(codes, it.Code())
	}
	return codes
}

func asAny(items []string) []any {
	out := make([]any, 0, len(items))
	for _, it := range items {
		out = append(out, it)
	}
	return out
}

func orNil(text string) any {
	if text == "" {
		return nil
	}
	return text
}

func size(ranges []polyglossa.Range) float64 {
	total := 0
	for _, r := range ranges {
		total += int(r.Last-r.First) + 1
	}
	return float64(total)
}

// assertSame fails when got, as JSON reads it back, is not expected.
func assertSame(t *testing.T, got, expected map[string]any) {
	t.Helper()
	written, err := json.Marshal(got)
	if err != nil {
		t.Fatal(err)
	}
	var decoded map[string]any
	if err := json.Unmarshal(written, &decoded); err != nil {
		t.Fatal(err)
	}
	if !reflect.DeepEqual(decoded, expected) {
		t.Errorf("got %v\nexpected %v", decoded, expected)
	}
}

func TestBundled(t *testing.T) {
	t.Parallel()
	expected := expectations(t)
	catalog := polyglossa.Bundled()
	if catalog.Date() != expected.Date {
		t.Errorf("date %q, expected %q", catalog.Date(), expected.Date)
	}
	counts := map[string]int{
		"languages": len(catalog.Languages()),
		"families":  len(catalog.Families()),
		"scripts":   len(catalog.Scripts()),
	}
	if !reflect.DeepEqual(counts, expected.Counts) {
		t.Errorf("counts %v, expected %v", counts, expected.Counts)
	}
	for _, code := range expected.Missing {
		if polyglossa.LookupLanguage(code) != nil {
			t.Errorf("%s should be missing", code)
		}
	}
	for name, code := range expected.Named {
		got := codeOf(polyglossa.LanguageNamed(name))
		isSame := (code == nil && got == nil) || (code != nil && got == *code)
		if !isSame {
			t.Errorf("named %q: %v, expected %v", name, got, code)
		}
	}
	assertSearches(t, catalog, expected.Searches)
	accented, err := polyglossa.ParseCatalog(expected.Accents.Catalog)
	if err != nil {
		t.Fatal(err)
	}
	assertSearches(t, accented, expected.Accents.Searches)
}

func assertSearches(t *testing.T, catalog *polyglossa.Catalog, searches map[string][]string) {
	t.Helper()
	if len(searches) == 0 {
		t.Error("the spec should have searches")
	}
	for name, codes := range searches {
		got := []string{}
		for _, language := range catalog.Search(name) {
			got = append(got, language.Code())
		}
		if !slices.Equal(got, codes) {
			t.Errorf("search %q: %v, expected %v", name, got, codes)
		}
	}
}

func TestLanguages(t *testing.T) {
	t.Parallel()
	for _, expected := range expectations(t).Languages {
		code, _ := expected["code"].(string)
		t.Run(code, func(t *testing.T) {
			t.Parallel()
			language, err := polyglossa.LanguageOf(code)
			if err != nil {
				t.Fatal(err)
			}
			varieties := make([]any, 0, len(language.Varieties()))
			for _, variety := range language.Varieties() {
				varieties = append(varieties, append([]any{variety.Name}, asAny(variety.OtherNames)...))
			}
			assertSame(t, map[string]any{
				"code":                   language.Code(),
				"name":                   language.Name(),
				"type":                   string(language.Type()),
				"wikidata":               orNil(language.Wikidata()),
				"family":                 codeOf(language.Family()),
				"scripts":                codesOf(language.Scripts()),
				"ancestors":              codesOf(language.Ancestors()),
				"lineage":                codesOf(language.Lineage()),
				"descendants":            len(language.Descendants()),
				"etymologyOnlyVarieties": codesOf(language.EtymologyOnlyVarieties()),
				"aliases":                asAny(language.Aliases()),
				"parent":                 codeOf(language.Parent()),
				"full":                   language.Full().Code(),
				"varieties":              varieties,
			}, expected)
		})
	}
}

func TestFamilies(t *testing.T) {
	t.Parallel()
	for _, expected := range expectations(t).Families {
		code, _ := expected["code"].(string)
		t.Run(code, func(t *testing.T) {
			t.Parallel()
			family, err := polyglossa.FamilyOf(code)
			if err != nil {
				t.Fatal(err)
			}
			assertSame(t, map[string]any{
				"code":          family.Code(),
				"name":          family.Name(),
				"wikidata":      orNil(family.Wikidata()),
				"parent":        codeOf(family.Parent()),
				"protoLanguage": codeOf(family.ProtoLanguage()),
				"aliases":       asAny(family.Aliases()),
				"languages":     codesOf(family.Languages()),
				"subfamilies":   codesOf(family.Subfamilies()),
				"allLanguages":  len(family.AllLanguages()),
			}, expected)
		})
	}
}

func TestDescent(t *testing.T) {
	t.Parallel()
	for _, expected := range expectations(t).Descents {
		language, ancestor := polyglossa.LookupLanguage(expected.Language), polyglossa.LookupLanguage(expected.Ancestor)
		if got := language.IsDescendedFrom(ancestor); got != expected.Descends {
			t.Errorf("%v from %v: %t, expected %t", language, ancestor, got, expected.Descends)
		}
	}
	for _, expected := range expectations(t).Within {
		family, other := polyglossa.LookupFamily(expected.Family), polyglossa.LookupFamily(expected.Other)
		if got := family.IsWithin(other); got != expected.Within {
			t.Errorf("%v within %v: %t, expected %t", family, other, got, expected.Within)
		}
	}
}

// TestTree reads a small catalog with the links real data does not have, such as two languages from each other.
func TestTree(t *testing.T) {
	t.Parallel()
	tree := expectations(t).Tree
	catalog, err := polyglossa.ParseCatalog(tree.Catalog)
	if err != nil {
		t.Fatal(err)
	}
	languages := map[string]any{}
	for _, language := range catalog.Languages() {
		languages[language.Code()] = map[string]any{
			"lineage":     codesOf(language.Lineage()),
			"descendants": codesOf(language.Descendants()),
			"varieties":   codesOf(language.EtymologyOnlyVarieties()),
		}
		var descendants []*polyglossa.Language
		for _, other := range catalog.Languages() {
			if other.IsDescendedFrom(language) {
				descendants = append(descendants, other)
			}
		}
		if !slices.Equal(descendants, language.Descendants()) {
			t.Errorf("%v has %v, but %v descend from it", language, language.Descendants(), descendants)
		}
	}
	assertSame(t, languages, tree.Languages)
	families := map[string]any{}
	for _, family := range catalog.Families() {
		within := slices.DeleteFunc(catalog.Families(), func(other *polyglossa.LanguageFamily) bool {
			return !family.IsWithin(other)
		})
		families[family.Code()] = map[string]any{
			"subfamilies":  codesOf(family.Subfamilies()),
			"allLanguages": codesOf(family.AllLanguages()),
			"within":       codesOf(within),
		}
	}
	assertSame(t, families, tree.Families)
}

func TestScripts(t *testing.T) {
	t.Parallel()
	for _, expected := range expectations(t).Scripts {
		code, _ := expected["code"].(string)
		t.Run(code, func(t *testing.T) {
			t.Parallel()
			script, err := polyglossa.ScriptOf(code)
			if err != nil {
				t.Fatal(err)
			}
			local := map[string]any{}
			for language, name := range script.LocalNames() {
				local[language.Code()] = name
			}
			assertSame(t, map[string]any{
				"code":       script.Code(),
				"name":       script.Name(),
				"wikidata":   orNil(script.Wikidata()),
				"system":     orNil(script.System()),
				"aliases":    asAny(script.Aliases()),
				"parent":     codeOf(script.Parent()),
				"direction":  string(script.Direction()),
				"localNames": local,
				"characters": size(script.Ranges()),
				"ranges":     float64(len(script.Ranges())),
				"marks":      size(script.Marks()),
			}, expected)
		})
	}
}

func TestDetectScript(t *testing.T) {
	t.Parallel()
	for _, expected := range expectations(t).Detections {
		text := *expected["text"]
		name := "no language: " + text
		if code := expected["language"]; code != nil {
			name = *code + ": " + text
		}
		t.Run(name, func(t *testing.T) {
			t.Parallel()
			var found *polyglossa.Script
			if code := expected["language"]; code != nil {
				found = polyglossa.LookupLanguage(*code).DetectScript(text)
			} else {
				found = polyglossa.DetectScript(text)
			}
			got := codeOf(found)
			script := expected["script"]
			isSame := (script == nil && got == nil) || (script != nil && got == *script)
			if !isSame {
				t.Errorf("%v, expected %v", got, script)
			}
		})
	}
}

func TestScriptCharacters(t *testing.T) {
	t.Parallel()
	cyrillic := polyglossa.LookupScript("Cyrl")
	if !cyrillic.Contains('Ж') || cyrillic.Contains('A') {
		t.Error("Cyrl should hold Ж and not A")
	}
	if count := polyglossa.LookupScript("Arab").Count("كتاب abc"); count != 4 {
		t.Errorf("Arab counts %d, expected 4", count)
	}
}

func TestLookups(t *testing.T) {
	t.Parallel()
	tests := []struct {
		name     string
		lookup   func() error
		expected error
	}{
		{
			name: "unknown language",
			lookup: func() error {
				_, err := polyglossa.LanguageOf("xx-none")
				return err
			},
			expected: polyglossa.ErrUnknownLanguage,
		},
		{
			name: "unknown family",
			lookup: func() error {
				_, err := polyglossa.FamilyOf("xx-none")
				return err
			},
			expected: polyglossa.ErrUnknownFamily,
		},
		{
			name: "unknown script",
			lookup: func() error {
				_, err := polyglossa.ScriptOf("Xxxx-none")
				return err
			},
			expected: polyglossa.ErrUnknownScript,
		},
		{
			name: "not a catalog",
			lookup: func() error {
				_, err := polyglossa.ParseCatalog("{}")
				return err
			},
			expected: polyglossa.ErrNotACatalog,
		},
	}
	for _, tt := range tests {
		t.Run(tt.name, func(t *testing.T) {
			t.Parallel()
			if err := tt.lookup(); !errors.Is(err, tt.expected) {
				t.Errorf("got %v, expected %v", err, tt.expected)
			}
		})
	}
}

func TestLinks(t *testing.T) {
	t.Parallel()
	if polyglossa.LookupLanguage("en-ear").Full() != polyglossa.LookupLanguage("en") {
		t.Error("en-ear should stand for en")
	}
	if name := polyglossa.LookupScript("Deva").NameFor(polyglossa.LookupLanguage("mr")); name != "Balbodh" {
		t.Errorf("Deva for mr: %s", name)
	}
	if polyglossa.ScriptNamed("Arabic").Direction() != polyglossa.RightToLeft {
		t.Error("Arabic should run right to left")
	}
	if polyglossa.LookupLanguage("ine-pro").Type() != polyglossa.Reconstructed {
		t.Error("ine-pro should be reconstructed")
	}
	if got := polyglossa.LookupLanguage("en").String(); got != "English (en)" {
		t.Errorf("String is %s", got)
	}
}

func TestParseCatalog(t *testing.T) {
	t.Parallel()
	const text = "polyglossa\t1\nL\txx\tExample\t\t\t\tLatn\nS\tLatn\tLatin\t\t\t\t\t\t\t41-5A\n"
	catalog, err := polyglossa.ParseCatalog(text)
	if err != nil {
		t.Fatal(err)
	}
	if catalog.Date() != "" {
		t.Errorf("date %q, expected none", catalog.Date())
	}
	if script := catalog.Language("xx").DetectScript("ABC"); script == nil || script.Code() != "Latn" {
		t.Errorf("xx detects %v, expected Latn", script)
	}
	if polyglossa.LookupLanguage("xx") != nil {
		t.Error("the bundled catalog should not have xx")
	}
	_, err = polyglossa.ParseCatalog("polyglossa\t1\nS\tLatn\tLatin\t\t\t\t\t\t\t41-ZZ\n")
	var parseError *polyglossa.ParseError
	if !errors.As(err, &parseError) || parseError.Line != 2 {
		t.Errorf("got %v, expected a parse error on line 2", err)
	}
}

func assertTitles(t *testing.T, catalog *polyglossa.Catalog, titles []title) {
	t.Helper()
	for _, title := range titles {
		language := catalog.Language(title.Language)
		if got := language.StripDiacritics(title.Text); got != title.Stripped {
			t.Errorf("%s %q stripped: %+q, expected %+q", title.Language, title.Text, got, title.Stripped)
		}
		if got := language.EntryTitle(title.Text); got != title.Title {
			t.Errorf("%s %q titled: %+q, expected %+q", title.Language, title.Text, got, title.Title)
		}
	}
}

func TestTitles(t *testing.T) {
	t.Parallel()
	expected := expectations(t)
	assertTitles(t, polyglossa.Bundled(), expected.Titles)
	english := polyglossa.LookupLanguage("en")
	for text, normalized := range expected.Normalized {
		if english.StripDiacritics(text) != normalized {
			t.Errorf("%.20q… is not made NFC", text)
		}
	}
	for code, name := range expected.Categories {
		if got := polyglossa.LookupLanguage(code).CategoryName(); got != name {
			t.Errorf("%s has the category %q, expected %q", code, got, name)
		}
	}
}

func TestTitleRules(t *testing.T) {
	t.Parallel()
	rules := expectations(t).Rules
	catalog, err := polyglossa.ParseCatalog(rules.Catalog)
	if err != nil {
		t.Fatal(err)
	}
	assertTitles(t, catalog, rules.Titles)
	for _, text := range rules.Unreadable {
		if _, err := polyglossa.ParseCatalog(text); !errors.Is(err, polyglossa.ErrNotACatalog) {
			t.Errorf("%q was read: %v", text, err)
		}
	}
}
