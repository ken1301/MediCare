import {
  activeMedications,
  ageLabel,
  growthNote,
  meaningfulText,
  medicationLine,
  vaccinationNote,
  vaccinationSummary,
} from '../src/screens/healthOverview';

describe('health overview helpers', () => {
  it('treats "none" answers as no allergy', () => {
    expect(meaningfulText('Khong co')).toBeUndefined();
    expect(meaningfulText(' Không có. ')).toBeUndefined();
    expect(meaningfulText('')).toBeUndefined();
    expect(meaningfulText('Amoxicillin, tôm')).toBe('Amoxicillin, tôm');
  });

  it('shows months for toddlers and years after that', () => {
    const now = new Date(2026, 11, 7);
    expect(ageLabel('2022-03-10', now)).toBe('4 tuổi');
    expect(ageLabel('2025-12-08', now)).toBe('11 tháng');
    expect(ageLabel(undefined, now)).toBeUndefined();
  });

  it('lists only running medications with the parts that exist', () => {
    const meds = activeMedications(
      [
        {
          id: 1,
          healthProfileId: 7,
          medicineName: 'Siro ho',
          dosage: '5ml',
          frequency: 'TWICE_DAILY',
          notes: 'Sau ăn',
          endDate: '2026-12-12',
          status: 'ACTIVE',
        },
        { id: 2, healthProfileId: 7, medicineName: 'Cũ', status: 'COMPLETED' },
      ],
      '2026-12-12',
    );
    expect(meds.map(med => med.medicineName)).toEqual(['Siro ho']);
    expect(medicationLine(meds[0])).toBe(
      '5ml · 2 lần/ngày · Sau ăn · Đến 12/12',
    );
  });

  it('leaves out courses whose last day has passed', () => {
    const course = (id: number, endDate?: string) => ({
      id,
      healthProfileId: 7,
      medicineName: `Thuốc ${id}`,
      status: 'ACTIVE',
      endDate,
    });
    const meds = activeMedications(
      [course(1, '2026-12-11'), course(2, '2026-12-12'), course(3)],
      '2026-12-12',
    );
    expect(meds.map(med => med.id)).toEqual([2, 3]);
  });

  it('counts given doses and flags the ones coming up', () => {
    const summary = vaccinationSummary(
      [
        {
          id: 1,
          healthProfileId: 7,
          vaccineName: 'Sởi',
          totalDoses: 2,
          doses: [
            { id: 1, doseNumber: 1, status: 'COMPLETED' },
            {
              id: 2,
              doseNumber: 2,
              status: 'PENDING',
              scheduledDate: '2026-12-20',
            },
          ],
        },
        {
          id: 2,
          healthProfileId: 7,
          vaccineName: 'Cúm',
          doses: [
            {
              id: 3,
              doseNumber: 1,
              status: 'PENDING',
              scheduledDate: '2026-12-01',
            },
          ],
        },
      ],
      '2026-12-07',
    );
    expect(summary).toEqual({ done: 1, total: 3, dueSoon: 1, overdue: 1 });
    expect(vaccinationNote(summary)).toBe('1 mũi quá hạn');
    expect(vaccinationNote({ ...summary, overdue: 0 })).toBe(
      '1 mũi sắp đến hạn',
    );
  });

  it('only mentions WHO when percentiles back it up', () => {
    const base = {
      id: 1,
      recordDate: '2026-11-30',
      weightKg: 16,
      heightCm: 104,
    };
    expect(growthNote(undefined)).toBe('Chưa có số đo');
    expect(growthNote(base)).toBe('Đo ngày 30/11');
    expect(
      growthNote({ ...base, weightPercentile: 50, heightPercentile: 60 }),
    ).toBe('Trong ngưỡng chuẩn WHO');
    expect(growthNote({ ...base, isAnomalous: true })).toBe(
      'Cần theo dõi thêm',
    );
  });
});

describe('community tags', () => {
  it('splits raw tag text into unique chips', () => {
    const { splitTags } = require('../src/screens/CommunityScreen');
    expect(splitTags('tiem-chung,vac-xin, tiem-chung')).toEqual([
      'tiem-chung',
      'vac-xin',
    ]);
    expect(splitTags('#sot #ho')).toEqual(['sot', 'ho']);
    expect(splitTags(undefined)).toEqual([]);
  });
});
