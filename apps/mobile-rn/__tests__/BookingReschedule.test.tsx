import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import { Text, TextInput } from 'react-native';
import {
  confirmBookingSchedule,
  declineBookingReschedule,
  getBookingCapacity,
  getDoctorBookings,
  getDoctors,
  getPatientBookings,
  requestBookingReschedule,
} from '../src/api/booking';
import { BookingScreen } from '../src/screens/BookingScreen';
import { parseVietnamAppointmentDateTime } from '../src/screens/bookingTime';
import { getColors } from '../src/theme/tokens';

jest.mock('../src/api/booking', () => ({
  approveBooking: jest.fn(),
  cancelBooking: jest.fn(),
  completeBooking: jest.fn(),
  confirmBookingSchedule: jest.fn(),
  createBooking: jest.fn(),
  declineBookingReschedule: jest.fn(),
  getBookingCapacity: jest.fn(),
  getDoctorBookings: jest.fn(),
  getDoctorPublicProfile: jest.fn(),
  getDoctors: jest.fn(),
  getPatientBookings: jest.fn(),
  rejectBooking: jest.fn(),
  requestBookingReschedule: jest.fn(),
  restrictBooking: jest.fn(),
  unrestrictBooking: jest.fn(),
}));

jest.mock('../src/api/http', () => ({
  ApiError: class ApiError extends Error {},
}));

const page = <T,>(content: T[]) => ({ content, last: true });
const colors = getColors('light');
const capacity = {
  morningRemaining: 5,
  afternoonRemaining: 4,
  capacityPerShift: 10,
};

async function renderScreen(props: React.ComponentProps<typeof BookingScreen>) {
  let renderer!: ReactTestRenderer.ReactTestRenderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(<BookingScreen {...props} />);
    await Promise.resolve();
  });
  return renderer;
}

async function press(
  renderer: ReactTestRenderer.ReactTestRenderer,
  accessibilityLabel: string,
) {
  await ReactTestRenderer.act(async () => {
    renderer.root.findByProps({ accessibilityLabel }).props.onPress();
    await Promise.resolve();
  });
}

function visibleText(renderer: ReactTestRenderer.ReactTestRenderer) {
  return renderer.root
    .findAllByType(Text)
    .map(node => node.props.children)
    .flat()
    .filter(value => typeof value === 'string')
    .join(' ');
}

beforeEach(() => {
  jest.clearAllMocks();
  jest.mocked(getBookingCapacity).mockResolvedValue(capacity);
  jest.mocked(getDoctors).mockResolvedValue(page([]) as never);
  jest.mocked(requestBookingReschedule).mockResolvedValue({} as never);
  jest.mocked(declineBookingReschedule).mockResolvedValue({} as never);
  jest.mocked(confirmBookingSchedule).mockResolvedValue({} as never);
});

it('lets the patient propose a time and shows the pending state while retaining the confirmed time', async () => {
  const current = {
    id: 18,
    patientId: 7,
    patientFullName: 'Bé An',
    contactFullName: 'Chị Mai',
    doctorId: 9,
    doctorFullName: 'Bác sĩ QA',
    healthProfileId: 77,
    healthProfileName: 'Bé An',
    requestType: 'OFFLINE_CLINIC' as const,
    status: 'APPROVED',
    note: 'Đau họng',
    scheduledAt: '2026-12-20T02:00:00.000Z',
    confirmedLocation: 'Phòng khám QA',
  };
  jest
    .mocked(getPatientBookings)
    .mockResolvedValueOnce(page([current]) as never)
    .mockResolvedValueOnce(
      page([
        {
          ...current,
          rescheduleRequestedAt: '2026-12-14T02:30:00.000Z',
        },
      ]) as never,
    );

  const renderer = await renderScreen({
    accessToken: 'token',
    canEdit: true,
    colors,
    onOpenConsultation: jest.fn(),
    profileId: 77,
    role: 'USER',
  });
  await press(renderer, 'Đề xuất đổi lịch');

  const dateInput = renderer.root.findByProps({
    accessibilityLabel: 'Ngày đề xuất *',
  });
  const timeInput = renderer.root.findByProps({
    accessibilityLabel: 'Giờ đề xuất *',
  });
  const scheduledAt = parseVietnamAppointmentDateTime({
    date: dateInput.props.value,
    time: timeInput.props.value,
  });
  expect(scheduledAt).toBeTruthy();
  await press(renderer, 'Gửi đề xuất đổi lịch');

  expect(requestBookingReschedule).toHaveBeenCalledWith(
    'token',
    18,
    scheduledAt,
  );
  expect(visibleText(renderer)).toContain('Chờ xác nhận đổi lịch');
  expect(visibleText(renderer)).toContain('Lịch đã xác nhận vẫn giữ nguyên');
  expect(visibleText(renderer)).toContain('20/12/2026 · 09:00');
});

it.each([
  ['2026-12-19T02:00:00.000Z', 5],
  ['2026-12-20T02:00:00.000Z', 0],
] as const)(
  'accepts a proposal from %s with %i spare places, including an already occupied shift',
  async (currentTime, morningRemaining) => {
    jest
      .mocked(getBookingCapacity)
      .mockResolvedValue({ ...capacity, morningRemaining });
    const proposedAt = '2026-12-20T03:30:00.000Z';
    const booking = {
      id: 24,
      patientId: 7,
      patientFullName: 'Bé An',
      contactFullName: 'Chị Mai',
      doctorId: 9,
      doctorFullName: 'Bác sĩ QA',
      healthProfileId: 77,
      healthProfileName: 'Bé An',
      requestType: 'OFFLINE_CLINIC' as const,
      status: 'APPROVED',
      note: 'Đau họng',
      scheduledAt: currentTime,
      rescheduleRequestedAt: proposedAt,
      confirmedLocation: 'Phòng khám QA',
      confirmedNote: 'Mang sổ khám',
    };
    jest
      .mocked(getDoctorBookings)
      .mockResolvedValueOnce(page([booking]) as never)
      .mockResolvedValueOnce(
        page([
          {
            ...booking,
            scheduledAt: proposedAt,
            rescheduleRequestedAt: undefined,
            queueNumber: 4,
          },
        ]) as never,
      );

    const renderer = await renderScreen({
      accessToken: 'token',
      canEdit: false,
      colors,
      doctorView: 'schedule',
      onOpenConsultation: jest.fn(),
      role: 'DOCTOR',
    });
    await press(renderer, 'Chấp nhận giờ đổi lịch');

    expect(confirmBookingSchedule).toHaveBeenCalledWith('token', 24, {
      scheduledAt: proposedAt,
      confirmedLocation: 'Phòng khám QA',
      confirmedNote: 'Mang sổ khám',
    });
    expect(visibleText(renderer)).not.toContain('Giờ mới người bệnh đề xuất');
    // Answered, so the visit folds; its details are one tap away.
    await press(renderer, 'Xem chi tiết và đổi giờ của Bé An');
    expect(visibleText(renderer)).toContain('Số thứ tự');
    expect(
      renderer.root.findAllByProps({
        accessibilityLabel: 'Chấp nhận giờ đổi lịch',
      }),
    ).toHaveLength(0);
  },
);

it('requires a reason when the doctor declines a reschedule proposal', async () => {
  const booking = {
    id: 25,
    patientId: 7,
    patientFullName: 'Bé An',
    doctorId: 9,
    healthProfileId: 77,
    healthProfileName: 'Bé An',
    requestType: 'ONLINE_CHAT' as const,
    status: 'APPROVED',
    note: 'Đau họng',
    scheduledAt: '2026-12-20T02:00:00.000Z',
    rescheduleRequestedAt: '2026-12-21T03:30:00.000Z',
  };
  jest
    .mocked(getDoctorBookings)
    .mockResolvedValueOnce(page([booking]) as never)
    .mockResolvedValueOnce(
      page([
        {
          ...booking,
          rescheduleRequestedAt: undefined,
          rescheduleDeclineReason: 'Lịch đã kín',
        },
      ]) as never,
    );

  const renderer = await renderScreen({
    accessToken: 'token',
    canEdit: false,
    colors,
    doctorView: 'schedule',
    onOpenConsultation: jest.fn(),
    role: 'DOCTOR',
  });
  // The old time has passed, but an open proposal comes before closing it.
  expect(visibleText(renderer)).not.toContain('Cần hoàn tất');
  await press(renderer, 'Từ chối đề xuất đổi lịch');
  const reason = renderer.root.findByType(TextInput);
  await ReactTestRenderer.act(async () => {
    reason.props.onChangeText('Lịch đã kín');
  });
  await press(renderer, 'Xác nhận từ chối đề xuất đổi lịch');

  expect(declineBookingReschedule).toHaveBeenCalledWith(
    'token',
    25,
    'Lịch đã kín',
  );
  await press(renderer, 'Xem chi tiết và đổi giờ của Bé An');
  expect(visibleText(renderer)).toContain('Lý do từ chối đổi lịch');
});
