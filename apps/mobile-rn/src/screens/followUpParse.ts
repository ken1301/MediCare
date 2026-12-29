import { addDays, toLines } from './ocrParse';
import { fold } from './textFold';

export type FollowUp = {
  /** The sentence as printed on the prescription. */
  source: string;
  /** yyyy-MM-dd; only when it was read clearly and has not passed. */
  date?: string;
  /** What the date was counted from. */
  basis?: 'explicit' | 'prescription_date' | 'today';
};

const MENTION = /\b(?:tai kham|kham lai|hen kham)\b/;
const NOT_NEEDED = /\bkhong (?:can|phai) (?:tai kham|kham lai)\b/;
/** A mention cut off by the end of the line continues on the next one. */
const UNFINISHED = /(?:\b(?:sau|ngay|vao|tai kham|kham lai|\d{1,3})|:)$/;
const FULL_DATE =
  /\b(\d{1,2})(?:\s*[/.-]\s*|\s*thang\s*)(\d{1,2})(?:\s*[/.-]\s*|\s*nam\s*)(\d{4}|\d{2})\b/;
const DELAY =
  /(?:\bsau|\bkham|\blai|:)\s*(?:khoang\s*)?(\d{1,3})\s*(ngay|tuan|thang)\b(?!\s*\d)/;
const MAX_PRESCRIPTION_AGE_DAYS = 60;

/**
 * The follow-up written on a prescription, if any. "Tái khám nếu sốt cao" is
 * a condition, not an appointment, so it never gets a date.
 */
export function parseFollowUp(
  rawText: string,
  today: string,
): FollowUp | undefined {
  const found = mentions(rawText).map(({ source }) => {
    const clause = fold(source).split(/\bhoac\b/)[0];
    if (/\bneu\b/.test(clause)) {
      return { source };
    }
    const explicit = readDate(clause);
    if (explicit || FULL_DATE.test(clause)) {
      return explicit && explicit >= today
        ? { source, date: explicit, basis: 'explicit' as const }
        : { source };
    }
    const delay = DELAY.exec(clause);
    if (!delay) {
      return { source };
    }
    const prescribed = parsePrescriptionDate(rawText, today);
    const date = addDelay(prescribed ?? today, Number(delay[1]), delay[2]);
    return date >= today
      ? {
          source,
          date,
          basis: prescribed
            ? ('prescription_date' as const)
            : ('today' as const),
        }
      : { source };
  });
  return found.find(followUp => 'date' in followUp) ?? found[0];
}

/** The day the prescription was written; undefined when unclear. */
export function parsePrescriptionDate(
  rawText: string,
  today: string,
): string | undefined {
  const used = new Set(mentions(rawText).flatMap(({ lines }) => lines));
  const oldest = addDays(today, -MAX_PRESCRIPTION_AGE_DAYS);
  return toLines(rawText)
    .filter(
      ({ folded }, index) =>
        !used.has(index) &&
        /\bngay\b/.test(folded) &&
        !/\b(?:sinh|bhyt|the|han)\b/.test(folded),
    )
    .map(({ folded }) => readDate(folded))
    .filter(date => date && date <= today && date >= oldest)
    .pop();
}

/** Each sentence about coming back, with the line numbers it was read from. */
function mentions(rawText: string) {
  const lines = toLines(rawText);
  const found: { source: string; lines: number[] }[] = [];
  lines.forEach((line, index) => {
    if (!MENTION.test(line.folded) || NOT_NEEDED.test(line.folded)) {
      return;
    }
    let text = line.text;
    const used = [index];
    while (
      used.length < 3 &&
      UNFINISHED.test(fold(text)) &&
      lines[index + used.length]
    ) {
      text += ` ${lines[index + used.length].text}`;
      used.push(index + used.length);
    }
    const source = text
      .split(/[.;](?=\s|$)/)
      .map(sentence => sentence.trim())
      .find(sentence => MENTION.test(fold(sentence)));
    if (source) {
      found.push({ source, lines: used });
    }
  });
  return found;
}

function readDate(folded: string): string | undefined {
  const match = FULL_DATE.exec(folded);
  if (!match) {
    return undefined;
  }
  const year = Number(match[3].length === 2 ? `20${match[3]}` : match[3]);
  const month = Number(match[2]);
  const day = Number(match[1]);
  return month >= 1 && month <= 12 && day >= 1 && day <= lastDay(year, month)
    ? isoDate(year, month, day)
    : undefined;
}

function addDelay(start: string, count: number, unit: string) {
  if (unit !== 'thang') {
    return addDays(start, unit === 'tuan' ? count * 7 : count);
  }
  const [year, month, day] = start.split('-').map(Number);
  const months = year * 12 + month - 1 + count;
  const targetYear = Math.floor(months / 12);
  const targetMonth = (months % 12) + 1;
  return isoDate(
    targetYear,
    targetMonth,
    Math.min(day, lastDay(targetYear, targetMonth)),
  );
}

function lastDay(year: number, month: number) {
  return new Date(Date.UTC(year, month, 0)).getUTCDate();
}

function isoDate(year: number, month: number, day: number) {
  const pad = (value: number) => String(value).padStart(2, '0');
  return `${year}-${pad(month)}-${pad(day)}`;
}
