import type { GrowthRecord } from '../api/growth';
import type { HealthProfileGender } from '../api/healthProfile';
import type { Medication } from '../api/medication';
import type { VaccinationRecord } from '../api/vaccination';
import { todayLocalIsoDate } from './localCalendarDate';

const noneWords = new Set([
  'khong',
  'khong co',
  'chua co',
  'chua ghi nhan',
  'khong ro',
  'none',
  'no',
  'n/a',
  '-',
]);

function fold(value: string) {
  return value
    .normalize('NFD')
    .replace(/[̀-ͯ]/g, '')
    .replace(/đ/g, 'd')
    .replace(/Đ/g, 'D')
    .toLowerCase()
    .replace(/[.!]+$/, '')
    .trim();
}

/**
 * Free-text health fields often hold "Không có" rather than nothing. Treat
 * those as empty so the screen does not raise a red allergy warning for them.
 */
export function meaningfulText(value?: string | null) {
  const trimmed = value?.trim();
  if (!trimmed) return undefined;
  return noneWords.has(fold(trimmed)) ? undefined : trimmed;
}

export function ageLabel(dateOfBirth?: string, now = new Date()) {
  const match = /^(\d{4})-(\d{2})-(\d{2})/.exec(dateOfBirth || '');
  if (!match) return undefined;
  const [year, month, day] = match.slice(1).map(Number);
  let months = (now.getFullYear() - year) * 12 + (now.getMonth() + 1 - month);
  if (now.getDate() < day) months -= 1;
  if (months < 0) return undefined;
  if (months < 24) return `${months} tháng`;
  return `${Math.floor(months / 12)} tuổi`;
}

export function genderText(gender?: HealthProfileGender) {
  return gender === 'MALE' ? 'Nam' : gender === 'FEMALE' ? 'Nữ' : undefined;
}

function shortDate(value?: string) {
  const match = /^(\d{4})-(\d{2})-(\d{2})/.exec(value || '');
  return match ? `${match[3]}/${match[2]}` : undefined;
}

function frequencyText(frequency?: string) {
  switch (frequency) {
    case 'ONCE_DAILY':
      return '1 lần/ngày';
    case 'TWICE_DAILY':
      return '2 lần/ngày';
    case 'THREE_TIMES_DAILY':
      return '3 lần/ngày';
    case 'AS_NEEDED':
      return 'Khi cần';
    default:
      return frequency || undefined;
  }
}

/** Still in use today: not stopped, and not past its last day. */
export function isMedicationInUse(
  medication: Medication,
  today = todayLocalIsoDate(),
) {
  return (
    medication.status !== 'COMPLETED' &&
    medication.status !== 'CANCELLED' &&
    (!medication.endDate || medication.endDate.slice(0, 10) >= today)
  );
}

export function activeMedications(medications: Medication[], today?: string) {
  return medications.filter(medication => isMedicationInUse(medication, today));
}

/** "5ml · 2 lần/ngày · Sau ăn · Đến 12/12" — only the parts that exist. */
export function medicationLine(medication: Medication) {
  const until = shortDate(medication.endDate);
  return [
    medication.dosage?.trim(),
    frequencyText(medication.frequency),
    medication.notes?.trim(),
    until ? `Đến ${until}` : undefined,
  ]
    .filter(Boolean)
    .join(' · ');
}

export type VaccinationSummary = {
  done: number;
  total: number;
  dueSoon: number;
  overdue: number;
};

export function vaccinationSummary(
  records: VaccinationRecord[],
  today: string,
  soonDays = 30,
): VaccinationSummary {
  const horizon = addDays(today, soonDays);
  let done = 0;
  let total = 0;
  let dueSoon = 0;
  let overdue = 0;
  for (const record of records) {
    const doses = record.doses || [];
    const completed = doses.filter(dose => dose.status === 'COMPLETED').length;
    done += completed;
    total += Math.max(record.totalDoses || 0, doses.length);
    for (const dose of doses) {
      if (dose.status !== 'PENDING' || !dose.scheduledDate) continue;
      const date = dose.scheduledDate.slice(0, 10);
      if (date < today) overdue += 1;
      else if (date <= horizon) dueSoon += 1;
    }
  }
  return { done, total, dueSoon, overdue };
}

export function vaccinationNote(summary: VaccinationSummary) {
  if (summary.overdue > 0) return `${summary.overdue} mũi quá hạn`;
  if (summary.dueSoon > 0) return `${summary.dueSoon} mũi sắp đến hạn`;
  if (summary.total === 0) return 'Chưa có lịch tiêm';
  return 'Không có mũi sắp đến hạn';
}

export function latestGrowth(records: GrowthRecord[]) {
  return [...records].sort((a, b) =>
    b.recordDate.localeCompare(a.recordDate),
  )[0];
}

/**
 * Only claim "within the WHO range" when the server gave percentiles for the
 * latest record; otherwise say when it was measured.
 */
export function growthNote(record?: GrowthRecord) {
  if (!record) return 'Chưa có số đo';
  if (record.isAnomalous) return 'Cần theo dõi thêm';
  const percentiles = [record.weightPercentile, record.heightPercentile].filter(
    (value): value is number => typeof value === 'number',
  );
  if (percentiles.length && percentiles.every(p => p >= 3 && p <= 97)) {
    return 'Trong ngưỡng chuẩn WHO';
  }
  const measured = shortDate(record.recordDate);
  return measured ? `Đo ngày ${measured}` : 'Đã có số đo';
}

function addDays(isoDate: string, days: number) {
  const [year, month, day] = isoDate.split('-').map(Number);
  const date = new Date(Date.UTC(year, month - 1, day + days));
  return date.toISOString().slice(0, 10);
}
