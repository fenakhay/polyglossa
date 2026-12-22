"""How a word becomes the title of its page, as Wiktionary and the Kotlin library do it.

``stripDiacritics`` in ``Module:languages`` and ``get_link_page`` in ``Module:links``, by the rules in
``catalog.tsv``.
"""

from __future__ import annotations

import functools
import re
import sys
import unicodedata
from collections.abc import Callable
from typing import TYPE_CHECKING, TypeAlias

from polyglossa._kinds import LanguageType

if TYPE_CHECKING:
    from polyglossa._entries import Language, Script

_SUBSTRATES = "qfa-sub"
_ASCII_SPACES = "\t\n\v\f\r "
SPACES = "\t\n\v\f\r \u00a0\u1680" + "".join(map(chr, range(0x2000, 0x200B))) + "\u2028\u2029\u202f\u205f\u3000"
"""Every space, a separator or tab to carriage return."""

_CLOSING = "؟?!;՛՜՞՟\uff1f\uff01︖︕।॥။၊་།"
"""What ends a sentence in one script or another, which a title leaves out."""

_UNSUPPORTED = {
    "#": "`num`",
    "<": "`lt`",
    ">": "`gt`",
    "[": "`lsqb`",
    "]": "`rsqb`",
    "_": "`lowbar`",
    "`": "`grave`",
    "{": "`lcub`",
    "|": "`vert`",
    "}": "`rcub`",
    "\N{REPLACEMENT CHARACTER}": "`repl`",
}
"""What Wiktionary writes in titles for the characters MediaWiki allows in none."""

_UNSUPPORTED_TITLE = re.compile(r"[#<>\[\]_{|}\N{REPLACEMENT CHARACTER}]|(?:^|/)\.\.?(?:/|\Z)|~{3}")
_ESCAPED = re.compile(r"[#<>\[\]_`{|}\N{REPLACEMENT CHARACTER}]|(?:(?<=/)|\A)\.\.?(?=/|\Z)|~{3,}")

_Template: TypeAlias = "tuple[str | int, ...]"
"""What replaces a match: characters, and the parts of what matched by their number."""

_PUNCTUATION = r"\p"
"""What stands for all punctuation in an expression not compiled yet, since Python's have no name for it."""


class TitleSteps:
    """Replacements made in a text one after another, as the Kotlin library's ``TitleSteps`` describes them.

    A step is alternatives, tried in order at each character from the start of the text: the first that matches is
    replaced, and the search goes on after it. Each is a regular expression here, compiled when it is first used.
    """

    __slots__ = ("_steps",)

    def __init__(self, written: str) -> None:
        """Reads ``written``, as ``catalog.tsv`` has it.

        Raises:
            ValueError: When it is not of that form.
        """
        self._steps = [_Step(step) for step in written.split("/")] if written else []

    def apply(self, text: str, prepare: Callable[[str], str] = str) -> str:
        """``text`` after every step, with ``prepare`` done to it before each."""
        for step in self._steps:
            text = step.apply(prepare(text))
        return text


class TitleRules:
    """How one language's words become titles: steps for each script it names, and for any script."""

    __slots__ = ("_steps",)

    def __init__(self, written: str) -> None:
        """Reads ``written``, as ``catalog.tsv`` has it.

        Raises:
            ValueError: When it is not of that form.
        """
        self._steps: dict[str, TitleSteps] = {}
        for variant in written.split(";"):
            script, colon, steps = variant.partition(":")
            if not colon:
                raise ValueError(f"no title steps for a script: {variant!r}")
            self._steps[script] = TitleSteps(steps)

    def for_script(self, script: Script | None) -> list[TitleSteps]:
        """The steps for a word in ``script``, or in Han if it is a variety of it, then those for any script."""
        own = None
        if script is not None:
            own = self._steps.get(script.code)
            if own is None and script.code.startswith("Han"):
                own = self._steps.get("Hani")
        return [steps for steps in (own, self._steps.get("")) if steps is not None]


class _Step:
    """The regular expression of one step, a group for each alternative, and what replaces its matches."""

    __slots__ = ("_expression", "_pattern", "_templates")

    def __init__(self, written: str) -> None:
        expressions = []
        self._templates: dict[int, _Template] = {}
        group = 1
        for alternative in written.split("|"):
            pattern, arrow, into = alternative.partition(">")
            units = pattern.split(" ")
            parts = units.count("(")
            if not arrow or not any(map(_needs_a_character, units)):
                raise ValueError(f"no title steps {alternative!r}")
            expressions.append(f"({''.join(map(_unit, units))})")
            self._templates[group] = _template(into, group, parts)
            group += parts + 1
        self._expression = "|".join(expressions)
        self._pattern: re.Pattern[str] | None = None

    def apply(self, text: str) -> str:
        if self._pattern is None:
            expression = self._expression
            if _PUNCTUATION in expression:
                expression = expression.replace(_PUNCTUATION, _punctuation())
            self._pattern = re.compile(expression)
        return self._pattern.sub(self._replace, text)

    def _replace(self, match: re.Match[str]) -> str:
        # The group of the alternative that matched closes last.
        template = self._templates[match.lastindex or 0]
        return "".join(match[piece] if isinstance(piece, int) else piece for piece in template)


def _needs_a_character(unit: str) -> bool:
    return unit not in ("^", "$", "(", ")") and not unit.startswith("%") and not unit.endswith(("?", "*", "~"))


def _template(into: str, group: int, parts: int) -> _Template:
    template: list[str | int] = []
    for unit in into.split():
        if unit.startswith("%"):
            part = int(unit[1:])
            if part > parts:
                raise ValueError(f"no part {unit!r}")
            template.append(group + part)
        else:
            template.append(chr(int(unit, 16)))
    return tuple(template)


_UNITS = {"^": r"\A", "$": r"\Z", "(": "(", ")": ")"}
_QUANTIFIERS = {"?": "?", "*": "*", "+": "+", "~": "*?"}


def _unit(written: str) -> str:
    """One unit of a pattern as part of a regular expression."""
    if written in _UNITS:
        return _UNITS[written]
    if written.startswith("%"):
        # The ends of the text count as U+0000.
        characters, holds_the_end = _set(written[1:])
        before = rf"(?<!{characters})" + (r"(?!\A)" if holds_the_end else "")
        return before + (rf"(?={characters}|\Z)" if holds_the_end else f"(?={characters})")
    quantifier = _QUANTIFIERS.get(written[-1:], "")
    characters, _ = _set(written[:-1] if quantifier else written)
    return characters + quantifier


def _set(written: str) -> tuple[str, bool]:
    """The set of characters ``written`` stands for, for a regular expression, and whether U+0000 is in it."""
    negated = written.startswith("!")
    members = []
    last = -1
    first_is_null = False
    for member in written.removeprefix("!").split(","):
        if member == "s":
            members.append(SPACES)
        elif member == "p":
            members.append(_PUNCTUATION)
        else:
            start, dash, end = member.partition("-")
            low, high = int(start, 16), int(end if dash else start, 16)
            if not last < low <= high <= sys.maxunicode:
                raise ValueError(f"characters out of order: {written!r}")
            first_is_null = first_is_null or low == 0
            members.append(rf"\U{low:08x}-\U{high:08x}")
            last = high
    return f"[{'^' if negated else ''}{''.join(members)}]", first_is_null != negated


@functools.cache
def _punctuation() -> str:
    """Every character Unicode has as punctuation, for a set; none is past the first two planes."""
    return "".join(rf"\U{point:08x}" for point in range(0x20000) if unicodedata.category(chr(point)).startswith("P"))


def strip(language: Language, text: str) -> str:
    """What :meth:`Language.strip_diacritics` gives."""
    if not text:
        return text
    script = language.detect_script(text)
    stripped = text if script is None else script._title_fixes.apply(text)
    for steps in _steps(language, script):
        stripped = steps.apply(stripped, _decomposed)
    if script is not None:
        stripped = script._title_fixes.apply(stripped)
    return _without_ends(unicodedata.normalize("NFC", stripped))


def _decomposed(text: str) -> str:
    return unicodedata.normalize("NFD", text)


def _steps(language: Language, script: Script | None) -> list[TitleSteps]:
    """The steps for a word in ``script``.

    They are those of ``language``, or else of the nearest it is a variety of that has rules; or if there are none,
    those of the script itself.
    """
    rules = next((it._title_rules for it in language._with_parents() if it._title_rules is not None), None)
    steps = [] if rules is None else rules.for_script(script)
    if not steps and script is not None:
        return [script._title_steps]
    return steps


def _without_ends(text: str) -> str:
    """``text`` without the spaces around it, an opening ``¿`` or ``¡`` and one closing mark with the spaces before it.

    All of it is left when nothing but spaces and punctuation would be.
    """
    trimmed = text.strip(_ASCII_SPACES)
    if not trimmed:
        return text
    if all(it in SPACES or unicodedata.category(it).startswith("P") for it in trimmed):
        return trimmed
    if trimmed[0] in "¿¡":
        trimmed = trimmed[1:]
    if trimmed[-1] in _CLOSING:
        trimmed = trimmed[:-1]
    return trimmed.rstrip(SPACES)


def entry(language: Language, term: str) -> str:
    """What :meth:`Language.entry_title` gives."""
    if not term:
        return term
    is_starred = len(term) > 1 and term.startswith("*")
    page = _supported(strip(language, term[1:] if is_starred else term))
    full = language.full
    if is_starred or full.type is LanguageType.RECONSTRUCTED or _is_substrate(language):
        return f"Reconstruction:{full.name}/{page}"
    if full.type is LanguageType.APPENDIX_CONSTRUCTED:
        return f"Appendix:{full.name}/{page}"
    return page


def _is_substrate(language: Language) -> bool:
    family = language.family
    return family is not None and family.code == _SUBSTRATES


def _supported(title: str) -> str:
    """``title``, or if MediaWiki allows no such title, the one Wiktionary has the page under.

    ``C#`` is at ``Unsupported titles/C`num```.
    """
    if not _UNSUPPORTED_TITLE.search(title):
        return title
    return "Unsupported titles/" + _ESCAPED.sub(_escaped, title)


def _escaped(match: re.Match[str]) -> str:
    written = match[0]
    if written[0] == ".":
        return "`period`" * len(written)
    if written[0] == "~":
        return "`tilde`" * len(written)
    return _UNSUPPORTED[written]


def category(language: Language) -> str:
    """What :attr:`Language.category_name` gives."""
    name = language.name
    if _is_substrate(language):
        name = name.removeprefix("the ").removeprefix("a ")
    if not language.is_etymology_only and not name.endswith(("Language", "language", "Lect", "lect")):
        name += " language"
    return name[:1].upper() + name[1:]
