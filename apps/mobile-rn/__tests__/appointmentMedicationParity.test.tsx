import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import { Alert } from 'react-native';
import {
  assignAppointmentMember,
  cancelAppointment,
  completeAppointment,
  getAppointments,
  updateAppointment,
  updateAppointmentResultNotes,
} from '../src/api/appointment';
import { getFamilyDetail } from '../src/api/family';
import {
  completeMedication,
  deleteMedication,
  getMedications,
  getTodayMedicationLogs,
} from '../src/api/medication';
import { AppointmentScreen } from '../src/screens/AppointmentScreen';
import { MedicationScreen } from '../src/screens/MedicationScreen';
import { getColors } from '../src/theme/tokens';

jest.mock('../src/api/appointment', () => ({
  assignAppointmentMember: jest.fn(),
  cancelAppointment: jest.fn(),
  completeAppointment: jest.fn(),
  createAppointment: jest.fn(),
  getAppointments: jest.fn(),
  updateAppointment: jest.fn(),
  updateAppointmentResultNotes: jest.fn(),
}));

jest.mock('../src/api/family', () => ({ getFamilyDetail: jest.fn() }));

jest.mock('../src/api/medication', () => ({
  checkInMedication: jest.fn(),
  completeMedication: jest.fn(),
  createMedication: jest.fn(),
  deleteMedication: jest.fn(),
  getMedications: jest.fn(),
  getTodayMedicationLogs: jest.fn(),
  updateMedication: jest.fn(),
}));

const colors = getColors('light');
const appointment = {
  id: 17,
  healthProfileId: 23,
  hospitalName: 'City Clinic',
  doctorName: 'Dr. Linh',
  address: 'Main Street',
  appointmentDate: '2099-01-01T09:00:00.000Z',
  status: 'SCHEDULED',
  notes: 'Bring previous results',
};
const emptyPage = {
  content: [],
  page: 0,
  size: 30,
  totalElements: 0,
  totalPages: 0,
  last: true,
};

async function renderAppointment(canEdit = true) {
  let renderer!: ReactTestRenderer.ReactTestRenderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(
      <AppointmentScreen
        accessToken="token"
        colors={colors}
        familyId={9}
        onBack={() => {}}
        profileId={23}
        canEdit={canEdit}
      />,
    );
    await Promise.resolve();
    await Promise.resolve();
  });
  return renderer;
}

async function renderMedication(canEdit = true) {
  let renderer!: ReactTestRenderer.ReactTestRenderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(
      <MedicationScreen
        accessToken="token"
        colors={colors}
        profileId={23}
        canEdit={canEdit}
      />,
    );
    await Promise.resolve();
    await Promise.resolve();
  });
  return renderer;
}

describe('appointment and medication mutation parity', () => {
  beforeEach(() => {
    jest.clearAllMocks();
    (getAppointments as jest.Mock).mockResolvedValue({
      ...emptyPage,
      size: 50,
      content: [appointment],
    });
    (getFamilyDetail as jest.Mock).mockResolvedValue({
      id: 9,
      name: 'Family',
      members: [
        { profileId: 23, fullName: 'Mai', role: 'OWNER', isEditable: true },
        { profileId: 24, fullName: 'Minh', role: 'MEMBER', isEditable: true },
        { profileId: 25, fullName: 'Lan', role: 'MEMBER', isEditable: false },
      ],
    });
    (getMedications as jest.Mock).mockResolvedValue({
      ...emptyPage,
      content: [
        {
          id: 31,
          healthProfileId: 23,
          medicineName: 'Vitamin D',
          frequency: 'ONCE_DAILY',
          startDate: '2026-11-05',
          status: 'ACTIVE',
          timeSlots: ['09:00'],
        },
      ],
    });
    (getTodayMedicationLogs as jest.Mock).mockResolvedValue([]);
    (assignAppointmentMember as jest.Mock).mockResolvedValue(appointment);
    (updateAppointment as jest.Mock).mockResolvedValue(appointment);
    (updateAppointmentResultNotes as jest.Mock).mockResolvedValue({
      ...appointment,
      status: 'COMPLETED',
      resultNotes: 'Ổn định',
    });
    (completeMedication as jest.Mock).mockResolvedValue(undefined);
    (deleteMedication as jest.Mock).mockResolvedValue(undefined);
    (completeAppointment as jest.Mock).mockResolvedValue(appointment);
  });

  it('does not offer personal mutations on a confirmed doctor booking', async () => {
    (getAppointments as jest.Mock).mockResolvedValue({
      ...emptyPage,
      content: [{ ...appointment, bookingId: 35 }],
    });
    const view = await renderAppointment();
    const labels = view.root
      .findAll(node => Boolean(node.props.accessibilityLabel))
      .map(node => node.props.accessibilityLabel)
      .join(' ');
    expect(labels).not.toMatch(
      /Chỉnh sửa lịch hẹn|Chuyển lịch hẹn|Hủy lịch hẹn|Đánh dấu lịch hẹn đã khám|Ghi kết quả khám/,
    );
    expect(JSON.stringify(view.toJSON())).toContain('Lịch do bác sĩ xác nhận');
  });

  it('edits an appointment note and keeps the platform date picker available', async () => {
    const renderer = await renderAppointment();
    await ReactTestRenderer.act(() => {
      renderer.root
        .findByProps({
          accessibilityLabel: 'Chỉnh sửa lịch hẹn tại City Clinic',
        })
        .props.onPress();
    });

    expect(
      renderer.root.findByProps({ accessibilityLabel: 'Chọn Ngày hẹn' }),
    ).toBeTruthy();
    await ReactTestRenderer.act(() => {
      renderer.root
        .findByProps({ accessibilityLabel: 'Ghi chú' })
        .props.onChangeText('Bring updated test results');
    });
    await ReactTestRenderer.act(async () => {
      renderer.root
        .findByProps({ accessibilityLabel: 'Lưu thay đổi lịch hẹn' })
        .props.onPress();
      await Promise.resolve();
      await Promise.resolve();
    });

    expect(updateAppointment).toHaveBeenCalledWith(
      'token',
      17,
      expect.objectContaining({ notes: 'Bring updated test results' }),
      9,
    );
  });

  it('assigns an appointment only to a family profile marked editable', async () => {
    const renderer = await renderAppointment();
    await ReactTestRenderer.act(() => {
      renderer.root
        .findByProps({
          accessibilityLabel: 'Chuyển lịch hẹn City Clinic sang hồ sơ khác',
        })
        .props.onPress();
    });
    await ReactTestRenderer.act(() => {
      renderer.root
        .findByProps({ accessibilityLabel: 'Chọn hồ sơ Minh' })
        .props.onPress();
    });
    await ReactTestRenderer.act(async () => {
      renderer.root
        .findByProps({
          accessibilityLabel: 'Chuyển lịch hẹn sang hồ sơ đã chọn',
        })
        .props.onPress();
      await Promise.resolve();
      await Promise.resolve();
    });

    expect(assignAppointmentMember).toHaveBeenCalledWith('token', 17, 24, 9);
    expect(
      renderer.root.findAllByProps({ accessibilityLabel: 'Chọn hồ sơ Lan' }),
    ).toHaveLength(0);
  });

  it('hides the result editor and the done button before the visit day', async () => {
    const renderer = await renderAppointment();
    expect(
      renderer.root.findAllByProps({
        accessibilityLabel: 'Ghi kết quả khám tại City Clinic',
      }),
    ).toHaveLength(0);
    expect(
      renderer.root.findAllByProps({
        accessibilityLabel: 'Đánh dấu lịch hẹn đã khám',
      }),
    ).toHaveLength(0);
  });

  it('saves examination result and warns that saving completes a scheduled visit', async () => {
    const today = new Date();
    today.setHours(8, 0, 0, 0);
    (getAppointments as jest.Mock).mockResolvedValue({
      ...emptyPage,
      size: 50,
      content: [{ ...appointment, appointmentDate: today.toISOString() }],
    });
    const renderer = await renderAppointment();
    await ReactTestRenderer.act(() =>
      renderer.root
        .findByProps({ accessibilityLabel: 'Ghi kết quả khám tại City Clinic' })
        .props.onPress(),
    );
    expect(
      renderer.root.findAllByProps({
        children: 'Lưu kết quả sẽ hoàn tất lịch hẹn này.',
      }),
    ).not.toHaveLength(0);
    await ReactTestRenderer.act(() =>
      renderer.root
        .findByProps({ accessibilityLabel: 'Nội dung kết quả khám' })
        .props.onChangeText('Ổn định'),
    );
    await ReactTestRenderer.act(async () => {
      renderer.root
        .findByProps({ accessibilityLabel: 'Lưu kết quả khám' })
        .props.onPress();
      await Promise.resolve();
      await Promise.resolve();
    });
    expect(updateAppointmentResultNotes).toHaveBeenCalledWith(
      'token',
      17,
      'Ổn định',
      9,
    );
  });

  it('cancels an appointment only after the user confirms', async () => {
    (cancelAppointment as jest.Mock).mockResolvedValue(undefined);
    const renderer = await renderAppointment();
    const cancelButton = () =>
      renderer.root.findByProps({
        accessibilityLabel: 'Hủy lịch hẹn tại City Clinic',
      });
    let choice = 'Giữ lịch';
    const alertSpy = jest
      .spyOn(Alert, 'alert')
      .mockImplementation((_title, _message, buttons) => {
        buttons?.find(button => button.text === choice)?.onPress?.();
      });

    await ReactTestRenderer.act(async () => {
      cancelButton().props.onPress();
      await Promise.resolve();
    });
    expect(alertSpy).toHaveBeenCalledTimes(1);
    expect(cancelAppointment).not.toHaveBeenCalled();

    choice = 'Hủy lịch';
    await ReactTestRenderer.act(async () => {
      cancelButton().props.onPress();
      await Promise.resolve();
      await Promise.resolve();
    });
    expect(cancelAppointment).toHaveBeenCalledWith('token', 17, 9);
    alertSpy.mockRestore();
  });

  it('hides appointment mutations when the selected role is read-only', async () => {
    const renderer = await renderAppointment(false);

    expect(
      renderer.root.findAllByProps({
        accessibilityLabel: 'Chỉnh sửa lịch hẹn tại City Clinic',
      }),
    ).toHaveLength(0);
    expect(getFamilyDetail).not.toHaveBeenCalled();
  });

  it('completes an active medication plan and refreshes its state', async () => {
    const renderer = await renderMedication();
    await ReactTestRenderer.act(() => {
      renderer.root
        .findByProps({ accessibilityLabel: 'Thêm lựa chọn cho Vitamin D' })
        .props.onPress();
    });
    await ReactTestRenderer.act(async () => {
      renderer.root
        .findByProps({ accessibilityLabel: 'Hoàn tất Vitamin D' })
        .props.onPress();
      await Promise.resolve();
      await Promise.resolve();
    });

    expect(completeMedication).toHaveBeenCalledWith('token', 31, undefined);
    expect(getMedications).toHaveBeenCalledTimes(2);
  });

  it('asks for confirmation before deleting a medication plan', async () => {
    const renderer = await renderMedication();
    await ReactTestRenderer.act(() => {
      renderer.root
        .findByProps({ accessibilityLabel: 'Thêm lựa chọn cho Vitamin D' })
        .props.onPress();
    });
    const alertSpy = jest
      .spyOn(Alert, 'alert')
      .mockImplementation((_title, _message, buttons) => {
        buttons?.find(button => button.text === 'Xóa')?.onPress?.();
      });

    await ReactTestRenderer.act(async () => {
      renderer.root
        .findByProps({ accessibilityLabel: 'Xóa Vitamin D' })
        .props.onPress();
      await Promise.resolve();
      await Promise.resolve();
    });

    expect(alertSpy).toHaveBeenCalled();
    expect(deleteMedication).toHaveBeenCalledWith('token', 31, undefined);
    alertSpy.mockRestore();
  });

  it('hides medication plan actions for a read-only profile', async () => {
    const renderer = await renderMedication(false);
    await ReactTestRenderer.act(() => {
      renderer.root
        .findByProps({ accessibilityLabel: 'Xem chi tiết Vitamin D' })
        .props.onPress();
    });

    expect(
      renderer.root.findAllByProps({
        accessibilityLabel: 'Hoàn tất Vitamin D',
      }),
    ).toHaveLength(0);
    expect(
      renderer.root.findAllByProps({ accessibilityLabel: 'Xóa Vitamin D' }),
    ).toHaveLength(0);
  });
});
