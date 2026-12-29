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
const CHECK = 'Đối chiếu đơn';
const SAVE = 'Lưu 2 thuốc vào lịch';
const SAVED = 'Đã thêm 2 thuốc vào lịch thuốc.';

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
  await ReactTestRenderer.act(async () => {
    find(renderer, 'Nội dung toa thuốc').props.onChangeText(text);
  });
  await press(renderer, 'Tách danh sách thuốc');
}

async function openCard(renderer: Renderer) {
  await type(renderer);
  await press(renderer, CHECK);
}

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
  await press(renderer, 'Lưu các thuốc đã xác nhận');
  expect(createMedication).toHaveBeenCalledTimes(2);
  expect(create).not.toHaveBeenCalled();
});

it('does not prepare a draft while a medicine still needs fixing', async () => {
  const renderer = await render();
  await type(renderer, '1. Hapacol 250mg\nUống sau ăn');
  await press(renderer, CHECK);
  expect(create).not.toHaveBeenCalled();
  expect(textOf(renderer)).toContain('cần sửa trước khi đối chiếu');
});

it('stores the draft number before showing the check', async () => {
  let release!: () => void;
  const renderer = await render();
  await type(renderer);
  jest.mocked(prescriptionStore).mock.results.forEach(result => {
    result.value.save = (value: string) => {
      stored = value;
      return new Promise<void>(resolve => (release = resolve));
    };
  });
  await press(renderer, CHECK);
  expect(JSON.parse(stored!).draftId).toBe(5);
  expect(find(renderer, SAVE)).toBeUndefined();
  await ReactTestRenderer.act(async () => release());
  expect(find(renderer, SAVE)).toBeDefined();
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
  await openCard(renderer);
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
  expect(createMedication).not.toHaveBeenCalled();
});

it('replaces the previous draft after an edit', async () => {
  const renderer = await render();
  await openCard(renderer);
  await press(renderer, 'Sửa đơn');
  create.mockResolvedValue(draft({ id: 6 }));
  await press(renderer, CHECK);
  expect(create.mock.calls[1][2]).toMatchObject({ replacesDraftId: 5 });
});

it('starts a new draft for another prescription', async () => {
  const renderer = await render();
  await openCard(renderer);
  await press(renderer, 'Sửa đơn');
  await type(renderer);
  await press(renderer, CHECK);
  expect(create.mock.calls[1][2]).toMatchObject({ replacesDraftId: undefined });
});

it('shows the new check when it changed before saving', async () => {
  const renderer = await render();
  await openCard(renderer);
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
  await openCard(renderer);
  confirm.mockRejectedValue(conflict('x'));
  read.mockResolvedValue(draft({ status: 'CONFIRMED', check: null }));
  await press(renderer, SAVE);
  expect(textOf(renderer)).toContain(SAVED);
});

it('returns to the medicines when the draft expired', async () => {
  const renderer = await render();
  await openCard(renderer);
  confirm.mockRejectedValue(conflict('x'));
  read.mockResolvedValue(draft({ status: 'EXPIRED', check: null }));
  await press(renderer, SAVE);
  expect(textOf(renderer)).toContain('Bản đối chiếu đã hết hạn');
  expect(find(renderer, 'Tên thuốc (thuốc 2)').props.value).toBe(
    'Prospan 100ml',
  );
});

it('keeps the card after a lost connection and retries the same draft', async () => {
  const renderer = await render();
  await openCard(renderer);
  confirm.mockRejectedValueOnce(new TypeError('Network request failed'));
  await press(renderer, SAVE);
  expect(textOf(renderer)).toContain('Chưa nhận được trả lời');
  await press(renderer, SAVE);
  expect(confirm.mock.calls.map(call => call[1])).toEqual([5, 5]);
  expect(textOf(renderer)).toContain(SAVED);
});

it('finds out after a restart that the prescription was saved', async () => {
  const first = await render();
  await openCard(first);
  await ReactTestRenderer.act(async () => first.unmount());
  read.mockResolvedValue(draft({ status: 'CONFIRMED', check: null }));

  const renderer = await render();
  expect(textOf(renderer)).toContain(SAVED);
  await ReactTestRenderer.act(async () => jest.runOnlyPendingTimers());
  expect(stored).toBeNull();
});

it('does not reopen a prescription when its draft cannot be checked', async () => {
  const first = await render();
  await openCard(first);
  await ReactTestRenderer.act(async () => first.unmount());
  read.mockRejectedValue(new TypeError('Network request failed'));

  const renderer = await render();
  expect(find(renderer, 'Thử mở lại bản nháp')).toBeDefined();
  expect(find(renderer, CHECK)).toBeUndefined();
});

it('marks only what an earlier lost save really stored', async () => {
  const renderer = await render();
  await openCard(renderer);
  confirm.mockRejectedValueOnce(new TypeError('Network request failed'));
  await press(renderer, SAVE);
  await press(renderer, 'Sửa đơn');
  await ReactTestRenderer.act(async () => {
    find(renderer, 'Tên thuốc (thuốc 2)').props.onChangeText('Siro khác');
  });
  create.mockRejectedValueOnce(conflict('Đơn này đã được lưu.'));
  read.mockResolvedValue(draft({ status: 'CONFIRMED', check: null }));
  await press(renderer, CHECK);
  const text = textOf(renderer);
  expect(text).toContain('Hapacol 250mg · Đã lưu');
  expect(text).not.toContain('Siro khác · Đã lưu');
  expect(text).toContain('đã được lưu từ lần trước');

  create.mockResolvedValue(draft({ id: 6 }));
  await press(renderer, CHECK);
  expect(create.mock.calls[2][2]).toMatchObject({
    replacesDraftId: undefined,
    medications: [{ medicineName: 'Siro khác' }],
  });
});

it('checks again after allergies are declared', async () => {
  const renderer = await render();
  await openCard(renderer);
  await press(renderer, 'Khai dị ứng thuốc');
  expect(textOf(renderer)).toContain('Dị ứng thuốc của Bé Na');
  const changed = draft({}, 'h2');
  changed.check!.allergyStatus = 'NONE';
  read.mockResolvedValue(changed);
  await press(renderer, 'Quay lại đối chiếu');
  expect(read).toHaveBeenCalledWith('t', 5, 3);
  expect(textOf(renderer)).not.toContain('Hồ sơ chưa khai dị ứng thuốc');
  expect(find(renderer, SAVE)).toBeDefined();
});

it('leaves out medicines saved the old way', async () => {
  const seed = await render({ careAgentEnabled: false });
  await type(seed);
  await ReactTestRenderer.act(async () => jest.runOnlyPendingTimers());
  await ReactTestRenderer.act(async () => seed.unmount());
  const saved = JSON.parse(stored!);
  saved.items[0].status = 'saved';
  stored = JSON.stringify(saved);

  const renderer = await render();
  await press(renderer, CHECK);
  expect(create.mock.calls[0][2]).toMatchObject({
    medications: [{ medicineName: 'Prospan 100ml' }],
  });
});

it('offers the follow-up after saving, and lets the user leave it', async () => {
  const onDone = jest.fn();
  const renderer = await render({ onDone });
  await openCard(renderer);
  await press(renderer, SAVE);
  expect(textOf(renderer)).toContain(SAVED);
  expect(textOf(renderer)).toContain('“Tái khám sau 60 ngày”');
  await press(renderer, 'Để sau');
  expect(find(renderer, 'Để sau')).toBeUndefined();
  await press(renderer, 'Xem lịch thuốc');
  expect(onDone).toHaveBeenCalled();
});

it('offers no follow-up when the prescription mentions none', async () => {
  const renderer = await render();
  await type(renderer, TEXT.replace(/\nTái khám.*/, ''));
  await press(renderer, CHECK);
  await press(renderer, SAVE);
  expect(textOf(renderer)).toContain(SAVED);
  expect(find(renderer, 'Để sau')).toBeUndefined();
});

it('says after a restart that a later edit was not saved', async () => {
  const first = await render();
  await openCard(first);
  confirm.mockRejectedValueOnce(new TypeError('Network request failed'));
  await press(first, SAVE);
  await press(first, 'Sửa đơn');
  await ReactTestRenderer.act(async () => {
    find(first, 'Liều mỗi lần (thuốc 1)').props.onChangeText('2 gói');
  });
  await ReactTestRenderer.act(async () => jest.runOnlyPendingTimers());
  await ReactTestRenderer.act(async () => first.unmount());
  read.mockResolvedValue(draft({ status: 'CONFIRMED', check: null }));

  const renderer = await render();
  expect(textOf(renderer)).not.toContain(SAVED);
  expect(textOf(renderer)).toContain('Thay đổi sau đó chưa được lưu');
});
