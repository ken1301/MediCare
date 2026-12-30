import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import {
  createMedication,
  getMedications,
  getTodayMedicationLogs,
} from '../src/api/medication';
import { MedicationScreen } from '../src/screens/MedicationScreen';
import { todayLocalIsoDate } from '../src/screens/localCalendarDate';
import { getColors } from '../src/theme/tokens';

jest.mock('../src/api/medication', () => ({
  checkInMedication: jest.fn(),
  createMedication: jest.fn(),
  getMedications: jest.fn(),
  getTodayMedicationLogs: jest.fn(),
  updateMedication: jest.fn(),
}));

const colors = getColors('light');
const emptyMedicationPage = {
  content: [],
  page: 0,
  size: 30,
  totalElements: 0,
  totalPages: 0,
  last: true,
};

async function openMedicationEditor() {
  let renderer!: ReactTestRenderer.ReactTestRenderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(
      <MedicationScreen
        accessToken="access-token"
        colors={colors}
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
  return renderer;
}

describe('medication dose quantity and unit', () => {
  beforeEach(() => {
    jest.clearAllMocks();
    (getMedications as jest.Mock).mockResolvedValue(emptyMedicationPage);
    (getTodayMedicationLogs as jest.Mock).mockResolvedValue([]);
    (createMedication as jest.Mock).mockResolvedValue({ id: 55 });
  });

  it('submits dose quantity with the selected unit', async () => {
    const renderer = await openMedicationEditor();
    await ReactTestRenderer.act(() => {
      renderer.root
        .findByProps({ accessibilityLabel: 'Tên thuốc *' })
        .props.onChangeText('Thuốc thử');
      renderer.root
        .findByProps({ accessibilityLabel: 'Số lượng' })
        .props.onChangeText('1.5');
      renderer.root
        .findByProps({ accessibilityLabel: 'Chọn đơn vị liều, hiện tại Viên' })
        .props.onPress();
    });
    await ReactTestRenderer.act(() => {
      renderer.root.findByProps({ accessibilityLabel: 'ml' }).props.onPress();
    });
    await ReactTestRenderer.act(async () => {
      renderer.root
        .findByProps({ accessibilityLabel: 'Lưu thuốc' })
        .props.onPress();
      await Promise.resolve();
      await Promise.resolve();
    });

    expect(createMedication).toHaveBeenCalledWith(
      'access-token',
      22,
      expect.objectContaining({ doseQuantity: 1.5, doseUnit: 'ML' }),
      undefined,
    );
    expect((createMedication as jest.Mock).mock.calls[0][2].startDate).toBe(
      todayLocalIsoDate(),
    );
  });

  it('omits both optional dose fields when quantity is blank', async () => {
    const renderer = await openMedicationEditor();
    await ReactTestRenderer.act(() => {
      renderer.root
        .findByProps({ accessibilityLabel: 'Tên thuốc *' })
        .props.onChangeText('Thuốc chỉ ghi liều bằng chữ');
    });
    await ReactTestRenderer.act(async () => {
      renderer.root
        .findByProps({ accessibilityLabel: 'Lưu thuốc' })
        .props.onPress();
      await Promise.resolve();
      await Promise.resolve();
    });

    const payload = (createMedication as jest.Mock).mock.calls[0][2];
    expect(payload.doseQuantity).toBeUndefined();
    expect(payload.doseUnit).toBeUndefined();
  });
});
