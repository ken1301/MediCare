import React from 'react';
import { TextInput } from 'react-native';
import ReactTestRenderer from 'react-test-renderer';
import { ApiError } from '../src/api/http';
import {
  checkInMedication,
  completeMedication,
  createMedication,
  getMedications,
  getTodayMedicationLogs,
} from '../src/api/medication';
import { MedicationScreen } from '../src/screens/MedicationScreen';
import { getColors } from '../src/theme/tokens';

jest.mock('../src/api/medication', () => ({
  checkInMedication: jest.fn(),
  completeMedication: jest.fn(),
  createMedication: jest.fn(),
  deleteMedication: jest.fn(),
  getMedications: jest.fn(),
  getMedicationLog: jest.fn(),
  getTodayMedicationLogs: jest.fn(),
  updateMedication: jest.fn(),
}));

const checkIn = checkInMedication as jest.Mock;
const NOW = new Date(2026, 11, 30, 9, 0);

function log(id: number, medicineName: string, hour: number, status: string) {
  return {
    id,
    medicationId: id + 100,
    medicineName,
    scheduledTime: new Date(2026, 11, 30, hour).toISOString(),
    status,
  };
}

let view: ReactTestRenderer.ReactTestRenderer;
let onOpenOcr: jest.Mock;

async function renderScreen(
  props: Partial<React.ComponentProps<typeof MedicationScreen>> = {},
) {
  onOpenOcr = jest.fn();
  await ReactTestRenderer.act(async () => {
    view = ReactTestRenderer.create(
      <MedicationScreen
        accessToken="synthetic"
        colors={getColors('light')}
        profileId={12}
        familyId={4}
        profileName="Bé Na"
        onOpenOcr={onOpenOcr}
        {...props}
      />,
    );
  });
}

const pressables = () =>
  view.root.findAll(
    node =>
      typeof node.type !== 'string' && typeof node.props.onPress === 'function',
  );
const button = (label: string) =>
  pressables().find(node => node.props.accessibilityLabel === label)!;
const box = (name: string) =>
  pressables().find(
    node =>
      node.props.accessibilityRole === 'checkbox' &&
      node.props.accessibilityLabel.includes(name),
  )!;
const isTicked = (name: string) => box(name).props.accessibilityState.checked;
const input = (label: string) =>
  view.root
    .findAllByType(TextInput)
    .find(node => node.props.accessibilityLabel === label)!;
const texts = () => JSON.stringify(view.toJSON());

async function press(node: ReactTestRenderer.ReactTestInstance) {
  await ReactTestRenderer.act(async () => {
    node.props.onPress();
  });
}
async function type(label: string, value: string) {
  await ReactTestRenderer.act(async () => {
    input(label).props.onChangeText(value);
  });
}

beforeEach(() => {
  jest.useFakeTimers({ now: NOW, doNotFake: ['setImmediate', 'nextTick'] });
  checkIn.mockReset().mockResolvedValue(undefined);
  (createMedication as jest.Mock).mockReset().mockResolvedValue({ id: 1 });
  (completeMedication as jest.Mock).mockReset().mockResolvedValue(undefined);
  (getMedications as jest.Mock).mockResolvedValue({
    content: [
      {
        id: 101,
        healthProfileId: 12,
        medicineName: 'Amoxicillin',
        doseQuantity: 2.5,
        doseUnit: 'ML',
        frequency: 'TWICE_DAILY',
        timeSlots: ['08:00', '20:00'],
        startDate: '2026-12-29',
        status: 'ACTIVE',
      },
    ],
    last: true,
  });
  (getTodayMedicationLogs as jest.Mock).mockResolvedValue([
    log(3, 'Siro tối', 20, 'PENDING'),
    log(1, 'Amoxicillin', 8, 'PENDING'),
    log(2, 'Kẽm', 9, 'PENDING'),
    log(4, 'Vitamin tối', 20, 'PENDING'),
  ]);
});

afterEach(async () => {
  await ReactTestRenderer.act(async () => view.unmount());
  jest.useRealTimers();
});

it('lists doses by part of the day, earliest first, with the amount', async () => {
  await renderScreen();
  const shown = texts();
  expect(shown.indexOf('Sáng')).toBeGreaterThan(-1);
  expect(shown.indexOf('Sáng')).toBeLessThan(shown.indexOf('Tối'));
  expect(box('Amoxicillin').props.accessibilityLabel).toContain('2,5 ml');
  expect(box('Amoxicillin').props.accessibilityLabel).toContain('Trễ giờ');
});

it('keeps finished courses apart from the medicines in use', async () => {
  const course = (id: number, medicineName: string, patch = {}) => ({
    id,
    healthProfileId: 12,
    medicineName,
    startDate: '2026-12-20',
    status: 'ACTIVE',
    ...patch,
  });
  (getTodayMedicationLogs as jest.Mock).mockResolvedValue([]);
  (getMedications as jest.Mock).mockResolvedValue({
    content: [
      course(1, 'Hết hôm qua', { endDate: '2026-12-29' }),
      course(2, 'Hết hôm nay', { endDate: '2026-12-30' }),
      course(3, 'Đã hoàn tất', { status: 'COMPLETED' }),
      course(4, 'Dùng lâu dài'),
    ],
    last: true,
  });
  await renderScreen();
  const shown = texts();
  const at = [
    '"Đang dùng"',
    '"Hết hôm nay"',
    '"Dùng lâu dài"',
    '"Đã dùng xong"',
    '"Hết hôm qua"',
    '"Đã hoàn tất"',
  ].map(text => shown.indexOf(text));
  expect(at[0]).toBeGreaterThan(-1);
  expect(at).toEqual([...at].sort((a, b) => a - b));
});

it('ticks a dose and takes it back', async () => {
  await renderScreen();
  await press(box('Amoxicillin'));
  expect(checkIn).toHaveBeenLastCalledWith('synthetic', 1, 'TAKEN', 4);
  expect(isTicked('Amoxicillin')).toBe(true);

  await press(button('Hoàn tác'));
  expect(checkIn).toHaveBeenLastCalledWith('synthetic', 1, 'PENDING', 4);
  expect(isTicked('Amoxicillin')).toBe(false);
});

it('ticks a whole part of the day, only once all its doses are due', async () => {
  await renderScreen();
  expect(button('Đánh dấu cả buổi tối đã uống')).toBeUndefined();

  await press(button('Đánh dấu cả buổi sáng đã uống'));
  expect(checkIn.mock.calls.map(call => call[1])).toEqual([1, 2]);
  expect(isTicked('Kẽm')).toBe(true);
  expect(isTicked('Siro tối')).toBe(false);
  expect(button('Đánh dấu cả buổi sáng đã uống')).toBeUndefined();

  await press(button('Hoàn tác'));
  expect(isTicked('Amoxicillin')).toBe(false);
  expect(isTicked('Kẽm')).toBe(false);
});

it('keeps what was saved and names what was not', async () => {
  checkIn
    .mockResolvedValueOnce(undefined)
    .mockRejectedValueOnce(new ApiError('Mất kết nối.', 0, '/x'));
  await renderScreen();
  await press(button('Đánh dấu cả buổi sáng đã uống'));

  expect(isTicked('Amoxicillin')).toBe(true);
  expect(isTicked('Kẽm')).toBe(false);
  expect(texts()).toContain('Chưa ghi được Kẽm. Mất kết nối.');
});

it('shows a skipped dose without a box', async () => {
  (getTodayMedicationLogs as jest.Mock).mockResolvedValue([
    log(1, 'Amoxicillin', 8, 'SKIPPED'),
  ]);
  await renderScreen();
  expect(box('Amoxicillin')).toBeUndefined();
  expect(texts()).toContain('Đã bỏ qua');
});

it('puts scanning and manual entry one tap away, not for a view-only profile', async () => {
  await renderScreen();
  await press(button('Quét đơn thuốc'));
  expect(onOpenOcr).toHaveBeenCalledTimes(1);
  expect(button('Nhập tay lịch uống thuốc')).toBeDefined();

  await ReactTestRenderer.act(async () => view.unmount());
  await renderScreen({ canEdit: false });
  expect(button('Quét đơn thuốc')).toBeUndefined();
  expect(button('Nhập tay lịch uống thuốc')).toBeUndefined();
  expect(box('Amoxicillin')).toBeUndefined();
});

it('keeps finishing and deleting behind one more tap', async () => {
  await renderScreen();
  expect(button('Chỉnh sửa Amoxicillin')).toBeDefined();
  expect(button('Hoàn tất Amoxicillin')).toBeUndefined();
  expect(button('Xóa Amoxicillin')).toBeUndefined();

  await press(button('Thêm lựa chọn cho Amoxicillin'));
  expect(button('Xóa Amoxicillin')).toBeDefined();
  await press(button('Hoàn tất Amoxicillin'));
  expect(completeMedication).toHaveBeenCalledWith('synthetic', 101, 4);
});

describe('manual entry', () => {
  beforeEach(async () => {
    await renderScreen();
    await press(button('Nhập tay lịch uống thuốc'));
  });

  it('asks for name, amount and frequency; the rest waits under details', async () => {
    expect(input('Tên thuốc *')).toBeDefined();
    expect(input('Số lượng')).toBeDefined();
    expect(input('Ghi chú')).toBeUndefined();
    expect(input('Giờ uống (cách nhau bằng dấu phẩy)')).toBeUndefined();
    // What will be saved without opening the details is still in sight.
    expect(texts()).toContain('Uống lúc 08:00 · từ 30/12/2026');

    await press(button('Thêm chi tiết'));
    expect(input('Ghi chú')).toBeDefined();
    expect(input('Giờ uống (cách nhau bằng dấu phẩy)')).toBeDefined();
  });

  it('accepts a decimal amount typed with a comma', async () => {
    await type('Tên thuốc *', 'Prospan');
    await type('Số lượng', '2,');
    expect(input('Số lượng').props.value).toBe('2,');
    await type('Số lượng', '2,5');
    await press(button('Lưu thuốc'));
    expect((createMedication as jest.Mock).mock.calls[0][2]).toMatchObject({
      doseQuantity: 2.5,
      timeSlots: ['08:00'],
      startDate: '2026-12-30',
    });
  });

  it('refuses an amount it cannot read instead of dropping it', async () => {
    await type('Tên thuốc *', 'Prospan');
    await type('Số lượng', '1-2');
    await press(button('Lưu thuốc'));
    expect(createMedication).not.toHaveBeenCalled();
    expect(texts()).toContain('Số lượng phải là một số lớn hơn 0.');
  });

  it('opens the details when the mistake is in there', async () => {
    await type('Tên thuốc *', 'Prospan');
    await press(button('Thêm chi tiết'));
    await type('Giờ uống (cách nhau bằng dấu phẩy)', '25:00');
    await press(button('Ẩn chi tiết'));
    await press(button('Lưu thuốc'));
    expect(createMedication).not.toHaveBeenCalled();
    expect(input('Giờ uống (cách nhau bằng dấu phẩy)').props.value).toBe(
      '25:00',
    );
  });
});
