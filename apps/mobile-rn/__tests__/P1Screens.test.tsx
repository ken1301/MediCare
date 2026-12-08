import React from 'react';
import { Text } from 'react-native';
import ReactTestRenderer from 'react-test-renderer';
import { createAppointment, getAppointments } from '../src/api/appointment';
import { getGrowthChart, getGrowthRecords } from '../src/api/growth';
import {
  administerDose,
  createVaccination,
  getVaccinations,
  updateScheduledDose,
} from '../src/api/vaccination';
import { AppointmentScreen } from '../src/screens/AppointmentScreen';
import { GrowthScreen } from '../src/screens/GrowthScreen';
import { VaccinationScreen } from '../src/screens/VaccinationScreen';
import {
  displayIsoDate,
  todayLocalIsoDate,
} from '../src/screens/localCalendarDate';
import { getColors } from '../src/theme/tokens';

jest.mock('../src/api/appointment', () => ({
  cancelAppointment: jest.fn(),
  completeAppointment: jest.fn(),
  createAppointment: jest.fn(),
  getAppointments: jest.fn(),
}));

jest.mock('../src/api/growth', () => ({
  addGrowthRecord: jest.fn(),
  getGrowthChart: jest.fn(),
  getGrowthRecords: jest.fn(),
}));

jest.mock('../src/api/vaccination', () => ({
  administerDose: jest.fn(),
  createVaccination: jest.fn(),
  getVaccinations: jest.fn(),
  updateScheduledDose: jest.fn(),
}));

const colors = getColors('light');
const page = <T,>(content: T[]) => ({
  content,
  page: 0,
  size: 50,
  totalElements: content.length,
  totalPages: content.length ? 1 : 0,
  last: true,
});

describe('P1 screen source states', () => {
  afterEach(() => jest.clearAllMocks());

  it('keeps vaccination behind the selected health-profile guard', async () => {
    let renderer: ReactTestRenderer.ReactTestRenderer;

    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <VaccinationScreen
          colors={colors}
          accessToken="access-token"
          profileId={null}
          onBack={jest.fn()}
        />,
      );
    });

    expect(
      renderer!.root.findAllByProps({
        children: 'Hoàn tất hồ sơ sức khỏe để theo dõi tiêm chủng.',
      }),
    ).not.toHaveLength(0);
    expect(getVaccinations).not.toHaveBeenCalled();
  });

  it('renders the vaccination loading state while the paged request is pending', async () => {
    (getVaccinations as jest.Mock).mockReturnValue(new Promise(() => {}));
    let renderer: ReactTestRenderer.ReactTestRenderer;

    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <VaccinationScreen
          colors={colors}
          accessToken="access-token"
          profileId={7}
          onBack={jest.fn()}
        />,
      );
    });

    expect(
      renderer!.root.findByProps({
        accessibilityLabel: 'Đang tải lịch tiêm chủng',
      }),
    ).toBeTruthy();
  });

  it('keeps vaccination history visible and retries the same page after a load-more error', async () => {
    const first = {
      id: 1,
      healthProfileId: 7,
      vaccineName: 'Bản ghi đầu',
      doses: [],
    };
    const second = {
      id: 2,
      healthProfileId: 7,
      vaccineName: 'Bản ghi tiếp theo',
      doses: [],
    };
    (getVaccinations as jest.Mock)
      .mockResolvedValueOnce({
        ...page([first]),
        totalElements: 2,
        totalPages: 2,
        last: false,
      })
      .mockRejectedValueOnce(new Error('synthetic page failure'))
      .mockResolvedValueOnce({ ...page([first, second]), page: 1 });
    let renderer!: ReactTestRenderer.ReactTestRenderer;
    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <VaccinationScreen
          colors={colors}
          accessToken="access-token"
          profileId={7}
          familyId={3}
        />,
      );
    });
    const loadMore = () =>
      renderer.root
        .findByProps({ accessibilityLabel: 'Tải thêm lịch tiêm' })
        .props.onPress();
    await ReactTestRenderer.act(async () => loadMore());
    expect(
      renderer.root.findAllByProps({ children: first.vaccineName }),
    ).not.toHaveLength(0);
    expect(
      renderer.root.findAllByProps({
        children: 'Không thể tải thêm lịch tiêm.',
      }),
    ).not.toHaveLength(0);
    await ReactTestRenderer.act(async () => loadMore());
    expect(getVaccinations).toHaveBeenNthCalledWith(2, 'access-token', 7, 3, 1);
    expect(getVaccinations).toHaveBeenNthCalledWith(3, 'access-token', 7, 3, 1);
    expect(
      renderer.root.findAll(
        node =>
          typeof node.type === 'string' &&
          node.props.children === first.vaccineName,
      ),
    ).toHaveLength(1);
    expect(
      renderer.root.findAllByProps({ children: second.vaccineName }),
    ).not.toHaveLength(0);
    expect(
      renderer.root.findAllByProps({
        accessibilityLabel: 'Tải thêm lịch tiêm',
      }),
    ).toHaveLength(0);
  });

  it('requires review and a valid actual date before recording a vaccine dose', async () => {
    (getVaccinations as jest.Mock).mockResolvedValue(
      page([
        {
          id: 3,
          healthProfileId: 7,
          vaccineName: 'Vắc-xin thử nghiệm',
          doses: [{ id: 12, doseNumber: 1, status: 'PENDING' }],
        },
      ]),
    );
    jest.mocked(administerDose).mockResolvedValue({
      id: 3,
      healthProfileId: 7,
      vaccineName: 'Vắc-xin thử nghiệm',
      doses: [
        {
          id: 12,
          doseNumber: 1,
          status: 'COMPLETED',
          dateAdministered: '2026-01-01',
        },
      ],
    });
    let renderer: ReactTestRenderer.ReactTestRenderer;
    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <VaccinationScreen
          colors={colors}
          accessToken="access-token"
          profileId={7}
          onBack={jest.fn()}
        />,
      );
    });

    await ReactTestRenderer.act(async () => {
      renderer!.root
        .findByProps({ accessibilityLabel: 'Đánh dấu đã tiêm mũi 1' })
        .props.onPress();
    });
    expect(administerDose).not.toHaveBeenCalled();
    await ReactTestRenderer.act(async () => {
      renderer!.root
        .findByProps({ accessibilityLabel: 'Ngày đã tiêm mũi 1 *' })
        .props.onChangeText('31/02/2026');
    });
    await ReactTestRenderer.act(async () => {
      renderer!.root
        .findByProps({ accessibilityLabel: 'Xác nhận đã tiêm mũi 1' })
        .props.onPress();
    });
    expect(administerDose).not.toHaveBeenCalled();
    await ReactTestRenderer.act(async () => {
      renderer!.root
        .findByProps({ accessibilityLabel: 'Ngày đã tiêm mũi 1 *' })
        .props.onChangeText('01/01/2026');
    });
    await ReactTestRenderer.act(async () => {
      renderer!.root
        .findByProps({ accessibilityLabel: 'Xác nhận đã tiêm mũi 1' })
        .props.onPress();
    });
    expect(administerDose).toHaveBeenCalledWith(
      'access-token',
      12,
      {
        dateAdministered: '2026-01-01',
        location: undefined,
        notes: undefined,
      },
      undefined,
    );
  });

  it('reschedules an upcoming dose in the selected family and keeps the returned record visible', async () => {
    const dose = {
      id: 12,
      doseNumber: 1,
      status: 'PENDING' as const,
      scheduledDate: '2030-01-01',
      location: 'Phòng khám thử nghiệm',
    };
    const record = {
      id: 3,
      healthProfileId: 7,
      vaccineName: 'Vắc-xin thử nghiệm',
      doses: [dose],
    };
    jest.mocked(getVaccinations).mockResolvedValue(page([record]));
    jest.mocked(updateScheduledDose).mockResolvedValue({
      ...record,
      doses: [{ ...dose, scheduledDate: '2030-12-31' }],
    });
    let renderer!: ReactTestRenderer.ReactTestRenderer;
    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <VaccinationScreen
          accessToken="access-token"
          colors={colors}
          profileId={7}
          familyId={3}
        />,
      );
    });
    await ReactTestRenderer.act(() => {
      renderer.root
        .findByProps({ accessibilityLabel: 'Đổi lịch mũi 1' })
        .props.onPress();
    });
    const dateField = () =>
      renderer.root.findByProps({ accessibilityLabel: 'Ngày dự kiến mũi 1 *' });
    const save = () =>
      renderer.root
        .findByProps({ accessibilityLabel: 'Lưu lịch mũi 1' })
        .props.onPress();
    expect(dateField().props.value).toBe('01/01/2030');
    await ReactTestRenderer.act(() =>
      dateField().props.onChangeText('01/01/2020'),
    );
    await ReactTestRenderer.act(async () => save());
    expect(updateScheduledDose).not.toHaveBeenCalled();
    await ReactTestRenderer.act(() =>
      dateField().props.onChangeText('31/12/2030'),
    );
    await ReactTestRenderer.act(async () => save());
    expect(updateScheduledDose).toHaveBeenCalledWith(
      'access-token',
      12,
      {
        scheduledDate: '2030-12-31',
        location: dose.location,
        notes: undefined,
      },
      3,
    );
    expect(
      renderer.root.findAllByProps({ children: '31/12/2030' }),
    ).not.toHaveLength(0);
  });

  it('shows a local scheduled date and sends backend LocalDate only after validation', async () => {
    (getVaccinations as jest.Mock).mockResolvedValue(page([]));
    (createVaccination as jest.Mock).mockResolvedValue({ id: 3 });
    let renderer: ReactTestRenderer.ReactTestRenderer;
    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <VaccinationScreen
          colors={colors}
          accessToken="access-token"
          profileId={7}
          onBack={jest.fn()}
        />,
      );
    });
    await ReactTestRenderer.act(async () => {
      renderer!.root
        .findByProps({ accessibilityLabel: 'Thêm lịch tiêm chủng' })
        .props.onPress();
    });
    expect(
      renderer!.root.findByProps({ accessibilityLabel: 'Ngày dự kiến *' }).props
        .value,
    ).toMatch(/^\d{2}\/\d{2}\/\d{4}$/);
    await ReactTestRenderer.act(async () => {
      renderer!.root
        .findByProps({ accessibilityLabel: 'Tên vắc-xin *' })
        .props.onChangeText('Vắc-xin thử nghiệm');
    });
    await ReactTestRenderer.act(async () => {
      renderer!.root
        .findByProps({ accessibilityLabel: 'Ngày dự kiến *' })
        .props.onChangeText('31/02/2030');
    });
    await ReactTestRenderer.act(async () => {
      renderer!.root
        .findByProps({ accessibilityLabel: 'Lưu lịch tiêm' })
        .props.onPress();
    });
    expect(createVaccination).not.toHaveBeenCalled();
    await ReactTestRenderer.act(async () => {
      renderer!.root
        .findByProps({ accessibilityLabel: 'Ngày dự kiến *' })
        .props.onChangeText('31/12/2030');
    });
    await ReactTestRenderer.act(async () => {
      renderer!.root
        .findByProps({ accessibilityLabel: 'Lưu lịch tiêm' })
        .props.onPress();
    });
    expect(createVaccination).toHaveBeenCalledWith(
      'access-token',
      7,
      expect.objectContaining({
        vaccineName: 'Vắc-xin thử nghiệm',
        date: '2030-12-31',
        status: 'PENDING',
      }),
      undefined,
    );
  });

  it('renders a pending vaccination action from the paged contract', async () => {
    (getVaccinations as jest.Mock).mockResolvedValue(
      page([
        {
          id: 1,
          healthProfileId: 7,
          vaccineName: 'Hexaxim',
          totalDoses: 2,
          doses: [
            {
              id: 11,
              doseNumber: 1,
              scheduledDate: '2026-10-01',
              status: 'PENDING',
            },
          ],
        },
      ]),
    );
    let renderer: ReactTestRenderer.ReactTestRenderer;

    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <VaccinationScreen
          colors={colors}
          accessToken="access-token"
          profileId={7}
          onBack={jest.fn()}
        />,
      );
    });

    expect(
      renderer!.root.findAllByProps({
        accessibilityLabel: 'Đánh dấu đã tiêm mũi 1',
      }),
    ).not.toHaveLength(0);
  });

  it('keeps growth records behind the selected health-profile guard', async () => {
    let renderer: ReactTestRenderer.ReactTestRenderer;

    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <GrowthScreen
          colors={colors}
          accessToken="access-token"
          profileId={null}
          onBack={jest.fn()}
        />,
      );
    });

    expect(
      renderer!.root.findAllByProps({ children: 'Chưa có chỉ số' }),
    ).not.toHaveLength(0);
    expect(getGrowthRecords).not.toHaveBeenCalled();
    expect(getGrowthChart).not.toHaveBeenCalled();
  });

  it('defaults a new growth record to the local calendar day', async () => {
    (getGrowthRecords as jest.Mock).mockResolvedValue(page([]));
    (getGrowthChart as jest.Mock).mockResolvedValue(page([]));
    let renderer: ReactTestRenderer.ReactTestRenderer;

    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <GrowthScreen
          colors={colors}
          accessToken="access-token"
          profileId={7}
          onBack={jest.fn()}
        />,
      );
    });
    await ReactTestRenderer.act(() => {
      renderer!.root
        .findByProps({ accessibilityLabel: 'Thêm chỉ số' })
        .props.onPress();
    });

    expect(
      renderer!.root.findByProps({ accessibilityLabel: 'Ngày ghi nhận *' })
        .props.value,
    ).toBe(displayIsoDate(todayLocalIsoDate()));
  });

  it('renders the bounded growth trend from records and chart points', async () => {
    (getGrowthRecords as jest.Mock).mockResolvedValue(
      page([
        {
          id: 1,
          recordDate: '2026-09-20',
          weightKg: 65,
          heightCm: 170,
        },
      ]),
    );
    (getGrowthChart as jest.Mock).mockResolvedValue(
      page([
        {
          recordDate: '2026-09-20',
          weightKg: 65,
          heightCm: 170,
        },
      ]),
    );
    let renderer: ReactTestRenderer.ReactTestRenderer;

    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <GrowthScreen
          colors={colors}
          accessToken="access-token"
          profileId={7}
          onBack={jest.fn()}
        />,
      );
    });

    expect(
      renderer!.root.findAllByProps({
        accessibilityLabel: 'Xu hướng tăng trưởng',
      }),
    ).not.toHaveLength(0);
    const texts = renderer!.root
      .findAllByType(Text)
      .map(node => [node.props.children].flat().join(''));
    expect(texts).toContain('Lần ghi nhận gần nhất');
    expect(texts).not.toContain('6 lần ghi nhận gần nhất');
  });

  it('filters appointment records to the selected health profile', async () => {
    (getAppointments as jest.Mock).mockResolvedValue(
      page([
        {
          id: 1,
          healthProfileId: 7,
          hospitalName: 'Bệnh viện được phép xem',
          appointmentDate: '2026-09-01T09:00:00Z',
          status: 'COMPLETED',
        },
        {
          id: 2,
          healthProfileId: 99,
          hospitalName: 'Hồ sơ khác không được xem',
          appointmentDate: '2026-09-02T09:00:00Z',
          status: 'COMPLETED',
        },
      ]),
    );
    let renderer: ReactTestRenderer.ReactTestRenderer;

    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <AppointmentScreen
          colors={colors}
          accessToken="access-token"
          profileId={7}
          onBack={jest.fn()}
        />,
      );
    });

    expect(
      renderer!.root.findAllByProps({ children: 'Bệnh viện được phép xem' }),
    ).not.toHaveLength(0);
    expect(
      renderer!.root.findAllByProps({
        children: 'Hồ sơ khác không được xem',
      }),
    ).toHaveLength(0);
  });

  it('validates readable local appointment input before sending an Instant', async () => {
    (getAppointments as jest.Mock).mockResolvedValue(page([]));
    (createAppointment as jest.Mock).mockResolvedValue({ id: 1 });
    let renderer: ReactTestRenderer.ReactTestRenderer;

    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <AppointmentScreen
          colors={colors}
          accessToken="access-token"
          profileId={7}
          onBack={jest.fn()}
        />,
      );
    });

    await ReactTestRenderer.act(async () => {
      renderer!.root
        .findByProps({ accessibilityLabel: 'Thêm lịch hẹn' })
        .props.onPress();
    });
    expect(
      renderer!.root.findAllByProps({
        accessibilityLabel: 'Thời gian (ISO 8601) *',
      }),
    ).toHaveLength(0);
    await ReactTestRenderer.act(async () => {
      renderer!.root
        .findByProps({ accessibilityLabel: 'Ngày hẹn *' })
        .props.onChangeText('31/02/2030');
    });
    await ReactTestRenderer.act(async () => {
      renderer!.root
        .findByProps({ accessibilityLabel: 'Lưu lịch hẹn' })
        .props.onPress();
    });
    expect(createAppointment).not.toHaveBeenCalled();
    expect(
      renderer!.root.findAllByProps({ accessibilityRole: 'alert' }),
    ).not.toHaveLength(0);

    await ReactTestRenderer.act(async () => {
      renderer!.root
        .findByProps({ accessibilityLabel: 'Ngày hẹn *' })
        .props.onChangeText('31/12/2030');
    });
    await ReactTestRenderer.act(async () => {
      renderer!.root
        .findByProps({ accessibilityLabel: 'Giờ hẹn *' })
        .props.onChangeText('09:30');
    });
    await ReactTestRenderer.act(async () => {
      renderer!.root
        .findByProps({ accessibilityLabel: 'Lưu lịch hẹn' })
        .props.onPress();
    });
    expect(createAppointment).toHaveBeenCalledWith(
      'access-token',
      expect.objectContaining({
        healthProfileId: 7,
        appointmentDate: new Date(2030, 11, 31, 9, 30).toISOString(),
      }),
      undefined,
    );
  });

  it('retries a recoverable P1 loading error', async () => {
    (getAppointments as jest.Mock)
      .mockRejectedValueOnce(new Error('temporary outage'))
      .mockResolvedValueOnce(page([]));
    let renderer: ReactTestRenderer.ReactTestRenderer;

    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <AppointmentScreen
          colors={colors}
          accessToken="access-token"
          profileId={7}
          onBack={jest.fn()}
        />,
      );
    });

    expect(
      renderer!.root.findAllByProps({
        children: 'Không thể tải lịch hẹn.',
      }),
    ).not.toHaveLength(0);
    await ReactTestRenderer.act(async () => {
      renderer!.root
        .findByProps({ accessibilityLabel: 'Thử tải lại' })
        .props.onPress();
    });
    expect(getAppointments).toHaveBeenCalledTimes(2);
    expect(
      renderer!.root.findAllByProps({ children: 'Chưa có lịch hẹn' }),
    ).not.toHaveLength(0);
  });
});
