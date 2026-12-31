/**
 * The booking request carries a free-text preferred time; the doctor sets the
 * real appointment. These helpers turn day and time chips into that text.
 */
export type DayOption = {
  key: string;
  short: string;
  day: number;
  label: string;
};

const shortNames = ['CN', 'T2', 'T3', 'T4', 'T5', 'T6', 'T7'];
const longNames = [
  'Chủ nhật',
  'Thứ Hai',
  'Thứ Ba',
  'Thứ Tư',
  'Thứ Năm',
  'Thứ Sáu',
  'Thứ Bảy',
];

/** Days shown as chips; the date picker reaches the rest of the range. */
export const QUICK_DAY_COUNT = 4;
/** The doctor's form reads a preferred day back only within 60 days. */
export const BOOKABLE_DAY_COUNT = 59;

export const preferredTimes = ['08:00', '09:00', '10:30', '14:00', '16:00'];

const VIETNAM_OFFSET_MS = 7 * 60 * 60 * 1000;

/** The next `count` Vietnam calendar days, starting tomorrow. */
export function upcomingDays(now = new Date(), count = 7): DayOption[] {
  const vietnamNow = new Date(now.getTime() + VIETNAM_OFFSET_MS);
  return Array.from({ length: count }, (_, index) => {
    const date = new Date(
      Date.UTC(
        vietnamNow.getUTCFullYear(),
        vietnamNow.getUTCMonth(),
        vietnamNow.getUTCDate() + index + 1,
      ),
    );
    const weekday = date.getUTCDay();
    const day = date.getUTCDate();
    const month = date.getUTCMonth() + 1;
    const year = date.getUTCFullYear();
    return {
      key: `${year}-${String(month).padStart(2, '0')}-${String(day).padStart(
        2,
        '0',
      )}`,
      short: shortNames[weekday],
      day,
      label: `${longNames[weekday]} ${day}/${month}`,
    };
  });
}

export function preferredTimeNote(day?: DayOption, time?: string) {
  return [day?.label, time].filter(Boolean).join(' · ') || undefined;
}

/** Convert a selected Vietnam calendar slot into the API's ISO instant. */
export function preferredAtFromDayAndTime(
  day?: DayOption,
  time?: string,
  now = new Date(),
): string | undefined {
  if (!day || !time) return undefined;
  const date = /^(\d{4})-(\d{2})-(\d{2})$/.exec(day.key);
  const clock = /^([01]\d|2[0-3]):([0-5]\d)$/.exec(time);
  if (!date || !clock) return undefined;
  const year = Number(date[1]);
  const month = Number(date[2]);
  const dayOfMonth = Number(date[3]);
  const hour = Number(clock[1]);
  const minute = Number(clock[2]);
  const calendarDay = new Date(Date.UTC(year, month - 1, dayOfMonth));
  if (
    year < 100 ||
    calendarDay.getUTCFullYear() !== year ||
    calendarDay.getUTCMonth() !== month - 1 ||
    calendarDay.getUTCDate() !== dayOfMonth
  )
    return undefined;
  const instant = Date.UTC(year, month - 1, dayOfMonth, hour - 7, minute);
  return instant > now.getTime() ? new Date(instant).toISOString() : undefined;
}

/** Interpret a date/time entry as Vietnam wall time, independent of device zone. */
export function parseVietnamAppointmentDateTime(
  input: { date: string; time: string },
  now = new Date(),
): string | null {
  const date = /^(\d{2})\/(\d{2})\/(\d{4})$/.exec(input.date.trim());
  const time = /^([01]\d|2[0-3]):([0-5]\d)$/.exec(input.time.trim());
  if (!date || !time) return null;
  const day = Number(date[1]);
  const month = Number(date[2]);
  const year = Number(date[3]);
  const hour = Number(time[1]);
  const minute = Number(time[2]);
  const calendarDay = new Date(Date.UTC(year, month - 1, day));
  if (
    year < 100 ||
    calendarDay.getUTCFullYear() !== year ||
    calendarDay.getUTCMonth() !== month - 1 ||
    calendarDay.getUTCDate() !== day
  )
    return null;
  const instant = Date.UTC(year, month - 1, day, hour - 7, minute);
  return instant > now.getTime() ? new Date(instant).toISOString() : null;
}

export function defaultVietnamAppointmentDateTime(now = new Date()) {
  const vietnamNow = new Date(now.getTime() + VIETNAM_OFFSET_MS);
  const tomorrow = new Date(
    Date.UTC(
      vietnamNow.getUTCFullYear(),
      vietnamNow.getUTCMonth(),
      vietnamNow.getUTCDate() + 1,
      9,
    ),
  );
  return {
    date: `${String(tomorrow.getUTCDate()).padStart(2, '0')}/${String(
      tomorrow.getUTCMonth() + 1,
    ).padStart(2, '0')}/${tomorrow.getUTCFullYear()}`,
    time: '09:00',
  };
}

/** Recover a previous text preference for the doctor's date/time picker. */
export function vietnamDateTimeInputFromNote(
  note: string | undefined,
  now = new Date(),
) {
  const day = note ? /(\d{1,2})\/(\d{1,2})/.exec(note) : null;
  if (!day) return null;
  const time = /([01]?\d|2[0-3]):([0-5]\d)/.exec(note ?? '');
  const hour = time ? Number(time[1]) : 9;
  const minute = time ? Number(time[2]) : 0;
  const month = Number(day[2]);
  const dayOfMonth = Number(day[1]);
  const vietnamNow = new Date(now.getTime() + VIETNAM_OFFSET_MS);
  let year = vietnamNow.getUTCFullYear();
  let instant = Date.UTC(year, month - 1, dayOfMonth, hour - 7, minute);
  const candidate = new Date(instant + VIETNAM_OFFSET_MS);
  if (
    candidate.getUTCMonth() !== month - 1 ||
    candidate.getUTCDate() !== dayOfMonth
  )
    return null;
  if (instant <= now.getTime()) {
    year += 1;
    instant = Date.UTC(year, month - 1, dayOfMonth, hour - 7, minute);
  }
  if (instant - now.getTime() > 60 * 24 * 60 * 60 * 1000) return null;
  return vietnamDateTimeInput(new Date(instant).toISOString());
}

/** Format an API instant as a date/time input in Vietnam's local timezone. */
export function vietnamDateTimeInput(instant: string) {
  const parsed = Date.parse(instant);
  if (Number.isNaN(parsed)) return null;
  const date = new Date(parsed + VIETNAM_OFFSET_MS);
  const twoDigits = (value: number) => String(value).padStart(2, '0');
  return {
    date: `${twoDigits(date.getUTCDate())}/${twoDigits(
      date.getUTCMonth() + 1,
    )}/${date.getUTCFullYear()}`,
    time: `${twoDigits(date.getUTCHours())}:${twoDigits(date.getUTCMinutes())}`,
  };
}

/** "30/12", or "30/12, 16:00" with the time, in Vietnam's timezone. */
export function shortVietnamDate(
  instant: string | undefined,
  withTime = false,
) {
  const value = instant ? vietnamDateTimeInput(instant) : null;
  if (!value) return undefined;
  const day = value.date.slice(0, 5);
  return withTime ? `${day}, ${value.time}` : day;
}

/** Parse a date field as a Vietnam calendar date for the capacity endpoint. */
export function vietnamDateQuery(dateInput: string): string | null {
  const date = /^(\d{2})\/(\d{2})\/(\d{4})$/.exec(dateInput.trim());
  if (!date) return null;
  const day = Number(date[1]);
  const month = Number(date[2]);
  const year = Number(date[3]);
  const calendarDay = new Date(Date.UTC(year, month - 1, day));
  return calendarDay.getUTCFullYear() === year &&
    year >= 100 &&
    calendarDay.getUTCMonth() === month - 1 &&
    calendarDay.getUTCDate() === day
    ? `${year}-${String(month).padStart(2, '0')}-${String(day).padStart(
        2,
        '0',
      )}`
    : null;
}

export function vietnamDateQueryFromInstant(instant: string): string | null {
  const parsed = Date.parse(instant);
  if (Number.isNaN(parsed)) return null;
  const date = new Date(parsed + VIETNAM_OFFSET_MS);
  return `${date.getUTCFullYear()}-${String(date.getUTCMonth() + 1).padStart(
    2,
    '0',
  )}-${String(date.getUTCDate()).padStart(2, '0')}`;
}

export function vietnamShiftForInstant(
  instant: string,
): 'morning' | 'afternoon' | null {
  const parsed = Date.parse(instant);
  if (Number.isNaN(parsed)) return null;
  return new Date(parsed + VIETNAM_OFFSET_MS).getUTCHours() < 12
    ? 'morning'
    : 'afternoon';
}

/**
 * Read the day and time the patient picked back out of the preferred-time
 * text ("Thứ Năm 10/12 · 10:30"), so the doctor's schedule form starts there.
 * Returns null when the text has no usable future day.
 */
export function preferredDateTime(
  note: string | undefined,
  now = new Date(),
): Date | null {
  const day = note ? /(\d{1,2})\/(\d{1,2})/.exec(note) : null;
  if (!day) return null;
  const time = /(\d{1,2}):(\d{2})/.exec(note ?? '');
  const hours = time ? Number(time[1]) : 9;
  const minutes = time ? Number(time[2]) : 0;
  const month = Number(day[2]) - 1;
  let candidate = new Date(
    now.getFullYear(),
    month,
    Number(day[1]),
    hours,
    minutes,
  );
  // A December request for "5/1" means January of the next year.
  if (candidate.getMonth() !== month) return null;
  if (candidate.getTime() <= now.getTime()) {
    candidate = new Date(
      now.getFullYear() + 1,
      month,
      Number(day[1]),
      hours,
      minutes,
    );
  }
  const limit = new Date(now.getTime() + 60 * 24 * 60 * 60 * 1000);
  return candidate.getTime() > limit.getTime() ? null : candidate;
}

export function requestTypeText(type: 'ONLINE_CHAT' | 'OFFLINE_CLINIC') {
  return type === 'OFFLINE_CLINIC' ? 'Khám tại cơ sở' : 'Tư vấn trực tuyến';
}
