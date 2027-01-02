import type {
  MedicationCreateRequest,
  MedicationFrequency,
  MedicineUnit,
} from '../api/medication';
import type { ParsedMedication } from '../api/ocr';
import { findMedicine } from './medicineCatalog';
import { doseText } from './medicationDose';
import { fold } from './textFold';

export { fold };

/**
 * One medicine on the review screen. Everything here is editable by the user
 * before it becomes a medication schedule, so the parser only has to give a
 * good first guess and say when it is unsure.
 */
export type OcrDraft = {
  medicineName: string;
  /** Free text shown on the schedule, e.g. "1 viên". */
  dosage: string;
  doseQuantity?: number;
  doseUnit?: MedicineUnit;
  /** undefined = the parser could not tell; the user must pick one. */
  timesPerDay?: number;
  asNeeded: boolean;
  /** Once a week ("mỗi tuần"); timesPerDay is then 1. */
  weekly?: boolean;
  firstDate?: string;
  weekday?: number;
  timeSlots: string[];
  durationDays?: number;
  notes: string;
  /** The parser was unsure about how often to take it. */
  needsReview: boolean;
  /**
   * Fields the parser guessed and the user should check against the paper.
   * Optional so drafts saved before this existed still load.
   */
  uncertainFields?: UncertainField[];
  /** How many schedules this medicine became, because its dose differs by part of the day. */
  splitInto?: number;
};

export type UncertainField = 'name' | 'dose' | 'timesPerDay' | 'duration';

/** "1 viên", "1/2 viên", "5 ml", "1 viên nang": a number and a unit word, nothing else. */
const BARE_DOSE =
  /^\s*(?:\d+(?:[.,]\d+)?|\d+\/\d+|½)\s*[\p{L}]+(?:\s[\p{L}]+)?\s*$/u;

/** Which parsed fields deserve a second look on the review card. */
export function uncertainFieldsFor(
  draft: OcrDraft,
  matchedCatalog: boolean,
): UncertainField[] {
  const fields: UncertainField[] = [];
  if (!matchedCatalog || draft.medicineName.trim().length < 4) {
    fields.push('name');
  }
  // The device parser fills both or neither. An AI instruction without one clear amount
  // stays as text: only a bare amount is trusted there.
  if (draft.doseQuantity === undefined && !BARE_DOSE.test(draft.dosage)) {
    fields.push('dose');
  }
  if (draft.needsReview) {
    fields.push('timesPerDay');
  }
  if (draft.durationDays === undefined && !draft.asNeeded) {
    fields.push('duration');
  }
  return fields;
}

function withUncertainFields(draft: OcrDraft): OcrDraft {
  return {
    ...draft,
    uncertainFields: uncertainFieldsFor(
      draft,
      findMedicine(draft.medicineName) !== undefined,
    ),
  };
}

/** The choices offered on the review card. */
export const TIMES_PER_DAY_CHOICES = [1, 2, 3, 4] as const;

const DEFAULT_SLOTS: Record<number, string[]> = {
  1: ['08:00'],
  2: ['08:00', '20:00'],
  3: ['08:00', '13:00', '20:00'],
  4: ['07:00', '11:00', '16:00', '21:00'],
};

const PERIOD_SLOTS: [RegExp, string][] = [
  [/\bsang\b/, '08:00'],
  [/\btrua\b/, '12:00'],
  [/\bchieu\b/, '17:00'],
  [/\btoi\b(?! (?:da|thieu)\b)/, '20:00'],
];

const UNIT_WORDS: [RegExp, MedicineUnit, string][] = [
  [/^vien nang$/, 'CAPSULE', 'viên nang'],
  [/^(vien|v)$/, 'TABLET', 'viên'],
  [/^goi$/, 'SACHET', 'gói'],
  [/^ml$/, 'ML', 'ml'],
  [/^mg$/, 'MG', 'mg'],
  [/^giot$/, 'DROP', 'giọt'],
  [/^ong$/, 'AMPOULE', 'ống'],
  [/^(nhat|xit)$/, 'SPRAY', 'nhát xịt'],
  [/^mieng$/, 'PATCH', 'miếng'],
  [/^(thia|muong)$/, 'DOSE', 'thìa'],
];

const PACK_UNITS = 'vien nang|vien|goi|chai|lo|ong|tuyp|hop|vi|mieng|binh';

const PACK_COUNT_LINE = new RegExp(
  `^(sl\\b|so luong\\b)?\\s*[:.]?\\s*(\\d{1,4})\\s*(?:${PACK_UNITS})\\s*\\.?$`,
);

/**
 * "SL: 34 viên" on its own line is how many were handed out. Without the label
 * it only counts right below the name, and never for a number small enough to
 * be a dose.
 */
function isPackCount(folded: string, isBelowName: boolean) {
  const match = PACK_COUNT_LINE.exec(folded.trim());
  return (
    match !== null &&
    (match[1] !== undefined || (isBelowName && Number(match[2]) >= 5))
  );
}

/** Lines that belong to the prescription form, not to a medicine. */
const FORM_LINE =
  /^(ho (va )?ten|ten benh nhan|tuoi|nam sinh|ngay sinh|gioi tinh|dia chi|dien thoai|sdt|so dien thoai|chan doan|ma (so|bn|the|benh)|bhyt|so the|benh vien|phong kham|khoa|don thuoc|toa thuoc|stt|ten thuoc|bac si|bs\.?|y si|loi dan|tai kham|ky ten|nguoi ke don|cong khoan|tong|ngay \d+ thang|can nang|mach|huyet ap|nhiet do)\b/;

/** Words that only ever start an instruction line. */
const INSTRUCTION_START =
  /^(ngay|moi|uong|dung|sang|trua|chieu|toi|ngam|nho|boi|xit|tiem|pha|khi|truoc|sau|luc|cach|lan)\b/;

const STRENGTH = /\d+(?:[.,]\d+)?\s*(?:mg|mcg|µg|g|ml|iu|ui|%)\b/;

/**
 * Splits text recognised from a prescription into editable medicines, on the
 * device. Nothing is sent anywhere; the user reviews every card before saving.
 */
export function parsePrescriptionText(rawText: string): OcrDraft[] {
  const read = toLines(zeroForLetterO(rawText));
  const restored = restoreItemDots(read);
  const lines = splitMergedItems(restored);
  const blocks: { name: string; instructions: string[] }[] = [];
  let sharedDuration: number | undefined;
  // "Dùng 5 ngày." right after the last medicine usually covers the whole
  // prescription. Remember it in case nothing else follows.
  let trailingDuration: number | undefined;
  // Lines after a footer ("Lời dặn", "Bác sĩ") no longer belong to a medicine.
  let open = false;
  // One number without a dot is weak evidence that every medicine has one.
  const numbered =
    read.some(line => itemNumber(line.folded) !== null) ||
    restored.filter(line => itemNumber(line.folded) !== null).length > 1;

  for (const line of lines) {
    if (FORM_LINE.test(line.folded)) {
      open = false;
      continue;
    }
    const startsItem =
      itemNumber(line.folded) !== null ||
      (!numbered && looksLikeMedicineName(line.folded));
    if (startsItem) {
      blocks.push({ name: line.text, instructions: [] });
      open = true;
      trailingDuration = undefined;
      continue;
    }
    const standalone = standaloneDuration(line.folded);
    if (
      standalone !== undefined &&
      (!open || /\b(so ngay|thuoc)\b/.test(line.folded))
    ) {
      sharedDuration = standalone;
      continue;
    }
    if (open) {
      const current = blocks[blocks.length - 1];
      if (isPackCount(line.folded, current.instructions.length === 0)) {
        continue;
      }
      trailingDuration =
        standalone !== undefined && current.instructions.length > 0
          ? standalone
          : undefined;
      current.instructions.push(line.text);
    }
  }
  if (sharedDuration === undefined && blocks.length > 1) {
    sharedDuration = trailingDuration;
  }

  return blocks
    .flatMap(block => {
      const draft = toDraft(block.name, block.instructions);
      return splitByDose(draft, draft.notes);
    })
    .filter(draft => draft.medicineName.length > 1)
    .map(draft =>
      draft.durationDays || sharedDuration === undefined
        ? draft
        : { ...draft, durationDays: sharedDuration },
    )
    .map(withUncertainFields);
}

/** OCR often reads the zeros of "250mg" as the letter O ("25Omg"). */
function zeroForLetterO(text: string) {
  return text.replace(
    /\b(\d+)([Oo0]+)(?=\s*(?:mg|mcg|µg|g|ml|iu|ui|%)(?![a-z]))/gi,
    (_, digits: string, zeros: string) => digits + '0'.repeat(zeros.length),
  );
}

/**
 * Lines the AI does not need: who the patient is, what they were diagnosed
 * with, who wrote the prescription and where.
 */
const PERSONAL_LINE =
  /^(ho (va )?ten|ten benh nhan|tuoi|nam sinh|ngay sinh|gioi tinh|dia chi|dien thoai|sdt|so dien thoai|ma (so|bn|the|benh)|bhyt|so the|can nang|chan doan|bac si|bs\.?|y si|nguoi ke don|ky ten|phong kham|benh vien|trung tam y te|tram y te|so y te|khoa)\b/;

/**
 * Drops the lines that say who the patient is before the text goes to the AI
 * service. The medicines are all the AI needs.
 */
export function stripPersonalLines(rawText: string) {
  return toLines(rawText)
    .filter(line => !PERSONAL_LINE.test(line.folded))
    .map(line => line.text)
    .join('\n');
}

/** An empty card for a medicine the scan missed. */
export function emptyDraft(): OcrDraft {
  return {
    medicineName: '',
    dosage: '',
    asNeeded: false,
    timeSlots: [],
    notes: '',
    needsReview: true,
  };
}

/** Ranges, limits, halves and "each side": the amount is not simply the number before the unit. */
const UNCLEAR_AMOUNT =
  /\d\s*(?:-|–|—|den|hoac|toi)\s*\d|\d\s+\d+\s*\/|\d\s*lan\b|\b(?:toi da|toi thieu|ruoi|nua|khong|moi ben|hai ben|moi mat)\b/;

const PART_OF_DAY = /\b(sang|trua|chieu|toi)\b(?! (?:da|thieu)\b)/g;

/** Every amount with a unit, such as "5ml"; water to mix and daily limits are not doses. */
function amountsIn(folded: string) {
  return [
    ...folded.matchAll(
      /(?<!toi (?:da|thieu) )(?<![\d.,/])(\d+\/\d+|½|\d+(?:[.,]\d+)?)\s*(vien nang|[a-z]+)\b(?!\s*nuoc)/g,
    ),
  ].flatMap(match => {
    const unit = UNIT_WORDS.find(([word]) => word.test(match[2]))?.[1];
    const [top, bottom = 1] =
      match[1] === '½'
        ? [1, 2]
        : match[1].split('/').map(part => Number(part.replace(',', '.')));
    return unit
      ? [
          {
            at: match.index,
            end: match.index + match[0].length,
            quantity: top / bottom,
            unit,
          },
        ]
      : [];
  });
}

/** "5ml buổi sáng, 5ml buổi tối": one amount beside each part of the day, all the same. */
function isSameForEachPart(
  folded: string,
  amounts: ReturnType<typeof amountsIn>,
  timesPerDay?: number,
) {
  const parts = [...folded.matchAll(PART_OF_DAY)];
  const order = [
    ...amounts.map(({ at }) => ({ at, isPart: false })),
    ...parts.map(({ index }) => ({ at: index, isPart: true })),
  ].sort((a, b) => a.at - b.at);
  return (
    amounts.length === parts.length &&
    new Set(parts.map(part => part[1])).size === parts.length &&
    (timesPerDay === undefined || timesPerDay === parts.length) &&
    order.every((item, i) => i === 0 || item.isPart !== order[i - 1].isPart) &&
    amounts.every(
      ({ quantity, unit }) =>
        quantity === amounts[0].quantity && unit === amounts[0].unit,
    )
  );
}

/** "Sáng 1 viên, tối 2 viên" or "1 viên rưỡi": the words themselves, since one number would be wrong. */
function unevenDose(original: string, folded: string): string | undefined {
  const parts = [...folded.matchAll(PART_OF_DAY)];
  const amounts = amountsIn(folded);
  const halves = [
    ...folded.matchAll(
      /\bnua (?:vien|goi|ong|thia|muong)\b|\b(?:vien|goi|ong|thia|muong|ml) ruoi\b/g,
    ),
  ];
  const differs = amounts.some(a =>
    amounts.some(b => a.unit === b.unit && a.quantity !== b.quantity),
  );
  const isUneven =
    halves.some(half => half[0].endsWith('ruoi')) ||
    (parts.length > 1 && (differs || halves.length > 0));
  if (!isUneven) {
    return undefined;
  }
  const spans = [
    ...amounts.map(({ at, end }) => [at, end]),
    ...[...parts, ...halves].map(m => [m.index, m.index + m[0].length]),
  ];
  return original.slice(
    Math.min(...spans.map(([at]) => at)),
    Math.max(...spans.map(([, end]) => end)),
  );
}

/** The amount in an AI instruction such as "mỗi lần 1 gói, sau ăn", only when there is exactly one. */
function doseFromAi(text: string, timesPerDay?: number) {
  const folded = fold(text);
  if (UNCLEAR_AMOUNT.test(folded)) {
    return undefined;
  }
  const found = amountsIn(folded);
  const isPerPart =
    found.length > 1 && isSameForEachPart(folded, found, timesPerDay);
  // "500mg" alone is a strength, not how much to take.
  if ((found.length !== 1 && !isPerPart) || found[0].unit === 'MG') {
    return undefined;
  }
  const [{ at, end, quantity, unit }] = found;
  if (!Number.isFinite(quantity) || quantity <= 0) {
    return undefined;
  }
  // fold() keeps positions, so the label can come from the original text.
  const rest = `${folded.slice(0, at)} ${folded.slice(end)}`;
  return {
    label: text.slice(at, end),
    quantity,
    unit,
    saysMore:
      rest.replace(/\b(?:moi|lan|uong|dung)\b/g, '').search(/[a-z]/) >= 0,
  };
}

/** Turns an AI result into the same editable card. */
export function draftFromAi(item: ParsedMedication): OcrDraft {
  const timesPerDay =
    item.timesPerDay && item.timesPerDay >= 1 && item.timesPerDay <= 24
      ? item.timesPerDay
      : timesFromFrequency(item.frequency);
  const asNeeded = item.frequency === 'AS_NEEDED';
  const weekly = item.frequency === 'WEEKLY';
  const instruction = item.dosage?.trim() || '';
  const doses = weekly ? 1 : timesPerDay;
  const dose = doseFromAi(instruction, doses);
  const when = fold(`${item.frequencySource ?? ''} ${instruction}`);
  const notes = [
    item.frequencySource ? `Theo toa: ${item.frequencySource}` : null,
    dose?.saysMore ? `Cách dùng: ${instruction}` : null,
    item.notes?.trim() || null,
  ]
    .filter(Boolean)
    .join('\n');
  return withUncertainFields({
    medicineName: item.medicineName.trim(),
    dosage: dose?.label ?? instruction,
    doseQuantity: dose?.quantity,
    doseUnit: dose?.unit,
    timesPerDay: asNeeded ? undefined : weekly ? 1 : timesPerDay,
    asNeeded,
    weekly,
    timeSlots:
      asNeeded || !doses
        ? []
        : /\b(?:khong|tranh|ngung)\b/.test(when)
        ? slotsFor(doses)
        : slotsFromText(when, doses, weekly),
    durationDays: item.durationDays || undefined,
    notes,
    needsReview:
      item.frequencyRequiresReview ||
      (!asNeeded && !weekly && timesPerDay === undefined),
  });
}

/** The same, as two or more cards when the doses differ by part of the day. */
export function draftsFromAi(item: ParsedMedication): OcrDraft[] {
  const draft = draftFromAi(item);
  for (const text of [item.dosage, item.frequencySource]) {
    const drafts = splitByDose(draft, text?.trim() ?? '');
    if (drafts.length > 1) {
      return drafts.map(withUncertainFields);
    }
  }
  return [draft];
}

/** Wording that makes a dose per part of the day less than certain. */
const UNCERTAIN_SPLIT =
  /\d\s*(?:-|–|—|den|hoac|toi)\s*\d|\b(?:toi da|toi thieu|ruoi|nua|khong|moi ben|hai ben|moi mat|sau do|ngay dau|cach ngay)\b/;

/**
 * "Sáng 1 viên, tối 2 viên" as one schedule per dose, since a schedule holds one dose.
 * Anything less certain stays one card for the user to check.
 */
function splitByDose(draft: OcrDraft, text: string): OcrDraft[] {
  const folded = fold(text);
  const parts = [...folded.matchAll(PART_OF_DAY)];
  const amounts = amountsIn(folded);
  const order = [
    ...amounts.map(({ at }) => ({ at, isPart: false })),
    ...parts.map(({ index }) => ({ at: index, isPart: true })),
  ].sort((a, b) => a.at - b.at);
  if (
    draft.asNeeded ||
    draft.weekly ||
    UNCERTAIN_SPLIT.test(folded) ||
    amounts.length < 2 ||
    amounts.length !== parts.length ||
    new Set(parts.map(part => part[1])).size !== parts.length ||
    (draft.timesPerDay !== undefined && draft.timesPerDay !== parts.length) ||
    order.some((item, i) => i > 0 && item.isPart === order[i - 1].isPart) ||
    amounts.some(
      ({ quantity, unit }) =>
        unit === 'MG' ||
        unit !== amounts[0].unit ||
        !Number.isFinite(quantity) ||
        quantity <= 0,
    )
  ) {
    return [draft];
  }
  const doses = parts
    .map((part, i) => ({
      ...amounts[i],
      slot: PERIOD_SLOTS.find(([pattern]) => pattern.test(part[1]))![1],
    }))
    .sort((a, b) => a.slot.localeCompare(b.slot));
  const quantities = [...new Set(doses.map(dose => dose.quantity))];
  if (quantities.length < 2) {
    return [draft];
  }
  const notes = draft.notes.includes(text)
    ? draft.notes
    : [draft.notes, `Cách dùng: ${text}`].filter(Boolean).join('\n');
  return quantities.map(quantity => {
    const same = doses.filter(dose => dose.quantity === quantity);
    return {
      ...draft,
      dosage: text.slice(same[0].at, same[0].end),
      doseQuantity: quantity,
      doseUnit: same[0].unit,
      timesPerDay: same.length,
      timeSlots: same.map(dose => dose.slot),
      notes,
      needsReview: false,
      splitInto: quantities.length,
    };
  });
}

/** True for cards the app split itself, not for a medicine the prescription lists twice. */
export function isSplitSchedule(drafts: OcrDraft[], index: number) {
  const { medicineName, splitInto } = drafts[index];
  const same = drafts.filter(
    draft => draft.medicineName.trim() === medicineName.trim(),
  );
  return (
    splitInto !== undefined &&
    same.length > 1 &&
    same.length <= splitInto &&
    same.every(draft => draft.splitInto === splitInto)
  );
}

/** The times of day the prescription names, when they match the number of doses. */
function slotsFromText(folded: string, timesPerDay: number, weekly: boolean) {
  const slots = PERIOD_SLOTS.filter(([pattern]) => pattern.test(folded)).map(
    ([, slot]) => slot,
  );
  if (weekly && slots.length > 0) {
    return [slots[0]];
  }
  return slots.length === timesPerDay ? slots : slotsFor(timesPerDay);
}

/** Default reminder times for a number of doses a day. */
export function slotsFor(timesPerDay?: number): string[] {
  if (!timesPerDay) {
    return [];
  }
  return DEFAULT_SLOTS[timesPerDay] || DEFAULT_SLOTS[4].slice(0, timesPerDay);
}

/** Reads "08:00, 20:00" typed by the user; bad entries are dropped. */
export function parseTimeSlots(value: string): string[] {
  return value
    .split(/[,;\s]+/)
    .map(part => part.trim())
    .filter(Boolean)
    .map(part => {
      const match = /^(\d{1,2})(?:[:h.](\d{2}))?$/.exec(part);
      if (!match) {
        return null;
      }
      const hours = Number(match[1]);
      const minutes = Number(match[2] || '0');
      return hours < 24 && minutes < 60
        ? `${pad(hours)}:${pad(minutes)}`
        : null;
    })
    .filter((slot): slot is string => slot !== null);
}

function prescribedWeekday(text: string) {
  const day = /\b(chu nhat|thu (?:hai|ba|tu|nam|sau|bay|[2-7]))\b/.exec(
    text,
  )?.[1];
  if (!day) return undefined;
  const index = [
    'chu nhat',
    'thu hai',
    'thu ba',
    'thu tu',
    'thu nam',
    'thu sau',
    'thu bay',
  ].indexOf(day);
  return index >= 0 ? index : Number(day.slice(-1)) - 1;
}

export const weekdays = [
  'Chủ nhật',
  'Thứ Hai',
  'Thứ Ba',
  'Thứ Tư',
  'Thứ Năm',
  'Thứ Sáu',
  'Thứ Bảy',
];

/** What is still missing before a card can be saved, or null when ready. */
export function draftProblem(draft: OcrDraft): string | null {
  if (!draft.medicineName.trim()) {
    return 'Nhập tên thuốc.';
  }
  if (draft.asNeeded) {
    return null;
  }
  if (draft.weekly) {
    if (!draft.firstDate) return 'Chọn ngày uống đầu tiên theo đơn.';
    if (
      draft.weekday != null &&
      new Date(draft.firstDate).getUTCDay() !== draft.weekday
    ) {
      return (
        'Ngày đã chọn khác ' +
        weekdays[draft.weekday] +
        ' ghi trong đơn. Kiểm tra lại.'
      );
    }
  }
  if (!draft.timesPerDay) {
    return 'Chọn số lần dùng mỗi ngày.';
  }
  if (draft.timeSlots.length !== draft.timesPerDay) {
    return `Cần đúng ${draft.timesPerDay} giờ uống.`;
  }
  return null;
}

/** The schedule request the backend expects for a reviewed card. */
/** One line for the compact card, such as "1 gói · 2 lần/ngày · 7 ngày". */
export function draftSummary(draft: OcrDraft) {
  return [
    doseText(draft) ?? 'Chưa ghi liều',
    draft.asNeeded
      ? 'Khi cần'
      : draft.weekly
      ? `Mỗi tuần${
          draft.firstDate
            ? ` từ ${draft.firstDate.split('-').reverse().join('/')}`
            : ''
        }`
      : draft.timesPerDay
      ? `${draft.timesPerDay} lần/ngày${
          draft.splitInto ? ` (${draft.timeSlots.join(', ')})` : ''
        }`
      : 'Chưa rõ số lần',
    draft.durationDays
      ? `${draft.durationDays} ngày`
      : draft.asNeeded
      ? null
      : 'chưa rõ số ngày',
  ]
    .filter(Boolean)
    .join(' · ');
}

/** The parser guessed something here that nobody has confirmed yet. */
const UNCERTAIN_LABELS: Record<UncertainField, string> = {
  name: 'tên thuốc',
  dose: 'liều mỗi lần',
  timesPerDay: 'số lần dùng',
  duration: 'số ngày dùng',
};

/** Says why a card opened by itself, before the user scrolls to the field. */
export function uncertainText(draft: OcrDraft) {
  const fields = draft.uncertainFields ?? [];
  return fields.length > 0
    ? `Cần xem lại: ${fields.map(field => UNCERTAIN_LABELS[field]).join(', ')}`
    : null;
}

export function needsCheck(draft: OcrDraft) {
  return (
    draft.needsReview ||
    Boolean(draft.uncertainFields?.length) ||
    draftProblem(draft) !== null
  );
}

export function toMedicationRequest(
  draft: OcrDraft,
  startDate: string,
): MedicationCreateRequest {
  startDate = draft.firstDate ?? startDate;
  const frequency: MedicationFrequency = draft.asNeeded
    ? 'AS_NEEDED'
    : draft.weekly
    ? 'WEEKLY'
    : draft.timesPerDay === 1
    ? 'ONCE_DAILY'
    : draft.timesPerDay === 2
    ? 'TWICE_DAILY'
    : draft.timesPerDay === 3
    ? 'THREE_TIMES_DAILY'
    : 'DAILY';
  return {
    medicineName: draft.medicineName.trim(),
    dosage: draft.dosage.trim() || undefined,
    doseQuantity: draft.doseQuantity,
    doseUnit: draft.doseQuantity ? draft.doseUnit : undefined,
    frequency,
    timesPerDay: draft.asNeeded ? undefined : draft.timesPerDay,
    timeSlots: draft.asNeeded ? undefined : draft.timeSlots,
    startDate,
    endDate: draft.durationDays
      ? addDays(startDate, draft.durationDays - 1)
      : undefined,
    notes: draft.notes.trim() || undefined,
  };
}

export function addDays(start: string, days: number) {
  const date = new Date(`${start}T00:00:00Z`);
  date.setUTCDate(date.getUTCDate() + days);
  return date.toISOString().slice(0, 10);
}

function toDraft(nameLine: string, instructions: string[]): OcrDraft {
  const name = splitNameLine(nameLine);
  const text = instructions.join(' ').replace(/\s+/g, ' ').trim();
  // Some prescriptions put everything on one line.
  const instructionText = text || name.rest;
  const folded = fold(instructionText);

  const asNeeded =
    // OCR sometimes doubles a letter ("khi sốột").
    /\bkhi (can|so+t|dau|ho|kho tho|non|buon non|tieu chay|di ngoai)\b/.test(
      folded,
    );
  const periods = PERIOD_SLOTS.filter(([pattern]) => pattern.test(folded));
  let timesPerDay = timesFromText(folded);
  if (timesPerDay === undefined && periods.length > 0) {
    timesPerDay = periods.length;
  }
  const weekly =
    !asNeeded && /\b(?:moi|mot|1|hang)\s*tuan\b|lan\s*\/\s*tuan\b/.test(folded);
  if (weekly) {
    timesPerDay = 1;
  }
  if (asNeeded) {
    timesPerDay = undefined;
  }
  const timeSlots =
    asNeeded || !timesPerDay ? [] : slotsFromText(folded, timesPerDay, weekly);
  const uneven = unevenDose(instructionText, folded);
  const dose =
    uneven === undefined ? doseFromText(instructionText, folded) : undefined;

  return {
    medicineName: name.name,
    dosage: uneven ?? dose?.label ?? '',
    doseQuantity: dose?.quantity,
    doseUnit: dose?.unit,
    timesPerDay,
    asNeeded,
    weekly,
    weekday: weekly ? prescribedWeekday(folded) : undefined,
    timeSlots,
    durationDays: durationFromText(folded),
    notes: instructionText,
    needsReview: !asNeeded && timesPerDay === undefined,
  };
}

/** "1 gói x 2 lần/ngày" starts an instruction without any verb. */
const VERBLESS_DOSE =
  /^(?:\d+(?:[.,]\d+)?|1\/2|½)\s*[a-z]+(?: nang)?\s*[x×]\s*\d/;

/** Words that start an instruction written right after the strength. */
const AFTER_STRENGTH = new RegExp(
  `^(.*?${STRENGTH.source})\\s+(?=(?:uong|dung|ngam|nho|xit|boi|tiem|ngay|moi|sang|toi)\\b)`,
);

/** A pack size at the end ("20 viên", "SL: 1 chai") is not part of the name. */
function withoutPackSize(text: string) {
  const quantity = new RegExp(
    `\\s*[-–:x×]?\\s*(?:sl|so luong)?\\s*[:.]?\\s*\\d+\\s*(?:${PACK_UNITS})\\.?\\s*$`,
  );
  const match = quantity.exec(fold(text));
  return match ? text.slice(0, match.index) : text;
}

/** "1. Amoxicillin 250mg   SL: 20 viên" → name + whatever follows. */
function splitNameLine(line: string) {
  const text = withoutPackSize(line.replace(/^\s*\d{1,2}\s*[.)/:-]\s*/, ''));
  // "Paracetamol 500mg - uống 1 viên ...", "Azithromycin 250mg  6 viên  Ngày
  // uống ..." and "Cefixim 100mg - 1 gói x 2 lần" keep the instruction apart.
  for (const split of text.matchAll(/\s+[-–:]\s+|\s{2,}/g)) {
    const at = split.index + split[0].length;
    const after = fold(text.slice(at));
    if (INSTRUCTION_START.test(after) || VERBLESS_DOSE.test(after)) {
      return {
        name: tidyName(withoutPackSize(text.slice(0, split.index))),
        rest: text.slice(at).trim(),
      };
    }
  }
  // "Domperidon 10mg uống 1 viên ..." has only a space before the instruction.
  const strength = AFTER_STRENGTH.exec(fold(text));
  if (strength) {
    return {
      name: tidyName(text.slice(0, strength[1].length)),
      rest: text.slice(strength[0].length).trim(),
    };
  }
  return { name: tidyName(text), rest: '' };
}

function tidyName(value: string) {
  return value
    .replace(/[\s,;:–-]+$/, '')
    .replace(/\s+/g, ' ')
    .trim();
}

function timesFromText(folded: string): number | undefined {
  const patterns = [
    /ngay\s*(?:uong|dung|ngam|nho|xit|boi)?\s*(\d{1,2})\s*lan/,
    /(\d{1,2})\s*lan\s*(?:\/|moi|mot|1)\s*ngay/,
    /(\d{1,2})\s*lan\s*trong\s*ngay/,
    /(\d{1,2})\s*l\s*\/\s*ng/,
    // "1 viên x 3 lần" leaves out the day.
    /[x×]\s*(\d{1,2})\s*lan\b(?!\s*(?:\/|moi|mot|1)?\s*tuan)/,
  ];
  for (const pattern of patterns) {
    const match = pattern.exec(folded);
    if (match) {
      const count = Number(match[1]);
      return count >= 1 && count <= 24 ? count : undefined;
    }
  }
  // "cách 8 giờ một lần" = 3 doses a day. Gaps that do not fit a day evenly
  // are left for the user.
  const gap = /\b(?:cach|moi)\s*(\d{1,2})\s*(?:gio|tieng|h)\b/.exec(folded);
  if (gap) {
    const hours = Number(gap[1]);
    if (hours > 0 && 24 % hours === 0 && 24 / hours <= 4) {
      return 24 / hours;
    }
  }
  if (
    /\b(mot|1) lan (moi|mot|\/) ?ngay\b|\bngay (uong |dung )?mot lan\b/.test(
      folded,
    )
  ) {
    return 1;
  }
  return undefined;
}

function doseFromText(original: string, folded: string) {
  const patterns = [
    /moi lan\s*(?:uong|dung)?\s*(\d+(?:[.,]\d+)?|1\/2|½)\s*([a-z]+(?: nang)?)/,
    // "Nhỏ mắt 1 giọt", "Xịt mũi 2 nhát" name the body part first.
    /(?:uong|dung|ngam|nho|xit|pha|boi)\s*(?:(?:mat|mui|tai|hong|mieng)\s*)?(\d+(?:[.,]\d+)?|1\/2|½)\s*([a-z]+(?: nang)?)/,
    /(?:sang|trua|chieu|toi)\s*(\d+(?:[.,]\d+)?|1\/2|½)\s*([a-z]+(?: nang)?)/,
    // "1 viên/lần" and "1 viên mỗi lần" put the dose before the word.
    /(?:^|[\s,;:])(\d+(?:[.,]\d+)?|1\/2|½)\s*([a-z]+(?: nang)?)\s*(?:\/\s*|moi\s+|mot\s+)lan\b/,
    // "1 viên x 2 lần/ngày" has no verb at all.
    /(?:^|[\s,;:])(\d+(?:[.,]\d+)?|1\/2|½)\s*([a-z]+(?: nang)?)(?=\s*[x×]\s*\d)/,
  ];
  for (const pattern of patterns) {
    const match = pattern.exec(folded);
    if (!match) {
      continue;
    }
    const unit = UNIT_WORDS.find(([word]) => word.test(match[2]));
    if (!unit || match[2] === 'lan') {
      continue;
    }
    const raw = match[1];
    const quantity =
      raw === '1/2' || raw === '½' ? 0.5 : Number(raw.replace(',', '.'));
    if (!Number.isFinite(quantity) || quantity <= 0) {
      continue;
    }
    // fold() keeps positions, so the label can come from the original text.
    const unitAt = match[0].length - match[2].length;
    const rawAt = match[0].lastIndexOf(raw, unitAt - 1);
    const label = original
      .slice(match.index + rawAt, match.index + match[0].length)
      .trim();
    return {
      quantity,
      unit: unit[1],
      label: label || `${raw} ${unit[2]}`,
    };
  }
  return undefined;
}

function durationFromText(folded: string): number | undefined {
  const patterns = [
    /(?:trong|dung|uong|x|×|thoi gian)\s*:?\s*(\d{1,3})\s*ngay/,
    /(\d{1,3})\s*ngay\s*(?:lien|\.|$)/,
  ];
  for (const pattern of patterns) {
    const match = pattern.exec(folded);
    if (match) {
      const days = Number(match[1]);
      if (days >= 1 && days <= 365) {
        return days;
      }
    }
  }
  return undefined;
}

/** "Dùng trong 5 ngày." on its own line applies to every medicine. */
function standaloneDuration(folded: string): number | undefined {
  const match =
    /^(?:so ngay(?: dung| uong)?\s*:?\s*|(?:dung|uong|dieu tri)?\s*(?:thuoc)?\s*(?:trong)?\s*)(\d{1,3})\s*ngay\.?$/.exec(
      folded,
    );
  if (!match) {
    return undefined;
  }
  const days = Number(match[1]);
  return days >= 1 && days <= 365 ? days : undefined;
}

type Line = { text: string; folded: string };

/**
 * OCR sometimes reads two table rows as one line:
 * "1. Paracetamol 500mg ... 2. Loratadin 10mg ...". Split it where the next
 * item number is followed by something that looks like a medicine.
 */
function splitMergedItems(lines: Line[]): Line[] {
  const out: Line[] = [];
  for (const line of lines) {
    let current = line;
    let number = itemNumber(current.folded);
    while (number !== null) {
      const next = new RegExp(`\\s(${number + 1})\\s*[.)]\\s+`, 'g');
      let cut = -1;
      for (
        let match = next.exec(current.folded);
        match;
        match = next.exec(current.folded)
      ) {
        const rest = current.folded.slice(match.index + match[0].length);
        if (looksLikeMedicineName(rest)) {
          cut = match.index + 1;
          break;
        }
      }
      if (cut < 0) {
        break;
      }
      out.push({
        text: current.text.slice(0, cut).trimEnd(),
        folded: current.folded.slice(0, cut).trimEnd(),
      });
      current = {
        text: current.text.slice(cut),
        folded: current.folded.slice(cut),
      };
      number += 1;
    }
    out.push(current);
  }
  return out;
}

/** "2 viên", "5 ml": an amount, so the number before it is not an item number. */
const AMOUNT_UNIT = new RegExp(
  `^(?:${PACK_UNITS}|giot|nhat|thia|muong|phut|gio|tuan|thang|lan|buoi)\\b`,
);

/**
 * OCR often loses the dot of "2. Galvus 50mg". Put it back when the number
 * follows on from the item before and a medicine with its strength comes next;
 * otherwise that medicine would vanish into the instruction above it.
 */
function restoreItemDots(lines: Line[]): Line[] {
  let last = 0;
  return lines.map(line => {
    const dotted = itemNumber(line.folded);
    if (dotted !== null) {
      last = dotted;
      return line;
    }
    const match = /^(\d{1,2})\s*(?=[a-z]{3})/.exec(line.folded);
    if (!match) {
      return line;
    }
    const number = Number(match[1]);
    const rest = line.folded.slice(match[0].length);
    // One item in between may have been unreadable.
    if (
      number <= last ||
      number > last + 2 ||
      AMOUNT_UNIT.test(rest) ||
      !looksLikeMedicineName(rest)
    ) {
      return line;
    }
    last = number;
    const text = `${number}. ${line.text.slice(match[0].length)}`;
    return { text, folded: fold(text) };
  });
}

function itemNumber(folded: string) {
  const match = /^(\d{1,2})\s*[.)/:-]\s*[a-z]/.exec(folded);
  return match ? Number(match[1]) : null;
}

function looksLikeMedicineName(folded: string) {
  if (INSTRUCTION_START.test(folded)) {
    return false;
  }
  return /^[a-z]/.test(folded) && STRENGTH.test(folded);
}

function timesFromFrequency(frequency?: string) {
  switch (frequency) {
    case 'ONCE_DAILY':
      return 1;
    case 'TWICE_DAILY':
      return 2;
    case 'THREE_TIMES_DAILY':
      return 3;
    default:
      return undefined;
  }
}

export function toLines(rawText: string): Line[] {
  const text = nfc(rawText);
  return text
    .split(/\r?\n/)
    .map(line => line.replace(/\s+$/, '').replace(/^\s+/, ''))
    .filter(line => line.length > 0)
    .map(line => ({ text: line, folded: fold(line) }));
}

function nfc(value: string) {
  try {
    return value.normalize('NFC');
  } catch {
    return value;
  }
}

function pad(value: number) {
  return value < 10 ? `0${value}` : `${value}`;
}
