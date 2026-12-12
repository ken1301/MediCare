import {
  draftFromAi,
  draftProblem,
  fold,
  parsePrescriptionText,
  parseTimeSlots,
  slotsFor,
  stripPersonalLines,
  toMedicationRequest,
} from '../src/screens/ocrParse';

const PRESCRIPTION = `PHÒNG KHÁM NHI AN BÌNH
ĐƠN THUỐC
Họ tên: Nguyễn Bé Na      Tuổi: 4
Chẩn đoán: Viêm họng cấp
1. Amoxicillin 250mg          20 viên
   Ngày uống 2 lần, mỗi lần 1 viên, sau ăn
2. Paracetamol 250mg   10 gói
   Uống 1 gói khi sốt trên 38,5 độ, cách nhau 4-6 giờ
3. Siro ho Prospan 100ml     1 chai
   Sáng 5ml, chiều 5ml, tối 5ml
Dùng thuốc trong 5 ngày.
Lời dặn: tái khám nếu sốt cao
uống nhiều nước
Bác sĩ: Trần Minh`;

describe('on-device prescription parser', () => {
  it('splits a numbered prescription into one card per medicine', () => {
    const drafts = parsePrescriptionText(PRESCRIPTION);

    expect(drafts.map(draft => draft.medicineName)).toEqual([
      'Amoxicillin 250mg',
      'Paracetamol 250mg',
      'Siro ho Prospan 100ml',
    ]);

    expect(drafts[0]).toMatchObject({
      dosage: '1 viên',
      doseQuantity: 1,
      doseUnit: 'TABLET',
      timesPerDay: 2,
      timeSlots: ['08:00', '20:00'],
      asNeeded: false,
      durationDays: 5,
      needsReview: false,
    });
    expect(drafts[0].notes).toBe('Ngày uống 2 lần, mỗi lần 1 viên, sau ăn');

    // "khi sốt" means only when needed, so there is no fixed time.
    expect(drafts[1]).toMatchObject({
      dosage: '1 gói',
      doseUnit: 'SACHET',
      asNeeded: true,
      timesPerDay: undefined,
      timeSlots: [],
      needsReview: false,
    });

    // Morning, afternoon and evening become the reminder times.
    expect(drafts[2]).toMatchObject({
      dosage: '5ml',
      doseQuantity: 5,
      doseUnit: 'ML',
      timesPerDay: 3,
      timeSlots: ['08:00', '17:00', '20:00'],
    });
  });

  it('does not attach advice after the footer to the last medicine', () => {
    const drafts = parsePrescriptionText(PRESCRIPTION);
    expect(drafts[2].notes).toBe('Sáng 5ml, chiều 5ml, tối 5ml');
  });

  it('reads text without Vietnamese marks, as OCR often returns it', () => {
    const drafts = parsePrescriptionText(
      'Cefuroxim 125mg\nNgay uong 3 lan moi lan 1 vien x 7 ngay',
    );
    expect(drafts).toHaveLength(1);
    expect(drafts[0]).toMatchObject({
      medicineName: 'Cefuroxim 125mg',
      timesPerDay: 3,
      dosage: '1 vien',
      durationDays: 7,
    });
  });

  it('flags a medicine whose frequency it cannot read', () => {
    const [draft] = parsePrescriptionText('1. Vitamin D3 400IU\nNhỏ giọt');
    expect(draft.timesPerDay).toBeUndefined();
    expect(draft.needsReview).toBe(true);
    expect(draftProblem(draft)).toBe('Chọn số lần dùng mỗi ngày.');
  });

  it('keeps the instruction when everything is on one line', () => {
    const [draft] = parsePrescriptionText(
      'Paracetamol 500mg - uống 1 viên mỗi lần, 3 lần/ngày',
    );
    expect(draft.medicineName).toBe('Paracetamol 500mg');
    expect(draft.timesPerDay).toBe(3);
    expect(draft.dosage).toBe('1 viên');
  });

  it('returns nothing for text that is not a prescription', () => {
    expect(parsePrescriptionText('')).toEqual([]);
    expect(parsePrescriptionText('Họ tên: An\nChẩn đoán: cảm')).toEqual([]);
  });

  it('folds Vietnamese without moving characters', () => {
    const text = 'Ngày uống ĐƯỢC';
    expect(fold(text)).toBe('ngay uong duoc');
    expect(fold(text)).toHaveLength(text.length);
  });

  it('applies a duration written after the last medicine to the whole prescription', () => {
    const drafts = parsePrescriptionText(`1. Smecta 3g
Ngày 3 lần, mỗi lần 1 gói
2. Enterogermina 5ml
Ngày 2 lần, mỗi lần 1 ống
Dùng 3 ngày`);
    expect(drafts.map(draft => draft.durationDays)).toEqual([3, 3]);
  });

  it('keeps a duration that belongs to one medicine on that medicine only', () => {
    const drafts = parsePrescriptionText(`1. Amoxicillin 500mg
Ngày uống 2 lần, mỗi lần 1 viên
Dùng 7 ngày
2. Vitamin C 100mg
Ngày uống 1 lần, mỗi lần 1 viên`);
    expect(drafts.map(draft => draft.durationDays)).toEqual([7, undefined]);
  });

  it('reads the dose of a sachet that is mixed with water first', () => {
    const [draft] = parsePrescriptionText(`1. Oresol 245 10 gói
Pha 1 gói với 200ml nước, uống khi tiêu chảy`);
    expect(draft).toMatchObject({
      dosage: '1 gói',
      doseQuantity: 1,
      doseUnit: 'SACHET',
      asNeeded: true,
    });
  });

  it('removes the patient, the diagnosis and the doctor before AI parsing', () => {
    const sent = stripPersonalLines(PRESCRIPTION);
    expect(sent).not.toContain('Nguyễn Bé Na');
    expect(sent).not.toContain('Viêm họng');
    expect(sent).not.toContain('Trần Minh');
    expect(sent).toContain('Amoxicillin 250mg');
    expect(sent).toContain('Sáng 5ml, chiều 5ml, tối 5ml');
  });
});

describe('reviewed card to medication schedule', () => {
  it('builds the request the backend accepts', () => {
    const [draft] = parsePrescriptionText(PRESCRIPTION);
    expect(toMedicationRequest(draft, '2026-12-07')).toEqual({
      medicineName: 'Amoxicillin 250mg',
      dosage: '1 viên',
      doseQuantity: 1,
      doseUnit: 'TABLET',
      frequency: 'TWICE_DAILY',
      timesPerDay: 2,
      timeSlots: ['08:00', '20:00'],
      startDate: '2026-12-07',
      // Five days including today.
      endDate: '2026-12-11',
      notes: 'Ngày uống 2 lần, mỗi lần 1 viên, sau ăn',
    });
  });

  it('uses DAILY for four doses and sends no times when as needed', () => {
    const [draft] = parsePrescriptionText('1. Thuốc A 10mg\nNgày 4 lần');
    expect(toMedicationRequest(draft, '2026-12-07')).toMatchObject({
      frequency: 'DAILY',
      timesPerDay: 4,
      timeSlots: ['07:00', '11:00', '16:00', '21:00'],
    });
    const asNeeded = toMedicationRequest(
      { ...draft, asNeeded: true },
      '2026-12-07',
    );
    expect(asNeeded.frequency).toBe('AS_NEEDED');
    expect(asNeeded.timesPerDay).toBeUndefined();
    expect(asNeeded.timeSlots).toBeUndefined();
  });

  it('asks for matching times before saving', () => {
    const [draft] = parsePrescriptionText('1. Thuốc A 10mg\nNgày 2 lần');
    expect(draftProblem(draft)).toBeNull();
    expect(draftProblem({ ...draft, timeSlots: ['08:00'] })).toBe(
      'Cần đúng 2 giờ uống.',
    );
    expect(draftProblem({ ...draft, medicineName: ' ' })).toBe(
      'Nhập tên thuốc.',
    );
  });

  it('reads typed reminder times', () => {
    expect(parseTimeSlots('8, 20:30; 7h15 25:00 abc')).toEqual([
      '08:00',
      '20:30',
      '07:15',
    ]);
    expect(slotsFor(undefined)).toEqual([]);
    expect(slotsFor(6)).toHaveLength(4);
  });

  it('turns an AI result into the same editable card', () => {
    const draft = draftFromAi({
      medicineName: ' Amoxicillin ',
      dosage: '1 viên',
      frequency: 'TWICE_DAILY',
      frequencySource: 'ngày 2 lần',
      frequencyRequiresReview: false,
      durationDays: 5,
    });
    expect(draft).toMatchObject({
      medicineName: 'Amoxicillin',
      timesPerDay: 2,
      timeSlots: ['08:00', '20:00'],
      durationDays: 5,
      notes: 'Theo toa: ngày 2 lần',
      needsReview: false,
    });
    expect(
      draftFromAi({
        medicineName: 'X',
        frequency: 'CUSTOM',
        frequencyRequiresReview: true,
      }).needsReview,
    ).toBe(true);
  });
});
