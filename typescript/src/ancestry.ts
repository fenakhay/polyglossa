import type { Language, LanguageFamily } from "./entries.js";

/**
 * What each language comes from, as Wiktionary's `Language:getAncestors` in `Module:languages` finds it: the
 * ancestors its data gives, or else those of the language it is a variety of, or else the proto-language of the
 * nearest family that has one.
 *
 * @internal
 */
export class Ancestry {
  readonly #languages: readonly Language[];
  readonly #origins: ReadonlyMap<Language, readonly Language[]>;
  #descendants: ReadonlyMap<Language, readonly Language[]> | undefined;

  /** `languages` is every language of a catalog, sorted by code. */
  constructor(languages: readonly Language[]) {
    this.#languages = languages;
    this.#origins = new Map(languages.map((it) => [it, originsOf(it)]));
  }

  /** Everything `language` descends from, each once: what it comes from, then what those come from. */
  lineage(language: Language): readonly Language[] {
    const seen = new Set([language]);
    const lineage: Language[] = [];
    let generation: readonly Language[] = [language];
    while (generation.length > 0) {
      const following: Language[] = [];
      for (const origin of generation.flatMap((it) => this.#origins.get(it) ?? [])) {
        if (seen.has(origin)) continue;
        seen.add(origin);
        following.push(origin);
      }
      lineage.push(...following);
      generation = following;
    }
    return lineage;
  }

  /**
   * The lineage of `language` and the languages with a variety there, as Middle Persian has Late Middle Persian in
   * Persian's. One that itself descends from the variety, as English does from Early Modern English, comes after
   * it and is left out.
   */
  forebears(language: Language): ReadonlySet<Language> {
    const lineage = this.lineage(language);
    const forebears = new Set(lineage);
    for (const ancestor of lineage) {
      for (const parent of withParents(ancestor).slice(1)) {
        if (parent === language || this.lineage(parent).includes(ancestor)) break;
        forebears.add(parent);
      }
    }
    return forebears;
  }

  /** The languages that have `language` among their forebears, sorted by code. */
  descendants(language: Language): readonly Language[] {
    this.#descendants ??= this.#allDescendants();
    return this.#descendants.get(language) ?? NONE;
  }

  #allDescendants(): ReadonlyMap<Language, readonly Language[]> {
    const descendants = new Map<Language, Language[]>();
    for (const language of this.#languages) {
      for (const forebear of this.forebears(language)) {
        const found = descendants.get(forebear);
        if (found === undefined) descendants.set(forebear, [language]);
        else found.push(language);
      }
    }
    for (const found of descendants.values()) Object.freeze(found);
    return descendants;
  }
}

const NONE: readonly Language[] = Object.freeze([]);

/** @internal `entry`, then its parent, its parent's parent and so on, each once. */
export function withParents<T extends { readonly parent: T | null }>(entry: T | null): readonly T[] {
  const found: T[] = [];
  for (let current = entry; current !== null && !found.includes(current); current = current.parent) {
    found.push(current);
  }
  return found;
}

/**
 * What `language` comes from directly. Of the ancestors it has from its parent, those that come from it are left
 * out, as Early Modern English, English's own ancestor, is for Early Modern English.
 */
function originsOf(language: Language): readonly Language[] {
  if (language.ancestors.length > 0) return language.ancestors;
  const inherited = recorded(language).filter((it) => it !== language && !reaches(it, language));
  if (inherited.length > 0) return inherited;
  const protoLanguage = protoLanguageOver(language);
  return protoLanguage === null ? NONE : [protoLanguage];
}

/** The ancestors the data gives `language`, or else the nearest of its parents that is given any. */
function recorded(language: Language): readonly Language[] {
  return withParents(language).find((it) => it.ancestors.length > 0)?.ancestors ?? NONE;
}

/**
 * The proto-language of the nearest family over `language` that has one, leaving out `language` itself and, for an
 * etymology-only variety, one that descends from it.
 */
function protoLanguageOver(language: Language): Language | null {
  for (const family of withParents<LanguageFamily>(language.family)) {
    const { protoLanguage } = family;
    if (protoLanguage === null || protoLanguage === language) continue;
    if (!(language.isEtymologyOnly && reaches(protoLanguage, language))) return protoLanguage;
  }
  return null;
}

/** Whether recorded ancestors lead from `start` to `target`. */
function reaches(start: Language, target: Language): boolean {
  const seen = new Set([start]);
  // A set gives back what is added to it while it is gone through.
  for (const language of seen) {
    for (const ancestor of recorded(language)) {
      if (ancestor === target) return true;
      seen.add(ancestor);
    }
  }
  return false;
}
