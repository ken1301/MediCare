import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import {
  createBooking,
  getBookingCapacity,
  getDoctors,
  getPatientBookings,
  type Booking,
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

describe('booking with fewer taps', () => {
  const doctors = [
    { id: 4, email: 'a@x.test', fullName: 'BS. Trần Minh', specialty: 'Nhi' },
    { id: 5, email: 'b@x.test', fullName: 'BS. Lê Hoa', specialty: 'Nội' },
  ];
  const visit = (overrides: Partial<Booking>): Booking => ({
    id: 1,
    patientId: 1,
    patientFullName: 'Chị Lan',
    doctorId: 4,
    healthProfileId: 7,
    requestType: 'ONLINE_CHAT',
    status: 'COMPLETED',
    note: 'x',
    createdAt: '2026-12-01T00:00:00Z',
    ...overrides,
  });
  const screen = (profileId: number, initialDoctorId?: number) => (
    <BookingScreen
      accessToken="t"
      colors={getColors('light')}
      canEdit
      role="USER"
      profileId={profileId}
      startWithRequest
      initialDoctorId={initialDoctorId}
      onBack={jest.fn()}
      onOpenConsultation={jest.fn()}
    />
  );
  async function open(
    bookings: Booking[],
    profileId = 7,
    initialDoctorId?: number,
  ) {
    jest.mocked(getDoctors).mockResolvedValue(page(doctors));
    jest.mocked(getPatientBookings).mockResolvedValue(page(bookings));
    jest.mocked(createBooking).mockResolvedValue({} as never);
    let renderer!: ReactTestRenderer.ReactTestRenderer;
    await ReactTestRenderer.act(async () => {
      renderer = ReactTestRenderer.create(screen(profileId, initialDoctorId));
    });
    return renderer;
  }
  const isPicked = (
    renderer: ReactTestRenderer.ReactTestRenderer,
    name: string,
  ) =>
    renderer.root
      .findAllByProps({ accessibilityLabel: `Chọn bác sĩ ${name}` })
      .some(node => node.props.accessibilityState?.selected);
  const reason = (renderer: ReactTestRenderer.ReactTestRenderer) =>
    renderer.root.findByProps({ accessibilityLabel: 'Lý do khám *' }).props;

  it('sends a repeat visit without typing or picking the doctor', async () => {
    const renderer = await open([
      visit({ id: 1, doctorId: 4, createdAt: '2026-12-01T00:00:00Z' }),
      visit({ id: 2, doctorId: 5, createdAt: '2026-12-10T00:00:00Z' }),
    ]);
    const day = upcomingDays()[0];
    await press(renderer, `Chọn ngày ${day.label}`);
    await press(renderer, 'Chọn giờ 09:00');
    await press(renderer, 'Thêm lý do Tái khám');
    await press(renderer, 'Gửi yêu cầu tư vấn');
    expect(createBooking).toHaveBeenCalledWith(
      't',
      expect.objectContaining({
        doctorId: 5,
        healthProfileId: 7,
        note: 'Tái khám',
        preferredTimeNote: `${day.label} · 09:00`,
      }),
    );
  });

  it('never fills in a date or time by itself', async () => {
    const renderer = await open([visit({})]);
    await press(renderer, 'Thêm lý do Tái khám');
    await press(renderer, 'Gửi yêu cầu tư vấn');
    expect(
      jest.mocked(createBooking).mock.calls[0][1].preferredTimeNote,
    ).toBeUndefined();
  });

  it('only uses the visits of the selected person', async () => {
    const renderer = await open([
      visit({ id: 1, doctorId: 4, healthProfileId: 7 }),
      visit({
        id: 2,
        doctorId: 5,
        healthProfileId: 8,
        createdAt: '2026-12-10T00:00:00Z',
      }),
    ]);
    expect(isPicked(renderer, 'BS. Trần Minh')).toBe(true);
    await ReactTestRenderer.act(async () => renderer.update(screen(8)));
    expect(isPicked(renderer, 'BS. Lê Hoa')).toBe(true);
    await ReactTestRenderer.act(async () => renderer.update(screen(9)));
    expect(isPicked(renderer, 'BS. Trần Minh')).toBe(false);
    expect(isPicked(renderer, 'BS. Lê Hoa')).toBe(false);
  });

  it('skips doctors who declined or never answered', async () => {
    const renderer = await open([
      visit({ id: 1, doctorId: 4 }),
      visit({
        id: 2,
        doctorId: 5,
        status: 'REJECTED',
        createdAt: '2026-12-10T00:00:00Z',
      }),
      visit({
        id: 3,
        doctorId: 5,
        status: 'PENDING',
        createdAt: '2026-12-11T00:00:00Z',
      }),
    ]);
    expect(isPicked(renderer, 'BS. Trần Minh')).toBe(true);
  });

  it('keeps a doctor chosen elsewhere', async () => {
    const renderer = await open([visit({ doctorId: 4 })], 7, 5);
    expect(isPicked(renderer, 'BS. Lê Hoa')).toBe(true);
  });

  it('adds suggestions around typed text and removes only its own words', async () => {
    const renderer = await open([]);
    await ReactTestRenderer.act(async () =>
      reason(renderer).onChangeText('Bé ho nhiều về đêm'),
    );
    await press(renderer, 'Thêm lý do Ho, sốt');
    expect(reason(renderer).value).toBe('Bé ho nhiều về đêm. Ho, sốt');
    await press(renderer, 'Bỏ lý do Ho, sốt');
    expect(reason(renderer).value).toBe('Bé ho nhiều về đêm');
  });

  it('shows four days and takes any other from the date picker', async () => {
    const renderer = await open([visit({})]);
    const days = upcomingDays(new Date(), 12);
    expect(
      renderer.root.findAllByProps({
        accessibilityLabel: `Chọn ngày ${days[4].label}`,
      }),
    ).toHaveLength(0);
    const picker = renderer.root.find(
      node =>
        node.props.label === 'Chọn ngày khác' &&
        typeof node.props.onChange === 'function',
    );
    await press(renderer, 'Khám tại cơ sở');
    await press(renderer, 'Chọn giờ 14:00');
    await ReactTestRenderer.act(async () => picker.props.onChange(days[9].key));
    expect(getBookingCapacity).toHaveBeenCalledWith('t', 4, days[9].key);
    await press(renderer, 'Thêm lý do Khám định kỳ');
    await press(renderer, 'Gửi yêu cầu tư vấn');
    expect(createBooking).toHaveBeenCalledWith(
      't',
      expect.objectContaining({
        preferredTimeNote: `${days[9].label} · 14:00`,
        preferredAt: preferredAtFromDayAndTime(days[9], '14:00'),
      }),
    );
  });
});
