"""The bundled catalog answers as ``spec/expectations.json`` says, as the Kotlin library and every other package do."""

from __future__ import annotations

from typing import Any

import pytest

from polyglossa import Catalog, Language, LanguageFamily, NotACatalogError, Script

from .conftest import SPEC


def _code(entry: Language | LanguageFamily | Script | None) -> str | None:
    return None if entry is None else entry.code


def test_counts_and_date() -> None:
    catalog = Catalog.bundled()
    assert catalog.date == SPEC["date"]
    assert {
        "languages": len(catalog.languages),
        "families": len(catalog.families),
        "scripts": len(catalog.scripts),
    } == SPEC["counts"]


@pytest.mark.parametrize("code", SPEC["missing"])
def test_missing(code: str) -> None:
    assert Language.get(code) is None


@pytest.mark.parametrize(("name", "code"), SPEC["named"].items())
def test_named(name: str, code: str | None) -> None:
    assert _code(Language.named(name)) == code


@pytest.mark.parametrize(("name", "codes"), SPEC["searches"].items())
def test_search(name: str, codes: list[str]) -> None:
    assert [language.code for language in Language.search(name)] == codes


@pytest.mark.parametrize(("name", "codes"), SPEC["accents"]["searches"].items(), ids=["lower", "upper"])
def test_accents(name: str, codes: list[str]) -> None:
    catalog = Catalog(SPEC["accents"]["catalog"])
    assert [language.code for language in catalog.search(name)] == codes


@pytest.mark.parametrize("expected", SPEC["languages"], ids=lambda it: it["code"])
def test_language(expected: dict[str, Any]) -> None:
    language = Language.of(expected["code"])
    assert {
        "code": language.code,
        "name": language.name,
        "type": language.type.value,
        "wikidata": language.wikidata,
        "family": _code(language.family),
        "scripts": [s.code for s in language.scripts],
        "ancestors": [a.code for a in language.ancestors],
        "lineage": [a.code for a in language.lineage],
        "descendants": len(language.descendants),
        "aliases": list(language.aliases),
        "parent": _code(language.parent),
        "full": language.full.code,
        "etymologyOnlyVarieties": [v.code for v in language.etymology_only_varieties],
        "varieties": [[v.name, *v.other_names] for v in language.varieties],
    } == expected


@pytest.mark.parametrize("expected", SPEC["families"], ids=lambda it: it["code"])
def test_family(expected: dict[str, Any]) -> None:
    family = LanguageFamily.of(expected["code"])
    assert {
        "code": family.code,
        "name": family.name,
        "wikidata": family.wikidata,
        "parent": _code(family.parent),
        "protoLanguage": _code(family.proto_language),
        "aliases": list(family.aliases),
        "languages": [language.code for language in family.languages],
        "subfamilies": [it.code for it in family.subfamilies],
        "allLanguages": len(family.all_languages),
    } == expected


@pytest.mark.parametrize("expected", SPEC["descents"], ids=lambda it: f"{it['language']} from {it['ancestor']}")
def test_descent(expected: dict[str, Any]) -> None:
    language, ancestor = Language.of(expected["language"]), Language.of(expected["ancestor"])
    assert language.is_descended_from(ancestor) is expected["descends"]


@pytest.mark.parametrize("expected", SPEC["within"], ids=lambda it: f"{it['family']} in {it['other']}")
def test_within(expected: dict[str, Any]) -> None:
    family, other = LanguageFamily.of(expected["family"]), LanguageFamily.of(expected["other"])
    assert family.is_within(other) is expected["within"]


def test_tree_of_its_own() -> None:
    """A small catalog with the links real data does not have, such as two languages from each other."""
    tree = SPEC["tree"]
    catalog = Catalog(tree["catalog"])
    assert {
        language.code: {
            "lineage": [it.code for it in language.lineage],
            "descendants": [it.code for it in language.descendants],
            "varieties": [it.code for it in language.etymology_only_varieties],
        }
        for language in catalog.languages
    } == tree["languages"]
    assert {
        family.code: {
            "subfamilies": [it.code for it in family.subfamilies],
            "allLanguages": [it.code for it in family.all_languages],
            "within": [it.code for it in catalog.families if family.is_within(it)],
        }
        for family in catalog.families
    } == tree["families"]
    for language in catalog.languages:
        assert language.descendants == [it for it in catalog.languages if it.is_descended_from(language)]


@pytest.mark.parametrize("expected", SPEC["scripts"], ids=lambda it: it["code"])
def test_script(expected: dict[str, Any]) -> None:
    script = Script.of(expected["code"])
    assert {
        "code": script.code,
        "name": script.name,
        "wikidata": script.wikidata,
        "system": script.system,
        "aliases": list(script.aliases),
        "parent": _code(script.parent),
        "direction": script.direction.value,
        "localNames": {language.code: name for language, name in script.local_names.items()},
        "characters": sum(len(r) for r in script.ranges),
        "ranges": len(script.ranges),
        "marks": sum(len(r) for r in script.marks),
    } == expected


@pytest.mark.parametrize(
    "expected",
    SPEC["detections"],
    ids=lambda it: f"{it['language'] or 'no language'}: {it['text']}",
)
def test_detection(expected: dict[str, Any]) -> None:
    code = expected["language"]
    script = Language.of(code).detect_script(expected["text"]) if code else Script.detect(expected["text"])
    assert _code(script) == expected["script"]


def _assert_titled(catalog: Catalog, expected: dict[str, Any]) -> None:
    language, text = catalog[expected["language"]], expected["text"]
    assert language.strip_diacritics(text) == expected["stripped"]
    assert language.entry_title(text) == expected["title"]


@pytest.mark.parametrize("expected", SPEC["titles"], ids=lambda it: f"{it['language']}: {it['text']}")
def test_title(expected: dict[str, Any]) -> None:
    _assert_titled(Catalog.bundled(), expected)


@pytest.mark.parametrize(("text", "normalized"), SPEC["normalized"].items(), ids=["letters", "marks"])
def test_a_title_is_nfc(text: str, normalized: str) -> None:
    assert Language.of("en").strip_diacritics(text) == normalized


@pytest.mark.parametrize(("code", "name"), SPEC["categories"].items())
def test_category(code: str, name: str) -> None:
    assert Language.of(code).category_name == name


@pytest.mark.parametrize("expected", SPEC["rules"]["titles"], ids=lambda it: f"{it['language']}: {it['text']}")
def test_every_form_of_a_rule(expected: dict[str, Any]) -> None:
    """A small catalog has every form a rule for titles can take."""
    _assert_titled(Catalog(SPEC["rules"]["catalog"]), expected)


@pytest.mark.parametrize("text", SPEC["rules"]["unreadable"])
def test_a_broken_rule_is_not_read(text: str) -> None:
    with pytest.raises(NotACatalogError):
        Catalog(text)
