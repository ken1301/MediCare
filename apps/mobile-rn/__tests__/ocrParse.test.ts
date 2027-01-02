import {
  draftFromAi,
  draftsFromAi,
  draftSummary,
  isSplitSchedule,
  draftProblem,
  fold,
  parsePrescriptionText,
  parseTimeSlots,
  slotsFor,
  stripPersonalLines,
  toMedicationRequest,
  uncertainFieldsFor,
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

describe('other ways a prescription is written', () => {
  it('reads "1 viên x 2 lần/ngày x 5 ngày" without a verb', () => {
    const [draft] = parsePrescriptionText(`1. Cefuroxim 250mg
1 viên x 2 lần/ngày x 5 ngày, sau ăn`);
    expect(draft).toMatchObject({
      dosage: '1 viên',
      doseQuantity: 1,
      doseUnit: 'TABLET',
      timesPerDay: 2,
      durationDays: 5,
      needsReview: false,
    });
  });

  it('reads "x 3 lần" when the day is left out', () => {
    const [draft] = parsePrescriptionText(`1. Alpha Choay 4,2mg
Uống 2 viên x 3 lần, ngậm dưới lưỡi`);
    expect(draft).toMatchObject({ doseQuantity: 2, timesPerDay: 3 });
  });

  it('turns a gap in hours into a number of doses a day', () => {
    const [draft] = parsePrescriptionText(`1. Ibuprofen 200mg
Uống 1 viên, cách 8 giờ một lần`);
    expect(draft).toMatchObject({
      timesPerDay: 3,
      timeSlots: ['08:00', '13:00', '20:00'],
    });
  });

  it('reads a weekly dose and schedules it weekly', () => {
    const [draft] = parsePrescriptionText(`1. Alendronat 70mg
Uống 1 viên mỗi tuần, sáng chủ nhật, trước ăn 30 phút`);
    expect(draft).toMatchObject({
      weekly: true,
      timesPerDay: 1,
      timeSlots: ['08:00'],
      needsReview: false,
    });
    expect(draftProblem(draft)).toContain('Chọn ngày');
    draft.firstDate = '2026-12-14';
    expect(draftProblem(draft)).toContain('Chủ nhật');
    draft.firstDate = '2026-12-20';
    expect(draftProblem(draft)).toBeNull();
    expect(toMedicationRequest(draft, '2026-12-14').startDate).toBe(
      '2026-12-20',
    );
    expect(toMedicationRequest(draft, '2026-12-13').frequency).toBe('WEEKLY');

    const [short] = parsePrescriptionText(`1. Methotrexat 2,5mg
1 viên x 1 lần/tuần`);
    expect(short).toMatchObject({ weekly: true, timesPerDay: 1 });
  });

  it('reads drops and sprays when the body part is named', () => {
    const [eye, nose] = parsePrescriptionText(`1. Natri clorid 0,9% 10ml
Nhỏ mắt 1 giọt, ngày 4 lần
2. Avamys 27,5mcg
Xịt mũi 2 nhát mỗi bên, ngày 1 lần`);
    expect(eye).toMatchObject({
      dosage: '1 giọt',
      doseUnit: 'DROP',
      timesPerDay: 4,
    });
    expect(nose).toMatchObject({
      dosage: '2 nhát',
      doseQuantity: 2,
      doseUnit: 'SPRAY',
      timesPerDay: 1,
    });
  });

  it.each(['SL: 34 viên', 'Số lượng: 34 viên', '34 viên', 'SL 34 viên.'])(
    'does not take a pack count on its own line for a dose: "%s"',
    pack => {
      const [draft, next] = parsePrescriptionText(
        `1. Ultracet 325mg\n${pack}\nSáng 1 viên, chiều 1 viên, sau ăn\n2. Livalo 2mg\nTối 1 viên`,
      );
      expect(draft).toMatchObject({
        medicineName: 'Ultracet 325mg',
        dosage: '1 viên',
        doseQuantity: 1,
        timesPerDay: 2,
        notes: 'Sáng 1 viên, chiều 1 viên, sau ăn',
      });
      expect(next).toMatchObject({ doseQuantity: 1, timesPerDay: 1 });
    },
  );

  it('ignores a labelled pack count below the instruction', () => {
    const [draft] = parsePrescriptionText(
      '1. Ultracet 325mg\nSáng 2 viên, tối 2 viên\nSL: 40 viên',
    );
    expect(draft).toMatchObject({ doseQuantity: 2, timesPerDay: 2 });
    expect(draft.notes).toBe('Sáng 2 viên, tối 2 viên');
  });

  it('keeps a dose that wrapped onto its own line', () => {
    const [draft] = parsePrescriptionText(
      '1. Ultracet 325mg\nNgày uống 2 lần, mỗi lần\n1 viên',
    );
    expect(draft).toMatchObject({ doseQuantity: 1, timesPerDay: 2 });
  });

  it('keeps a small bare amount below the name in the notes', () => {
    const [draft] = parsePrescriptionText(
      '1. Ultracet 325mg\n2 viên\nNgày uống 2 lần',
    );
    expect(draft.notes).toContain('2 viên');
  });

  it('splits medicines that OCR merged onto one line', () => {
    const drafts = parsePrescriptionText(
      '1. Paracetamol 500mg - Uống 1 viên khi sốt 2. Loratadin 10mg - Uống 1 viên buổi tối',
    );
    expect(drafts.map(draft => draft.medicineName)).toEqual([
      'Paracetamol 500mg',
      'Loratadin 10mg',
    ]);
    expect(drafts[0].asNeeded).toBe(true);
    expect(drafts[1]).toMatchObject({ timesPerDay: 1, timeSlots: ['20:00'] });
  });

  it('separates the instruction from the name after a pack size', () => {
    const [draft] = parsePrescriptionText(
      '1. Azithromycin 250mg  6 viên  Ngày uống 1 lần, mỗi lần 2 viên x 3 ngày',
    );
    expect(draft).toMatchObject({
      medicineName: 'Azithromycin 250mg',
      doseQuantity: 2,
      timesPerDay: 1,
      durationDays: 3,
    });
  });

  it('separates a verbless "1 gói x 2 lần/ngày" from the name', () => {
    const drafts = parsePrescriptionText(
      '1. Cefixim 100mg - 1 gói x 2 lần/ngày x 5 ngày 2. Siro Ích Nhi 100ml - 5ml x 3 lần/ngày',
    );
    expect(drafts.map(draft => draft.medicineName)).toEqual([
      'Cefixim 100mg',
      'Siro Ích Nhi 100ml',
    ]);
    expect(drafts[0]).toMatchObject({ doseUnit: 'SACHET', timesPerDay: 2 });
    expect(drafts[1]).toMatchObject({ doseQuantity: 5, timesPerDay: 3 });
  });

  it('separates an instruction that follows the strength with one space', () => {
    const [draft] = parsePrescriptionText(
      '1. Domperidon 10mg uống 1 viên x 3 lần/ngày trước ăn 15 phút',
    );
    expect(draft).toMatchObject({
      medicineName: 'Domperidon 10mg',
      doseQuantity: 1,
      timesPerDay: 3,
    });
  });

  it('reads a letter O inside a strength as zero', () => {
    const drafts = parsePrescriptionText(
      '1. Amoxicillin 25Omg  20 viên\nNgày uống 2 lần, mỗi lần 1 viên\n2. Vitamin C 1OOmg\nNgày 1 lần, mỗi lần 1 viên',
    );
    expect(drafts.map(draft => draft.medicineName)).toEqual([
      'Amoxicillin 250mg',
      'Vitamin C 100mg',
    ]);
  });

  it('leaves letters O in words alone', () => {
    const [draft] = parsePrescriptionText(
      '1. Oresol 245 10 gói\nPha 1 gói với 200ml nước, uống khi tiêu chảy',
    );
    expect(draft.medicineName).toBe('Oresol 245');
  });

  it('reads "1 viên/lần" as the dose', () => {
    const [draft] = parsePrescriptionText(
      '1. Paracetamol 500mg\n1 viên/lần khi cần, cách nhau ít nhất 4 giờ',
    );
    expect(draft).toMatchObject({
      doseQuantity: 1,
      doseUnit: 'TABLET',
      asNeeded: true,
    });
  });

  it('does not split a line on a number inside the instruction', () => {
    const drafts = parsePrescriptionText(`1. Vitamin C 500mg
Uống 1 viên mỗi ngày, uống 2. lần nếu mệt`);
    expect(drafts).toHaveLength(1);
  });

  it('does not send the clinic name to AI either', () => {
    const sent = stripPersonalLines(PRESCRIPTION);
    expect(sent).not.toContain('PHÒNG KHÁM');
    expect(
      stripPersonalLines('Bệnh viện Nhi Đồng 1\n1. Amoxicillin 250mg'),
    ).toBe('1. Amoxicillin 250mg');
  });
});

describe('fields the parser is unsure about', () => {
  it('marks an unknown short name and a missing duration', () => {
    const [draft] = parsePrescriptionText(
      '1. Abc\nNgày uống 2 lần, mỗi lần 1 viên',
    );
    expect(draft.uncertainFields).toEqual(['name', 'duration']);
  });

  it('marks nothing on a complete prescription for a listed medicine', () => {
    const [draft] = parsePrescriptionText(
      '1. Amoxicillin 250mg\nNgày uống 2 lần, mỗi lần 1 viên, dùng 5 ngày',
    );
    expect(draft.uncertainFields).toEqual([]);
  });

  it('marks a missing dose and an unread frequency', () => {
    const [draft] = parsePrescriptionText('1. Vitamin D3 400IU\nNhỏ giọt');
    expect(draft.uncertainFields).toEqual(
      expect.arrayContaining(['dose', 'timesPerDay']),
    );
  });

  it('does not ask for a duration on an as-needed medicine', () => {
    const [draft] = parsePrescriptionText(
      '1. Paracetamol 250mg\nUống 1 gói khi sốt',
    );
    expect(draft.uncertainFields).not.toContain('duration');
  });

  it('uses the catalog match for AI results too', () => {
    const draft = draftFromAi({
      medicineName: 'Thuốc lạ XYZ',
      dosage: '1 viên',
      frequency: 'TWICE_DAILY',
      timesPerDay: 2,
      durationDays: 5,
    } as never);
    expect(draft.uncertainFields).toContain('name');
  });

  it('trusts a dose the AI read as text', () => {
    const draft = draftFromAi({
      medicineName: 'Amoxicillin 250mg',
      dosage: '1 viên',
      frequency: 'TWICE_DAILY',
      timesPerDay: 2,
      durationDays: 5,
    } as never);
    expect(draft.uncertainFields).toEqual([]);
  });

  it('marks a dose the AI wrote as a whole instruction', () => {
    const draft = draftFromAi({
      medicineName: 'Amoxicillin 250mg',
      dosage: '2 lần/ngày, mỗi lần 1 viên',
      frequency: 'TWICE_DAILY',
      timesPerDay: 2,
      durationDays: 5,
    } as never);
    expect(draft.uncertainFields).toEqual(['dose']);
  });

  const aiDraft = (dosage: string) =>
    draftFromAi({
      medicineName: 'Amoxicillin 250mg',
      dosage,
      frequency: 'TWICE_DAILY',
      frequencySource: '2 lần/ngày',
      timesPerDay: 2,
      durationDays: 5,
    } as never);

  it.each([
    ['mỗi lần 1 viên', '1 viên', 1, 'TABLET'],
    ['Uống 1 gói', '1 gói', 1, 'SACHET'],
    ['1 viên/lần', '1 viên', 1, 'TABLET'],
    ['5ml mỗi lần', '5ml', 5, 'ML'],
    ['mỗi lần 2,5 ml', '2,5 ml', 2.5, 'ML'],
    ['mỗi lần 1/2 viên', '1/2 viên', 0.5, 'TABLET'],
  ])('reads the one amount in "%s"', (text, dosage, quantity, unit) => {
    const draft = aiDraft(text);
    expect(draft).toMatchObject({
      dosage,
      doseQuantity: quantity,
      doseUnit: unit,
      uncertainFields: [],
      notes: 'Theo toa: 2 lần/ngày',
    });
  });

  it.each([
    ['mỗi lần 1 gói, sau ăn', '1 gói', 1],
    ['Uống 1 viên nang trước ăn sáng', '1 viên nang', 1],
    ['Pha 1 gói với 200ml nước, uống khi tiêu chảy', '1 gói', 1],
    ['1 viên trước ăn 15 phút', '1 viên', 1],
  ])('keeps the rest of "%s" in the notes', (text, dosage, quantity) => {
    const draft = aiDraft(text);
    expect(draft).toMatchObject({
      dosage,
      doseQuantity: quantity,
      uncertainFields: [],
      notes: `Theo toa: 2 lần/ngày\nCách dùng: ${text}`,
    });
  });

  // A wrong dose is worse than one more look at the paper.
  it.each([
    '1-2 viên',
    'mỗi lần 1 đến 2 viên',
    'sáng 1 viên, tối 2 viên',
    '1 1/2 viên',
    'mỗi lần 1 viên, tối đa 4 viên',
    'tối đa 4 viên',
    'Xịt mũi 2 nhát mỗi bên',
    '1 viên 500mg',
    'Uống 2 viên x 3 lần, ngậm dưới lưỡi',
    'theo chỉ dẫn',
  ])('still asks to check "%s"', text => {
    const draft = aiDraft(text);
    expect(draft.dosage).toBe(text);
    expect(draft.doseQuantity).toBeUndefined();
    expect(draft.uncertainFields).toEqual(['dose']);
  });

  it('keeps "1 viên rưỡi" as written, never as one tablet', () => {
    const draft = aiDraft('1 viên rưỡi');
    expect(draft.dosage).toBe('1 viên rưỡi');
    expect(draft.doseQuantity).toBeUndefined();
  });

  it.each([
    ['buổi tối', '1 viên', 1, ['20:00']],
    ['Sáng 5ml, chiều 5ml, tối 5ml', '5ml', 3, ['08:00', '17:00', '20:00']],
    ['sáng, chiều', '1 viên', 2, ['08:00', '17:00']],
    ['1 lần/ngày', 'Uống 1 viên buổi tối', 1, ['20:00']],
    ['3 lần/ngày', '1 viên', 3, ['08:00', '13:00', '20:00']],
    ['2 lần/ngày, trước ăn sáng', '1 viên', 2, ['08:00', '20:00']],
    ['1 lần/ngày, tối đa 4 viên', '1 viên', 1, ['08:00']],
    ['1 lần/ngày, không uống buổi tối', '1 viên', 1, ['08:00']],
  ])(
    'reminds at the time of day in "%s"',
    (frequencySource, dosage, timesPerDay, slots) => {
      const draft = draftFromAi({
        medicineName: 'Loratadin 10mg',
        dosage,
        frequency: 'CUSTOM',
        frequencySource,
        timesPerDay,
        frequencyRequiresReview: false,
      } as never);
      expect(draft.timeSlots).toEqual(slots);
    },
  );

  it('does not take "tối đa" for the evening on the device either', () => {
    const [draft] = parsePrescriptionText(
      '1. Loratadin 10mg\nNgày uống 1 lần, mỗi lần 1 viên, tối đa 4 viên',
    );
    expect(draft.timeSlots).toEqual(['08:00']);
  });

  const aiPartsDraft = (dosage: string, timesPerDay?: number) =>
    draftFromAi({
      medicineName: 'Amoxicillin 250mg',
      dosage,
      frequency: 'CUSTOM',
      frequencySource: 'theo buổi',
      timesPerDay,
      frequencyRequiresReview: timesPerDay === undefined,
      durationDays: 5,
    } as never);

  it.each([
    ['5ml buổi sáng, 5ml buổi chiều, 5ml buổi tối', 3, '5ml', 5, 'ML'],
    ['Sáng 1 viên, tối 1 viên', 2, '1 viên', 1, 'TABLET'],
    ['sáng 1/2 viên và tối 1/2 viên', 2, '1/2 viên', 0.5, 'TABLET'],
    ['Sáng 2,5 ml, tối 2,5ml sau ăn', 2, '2,5 ml', 2.5, 'ML'],
  ])(
    'reads one dose when every part of the day is the same: "%s"',
    (text, times, dosage, quantity, unit) => {
      const draft = aiPartsDraft(text, times);
      expect(draft).toMatchObject({
        dosage,
        doseQuantity: quantity,
        doseUnit: unit,
        uncertainFields: [],
      });
      expect(draft.notes).toContain(`Cách dùng: ${text}`);
    },
  );

  it.each([
    ['Sáng 1 viên, tối 2 viên', 2],
    ['Sáng 1 viên, tối 1 gói', 2],
    ['5ml buổi sáng, 5ml buổi tối', 3],
    ['Sáng, tối uống 1 viên, 1 viên', 2],
    ['Sáng 1 viên, tối 1 viên rưỡi', 2],
    ['Sáng 5ml, sáng 5ml', 2],
  ])('still asks to check the AI dose "%s"', (text, times) => {
    const draft = aiPartsDraft(text, times);
    expect(draft.dosage).toBe(text);
    expect(draft.doseQuantity).toBeUndefined();
    expect(draft.uncertainFields).toEqual(['dose']);
  });

  it.each([
    ['Sáng 1 viên, tối nửa viên', 'Sáng 1 viên, tối nửa viên'],
    ['Sáng 1 viên, 2 viên tối', 'Sáng 1 viên, 2 viên tối'],
    [
      'Ngày uống 2 lần, sáng 1 viên, trưa 1 viên, tối 2 viên',
      'sáng 1 viên, trưa 1 viên, tối 2 viên',
    ],
    ['Sáng 1 viên, tối 2 viên, tối đa 4 viên', 'Sáng 1 viên, tối 2 viên'],
  ])(
    'never takes the first dose for the whole day on the device: "%s"',
    (text, dosage) => {
      const [draft] = parsePrescriptionText(
        `1. Amoxicillin 250mg\n${text}, dùng 5 ngày`,
      );
      expect(draft.dosage).toBe(dosage);
      expect(draft.doseQuantity).toBeUndefined();
      expect(draft.timesPerDay).toBe(2);
      expect(draft.uncertainFields).toEqual(['dose']);
    },
  );

  it.each([
    ['Sáng 5ml, chiều 5ml, tối 5ml', '5ml'],
    ['Sáng, tối mỗi lần 1 viên, tối đa 4 viên', '1 viên'],
    ['Sáng, tối mỗi lần 1 gói pha 50ml nước', '1 gói'],
    ['Sáng, tối mỗi lần 1 viên, trước ăn nửa giờ', '1 viên'],
  ])('still trusts one clear device dose: "%s"', (text, dosage) => {
    const [draft] = parsePrescriptionText(
      `1. Amoxicillin 250mg\n${text}, dùng 5 ngày`,
    );
    expect(draft.dosage).toBe(dosage);
    expect(draft.uncertainFields).toEqual([]);
  });

  it('keeps "1 viên rưỡi" whole on the device, never as one tablet', () => {
    const [draft] = parsePrescriptionText(
      '1. Amoxicillin 250mg\nNgày uống 2 lần, mỗi lần 1 viên rưỡi, dùng 5 ngày',
    );
    expect(draft.dosage).toBe('1 viên rưỡi');
    expect(draft.doseQuantity).toBeUndefined();
  });

  const schedules = (drafts: ReturnType<typeof draftsFromAi>) =>
    drafts.map(draft => [
      draft.dosage,
      draft.doseQuantity,
      draft.timesPerDay,
      draft.timeSlots.join(' '),
    ]);

  it.each([
    [
      'Sáng 1 viên, tối 2 viên',
      [
        ['1 viên', 1, 1, '08:00'],
        ['2 viên', 2, 1, '20:00'],
      ],
    ],
    [
      'Ngày uống 2 lần, sáng uống 2 viên, chiều uống 1/2 viên',
      [
        ['2 viên', 2, 1, '08:00'],
        ['1/2 viên', 0.5, 1, '17:00'],
      ],
    ],
    [
      'Uống 1 viên sáng, 2 viên tối',
      [
        ['1 viên', 1, 1, '08:00'],
        ['2 viên', 2, 1, '20:00'],
      ],
    ],
    [
      'Tối 10ml, sáng 5ml, trưa 5ml',
      [
        ['5ml', 5, 2, '08:00 12:00'],
        ['10ml', 10, 1, '20:00'],
      ],
    ],
  ])('splits different doses into schedules: "%s"', (text, expected) => {
    const drafts = parsePrescriptionText(
      `1. Amoxicillin 250mg\n${text}, dùng 5 ngày\n2. Loratadin 10mg\nNgày uống 1 lần, mỗi lần 1 viên, dùng 5 ngày`,
    );
    const split = drafts.slice(0, -1);
    expect(schedules(split)).toEqual(expected);
    for (const draft of split) {
      expect(draft).toMatchObject({
        medicineName: 'Amoxicillin 250mg',
        durationDays: 5,
        splitInto: 2,
        needsReview: false,
        uncertainFields: [],
      });
      expect(draft.notes).toContain(text);
      expect(draftProblem(draft)).toBeNull();
    }
    expect(drafts[drafts.length - 1].splitInto).toBeUndefined();
  });

  const aiItem = (values: object) =>
    ({
      medicineName: 'Amoxicillin 250mg',
      frequency: 'CUSTOM',
      frequencyRequiresReview: true,
      durationDays: 5,
      ...values,
    } as never);

  it('splits different doses the AI read, wherever it wrote them', () => {
    const expected = [
      ['1 viên', 1, 1, '08:00'],
      ['2 viên', 2, 1, '20:00'],
    ];
    const inDose = draftsFromAi(
      aiItem({
        dosage: 'Sáng 1 viên, tối 2 viên',
        frequency: 'TWICE_DAILY',
        frequencySource: '2 lần/ngày',
        timesPerDay: 2,
        frequencyRequiresReview: false,
      }),
    );
    expect(schedules(inDose)).toEqual(expected);
    expect(inDose[0].notes).toContain('Cách dùng: Sáng 1 viên, tối 2 viên');
    const inFrequency = draftsFromAi(
      aiItem({ dosage: '1 viên', frequencySource: 'Sáng 1 viên, tối 2 viên' }),
    );
    expect(schedules(inFrequency)).toEqual(expected);
    expect(inFrequency.every(draft => !draft.needsReview)).toBe(true);
  });

  it.each([
    { dosage: 'Sáng 1 viên, tối 2 viên', timesPerDay: 3 },
    { dosage: 'Sáng 1 viên, tối 2 viên khi đau', frequency: 'AS_NEEDED' },
    { dosage: 'Sáng 1 viên, tối 2 viên', frequency: 'WEEKLY' },
    { dosage: 'Sáng 1-2 viên, tối 3 viên', timesPerDay: 2 },
    { dosage: 'Sáng 250mg, tối 500mg', timesPerDay: 2 },
    { dosage: 'Sáng 1 viên, tối 2 viên, sau đó tối 1 viên', timesPerDay: 2 },
    { dosage: '3 ngày đầu sáng 1 viên, tối 2 viên', timesPerDay: 2 },
    { dosage: 'Cách ngày, sáng 1 viên, tối 2 viên', timesPerDay: 2 },
  ])('does not split what is not certain: %j', values => {
    const drafts = draftsFromAi(aiItem(values));
    expect(drafts).toHaveLength(1);
    expect(drafts[0].splitInto).toBeUndefined();
  });

  it('keeps one schedule when every dose is the same', () => {
    expect(
      parsePrescriptionText(
        '1. Amoxicillin 250mg\nSáng 5ml, tối 5ml, dùng 5 ngày',
      ),
    ).toHaveLength(1);
  });

  it('shows the time on a split card, since the name is the same', () => {
    const [morning, evening] = parsePrescriptionText(
      '1. Amoxicillin 250mg\nSáng 1 viên, tối 2 viên, dùng 5 ngày',
    );
    expect(draftSummary(morning)).toBe('1 viên · 1 lần/ngày (08:00) · 5 ngày');
    expect(draftSummary(evening)).toBe('2 viên · 1 lần/ngày (20:00) · 5 ngày');
  });

  it('knows split schedules from a medicine really written twice', () => {
    const text = '1. Amoxicillin 250mg\nSáng 1 viên, tối 2 viên, dùng 5 ngày';
    const split = parsePrescriptionText(text);
    expect(split.map((_, i) => isSplitSchedule(split, i))).toEqual([
      true,
      true,
    ]);
    const twice = [...split, { ...split[0], splitInto: undefined }];
    expect(isSplitSchedule(twice, 0)).toBe(false);
    expect(isSplitSchedule([...split, ...split], 0)).toBe(false);
    expect(isSplitSchedule([split[0]], 0)).toBe(false);
    expect(
      isSplitSchedule([split[0], { ...split[1], medicineName: 'Khác' }], 0),
    ).toBe(false);
  });

  it('trusts a half tablet or a volume the AI read', () => {
    for (const dosage of ['1/2 viên', '5 ml', '1 viên nang']) {
      const draft = draftFromAi({
        medicineName: 'Amoxicillin 250mg',
        dosage,
        frequency: 'TWICE_DAILY',
        timesPerDay: 2,
        durationDays: 5,
      } as never);
      expect(draft.uncertainFields).toEqual([]);
    }
  });

  it('reads a long listed name as certain', () => {
    expect(
      uncertainFieldsFor(
        {
          medicineName: 'Amoxicillin',
          dosage: '1 viên',
          doseQuantity: 1,
          timesPerDay: 2,
          asNeeded: false,
          timeSlots: [],
          durationDays: 5,
          notes: '',
          needsReview: false,
        },
        true,
      ),
    ).toEqual([]);
  });
});

it('reads an as-needed dose when OCR doubles a letter of "sốt"', () => {
  const [draft] = parsePrescriptionText(
    '1. Paracetamol 250mg 10 gói\n   Uông 1 gói khi sốột trên 38,5 độ',
  );
  expect(draft.asNeeded).toBe(true);
  expect(draft.needsReview).toBe(false);
});

describe('item numbers that lost their dot', () => {
  const names = (text: string) =>
    parsePrescriptionText(text).map(draft => draft.medicineName);

  it('reads every medicine when no number has a dot', () => {
    const drafts = parsePrescriptionText(
      [
        '1 Ezetrol 10mg  225 viên',
        'Uống 3 viên x 3 lần/ngày, khi no',
        '2 Lipanthyl 200mg  75 viên',
        'Ngày uống 3 lần, mỗi lần 1 viên, khi no',
      ].join('\n'),
    );
    expect(drafts).toMatchObject([
      { medicineName: 'Ezetrol 10mg', doseQuantity: 3, timesPerDay: 3 },
      { medicineName: 'Lipanthyl 200mg', doseQuantity: 1, timesPerDay: 3 },
    ]);
  });

  it('does not hide a medicine inside the one before it', () => {
    const drafts = parsePrescriptionText(
      [
        '1. Jardiance 25mg  92 viên',
        'Ngày uống 2 lần, mỗi lần 2 viên',
        '2 Galvus 50mg  92 viên',
        'Ngày uống 4 lần, mỗi lần 1 viên',
      ].join('\n'),
    );
    expect(drafts).toMatchObject([
      { medicineName: 'Jardiance 25mg', doseQuantity: 2, timesPerDay: 2 },
      { medicineName: 'Galvus 50mg', doseQuantity: 1, timesPerDay: 4 },
    ]);
    expect(drafts[0].notes).not.toContain('Galvus');
  });

  it('reads a number stuck to the name', () => {
    expect(names('1Zoloft 50mg  90 viên\nNgày uống 1 lần')).toEqual([
      'Zoloft 50mg',
    ]);
  });

  it('goes on after an item whose line could not be read', () => {
    expect(
      names('1. Pariet 20mg\nNgày 1 lần\n3 Flagyl 250mg\nNgày 2 lần'),
    ).toEqual(['Pariet 20mg', 'Flagyl 250mg']);
  });

  it('keeps medicines without any number beside a numbered one', () => {
    expect(
      names('1 Aldactone 25mg\nNgày 1 lần\nStilnox 10mg\nNgày 1 lần'),
    ).toEqual(['Aldactone 25mg', 'Stilnox 10mg']);
  });

  it.each([
    '2 viên Paracetamol 500mg khi sốt',
    '2 ống 5ml mỗi ngày',
    '2 lần mỗi ngày, mỗi lần 5ml',
    '2g hòa với 100ml nước',
    '30 phút sau ăn uống 5ml',
  ])('does not take the amount in "%s" for an item number', line => {
    expect(names(`1. Augmentin 625mg\n${line}`)).toEqual(['Augmentin 625mg']);
  });
});
