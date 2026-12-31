import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import {
  getDoctorBookings,
  getPatientBookings,
  getConsultationInbox,
} from '../src/api/booking';
import { getCommunityPosts, getMyCommunityGroups } from '../src/api/community';
import {
  getFamilyDetail,
  getMyFamilies,
  getReceivedInvitations,
  joinFamilyByQr,
} from '../src/api/family';
import { getMyHealthProfile } from '../src/api/healthProfile';
import { getMedications, getTodayMedicationLogs } from '../src/api/medication';
import { getNotifications } from '../src/api/notifications';
import type { AuthSession } from '../src/api/auth';
import { BottomTabBar } from '../src/components/BottomTabBar';
import { CommunityScreen } from '../src/screens/CommunityScreen';
import { FamilyScreen } from '../src/screens/FamilyScreen';
import { MessagesScreen } from '../src/screens/MessagesScreen';
import { MedicalProfileScreen } from '../src/screens/MedicalProfileScreen';
import { MedicationScreen } from '../src/screens/MedicationScreen';
import { NotificationScreen } from '../src/screens/NotificationScreen';
import { ProfileScreen } from '../src/screens/ProfileScreen';
import { getColors } from '../src/theme/tokens';
import { pickImageDocument } from '../src/native/documentPicker';

jest.mock('../src/api/family', () => ({
  createFamily: jest.fn(),
  getFamilyDetail: jest.fn(),
  getMyFamilies: jest.fn(),
  getReceivedInvitations: jest.fn(),
  handleFamilyInvitation: jest.fn(),
  joinFamilyByCode: jest.fn(),
  joinFamilyByQr: jest.fn(),
}));

jest.mock('../src/native/documentPicker', () => ({
  pickImageDocument: jest.fn(),
}));

jest.mock('../src/api/community', () => ({
  createCommunityPost: jest.fn(),
  createCommunityPostComment: jest.fn(),
  getCommunityGroupPreview: jest.fn().mockResolvedValue({ myRole: 'MEMBER' }),
  getCommunityPostComments: jest.fn(),
  getCommunityPosts: jest.fn(),
  getDiscoverCommunityGroups: jest.fn(),
  getMyCommunityGroups: jest.fn(),
  joinCommunityGroup: jest.fn(),
  reportCommunityComment: jest.fn(),
  reportCommunityPost: jest.fn(),
  toggleCommunityPostLike: jest.fn(),
}));

jest.mock('../src/api/articles', () => ({
  getArticles: jest.fn().mockResolvedValue({
    content: [],
    page: 0,
    size: 20,
    totalElements: 0,
    totalPages: 0,
    last: true,
  }),
}));

jest.mock('../src/api/booking', () => ({
  getDoctorBookings: jest.fn(),
  getPatientBookings: jest.fn(),
  getConsultationInbox: jest
    .fn()
    .mockResolvedValue({ content: [], last: true }),
}));

jest.mock('../src/api/healthProfile', () => ({
  getMyHealthProfile: jest.fn(),
  updateHealthProfile: jest.fn(),
}));

jest.mock('../src/api/medication', () => ({
  checkInMedication: jest.fn(),
  createMedication: jest.fn(),
  getMedications: jest.fn(),
  getTodayMedicationLogs: jest.fn(),
  updateMedication: jest.fn(),
}));

jest.mock('../src/api/notifications', () => ({
  getNotifications: jest.fn(),
  markAllNotificationsRead: jest.fn(),
  markNotificationRead: jest.fn(),
}));

jest.mock('../src/auth/sessionManager', () => ({
  logoutStoredSession: jest.fn().mockResolvedValue(undefined),
}));

const colors = getColors('light');
const emptyPage = {
  content: [],
  page: 0,
  size: 30,
  totalElements: 0,
  totalPages: 0,
  last: true,
};
const session: AuthSession = {
  accessToken: 'access-token',
  refreshToken: 'refresh-token',
  profileId: 7,
  isProfileComplete: true,
  user: {
    id: 2,
    email: 'patient@rn-local.example.test',
    fullName: 'RN Demo Patient',
    role: 'USER',
  },
};

describe('legacy visual hierarchy contracts', () => {
  afterEach(() => jest.clearAllMocks());

  it('keeps the compact five-tab shell and selected tab semantics', async () => {
    let renderer: ReactTestRenderer.ReactTestRenderer;
    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <BottomTabBar
          activeTab="community"
          colors={colors}
          onSelect={jest.fn()}
        />,
      );
    });

    expect(
      renderer!.root.findByProps({ accessibilityLabel: 'Cộng đồng' }).props
        .accessibilityState,
    ).toEqual({ selected: true });
    for (const label of [
      'Trang chủ',
      'Sức khỏe',
      'Tư vấn',
      'Cộng đồng',
      'Tài khoản',
    ]) {
      expect(
        renderer!.root.findByProps({ accessibilityLabel: label }).props
          .accessibilityRole,
      ).toBe('tab');
    }
  });

  it('keeps Family on the legacy three-section hierarchy', async () => {
    (getMyFamilies as jest.Mock).mockResolvedValue([
      {
        id: 1,
        name: 'Gia đình A',
        memberCount: 1,
        myRole: 'OWNER',
        ownerName: 'RN Demo Patient',
      },
    ]);
    (getReceivedInvitations as jest.Mock).mockResolvedValue([]);
    (getFamilyDetail as jest.Mock).mockResolvedValue({
      id: 1,
      name: 'Gia đình A',
      members: [],
    });
    const openMedicine = jest.fn();
    let renderer: ReactTestRenderer.ReactTestRenderer;

    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <FamilyScreen
          accessToken="access-token"
          colors={colors}
          onOpenMedicine={openMedicine}
        />,
      );
    });

    for (const label of ['Thành viên', 'Tủ thuốc', 'Trò chuyện']) {
      expect(
        renderer!.root.findByProps({ accessibilityLabel: label }).props
          .accessibilityRole,
      ).toBe('tab');
    }
    expect(
      renderer!.root.findAllByProps({ children: 'Gia đình' }),
    ).not.toHaveLength(0);

    await ReactTestRenderer.act(() => {
      renderer!.root
        .findByProps({ accessibilityLabel: 'Tủ thuốc' })
        .props.onPress();
    });
    expect(
      renderer!.root.findAllByProps({ children: 'Tủ thuốc gia đình' }),
    ).not.toHaveLength(0);
    await ReactTestRenderer.act(() => {
      renderer!.root
        .findByProps({ accessibilityLabel: 'Mở tủ thuốc' })
        .props.onPress();
    });
    expect(openMedicine).toHaveBeenCalledTimes(1);
  });

  it('joins a family using a selected QR image', async () => {
    (getMyFamilies as jest.Mock).mockResolvedValue([]);
    (getReceivedInvitations as jest.Mock).mockResolvedValue([]);
    (pickImageDocument as jest.Mock).mockResolvedValue({
      uri: 'content://demo/qr',
      name: 'qr.png',
      type: 'image/png',
    });
    (joinFamilyByQr as jest.Mock).mockResolvedValue({
      id: 3,
      name: 'Gia đình QR',
      members: [],
    });
    let renderer!: ReactTestRenderer.ReactTestRenderer;
    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <FamilyScreen accessToken="access-token" colors={colors} />,
      );
    });
    await ReactTestRenderer.act(async () =>
      renderer.root
        .findByProps({ accessibilityLabel: 'Tham gia gia đình bằng ảnh QR' })
        .props.onPress(),
    );
    expect(joinFamilyByQr).toHaveBeenCalledWith(
      'access-token',
      expect.objectContaining({ uri: 'content://demo/qr' }),
    );
  });

  it('opens joined groups first, keeps one post action, and preserves Cẩm nang', async () => {
    const joinedGroup = {
      id: 21,
      name: 'Chia sẻ kinh nghiệm Nhi khoa',
      description: 'Hỏi đáp về nhi khoa.',
      memberCount: 3,
      joined: true,
      category: 'Nhi khoa',
      isPrivate: false,
      isFrozen: false,
    };
    (getMyCommunityGroups as jest.Mock).mockResolvedValue({
      ...emptyPage,
      content: [joinedGroup],
      totalElements: 1,
      totalPages: 1,
    });
    (getCommunityPosts as jest.Mock).mockResolvedValue(emptyPage);
    let renderer: ReactTestRenderer.ReactTestRenderer;

    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <CommunityScreen
          accessToken="access-token"
          colors={colors}
          role="USER"
        />,
      );
    });

    expect(
      renderer!.root.findAllByProps({ children: 'Nhóm đã tham gia' }),
    ).not.toHaveLength(0);
    expect(
      renderer!.root.findAllByProps({ children: joinedGroup.name }),
    ).not.toHaveLength(0);
    await ReactTestRenderer.act(async () => {
      renderer!.root
        .findByProps({ accessibilityLabel: `Chọn nhóm ${joinedGroup.name}` })
        .props.onPress();
      await Promise.resolve();
    });
    expect(
      renderer!.root.findAllByProps({ children: 'Chưa có bài viết' }),
    ).not.toHaveLength(0);
    const composerButtons = renderer!.root
      .findAllByProps({ accessibilityLabel: 'Tạo bài viết' })
      .filter(
        node =>
          typeof node.type === 'function' && node.type.name === 'Pressable',
      );
    expect(composerButtons).toHaveLength(1);
    expect(composerButtons[0].props.accessibilityRole).toBe('button');
    const composerLabels = renderer!.root
      .findAllByProps({ children: 'Viết bài' })
      .filter(
        node => typeof node.type === 'function' && node.type.name === 'Text',
      );
    expect(composerLabels).toHaveLength(1);
    expect(
      renderer!.root.findAllByProps({ children: 'Tạo bài viết' }),
    ).toHaveLength(0);

    await ReactTestRenderer.act(async () => {
      renderer!.root
        .findByProps({ accessibilityLabel: 'Quay lại danh sách nhóm' })
        .props.onPress();
      await Promise.resolve();
    });
    await ReactTestRenderer.act(async () => {
      renderer!.root
        .findByProps({ accessibilityLabel: 'Cẩm nang' })
        .props.onPress();
      await Promise.resolve();
    });
    expect(
      renderer!.root.findAllByProps({
        accessibilityLabel: 'Khám phá hội nhóm',
      }),
    ).not.toHaveLength(0);
  });

  it('keeps Messages as the doctor consultation hub while AI Care is off', async () => {
    (getPatientBookings as jest.Mock).mockResolvedValue({
      ...emptyPage,
      content: [
        {
          id: 11,
          patientId: 2,
          patientFullName: 'RN Demo Patient',
          doctorId: 3,
          doctorFullName: 'RN Demo Doctor',
          requestType: 'ONLINE_CHAT',
          status: 'ACTIVE',
          note: 'Synthetic consultation',
        },
      ],
      totalElements: 1,
      totalPages: 1,
    });
    const openConsultation = jest.fn();
    let renderer: ReactTestRenderer.ReactTestRenderer;

    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <MessagesScreen
          accessToken="access-token"
          colors={colors}
          role="USER"
          onOpenConsultation={openConsultation}
        />,
      );
    });

    expect(renderer!.root.findAllByProps({ children: 'AI Care' })).toHaveLength(
      0,
    );
    expect(
      renderer!.root.findAllByProps({ children: 'BS. RN Demo Doctor' }),
    ).not.toHaveLength(0);
    await ReactTestRenderer.act(() => {
      renderer!.root
        .find(node =>
          String(node.props.accessibilityLabel ?? '').startsWith(
            'Mở tư vấn với RN Demo Doctor.',
          ),
        )
        .props.onPress();
    });
    expect(openConsultation).toHaveBeenCalledWith(
      expect.objectContaining({ id: 11 }),
    );
  });

  it('does not open consultation for offline or pending bookings', async () => {
    (getPatientBookings as jest.Mock).mockResolvedValue({
      ...emptyPage,
      content: [
        {
          id: 12,
          patientId: 2,
          patientFullName: 'RN Demo Patient',
          doctorId: 3,
          doctorFullName: 'RN Offline Doctor',
          requestType: 'OFFLINE_CLINIC',
          status: 'APPROVED',
          note: 'Synthetic clinic visit',
        },
        {
          id: 13,
          patientId: 2,
          patientFullName: 'RN Demo Patient',
          doctorId: 4,
          doctorFullName: 'RN Pending Doctor',
          requestType: 'ONLINE_CHAT',
          status: 'PENDING',
          note: 'Synthetic pending consultation',
          healthProfileName: 'Bé Na',
          contactFullName: 'RN Demo Patient',
        },
      ],
      totalElements: 2,
      totalPages: 1,
    });
    const openConsultation = jest.fn();
    let renderer: ReactTestRenderer.ReactTestRenderer;

    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <MessagesScreen
          accessToken="access-token"
          colors={colors}
          role="USER"
          onOpenConsultation={openConsultation}
        />,
      );
    });

    expect(
      renderer!.root.findAllByProps({
        accessibilityLabel: 'Mở tư vấn với RN Offline Doctor',
      }),
    ).toHaveLength(0);
    expect(
      renderer!.root.findAllByProps({ children: 'BS. RN Offline Doctor' }),
    ).toHaveLength(0);
    expect(
      renderer!.root.findAllByProps({
        accessibilityLabel: 'Mở tư vấn với RN Pending Doctor',
      }),
    ).toHaveLength(0);
    expect(
      renderer!.root.findAllByProps({ children: 'Chờ xác nhận' }),
    ).not.toHaveLength(0);
    expect(
      renderer!.root.find(
        node =>
          String(node.props.accessibilityLabel ?? '').startsWith(
            'RN Pending Doctor.',
          ) && node.props.disabled === true,
      ).props.accessibilityLabel,
    ).toContain('Chờ xác nhận');
    expect(openConsultation).not.toHaveBeenCalled();
  });

  it('opens a conversation from the real consultation inbox even beyond the first booking page', async () => {
    (getPatientBookings as jest.Mock).mockResolvedValue({ ...emptyPage });
    (getConsultationInbox as jest.Mock).mockResolvedValue({
      ...emptyPage,
      content: [
        {
          id: 91,
          latestBookingId: 301,
          patientId: 2,
          patientFullName: 'Bệnh nhân',
          doctorId: 3,
          doctorFullName: 'Bác sĩ A',
          status: 'ACTIVE',
        },
      ],
    });
    const openConsultation = jest.fn();
    let renderer!: ReactTestRenderer.ReactTestRenderer;
    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <MessagesScreen
          accessToken="access-token"
          colors={colors}
          role="USER"
          onOpenConsultation={openConsultation}
        />,
      );
    });
    await ReactTestRenderer.act(async () =>
      renderer.root
        .findByProps({ accessibilityLabel: 'Mở hội thoại Bác sĩ A' })
        .props.onPress(),
    );
    expect(openConsultation).toHaveBeenCalledWith({ id: 301 });
  });

  it('shows a booking once when the same consultation is also in the inbox', async () => {
    (getPatientBookings as jest.Mock).mockResolvedValue({
      ...emptyPage,
      content: [
        {
          id: 301,
          patientId: 2,
          patientFullName: 'Bệnh nhân',
          doctorId: 3,
          doctorFullName: 'Bác sĩ A',
          requestType: 'ONLINE_CHAT',
          status: 'ACTIVE',
          healthProfileName: 'Bé Na',
        },
      ],
    });
    (getConsultationInbox as jest.Mock).mockResolvedValue({
      ...emptyPage,
      content: [
        {
          id: 91,
          latestBookingId: 301,
          patientId: 2,
          patientFullName: 'Bệnh nhân',
          doctorId: 3,
          doctorFullName: 'Bác sĩ A',
          status: 'ACTIVE',
        },
      ],
    });
    let renderer!: ReactTestRenderer.ReactTestRenderer;
    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <MessagesScreen
          accessToken="access-token"
          colors={colors}
          role="USER"
          onOpenConsultation={jest.fn()}
        />,
      );
    });
    expect(
      renderer.root.findAllByProps({
        accessibilityLabel: 'Mở hội thoại Bác sĩ A',
      }),
    ).toHaveLength(0);
    expect(
      renderer.root.findAllByProps({ children: 'BS. Bác sĩ A' }).length,
    ).toBeGreaterThan(0);
    expect(
      renderer.root.findAllByProps({ children: 'Hồ sơ · Bé Na' }).length,
    ).toBeGreaterThan(0);
  });

  it('folds ended consultations to one row and opens the rest on demand', async () => {
    const ended = {
      patientId: 2,
      patientFullName: 'RN Demo Patient',
      doctorId: 3,
      requestType: 'ONLINE_CHAT',
      healthProfileName: 'Bé Na',
      familyName: 'Gia đình A',
      createdAt: '2026-12-14T03:00:00Z',
    };
    (getPatientBookings as jest.Mock).mockResolvedValue({
      ...emptyPage,
      content: [
        {
          ...ended,
          id: 31,
          doctorFullName: 'Bác sĩ A',
          status: 'COMPLETED',
          note: 'Đau tai',
        },
        {
          ...ended,
          id: 32,
          doctorFullName: 'Bác sĩ B',
          status: 'REJECTED',
          note: 'Đau dạ dày',
          preferredTimeNote: 'Thứ Hai 14/12',
        },
      ],
    });
    (getConsultationInbox as jest.Mock).mockResolvedValue(emptyPage);
    const openConsultation = jest.fn();
    let renderer!: ReactTestRenderer.ReactTestRenderer;
    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <MessagesScreen
          accessToken="access-token"
          colors={colors}
          role="USER"
          onOpenConsultation={openConsultation}
        />,
      );
    });
    const row = (start: string) =>
      renderer.root.find(
        node =>
          String(node.props.accessibilityLabel ?? '').startsWith(start) &&
          typeof node.props.onPress === 'function',
      );
    const familyLines = () =>
      renderer.root.findAllByProps({
        children: 'Hồ sơ · Bé Na · Gia đình · Gia đình A',
      });

    expect(familyLines()).toHaveLength(0);
    expect(row('BS. Bác sĩ A').props.accessibilityLabel).toBe(
      'BS. Bác sĩ A. Bé Na · 14/12 · Đau tai. Đã kết thúc',
    );
    // A finished consultation still opens its history in one tap.
    await ReactTestRenderer.act(async () =>
      row('BS. Bác sĩ A').props.onPress(),
    );
    expect(openConsultation).toHaveBeenCalledWith(
      expect.objectContaining({ id: 31 }),
    );

    // A declined request has no room, so the row shows its details instead.
    await ReactTestRenderer.act(async () =>
      row('BS. Bác sĩ B').props.onPress(),
    );
    expect(openConsultation).toHaveBeenCalledTimes(1);
    expect(row('BS. Bác sĩ B').props.accessibilityState).toEqual({
      expanded: true,
    });
    expect(familyLines()).not.toHaveLength(0);
  });

  it('tells doctors when a booking is waiting for their confirmation', async () => {
    (getDoctorBookings as jest.Mock).mockResolvedValue({
      ...emptyPage,
      content: [
        {
          id: 14,
          patientId: 2,
          patientFullName: 'RN Demo Patient',
          doctorId: 3,
          doctorFullName: 'RN Demo Doctor',
          requestType: 'ONLINE_CHAT',
          status: 'PENDING',
          note: 'Synthetic pending consultation',
          healthProfileName: 'Bé Na',
          contactFullName: 'RN Demo Patient',
        },
      ],
      totalElements: 1,
      totalPages: 1,
    });
    const openConsultation = jest.fn();
    let renderer: ReactTestRenderer.ReactTestRenderer;

    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <MessagesScreen
          accessToken="access-token"
          colors={colors}
          role="DOCTOR"
          onOpenConsultation={openConsultation}
        />,
      );
    });

    expect(
      renderer!.root.findAllByProps({ children: 'Chờ xác nhận' }),
    ).not.toHaveLength(0);
    expect(
      renderer!.root.find(
        node =>
          String(node.props.accessibilityLabel ?? '').startsWith(
            'Bé Na. Người liên hệ · RN Demo Patient',
          ) && node.props.disabled === true,
      ).props.accessibilityLabel,
    ).toContain('Chờ xác nhận');
    expect(openConsultation).not.toHaveBeenCalled();
  });

  it('keeps Profile on account, medical-record and personal-info hierarchy', async () => {
    const openMedicalProfile = jest.fn();
    let renderer: ReactTestRenderer.ReactTestRenderer;
    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <ProfileScreen
          colors={colors}
          session={session}
          onLoggedOut={jest.fn()}
          onOpenMedicalProfile={openMedicalProfile}
          onOpenBooking={jest.fn()}
          onOpenDoctorVerification={jest.fn()}
        />,
      );
    });

    expect(
      renderer!.root.findAllByProps({ children: 'Thông tin tài khoản' }),
    ).not.toHaveLength(0);
    expect(
      renderer!.root.findAllByProps({ children: 'Thông tin cá nhân' }),
    ).not.toHaveLength(0);
    ReactTestRenderer.act(() => {
      renderer!.root
        .findByProps({ accessibilityLabel: 'Mở hồ sơ y tế của tôi' })
        .props.onPress();
    });
    expect(openMedicalProfile).toHaveBeenCalledTimes(1);
  });

  it('keeps the legacy notification-center empty state and refresh action', async () => {
    (getNotifications as jest.Mock).mockResolvedValue(emptyPage);
    let renderer: ReactTestRenderer.ReactTestRenderer;

    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <NotificationScreen
          accessToken="access-token"
          colors={colors}
          onBack={jest.fn()}
        />,
      );
    });

    expect(
      renderer!.root.findAllByProps({ children: 'Trung tâm thông báo' }),
    ).not.toHaveLength(0);
    expect(
      renderer!.root.findAllByProps({ children: 'Không có thông báo nào' }),
    ).not.toHaveLength(0);
    expect(
      renderer!.root.findByProps({ accessibilityLabel: 'Làm mới thông báo' })
        .props.accessibilityRole,
    ).toBe('button');
  });

  it('shows one primary CTA for an empty medication schedule', async () => {
    (getMedications as jest.Mock).mockResolvedValue(emptyPage);
    (getTodayMedicationLogs as jest.Mock).mockResolvedValue([]);
    let renderer: ReactTestRenderer.ReactTestRenderer;

    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <MedicationScreen
          accessToken="access-token"
          colors={colors}
          profileId={7}
        />,
      );
    });

    expect(
      renderer!.root.findAll(node =>
        ['Lịch uống thuốc', 'Lịch thuốc'].includes(node.props.children),
      ),
    ).not.toHaveLength(0);
    const createButtons = renderer!.root
      .findAllByProps({ accessibilityLabel: 'Nhập tay lịch uống thuốc' })
      .filter(
        node =>
          typeof node.type === 'function' && node.type.name === 'Pressable',
      );
    expect(createButtons).toHaveLength(1);
    expect(createButtons[0].props.accessibilityRole).toBe('button');
  });

  it('restores the four-tab legacy medical-profile hierarchy', async () => {
    (getMyHealthProfile as jest.Mock).mockResolvedValue({
      id: 7,
      fullName: 'RN Demo Patient',
      dateOfBirth: '2002-01-01',
      gender: 'OTHER',
      bloodType: 'A_POSITIVE',
    });
    const openMedication = jest.fn();
    let renderer: ReactTestRenderer.ReactTestRenderer;

    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <MedicalProfileScreen
          accessToken="access-token"
          colors={colors}
          onBack={jest.fn()}
          onOpenMedication={openMedication}
        />,
      );
    });

    for (const label of [
      'Thông tin',
      'Tăng trưởng',
      'Khẩn cấp',
      'Lịch trình',
    ]) {
      expect(
        renderer!.root.findByProps({ accessibilityLabel: label }).props
          .accessibilityRole,
      ).toBe('tab');
    }
    expect(
      renderer!.root.findAllByProps({ children: 'Thông tin cá nhân' }),
    ).not.toHaveLength(0);
    expect(
      renderer!.root.findAllByProps({ children: 'Thông tin sức khỏe' }),
    ).not.toHaveLength(0);
    await ReactTestRenderer.act(() => {
      renderer!.root
        .findByProps({ accessibilityLabel: 'Lịch trình' })
        .props.onPress();
    });
    expect(
      renderer!.root.findAllByProps({ children: 'Lịch chăm sóc' }),
    ).not.toHaveLength(0);
    await ReactTestRenderer.act(() => {
      renderer!.root
        .findByProps({ accessibilityLabel: 'Lịch uống thuốc' })
        .props.onPress();
    });
    expect(openMedication).toHaveBeenCalledTimes(1);
  });
});
