import type {
  MedicationCreateRequest,
  MedicationFrequency,
  MedicineUnit,
} from '../api/medication';
import type { ParsedMedication } from '../api/ocr';
import { todayLocalIsoDate } from './localCalendarDate';

export const OCR_FREQUENCIES: { value: MedicationFrequency; label: string }[] =
  [
    { value: 'ONCE_DAILY', label: 'Mỗi ngày 1 lần' },
    { value: 'TWICE_DAILY', label: 'Mỗi ngày 2 lần' },
    { value: 'THREE_TIMES_DAILY', label: 'Mỗi ngày 3 lần' },
    { value: 'DAILY', label: 'Hằng ngày' },
    { value: 'EVERY_OTHER_DAY', label: 'Cách ngày' },
    { value: 'WEEKLY', label: 'Hằng tuần' },
    { value: 'AS_NEEDED', label: 'Khi cần' },
  ];

export type OcrMedicationDraft = ParsedMedication & {
  startDate: string;
  timeSlots: string[];
  durationInput: string;
  doseQuantityInput: string;
  doseUnit?: MedicineUnit;
  confirmed: boolean;
};

export function createOcrDraft(item: ParsedMedication): OcrMedicationDraft {
  return {
    ...item,
    startDate: todayLocalIsoDate(),
    timeSlots: [],
    durationInput:
      item.durationDays && item.durationDays > 0
        ? String(item.durationDays)
        : '',
    doseQuantityInput: '',
    confirmed: false,
  };
}

export function inclusiveEndDate(start: string, duration: number): string {
  const date = new Date(`${start}T00:00:00Z`);
  date.setUTCDate(date.getUTCDate() + duration - 1);
  return date.toISOString().slice(0, 10);
}

export function buildOcrMedicationRequest(
  draft: OcrMedicationDraft,
): MedicationCreateRequest {
  const medicineName = draft.medicineName.trim();
  if (!medicineName || medicineName.length > 200)
    throw new Error('Tên thuốc phải có từ 1 đến 200 ký tự.');
  if (!OCR_FREQUENCIES.some(item => item.value === draft.frequency))
    throw new Error('Hãy chọn tần suất uống thuốc.');
  if (draft.frequencyRequiresReview)
    throw new Error('Hãy chọn lại tần suất cần xác minh.');
  const frequency = draft.frequency as MedicationFrequency;
  const start = new Date(`${draft.startDate}T00:00:00Z`);
  if (
    !/^\d{4}-\d{2}-\d{2}$/.test(draft.startDate) ||
    !Number.isFinite(start.getTime()) ||
    start.toISOString().slice(0, 10) !== draft.startDate
  ) {
    throw new Error('Ngày bắt đầu không hợp lệ.');
  }
  const timeSlots =
    frequency === 'AS_NEEDED' ? [] : [...draft.timeSlots].sort();
  if (frequency !== 'AS_NEEDED' && timeSlots.length === 0)
    throw new Error('Hãy chọn ít nhất một giờ uống.');
  if (
    timeSlots.length > 24 ||
    timeSlots.some(time => !/^([01]\d|2[0-3]):[0-5]\d$/.test(time))
  )
    throw new Error('Giờ uống phải có định dạng HH:mm, tối đa 24 giờ.');
  if (new Set(timeSlots).size !== timeSlots.length)
    throw new Error('Giờ uống không được trùng nhau.');
  const fixedCounts: Partial<Record<MedicationFrequency, number>> = {
    ONCE_DAILY: 1,
    TWICE_DAILY: 2,
    THREE_TIMES_DAILY: 3,
  };
  const fixedCount = fixedCounts[frequency];
  if (fixedCount && timeSlots.length !== fixedCount)
    throw new Error(`Tần suất đã chọn cần đúng ${fixedCount} giờ uống.`);
  const days = draft.durationInput.trim();
  if (days && (!/^\d+$/.test(days) || Number(days) < 1 || Number(days) > 36500))
    throw new Error('Số ngày dùng phải là số nguyên từ 1 đến 36500.');
  const dose = draft.doseQuantityInput.trim().replace(',', '.');
  if (Boolean(dose) !== Boolean(draft.doseUnit))
    throw new Error('Liều mỗi lần và đơn vị phải được nhập cùng nhau.');
  if (dose && (!/^\d{1,9}(\.\d{1,3})?$/.test(dose) || Number(dose) < 0.001))
    throw new Error(
      'Liều mỗi lần phải lớn hơn 0 và có tối đa 3 chữ số thập phân.',
    );
  if (!draft.confirmed)
    throw new Error('Hãy xác nhận thông tin thuốc trước khi lưu.');
  const notes = [
    draft.frequencySource ? `Tần suất OCR: ${draft.frequencySource}` : '',
    draft.notes?.trim(),
  ]
    .filter(Boolean)
    .join('\n');
  if ((draft.dosage?.length || 0) > 100 || notes.length > 2000)
    throw new Error('Liều dùng hoặc ghi chú vượt quá độ dài cho phép.');
  return {
    medicineName,
    dosage: draft.dosage?.trim() || undefined,
    frequency,
    timeSlots: timeSlots.length ? timeSlots : undefined,
    timesPerDay: timeSlots.length || undefined,
    startDate: draft.startDate,
    endDate: days ? inclusiveEndDate(draft.startDate, Number(days)) : undefined,
    doseQuantity: dose ? Number(dose) : undefined,
    doseUnit: draft.doseUnit,
    notes: notes || undefined,
  };
}
