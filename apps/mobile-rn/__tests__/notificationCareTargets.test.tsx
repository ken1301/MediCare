import React from 'react';
import { Text } from 'react-native';
import ReactTestRenderer from 'react-test-renderer';
import {
  getMedications,
  getTodayMedicationLogs,
  getMedicationLog,
} from '../src/api/medication';
import { getGrowthChart, getGrowthRecords } from '../src/api/growth';
import { GrowthScreen } from '../src/screens/GrowthScreen';
import { MedicationScreen } from '../src/screens/MedicationScreen';
import { getColors } from '../src/theme/tokens';

jest.mock('../src/api/medication', () => ({
  checkInMedication: jest.fn(),
  completeMedication: jest.fn(),
  createMedication: jest.fn(),
  deleteMedication: jest.fn(),
  getMedications: jest.fn(),
  getTodayMedicationLogs: jest.fn(),
  getMedicationLog: jest.fn(),
  updateMedication: jest.fn(),
}));

jest.mock('../src/api/growth', () => ({
  addGrowthRecord: jest.fn(),
  getGrowthChart: jest.fn(),
  getGrowthRecords: jest.fn(),
}));

const colors = getColors('light');

function recordPage<T>(content: T[], page = 0, totalPages = 1, last = true) {
  return {
    content,
    page,
    size: 50,
    totalElements: content.length,
    totalPages,
    last,
  };
}

function textContent(renderer: ReactTestRenderer.ReactTestRenderer) {
  return renderer.root
    .findAllByType(Text)
    .map(node => node.props.children)
    .flat(Infinity)
    .filter(value => typeof value === 'string' || typeof value === 'number')
    .join(' ')
    .replace(/\s+/g, ' ');
}

async function flush() {
  await Promise.resolve();
  await Promise.resolve();
}

describe('notification record targets', () => {
  beforeEach(() => {
    jest.clearAllMocks();
    jest.mocked(getMedications).mockResolvedValue(recordPage([]) as never);
    jest.mocked(getTodayMedicationLogs).mockResolvedValue([]);
    jest.mocked(getGrowthRecords).mockResolvedValue(recordPage([]) as never);
    jest.mocked(getGrowthChart).mockResolvedValue(recordPage([]) as never);
  });

  it('opens and marks the exact medication log in its family context', async () => {
    jest.mocked(getTodayMedicationLogs).mockResolvedValue([
      {
        id: 24,
        medicationId: 5,
        medicineName: 'Thuốc giả lập',
        scheduledTime: '2026-12-14T08:00:00Z',
        status: 'TAKEN',
      },
    ]);

    let renderer!: ReactTestRenderer.ReactTestRenderer;
    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <MedicationScreen
          accessToken="synthetic-token"
          colors={colors}
          profileId={71}
          familyId={6}
          profileName="Hồ sơ giả"
          familyName="Gia đình giả"
          notificationLogId={24}
        />,
      );
      await flush();
    });

    expect(getTodayMedicationLogs).toHaveBeenCalledWith(
      'synthetic-token',
      71,
      6,
    );
    expect(textContent(renderer)).toContain('Từ thông báo');
    expect(textContent(renderer)).toContain('Thuốc giả lập');
    await ReactTestRenderer.act(() => renderer.unmount());
  });

  it.each([71, 72])(
    'only shows an older dose when the response matches profile 71, got %i',
    async returnedProfile => {
      jest.mocked(getMedicationLog).mockResolvedValueOnce({
        id: 99,
        healthProfileId: returnedProfile,
        medicationId: 4,
        medicineName: 'QA history',
        scheduledTime: '2026-11-03T09:00:00Z',
        status: 'PENDING',
      });
      let view!: ReactTestRenderer.ReactTestRenderer;
      await ReactTestRenderer.act(async () => {
        view = ReactTestRenderer.create(
          <MedicationScreen
            accessToken="qa"
            colors={colors}
            profileId={71}
            familyId={6}
            notificationLogId={99}
            canEdit
          />,
        );
        await flush();
      });
      expect(getMedicationLog).toHaveBeenCalledWith('qa', 71, 99, 6);
      expect(textContent(view).includes('QA history')).toBe(
        returnedProfile === 71,
      );
      expect(textContent(view)).not.toContain('Đánh dấu đã uống');
      await ReactTestRenderer.act(() => view.unmount());
    },
  );

  it('shows a stale medication target and offers a retry without substituting another dose', async () => {
    jest.mocked(getTodayMedicationLogs).mockResolvedValue([
      {
        id: 24,
        medicationId: 5,
        medicineName: 'Liều khác',
        scheduledTime: '2026-12-14T08:00:00Z',
        status: 'TAKEN',
      },
    ]);

    let renderer!: ReactTestRenderer.ReactTestRenderer;
    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <MedicationScreen
          accessToken="synthetic-token"
          colors={colors}
          profileId={71}
          familyId={6}
          notificationLogId={999}
        />,
      );
      await flush();
    });

    expect(textContent(renderer)).toContain(
      'Không tìm thấy liều thuốc này trong lịch hôm nay',
    );
    expect(textContent(renderer)).toContain('Liều khác');
    expect(textContent(renderer)).not.toContain('Từ thông báo');
    await ReactTestRenderer.act(async () => {
      renderer.root
        .findByProps({ accessibilityLabel: 'Tải lại liều thuốc từ thông báo' })
        .props.onPress();
      await flush();
    });
    expect(getTodayMedicationLogs).toHaveBeenCalledTimes(2);
    await ReactTestRenderer.act(() => renderer.unmount());
  });

  it('searches later growth pages in the resolved family for the exact record', async () => {
    jest
      .mocked(getGrowthRecords)
      .mockResolvedValueOnce(
        recordPage(
          [{ id: 10, recordDate: '2026-12-10', weightKg: 10, heightCm: 80 }],
          0,
          2,
          false,
        ) as never,
      )
      .mockResolvedValueOnce(
        recordPage(
          [{ id: 81, recordDate: '2026-12-14', weightKg: 12, heightCm: 88 }],
          1,
          2,
          true,
        ) as never,
      );

    let renderer!: ReactTestRenderer.ReactTestRenderer;
    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <GrowthScreen
          accessToken="synthetic-token"
          colors={colors}
          profileId={71}
          familyId={6}
          profileName="Hồ sơ giả"
          familyName="Gia đình giả"
          notificationRecordId={81}
          onBack={jest.fn()}
        />,
      );
      await flush();
    });

    expect(getGrowthRecords).toHaveBeenNthCalledWith(
      1,
      'synthetic-token',
      71,
      6,
    );
    expect(getGrowthRecords).toHaveBeenNthCalledWith(
      2,
      'synthetic-token',
      71,
      6,
      1,
    );
    expect(textContent(renderer)).toContain('Từ thông báo');
    expect(textContent(renderer)).toContain('Hồ sơ giả · Gia đình giả');
    expect(textContent(renderer)).toContain('12 kg · 88 cm');
    await ReactTestRenderer.act(() => renderer.unmount());
  });

  it('shows a missing growth target instead of marking another record as the destination', async () => {
    jest
      .mocked(getGrowthRecords)
      .mockResolvedValue(
        recordPage([
          { id: 10, recordDate: '2026-12-10', weightKg: 10, heightCm: 80 },
        ]) as never,
      );

    let renderer!: ReactTestRenderer.ReactTestRenderer;
    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <GrowthScreen
          accessToken="synthetic-token"
          colors={colors}
          profileId={71}
          familyId={6}
          notificationRecordId={999}
          onBack={jest.fn()}
        />,
      );
      await flush();
    });

    expect(textContent(renderer)).toContain(
      'Không tìm thấy chỉ số tăng trưởng này',
    );
    expect(textContent(renderer)).toContain('10 kg · 80 cm');
    expect(textContent(renderer)).not.toContain('Từ thông báo');
    await ReactTestRenderer.act(() => renderer.unmount());
  });
});
