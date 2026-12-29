import {
  parseFollowUp,
  parsePrescriptionDate,
} from '../src/screens/followUpParse';

const today = '2026-12-29';

it.each([
  ['Tái khám sau 5 ngày', '2027-01-03', 'today'],
  [
    'Ngày 24 tháng 12 năm 2026\nTái khám sau 1 tuần',
    '2026-12-31',
    'prescription_date',
  ],
  ['Hẹn khám lại ngày 05/01/2027', '2027-01-05', 'explicit'],
  ['TAI KHAM NGAY 5/1/2027', '2027-01-05', 'explicit'],
  ['Ngày tái khám: 05-01-2027', '2027-01-05', 'explicit'],
  ['Tái khám ngày 5 tháng 1 năm 2027', '2027-01-05', 'explicit'],
  ['Tái khám sau 1 tháng', '2027-01-29', 'today'],
  ['Ngày 30/11/2026\nTái khám sau 3 tháng', '2027-02-28', 'prescription_date'],
  ['Lời dặn:\nTái khám sau\n5 ngày', '2027-01-03', 'today'],
  ['Tái khám sau 5 ngày. Nếu sốt cao đến viện ngay', '2027-01-03', 'today'],
  ['Tái khám sau 5 ngày hoặc khi sốt cao', '2027-01-03', 'today'],
])('reads the date of %j', (text, date, basis) => {
  expect(parseFollowUp(text, today)).toMatchObject({ date, basis });
});

it.each([
  'Tái khám nếu sốt cao',
  'Tái khám sau 5 ngày nếu không đỡ',
  'Tái khám ngày 20/12/2026',
  'Tái khám ngày 32/01/2027',
  'Tái khám ngày 29/02/2027',
  'Tái khám ngày 5 tháng 1',
  'Tái khám sau 5-7 ngày',
  'Tái khám sau khi uống hết 10 ngày thuốc',
])('keeps only the sentence of %j', text => {
  expect(parseFollowUp(text, today)).toEqual({ source: text });
});

it('does not take the signature date for the follow-up date', () => {
  expect(
    parseFollowUp(
      'Tái khám nếu sốt cao\nNgày 29 tháng 12 năm 2026\nBác sĩ',
      today,
    ),
  ).toEqual({ source: 'Tái khám nếu sốt cao' });
});

it('quotes only the follow-up sentence', () => {
  expect(
    parseFollowUp(
      '1. Hapacol 250mg\nUống nhiều nước. Tái khám sau 5 ngày. Mang theo đơn.',
      today,
    )?.source,
  ).toBe('Tái khám sau 5 ngày');
});

it.each(['1. Hapacol 250mg\nNgày uống 2 lần', 'Không cần tái khám', ''])(
  'finds no follow-up in %j',
  text => {
    expect(parseFollowUp(text, today)).toBeUndefined();
  },
);

it.each([
  ['Ngày 24/12/2026', '2026-12-24'],
  ['Hà Nội, ngày 24 tháng 12 năm 2026', '2026-12-24'],
  ['Ngày sinh: 24/12/2026', undefined],
  ['Tái khám ngày 29/12/2026', undefined],
  ['Ngày 05/01/2027', undefined],
  ['Ngày 01/10/2026', undefined],
  ['Thẻ BHYT từ ngày 01/12/2026', undefined],
  ['1. Hapacol 250mg', undefined],
])('reads the prescription date of %j', (text, date) => {
  expect(parsePrescriptionDate(text, today)).toBe(date);
});

it.each([
  ['Nếu sốt cao không giảm\ntái khám sau 2 ngày', 'Nếu sốt cao không giảm'],
  ['Tái khám sau 2 ngày\nnếu còn sốt', 'nếu còn sốt'],
  ['Tái khám khi sốt cao, sau 2 ngày không đỡ', 'khi sốt cao'],
  ['Tái khám sau 2 ngày khi còn sốt', 'khi còn sốt'],
])('gives a conditional follow-up no date: %j', (text, condition) => {
  const followUp = parseFollowUp(text, '2026-12-29');
  expect(followUp?.date).toBeUndefined();
  expect(followUp?.source).toContain(condition);
});

it.each([
  'Hapacol 250mg, uống khi sốt trên 38.5 độ\nTái khám sau 5 ngày',
  'Tái khám sau 5 ngày\nNếu sốt cao đi khám ngay',
  'Tái khám sau 5 ngày hoặc khi sốt cao',
  'Khi tái khám sau 5 ngày nhớ mang theo đơn',
])('keeps the date when the condition is about something else: %j', text => {
  expect(parseFollowUp(text, '2026-12-29')?.date).toBe('2027-01-03');
});
