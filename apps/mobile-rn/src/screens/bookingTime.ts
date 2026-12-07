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

export function requestTypeText(type: 'ONLINE_CHAT' | 'OFFLINE_CLINIC') {
  return type === 'OFFLINE_CLINIC' ? 'Khám tại cơ sở' : 'Tư vấn trực tuyến';
}
