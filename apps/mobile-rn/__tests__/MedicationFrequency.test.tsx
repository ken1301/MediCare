import React from 'react';
import { Text, TextInput } from 'react-native';
import ReactTestRenderer from 'react-test-renderer';
import {
  createMedication,
  getMedications,
  getTodayMedicationLogs,
} from '../src/api/medication';
import { MedicationScreen } from '../src/screens/MedicationScreen';
import { getColors } from '../src/theme/tokens';

jest.mock('../src/api/medication', () => ({
  checkInMedication: jest.fn(),
  createMedication: jest.fn(),
  getMedications: jest.fn(),
  getTodayMedicationLogs: jest.fn(),
  updateMedication: jest.fn(),
}));

const TIMES = 'Giờ uống (cách nhau bằng dấu phẩy)';

beforeEach(() => {
  jest.clearAllMocks();
  jest.mocked(getMedications).mockResolvedValue({
    content: [],
    page: 0,
    size: 30,
    totalElements: 0,
    totalPages: 0,
    last: true,
  });
  jest.mocked(getTodayMedicationLogs).mockResolvedValue([]);
  jest.mocked(createMedication).mockResolvedValue({ id: 55 } as never);
});

async function openEditor() {
  let renderer!: ReactTestRenderer.ReactTestRenderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(
      <MedicationScreen
        accessToken="access-token"
        colors={getColors('light')}
        profileId={22}
        profileName="Bé Na"
      />,
    );
    await Promise.resolve();
    await Promise.resolve();
  });
  await ReactTestRenderer.act(() => {
    renderer.root
      .findByProps({ accessibilityLabel: 'Nhập tay lịch uống thuốc' })
      .props.onPress();
  });
  await ReactTestRenderer.act(() => {
    input(renderer, 'Tên thuốc *').props.onChangeText('Thuốc thử');
  });
  await ReactTestRenderer.act(() => {
    renderer.root
      .findByProps({ accessibilityLabel: 'Thêm chi tiết' })
      .props.onPress();
  });
  return renderer;
}

function input(renderer: ReactTestRenderer.ReactTestRenderer, label: string) {
  return renderer.root
    .findAllByType(TextInput)
    .find(node => node.props.accessibilityLabel === label)!;
}

async function press(
  renderer: ReactTestRenderer.ReactTestRenderer,
  label: string,
) {
  await ReactTestRenderer.act(async () => {
    renderer.root.findByProps({ accessibilityLabel: label }).props.onPress();
    await Promise.resolve();
    await Promise.resolve();
  });
}

it('fills two default times and sends a matching count for twice daily', async () => {
  const renderer = await openEditor();

  await press(renderer, 'Tần suất 2 lần/ngày');
  expect(input(renderer, TIMES).props.value).toBe('08:00, 20:00');

  await press(renderer, 'Lưu thuốc');
  expect(createMedication).toHaveBeenCalledWith(
    'access-token',
    22,
    expect.objectContaining({
      frequency: 'TWICE_DAILY',
      timesPerDay: 2,
      timeSlots: ['08:00', '20:00'],
    }),
    undefined,
  );
});

it('keeps a typed comma so another time can follow', async () => {
  const renderer = await openEditor();

  await ReactTestRenderer.act(() => {
    input(renderer, TIMES).props.onChangeText('08:00,');
  });
  expect(input(renderer, TIMES).props.value).toBe('08:00,');
});

it('blocks saving when the times do not match the frequency', async () => {
  const renderer = await openEditor();

  await press(renderer, 'Tần suất 3 lần/ngày');
  await ReactTestRenderer.act(() => {
    input(renderer, TIMES).props.onChangeText('08:00, 20:00');
  });
  await press(renderer, 'Lưu thuốc');

  const texts = renderer.root
    .findAllByType(Text)
    .map(node => node.props.children)
    .flat(Infinity);
  expect(texts).toContain('Tần suất 3 lần/ngày cần đúng 3 giờ uống.');
  expect(createMedication).not.toHaveBeenCalled();
});
