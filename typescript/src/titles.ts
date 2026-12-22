import { SPACES } from "./detection.js";
import type { Language, Script } from "./entries.js";
import type { CodePointRange } from "./kinds.js";

const SUBSTRATES = "qfa-sub";
/** Every space, and all punctuation, as members of a set in a regular expression; `\s` has U+FEFF too. */
const SPACE = SPACES.map(member).join("");
const PUNCTUATION = String.raw`\p{P}`;

const ASCII_SPACES_AROUND = /^[\t-\r ]+|[\t-\r ]+$/gu;
const ONLY_SPACES_AND_PUNCTUATION = new RegExp(`^[${SPACE}${PUNCTUATION}]*$`, "u");
/** What opens a sentence in Spanish, or ends one in one script or another, which a title leaves out. */
const MARKS_AROUND = /^[¿¡]|[؟?!;՛՜՞՟？！︖︕।॥။၊་།]$/gu;
const SPACES_AFTER = new RegExp(`[${SPACE}]+$`, "u");

/** What replaces a match: characters, and the parts of what matched by their number. */
type Template = readonly (string | number)[];

/** The regular expression of one step, a group for each alternative, and what replaces each one's matches. */
interface Step {
  readonly expression: string;
  readonly templates: readonly (readonly [group: number, template: Template])[];
  pattern?: RegExp;
}

/**
 * Replacements made in a text one after another, as `catalog.tsv` writes them and the Kotlin library's `TitleSteps`
 * describes: how Wiktionary turns a word as it is written into the title of its page.
 *
 * A step is alternatives, tried in order at each character from the start of the text: the first that matches is
 * replaced, and the search goes on after it. Each is a regular expression here, compiled when it is first used.
 *
 * @internal
 */
export class TitleSteps {
  readonly #steps: readonly Step[];

  constructor(written: string) {
    this.#steps = written === "" ? [] : written.split("/").map(step);
  }

  /** `text` after every step, with `prepare` done to it before each. */
  apply(text: string, prepare: (text: string) => string = (it) => it): string {
    return this.#steps.reduce((result, it) => replaceAll(prepare(result), it), text);
  }
}

/** @internal How one language's words become titles: steps for each script it names, and for any script. */
export class TitleRules {
  readonly #steps: ReadonlyMap<string, TitleSteps>;

  constructor(written: string) {
    this.#steps = new Map(
      written.split(";").map((variant) => {
        const colon = variant.indexOf(":");
        if (colon < 0) throw new Error(`no title steps for a script: ${JSON.stringify(variant)}`);
        return [variant.slice(0, colon), new TitleSteps(variant.slice(colon + 1))];
      }),
    );
  }

  /** The steps for a word in `script`, or in Han if it is a variety of it, then those for any script. */
  for(script: Script | null): readonly TitleSteps[] {
    const steps = this.#steps;
    const han = script?.code.startsWith("Han") ? steps.get("Hani") : undefined;
    const own = script === null ? undefined : (steps.get(script.code) ?? han);
    return [own, steps.get("")].filter((it) => it !== undefined);
  }
}

function replaceAll(text: string, step: Step): string {
  step.pattern ??= new RegExp(step.expression, "gu");
  return text.replace(step.pattern, (_, ...groups: (string | undefined)[]) => {
    const found = step.templates.find(([group]) => groups[group] !== undefined);
    return (found?.[1] ?? []).map((it) => (typeof it === "string" ? it : (groups[it] ?? ""))).join("");
  });
}

function step(written: string): Step {
  const expressions: string[] = [];
  const templates: (readonly [number, Template])[] = [];
  let group = 0;
  for (const alternative of written.split("|")) {
    const broken = new Error(`no title steps ${JSON.stringify(alternative)}`);
    const arrow = alternative.indexOf(">");
    const units = alternative.slice(0, Math.max(arrow, 0)).split(" ");
    if (arrow < 0 || !units.some(needsACharacter)) throw broken;
    const parts = units.filter((it) => it === "(").length;
    const into = alternative.slice(arrow + 1).split(" ").filter((it) => it !== "");
    const first = group;
    const template = into.map((unit) => {
      if (!unit.startsWith("%")) return String.fromCodePoint(codePoint(unit));
      const part = /^%\d+$/.test(unit) ? Number(unit.slice(1)) : Infinity;
      if (part > parts) throw broken;
      return first + part;
    });
    expressions.push(`(${units.map(expression).join("")})`);
    templates.push([group, template]);
    group += parts + 1;
  }
  return { expression: expressions.join("|"), templates };
}

function needsACharacter(unit: string): boolean {
  return !/^[\^$()%]|[?*~]$/.test(unit);
}

/** One unit of a pattern as part of a regular expression. */
function expression(unit: string): string {
  if (/^[\^$()]$/.test(unit)) return unit;
  if (unit.startsWith("%")) {
    const { characters, holdsTheEnd } = set(unit.slice(1));
    // The ends of the text count as U+0000.
    return holdsTheEnd ? `(?<!^|${characters})(?=${characters}|$)` : `(?<!${characters})(?=${characters})`;
  }
  const quantifier = /[?*+~]$/.exec(unit)?.[0] ?? "";
  const { characters } = set(unit.slice(0, unit.length - quantifier.length));
  return characters + (quantifier === "~" ? "*?" : quantifier);
}

/** The set of characters `written` stands for, for a regular expression, and whether U+0000 is in it. */
function set(written: string): { characters: string; holdsTheEnd: boolean } {
  const isNegated = written.startsWith("!");
  let last = -1;
  let hasNull = false;
  const members = written.slice(isNegated ? 1 : 0).split(",").map((it) => {
    if (it === "s") return SPACE;
    if (it === "p") return PUNCTUATION;
    const dash = it.indexOf("-");
    const first = codePoint(dash < 0 ? it : it.slice(0, dash));
    const end = dash < 0 ? first : codePoint(it.slice(dash + 1));
    if (first <= last || end < first) throw new Error(`characters out of order: ${JSON.stringify(written)}`);
    hasNull ||= first === 0;
    last = end;
    return member({ first, last });
  });
  return { characters: `[${isNegated ? "^" : ""}${members.join("")}]`, holdsTheEnd: hasNull !== isNegated };
}

/** `range` as a member of a set in a regular expression. */
function member({ first, last }: CodePointRange): string {
  return `\\u{${first.toString(16)}}-\\u{${last.toString(16)}}`;
}

function codePoint(written: string): number {
  const read = /^[0-9A-Fa-f]+$/.test(written) ? Number.parseInt(written, 16) : Infinity;
  if (read > 0x10ffff) throw new Error(`no code point ${JSON.stringify(written)}`);
  return read;
}

/** @internal What {@link Language.stripDiacritics} gives. */
export function strip(language: Language, text: string): string {
  if (text === "") return text;
  const script = language.detectScript(text);
  let stripped = script === null ? text : script.titleFixes.apply(text);
  for (const steps of stepsFor(language, script)) stripped = steps.apply(stripped, (it) => it.normalize("NFD"));
  if (script !== null) stripped = script.titleFixes.apply(stripped);
  return withoutEnds(stripped.normalize("NFC"));
}

/**
 * The steps of `language`, or else of the nearest it is a variety of that has rules, for a word in `script`, then
 * those for any script; or if there are neither, those of the script itself.
 */
function stepsFor(language: Language, script: Script | null): readonly TitleSteps[] {
  const steps = language.titleRules?.for(script) ?? [];
  return steps.length === 0 && script !== null ? [script.titleSteps] : steps;
}

/**
 * `text` without the spaces around it, an opening `¿` or `¡` and one closing mark with the spaces before it; all of
 * it when nothing but spaces and punctuation would be left.
 */
function withoutEnds(text: string): string {
  const trimmed = text.replace(ASCII_SPACES_AROUND, "");
  if (trimmed === "") return text;
  if (ONLY_SPACES_AND_PUNCTUATION.test(trimmed)) return trimmed;
  return trimmed.replace(MARKS_AROUND, "").replace(SPACES_AFTER, "");
}

/** @internal What {@link Language.entryTitle} gives. */
export function entry(language: Language, term: string): string {
  if (term === "") return term;
  const isStarred = term.length > 1 && term.startsWith("*");
  const page = supported(strip(language, isStarred ? term.slice(1) : term));
  const { full } = language;
  if (isStarred || full.type === "reconstructed" || isSubstrate(language)) return `Reconstruction:${full.name}/${page}`;
  return full.type === "appendix-constructed" ? `Appendix:${full.name}/${page}` : page;
}

function isSubstrate(language: Language): boolean {
  return language.family?.code === SUBSTRATES;
}

/** What Wiktionary writes in titles for the characters MediaWiki allows in none. */
const UNSUPPORTED: Readonly<Record<string, string>> = {
  "#": "num",
  "<": "lt",
  ">": "gt",
  "[": "lsqb",
  "]": "rsqb",
  _: "lowbar",
  "`": "grave",
  "{": "lcub",
  "|": "vert",
  "}": "rcub",
  "\ufffd": "repl",
  ".": "period",
  "~": "tilde",
};
const UNSUPPORTED_TITLE = /[#<>[\]_{|}\ufffd]|(?:^|\/)\.\.?(?:\/|$)|~~~/u;
const ESCAPED = /[#<>[\]_`{|}\ufffd]|(?<=^|\/)\.\.?(?=\/|$)|~{3,}/gu;

/**
 * `title`, or if MediaWiki allows no such title, the one Wiktionary has the page under: `C#` is at
 * ``Unsupported titles/C`num` ``.
 */
function supported(title: string): string {
  if (!UNSUPPORTED_TITLE.test(title)) return title;
  const escape = (written: string) => Array.from(written, (it) => `\`${UNSUPPORTED[it]}\``).join("");
  return `Unsupported titles/${title.replace(ESCAPED, escape)}`;
}

/** @internal What {@link Language.categoryName} gives. */
export function category(language: Language): string {
  const { name } = language;
  const bare = isSubstrate(language) ? name.replace(/^the /, "").replace(/^a /, "") : name;
  const isWhole = language.isEtymologyOnly || /(?:[Ll]anguage|[Ll]ect)$/.test(bare);
  const [first = "", ...rest] = bare;
  return first.toUpperCase() + rest.join("") + (isWhole ? "" : " language");
}
