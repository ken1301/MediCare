import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import {
  addCabinetMedicine,
  createCabinet,
  getCabinetMedicines,
  getFamilyCabinet,
  updateCabinetMedicine,
} from '../src/api/cabinet';
import { ApiError } from '../src/api/http';
import { MedicineCabinetScreen } from '../src/screens/MedicineCabinetScreen';
import { getColors } from '../src/theme/tokens';

jest.mock('../src/api/cabinet', () => ({
  addCabinetMedicine: jest.fn(),
  createCabinet: jest.fn(),
  getCabinetMedicines: jest.fn(),
  getFamilyCabinet: jest.fn(),
  removeCabinetMedicine: jest.fn(),
  updateCabinetMedicine: jest.fn(),
}));

const colors = getColors('light');
async function render() {
  let renderer!: ReactTestRenderer.ReactTestRenderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(
      <MedicineCabinetScreen
        accessToken="test-token"
        colors={colors}
        familyId={4}
        onBack={jest.fn()}
        onOpenSchedule={jest.fn()}
      />,
    );
  });
  return renderer;
}
async function press(
  renderer: ReactTestRenderer.ReactTestRenderer,
  label: string,
) {
  await ReactTestRenderer.act(async () =>
    renderer.root.findByProps({ accessibilityLabel: label }).props.onPress(),
  );
}

beforeEach(() => {
  jest.clearAllMocks();
  (getFamilyCabinet as jest.Mock).mockResolvedValue({
    id: 9,
    familyId: 4,
    name: 'Tủ thuốc nhà',
  });
  (getCabinetMedicines as jest.Mock).mockResolvedValue({
    content: [{ id: 2, medicineName: 'Vitamin C', quantity: 10, unit: 'viên' }],
    last: true,
  });
});

it('loads the cabinet for the selected family and saves a new stock item', async () => {
  const renderer = await render();
  expect(getFamilyCabinet).toHaveBeenCalledWith('test-token', 4);
  await press(renderer, 'Thêm thuốc vào tủ');
  await ReactTestRenderer.act(async () => {
    renderer.root
      .findByProps({ accessibilityLabel: 'Tên thuốc' })
      .props.onChangeText('Paracetamol');
    renderer.root
      .findByProps({ accessibilityLabel: 'Số lượng' })
      .props.onChangeText('12');
  });
  await press(renderer, 'Lưu thuốc trong tủ');
  expect(addCabinetMedicine).toHaveBeenCalledWith(
    'test-token',
    9,
    expect.objectContaining({ medicineName: 'Paracetamol', quantity: 12 }),
  );
});

it('edits an existing medicine without creating a second item', async () => {
  const renderer = await render();
  await press(renderer, 'Sửa Vitamin C');
  await ReactTestRenderer.act(async () =>
    renderer.root
      .findByProps({ accessibilityLabel: 'Số lượng' })
      .props.onChangeText('8'),
  );
  await press(renderer, 'Lưu thuốc trong tủ');
  expect(updateCabinetMedicine).toHaveBeenCalledWith(
    'test-token',
    9,
    2,
    expect.objectContaining({ quantity: 8 }),
  );
  expect(addCabinetMedicine).not.toHaveBeenCalled();
});

it('offers cabinet creation only after a missing cabinet response', async () => {
  (getFamilyCabinet as jest.Mock).mockRejectedValue(
    new ApiError('Không có tủ thuốc', 404, '/families/4/cabinets'),
  );
  const renderer = await render();
  expect(
    renderer.root.findByProps({ accessibilityLabel: 'Tạo tủ thuốc gia đình' }),
  ).toBeTruthy();
  (getFamilyCabinet as jest.Mock).mockResolvedValue({
    id: 9,
    familyId: 4,
    name: 'Tủ thuốc nhà',
  });
  await press(renderer, 'Tạo tủ thuốc gia đình');
  expect(createCabinet).toHaveBeenCalledWith('test-token', 4);
});
