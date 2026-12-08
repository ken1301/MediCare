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

export const preferredTimes = ['08:00', '09:00', '10:30', '14:00', '16:00'];

/** The next `count` days, starting tomorrow. */
export function upcomingDays(now = new Date(), count = 7): DayOption[] {
  return Array.from({ length: count }, (_, index) => {
    const date = new Date(
      now.getFullYear(),
      now.getMonth(),
      now.getDate() + index + 1,
    );
    const weekday = date.getDay();
    const day = date.getDate();
    const month = date.getMonth() + 1;
    return {
      key: `${date.getFullYear()}-${month}-${day}`,
      short: shortNames[weekday],
      day,
      label: `${longNames[weekday]} ${day}/${month}`,
    };
  });
}

export function preferredTimeNote(day?: DayOption, time?: string) {
  return [day?.label, time].filter(Boolean).join(' · ') || undefined;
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
