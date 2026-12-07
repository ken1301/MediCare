import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import { getPatientBookings } from '../src/api/booking';
import { getDashboardOverview } from '../src/api/dashboard';
import { getMyFamilies } from '../src/api/family';
import { HomeScreen } from '../src/screens/HomeScreen';
import { getColors } from '../src/theme/tokens';

jest.mock('../src/api/dashboard', () => ({ getDashboardOverview: jest.fn() }));
jest.mock('../src/api/booking', () => ({
  getDoctorBookings: jest.fn(),
  getPatientBookings: jest.fn(),
}));
jest.mock('../src/api/family', () => ({ getMyFamilies: jest.fn() }));

it('shows the newest request for the person being cared for, with its status', async () => {
  jest.mocked(getMyFamilies).mockResolvedValue([]);
  jest.mocked(getDashboardOverview).mockResolvedValue({
    todayTasks: [],
    tomorrowTasks: [],
    unreadNotifications: 0,
  });
  jest.mocked(getPatientBookings).mockResolvedValue({
    content: [
      {
        id: 1,
        patientId: 1,
        patientFullName: 'Bé Na',
        doctorId: 4,
        doctorFullName: 'BS. Cũ',
        healthProfileId: 12,
        requestType: 'ONLINE_CHAT',
        status: 'COMPLETED',
        note: 'cũ',
        createdAt: '2026-11-01T08:00:00Z',
      },
      {
        id: 2,
        patientId: 1,
        patientFullName: 'Bé Na',
        doctorId: 4,
        doctorFullName: 'BS. Trần Minh',
        doctorSpecialty: 'Nhi khoa',
        healthProfileId: 12,
        requestType: 'ONLINE_CHAT',
        status: 'PENDING',
        note: 'mới',
        createdAt: '2026-12-06T12:16:00Z',
      },
      {
        id: 3,
        patientId: 2,
        patientFullName: 'Người khác',
        doctorId: 5,
        doctorFullName: 'BS. Hồ sơ khác',
        healthProfileId: 99,
        requestType: 'OFFLINE_CLINIC',
        status: 'PENDING',
        note: 'khác',
        createdAt: '2026-12-07T12:16:00Z',
      },
    ],
    page: 0,
    size: 30,
    totalElements: 3,
    totalPages: 1,
    last: true,
  });
  const onOpenBookingHistory = jest.fn();
  let renderer!: ReactTestRenderer.ReactTestRenderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(
      <HomeScreen
        accessToken="synthetic"
        colors={getColors('light')}
        displayName="Chị Lan"
        profileId={12}
        profileName="Bé Na"
        role="USER"
        onOpenFamily={jest.fn()}
        onOpenNotifications={jest.fn()}
        onOpenMedicine={jest.fn()}
        onOpenAppointment={jest.fn()}
        onOpenVaccination={jest.fn()}
        onOpenBooking={jest.fn()}
        onOpenBookingHistory={onOpenBookingHistory}
      />,
    );
  });
  expect(
    renderer.root.findAllByProps({ children: 'Yêu cầu khám gần nhất' }),
  ).not.toHaveLength(0);
  expect(
    renderer.root.findAllByProps({ children: 'BS. Trần Minh · Nhi khoa' }),
  ).not.toHaveLength(0);
  expect(
    renderer.root.findAllByProps({ children: 'Chờ phản hồi' }),
  ).not.toHaveLength(0);
  expect(
    renderer.root.findAllByProps({ children: 'BS. Hồ sơ khác' }),
  ).toHaveLength(0);
  const all = renderer.root.findAll(
    node =>
      node.props.children === 'Xem tất cả yêu cầu đã gửi' &&
      typeof node.type !== 'string',
  );
  expect(all).not.toHaveLength(0);
  for (const label of ['Thuốc', 'Tiêm chủng', 'Tăng trưởng']) {
    expect(
      renderer.root.findAllByProps({ accessibilityLabel: label }),
    ).not.toHaveLength(0);
  }
});
