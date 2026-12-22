import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import { Text } from 'react-native';
import App from '../App';
import type { AuthSession } from '../src/api/auth';
import {
  approveBooking,
  confirmBookingSchedule,
  createBooking,
  getDoctorBookings,
  getDoctorPublicProfile,
  getDoctors,
  getPatientBookings,
  rejectBooking,
  restrictBooking,
} from '../src/api/booking';
import { getArticles } from '../src/api/articles';
import { BookingScreen } from '../src/screens/BookingScreen';
import { getColors } from '../src/theme/tokens';

let mockStoredSession: AuthSession | null = null;

jest.mock('../src/api/booking', () => ({
  approveBooking: jest.fn(),
  confirmBookingSchedule: jest.fn(),
  completeBooking: jest.fn(),
  cancelBooking: jest.fn(),
  createBooking: jest.fn(),
  getBookingCapacity: jest.fn(async () => ({
    morningRemaining: 10,
    afternoonRemaining: 10,
    capacityPerShift: 10,
  })),
  getDoctorBookings: jest.fn(),
  getDoctorPublicProfile: jest.fn(),
  getDoctors: jest.fn(),
  getPatientBookings: jest.fn(),
  rejectBooking: jest.fn(),
  requestBookingReschedule: jest.fn(),
  declineBookingReschedule: jest.fn(),
  restrictBooking: jest.fn(),
  unrestrictBooking: jest.fn(),
}));

jest.mock('../src/api/articles', () => ({
  getArticles: jest.fn(),
}));

jest.mock('../src/api/family', () => ({
  getMyFamilies: jest.fn(async () => [{ id: 4, name: 'Gia đình test' }]),
}));

jest.mock('../src/auth/session', () => ({
  hasCompletedOnboarding: jest.fn(async () => true),
  loadCareContext: jest.fn(async () => null),
  saveCareContext: jest.fn(async () => undefined),
}));

jest.mock('../src/auth/sessionManager', () => ({
  refreshStoredSession: jest.fn(async () => mockStoredSession),
  restoreStoredSession: jest.fn(async () => mockStoredSession),
}));

jest.mock('../src/api/http', () => ({
  configureAuthRecovery: jest.fn(),
  ApiError: class ApiError extends Error {},
}));

jest.mock('react-native-safe-area-context', () => ({
  SafeAreaProvider: ({ children }: { children: React.ReactNode }) => children,
  SafeAreaView: ({ children }: { children: React.ReactNode }) => children,
}));

jest.mock('../src/components/BottomTabBar', () => ({
  BottomTabBar: ({ onSelect }: { onSelect: (tab: string) => void }) => {
    const ReactRuntime = require('react');
    const {
      Pressable: NativePressable,
      Text: NativeText,
    } = require('react-native');
    return ReactRuntime.createElement(
      ReactRuntime.Fragment,
      null,
      ...(['home', 'family', 'profile'] as const).map(tab =>
        ReactRuntime.createElement(
          NativePressable,
          {
            key: tab,
            accessibilityLabel: `Tab ${tab}`,
            accessibilityRole: 'button',
            onPress: () => onSelect(tab),
          },
          ReactRuntime.createElement(NativeText, null, tab),
        ),
      ),
    );
  },
}));

jest.mock('../src/screens/HomeScreen', () => ({
  HomeScreen: () => {
    const ReactRuntime = require('react');
    const { Text: NativeText } = require('react-native');
    return ReactRuntime.createElement(NativeText, null, 'Home');
  },
}));

jest.mock('../src/screens/FamilyScreen', () => ({
  FamilyScreen: ({
    onSelectCareProfile,
  }: {
    onSelectCareProfile: (profile: {
      profileId: number;
      fullName: string;
      canEdit: boolean;
      familyId: number;
      sessionUserId: number;
    }) => void;
  }) => {
    const ReactRuntime = require('react');
    const {
      Pressable: NativePressable,
      Text: NativeText,
    } = require('react-native');
    const select = (canEdit: boolean) =>
      onSelectCareProfile({
        profileId: 77,
        fullName: 'Hồ sơ người thân',
        canEdit,
        familyId: 4,
        sessionUserId: 1,
      });
    return ReactRuntime.createElement(
      ReactRuntime.Fragment,
      null,
      ...[
        { label: 'Select editable care profile', canEdit: true },
        { label: 'Select read-only care profile', canEdit: false },
      ].map(option =>
        ReactRuntime.createElement(
          NativePressable,
          {
            key: option.label,
            accessibilityLabel: option.label,
            accessibilityRole: 'button',
            onPress: () => select(option.canEdit),
          },
          ReactRuntime.createElement(NativeText, null, option.label),
        ),
      ),
    );
  },
}));

jest.mock('../src/screens/ProfileScreen', () => ({
  ProfileScreen: ({
    onOpenBooking,
    onOpenFamily,
  }: {
    onOpenBooking: () => void;
    onOpenFamily?: () => void;
  }) => {
    const ReactRuntime = require('react');
    const {
      Pressable: NativePressable,
      Text: NativeText,
      View: NativeView,
    } = require('react-native');
    return ReactRuntime.createElement(
      NativeView,
      null,
      ReactRuntime.createElement(
        NativePressable,
        {
          accessibilityLabel: 'Open doctor bookings',
          accessibilityRole: 'button',
          onPress: onOpenBooking,
        },
        ReactRuntime.createElement(NativeText, null, 'Tư vấn bác sĩ'),
      ),
      ReactRuntime.createElement(
        NativePressable,
        {
          accessibilityLabel: 'Open my families',
          accessibilityRole: 'button',
          onPress: onOpenFamily,
        },
        ReactRuntime.createElement(NativeText, null, 'Gia đình của tôi'),
      ),
    );
  },
}));

const colors = getColors('light');
const userSession: AuthSession = {
  accessToken: 'access-token',
  refreshToken: 'refresh-token',
  user: { id: 1, email: 'patient@example.test', role: 'USER' },
  profileId: 10,
  isProfileComplete: true,
};

async function flush() {
  await new Promise<void>(resolve => setTimeout(resolve, 0));
  await Promise.resolve();
}

async function press(
  renderer: ReactTestRenderer.ReactTestRenderer,
  accessibilityLabel: string,
) {
  const button = renderer.root.findByProps({ accessibilityLabel });
  await ReactTestRenderer.act(async () => {
    button.props.onPress();
    await flush();
  });
}

const mountedApps: ReactTestRenderer.ReactTestRenderer[] = [];
async function renderApp() {
  let renderer!: ReactTestRenderer.ReactTestRenderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(<App />);
    mountedApps.push(renderer);
    await flush();
  });
  return renderer;
}

async function openBookingForProfile(
  renderer: ReactTestRenderer.ReactTestRenderer,
  selectionLabel: string,
) {
  // Family management now lives under Account → My families.
  await press(renderer, 'Tab profile');
  await press(renderer, 'Open my families');
  await press(renderer, selectionLabel);
  await press(renderer, 'Quay lại');
  await press(renderer, 'Open doctor bookings');
}

async function renderBookingScreen(
  profileId: number | null,
  canEdit: boolean,
  role: AuthSession['user']['role'] = 'USER',
  focusBookingId?: number,
) {
  let renderer!: ReactTestRenderer.ReactTestRenderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(
      <BookingScreen
        accessToken="access-token"
        canEdit={canEdit}
        colors={colors}
        onBack={jest.fn()}
        onOpenConsultation={jest.fn()}
        profileId={profileId}
        role={role}
        focusBookingId={focusBookingId}
      />,
    );
    mountedApps.push(renderer);
    await flush();
  });
  return renderer;
}

describe('booking care-profile context', () => {
  beforeEach(() => {
    mockStoredSession = userSession;
    jest.clearAllMocks();
    (getDoctors as jest.Mock).mockResolvedValue({
      content: [
        {
          id: 8,
          email: 'doctor@example.test',
          fullName: 'Bác sĩ thử',
          specialty: 'Nội khoa',
        },
      ],
    });
    (getPatientBookings as jest.Mock).mockResolvedValue({ content: [] });
    (getDoctorBookings as jest.Mock).mockResolvedValue({ content: [] });
    (getDoctorPublicProfile as jest.Mock).mockResolvedValue({
      id: 8,
      fullName: 'Bác sĩ thử',
      specialty: 'Nội khoa',
      isVerified: true,
    });
    (createBooking as jest.Mock).mockResolvedValue({ id: 101 });
    (getArticles as jest.Mock).mockResolvedValue({
      content: [
        {
          id: 31,
          title: 'Sốt ở trẻ nhỏ',
          content: 'x',
          createdAt: '2026-12-01T00:00:00Z',
        },
      ],
      last: true,
    });
    (approveBooking as jest.Mock).mockResolvedValue({});
    (rejectBooking as jest.Mock).mockResolvedValue({});
    (confirmBookingSchedule as jest.Mock).mockResolvedValue({});
    (restrictBooking as jest.Mock).mockResolvedValue({});
  });

  afterEach(async () => {
    await ReactTestRenderer.act(async () => {
      for (const app of mountedApps.splice(0)) app.unmount();
    });
    // Let the last animation-frame timers run before Jest tears down.
    await flush();
    mockStoredSession = null;
  });

  it('limits linked appointment actions to the selected booking', async () => {
    const visit = {
      id: 42,
      doctorFullName: 'QA Target',
      status: 'APPROVED',
      requestType: 'OFFLINE_CLINIC',
      healthProfileId: 77,
    };
    (getPatientBookings as jest.Mock).mockResolvedValue({
      content: [{ ...visit, id: 41, doctorFullName: 'QA Other' }, visit],
    });
    const view = await renderBookingScreen(77, true, 'USER', 42);
    const visible = (renderer: ReactTestRenderer.ReactTestRenderer) =>
      renderer.root
        .findAllByType(Text)
        .map(node => node.props.children)
        .flat()
        .join(' ');
    expect(visible(view)).toContain('QA Target');
    expect(visible(view)).not.toContain('QA Other');
    expect(
      view.root.findByProps({ accessibilityLabel: 'Hủy lịch khám' }),
    ).toBeTruthy();
    const missing = await renderBookingScreen(77, true, 'USER', 43);
    expect(visible(missing)).toContain('Không tìm thấy lịch hẹn này.');
    expect(
      missing.root.findAllByProps({ accessibilityLabel: 'Hủy lịch khám' }),
    ).toHaveLength(0);
  });

  it.each(['DOCTOR', 'USER'] as const)(
    'isolates a linked booking on a later page for %s',
    async role => {
      const fetchPage = (
        role === 'DOCTOR' ? getDoctorBookings : getPatientBookings
      ) as jest.Mock;
      const item = {
        patientFullName: 'QA wrong',
        doctorFullName: 'QA wrong',
        status: 'APPROVED',
        requestType: 'OFFLINE_CLINIC',
        healthProfileId: 77,
      };
      fetchPage
        .mockResolvedValueOnce({ content: [{ ...item, id: 1 }], last: false })
        .mockResolvedValueOnce({
          content: [
            { ...item, id: 2 },
            {
              ...item,
              id: 3,
              doctorFullName: 'QA wanted',
              patientFullName: 'QA wanted',
            },
          ],
          last: true,
        });
      const view = await renderBookingScreen(77, true, role, 3);
      const text = view.root
        .findAllByType(Text)
        .map(node => node.props.children)
        .flat()
        .join(' ');
      expect(text).toContain('QA wanted');
      expect(text).not.toContain('QA wrong');
      expect(fetchPage).toHaveBeenCalledWith('access-token', 1);
    },
  );

  it('retries the requested booking after a timeout without showing unrelated actions', async () => {
    (getPatientBookings as jest.Mock)
      .mockRejectedValueOnce(new Error('timeout'))
      .mockResolvedValueOnce({
        content: [
          {
            id: 15,
            doctorFullName: 'QA recovered',
            status: 'CANCELLED',
            requestType: 'OFFLINE_CLINIC',
          },
        ],
        last: true,
      });
    const view = await renderBookingScreen(77, true, 'USER', 15);
    expect(
      view.root.findAllByProps({ accessibilityLabel: 'Hủy lịch khám' }),
    ).toHaveLength(0);
    const visible = () =>
      view.root
        .findAllByType(Text)
        .map(node => node.props.children)
        .flat()
        .join(' ');
    expect(visible()).toContain('Không tải được lịch hẹn.');
    await press(view, 'Thử tải lại');
    expect(visible()).toContain('QA recovered');
  });

  it('offers retry when the notification request never settles', async () => {
    jest.useFakeTimers({ advanceTimers: true });
    try {
      (getPatientBookings as jest.Mock)
        .mockImplementationOnce(() => new Promise(() => {}))
        .mockResolvedValueOnce({ content: [], last: true });
      const view = await renderBookingScreen(77, true, 'USER', 15);
      await ReactTestRenderer.act(async () => {
        jest.advanceTimersByTime(15000);
        await flush();
      });
      expect(
        view.root.findAllByProps({
          accessibilityLabel: 'Đang tải yêu cầu tư vấn',
        }),
      ).toHaveLength(0);
      await press(view, 'Thử tải lại');
      expect(
        view.root.findAllByProps({ accessibilityLabel: 'Thử tải lại' }),
      ).toHaveLength(0);
      await ReactTestRenderer.act(() => view.unmount());
    } finally {
      jest.useRealTimers();
    }
  });

  it('keeps the latest notification booking when an older retry resolves late', async () => {
    let resolveRetry!: (
      value: Awaited<ReturnType<typeof getPatientBookings>>,
    ) => void;
    (getPatientBookings as jest.Mock)
      .mockRejectedValueOnce(new Error('timeout'))
      .mockImplementationOnce(
        () =>
          new Promise(resolve => {
            resolveRetry = resolve;
          }),
      )
      .mockResolvedValueOnce({
        content: [
          {
            id: 18,
            doctorFullName: 'QA latest notification',
            status: 'CANCELLED',
            requestType: 'OFFLINE_CLINIC',
          },
        ],
        last: true,
      });

    const view = await renderBookingScreen(77, true, 'USER', 15);
    await press(view, 'Thử tải lại');

    await ReactTestRenderer.act(async () => {
      view.update(
        <BookingScreen
          accessToken="access-token"
          canEdit
          colors={colors}
          onBack={jest.fn()}
          onOpenConsultation={jest.fn()}
          profileId={77}
          role="USER"
          focusBookingId={18}
        />,
      );
      await flush();
    });

    const visible = () =>
      view.root
        .findAllByType(Text)
        .map(node => node.props.children)
        .flat()
        .join(' ');
    expect(visible()).toContain('QA latest notification');
    expect(
      view.root.findAllByProps({
        accessibilityLabel: 'Đang tải yêu cầu tư vấn',
      }),
    ).toHaveLength(0);

    await ReactTestRenderer.act(async () => {
      resolveRetry({
        page: 0,
        size: 20,
        totalElements: 1,
        totalPages: 1,
        content: [
          {
            id: 15,
            doctorId: 5,
            patientId: 2,
            patientFullName: 'QA patient',
            note: 'QA retry',
            doctorFullName: 'QA stale retry',
            status: 'CANCELLED',
            requestType: 'OFFLINE_CLINIC',
          },
        ],
        last: true,
      });
      await flush();
    });

    expect(visible()).toContain('QA latest notification');
    expect(visible()).not.toContain('QA stale retry');
    expect(
      view.root.findAllByProps({
        accessibilityLabel: 'Đang tải yêu cầu tư vấn',
      }),
    ).toHaveLength(0);
  });

  it('does not label another profile read-only when opening a linked booking', async () => {
    (getPatientBookings as jest.Mock).mockResolvedValueOnce({
      content: [
        {
          id: 37,
          doctorFullName: 'QA',
          healthProfileId: 7,
          healthProfileName: 'QA Child',
          status: 'APPROVED',
          requestType: 'OFFLINE_CLINIC',
        },
      ],
      last: true,
    });
    const view = await renderBookingScreen(15, false, 'USER', 37);
    const visible = view.root
      .findAllByType(Text)
      .map(node => node.props.children)
      .flat()
      .join(' ');
    expect(visible).toContain('QA Child');
    expect(visible).not.toContain('chỉ có quyền xem');
    expect(
      view.root.findAllByProps({ accessibilityLabel: 'Đề xuất đổi lịch' }),
    ).toHaveLength(0);
  });

  it('submits the selected care profile through App to the booking request', async () => {
    const renderer = await renderApp();
    await openBookingForProfile(renderer, 'Select editable care profile');

    await press(renderer, 'Tạo yêu cầu tư vấn');
    await press(renderer, 'Chọn bác sĩ Bác sĩ thử');
    const note = renderer.root.findByProps({
      accessibilityLabel: 'Lý do khám *',
    });
    await ReactTestRenderer.act(async () => {
      note.props.onChangeText('Tôi cần được tư vấn.');
    });
    await press(renderer, 'Gửi yêu cầu tư vấn');

    expect(createBooking).toHaveBeenCalledWith(
      'access-token',
      expect.objectContaining({
        doctorId: 8,
        healthProfileId: 77,
        familyId: 4,
        note: 'Tôi cần được tư vấn.',
      }),
    );
    expect(createBooking).not.toHaveBeenCalledWith(
      'access-token',
      expect.objectContaining({ healthProfileId: userSession.profileId }),
    );
  });

  it('opens the verified doctor profile and returns with that doctor selected', async () => {
    const renderer = await renderBookingScreen(77, true);
    await press(renderer, 'Tạo yêu cầu tư vấn');
    const noteLabel = 'Lý do khám *';
    await ReactTestRenderer.act(() =>
      renderer.root
        .findByProps({ accessibilityLabel: noteLabel })
        .props.onChangeText('Nội dung đã nhập'),
    );
    await press(renderer, 'Xem hồ sơ bác sĩ Bác sĩ thử');
    expect(getDoctorPublicProfile).toHaveBeenCalledWith('access-token', 8);
    expect(
      renderer.root.findByProps({ children: 'Đã được MediCare duyệt hồ sơ' }),
    ).toBeTruthy();
    expect(getArticles).toHaveBeenCalledWith('access-token', 0, 8);
    expect(
      renderer.root.findByProps({ children: 'Bài cẩm nang của bác sĩ' }),
    ).toBeTruthy();
    expect(
      renderer.root.findAllByProps({
        accessibilityLabel: 'Đọc bài Sốt ở trẻ nhỏ',
      }).length,
    ).toBeGreaterThan(0);
    await press(renderer, 'Chọn bác sĩ Bác sĩ thử để tư vấn');
    expect(
      renderer.root.findByProps({
        accessibilityLabel: 'Chọn bác sĩ Bác sĩ thử',
      }).props.accessibilityState.selected,
    ).toBe(true);
    expect(
      renderer.root.findByProps({ accessibilityLabel: noteLabel }).props.value,
    ).toBe('Nội dung đã nhập');
  });

  it('prefills the doctor and note when booking from an article', async () => {
    let renderer!: ReactTestRenderer.ReactTestRenderer;
    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <BookingScreen
          accessToken="access-token"
          canEdit
          colors={colors}
          onBack={jest.fn()}
          onOpenConsultation={jest.fn()}
          profileId={77}
          role="USER"
          startWithRequest
          initialDoctorId={8}
          initialNote='Tôi đọc bài "Sốt ở trẻ nhỏ" trên MediCare và muốn được bác sĩ tư vấn thêm.'
        />,
      );
      mountedApps.push(renderer);
      await flush();
    });

    expect(
      renderer.root.findByProps({
        accessibilityLabel: 'Chọn bác sĩ Bác sĩ thử',
      }).props.accessibilityState.selected,
    ).toBe(true);
    expect(
      renderer.root.findByProps({ accessibilityLabel: 'Lý do khám *' }).props
        .value,
    ).toContain('Sốt ở trẻ nhỏ');
    await press(renderer, 'Gửi yêu cầu tư vấn');
    expect(createBooking).toHaveBeenCalledWith(
      'access-token',
      expect.objectContaining({ doctorId: 8, healthProfileId: 77 }),
    );
  });

  it('opens straight on a doctor profile and Back leaves the screen', async () => {
    const onBack = jest.fn();
    const onOpenArticle = jest.fn();
    let renderer!: ReactTestRenderer.ReactTestRenderer;
    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(
        <BookingScreen
          accessToken="access-token"
          canEdit={false}
          colors={colors}
          onBack={onBack}
          onOpenConsultation={jest.fn()}
          profileId={77}
          role="USER"
          initialDoctorProfileId={8}
          onOpenArticle={onOpenArticle}
        />,
      );
      mountedApps.push(renderer);
      await flush();
    });

    expect(getDoctorPublicProfile).toHaveBeenCalledWith('access-token', 8);
    // A read-only profile may read the doctor's page but not pick them.
    expect(
      renderer.root.findAllByProps({
        accessibilityLabel: 'Chọn bác sĩ Bác sĩ thử để tư vấn',
      }),
    ).toHaveLength(0);
    await press(renderer, 'Đọc bài Sốt ở trẻ nhỏ');
    expect(onOpenArticle).toHaveBeenCalledWith(31);
    await press(renderer, 'Quay lại chọn bác sĩ');
    expect(onBack).toHaveBeenCalled();
  });

  it('does not open the patient booking form for a read-only selected profile', async () => {
    const renderer = await renderApp();
    await openBookingForProfile(renderer, 'Select read-only care profile');

    expect(
      renderer.root.findAllByProps({
        accessibilityLabel: 'Tạo yêu cầu tư vấn',
      }),
    ).toHaveLength(0);
    expect(
      renderer.root.findAllByProps({
        accessibilityLabel: 'Gửi yêu cầu tư vấn',
      }),
    ).toHaveLength(0);
    expect(createBooking).not.toHaveBeenCalled();
  });

  it('closes and resets the draft when the selected profile changes', async () => {
    let renderer = await renderBookingScreen(77, true);
    await press(renderer, 'Tạo yêu cầu tư vấn');
    await press(renderer, 'Chọn bác sĩ Bác sĩ thử');
    const oldNote = renderer.root.findByProps({
      accessibilityLabel: 'Lý do khám *',
    });
    await ReactTestRenderer.act(async () => {
      oldNote.props.onChangeText('Nội dung thuộc hồ sơ cũ.');
    });

    await ReactTestRenderer.act(async () => {
      renderer.update(
        <BookingScreen
          accessToken="access-token"
          canEdit
          colors={colors}
          onBack={jest.fn()}
          onOpenConsultation={jest.fn()}
          profileId={88}
          role="USER"
        />,
      );
      await flush();
    });

    expect(
      renderer.root.findAllByProps({
        accessibilityLabel: 'Lý do khám *',
      }),
    ).toHaveLength(0);
    await press(renderer, 'Tạo yêu cầu tư vấn');
    expect(
      renderer.root.findByProps({
        accessibilityLabel: 'Lý do khám *',
      }).props.value,
    ).toBe('');
    await press(renderer, 'Chọn bác sĩ Bác sĩ thử');
    const newNote = renderer.root.findByProps({
      accessibilityLabel: 'Lý do khám *',
    });
    await ReactTestRenderer.act(async () => {
      newNote.props.onChangeText('Nội dung thuộc hồ sơ mới.');
    });
    await press(renderer, 'Gửi yêu cầu tư vấn');

    expect(createBooking).toHaveBeenCalledWith(
      'access-token',
      expect.objectContaining({ healthProfileId: 88 }),
    );
    expect(createBooking).not.toHaveBeenCalledWith(
      'access-token',
      expect.objectContaining({ healthProfileId: 77 }),
    );
  });

  it('does not offer patient booking when the profile is unavailable', async () => {
    const renderer = await renderBookingScreen(null, true);

    expect(
      renderer.root.findAllByProps({
        accessibilityLabel: 'Tạo yêu cầu tư vấn',
      }),
    ).toHaveLength(0);
    expect(createBooking).not.toHaveBeenCalled();
  });

  it('keeps doctor booking review controls available without a patient profile', async () => {
    (getDoctorBookings as jest.Mock).mockResolvedValue({
      content: [
        {
          id: 201,
          patientId: 1,
          patientFullName: 'Bệnh nhân thử',
          doctorId: 8,
          requestType: 'ONLINE_CHAT',
          status: 'COMPLETED',
          note: 'Ca đã xử lý',
        },
        {
          id: 202,
          patientId: 1,
          patientFullName: 'Bệnh nhân thử',
          contactFullName: 'Phụ huynh thử',
          doctorId: 8,
          doctorSpecialty: 'Nội khoa',
          healthProfileName: 'Bé Na',
          familyName: 'Gia đình A',
          requestType: 'ONLINE_CHAT',
          status: 'PENDING',
          note: 'Cần tư vấn',
          preferredTimeNote: 'Chiều thứ sáu',
        },
      ],
    });
    const renderer = await renderBookingScreen(null, false, 'DOCTOR');

    const visibleCard = renderer.root
      .findAllByType(Text)
      .map(node =>
        [node.props.children]
          .flat()
          .filter(value => typeof value === 'string')
          .join(''),
      )
      .join(' ');
    // One grouped label–value box per request: the patient is the card title.
    expect(visibleCard).toContain('Cần phản hồi Bé Na');
    expect(visibleCard).toContain('Người liên hệ Phụ huynh thử');
    expect(visibleCard.indexOf('Cần phản hồi')).toBeLessThan(
      visibleCard.indexOf('Ca đã xử lý'),
    );
    expect(visibleCard).toContain('Gia đình Gia đình A');
    expect(visibleCard).toContain('Mong muốn Chiều thứ sáu');
    expect(visibleCard).not.toContain('Nội khoa');

    expect(
      renderer.root.findAll(
        node =>
          node.props.accessibilityLabel === 'Chấp nhận yêu cầu tư vấn' &&
          typeof node.props.onPress === 'function',
      ),
    ).not.toHaveLength(0);
    expect(
      renderer.root.findAll(
        node =>
          node.props.accessibilityLabel === 'Từ chối yêu cầu tư vấn' &&
          typeof node.props.onPress === 'function',
      ),
    ).not.toHaveLength(0);
    const approveButton = renderer.root.findAll(
      node =>
        node.props.accessibilityLabel === 'Chấp nhận yêu cầu tư vấn' &&
        typeof node.props.onPress === 'function',
    )[0];
    await ReactTestRenderer.act(async () => {
      approveButton.props.onPress();
      await flush();
    });
    expect(approveBooking).toHaveBeenCalledWith('access-token', 202);
  });

  it('shows an active doctor consultation in Vietnamese', async () => {
    (getDoctorBookings as jest.Mock).mockResolvedValue({
      content: [
        {
          id: 204,
          patientId: 1,
          patientFullName: 'Bệnh nhân thử',
          doctorId: 8,
          requestType: 'ONLINE_CHAT',
          status: 'ACTIVE',
          note: 'Tư vấn tiếp',
        },
      ],
    });
    const renderer = await renderBookingScreen(null, false, 'DOCTOR');
    expect(
      renderer.root.findAllByProps({ children: 'Đang tư vấn' }),
    ).not.toHaveLength(0);
    expect(renderer.root.findAllByProps({ children: 'ACTIVE' })).toHaveLength(
      0,
    );
  });

  it('requires a written rejection reason before calling the doctor endpoint', async () => {
    (getDoctorBookings as jest.Mock).mockResolvedValue({
      content: [
        {
          id: 205,
          patientId: 1,
          patientFullName: 'Bệnh nhân thử',
          doctorId: 8,
          requestType: 'ONLINE_CHAT',
          status: 'PENDING',
          note: 'Cần tư vấn',
        },
      ],
    });
    const renderer = await renderBookingScreen(null, false, 'DOCTOR');
    await press(renderer, 'Từ chối yêu cầu tư vấn');
    await press(renderer, 'Xác nhận từ chối yêu cầu');
    expect(rejectBooking).not.toHaveBeenCalled();
    await ReactTestRenderer.act(async () =>
      renderer.root
        .findByProps({ accessibilityLabel: 'Lý do từ chối *' })
        .props.onChangeText('Không có lịch trống'),
    );
    await press(renderer, 'Xác nhận từ chối yêu cầu');
    expect(rejectBooking).toHaveBeenCalledWith(
      'access-token',
      205,
      'Không có lịch trống',
    );
  });

  it('confirms a future consultation schedule and restricts an active chat', async () => {
    (getDoctorBookings as jest.Mock).mockResolvedValue({
      content: [
        {
          id: 206,
          patientId: 1,
          patientFullName: 'Bệnh nhân thử',
          doctorId: 8,
          requestType: 'ONLINE_CHAT',
          status: 'PENDING',
          note: 'Cần tư vấn',
        },
      ],
    });
    const renderer = await renderBookingScreen(null, false, 'DOCTOR');
    await press(renderer, 'Xác nhận lịch tư vấn');
    await press(renderer, 'Lưu giờ hẹn');
    expect(confirmBookingSchedule).toHaveBeenCalledWith(
      'access-token',
      206,
      expect.objectContaining({ scheduledAt: expect.any(String) }),
    );

    (getDoctorBookings as jest.Mock).mockResolvedValue({
      content: [
        {
          id: 207,
          patientId: 1,
          patientFullName: 'Bệnh nhân thử',
          doctorId: 8,
          requestType: 'ONLINE_CHAT',
          status: 'ACTIVE',
          note: 'Đang tư vấn',
        },
      ],
    });
    const activeRenderer = await renderBookingScreen(null, false, 'DOCTOR');
    await press(activeRenderer, 'Hạn chế nhắn tin tư vấn');
    expect(restrictBooking).toHaveBeenCalledWith('access-token', 207);
  });

  it('keeps cancelled online consultation history reachable for patients', async () => {
    (getPatientBookings as jest.Mock).mockResolvedValue({
      content: [
        {
          id: 203,
          patientId: 1,
          patientFullName: 'Bệnh nhân thử',
          doctorId: 8,
          doctorFullName: 'Bác sĩ thử',
          requestType: 'ONLINE_CHAT',
          status: 'CANCELLED',
          note: 'Lịch sử tư vấn',
        },
      ],
    });
    const renderer = await renderBookingScreen(77, true);

    expect(
      renderer.root.findAllByProps({
        accessibilityLabel: 'Xem lịch sử tư vấn',
      }),
    ).not.toHaveLength(0);
  });

  it('keeps the existing clinic details when the doctor opens rescheduling', async () => {
    (getDoctorBookings as jest.Mock).mockResolvedValue({
      content: [
        {
          id: 210,
          patientFullName: 'Bé Na',
          requestType: 'OFFLINE_CLINIC',
          status: 'APPROVED',
          scheduledAt: new Date(Date.now() + 24 * 60 * 60 * 1000).toISOString(),
          confirmedLocation: 'Phòng số 2',
          confirmedNote: 'Mang hồ sơ lần trước',
        },
      ],
    });
    const renderer = await renderBookingScreen(null, false, 'DOCTOR');
    expect(
      renderer.root.findAllByProps({ accessibilityLabel: 'Mở phòng tư vấn' }),
    ).toHaveLength(0);
    await press(renderer, 'Đổi giờ khám');
    expect(
      renderer.root.findByProps({ accessibilityLabel: 'Địa điểm khám *' }).props
        .value,
    ).toBe('Phòng số 2');
    expect(
      renderer.root.findByProps({ accessibilityLabel: 'Ghi chú xác nhận' })
        .props.value,
    ).toBe('Mang hồ sơ lần trước');
  });
});
