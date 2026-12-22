/**
 * Field accuracy of the on-device prescription parser on 30 synthetic
 * prescriptions (evals/ocr/prescriptions.json, 48 medicines). The expected
 * values are what a person reads off the paper; never edit them to match
 * the code. Measured on 2026-12-19: 100% on every field
 * (name, dose, unit, timesPerDay, asNeeded, durationDays), after adding the
 * name/instruction split and "1 viên/lần" patterns the first run exposed.
 *
 * `npm run eval:ocr` also writes evals/reports/ocr-<date>.md.
 */
import {
  fold,
  parsePrescriptionText,
  type OcrDraft,
} from '../src/screens/ocrParse';

// Jest runs on Node; the RN tsconfig has no Node types, so describe the bit used.
declare const __dirname: string;
declare const process: { env: Record<string, string | undefined> };
const fs: {
  readFileSync(file: string, encoding: 'utf8'): string;
  writeFileSync(file: string, data: string, encoding: 'utf8'): void;
  mkdirSync(dir: string, options: { recursive: boolean }): void;
} = require('fs');
const path: { join(...parts: string[]): string } = require('path');

type Expected = {
  medicineName: string;
  doseQuantity: number | null;
  doseUnit: string | null;
  timesPerDay: number | null;
  asNeeded: boolean;
  durationDays: number | null;
};
type EvalCase = {
  id: string;
  note: string;
  text: string;
  expected: Expected[];
};
type Field =
  | 'name'
  | 'dose'
  | 'unit'
  | 'timesPerDay'
  | 'asNeeded'
  | 'durationDays';
type Score = Record<Field, { correct: number; total: number }>;

const FIELDS: Field[] = [
  'name',
  'dose',
  'unit',
  'timesPerDay',
  'asNeeded',
  'durationDays',
];
const ROOT = path.join(__dirname, '../../..');
const cases: EvalCase[] = JSON.parse(
  fs.readFileSync(path.join(ROOT, 'evals/ocr/prescriptions.json'), 'utf8'),
);

const normalName = (value: string) => fold(value).trim().replace(/\s+/g, ' ');
const orNull = <T>(value: T | undefined) =>
  value === undefined ? null : value;

function actualValue(field: Field, draft: OcrDraft) {
  switch (field) {
    case 'name':
      return normalName(draft.medicineName);
    case 'dose':
      return orNull(draft.doseQuantity);
    case 'unit':
      return orNull(draft.doseUnit);
    case 'timesPerDay':
      return orNull(draft.timesPerDay);
    case 'asNeeded':
      return draft.asNeeded;
    case 'durationDays':
      return orNull(draft.durationDays);
  }
}

function expectedValue(field: Field, medicine: Expected) {
  switch (field) {
    case 'name':
      return normalName(medicine.medicineName);
    case 'dose':
      return medicine.doseQuantity;
    case 'unit':
      return medicine.doseUnit;
    default:
      return medicine[field];
  }
}

function scoreAll(all: EvalCase[]) {
  const score = Object.fromEntries(
    FIELDS.map(field => [field, { correct: 0, total: 0 }]),
  ) as Score;
  const failures: string[] = [];
  for (const item of all) {
    const drafts = parsePrescriptionText(item.text);
    if (drafts.length !== item.expected.length) {
      // A wrong split makes every field of the prescription wrong.
      for (const field of FIELDS) score[field].total += item.expected.length;
      failures.push(
        `${item.id} (${item.note}): tách ra ${drafts.length} thuốc, kỳ vọng ${item.expected.length}`,
      );
      continue;
    }
    item.expected.forEach((medicine, index) => {
      for (const field of FIELDS) {
        const want = expectedValue(field, medicine);
        const got = actualValue(field, drafts[index]);
        score[field].total += 1;
        if (got === want) {
          score[field].correct += 1;
        } else {
          failures.push(
            `${item.id} thuốc ${index + 1} ${field}: đọc ${JSON.stringify(
              got,
            )}, kỳ vọng ${JSON.stringify(want)}`,
          );
        }
      }
    });
  }
  return { score, failures };
}

function percent(s: { correct: number; total: number }) {
  return `${((100 * s.correct) / s.total).toFixed(1)}%`;
}

function writeReport(score: Score, failures: string[]) {
  const date = new Date().toISOString().slice(0, 10);
  const lines = [
    `# Đánh giá bộ tách đơn trên máy, ${date}`,
    '',
    `Bộ: \`evals/ocr/prescriptions.json\`, ${cases.length} đơn, ${score.name.total} thuốc.`,
    '',
    '| Trường | Đúng | Tổng | Tỉ lệ |',
    '| --- | --- | --- | --- |',
    ...FIELDS.map(
      field =>
        `| ${field} | ${score[field].correct} | ${
          score[field].total
        } | ${percent(score[field])} |`,
    ),
    '',
    '## Ca sai',
    '',
    ...(failures.length ? failures.map(line => `- ${line}`) : ['Không có.']),
    '',
  ];
  const dir = path.join(ROOT, 'evals/reports');
  fs.mkdirSync(dir, { recursive: true });
  fs.writeFileSync(path.join(dir, `ocr-${date}.md`), lines.join('\n'), 'utf8');
}

it('has 30 prescriptions', () => expect(cases).toHaveLength(30));

it('reads every field correctly in at least 95% of medicines', () => {
  const { score, failures } = scoreAll(cases);
  if (process.env.OCR_EVAL_REPORT) writeReport(score, failures);
  const below = Object.entries(score)
    .filter(([, s]) => s.correct / s.total < 0.95)
    .map(([field, s]) => `${field} ${percent(s)}`);
  if (below.length) console.log(failures.join('\n'));
  expect(below).toEqual([]);
});
