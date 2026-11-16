import React from 'react';
import Renderer, { act } from 'react-test-renderer';
import { TextInput } from 'react-native';
import { OcrScreen } from '../src/screens/OcrScreen';
import { PickerShortcut } from '../src/components/PickerShortcut';
import { getColors } from '../src/theme/tokens';
import { parseOcrText, recognizePrescriptionImage } from '../src/api/ocr';
import { createMedication } from '../src/api/medication';
import { pickPrescriptionImage } from '../src/native/ocrScanner';

jest.mock('../src/api/ocr', () => ({
  parseOcrText: jest.fn(),
  recognizePrescriptionImage: jest.fn(),
}));
jest.mock('../src/api/medication', () => ({ createMedication: jest.fn() }));
jest.mock('../src/native/ocrScanner', () => ({
  scanPrescriptionText: jest.fn(),
  pickPrescriptionImage: jest.fn(),
}));
jest.mock('../src/config/runtime', () => ({ VAIPE_SERVER_ENABLED: true }));

let renderer: Renderer.ReactTestRenderer;
const button = (label: string) =>
  renderer.root.findAll(
    node =>
      node.props.accessibilityLabel === label &&
      typeof node.props.onPress === 'function',
  )[0];
const press = async (label: string) => {
  await act(async () => {
    await button(label).props.onPress();
  });
};
const consent = 'Đồng ý cho phép AI xử lý dữ liệu y tế';

beforeEach(async () => {
  jest.clearAllMocks();
  (parseOcrText as jest.Mock).mockResolvedValue([
    {
      medicineName: 'Synthetic medicine',
      frequency: 'TWICE_DAILY',
      frequencyRequiresReview: false,
      durationDays: 1,
    },
  ]);
  (createMedication as jest.Mock).mockResolvedValue({ id: 1 });
  await act(async () => {
    renderer = Renderer.create(
      <OcrScreen
        colors={getColors('light')}
        accessToken="token"
        profileId={7}
        familyId={9}
        onBack={jest.fn()}
      />,
    );
  });
});
afterEach(async () => {
  await act(async () => renderer.unmount());
});

async function parse() {
  await act(async () =>
    renderer.root
      .findAllByType(TextInput)
      .find(node => node.props.accessibilityLabel === 'Nội dung toa thuốc')!
      .props.onChangeText('Synthetic text'),
  );
  await press(consent);
  await press('Phân tích toa thuốc');
}

async function review() {
  await press('Thêm giờ uống');
  await press('Thêm giờ uống');
  await act(async () => {
    const times = renderer.root
      .findAllByType(PickerShortcut)
      .filter(node => node.props.mode === 'time');
    times[0].props.onChange('08:00');
  });
  await act(async () =>
    renderer.root
      .findAllByType(PickerShortcut)
      .filter(node => node.props.mode === 'time')[1]
      .props.onChange('20:00'),
  );
  await press('Xác nhận thuốc 1');
}

it('blocks incomplete schedules and saves confirmed fields in the selected family', async () => {
  await parse();
  await press('Lưu các thuốc đã xác nhận');
  expect(createMedication).not.toHaveBeenCalled();
  await review();
  await press('Lưu các thuốc đã xác nhận');
  expect(createMedication).toHaveBeenCalledWith(
    'token',
    7,
    expect.objectContaining({ timeSlots: ['08:00', '20:00'], timesPerDay: 2 }),
    9,
  );
  const payload = (createMedication as jest.Mock).mock.calls[0][2];
  expect(payload.endDate).toBe(payload.startDate);
  expect(button('Lưu các thuốc đã xác nhận').props.disabled).toBe(true);
  expect(
    renderer.root
      .findAllByType(TextInput)
      .find(node => node.props.accessibilityLabel === 'Tên thuốc *')!.props
      .editable,
  ).toBe(false);
});

it('locks retries when the create outcome is unknown', async () => {
  await parse();
  await review();
  (createMedication as jest.Mock).mockRejectedValue(
    new Error('network disconnected'),
  );
  await press('Lưu các thuốc đã xác nhận');
  expect(button('Lưu các thuốc đã xác nhận').props.disabled).toBe(true);
  await press('Lưu các thuốc đã xác nhận');
  expect(createMedication).toHaveBeenCalledTimes(1);
});

it('clears confirmation after an edit and invalidates results when source text changes', async () => {
  await parse();
  await review();
  await act(async () =>
    renderer.root
      .findAllByType(TextInput)
      .find(node => node.props.accessibilityLabel === 'Tên thuốc *')!
      .props.onChangeText('Edited'),
  );
  expect(button('Xác nhận thuốc 1').props.accessibilityState.checked).toBe(
    false,
  );
  await act(async () =>
    renderer.root
      .findAllByType(TextInput)
      .find(node => node.props.accessibilityLabel === 'Nội dung toa thuốc')!
      .props.onChangeText('Another prescription'),
  );
  expect(
    renderer.root
      .findAllByType(TextInput)
      .filter(node => node.props.accessibilityLabel === 'Tên thuốc *'),
  ).toHaveLength(0);
});

it('does not select or upload a server image without consent', async () => {
  await press('Bộ nhận dạng');
  await press('VAIPe trên máy chủ');
  await press('Chọn ảnh toa thuốc từ thư viện');
  expect(pickPrescriptionImage).not.toHaveBeenCalled();
  expect(recognizePrescriptionImage).not.toHaveBeenCalled();
  await press(consent);
  (pickPrescriptionImage as jest.Mock).mockResolvedValue('synthetic-base64');
  (recognizePrescriptionImage as jest.Mock).mockResolvedValue({
    rawText: 'Recognized synthetic text',
    engine: 'vaipe-rec64',
  });
  await press('Chọn ảnh toa thuốc từ thư viện');
  expect(recognizePrescriptionImage).toHaveBeenCalledWith(
    'token',
    'synthetic-base64',
  );
  expect(parseOcrText).not.toHaveBeenCalled();
});
