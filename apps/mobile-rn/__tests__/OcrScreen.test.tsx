import { prescriptionStore } from '../src/auth/session';
import { getHealthProfileById } from '../src/api/healthProfile';
import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import { createMedication } from '../src/api/medication';
import { parseOcrText } from '../src/api/ocr';
import { scanPrescriptionText } from '../src/native/ocrScanner';
import { OcrScreen } from '../src/screens/OcrScreen';
import { todayLocalIsoDate } from '../src/screens/localCalendarDate';
import { getColors } from '../src/theme/tokens';

jest.mock('../src/auth/session', () => ({ prescriptionStore: jest.fn() }));
jest.mock('../src/api/healthProfile', () => ({
  getHealthProfileById: jest.fn(),
}));
jest.mock('../src/api/medication', () => ({ createMedication: jest.fn() }));
jest.mock('../src/api/ocr', () => ({ parseOcrText: jest.fn() }));
jest.mock('../src/native/ocrScanner', () => ({
  scanPrescriptionText: jest.fn(),
}));
jest.mock('../src/api/http', () => ({
  ApiError: class ApiError extends Error {},
}));

const SCAN = `Họ tên: Nguyễn Bé Na
1. Amoxicillin 250mg   20 viên
Ngày uống 2 lần, mỗi lần 1 viên, sau ăn
2. Vitamin D3 400IU
Nhỏ giọt
Dùng thuốc trong 5 ngày.`;

type Renderer = ReactTestRenderer.ReactTestRenderer;

async function render(props: Partial<React.ComponentProps<typeof OcrScreen>>) {
  let renderer!: Renderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(
      <OcrScreen
        accessToken="t"
        colors={getColors('light')}
        profileId={7}
        familyId={3}
        profileName="Bé Na"
        onBack={jest.fn()}
        {...props}
      />,
    );
  });
  return renderer;
}

async function press(renderer: Renderer, accessibilityLabel: string) {
  await ReactTestRenderer.act(async () => {
    renderer.root.findByProps({ accessibilityLabel }).props.onPress();
  });
}

function input(renderer: Renderer, accessibilityLabel: string) {
  return renderer.root
    .findAll(
      node =>
        node.props.accessibilityLabel === accessibilityLabel &&
        typeof node.props.onChangeText === 'function',
    )
    .at(-1)!;
}

async function change(
  renderer: Renderer,
  accessibilityLabel: string,
  text: string,
) {
  await ReactTestRenderer.act(async () => {
    input(renderer, accessibilityLabel).props.onChangeText(text);
  });
}

function hasText(renderer: Renderer, text: string) {
  return renderer.root.findAllByType('Text' as never).some(node => {
    const children = ([] as unknown[]).concat(node.props.children);
    return children.join('').includes(text);
  });
}

beforeEach(() => {
  jest.mocked(createMedication).mockReset();
  jest.mocked(parseOcrText).mockReset();
  jest.mocked(scanPrescriptionText).mockReset();
});

it('splits a scan into cards and blocks saving until each one is reviewed', async () => {
  jest.mocked(scanPrescriptionText).mockResolvedValue(SCAN);
  jest.mocked(createMedication).mockResolvedValue({} as never);
  const onDone = jest.fn();
  const renderer = await render({ onDone });

  await press(renderer, 'Chụp ảnh toa thuốc');
  expect(scanPrescriptionText).toHaveBeenCalledWith('camera');
  expect(input(renderer, 'Tên thuốc (thuốc 1)').props.value).toBe(
    'Amoxicillin 250mg',
  );
  expect(input(renderer, 'Tên thuốc (thuốc 2)').props.value).toBe(
    'Vitamin D3 400IU',
  );
  expect(hasText(renderer, 'Chưa đọc được số lần dùng')).toBe(true);

  // The vitamin has no readable frequency, so nothing is saved yet.
  await press(renderer, 'Lưu các thuốc đã xác nhận');
  expect(createMedication).not.toHaveBeenCalled();
  expect(hasText(renderer, 'Còn 1 thuốc cần sửa trước khi lưu')).toBe(true);
  expect(hasText(renderer, 'Chọn số lần dùng mỗi ngày.')).toBe(true);

  await press(renderer, 'Thuốc 2: 1 lần mỗi ngày');
  await change(renderer, 'Liều mỗi lần (thuốc 2)', '2 giọt');
  await change(renderer, 'Giờ nhắc uống (thuốc 2)', '9:00');
  await press(renderer, 'Lưu các thuốc đã xác nhận');

  const today = todayLocalIsoDate();
  expect(createMedication).toHaveBeenCalledTimes(2);
  expect(createMedication).toHaveBeenNthCalledWith(
    1,
    't',
    7,
    expect.objectContaining({
      medicineName: 'Amoxicillin 250mg',
      frequency: 'TWICE_DAILY',
      timesPerDay: 2,
      timeSlots: ['08:00', '20:00'],
      startDate: today,
    }),
    3,
    expect.stringMatching(/^rn-ocr-/),
  );
  expect(createMedication).toHaveBeenNthCalledWith(
    2,
    't',
    7,
    expect.objectContaining({
      medicineName: 'Vitamin D3 400IU',
      dosage: '2 giọt',
      doseQuantity: undefined,
      frequency: 'ONCE_DAILY',
      timeSlots: ['09:00'],
    }),
    3,
    expect.stringMatching(/^rn-ocr-/),
  );
  expect(hasText(renderer, 'Đã thêm 2 thuốc vào lịch thuốc.')).toBe(true);
  await press(renderer, 'Xem lịch thuốc');
  expect(onDone).toHaveBeenCalledTimes(1);
});

it('lets the user drop a wrong card and add one the scan missed', async () => {
  jest.mocked(createMedication).mockResolvedValue({} as never);
  const renderer = await render({});

  await change(renderer, 'Nội dung toa thuốc', SCAN);
  await press(renderer, 'Tách danh sách thuốc');
  await press(renderer, 'Bỏ thuốc 2');
  await press(renderer, 'Thêm thuốc khác');
  await change(renderer, 'Tên thuốc (thuốc 2)', 'Siro ho');
  await press(renderer, 'Thuốc 2: dùng khi cần');
  await press(renderer, 'Lưu các thuốc đã xác nhận');

  expect(jest.mocked(createMedication).mock.calls.map(call => call[2])).toEqual(
    [
      expect.objectContaining({ medicineName: 'Amoxicillin 250mg' }),
      expect.objectContaining({
        medicineName: 'Siro ho',
        frequency: 'AS_NEEDED',
        timeSlots: undefined,
      }),
    ],
  );
});

it('keeps saved cards and retries only the one that failed', async () => {
  jest
    .mocked(createMedication)
    .mockResolvedValueOnce({} as never)
    .mockRejectedValueOnce(new Error('offline'))
    .mockResolvedValueOnce({} as never);
  const renderer = await render({});

  await change(renderer, 'Nội dung toa thuốc', SCAN);
  await press(renderer, 'Tách danh sách thuốc');
  await press(renderer, 'Thuốc 2: 2 lần mỗi ngày');
  await press(renderer, 'Lưu các thuốc đã xác nhận');
  expect(hasText(renderer, 'Không lưu được "Vitamin D3 400IU"')).toBe(true);
  expect(hasText(renderer, 'Amoxicillin 250mg · Đã lưu')).toBe(true);

  await press(renderer, 'Lưu các thuốc đã xác nhận');
  expect(createMedication).toHaveBeenCalledTimes(3);
  const keys = jest.mocked(createMedication).mock.calls.map(call => call[4]);
  expect(keys[1]).toBeTruthy();
  expect(keys[1]).toBe(keys[2]);
  expect(keys[0]).not.toBe(keys[1]);
  expect(jest.mocked(createMedication).mock.calls[2][2].medicineName).toBe(
    'Vitamin D3 400IU',
  );
});

it('hides AI unless it is available, and sends no name when it is used', async () => {
  const offline = await render({});
  expect(
    offline.root.findAllByProps({ accessibilityLabel: 'Phân tích toa thuốc' }),
  ).toHaveLength(0);

  jest.mocked(parseOcrText).mockResolvedValue([
    {
      medicineName: 'Amoxicillin',
      frequency: 'TWICE_DAILY',
      frequencyRequiresReview: false,
    },
  ]);
  const renderer = await render({ aiAvailable: true });
  await change(renderer, 'Nội dung toa thuốc', SCAN);
  await press(renderer, 'Phân tích toa thuốc');
  expect(parseOcrText).not.toHaveBeenCalled();
  expect(hasText(renderer, 'Bạn cần đồng ý')).toBe(true);

  await press(renderer, 'Đồng ý cho phép AI xử lý dữ liệu y tế');
  await press(renderer, 'Phân tích toa thuốc');
  const sent = jest.mocked(parseOcrText).mock.calls[0][1];
  expect(sent.consentGiven).toBe(true);
  expect(sent.rawText).not.toContain('Nguyễn Bé Na');
  expect(sent.rawText).toContain('Amoxicillin 250mg');
  expect(input(renderer, 'Tên thuốc (thuốc 1)').props.value).toBe(
    'Amoxicillin',
  );
});

it('offers the right spelling and warns about a shared ingredient', async () => {
  const renderer = await render({});
  await change(
    renderer,
    'Nội dung toa thuốc',
    `1. Amoxicllin 250mg
Ngày uống 2 lần, mỗi lần 1 viên
2. Panadol 500mg
Uống 1 viên khi sốt
3. Hapacol 250
Uống 1 gói khi sốt`,
  );
  await press(renderer, 'Tách danh sách thuốc');

  expect(hasText(renderer, 'Có phải Amoxicillin 250mg?')).toBe(true);
  await press(renderer, 'Đổi tên thuốc 1 thành Amoxicillin 250mg');
  expect(input(renderer, 'Tên thuốc (thuốc 1)').props.value).toBe(
    'Amoxicillin 250mg',
  );
  expect(hasText(renderer, 'Có phải Amoxicillin 250mg?')).toBe(false);

  expect(hasText(renderer, 'Cùng hoạt chất paracetamol với thuốc 3.')).toBe(
    true,
  );
  expect(hasText(renderer, 'Cùng hoạt chất paracetamol với thuốc 2.')).toBe(
    true,
  );
});

it('lets the user mark a medicine as taken once a week', async () => {
  const renderer = await render({});
  await change(renderer, 'Nội dung toa thuốc', SCAN);
  await press(renderer, 'Tách danh sách thuốc');
  await press(renderer, 'Thuốc 1: mỗi tuần một lần');
  const selected = (accessibilityLabel: string) =>
    renderer.root.find(
      node =>
        node.props.accessibilityLabel === accessibilityLabel &&
        node.props.accessibilityState !== undefined,
    ).props.accessibilityState.selected;
  expect(selected('Thuốc 1: mỗi tuần một lần')).toBe(true);
  expect(selected('Thuốc 1: 2 lần mỗi ngày')).toBe(false);
});

it('rechecks access after restart and reuses only the interrupted line key', async () => {
  let vault: string | null = null;
  jest.mocked(prescriptionStore).mockReturnValue({
    load: async () => vault ?? undefined,
    save: async value => {
      vault = value;
    },
  });
  jest.mocked(getHealthProfileById).mockResolvedValue({ id: 7 } as never);
  jest
    .mocked(createMedication)
    .mockResolvedValueOnce({} as never)
    .mockRejectedValueOnce(new Error('response lost'))
    .mockResolvedValueOnce({} as never);
  const first = await render({ userId: 12 });
  await change(first, 'Nội dung toa thuốc', SCAN);
  await press(first, 'Tách danh sách thuốc');
  await press(first, 'Thuốc 2: 2 lần mỗi ngày');
  await press(first, 'Lưu các thuốc đã xác nhận');
  await ReactTestRenderer.act(async () => first.unmount());
  expect(vault).toBeTruthy();
  expect(vault).not.toContain('Nguyễn Bé Na');
  const next = await render({ userId: 12 });
  expect(getHealthProfileById).toHaveBeenCalledWith('t', 7, 3);
  expect(hasText(next, 'Amoxicillin 250mg · Đã lưu')).toBe(true);
  await press(next, 'Lưu các thuốc đã xác nhận');
  const calls = jest.mocked(createMedication).mock.calls;
  expect(calls).toHaveLength(3);
  expect(calls[2]).toEqual(calls[1]);
  expect(calls[2][4]).toBeTruthy();
  expect(vault).toBeNull();
  await ReactTestRenderer.act(async () => next.unmount());
});
