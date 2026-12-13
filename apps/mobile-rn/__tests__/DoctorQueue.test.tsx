import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import { Text } from 'react-native';
import { getDoctorBookings, type Booking } from '../src/api/booking';
import { BottomTabBar } from '../src/components/BottomTabBar';
import { BookingScreen } from '../src/screens/BookingScreen';
import { getColors } from '../src/theme/tokens';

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

jest.mock('../src/api/http', () => ({
  ApiError: class ApiError extends Error {},
}));

const colors = getColors('light');

function visibleText(renderer: ReactTestRenderer.ReactTestRenderer) {
  return renderer.root
    .findAllByType(Text)
    .map(node =>
      [node.props.children]
        .flat()
        .filter(value => typeof value === 'string' || typeof value === 'number')
        .join(''),
    )
    .join(' ');
}

function booking(overrides: Partial<Booking>): Booking {
  return {
    id: 1,
    patientId: 1,
    patientFullName: 'Bệnh nhân',
    doctorId: 9,
    requestType: 'ONLINE_CHAT',
    status: 'PENDING',
    note: 'Ghi chú',
    ...overrides,
  };
}

it('gives doctors their own five tabs, community included', () => {
  let renderer!: ReactTestRenderer.ReactTestRenderer;
  ReactTestRenderer.act(() => {
    renderer = ReactTestRenderer.create(
      <BottomTabBar
        activeTab="home"
        colors={colors}
        role="DOCTOR"
        onSelect={jest.fn()}
      />,
    );
  });
  const labels = renderer.root
    .findAll(node => node.props.accessibilityRole === 'tab')
    .map(node => node.props.accessibilityLabel);
  expect([...new Set(labels)]).toEqual([
    'Hàng đợi',
    'Lịch làm việc',
    'Tư vấn',
    'Cộng đồng',
    'Tài khoản',
  ]);
});

it('shows counts, requests needing a reply and today’s visits in the queue', async () => {
  const today = new Date();
  today.setHours(23, 0, 0, 0);
  jest.mocked(getDoctorBookings).mockResolvedValue({
    content: [
      booking({ id: 1, healthProfileName: 'Bé Na', status: 'PENDING' }),
      booking({
        id: 2,
        healthProfileName: 'Bé Bin',
        contactFullName: 'Anh Huy',
        status: 'APPROVED',
        scheduledAt: today.toISOString(),
      }),
      booking({ id: 3, healthProfileName: 'Ông Tư', status: 'COMPLETED' }),
    ],
    page: 0,
    size: 30,
    totalElements: 3,
    totalPages: 1,
    last: true,
  });
  let renderer!: ReactTestRenderer.ReactTestRenderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(
      <BookingScreen
        accessToken="synthetic"
        colors={colors}
        canEdit={false}
        role="DOCTOR"
        doctorView="queue"
        doctorName="Trần Minh"
        onOpenConsultation={jest.fn()}
      />,
    );
  });
  const text = visibleText(renderer);
  expect(text).toContain('BS. Trần Minh');
  expect(text).toContain('Hàng đợi khám');
  expect(
    renderer.root.findAllByProps({ accessibilityLabel: 'Cần phản hồi: 1' }),
  ).not.toHaveLength(0);
  expect(
    renderer.root.findAllByProps({ accessibilityLabel: 'Lịch hôm nay: 1' }),
  ).not.toHaveLength(0);
  expect(text).toContain('Bé Na');
  expect(text).toContain('Liên hệ: Anh Huy · Trực tuyến');
  // Handled requests belong on the schedule tab, not in the queue.
  expect(text).not.toContain('Ông Tư');
});

it('puts labels above values in the request details when text is large', async () => {
  const dimensions = jest
    .spyOn(require('react-native'), 'useWindowDimensions')
    .mockReturnValue({ width: 412, height: 915, scale: 2.6, fontScale: 2 });
  jest.mocked(getDoctorBookings).mockResolvedValue({
    content: [booking({ id: 1, healthProfileName: 'Bé Na' })],
    page: 0,
    size: 30,
    totalElements: 1,
    totalPages: 1,
    last: true,
  });
  let renderer!: ReactTestRenderer.ReactTestRenderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(
      <BookingScreen
        accessToken="synthetic"
        colors={colors}
        canEdit={false}
        role="DOCTOR"
        doctorView="queue"
        onOpenConsultation={jest.fn()}
      />,
    );
  });
  const label = renderer.root
    .findAllByType(Text)
    .find(node => node.props.children === 'Hình thức');
  const row = label!.parent!;
  expect(
    [row.props.style].flat(2).some(style => style?.flexDirection === 'column'),
  ).toBe(true);
  dimensions.mockRestore();
});
