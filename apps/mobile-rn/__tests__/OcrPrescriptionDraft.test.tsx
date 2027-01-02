import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import {
  confirmActionDraft,
  createActionDraft,
  getActionDraft,
  type ActionDraft,
} from '../src/api/actionDrafts';
import { getDoctors, getPatientBookings } from '../src/api/booking';
import { getDrugAllergies } from '../src/api/drugAllergies';
import { getHealthProfileById } from '../src/api/healthProfile';
import { ApiError } from '../src/api/http';
import { createMedication } from '../src/api/medication';
import { prescriptionStore } from '../src/auth/session';
import { OcrScreen } from '../src/screens/OcrScreen';
import { getColors } from '../src/theme/tokens';

jest.mock('../src/auth/session', () => ({ prescriptionStore: jest.fn() }));
jest.mock('../src/api/healthProfile', () => ({
  getHealthProfileById: jest.fn(),
}));
jest.mock('../src/api/medication', () => ({ createMedication: jest.fn() }));
jest.mock('../src/api/ocr', () => ({ parseOcrText: jest.fn() }));
jest.mock('../src/api/drugAllergies', () => ({
  getDrugAllergies: jest.fn(),
  updateDrugAllergies: jest.fn(),
}));
jest.mock('../src/api/actionDrafts', () => ({
  createActionDraft: jest.fn(),
  getActionDraft: jest.fn(),
  confirmActionDraft: jest.fn(),
}));
jest.mock('../src/api/booking', () => ({
  getBookingCapacity: jest.fn(),
  getDoctors: jest.fn(),
  getPatientBookings: jest.fn(),
}));
jest.mock('../src/native/ocrScanner', () => ({
  scanPrescriptionText: jest.fn(),
}));

const TEXT = `Ngày 24 tháng 12 năm 2026
1. Hapacol 250mg   10 gói
Ngày uống 2 lần, mỗi lần 1 gói
2. Prospan 100ml   1 chai
Ngày uống 3 lần, mỗi lần 5 ml
Dùng thuốc trong 5 ngày.
Tái khám sau 60 ngày`;
const CHANGED = 'Kết quả đối chiếu đã thay đổi. Vui lòng xem lại.';
const RETRY = 'Thử đối chiếu lại';
const EDIT_1 = 'Sửa thuốc 1: Hapacol 250mg';
const EDIT_2 = 'Sửa thuốc 2: Prospan 100ml';
const SAVE = 'Lưu 2 thuốc vào lịch';
const SAVED = 'Đã lưu 2 thuốc';

const create = jest.mocked(createActionDraft);
const read = jest.mocked(getActionDraft);
const confirm = jest.mocked(confirmActionDraft);
const events: string[] = [];
let stored: string | null | undefined;

type Renderer = ReactTestRenderer.ReactTestRenderer;

function draft(values: Partial<ActionDraft> = {}, hash = 'h1'): ActionDraft {
  const names = ['Hapacol 250mg', 'Prospan 100ml'];
  return {
    id: 5,
    type: 'MEDICATION_BATCH',
    status: 'PENDING',
    profileId: 7,
    expiresAt: '2026-12-30T00:00:00Z',
    medications: names.map(medicineName => ({
      medicineName,
      frequency: 'DAILY',
      startDate: '2026-12-29',
    })),
    check: {
      items: names.map((medicineName, index) => ({
        index,
        medicineName,
        findings: [],
      })),
      allergyStatus: 'NOT_DECLARED',
      uncheckedActiveMedicines: [],
      checkHash: hash,
    },
    resultIds: [],
    ...values,
  };
}

const conflict = (message: string) => new ApiError(message, 409, '/');

async function render(
  props: Partial<React.ComponentProps<typeof OcrScreen>> = {},
) {
  let renderer!: Renderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(
      <OcrScreen
        accessToken="t"
        colors={getColors('light')}
        userId={1}
        profileId={7}
        familyId={3}
        profileName="Bé Na"
        careAgentEnabled
        onBack={jest.fn()}
        onDone={jest.fn()}
        {...props}
      />,
    );
  });
  return renderer;
}

const find = (renderer: Renderer, accessibilityLabel: string) =>
  renderer.root.findAllByProps({ accessibilityLabel })[0];

async function press(renderer: Renderer, label: string) {
  await ReactTestRenderer.act(async () => {
    find(renderer, label).props.onPress();
  });
}

function textOf(renderer: Renderer) {
  return renderer.root
    .findAllByType('Text' as never)
    .map(node => ([] as unknown[]).concat(node.props.children).join(''))
    .join('\n');
}

async function type(renderer: Renderer, text = TEXT) {
  for (const label of ['Nhập chữ trên đơn', 'Đọc chưa đúng?']) {
    if (find(renderer, label)) await press(renderer, label);
  }
  await write(renderer, 'Nội dung toa thuốc', text);
  await press(renderer, 'Tách danh sách thuốc');
}

async function write(renderer: Renderer, label: string, text: string) {
  await ReactTestRenderer.act(async () => {
    find(renderer, label).props.onChangeText(text);
  });
}

const canSave = (renderer: Renderer) =>
  find(renderer, SAVE)?.props.disabled === false;

beforeEach(() => {
  jest.useFakeTimers();
  jest.setSystemTime(new Date('2026-12-29T03:00:00Z'));
  jest.resetAllMocks();
  events.length = 0;
  stored = undefined;
  jest.mocked(prescriptionStore).mockReturnValue({
    load: async () => stored ?? undefined,
    save: async (value: string | null) => {
      stored = value;
      events.push(
        value ? `store:${JSON.parse(value).draftId ?? 'none'}` : 'store:clear',
      );
    },
  });
  jest.mocked(getHealthProfileById).mockResolvedValue({ id: 7 } as never);
  jest
    .mocked(getDrugAllergies)
    .mockResolvedValue({ status: 'NOT_DECLARED', items: [] });
  const nobody = { content: [], last: true } as never;
  jest.mocked(getDoctors).mockResolvedValue(nobody);
  jest.mocked(getPatientBookings).mockResolvedValue(nobody);
  create.mockResolvedValue(draft());
  confirm.mockResolvedValue(
    draft({ status: 'CONFIRMED', check: null, resultIds: [1, 2] }),
  );
});

afterEach(() => jest.useRealTimers());

it('keeps the old flow and never touches drafts while the feature is off', async () => {
  jest.mocked(createMedication).mockResolvedValue({} as never);
  const renderer = await render({ careAgentEnabled: false });
  await type(renderer);
  await press(renderer, SAVE);
  expect(createMedication).toHaveBeenCalledTimes(2);
  expect(create).not.toHaveBeenCalled();
});

it('checks by itself after reading, without another tap', async () => {
  const renderer = await render();
  await type(renderer);
  expect(create).toHaveBeenCalledTimes(1);
  expect(canSave(renderer)).toBe(true);
  expect(textOf(renderer)).toContain('Đơn của Bé Na');
  expect(textOf(renderer)).toContain('2 thuốc · bắt đầu 29/12/2026');
  expect(textOf(renderer)).toContain('1 gói · 2 lần/ngày · 5 ngày');
  expect(find(renderer, 'Tên thuốc (thuốc 1)')).toBeUndefined();
});

it('waits until every unclear medicine was reviewed', async () => {
  const renderer = await render();
  await type(renderer, '1. Hapacol 250mg\nUống sau ăn');
  expect(create).not.toHaveBeenCalled();
  expect(find(renderer, 'Lưu 1 thuốc vào lịch')).toBeUndefined();
  await press(renderer, 'Đã rà xong 1 thuốc đang mở');
  expect(create).not.toHaveBeenCalled();
  expect(textOf(renderer)).toContain('Chọn số lần dùng mỗi ngày.');
  await press(renderer, 'Thuốc 1: 1 lần mỗi ngày');
  expect(create).not.toHaveBeenCalled();
  await press(renderer, 'Đã rà xong 1 thuốc đang mở');
  expect(create).toHaveBeenCalledTimes(1);
});

it('says why saving is locked when nobody is selected', async () => {
  const renderer = await render({ profileId: null });
  await type(renderer);
  expect(create).not.toHaveBeenCalled();
  expect(canSave(renderer)).toBe(false);
  expect(textOf(renderer)).toContain('Chưa chọn hồ sơ để lưu lịch thuốc.');
});

it('says why a card opened and that the number of days is missing', async () => {
  const renderer = await render();
  await type(renderer, '1. Hapacol 250mg\nNgày uống 2 lần, mỗi lần 1 gói');
  expect(textOf(renderer)).toContain('Cần xem lại: số ngày dùng');
  await press(renderer, 'Đã rà xong 1 thuốc đang mở');
  expect(textOf(renderer)).toContain('1 gói · 2 lần/ngày · chưa rõ số ngày');
});

it('keeps saving locked when the check fails, and retries only on request', async () => {
  create.mockRejectedValueOnce(new TypeError('Network request failed'));
  const renderer = await render();
  await type(renderer);
  expect(create).toHaveBeenCalledTimes(1);
  expect(canSave(renderer)).toBe(false);
  expect(textOf(renderer)).toContain('Chưa đối chiếu được đơn');
  await press(renderer, RETRY);
  expect(create).toHaveBeenCalledTimes(2);
  expect(canSave(renderer)).toBe(true);
});

it('never lets a late result unlock medicines edited meanwhile', async () => {
  let answer!: (value: ActionDraft) => void;
  create.mockReturnValueOnce(new Promise(resolve => (answer = resolve)));
  const renderer = await render();
  await type(renderer);
  expect(canSave(renderer)).toBe(false);
  await press(renderer, EDIT_2);
  await write(renderer, 'Liều mỗi lần (thuốc 2)', '10 ml');
  await press(renderer, 'Xong thuốc 2');
  let second!: (value: ActionDraft) => void;
  create.mockReturnValueOnce(new Promise(resolve => (second = resolve)));
  await ReactTestRenderer.act(async () => answer(draft()));
  expect(canSave(renderer)).toBe(false);
  expect(create.mock.calls[1][2]).toMatchObject({
    replacesDraftId: 5,
    medications: [{}, { dosage: '10 ml' }],
  });
  await ReactTestRenderer.act(async () => second(draft({ id: 6 })));
  expect(canSave(renderer)).toBe(true);
  expect(JSON.parse(stored!).items[1].draft.dosage).toBe('10 ml');
  await press(renderer, SAVE);
  expect(confirm.mock.calls[0][1]).toBe(6);
});

it('ignores a late result about another prescription', async () => {
  let answer!: (cause: unknown) => void;
  const renderer = await render();
  await type(renderer);
  confirm.mockRejectedValueOnce(new TypeError('Network request failed'));
  await press(renderer, SAVE);
  await press(renderer, EDIT_1);
  await write(renderer, 'Liều mỗi lần (thuốc 1)', '2 gói');
  create.mockReturnValueOnce(new Promise((_, reject) => (answer = reject)));
  await press(renderer, 'Xong thuốc 1');
  await type(renderer);
  read.mockResolvedValue(draft({ status: 'CONFIRMED', check: null }));
  create.mockResolvedValue(draft({ id: 9 }));
  await ReactTestRenderer.act(async () => answer(conflict('Đã lưu.')));
  expect(textOf(renderer)).not.toContain('Đã lưu');
  expect(create.mock.calls[2][2]).toMatchObject({ replacesDraftId: undefined });
  expect(canSave(renderer)).toBe(true);
});

it('asks for the allergy tick on the medicine itself', async () => {
  const risky = draft();
  risky.check!.allergyStatus = 'DECLARED';
  risky.check!.items[1].findings = [
    {
      code: 'ALLERGY_MATCH',
      ingredient: 'x',
      allergyLabel: 'Nhóm penicillin',
      otherMedicines: [],
    },
  ];
  create.mockResolvedValue(risky);
  const renderer = await render();
  await type(renderer);
  expect(canSave(renderer)).toBe(false);
  await press(
    renderer,
    'Tôi đã hỏi bác sĩ hoặc dược sĩ về thuốc này: Prospan 100ml',
  );
  expect(canSave(renderer)).toBe(true);
  await press(renderer, SAVE);
  expect(confirm.mock.calls[0][2]).toEqual({
    acceptedCheckHash: 'h1',
    acknowledgedAllergyItems: [1],
  });
});

it('checks a restored prescription whose draft is gone from the server', async () => {
  const first = await render();
  await type(first);
  await ReactTestRenderer.act(async () => first.unmount());
  read.mockRejectedValue(new ApiError('x', 404, '/'));
  const renderer = await render();
  expect(create.mock.calls[1][2]).toMatchObject({ replacesDraftId: undefined });
  expect(canSave(renderer)).toBe(true);
});

it('stores the draft number before saving is offered', async () => {
  let release!: () => void;
  const renderer = await render();
  jest.mocked(prescriptionStore).mock.results.forEach(result => {
    result.value.save = (value: string) => {
      stored = value;
      return new Promise<void>(resolve => (release = resolve));
    };
  });
  await type(renderer);
  expect(JSON.parse(stored!).draftId).toBe(5);
  expect(canSave(renderer)).toBe(false);
  await ReactTestRenderer.act(async () => release());
  expect(canSave(renderer)).toBe(true);
  expect(create).toHaveBeenCalledWith(
    't',
    7,
    {
      type: 'MEDICATION_BATCH',
      replacesDraftId: undefined,
      medications: [
        expect.objectContaining({ medicineName: 'Hapacol 250mg' }),
        expect.objectContaining({ medicineName: 'Prospan 100ml' }),
      ],
    },
    3,
  );
  expect(JSON.parse(stored!)).toMatchObject({
    prescriptionDate: '2026-12-24',
    followUp: { source: 'Tái khám sau 60 ngày', basis: 'prescription_date' },
  });
});

it('saves once even when the button is pressed twice', async () => {
  const renderer = await render();
  await type(renderer);
  await ReactTestRenderer.act(async () => {
    const { onPress } = find(renderer, SAVE).props;
    onPress();
    onPress();
  });
  expect(confirm).toHaveBeenCalledTimes(1);
  expect(confirm).toHaveBeenCalledWith(
    't',
    5,
    { acceptedCheckHash: 'h1', acknowledgedAllergyItems: [] },
    3,
  );
  expect(textOf(renderer)).toContain(SAVED);
  expect(stored).toBeNull();
  // Saving must not start another check of the same medicines.
  expect(create).toHaveBeenCalledTimes(1);
  expect(createMedication).not.toHaveBeenCalled();
});

it('replaces the previous draft after an edit', async () => {
  const renderer = await render();
  await type(renderer);
  await press(renderer, EDIT_1);
  await write(renderer, 'Liều mỗi lần (thuốc 1)', '2 gói');
  expect(create).toHaveBeenCalledTimes(1);
  create.mockResolvedValue(draft({ id: 6 }));
  await press(renderer, 'Xong thuốc 1');
  expect(create.mock.calls[1][2]).toMatchObject({ replacesDraftId: 5 });
});

it('prepares a new draft when the one to replace is gone', async () => {
  const renderer = await render();
  await type(renderer);
  await press(renderer, EDIT_1);
  await write(renderer, 'Liều mỗi lần (thuốc 1)', '2 gói');
  create.mockClear();
  create.mockRejectedValueOnce(
    new ApiError('Không tìm thấy tài nguyên yêu cầu.', 404, '/'),
  );
  await press(renderer, 'Xong thuốc 1');
  expect(create).toHaveBeenCalledTimes(2);
  expect(create.mock.calls[0][2]).toMatchObject({ replacesDraftId: 5 });
  expect(create.mock.calls[1][2]).not.toHaveProperty('replacesDraftId', 5);
  expect(textOf(renderer)).not.toContain('Không tìm thấy tài nguyên');
});

it('keeps the result when a card was opened but not changed', async () => {
  const renderer = await render();
  await type(renderer);
  await press(renderer, EDIT_1);
  expect(find(renderer, SAVE)).toBeUndefined();
  await press(renderer, 'Xong thuốc 1');
  expect(create).toHaveBeenCalledTimes(1);
  expect(canSave(renderer)).toBe(true);
});

it('starts a new draft for another prescription', async () => {
  const renderer = await render();
  await type(renderer);
  await type(renderer);
  expect(create.mock.calls[1][2]).toMatchObject({ replacesDraftId: undefined });
});

it('shows the new check when it changed before saving', async () => {
  const renderer = await render();
  await type(renderer);
  confirm.mockRejectedValueOnce(conflict(CHANGED));
  const changed = draft({}, 'h2');
  changed.check!.items[0].findings = [
    {
      code: 'DUPLICATE_ACTIVE',
      ingredient: 'paracetamol',
      otherMedicines: ['Panadol'],
    },
  ];
  read.mockResolvedValue(changed);
  await press(renderer, SAVE);
  expect(textOf(renderer)).toContain(CHANGED);
  expect(textOf(renderer)).toContain('với Panadol đang uống');
  await press(renderer, SAVE);
  expect(confirm.mock.calls[1][2]).toMatchObject({ acceptedCheckHash: 'h2' });
});

it('treats a conflict on a saved draft as saved', async () => {
  const renderer = await render();
  await type(renderer);
  confirm.mockRejectedValue(conflict('x'));
  read.mockResolvedValue(draft({ status: 'CONFIRMED', check: null }));
  await press(renderer, SAVE);
  expect(textOf(renderer)).toContain(SAVED);
});

it('checks again by itself when the draft expired', async () => {
  const renderer = await render();
  await type(renderer);
  confirm.mockRejectedValueOnce(conflict('x'));
  read.mockResolvedValue(draft({ status: 'EXPIRED', check: null }));
  create.mockResolvedValue(draft({ id: 6 }));
  await press(renderer, SAVE);
  expect(textOf(renderer)).toContain('đã hết hạn nên app đối chiếu lại');
  expect(create.mock.calls[1][2]).toMatchObject({ replacesDraftId: undefined });
  await press(renderer, SAVE);
  expect(confirm.mock.calls[1][1]).toBe(6);
});

it('keeps the card after a lost connection and retries the same draft', async () => {
  const renderer = await render();
  await type(renderer);
  confirm.mockRejectedValueOnce(new TypeError('Network request failed'));
  await press(renderer, SAVE);
  expect(textOf(renderer)).toContain('Chưa nhận được trả lời');
  await press(renderer, SAVE);
  expect(confirm.mock.calls.map(call => call[1])).toEqual([5, 5]);
  expect(textOf(renderer)).toContain(SAVED);
});

it('finds out after a restart that the prescription was saved', async () => {
  const first = await render();
  await type(first);
  await ReactTestRenderer.act(async () => first.unmount());
  read.mockResolvedValue(draft({ status: 'CONFIRMED', check: null }));

  const renderer = await render();
  expect(textOf(renderer)).toContain(SAVED);
  await ReactTestRenderer.act(async () => jest.runOnlyPendingTimers());
  expect(stored).toBeNull();
});

it('does not reopen a prescription when its draft cannot be checked', async () => {
  const first = await render();
  await type(first);
  await ReactTestRenderer.act(async () => first.unmount());
  read.mockRejectedValue(new TypeError('Network request failed'));

  const renderer = await render();
  expect(find(renderer, 'Thử mở lại bản nháp')).toBeDefined();
  expect(find(renderer, SAVE)).toBeUndefined();
});

it('marks only what an earlier lost save really stored', async () => {
  const renderer = await render();
  await type(renderer);
  confirm.mockRejectedValueOnce(new TypeError('Network request failed'));
  await press(renderer, SAVE);
  await press(renderer, EDIT_2);
  await write(renderer, 'Tên thuốc (thuốc 2)', 'Siro khác');
  create.mockRejectedValueOnce(conflict('Đơn này đã được lưu.'));
  read.mockResolvedValue(draft({ status: 'CONFIRMED', check: null }));
  create.mockResolvedValue(draft({ id: 6 }));
  await press(renderer, 'Xong thuốc 2');
  const text = textOf(renderer);
  expect(text).toContain('Hapacol 250mg · Đã lưu');
  expect(text).not.toContain('Siro khác · Đã lưu');
  expect(text).toContain('đã được lưu từ lần trước');
  expect(create.mock.calls[2][2]).toMatchObject({
    replacesDraftId: undefined,
    medications: [{ medicineName: 'Siro khác' }],
  });
});

it('checks again after allergies are declared', async () => {
  const renderer = await render();
  await type(renderer);
  await press(renderer, 'Khai dị ứng thuốc');
  expect(textOf(renderer)).toContain('Dị ứng thuốc của Bé Na');
  const changed = draft({ id: 6 }, 'h2');
  changed.check!.allergyStatus = 'NONE';
  create.mockResolvedValue(changed);
  await press(renderer, 'Quay lại đơn thuốc');
  expect(create.mock.calls[1][2]).toMatchObject({ replacesDraftId: 5 });
  expect(textOf(renderer)).not.toContain('Hồ sơ chưa khai dị ứng thuốc');
  expect(canSave(renderer)).toBe(true);
});

it('leaves out medicines saved the old way', async () => {
  const seed = await render({ careAgentEnabled: false });
  await type(seed);
  await ReactTestRenderer.act(async () => jest.runOnlyPendingTimers());
  await ReactTestRenderer.act(async () => seed.unmount());
  const saved = JSON.parse(stored!);
  saved.items[0].status = 'saved';
  stored = JSON.stringify(saved);

  await render();
  expect(create.mock.calls[0][2]).toMatchObject({
    medications: [{ medicineName: 'Prospan 100ml' }],
  });
});

it('offers the follow-up after saving, and lets the user leave it', async () => {
  const onDone = jest.fn();
  const renderer = await render({ onDone });
  await type(renderer);
  await press(renderer, SAVE);
  expect(textOf(renderer)).toContain('Đã lưu 2 thuốc');
  expect(textOf(renderer)).toContain('“Tái khám sau 60 ngày”');
  await press(renderer, 'Để sau');
  expect(find(renderer, 'Để sau')).toBeUndefined();
  await press(renderer, 'Xem lịch thuốc');
  expect(onDone).toHaveBeenCalled();
});

it('offers no follow-up when the prescription mentions none', async () => {
  const renderer = await render();
  await type(renderer, TEXT.replace(/\nTái khám.*/, ''));
  await press(renderer, SAVE);
  expect(textOf(renderer)).toContain('Đã thêm 2 thuốc vào lịch thuốc.');
  expect(find(renderer, 'Để sau')).toBeUndefined();
});

it('says after a restart that a later edit was not saved', async () => {
  const first = await render();
  await type(first);
  confirm.mockRejectedValueOnce(new TypeError('Network request failed'));
  await press(first, SAVE);
  await press(first, EDIT_1);
  await write(first, 'Liều mỗi lần (thuốc 1)', '2 gói');
  await ReactTestRenderer.act(async () => jest.runOnlyPendingTimers());
  await ReactTestRenderer.act(async () => first.unmount());
  read.mockResolvedValue(draft({ status: 'CONFIRMED', check: null }));

  const renderer = await render();
  expect(textOf(renderer)).toContain('Thay đổi sau đó chưa được lưu');
});

it('offers the agent only for a checked prescription', async () => {
  const ASK = 'Hỏi trợ lý về đơn này';
  const onAskAgent = jest.fn();
  let answer!: (value: ActionDraft) => void;
  create.mockReturnValueOnce(
    new Promise(resolve => {
      answer = resolve;
    }),
  );
  const renderer = await render({ onAskAgent });
  await type(renderer);
  expect(find(renderer, ASK)).toBeUndefined();
  await ReactTestRenderer.act(async () => answer(draft()));
  expect(find(renderer, ASK)).toBeDefined();
  await press(renderer, EDIT_1);
  expect(find(renderer, ASK)).toBeUndefined();
  await press(renderer, 'Đã rà xong 1 thuốc đang mở');
  await press(renderer, ASK);
  expect(onAskAgent).toHaveBeenCalledWith(5);
  await press(renderer, SAVE);
  expect(textOf(renderer)).toContain(SAVED);
  expect(find(renderer, ASK)).toBeUndefined();
});

it('does not offer the agent where it cannot be opened', async () => {
  const renderer = await render();
  await type(renderer);
  expect(canSave(renderer)).toBe(true);
  expect(find(renderer, 'Hỏi trợ lý về đơn này')).toBeUndefined();
});

it('splits different doses into two schedules without calling them duplicates', async () => {
  const NAME = 'Hapacol 250mg';
  const names = [NAME, NAME, 'Panadol 500mg'];
  const duplicate = (otherMedicines: string[]) => ({
    code: 'DUPLICATE_IN_PRESCRIPTION' as const,
    ingredient: 'paracetamol',
    otherMedicines,
  });
  const answer = (rows: string[][]) =>
    draft({
      check: {
        ...draft().check!,
        items: rows.map((others, index) => ({
          index,
          medicineName: names[index],
          findings: [duplicate(others)],
        })),
      },
    });
  create.mockResolvedValue(answer([[NAME], [NAME]]));
  const text = `1. ${NAME}\nSáng 1 gói, tối 2 gói, dùng 5 ngày`;
  const renderer = await render();
  await type(renderer, text);

  const sent = create.mock.calls[create.mock.calls.length - 1];
  expect(JSON.stringify(sent)).toContain('"timeSlots":["08:00"]');
  expect(JSON.stringify(sent)).toContain('"timeSlots":["20:00"]');
  expect(textOf(renderer)).toContain('1 gói · 1 lần/ngày (08:00) · 5 ngày');
  expect(textOf(renderer)).toContain('2 gói · 1 lần/ngày (20:00) · 5 ngày');
  expect(textOf(renderer)).toContain(
    'Đơn ghi liều khác nhau theo buổi nên app tách thành 2 lịch.',
  );
  expect(textOf(renderer)).not.toContain('Cùng hoạt chất');

  // Another medicine with the same ingredient is still a real duplicate.
  create.mockResolvedValue(
    answer([
      [NAME, 'Panadol 500mg'],
      [NAME, 'Panadol 500mg'],
      [NAME, NAME],
    ]),
  );
  await type(
    renderer,
    `${text}\n2. Panadol 500mg\nNgày uống 1 lần, mỗi lần 1 viên, dùng 5 ngày`,
  );
  expect(textOf(renderer)).toContain(
    'Cùng hoạt chất paracetamol với Panadol 500mg trong đơn này.',
  );
  expect(textOf(renderer)).not.toContain(`với ${NAME}, Panadol`);
});
