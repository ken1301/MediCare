const twoDigits = (value: number) => String(value).padStart(2, '0');

/** Use the device's calendar day; UTC's day may be different near midnight. */
export function todayLocalIsoDate(now = new Date()): string {
  return `${now.getFullYear()}-${twoDigits(now.getMonth() + 1)}-${twoDigits(
    now.getDate(),
  )}`;
}

/** Every screen shows dates as DD/MM/YYYY on the device's calendar. */
export function formatDisplayDate(date: Date): string {
  return `${twoDigits(date.getDate())}/${twoDigits(
    date.getMonth() + 1,
  )}/${date.getFullYear()}`;
}

/** Time first, then the day, as the chat and booking screens show it. */
export function formatDisplayDateTime(date: Date): string {
  return `${twoDigits(date.getHours())}:${twoDigits(
    date.getMinutes(),
  )} · ${formatDisplayDate(date)}`;
}

export function displayIsoDate(value: string): string {
  const parts = /^(\d{4})-(\d{2})-(\d{2})$/.exec(value);
  return parts ? `${parts[3]}/${parts[2]}/${parts[1]}` : value;
}

export function parseDisplayDate(value: string): string | null {
  const parts = /^(\d{2})\/(\d{2})\/(\d{4})$/.exec(value.trim());
  if (!parts) return null;
  const day = Number(parts[1]);
  const month = Number(parts[2]);
  const year = Number(parts[3]);
  if (year < 100 || month < 1 || month > 12 || day < 1 || day > 31) return null;
  const date = new Date(year, month - 1, day);
  if (
    date.getFullYear() !== year ||
    date.getMonth() !== month - 1 ||
    date.getDate() !== day
  )
    return null;
  return `${year}-${twoDigits(month)}-${twoDigits(day)}`;
}

/** Keep a numeric keypad usable for DD/MM/YYYY, including backspace at '/'. */
export function maskDisplayDate(next: string, previous = ''): string {
  const text =
    previous.endsWith('/') && next === previous.slice(0, -1)
      ? next.slice(0, -1)
      : next;
  const digits = text.replace(/\D/g, '').slice(0, 8);
  if (digits.length < 2) return digits;
  if (digits.length < 4) return `${digits.slice(0, 2)}/${digits.slice(2)}`;
  return `${digits.slice(0, 2)}/${digits.slice(2, 4)}/${digits.slice(4)}`;
}
