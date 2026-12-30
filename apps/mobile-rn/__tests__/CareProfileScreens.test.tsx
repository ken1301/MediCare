import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import {
  getFamilyDetail,
  getMyFamilies,
  getReceivedInvitations,
} from '../src/api/family';
import {
  getHealthProfileById,
  updateHealthProfile,
} from '../src/api/healthProfile';
import { getMedications, getTodayMedicationLogs } from '../src/api/medication';
import { getVaccinations } from '../src/api/vaccination';
import { getGrowthChart, getGrowthRecords } from '../src/api/growth';
import { getAppointments } from '../src/api/appointment';
import { FamilyScreen } from '../src/screens/FamilyScreen';
import { MedicalProfileScreen } from '../src/screens/MedicalProfileScreen';
import { MedicationScreen } from '../src/screens/MedicationScreen';
import { VaccinationScreen } from '../src/screens/VaccinationScreen';
import { GrowthScreen } from '../src/screens/GrowthScreen';
import { AppointmentScreen } from '../src/screens/AppointmentScreen';
import { getColors } from '../src/theme/tokens';

jest.mock('../src/api/family', () => ({
  getFamilyDetail: jest.fn(),
  getMyFamilies: jest.fn(),
  getReceivedInvitations: jest.fn(),
}));
jest.mock('../src/api/healthProfile', () => ({
  getHealthProfileById: jest.fn(),
  getMyHealthProfile: jest.fn(),
  updateHealthProfile: jest.fn(),
}));
jest.mock('../src/api/medication', () => ({
  getMedications: jest.fn(),
  getTodayMedicationLogs: jest.fn(),
  checkInMedication: jest.fn(),
  createMedication: jest.fn(),
  updateMedication: jest.fn(),
}));
jest.mock('../src/api/vaccination', () => ({
  getVaccinations: jest.fn(),
  administerDose: jest.fn(),
  createVaccination: jest.fn(),
}));
jest.mock('../src/api/growth', () => ({
  getGrowthChart: jest.fn(),
  getGrowthRecords: jest.fn(),
  addGrowthRecord: jest.fn(),
}));
jest.mock('../src/api/appointment', () => ({
  getAppointments: jest.fn(),
  createAppointment: jest.fn(),
  cancelAppointment: jest.fn(),
  completeAppointment: jest.fn(),
}));

const colors = getColors('light');
const page = (content: unknown[]) => ({ content });

describe('family care-profile selection', () => {
  beforeEach(() => {
    jest.clearAllMocks();
    (getMyFamilies as jest.Mock).mockResolvedValue([
      { id: 4, name: 'Gia đình thử', memberCount: 2, myRole: 'OWNER' },
    ]);
    (getReceivedInvitations as jest.Mock).mockResolvedValue([]);
    (getFamilyDetail as jest.Mock).mockResolvedValue({
      id: 4,
      name: 'Gia đình thử',
      members: [
        { id: 1, fullName: 'Chưa có hồ sơ', role: 'MEMBER' },
        {
          id: 2,
          profileId: 9,
          fullName: 'Người thân',
          role: 'MEMBER',
          isEditable: false,
        },
      ],
    });
  });

  it('verifies profile read access before selecting a read-only family member', async () => {
    (getHealthProfileById as jest.Mock).mockResolvedValue({
      id: 9,
      fullName: 'Người thân',
    });
    const onSelectCareProfile = jest.fn();
    let renderer: ReactTestRenderer.ReactTestRenderer;
    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <FamilyScreen
          accessToken="access-token"
          activeFamilyId={4}
          colors={colors}
          sessionUserId={7}
          onSelectCareProfile={onSelectCareProfile}
        />,
      );
    });
    const unavailableMember = renderer!.root.findAll(
      node =>
        typeof node.props.accessibilityLabel === 'string' &&
        node.props.accessibilityLabel.startsWith('Chưa có hồ sơ,'),
    )[0];
    expect(unavailableMember.props.onPress).toBeUndefined();
    const memberButton = renderer!.root.findAll(
      node =>
        node.props.accessibilityRole === 'button' &&
        typeof node.props.accessibilityLabel === 'string' &&
        node.props.accessibilityLabel.startsWith('Người thân,'),
    )[0];
    await ReactTestRenderer.act(async () => memberButton.props.onPress());
    expect(getHealthProfileById).toHaveBeenCalledWith('access-token', 9, 4);
    expect(onSelectCareProfile).toHaveBeenCalledWith({
      profileId: 9,
      fullName: 'Người thân',
      canEdit: false,
      familyId: 4,
      familyName: 'Gia đình thử',
      sessionUserId: 7,
    });
  });

  it('does not select a profile when the read check fails', async () => {
    (getHealthProfileById as jest.Mock).mockRejectedValue(
      new Error('forbidden'),
    );
    const onSelectCareProfile = jest.fn();
    let renderer: ReactTestRenderer.ReactTestRenderer;
    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <FamilyScreen
          accessToken="access-token"
          colors={colors}
          sessionUserId={7}
          onSelectCareProfile={onSelectCareProfile}
        />,
      );
    });
    const memberButton = renderer!.root.findAll(
      node =>
        typeof node.props.accessibilityLabel === 'string' &&
        node.props.accessibilityLabel.startsWith('Người thân,'),
    )[0];
    await ReactTestRenderer.act(async () => memberButton.props.onPress());
    expect(onSelectCareProfile).not.toHaveBeenCalled();
    expect(
      renderer!.root.findAllByProps({ children: 'Không thể chọn hồ sơ này.' }),
    ).not.toHaveLength(0);
  });
});

describe('read-only family profile screens', () => {
  beforeEach(() => {
    jest.clearAllMocks();
    (getMedications as jest.Mock).mockResolvedValue(
      page([{ id: 1, medicineName: 'Thuốc thử', timeSlots: [] }]),
    );
    (getTodayMedicationLogs as jest.Mock).mockResolvedValue([
      {
        id: 2,
        medicineName: 'Thuốc thử',
        status: 'PENDING',
        scheduledTime: '09:00',
      },
    ]);
    (getVaccinations as jest.Mock).mockResolvedValue(
      page([
        {
          id: 3,
          vaccineName: 'Vắc-xin thử',
          doses: [{ id: 4, doseNumber: 1, status: 'PENDING' }],
        },
      ]),
    );
    (getGrowthRecords as jest.Mock).mockResolvedValue(page([]));
    (getGrowthChart as jest.Mock).mockResolvedValue(page([]));
    (getAppointments as jest.Mock).mockResolvedValue(
      page([
        {
          id: 5,
          healthProfileId: 9,
          status: 'SCHEDULED',
          appointmentDate: '2099-01-01T09:00:00',
        },
      ]),
    );
    (getHealthProfileById as jest.Mock).mockResolvedValue({
      id: 9,
      fullName: 'Người thân',
      dateOfBirth: '2000-01-01',
      gender: 'OTHER',
    });
  });

  it('hides medication check-in/create/edit and shows the selected profile', async () => {
    let renderer: ReactTestRenderer.ReactTestRenderer;
    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <MedicationScreen
          accessToken="access-token"
          colors={colors}
          profileId={9}
          familyId={4}
          profileName="Người thân"
          canEdit={false}
        />,
      );
    });
    expect(
      renderer!.root.findAllByProps({
        accessibilityLabel: 'Đánh dấu đã uống Thuốc thử',
      }),
    ).toHaveLength(0);
    expect(
      renderer!.root.findAllByProps({
        accessibilityLabel: 'Chỉnh sửa Thuốc thử',
      }),
    ).toHaveLength(0);
    expect(
      renderer!.root.findAllByProps({
        accessibilityLabel: 'Nhập tay lịch uống thuốc',
      }),
    ).toHaveLength(0);
    expect(
      renderer!.root.findAllByProps({ children: 'Chỉ xem' }),
    ).not.toHaveLength(0);
    expect(getMedications).toHaveBeenCalledWith('access-token', 9, 4);
  });

  it('hides vaccination, growth, appointment and medical-profile mutations', async () => {
    const screens = [
      <VaccinationScreen
        key="v"
        accessToken="access-token"
        colors={colors}
        profileId={9}
        familyId={4}
        canEdit={false}
      />,
      <GrowthScreen
        key="g"
        accessToken="access-token"
        colors={colors}
        profileId={9}
        familyId={4}
        canEdit={false}
        onBack={jest.fn()}
      />,
      <AppointmentScreen
        key="a"
        accessToken="access-token"
        colors={colors}
        profileId={9}
        familyId={4}
        canEdit={false}
        onBack={jest.fn()}
      />,
      <MedicalProfileScreen
        key="m"
        accessToken="access-token"
        colors={colors}
        profileId={9}
        familyId={4}
        canEdit={false}
        onBack={jest.fn()}
      />,
    ];
    const renderers: ReactTestRenderer.ReactTestRenderer[] = [];
    for (const screen of screens) {
      await ReactTestRenderer.act(async () => {
        renderers.push(ReactTestRenderer.create(screen));
      });
    }
    const [vaccination, growth, appointment, medical] = renderers;
    expect(
      vaccination.root.findAllByProps({
        accessibilityLabel: 'Thêm lịch tiêm chủng',
      }),
    ).toHaveLength(0);
    expect(
      vaccination.root.findAllByProps({
        accessibilityLabel: 'Đánh dấu đã tiêm mũi 1',
      }),
    ).toHaveLength(0);
    expect(
      growth.root.findAllByProps({ accessibilityLabel: 'Thêm chỉ số' }),
    ).toHaveLength(0);
    expect(
      growth.root.findAllByProps({
        children: 'Hồ sơ này chỉ xem. Người quản lý hồ sơ chưa ghi chỉ số nào.',
      }),
    ).not.toHaveLength(0);
    expect(
      appointment.root.findAllByProps({ accessibilityLabel: 'Thêm lịch hẹn' }),
    ).toHaveLength(0);
    expect(
      appointment.root.findAllByProps({
        accessibilityLabel: 'Đánh dấu lịch hẹn đã khám',
      }),
    ).toHaveLength(0);
    expect(
      medical.root.findAllByProps({ accessibilityLabel: 'Chỉnh sửa hồ sơ' }),
    ).toHaveLength(0);
    expect(getHealthProfileById).toHaveBeenCalledWith('access-token', 9, 4);
  });

  it('uses picker-friendly birthday text but submits a validated ISO date for editable profile', async () => {
    (updateHealthProfile as jest.Mock).mockResolvedValue({
      id: 9,
      fullName: 'Người thân',
      dateOfBirth: '2000-01-02',
      gender: 'OTHER',
    });
    let renderer: ReactTestRenderer.ReactTestRenderer;
    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <MedicalProfileScreen
          accessToken="access-token"
          colors={colors}
          profileId={9}
          familyId={4}
          canEdit
          onBack={jest.fn()}
        />,
      );
    });
    await ReactTestRenderer.act(async () => {
      renderer!.root
        .findByProps({ accessibilityLabel: 'Chỉnh sửa hồ sơ' })
        .props.onPress();
    });
    await ReactTestRenderer.act(async () => {
      renderer!.root
        .findByProps({ accessibilityLabel: 'Ngày sinh' })
        .props.onChangeText('31/02/2020');
    });
    await ReactTestRenderer.act(async () => {
      renderer!.root
        .findByProps({ accessibilityLabel: 'Lưu hồ sơ' })
        .props.onPress();
    });
    expect(updateHealthProfile).not.toHaveBeenCalled();
    await ReactTestRenderer.act(async () => {
      renderer!.root
        .findByProps({ accessibilityLabel: 'Ngày sinh' })
        .props.onChangeText('02/01/2000');
    });
    await ReactTestRenderer.act(async () => {
      renderer!.root
        .findByProps({ accessibilityLabel: 'Lưu hồ sơ' })
        .props.onPress();
    });
    expect(updateHealthProfile).toHaveBeenCalledWith(
      'access-token',
      9,
      expect.objectContaining({ dateOfBirth: '2000-01-02' }),
      4,
    );
  });
});
