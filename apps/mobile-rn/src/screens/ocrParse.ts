import type {
  MedicationCreateRequest,
  MedicationFrequency,
  MedicineUnit,
} from '../api/medication';
import type { ParsedMedication } from '../api/ocr';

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
  timeSlots: string[];
  durationDays?: number;
  notes: string;
  /** The parser was unsure about how often to take it. */
  needsReview: boolean;
};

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
  [/\btoi\b/, '20:00'],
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
  const lines = toLines(rawText);
  const blocks: { name: string; instructions: string[] }[] = [];
  let sharedDuration: number | undefined;
  // "Dùng 5 ngày." right after the last medicine usually covers the whole
  // prescription. Remember it in case nothing else follows.
  let trailingDuration: number | undefined;
  // Lines after a footer ("Lời dặn", "Bác sĩ") no longer belong to a medicine.
  let open = false;
  const numbered = lines.some(line => itemNumber(line.folded) !== null);

  for (const line of lines) {
    if (FORM_LINE.test(line.folded)) {
      open = false;
      continue;
    }
    const startsItem = numbered
      ? itemNumber(line.folded) !== null
      : looksLikeMedicineName(line.folded);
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
    .map(block => toDraft(block.name, block.instructions))
    .filter(draft => draft.medicineName.length > 1)
    .map(draft =>
      draft.durationDays || sharedDuration === undefined
        ? draft
        : { ...draft, durationDays: sharedDuration },
    );
}

/**
 * Lines the AI does not need: who the patient is, what they were diagnosed
 * with, and who wrote the prescription.
 */
const PERSONAL_LINE =
  /^(ho (va )?ten|ten benh nhan|tuoi|nam sinh|ngay sinh|gioi tinh|dia chi|dien thoai|sdt|so dien thoai|ma (so|bn|the|benh)|bhyt|so the|can nang|chan doan|bac si|bs\.?|y si|nguoi ke don|ky ten)\b/;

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

/** Turns an AI result into the same editable card. */
export function draftFromAi(item: ParsedMedication): OcrDraft {
  const timesPerDay =
    item.timesPerDay && item.timesPerDay >= 1 && item.timesPerDay <= 24
      ? item.timesPerDay
      : timesFromFrequency(item.frequency);
  const asNeeded = item.frequency === 'AS_NEEDED';
  const notes = [
    item.frequencySource ? `Theo toa: ${item.frequencySource}` : null,
    item.notes?.trim() || null,
  ]
    .filter(Boolean)
    .join('\n');
  return {
    medicineName: item.medicineName.trim(),
    dosage: item.dosage?.trim() || '',
    timesPerDay: asNeeded ? undefined : timesPerDay,
    asNeeded,
    timeSlots: asNeeded ? [] : slotsFor(timesPerDay),
    durationDays: item.durationDays || undefined,
    notes,
    needsReview:
      item.frequencyRequiresReview || (!asNeeded && timesPerDay === undefined),
  };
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

/** What is still missing before a card can be saved, or null when ready. */
export function draftProblem(draft: OcrDraft): string | null {
  if (!draft.medicineName.trim()) {
    return 'Nhập tên thuốc.';
  }
  if (draft.asNeeded) {
    return null;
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
export function toMedicationRequest(
  draft: OcrDraft,
  startDate: string,
): MedicationCreateRequest {
  const frequency: MedicationFrequency = draft.asNeeded
    ? 'AS_NEEDED'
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
    /\bkhi (can|sot|dau|ho|kho tho|non|buon non|tieu chay|di ngoai)\b/.test(
      folded,
    );
  const periods = PERIOD_SLOTS.filter(([pattern]) => pattern.test(folded));
  let timesPerDay = timesFromText(folded);
  if (timesPerDay === undefined && periods.length > 0) {
    timesPerDay = periods.length;
  }
  if (asNeeded) {
    timesPerDay = undefined;
  }
  const timeSlots =
    asNeeded || !timesPerDay
      ? []
      : periods.length === timesPerDay
      ? periods.map(([, slot]) => slot)
      : slotsFor(timesPerDay);
  const dose = doseFromText(instructionText, folded);

  return {
    medicineName: name.name,
    dosage: dose?.label || '',
    doseQuantity: dose?.quantity,
    doseUnit: dose?.unit,
    timesPerDay,
    asNeeded,
    timeSlots,
    durationDays: durationFromText(folded),
    notes: instructionText,
    needsReview: !asNeeded && timesPerDay === undefined,
  };
}

/** "1. Amoxicillin 250mg   SL: 20 viên" → name + whatever follows. */
function splitNameLine(line: string) {
  let text = line.replace(/^\s*\d{1,2}\s*[.)/:-]\s*/, '');
  // A quantity at the end of the line is the pack size, not part of the name.
  const quantity = new RegExp(
    `\\s*[-–:x×]?\\s*(?:sl|so luong)?\\s*[:.]?\\s*\\d+\\s*(?:${PACK_UNITS})\\.?\\s*$`,
  );
  const folded = fold(text);
  const match = quantity.exec(folded);
  if (match) {
    text = text.slice(0, match.index);
  }
  // "Paracetamol 500mg - uống 1 viên ..." keeps the instruction separately.
  const split = /\s+[-–:]\s+|\s{2,}/.exec(text);
  const after = split ? fold(text.slice(split.index + split[0].length)) : '';
  if (split && INSTRUCTION_START.test(after)) {
    return {
      name: tidyName(text.slice(0, split.index)),
      rest: text.slice(split.index + split[0].length).trim(),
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
  ];
  for (const pattern of patterns) {
    const match = pattern.exec(folded);
    if (match) {
      const count = Number(match[1]);
      return count >= 1 && count <= 24 ? count : undefined;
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
    /(?:uong|dung|ngam|nho|xit|pha)\s*(\d+(?:[.,]\d+)?|1\/2|½)\s*([a-z]+(?: nang)?)/,
    /(?:sang|trua|chieu|toi)\s*(\d+(?:[.,]\d+)?|1\/2|½)\s*([a-z]+(?: nang)?)/,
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

function toLines(rawText: string) {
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

const FROM =
  'àáạảãâầấậẩẫăằắặẳẵèéẹẻẽêềếệểễìíịỉĩòóọỏõôồốộổỗơờớợởỡùúụủũưừứựửữỳýỵỷỹđ';
const TO =
  'aaaaaaaaaaaaaaaaaeeeeeeeeeeeiiiiiooooooooooooooooouuuuuuuuuuuyyyyyd';

/**
 * Lowercase without Vietnamese marks, one character per character so that
 * positions still match the original text. OCR often drops or swaps marks.
 */
export function fold(value: string) {
  let out = '';
  for (const char of value.toLowerCase()) {
    const index = FROM.indexOf(char);
    out += index >= 0 ? TO[index] : char;
  }
  return out;
}

function pad(value: number) {
  return value < 10 ? `0${value}` : `${value}`;
}
