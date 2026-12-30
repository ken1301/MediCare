import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import { ActivityIndicator, TextInput } from 'react-native';
import { getDashboardOverview } from '../src/api/dashboard';
import { getDoctorBookings } from '../src/api/booking';
import {
  getFamilyDetail,
  getMyFamilies,
  getReceivedInvitations,
} from '../src/api/family';
import { getMedications, getTodayMedicationLogs } from '../src/api/medication';
import { getNotifications } from '../src/api/notifications';
import { HomeScreen } from '../src/screens/HomeScreen';
import { FamilyScreen } from '../src/screens/FamilyScreen';
import { MedicationScreen } from '../src/screens/MedicationScreen';
import { NotificationScreen } from '../src/screens/NotificationScreen';
import { ProfileScreen } from '../src/screens/ProfileScreen';
import {
  displayIsoDate,
  todayLocalIsoDate,
} from '../src/screens/localCalendarDate';
import { getColors } from '../src/theme/tokens';
import type { AuthSession } from '../src/api/auth';

jest.mock('../src/api/dashboard', () => ({
  getDashboardOverview: jest.fn(),
}));

jest.mock('../src/api/booking', () => ({
  getDoctorBookings: jest.fn(),
}));

jest.mock('../src/api/family', () => ({
  getFamilyDetail: jest.fn(),
  getMyFamilies: jest.fn(),
  getReceivedInvitations: jest.fn(),
}));

jest.mock('../src/api/medication', () => ({
  getMedications: jest.fn(),
  getTodayMedicationLogs: jest.fn(),
}));

jest.mock('../src/api/notifications', () => ({
  getNotifications: jest.fn(),
}));

jest.mock('../src/auth/sessionManager', () => ({
  logoutStoredSession: jest.fn().mockResolvedValue(undefined),
}));

const colors = getColors('light');

const userSession: AuthSession = {
  accessToken: 'access-token',
  refreshToken: 'refresh-token',
  user: {
    id: 7,
    email: 'user@rn-local.example.test',
    fullName: 'Người dùng local',
    role: 'USER',
  },
};

describe('P0 screen component states', () => {
  afterEach(() => jest.clearAllMocks());

  it('keeps Home in a loading state until dashboard and family requests finish', async () => {
    (getDashboardOverview as jest.Mock).mockReturnValue(new Promise(() => {}));
    (getMyFamilies as jest.Mock).mockReturnValue(new Promise(() => {}));
    let renderer: ReactTestRenderer.ReactTestRenderer;

    await ReactTestRenderer.act(() => {
      renderer = ReactTestRenderer.create(
        <HomeScreen
          colors={colors}
          accessToken="access-token"
          displayName="Người dùng local"
          role="USER"
          onOpenFamily={jest.fn()}
          onOpenNotifications={jest.fn()}
          onOpenMedicine={jest.fn()}
          onOpenAppointment={jest.fn()}
          onOpenVaccination={jest.fn()}
          onOpenBooking={jest.fn()}
        />,
      );
    });

    expect(renderer!.root.findAllByType(ActivityIndicator)).toHaveLength(1);
  });

  it('shows real Home context without claiming a medical all-clear', async () => {
    (getDashboardOverview as jest.Mock).mockResolvedValue({
      todayTasks: [],
      tomorrowTasks: [],
      unreadNotifications: 0,
    });
    (getMyFamilies as jest.Mock).mockResolvedValue([
      { id: 3, name: 'Gia đình RN', memberCount: 2, myRole: 'OWNER' },
    ]);
    (getFamilyDetail as jest.Mock).mockResolvedValue({
      id: 3,
      name: 'Gia đình RN',
      members: [{ id: 7, fullName: 'Người dùng local', role: 'OWNER' }],
    });
    const onOpenFamily = jest.fn();
    let renderer: ReactTestRenderer.ReactTestRenderer;

    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <HomeScreen
          accessToken="access-token"
          colors={colors}
          displayName="Người dùng local"
          activeFamilyId={3}
          profileId={12}
          profileName="Bé Na"
          role="USER"
          onOpenFamily={onOpenFamily}
          onOpenNotifications={jest.fn()}
          onOpenMedicine={jest.fn()}
          onOpenAppointment={jest.fn()}
          onOpenVaccination={jest.fn()}
          onOpenBooking={jest.fn()}
        />,
      );
    });

    expect(getDashboardOverview).toHaveBeenCalledWith('access-token', 12, 3);
    expect(
      renderer!.root.findAllByProps({ children: 'Hôm nay của Bé Na' }),
    ).not.toHaveLength(0);
    expect(
      renderer!.root.findAllByProps({ children: 'Bé Na' }),
    ).not.toHaveLength(0);
    expect(renderer!.root.findAllByProps({ children: 'BN' })).not.toHaveLength(
      0,
    );
    expect(getFamilyDetail).not.toHaveBeenCalled();
    expect(
      renderer!.root.findAllByProps({
        children: 'Hôm nay chưa có lịch',
      }),
    ).not.toHaveLength(0);
    expect(
      renderer!.root.findAllByProps({ children: 'Mọi thứ đều ổn' }),
    ).toHaveLength(0);
    // The context card is the shared person switcher.
    const familyLink = renderer!.root.findByProps({
      accessibilityLabel: 'Đang chăm sóc Bé Na, Gia đình RN. Đổi người',
    });
    await ReactTestRenderer.act(() => familyLink.props.onPress());
    expect(onOpenFamily).toHaveBeenCalledTimes(1);
  });

  it('does not claim a family is active before the user selects one', async () => {
    (getMyFamilies as jest.Mock).mockResolvedValue([
      { id: 3, name: 'Gia đình RN', memberCount: 2, myRole: 'OWNER' },
    ]);
    (getDashboardOverview as jest.Mock).mockResolvedValue({
      todayTasks: [],
      tomorrowTasks: [],
      unreadNotifications: 0,
    });
    let renderer: ReactTestRenderer.ReactTestRenderer;
    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <HomeScreen
          accessToken="access-token"
          colors={colors}
          displayName="Người dùng local"
          profileId={12}
          role="USER"
          onOpenFamily={jest.fn()}
          onOpenNotifications={jest.fn()}
          onOpenMedicine={jest.fn()}
          onOpenAppointment={jest.fn()}
          onOpenVaccination={jest.fn()}
          onOpenBooking={jest.fn()}
        />,
      );
    });
    expect(getDashboardOverview).toHaveBeenCalledWith(
      'access-token',
      12,
      undefined,
    );
    expect(
      renderer!.root.findAllByProps({ children: 'Hồ sơ cá nhân' }),
    ).not.toHaveLength(0);
    expect(
      renderer!.root.findAllByProps({ children: 'Gia đình RN' }),
    ).toHaveLength(0);
  });

  it('reveals the full daily agenda and only routes tasks for the active profile', async () => {
    (getMyFamilies as jest.Mock).mockResolvedValue([]);
    (getDashboardOverview as jest.Mock).mockResolvedValue({
      todayTasks: Array.from({ length: 5 }, (_, index) => ({
        type: 'MEDICATION',
        title: `Lịch thuốc ${index + 1}`,
        referenceId: index + 1,
        profileId: 12,
      })),
      tomorrowTasks: [
        { type: 'APPOINTMENT', title: 'Lịch hồ sơ khác', profileId: 13 },
      ],
      unreadNotifications: 0,
    });
    const onOpenMedicine = jest.fn();
    const onOpenAppointment = jest.fn();
    let renderer!: ReactTestRenderer.ReactTestRenderer;
    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <HomeScreen
          colors={colors}
          accessToken="access-token"
          displayName="Người dùng local"
          profileId={12}
          role="USER"
          onOpenFamily={jest.fn()}
          onOpenNotifications={jest.fn()}
          onOpenMedicine={onOpenMedicine}
          onOpenAppointment={onOpenAppointment}
          onOpenVaccination={jest.fn()}
          onOpenBooking={jest.fn()}
        />,
      );
    });
    expect(
      renderer.root.findAllByProps({ children: 'Lịch thuốc 5' }),
    ).toHaveLength(0);
    await ReactTestRenderer.act(() => {
      renderer.root
        .findByProps({ accessibilityLabel: 'Xem thêm 1 mục' })
        .props.onPress();
    });
    await ReactTestRenderer.act(() => {
      renderer.root
        .findByProps({ accessibilityLabel: 'Lịch thuốc 5. Lịch thuốc' })
        .props.onPress();
    });
    expect(onOpenMedicine).toHaveBeenCalledTimes(1);
    await ReactTestRenderer.act(() => {
      renderer.root
        .findByProps({ accessibilityLabel: 'Ngày mai, 1 mục' })
        .props.onPress();
    });
    expect(
      renderer.root.findAllByProps({ children: 'Lịch hồ sơ khác' }),
    ).not.toHaveLength(0);
    expect(
      renderer.root.findAllByProps({
        accessibilityLabel: 'Lịch hồ sơ khác. Lịch hẹn',
      }),
    ).toHaveLength(0);
    expect(onOpenAppointment).not.toHaveBeenCalled();
  });

  it('asks for a new family selection when the active family is no longer accessible', async () => {
    (getMyFamilies as jest.Mock).mockResolvedValue([]);
    let renderer!: ReactTestRenderer.ReactTestRenderer;
    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <HomeScreen
          colors={colors}
          accessToken="access-token"
          displayName="Người dùng local"
          activeFamilyId={3}
          profileId={12}
          role="USER"
          onOpenFamily={jest.fn()}
          onOpenNotifications={jest.fn()}
          onOpenMedicine={jest.fn()}
          onOpenAppointment={jest.fn()}
          onOpenVaccination={jest.fn()}
          onOpenBooking={jest.fn()}
        />,
      );
    });
    expect(getDashboardOverview).not.toHaveBeenCalled();
    expect(
      renderer.root.findAllByProps({
        children: 'Hãy chọn lại gia đình để xem lịch chăm sóc.',
      }),
    ).not.toHaveLength(0);
  });

  it('gives DOCTOR a booking overview and a direct queue action', async () => {
    (getDoctorBookings as jest.Mock).mockResolvedValue({
      content: [
        { id: 1, status: 'PENDING' },
        { id: 2, status: 'ACTIVE' },
      ],
    });
    const onOpenBooking = jest.fn();
    let renderer: ReactTestRenderer.ReactTestRenderer;

    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <HomeScreen
          accessToken="access-token"
          colors={colors}
          displayName="Bác sĩ thử nghiệm"
          role="DOCTOR"
          onOpenFamily={jest.fn()}
          onOpenNotifications={jest.fn()}
          onOpenMedicine={jest.fn()}
          onOpenAppointment={jest.fn()}
          onOpenVaccination={jest.fn()}
          onOpenBooking={onOpenBooking}
        />,
      );
    });

    expect(getDoctorBookings).toHaveBeenCalledWith('access-token');
    expect(getMyFamilies).not.toHaveBeenCalled();
    expect(
      renderer!.root.findAllByProps({ children: '1 yêu cầu đang chờ' }),
    ).not.toHaveLength(0);
    const queueButton = renderer!.root.findByProps({
      accessibilityLabel: 'Mở hàng đợi booking',
    });
    await ReactTestRenderer.act(() => queueButton.props.onPress());
    expect(onOpenBooking).toHaveBeenCalledTimes(1);
  });

  it('counts pending DOCTOR bookings beyond the first page', async () => {
    (getDoctorBookings as jest.Mock)
      .mockResolvedValueOnce({
        content: [{ id: 1, status: 'ACTIVE' }],
        totalPages: 2,
      })
      .mockResolvedValueOnce({
        content: [{ id: 31, status: 'PENDING' }],
        totalPages: 2,
      });
    let renderer: ReactTestRenderer.ReactTestRenderer;

    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <HomeScreen
          accessToken="access-token"
          colors={colors}
          displayName="Bác sĩ thử nghiệm"
          role="DOCTOR"
          onOpenFamily={jest.fn()}
          onOpenNotifications={jest.fn()}
          onOpenMedicine={jest.fn()}
          onOpenAppointment={jest.fn()}
          onOpenVaccination={jest.fn()}
          onOpenBooking={jest.fn()}
        />,
      );
    });

    expect(getDoctorBookings).toHaveBeenNthCalledWith(1, 'access-token');
    expect(getDoctorBookings).toHaveBeenNthCalledWith(2, 'access-token', 1);
    expect(
      renderer!.root.findAllByProps({ children: '1 yêu cầu đang chờ' }),
    ).not.toHaveLength(0);
  });

  it('keeps today and tomorrow separate and identifies the type of each task', async () => {
    (getDashboardOverview as jest.Mock).mockResolvedValue({
      todayTasks: [
        {
          type: 'MEDICATION',
          title: 'Vitamin D',
          time: '2026-10-07T09:00:00+07:00',
          memberName: 'Bé Na',
          referenceId: 1,
        },
        {
          type: 'APPOINTMENT',
          title: 'Khám nhi',
          time: '2026-10-07T14:00:00+07:00',
          memberName: 'Bé Na',
          referenceId: 2,
        },
        {
          type: 'VACCINATION',
          title: 'Cúm mùa (Mũi 1)',
          time: '2026-10-07T00:00:00+07:00',
          memberName: 'Bé Na',
          referenceId: 3,
        },
      ],
      tomorrowTasks: [
        {
          type: 'MEDICATION',
          title: 'Canxi',
          time: '2026-10-08T09:00:00+07:00',
          memberName: 'Bé Na',
          referenceId: 4,
        },
      ],
      unreadNotifications: 0,
    });
    (getMyFamilies as jest.Mock).mockResolvedValue([]);
    let renderer: ReactTestRenderer.ReactTestRenderer;

    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <HomeScreen
          colors={colors}
          accessToken="access-token"
          displayName="Người dùng local"
          role="USER"
          onOpenFamily={jest.fn()}
          onOpenNotifications={jest.fn()}
          onOpenMedicine={jest.fn()}
          onOpenAppointment={jest.fn()}
          onOpenVaccination={jest.fn()}
          onOpenBooking={jest.fn()}
        />,
      );
    });

    expect(
      renderer!.root.findAllByProps({
        children: 'Tiêm chủng · Bé Na',
      }),
    ).not.toHaveLength(0);
    const tomorrow = renderer!.root.findByProps({
      accessibilityLabel: 'Ngày mai, 1 mục',
    });
    expect(renderer!.root.findAllByProps({ children: 'Canxi' })).toHaveLength(
      0,
    );
    await ReactTestRenderer.act(() => tomorrow.props.onPress());
    expect(
      renderer!.root.findAllByProps({ children: 'Canxi' }),
    ).not.toHaveLength(0);
    expect(
      renderer!.root.findAllByProps({ children: 'Vitamin D' }),
    ).toHaveLength(0);
  });

  it('renders the Family empty state after an empty synthetic fixture response', async () => {
    (getMyFamilies as jest.Mock).mockResolvedValue([]);
    (getReceivedInvitations as jest.Mock).mockResolvedValue([]);
    let renderer: ReactTestRenderer.ReactTestRenderer;

    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <FamilyScreen colors={colors} accessToken="access-token" />,
      );
    });

    expect(renderer!.root.findAllByType(ActivityIndicator)).toHaveLength(0);
    expect(
      renderer!.root.findAllByProps({ children: 'Chưa có gia đình' }),
    ).not.toHaveLength(0);
  });

  it('keeps Family form validation inline when the create form is submitted empty', async () => {
    (getMyFamilies as jest.Mock).mockResolvedValue([]);
    (getReceivedInvitations as jest.Mock).mockResolvedValue([]);
    let renderer: ReactTestRenderer.ReactTestRenderer;

    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <FamilyScreen colors={colors} accessToken="access-token" />,
      );
    });

    const createButton = renderer!.root.findByProps({
      accessibilityLabel: 'Tạo gia đình',
    });
    expect(createButton).toBeDefined();

    await ReactTestRenderer.act(() => {
      createButton!.props.onPress();
    });
    expect(renderer!.root.findByType(TextInput).props.accessibilityLabel).toBe(
      'Tên gia đình',
    );

    const confirmLabel = renderer!.root.findAllByProps({
      children: 'Xác nhận',
    })[0];
    const confirmButton = confirmLabel?.parent?.parent?.parent;
    expect(confirmButton).toBeDefined();
    await ReactTestRenderer.act(() => {
      confirmButton!.props.onPress();
    });
    expect(
      renderer!.root.findAllByProps({
        children: 'Vui lòng nhập tên gia đình.',
      }),
    ).not.toHaveLength(0);
  });

  it('exposes an accessible family selector for each loaded family', async () => {
    (getMyFamilies as jest.Mock).mockResolvedValue([
      { id: 3, name: 'Gia đình RN', memberCount: 2, myRole: 'OWNER' },
    ]);
    (getReceivedInvitations as jest.Mock).mockResolvedValue([]);
    (getFamilyDetail as jest.Mock).mockResolvedValue({
      id: 3,
      name: 'Gia đình RN',
      members: [],
    });
    let renderer: ReactTestRenderer.ReactTestRenderer;

    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <FamilyScreen colors={colors} accessToken="access-token" />,
      );
    });

    expect(
      renderer!.root.findAllByProps({
        accessibilityLabel: 'Chọn gia đình Gia đình RN',
      }),
    ).not.toHaveLength(0);
  });

  it('selects the first family in shared context when no family is active', async () => {
    (getMyFamilies as jest.Mock).mockResolvedValue([
      { id: 3, name: 'Gia đình A', memberCount: 2, myRole: 'OWNER' },
      { id: 4, name: 'Gia đình B', memberCount: 1, myRole: 'MEMBER' },
    ]);
    (getReceivedInvitations as jest.Mock).mockResolvedValue([]);
    (getFamilyDetail as jest.Mock).mockImplementation(async (_token, id) => ({
      id,
      name: id === 3 ? 'Gia đình A' : 'Gia đình B',
      members: [],
    }));
    const onSelectFamilyId = jest.fn();
    let renderer: ReactTestRenderer.ReactTestRenderer;

    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <FamilyScreen
          accessToken="access-token"
          activeFamilyId={null}
          colors={colors}
          onSelectFamilyId={onSelectFamilyId}
        />,
      );
    });

    expect(onSelectFamilyId).toHaveBeenCalledTimes(1);
    expect(onSelectFamilyId).toHaveBeenCalledWith(3);
    expect(
      renderer!.root.findByProps({
        accessibilityLabel: 'Chọn gia đình Gia đình A',
      }).props.accessibilityState,
    ).toEqual({ selected: true });
    expect(
      renderer!.root.findByProps({
        accessibilityLabel: 'Chọn gia đình Gia đình B',
      }).props.accessibilityState,
    ).toEqual({ selected: false });
  });

  it('shows only members of the selected family and their permitted profile state', async () => {
    (getMyFamilies as jest.Mock).mockResolvedValue([
      { id: 3, name: 'Gia đình A', memberCount: 2, myRole: 'OWNER' },
      { id: 4, name: 'Gia đình B', memberCount: 1, myRole: 'MEMBER' },
    ]);
    (getReceivedInvitations as jest.Mock).mockResolvedValue([]);
    (getFamilyDetail as jest.Mock).mockImplementation(async (_token, id) => ({
      id,
      name: id === 3 ? 'Gia đình A' : 'Gia đình B',
      members:
        id === 3
          ? [
              {
                id: null,
                profileId: 21,
                fullName: 'Bé An',
                role: 'YOUNGER',
                isChild: true,
                isEditable: true,
              },
              { id: 12, fullName: 'Người thân', role: 'MEMBER' },
            ]
          : [
              {
                id: 13,
                profileId: 23,
                fullName: 'Bà Bình',
                role: 'MEMBER',
                isEditable: false,
              },
            ],
    }));
    let renderer: ReactTestRenderer.ReactTestRenderer;

    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <FamilyScreen colors={colors} accessToken="access-token" />,
      );
    });

    expect(
      renderer!.root.findAllByProps({
        accessibilityLabel: 'Bé An, Em, Có thể xem và chỉnh sửa hồ sơ',
      }),
    ).not.toHaveLength(0);
    expect(
      renderer!.root.findAllByProps({
        accessibilityLabel: 'Người thân, Thành viên, Chưa có hồ sơ có thể xem',
      }),
    ).not.toHaveLength(0);
    expect(renderer!.root.findAllByProps({ children: 'Bà Bình' })).toHaveLength(
      0,
    );

    const familyB = renderer!.root.findByProps({
      accessibilityLabel: 'Chọn gia đình Gia đình B',
    });
    await ReactTestRenderer.act(async () => familyB.props.onPress());
    expect(
      renderer!.root.findAllByProps({
        accessibilityLabel: 'Bà Bình, Thành viên, Có thể xem hồ sơ',
      }),
    ).not.toHaveLength(0);
    expect(renderer!.root.findAllByProps({ children: 'Bé An' })).toHaveLength(
      0,
    );
  });

  it('distinguishes same-name accounts and counts dependent profiles separately', async () => {
    (getMyFamilies as jest.Mock).mockResolvedValue([
      { id: 3, name: 'Gia đình A', memberCount: 2, myRole: 'OWNER' },
    ]);
    (getReceivedInvitations as jest.Mock).mockResolvedValue([]);
    (getFamilyDetail as jest.Mock).mockResolvedValue({
      id: 3,
      name: 'Gia đình A',
      members: [
        {
          id: 11,
          user: { id: 1, email: 'one@rn-local.example.test' },
          fullName: 'Khoa Vu',
          role: 'OWNER',
        },
        {
          id: 12,
          user: { id: 2, email: 'two@rn-local.example.test' },
          fullName: 'Khoa Vu',
          role: 'OWNER',
        },
        {
          id: null,
          profileId: 21,
          fullName: 'Bé Na',
          role: 'MEMBER',
          isChild: true,
        },
      ],
    });
    let renderer: ReactTestRenderer.ReactTestRenderer;

    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <FamilyScreen colors={colors} accessToken="access-token" />,
      );
    });

    expect(
      renderer!.root.findAll(node =>
        String(
          Array.isArray(node.props.children)
            ? node.props.children.join('')
            : node.props.children ?? '',
        ).includes('2 tài khoản'),
      ),
    ).not.toHaveLength(0);
    expect(
      renderer!.root.findAll(
        node =>
          Array.isArray(node.props.children) &&
          node.props.children.join('') === '3 người',
      ),
    ).not.toHaveLength(0);
    expect(
      renderer!.root.findAllByProps({ children: 'on…@rn-local.example.test' }),
    ).not.toHaveLength(0);
    expect(
      renderer!.root.findAllByProps({ children: 'tw…@rn-local.example.test' }),
    ).not.toHaveLength(0);
    expect(
      renderer!.root.findAllByProps({ children: 'Bé Na' }),
    ).not.toHaveLength(0);
  });

  it('opens the selected family and propagates a successful family switch', async () => {
    (getMyFamilies as jest.Mock).mockResolvedValue([
      { id: 3, name: 'Gia đình A', memberCount: 2, myRole: 'OWNER' },
      { id: 4, name: 'Gia đình B', memberCount: 3, myRole: 'MEMBER' },
    ]);
    (getReceivedInvitations as jest.Mock).mockResolvedValue([]);
    (getFamilyDetail as jest.Mock).mockImplementation(async (_token, id) => ({
      id,
      name: id === 3 ? 'Gia đình A' : 'Gia đình B',
      members: [],
    }));
    const onSelectFamilyId = jest.fn();
    let renderer: ReactTestRenderer.ReactTestRenderer;

    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <FamilyScreen
          accessToken="access-token"
          activeFamilyId={4}
          colors={colors}
          onSelectFamilyId={onSelectFamilyId}
        />,
      );
    });

    expect(getFamilyDetail).toHaveBeenCalledWith('access-token', 4);
    const familyA = renderer!.root.findByProps({
      accessibilityLabel: 'Chọn gia đình Gia đình A',
    });
    await ReactTestRenderer.act(async () => familyA.props.onPress());
    expect(onSelectFamilyId).toHaveBeenCalledWith(3);
  });

  it('renders an inline Home error state when the dashboard request fails', async () => {
    (getDashboardOverview as jest.Mock).mockRejectedValue(
      new Error('synthetic dashboard failure'),
    );
    (getMyFamilies as jest.Mock).mockResolvedValue([]);
    let renderer: ReactTestRenderer.ReactTestRenderer;

    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <HomeScreen
          colors={colors}
          accessToken="access-token"
          displayName="Người dùng local"
          role="USER"
          onOpenFamily={jest.fn()}
          onOpenNotifications={jest.fn()}
          onOpenMedicine={jest.fn()}
          onOpenAppointment={jest.fn()}
          onOpenVaccination={jest.fn()}
          onOpenBooking={jest.fn()}
        />,
      );
    });

    expect(
      renderer!.root.findAllByProps({
        children: 'Không thể tải tổng quan sức khỏe.',
      }),
    ).not.toHaveLength(0);
    expect(
      renderer!.root.findAllByProps({
        accessibilityLabel: 'Thử tải lại lịch hôm nay',
      }),
    ).not.toHaveLength(0);
  });

  it('renders Notification empty state after a successful page load', async () => {
    (getNotifications as jest.Mock).mockResolvedValue({
      content: [],
      page: 0,
      size: 20,
      totalElements: 0,
      totalPages: 0,
      last: true,
    });
    let renderer: ReactTestRenderer.ReactTestRenderer;

    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <NotificationScreen
          colors={colors}
          accessToken="access-token"
          onBack={jest.fn()}
        />,
      );
    });

    expect(
      renderer!.root.findAllByProps({ children: 'Không có thông báo nào' }),
    ).not.toHaveLength(0);
  });

  it('renders a notification list item from the paged contract', async () => {
    (getNotifications as jest.Mock).mockResolvedValue({
      content: [
        {
          id: 9,
          title: 'Lịch hẹn mới',
          message: 'Bạn có một lịch hẹn cần xác nhận.',
          type: 'APPOINTMENT',
          isRead: false,
          createdAt: '2026-09-23T08:00:00Z',
        },
      ],
      page: 0,
      size: 20,
      totalElements: 1,
      totalPages: 1,
      last: true,
    });
    let renderer: ReactTestRenderer.ReactTestRenderer;

    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <NotificationScreen
          colors={colors}
          accessToken="access-token"
          onBack={jest.fn()}
        />,
      );
    });

    expect(
      renderer!.root.findAllByProps({
        accessibilityLabel: 'Lịch hẹn mới. Bạn có một lịch hẹn cần xác nhận.',
      }),
    ).not.toHaveLength(0);
  });

  it('renders the Medication profile guard without making a request', async () => {
    let renderer: ReactTestRenderer.ReactTestRenderer;

    await ReactTestRenderer.act(() => {
      renderer = ReactTestRenderer.create(
        <MedicationScreen colors={colors} accessToken="access-token" />,
      );
    });

    expect(
      renderer!.root.findAllByProps({ children: 'Chưa có hồ sơ sức khỏe' }),
    ).not.toHaveLength(0);
    expect(getMedications).not.toHaveBeenCalled();
    expect(getTodayMedicationLogs).not.toHaveBeenCalled();
  });

  it('defaults a new medication schedule to the local calendar day', async () => {
    (getMedications as jest.Mock).mockResolvedValue({ content: [] });
    (getTodayMedicationLogs as jest.Mock).mockResolvedValue([]);
    let renderer: ReactTestRenderer.ReactTestRenderer;

    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <MedicationScreen
          colors={colors}
          accessToken="access-token"
          profileId={7}
        />,
      );
    });
    await ReactTestRenderer.act(() => {
      renderer!.root
        .findByProps({ accessibilityLabel: 'Nhập tay lịch uống thuốc' })
        .props.onPress();
    });
    await ReactTestRenderer.act(() => {
      renderer!.root
        .findByProps({ accessibilityLabel: 'Thêm chi tiết' })
        .props.onPress();
    });

    expect(
      renderer!.root.findByProps({ accessibilityLabel: 'Ngày bắt đầu *' }).props
        .value,
    ).toBe(displayIsoDate(todayLocalIsoDate()));
  });

  it('only exposes doctor verification action to the USER role', async () => {
    let userRenderer: ReactTestRenderer.ReactTestRenderer;
    await ReactTestRenderer.act(() => {
      userRenderer = ReactTestRenderer.create(
        <ProfileScreen
          colors={colors}
          session={userSession}
          onLoggedOut={jest.fn()}
          onOpenMedicalProfile={jest.fn()}
          onOpenBooking={jest.fn()}
          onOpenDoctorVerification={jest.fn()}
        />,
      );
    });
    expect(
      userRenderer!.root.findAllByProps({
        accessibilityLabel: 'Mở xác thực bác sĩ',
      }),
    ).not.toHaveLength(0);

    const doctorSession: AuthSession = {
      ...userSession,
      user: { ...userSession.user, role: 'DOCTOR' },
    };
    let doctorRenderer: ReactTestRenderer.ReactTestRenderer;
    await ReactTestRenderer.act(() => {
      doctorRenderer = ReactTestRenderer.create(
        <ProfileScreen
          colors={colors}
          session={doctorSession}
          onLoggedOut={jest.fn()}
          onOpenMedicalProfile={jest.fn()}
          onOpenBooking={jest.fn()}
          onOpenDoctorVerification={jest.fn()}
        />,
      );
    });
    expect(
      doctorRenderer!.root.findAllByProps({
        accessibilityLabel: 'Mở xác thực bác sĩ',
      }),
    ).toHaveLength(0);
  });
});
