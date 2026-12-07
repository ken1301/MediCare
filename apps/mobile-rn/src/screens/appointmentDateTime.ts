export type AppointmentDateTimeInput = { date: string; time: string };

const twoDigits = (value: number) => String(value).padStart(2, '0');

/** Show tomorrow at 09:00 in the device's local timezone, not a UTC string. */
export function defaultAppointmentDateTime(
  now = new Date(),
): AppointmentDateTimeInput {
  const tomorrow = new Date(
    now.getFullYear(),
    now.getMonth(),
    now.getDate() + 1,
    9,
    0,
  );
  return formatAppointmentDateTime(tomorrow);
}

export function formatAppointmentDateTime(
  date: Date,
): AppointmentDateTimeInput {
  return {
    date: `${twoDigits(date.getDate())}/${twoDigits(
      date.getMonth() + 1,
    )}/${date.getFullYear()}`,
    time: `${twoDigits(date.getHours())}:${twoDigits(date.getMinutes())}`,
  };
}

/** Return the backend Instant only for an existing, future local date and time. */
export function parseAppointmentDateTime(
  input: AppointmentDateTimeInput,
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
  if (year < 100 || month < 1 || month > 12 || day < 1 || day > 31) return null;

  const local = new Date(year, month - 1, day, hour, minute);
  if (
    local.getFullYear() !== year ||
    local.getMonth() !== month - 1 ||
    local.getDate() !== day ||
    local.getHours() !== hour ||
    local.getMinutes() !== minute ||
    local.getTime() <= now.getTime()
  )
    return null;

  return local.toISOString();
}

/** Keep a numeric keypad usable for HH:mm, including backspace at ':'. */
export function maskAppointmentTime(next: string, previous = ''): string {
  const text =
    previous.endsWith(':') && next === previous.slice(0, -1)
      ? next.slice(0, -1)
      : next;
  const digits = text.replace(/\D/g, '').slice(0, 4);
  if (digits.length < 2) return digits;
  return `${digits.slice(0, 2)}:${digits.slice(2)}`;
}
