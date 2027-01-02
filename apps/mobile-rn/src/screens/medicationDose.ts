import type { MedicineUnit } from '../api/medication';

/** A dose is only called late once this much time has passed. */
const LATE_AFTER_MS = 30 * 60 * 1000;

export function isDoseLate(scheduledTime?: string, now = Date.now()) {
  const time = scheduledTime ? new Date(scheduledTime).getTime() : NaN;
  return now - time > LATE_AFTER_MS;
}

/** Late enough to be worth a reminder on Home. */
const MISSED_AFTER_MS = 2 * 60 * 60 * 1000;

export function isDoseMissed(scheduledTime?: string, now = Date.now()) {
  const time = scheduledTime ? new Date(scheduledTime).getTime() : NaN;
  return now - time >= MISSED_AFTER_MS;
}

export function isDoseDue(scheduledTime: string, now = Date.now()) {
  return new Date(scheduledTime).getTime() <= now;
}

export function dosePeriod(scheduledTime: string) {
  const hour = new Date(scheduledTime).getHours();
  if (Number.isNaN(hour)) return 'Trong ngày';
  if (hour < 4) return 'Đêm';
  if (hour < 11) return 'Sáng';
  if (hour < 14) return 'Trưa';
  if (hour < 18) return 'Chiều';
  return 'Tối';
}

export function medicineUnitLabel(unit: MedicineUnit) {
  switch (unit) {
    case 'TABLET':
      return 'Viên';
    case 'CAPSULE':
      return 'Viên nang';
    case 'ML':
      return 'ml';
    case 'MG':
      return 'mg';
    case 'G':
      return 'g';
    case 'DROP':
      return 'Giọt';
    case 'PUFF':
      return 'Nhát xịt';
    case 'SACHET':
      return 'Gói';
    case 'PIECE':
      return 'Miếng';
    case 'VIAL':
      return 'Lọ';
    case 'AMPOULE':
      return 'Ống thuốc';
    case 'TUBE':
      return 'Tuýp';
    case 'SPRAY':
      return 'Lần xịt';
    case 'PATCH':
      return 'Miếng dán';
    case 'BOTTLE':
      return 'Chai';
    case 'DOSE':
      return 'Liều';
    case 'OTHER':
      return 'Khác';
  }
}

/** The written dose, else the counted one, such as "2,5 ml". */
export function doseText(medicine?: {
  dosage?: string;
  doseQuantity?: number;
  doseUnit?: MedicineUnit;
}) {
  const written = medicine?.dosage?.trim();
  if (written) return written;
  if (medicine?.doseQuantity == null || !medicine.doseUnit) return undefined;
  if (medicine.doseUnit === 'OTHER') return undefined;
  const quantity = String(medicine.doseQuantity).replace('.', ',');
  return `${quantity} ${medicineUnitLabel(medicine.doseUnit).toLocaleLowerCase(
    'vi-VN',
  )}`;
}
