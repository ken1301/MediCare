import {
  displayIsoDate,
  parseDisplayDate,
  todayLocalIsoDate,
} from '../screens/localCalendarDate';

export type PickerValueFormat = 'display-date' | 'iso-date' | 'time';

const twoDigits = (value: number) => String(value).padStart(2, '0');

export function parsePickerValue(
  value: string,
  format: PickerValueFormat,
  fallback: Date,
): Date {
  if (format === 'time') {
    const parts = /^([01]\d|2[0-3]):([0-5]\d)$/.exec(value.trim());
    if (!parts) return new Date(fallback);
    const result = new Date(fallback);
    result.setHours(Number(parts[1]), Number(parts[2]), 0, 0);
    return result;
  }

  const iso =
    format === 'display-date' ? parseDisplayDate(value) : value.trim();
  const parts = /^(\d{4})-(\d{2})-(\d{2})$/.exec(iso || '');
  if (!parts) return new Date(fallback);
  const year = Number(parts[1]);
  const month = Number(parts[2]);
  const day = Number(parts[3]);
  const result = new Date(year, month - 1, day);
  if (
    result.getFullYear() !== year ||
    result.getMonth() !== month - 1 ||
    result.getDate() !== day
  )
    return new Date(fallback);
  return result;
}

export function formatPickerValue(
  value: Date,
  format: PickerValueFormat,
): string {
  if (format === 'time') {
    return `${twoDigits(value.getHours())}:${twoDigits(value.getMinutes())}`;
  }
  const iso = todayLocalIsoDate(value);
  return format === 'display-date' ? displayIsoDate(iso) : iso;
}

export function clampPickerDate(
  value: Date,
  minimumDate?: Date,
  maximumDate?: Date,
): Date {
  if (minimumDate && value < minimumDate) return new Date(minimumDate);
  if (maximumDate && value > maximumDate) return new Date(maximumDate);
  return value;
}
