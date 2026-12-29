import catalog from './medicineCatalogData.json';
import { fold } from './textFold';

/**
 * A small on-device list of medicines common in Vietnamese outpatient
 * prescriptions. It only backs two hints on the review screen: a spelling
 * suggestion when OCR misreads a letter, and a warning when two cards share an
 * active ingredient. It is not a drug database and never changes a card by
 * itself. The backend keeps an identical copy in medicine-catalog.json for the
 * allergy and duplicate check; a test fails when the two differ.
 */
type CatalogEntry = { names: string[]; ingredients: string[] };

const CATALOG: CatalogEntry[] = catalog.entries;

export type DrugAllergyOption = {
  kind: 'INGREDIENT' | 'GROUP';
  key: string;
  label: string;
};

/** What a caregiver can pick as a drug allergy: groups first, then ingredients. */
export function drugAllergyOptions(): DrugAllergyOption[] {
  const ingredients = [...new Set(CATALOG.flatMap(entry => entry.ingredients))];
  return [
    ...catalog.groups.map(({ key, label }) => ({
      kind: 'GROUP' as const,
      key,
      label,
    })),
    ...ingredients
      .sort((a, b) => fold(a).localeCompare(fold(b)))
      .map(key => ({ kind: 'INGREDIENT' as const, key, label: key })),
  ];
}

/**
 * Options whose label matches, plus the ingredients and groups behind a
 * matching medicine name, so "Augmentin" leads to the penicillin group.
 */
export function searchDrugAllergyOptions(query: string): DrugAllergyOption[] {
  const text = fold(query).trim();
  if (!text) {
    return [];
  }
  const ingredients = new Set(
    CATALOG.filter(entry =>
      [...entry.names, ...entry.ingredients].some(name =>
        fold(name).includes(text),
      ),
    ).flatMap(entry => entry.ingredients),
  );
  const groups = new Set(
    catalog.groups
      .filter(group => group.ingredients.some(name => ingredients.has(name)))
      .map(group => group.key),
  );
  return drugAllergyOptions().filter(
    option =>
      fold(option.label).includes(text) ||
      (option.kind === 'GROUP' ? groups : ingredients).has(option.key),
  );
}

type Word = { text: string; start: number; end: number };
type Alias = { display: string; words: string[]; entry: CatalogEntry };

const ALIASES: Alias[] = CATALOG.flatMap(entry =>
  entry.names.map(display => ({
    display,
    words: fold(display).split(/\s+/),
    entry,
  })),
);

/** Only long single-word names are worth a spelling guess. */
const MIN_FUZZY_LENGTH = 7;

/** The catalog entry a name refers to, or undefined when it is not listed. */
export function findMedicine(name: string): CatalogEntry | undefined {
  const words = wordsOf(name);
  return ALIASES.find(alias => exactAt(alias, words) >= 0)?.entry;
}

/**
 * The name with one misread word replaced by the listed spelling, or
 * undefined when the name is already listed, unknown, or too uncertain.
 */
export function suggestMedicineName(name: string): string | undefined {
  const words = wordsOf(name);
  if (ALIASES.some(alias => exactAt(alias, words, false) >= 0)) {
    return undefined;
  }
  let best: { word: Word; alias: Alias; distance: number } | undefined;
  let tie = false;
  for (const word of words) {
    if (word.text.length < MIN_FUZZY_LENGTH - 1) {
      continue;
    }
    const read = ocrLetters(word.text);
    for (const alias of ALIASES) {
      const [target] = alias.words;
      if (
        alias.words.length !== 1 ||
        target.length < MIN_FUZZY_LENGTH ||
        target[0] !== read[0]
      ) {
        continue;
      }
      const distance = editDistance(read, target, 2);
      const allowed = target.length >= 10 ? 2 : 1;
      if (distance > allowed) {
        continue;
      }
      if (!best || distance < best.distance) {
        best = { word, alias, distance };
        tie = false;
      } else if (
        distance === best.distance &&
        best.alias.entry !== alias.entry
      ) {
        tie = true;
      }
    }
  }
  if (!best || tie) {
    return undefined;
  }
  return (
    name.slice(0, best.word.start) +
    best.alias.display +
    name.slice(best.word.end)
  );
}

/**
 * One warning per card (by position) that shares an active ingredient with
 * another card, e.g. Panadol and Hapacol are both paracetamol.
 */
export function sharedIngredientWarnings(
  names: string[],
): (string | undefined)[] {
  const entries = names.map(name =>
    name.trim() ? findMedicine(name) : undefined,
  );
  return entries.map((entry, index) => {
    if (!entry) {
      return undefined;
    }
    for (const ingredient of entry.ingredients) {
      const others = entries
        .map((other, otherIndex) =>
          otherIndex !== index && other?.ingredients.includes(ingredient)
            ? otherIndex + 1
            : null,
        )
        .filter((number): number is number => number !== null);
      if (others.length > 0) {
        return `Cùng hoạt chất ${ingredient} với thuốc ${others.join(', ')}.`;
      }
    }
    return undefined;
  });
}

function wordsOf(name: string): Word[] {
  const folded = fold(name);
  const words: Word[] = [];
  const pattern = /[^\s\-–,;:()/+]+/g;
  for (let match = pattern.exec(folded); match; match = pattern.exec(folded)) {
    words.push({
      text: match[0],
      start: match.index,
      end: match.index + match[0].length,
    });
  }
  return words;
}

/** Index of the first word where the alias matches, or -1. */
function exactAt(alias: Alias, words: Word[], fixLetters = true) {
  for (let start = 0; start + alias.words.length <= words.length; start++) {
    const matches = alias.words.every((part, offset) => {
      const text = words[start + offset].text;
      return (fixLetters ? ocrLetters(text) : text) === part;
    });
    if (matches) {
      return start;
    }
  }
  return -1;
}

/**
 * OCR reads l as 1 and o as 0 inside long words. Short words such as "B1"
 * or "D3" keep their digits.
 */
function ocrLetters(word: string) {
  if (word.length < 6 || !/[a-z]{4}/.test(word)) {
    return word;
  }
  return word.replace(/1/g, 'l').replace(/0/g, 'o');
}

/** Levenshtein distance, giving up once it is larger than limit. */
function editDistance(a: string, b: string, limit: number) {
  if (Math.abs(a.length - b.length) > limit) {
    return limit + 1;
  }
  let previous = Array.from({ length: b.length + 1 }, (_, index) => index);
  for (let i = 1; i <= a.length; i++) {
    const current = [i];
    let rowBest = i;
    for (let j = 1; j <= b.length; j++) {
      const value = Math.min(
        previous[j] + 1,
        current[j - 1] + 1,
        previous[j - 1] + (a[i - 1] === b[j - 1] ? 0 : 1),
      );
      current.push(value);
      rowBest = Math.min(rowBest, value);
    }
    if (rowBest > limit) {
      return limit + 1;
    }
    previous = current;
  }
  return previous[b.length];
}
