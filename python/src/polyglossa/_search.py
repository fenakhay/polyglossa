"""Languages by any name they go by, in any case and without accents."""

from __future__ import annotations

from typing import TYPE_CHECKING

if TYPE_CHECKING:
    from polyglossa._entries import Language

_MARKS = range(0x300, 0x370)

# Each lower-case Latin letter that Unicode takes to be another with an accent, after that other. It is the same in
# every package, as not all of them can ask Unicode, and spec/expectations.json has them all.
_ACCENTED = """
    aàáâãäåāăąǎǟǡǻȁȃȧḁạảấầẩẫậắằẳẵặ bḃḅḇ cçćĉċčḉ dďḋḍḏḑḓ eèéêëēĕėęěȅȇȩḕḗḙḛḝẹẻẽếềểễệ fḟ
    gĝğġģǧǵḡ hĥȟḣḥḧḩḫẖ iìíîïĩīĭįǐȉȋḭḯỉị jĵǰ kķǩḱḳḵ lĺļľḷḹḻḽ mḿṁṃ nñńņňǹṅṇṉṋ
    oòóôõöōŏőơǒǫǭȍȏȫȭȯȱṍṏṑṓọỏốồổỗộớờởỡợ pṕṗ rŕŗřȑȓṙṛṝṟ sśŝşšșṡṣṥṧṩ tţťțṫṭṯṱẗ
    uùúûüũūŭůűųưǔǖǘǚǜȕȗṳṵṷṹṻụủứừửữự vṽṿ wŵẁẃẅẇẉẘ xẋẍ yýÿŷȳẏẙỳỵỷỹ zźżžẑẓẕ æǣǽ øǿ ʒǯ
"""

_PLAIN: dict[int, str | None] = {
    **dict.fromkeys(_MARKS),
    **{ord(letter): letters[0] for letters in _ACCENTED.split() for letter in letters[1:]},
}


class NameSearch:
    """The names and aliases of a catalog's languages, for :meth:`Catalog.search`.

    Args:
        languages: Every language of a catalog, sorted by code.
    """

    def __init__(self, languages: list[Language]) -> None:
        ordered = sorted(languages, key=lambda it: it.is_etymology_only)
        names = [(it.name.lower(), it) for it in ordered]
        aliases = [(alias.lower(), it) for it in ordered for alias in it.aliases]
        self._entries: dict[str, list[tuple[str, Language]]] = {}
        for name, language in names + aliases:
            self._entries.setdefault(name.translate(_PLAIN), []).append((name, language))

    def find(self, name: str) -> list[Language]:
        """The languages that go by ``name``, those that spell it so before those that differ in accents."""
        typed = name.strip().lower()
        found = self._entries.get(typed.translate(_PLAIN), [])
        return list(dict.fromkeys(language for _, language in sorted(found, key=lambda it: it[0] != typed)))
