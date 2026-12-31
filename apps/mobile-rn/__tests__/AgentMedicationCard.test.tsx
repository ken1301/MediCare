import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import {
  confirmActionDraft,
  getActionDraft,
  type ActionDraft,
} from '../src/api/actionDrafts';
import { ApiError } from '../src/api/http';
import { AgentMedicationCard } from '../src/components/AgentMedicationCard';
import { getColors } from '../src/theme/tokens';

jest.mock('../src/api/actionDrafts', () => ({
  confirmActionDraft: jest.fn(),
  getActionDraft: jest.fn(),
}));

const confirm = jest.mocked(confirmActionDraft);
const reload = jest.mocked(getActionDraft);
const act = ReactTestRenderer.act;
const SAVE = 'Lưu 2 thuốc cho Bé Na';
const TICK =
  'Tôi đã hỏi bác sĩ hoặc dược sĩ về thuốc này: Amoxicillin 500 mg';

const draft = (hash = 'h1'): ActionDraft => ({
  id: 40,
  type: 'MEDICATION_BATCH',
  status: 'PENDING',
  profileId: 7,
  expiresAt: '2027-01-02T00:00:00Z',
  medications: [
    {
      medicineName: 'Amoxicillin 500 mg',
      dosage: '1 viên',
      frequency: 'TWICE_DAILY',
      timesPerDay: 2,
      timeSlots: ['08:00:00', '20:00:00'],
      startDate: '2027-01-02',
      endDate: '2027-01-06',
    },
    {
      medicineName: 'Paracetamol 500 mg',
      doseQuantity: 1,
      doseUnit: 'TABLET',
      frequency: 'AS_NEEDED',
      startDate: '2027-01-03',
    },
  ],
  check: {
    items: [
      {
        index: 0,
        medicineName: 'Amoxicillin 500 mg',
        findings: [
          {
            code: 'ALLERGY_MATCH',
            allergyLabel: 'Penicillin',
            otherMedicines: [],
          },
        ],
      },
      { index: 1, medicineName: 'Paracetamol 500 mg', findings: [] },
    ],
    allergyStatus: 'DECLARED',
    uncheckedActiveMedicines: [],
    checkHash: hash,
  },
  resultIds: [],
});

const onSaved = jest.fn();
const onClosed = jest.fn();
const onEdit = jest.fn();
let root: ReactTestRenderer.ReactTestRenderer;

const render = () =>
  act(async () => {
    root = ReactTestRenderer.create(
      <AgentMedicationCard
        colors={getColors('light')}
        accessToken="t"
        profileId={7}
        familyId={3}
        profileName="Bé Na"
        draft={draft()}
        onSaved={onSaved}
        onClosed={onClosed}
        onEdit={onEdit}
      />,
    );
  });
const find = (label: string) =>
  root.root.findAllByProps({ accessibilityLabel: label })[0];
const press = (label: string) =>
  act(async () => {
    await find(label).props.onPress();
  });
const text = () =>
  root.root
    .findAllByType('Text' as never)
    .map(node => ([] as unknown[]).concat(node.props.children).join(''))
    .join('\n');

beforeEach(() => jest.resetAllMocks());

it('names the person, the start date and every medicine', async () => {
  await render();
  expect(text()).toContain('Lịch thuốc cho Bé Na · chưa lưu');
  expect(text()).toContain('2 thuốc, bắt đầu 02/01/2027');
  expect(text()).toContain('1 viên · 08:00, 20:00 · 5 ngày');
  expect(text()).toContain('1 viên · Khi cần · từ 03/01/2027');
  expect(text()).toContain('Khớp dị ứng đã khai: Penicillin');
});

it('needs the allergy tick before saving', async () => {
  await render();
  expect(find(SAVE).props.disabled).toBe(true);
  await press(TICK);
  const saved = { ...draft(), status: 'CONFIRMED' as const, resultIds: [1, 2] };
  confirm.mockResolvedValue(saved);
  await press(SAVE);
  expect(confirm).toHaveBeenCalledWith(
    't',
    40,
    { acceptedCheckHash: 'h1', acknowledgedAllergyItems: [0] },
    3,
  );
  expect(onSaved).toHaveBeenCalledWith(saved);
});

it('asks again when the check changed', async () => {
  await render();
  await press(TICK);
  confirm.mockRejectedValue(new ApiError('Đã đổi', 409, '/x'));
  reload.mockResolvedValue(draft('h2'));
  await press(SAVE);
  expect(text()).toContain(
    'Kết quả đối chiếu đã thay đổi. Vui lòng xem lại.',
  );
  expect(find(SAVE).props.disabled).toBe(true);
  expect(onSaved).not.toHaveBeenCalled();
});

it('repeats the same save after a lost answer', async () => {
  await render();
  await press(TICK);
  confirm.mockRejectedValueOnce(new Error('network'));
  await press(SAVE);
  expect(text()).toContain('app sẽ không tạo thuốc trùng');
  confirm.mockResolvedValue({ ...draft(), status: 'CONFIRMED' });
  await press(SAVE);
  expect(confirm.mock.calls[1]).toEqual(confirm.mock.calls[0]);
  expect(onSaved).toHaveBeenCalledTimes(1);
});

it('closes when the draft is no longer waiting', async () => {
  await render();
  await press(TICK);
  confirm.mockRejectedValue(new ApiError('Hết hạn', 409, '/x'));
  reload.mockResolvedValue({ ...draft(), status: 'EXPIRED' });
  await press(SAVE);
  expect(onClosed).toHaveBeenCalledTimes(1);
});

it('sends changes back to the scanned prescription', async () => {
  await render();
  await press('Sửa trong đơn');
  expect(onEdit).toHaveBeenCalledTimes(1);
});
