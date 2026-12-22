import type { Language } from "./entries.js";

/** The combining marks an accented letter can be written with, after the letter. */
const MARKS = /[\u0300-\u036f]/g;

/**
 * Each lower-case Latin letter that Unicode takes to be another with an accent, after that other. It is the same in
 * every package, as not all of them can ask Unicode, and `spec/expectations.json` has them all.
 */
const ACCENTED = `
  aàáâãäåāăąǎǟǡǻȁȃȧḁạảấầẩẫậắằẳẵặ bḃḅḇ cçćĉċčḉ dďḋḍḏḑḓ eèéêëēĕėęěȅȇȩḕḗḙḛḝẹẻẽếềểễệ fḟ
  gĝğġģǧǵḡ hĥȟḣḥḧḩḫẖ iìíîïĩīĭįǐȉȋḭḯỉị jĵǰ kķǩḱḳḵ lĺļľḷḹḻḽ mḿṁṃ nñńņňǹṅṇṉṋ
  oòóôõöōŏőơǒǫǭȍȏȫȭȯȱṍṏṑṓọỏốồổỗộớờởỡợ pṕṗ rŕŗřȑȓṙṛṝṟ sśŝşšșṡṣṥṧṩ tţťțṫṭṯṱẗ
  uùúûüũūŭůűųưǔǖǘǚǜȕȗṳṵṷṹṻụủứừửữự vṽṿ wŵẁẃẅẇẉẘ xẋẍ yýÿŷȳẏẙỳỵỷỹ zźżžẑẓẕ æǣǽ øǿ ʒǯ
`;

const PLAIN: ReadonlyMap<string, string> = new Map(
  ACCENTED.trim()
    .split(/\s+/)
    .flatMap((letters) => [...letters.slice(1)].map((it) => [it, letters.charAt(0)] as const)),
);

const NONE: readonly Language[] = Object.freeze([]);

interface Entry {
  readonly name: string;
  readonly language: Language;
}

/**
 * The names and aliases of a catalog's languages, for `Catalog.search` to find in any case and without accents.
 *
 * @internal
 */
export class NameSearch {
  /** Every name, then every alias, in lower case, by what is left of it without accents. */
  readonly #entries = new Map<string, Entry[]>();

  /** `languages` is every language of a catalog, sorted by code. */
  constructor(languages: readonly Language[]) {
    const full = languages.filter((it) => !it.isEtymologyOnly);
    const ordered = [...full, ...languages.filter((it) => it.isEtymologyOnly)];
    for (const language of ordered) this.#add(language.name, language);
    for (const language of ordered) {
      for (const alias of language.aliases) this.#add(alias, language);
    }
  }

  #add(written: string, language: Language): void {
    const name = written.toLowerCase();
    const key = withoutAccents(name);
    const entries = this.#entries.get(key);
    if (entries === undefined) this.#entries.set(key, [{ name, language }]);
    else entries.push({ name, language });
  }

  /** The languages that go by `name`, those that spell it so before those that differ in accents. */
  find(name: string): readonly Language[] {
    const typed = name.trim().toLowerCase();
    const entries = this.#entries.get(withoutAccents(typed));
    if (entries === undefined) return NONE;
    const ordered = [...entries.filter((it) => it.name === typed), ...entries.filter((it) => it.name !== typed)];
    return Object.freeze([...new Set(ordered.map((it) => it.language))]);
  }
}

/** `name`, in lower case, with its accents left out. */
function withoutAccents(name: string): string {
  return Array.from(name.replace(MARKS, ""), (it) => PLAIN.get(it) ?? it).join("");
}
