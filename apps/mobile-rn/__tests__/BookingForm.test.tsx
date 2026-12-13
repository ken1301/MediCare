import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import {
  createBooking,
  getBookingCapacity,
  getDoctors,
  getPatientBookings,
} from '../src/api/booking';
import { BookingScreen } from '../src/screens/BookingScreen';
import {
  preferredAtFromDayAndTime,
  upcomingDays,
} from '../src/screens/bookingTime';
import { getColors } from '../src/theme/tokens';

jest.mock('../src/api/booking', () => ({
  approveBooking: jest.fn(),
  confirmBookingSchedule: jest.fn(),
  completeBooking: jest.fn(),
  cancelBooking: jest.fn(),
  createBooking: jest.fn(),
  getBookingCapacity: jest.fn(),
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

const page = <T,>(content: T[]) => ({
  content,
  page: 0,
  size: 30,
  totalElements: content.length,
  totalPages: 1,
  last: true,
});

beforeEach(() => {
  jest.mocked(getBookingCapacity).mockResolvedValue({
    morningRemaining: 10,
    afternoonRemaining: 10,
    capacityPerShift: 10,
  });
});

afterEach(() => jest.clearAllMocks());

async function press(
  renderer: ReactTestRenderer.ReactTestRenderer,
  accessibilityLabel: string,
) {
  await ReactTestRenderer.act(async () => {
    renderer.root.findByProps({ accessibilityLabel }).props.onPress();
  });
}

it('sends the chosen format and preferred day and time with the request', async () => {
  jest.mocked(getDoctors).mockResolvedValue(
    page([
      { id: 4, email: 'a@x.test', fullName: 'BS. Trần Minh', specialty: 'Nhi' },
      { id: 5, email: 'b@x.test', fullName: 'BS. Lê Hoa', specialty: 'Nội' },
    ]),
  );
  jest.mocked(getPatientBookings).mockResolvedValue(page([]));
  jest.mocked(createBooking).mockResolvedValue({} as never);
  const onChangePerson = jest.fn();
  let renderer!: ReactTestRenderer.ReactTestRenderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(
      <BookingScreen
        accessToken="t"
        colors={getColors('light')}
        canEdit
        role="USER"
        profileId={7}
        familyId={1}
        profileName="Bé Na"
        familyName="Gia đình An"
        contactName="Chị Lan"
        startWithRequest
        onBack={jest.fn()}
        onChangePerson={onChangePerson}
        onOpenConsultation={jest.fn()}
      />,
    );
  });

  expect(
    renderer.root.findAllByProps({
      children: 'Gia đình An · người liên hệ: Chị Lan',
    }),
  ).not.toHaveLength(0);
  await press(renderer, 'Đổi người được khám');
  expect(onChangePerson).toHaveBeenCalledTimes(1);

  await press(renderer, 'Chọn bác sĩ BS. Trần Minh');
  // Once picked, the list folds down to the chosen doctor.
  expect(
    renderer.root.findAllByProps({
      accessibilityLabel: 'Chọn bác sĩ BS. Lê Hoa',
    }),
  ).toHaveLength(0);
  await press(renderer, 'Khám tại cơ sở');
  const day = upcomingDays()[1];
  await press(renderer, `Chọn ngày ${day.label}`);
  await press(renderer, 'Chọn giờ 10:30');
  await ReactTestRenderer.act(async () => {
    renderer.root
      .findByProps({ accessibilityLabel: 'Lý do khám *' })
      .props.onChangeText('Bé sốt nhẹ 2 ngày.');
  });
  expect(
    renderer.root.findAllByProps({
      children: `${day.label} · 10:30 · Khám tại cơ sở`,
    }),
  ).not.toHaveLength(0);
  await press(renderer, 'Gửi yêu cầu tư vấn');

  expect(createBooking).toHaveBeenCalledWith('t', {
    clientRequestId: expect.stringMatching(/^rn-/),
    doctorId: 4,
    healthProfileId: 7,
    familyId: 1,
    requestType: 'OFFLINE_CLINIC',
    note: 'Bé sốt nhẹ 2 ngày.',
    preferredTimeNote: `${day.label} · 10:30`,
    preferredAt: preferredAtFromDayAndTime(day, '10:30'),
  });
});

it('explains a missing reason beside the send button', async () => {
  jest
    .mocked(getDoctors)
    .mockResolvedValue(
      page([
        { id: 4, email: 'a@x.test', fullName: 'BS. Trần Minh', specialty: '' },
      ]),
    );
  jest.mocked(getPatientBookings).mockResolvedValue(page([]));
  let renderer!: ReactTestRenderer.ReactTestRenderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(
      <BookingScreen
        accessToken="t"
        colors={getColors('light')}
        canEdit
        role="USER"
        profileId={7}
        familyId={1}
        profileName="Bé Na"
        startWithRequest
        onBack={jest.fn()}
        onOpenConsultation={jest.fn()}
      />,
    );
  });
  await press(renderer, 'Chọn bác sĩ BS. Trần Minh');
  await press(renderer, 'Gửi yêu cầu tư vấn');

  expect(createBooking).not.toHaveBeenCalled();
  const alert = renderer.root.find(
    node =>
      node.props.accessibilityRole === 'alert' &&
      typeof node.props.children === 'string',
  );
  expect(alert.props.children).toContain('Nhập lý do khám');
  expect(
    renderer.root.findAllByProps({ accessibilityLabel: 'Thử lại' }),
  ).toHaveLength(0);
});

it('shows remaining shift capacity and disables a full shift time', async () => {
  jest.mocked(getDoctors).mockResolvedValue(
    page([
      {
        id: 4,
        email: 'a@x.test',
        fullName: 'BS. Trần Minh',
        specialty: 'Nhi',
      },
    ]),
  );
  jest.mocked(getPatientBookings).mockResolvedValue(page([]));
  jest.mocked(getBookingCapacity).mockResolvedValue({
    morningRemaining: 0,
    afternoonRemaining: 2,
    capacityPerShift: 10,
  });
  let renderer!: ReactTestRenderer.ReactTestRenderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(
      <BookingScreen
        accessToken="t"
        colors={getColors('light')}
        canEdit
        role="USER"
        profileId={7}
        startWithRequest
        onBack={jest.fn()}
        onOpenConsultation={jest.fn()}
      />,
    );
  });

  await press(renderer, 'Chọn bác sĩ BS. Trần Minh');
  await press(renderer, 'Khám tại cơ sở');
  const day = upcomingDays()[0];
  await press(renderer, `Chọn ngày ${day.label}`);
  await ReactTestRenderer.act(async () => {
    await Promise.resolve();
  });

  expect(getBookingCapacity).toHaveBeenCalledWith('t', 4, day.key);
  expect(
    renderer.root.findByProps({
      accessibilityLabel:
        'Buổi sáng còn 0 trên 10 chỗ. Buổi chiều còn 2 trên 10 chỗ.',
    }),
  ).toBeTruthy();
  expect(
    renderer.root.findByProps({
      accessibilityLabel: 'Chọn giờ 09:00, buổi sáng đã hết chỗ',
    }).props.accessibilityState.disabled,
  ).toBe(true);
  expect(
    renderer.root.findByProps({ accessibilityLabel: 'Chọn giờ 14:00' }).props
      .accessibilityState.disabled,
  ).not.toBe(true);
});

it('reuses a key after a lost response, separates edits and ignores concurrent taps', async () => {
  jest.mocked(getDoctors).mockResolvedValue(
    page([
      {
        id: 4,
        email: 'a@x.test',
        fullName: 'BS. Trần Minh',
        specialty: 'Nhi',
      },
    ]),
  );
  jest.mocked(getPatientBookings).mockResolvedValue(page([]));
  jest
    .mocked(createBooking)
    .mockRejectedValueOnce(new Error('lost'))
    .mockRejectedValueOnce(new Error('lost'))
    .mockResolvedValueOnce({} as never);
  let view!: ReactTestRenderer.ReactTestRenderer;
  await ReactTestRenderer.act(async () => {
    view = ReactTestRenderer.create(
      <BookingScreen
        accessToken="t"
        colors={getColors('light')}
        canEdit
        role="USER"
        profileId={7}
        startWithRequest
        onBack={jest.fn()}
        onOpenConsultation={jest.fn()}
      />,
    );
  });
  await press(view, 'Chọn bác sĩ BS. Trần Minh');
  await press(view, 'Khám tại cơ sở');
  const note = (value: string) =>
    ReactTestRenderer.act(async () => {
      view.root
        .findByProps({ accessibilityLabel: 'Lý do khám *' })
        .props.onChangeText(value);
    });
  await note('QA request');
  const send = 'Gửi yêu cầu tư vấn';
  await ReactTestRenderer.act(async () => {
    const submit = view.root.findByProps({ accessibilityLabel: send }).props
      .onPress;
    await Promise.all([submit(), submit()]);
  });
  expect(createBooking).toHaveBeenCalledTimes(1);
  await press(view, send);
  await note('Changed request');
  await press(view, send);
  const ids = jest
    .mocked(createBooking)
    .mock.calls.map(call => call[1].clientRequestId);
  expect(ids).toHaveLength(3);
  expect(ids[0]).toBeTruthy();
  expect(ids[0]).toBe(ids[1]);
  expect(ids[2]).not.toBe(ids[1]);
  await ReactTestRenderer.act(async () => view.unmount());
});
