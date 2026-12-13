import type { Medication, MedicationLog } from '../api/medication';

/** Schedules follow the server's business zone (Asia/Ho_Chi_Minh, UTC+7, no DST). */
const BUSINESS_OFFSET_MS = 7 * 60 * 60 * 1000;
const DAY_MS = 24 * 60 * 60 * 1000;

export const REMINDER_HORIZON_DAYS = 7;
/** Android caps pending alarms per app; stay far below that. */
export const MAX_SCHEDULED_REMINDERS = 120;

export type ReminderProfile = {
  profileId: number;
  familyId: number | null;
  fullName: string;
};

export type ProfileMedications = {
  profile: ReminderProfile;
  medications: Medication[];
  /** Today's logs, so doses already marked taken or skipped are not reminded. */
  todayLogs?: MedicationLog[];
};

/** One notification: every medicine due at the same minute for one profile. */
export type PlannedReminder = {
  id: number;
  triggerAt: number;
  profileId: number;
  familyId: number | null;
  title: string;
  body: string;
  /** Shown on the lock screen instead of names and medicines. */
  publicBody: string;
};

export type ReminderPlanCoverage = {
  reminders: PlannedReminder[];
  total: number;
};

function stepDays(frequency?: string): number {
  switch (frequency) {
    case 'AS_NEEDED':
    case 'SPECIFIC_DAYS':
    case 'CUSTOM':
      return 0;
    case 'EVERY_OTHER_DAY':
      return 2;
    case 'WEEKLY':
      return 7;
    default:
      return 1;
  }
}

/** Day number (days since epoch) of an ISO date in the business zone. */
function dayNumber(isoDate: string): number | null {
  const match = /^(\d{4})-(\d{2})-(\d{2})/.exec(isoDate);
  if (!match) return null;
  return Math.floor(
    Date.UTC(Number(match[1]), Number(match[2]) - 1, Number(match[3])) / DAY_MS,
  );
}

function businessDay(epochMs: number) {
  return Math.floor((epochMs + BUSINESS_OFFSET_MS) / DAY_MS);
}

function slotMinutes(slot: string): number | null {
  const match = /^(\d{1,2}):(\d{2})/.exec(slot.trim());
  if (!match) return null;
  const hours = Number(match[1]);
  const minutes = Number(match[2]);
  if (hours > 23 || minutes > 59) return null;
  return hours * 60 + minutes;
}

function slotEpoch(day: number, minutes: number) {
  return day * DAY_MS + minutes * 60 * 1000 - BUSINESS_OFFSET_MS;
}

/** Epoch times of a medication's doses in [now, now + horizon). */
export function medicationDoseTimes(
  medication: Medication,
  now: number,
  horizonDays = REMINDER_HORIZON_DAYS,
): number[] {
  if (medication.status && medication.status !== 'ACTIVE') return [];
  const step = stepDays(medication.frequency);
  if (step === 0 || !medication.startDate) return [];
  const start = dayNumber(medication.startDate);
  if (start === null) return [];
  const end = medication.endDate ? dayNumber(medication.endDate) : null;
  const slots = (medication.timeSlots ?? [])
    .map(slotMinutes)
    .filter((value): value is number => value !== null);
  if (slots.length === 0) return [];

  const until = now + horizonDays * DAY_MS;
  const today = businessDay(now);
  let day = start;
  if (day < today) {
    // Keep the cadence anchored on the start date, like the server does.
    day += Math.ceil((today - day) / step) * step;
  }
  const times: number[] = [];
  for (; slotEpoch(day, 0) < until; day += step) {
    if (end !== null && day > end) break;
    for (const minutes of slots) {
      const at = slotEpoch(day, minutes);
      if (at > now && at < until) times.push(at);
    }
  }
  return times.sort((a, b) => a - b);
}

function doseText(medication: Medication) {
  const dosage = medication.dosage?.trim();
  return dosage
    ? `${medication.medicineName} (${dosage})`
    : medication.medicineName;
}

/** Doses at these times were already marked taken or skipped today. */
function settledTimes(logs: MedicationLog[] | undefined) {
  const settled = new Map<number, Set<number>>();
  for (const log of logs ?? []) {
    if (log.status === 'PENDING' || log.status === 'MISSED') continue;
    const at = Date.parse(log.scheduledTime);
    if (!Number.isFinite(at)) continue;
    const set = settled.get(log.medicationId) ?? new Set<number>();
    set.add(at);
    settled.set(log.medicationId, set);
  }
  return settled;
}

export function planMedicationRemindersWithCoverage(
  profiles: ProfileMedications[],
  now: number,
  options: { horizonDays?: number; limit?: number } = {},
): ReminderPlanCoverage {
  const grouped = new Map<
    string,
    { profile: ReminderProfile; at: number; medicines: string[] }
  >();
  for (const { profile, medications, todayLogs } of profiles) {
    const settled = settledTimes(todayLogs);
    for (const medication of medications) {
      for (const at of medicationDoseTimes(
        medication,
        now,
        options.horizonDays,
      )) {
        if (settled.get(medication.id)?.has(at)) continue;
        const key = `${profile.profileId}:${at}`;
        const entry = grouped.get(key) ?? { profile, at, medicines: [] };
        entry.medicines.push(doseText(medication));
        grouped.set(key, entry);
      }
    }
  }
  const entries = [...grouped.values()].sort(
    (a, b) => a.at - b.at || a.profile.profileId - b.profile.profileId,
  );
  const limit = options.limit ?? MAX_SCHEDULED_REMINDERS;
  return {
    total: entries.length,
    reminders: entries.slice(0, limit).map((entry, index) => ({
      id: index + 1,
      triggerAt: entry.at,
      profileId: entry.profile.profileId,
      familyId: entry.profile.familyId,
      title: `Đến giờ uống thuốc · ${entry.profile.fullName}`,
      body: entry.medicines.join(', '),
      publicBody: 'Mở khóa máy để xem chi tiết.',
    })),
  };
}

export function planMedicationReminders(
  profiles: ProfileMedications[],
  now: number,
  options: { horizonDays?: number; limit?: number } = {},
): PlannedReminder[] {
  return planMedicationRemindersWithCoverage(profiles, now, options).reminders;
}

export type ReminderPreferences = {
  enabled: boolean;
  /** Per-profile choice; profiles without one follow canEdit. */
  profiles: Record<string, boolean>;
};

export const defaultReminderPreferences: ReminderPreferences = {
  enabled: true,
  profiles: {},
};

export function isProfileReminded(
  preferences: ReminderPreferences,
  profileId: number,
  canEdit: boolean,
) {
  if (!preferences.enabled) return false;
  const choice = preferences.profiles[String(profileId)];
  return choice ?? canEdit;
}

export function parseReminderPreferences(
  raw: string | null | undefined,
): ReminderPreferences {
  if (!raw) return defaultReminderPreferences;
  try {
    const value = JSON.parse(raw) as Partial<ReminderPreferences>;
    const profiles: Record<string, boolean> = {};
    if (value.profiles && typeof value.profiles === 'object') {
      for (const [key, choice] of Object.entries(value.profiles)) {
        if (typeof choice === 'boolean' && /^\d+$/.test(key)) {
          profiles[key] = choice;
        }
      }
    }
    return { enabled: value.enabled !== false, profiles };
  } catch {
    return defaultReminderPreferences;
  }
}
