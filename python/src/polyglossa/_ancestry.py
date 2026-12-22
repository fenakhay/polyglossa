"""What languages come from, and what comes from them."""

from __future__ import annotations

from collections.abc import Iterator
from typing import TYPE_CHECKING

if TYPE_CHECKING:
    from polyglossa._entries import Language


class Ancestry:
    """What each language comes from, as Wiktionary's ``Language:getAncestors`` in ``Module:languages`` finds it.

    That is the ancestors its data gives, or else those of the language it is a variety of, or else the
    proto-language of the nearest family that has one.

    Args:
        languages: Every language of a catalog, sorted by code.
    """

    def __init__(self, languages: list[Language]) -> None:
        self._languages = languages
        self._origins = {language: _origins(language) for language in languages}
        self._descendants: dict[Language, list[Language]] | None = None

    def lineage(self, language: Language) -> list[Language]:
        """Everything ``language`` descends from, each once: what it comes from, then what those come from."""
        seen = {language}
        lineage: list[Language] = []
        generation = [language]
        while generation:
            following: list[Language] = []
            for origin in (origin for member in generation for origin in self._origins[member]):
                if origin not in seen:
                    seen.add(origin)
                    following.append(origin)
            lineage += following
            generation = following
        return lineage

    def forebears(self, language: Language) -> set[Language]:
        """The lineage of ``language`` and the languages with a variety there.

        Middle Persian is one, as Late Middle Persian is in Persian's lineage. One that itself descends from the
        variety, as English does from Early Modern English, comes after it and is left out.
        """
        lineage = self.lineage(language)
        forebears = set(lineage)
        for ancestor in lineage:
            for parent in _parents(ancestor):
                if parent is language or ancestor in self.lineage(parent):
                    break
                forebears.add(parent)
        return forebears

    def descendants(self, language: Language) -> list[Language]:
        """The languages that have ``language`` among their forebears, sorted by code."""
        if self._descendants is None:
            descendants: dict[Language, list[Language]] = {}
            for descendant in self._languages:
                for forebear in self.forebears(descendant):
                    descendants.setdefault(forebear, []).append(descendant)
            self._descendants = descendants
        return list(self._descendants.get(language, ()))


def _origins(language: Language) -> tuple[Language, ...]:
    """What ``language`` comes from directly.

    Of the ancestors it has from its parent, those that come from it are left out, as Early Modern English,
    English's own ancestor, is for Early Modern English.
    """
    own = language._links.ancestors
    if own:
        return own
    inherited = tuple(it for it in _recorded(language) if it is not language and not _reaches(it, language))
    if inherited:
        return inherited
    proto_language = _proto_language_over(language)
    return () if proto_language is None else (proto_language,)


def _recorded(language: Language) -> tuple[Language, ...]:
    """The ancestors the data gives ``language``, or else the nearest of its parents that is given any."""
    return next((it._links.ancestors for it in language._with_parents() if it._links.ancestors), ())


def _proto_language_over(language: Language) -> Language | None:
    """The proto-language of the nearest family over ``language`` that has one.

    It leaves out ``language`` itself and, for an etymology-only variety, one that descends from it.
    """
    family = language.family
    for current in () if family is None else family._with_parents():
        proto_language = current.proto_language
        if proto_language is None or proto_language is language:
            continue
        if not (language.is_etymology_only and _reaches(proto_language, language)):
            return proto_language
    return None


def _reaches(start: Language, target: Language) -> bool:
    """Whether recorded ancestors lead from ``start`` to ``target``."""
    seen = {start}
    left = [start]
    while left:
        for ancestor in _recorded(left.pop()):
            if ancestor is target:
                return True
            if ancestor not in seen:
                seen.add(ancestor)
                left.append(ancestor)
    return False


def _parents(language: Language) -> Iterator[Language]:
    """The parent of ``language``, that parent's parent and so on, each once."""
    parents = language._with_parents()
    next(parents)
    return parents
