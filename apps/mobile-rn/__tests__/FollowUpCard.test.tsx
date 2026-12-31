import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import {
  confirmActionDraft,
  createActionDraft,
  getActionDraft,
} from '../src/api/actionDrafts';
import {
  getBookingCapacity,
  getDoctors,
  getPatientBookings,
} from '../src/api/booking';
import { ApiError } from '../src/api/http';
import { FollowUpCard } from '../src/components/FollowUpCard';
import { getColors } from '../src/theme/tokens';

jest.mock('../src/api/booking', () => ({
  getBookingCapacity: jest.fn(),
  getDoctors: jest.fn(),
  getPatientBookings: jest.fn(),
}));
jest.mock('../src/api/actionDrafts', () => ({
  createActionDraft: jest.fn(),
  confirmActionDraft: jest.fn(),
  getActionDraft: jest.fn(),
}));

const SEND = 'Gửi yêu cầu tái khám';
const SENT = 'Đã gửi yêu cầu, chờ bác sĩ xác nhận.';
const SHARE = 'Gửi kèm danh sách thuốc cho bác sĩ';
const CHANGE = 'Thay đổi bác sĩ, hình thức, ngày hoặc lời nhắn';
const AN = 'BS. Trần Minh An · Nhi khoa';
const BINH = 'BS. Lê Bình · Nội khoa';
const create = jest.mocked(createActionDraft);
const confirm = jest.mocked(confirmActionDraft);
const capacity = jest.mocked(getBookingCapacity);

type Renderer = ReactTestRenderer.ReactTestRenderer;
type Props = React.ComponentProps<typeof FollowUpCard>;

const page = (content: unknown[]) => ({ content, last: true } as never);

async function render(props: Partial<Props> = {}) {
  let renderer!: Renderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(
      <FollowUpCard
        colors={getColors('light')}
        accessToken="t"
        profileId={7}
        familyId={3}
        profileName="Bé Na"
        followUp={{
          source: 'Tái khám sau 5 ngày',
          date: '2027-01-03',
          basis: 'today',
        }}
        prescriptionDate="2026-12-29"
        onDone={jest.fn()}
        onSkip={jest.fn()}
        {...props}
      />,
    );
  });
  return renderer;
}

const find = (renderer: Renderer, accessibilityLabel: string) =>
  renderer.root.findAllByProps({ accessibilityLabel })[0];

async function press(renderer: Renderer, label: string) {
  await ReactTestRenderer.act(async () => {
    find(renderer, label).props.onPress();
  });
}

async function type(renderer: Renderer, label: string, text: string) {
  await ReactTestRenderer.act(async () => {
    find(renderer, label).props.onChangeText(text);
  });
}

function textOf(renderer: Renderer) {
  return renderer.root
    .findAllByType('Text' as never)
    .map(node => ([] as unknown[]).concat(node.props.children).join(''))
    .join('\n');
}

beforeEach(() => {
  jest.useFakeTimers();
  jest.setSystemTime(new Date('2026-12-29T03:00:00Z'));
  jest.resetAllMocks();
  jest.mocked(getDoctors).mockResolvedValue(
    page([
      { id: 1, fullName: 'Lê Bình', specialty: 'Nội khoa' },
      { id: 2, fullName: 'BS. Trần Minh An', specialty: 'Nhi khoa' },
    ]),
  );
  jest.mocked(getPatientBookings).mockResolvedValue(
    page([
      {
        id: 9,
        doctorId: 1,
        healthProfileId: 8,
        status: 'COMPLETED',
        createdAt: '2026-12-20',
      },
      {
        id: 5,
        doctorId: 1,
        healthProfileId: 7,
        status: 'COMPLETED',
        createdAt: '2026-10-01',
      },
      {
        id: 6,
        doctorId: 2,
        healthProfileId: 7,
        status: 'COMPLETED',
        createdAt: '2026-11-01',
      },
    ]),
  );
  capacity.mockResolvedValue({
    morningRemaining: 6,
    afternoonRemaining: 0,
    capacityPerShift: 8,
  });
  create.mockResolvedValue({ id: 11, status: 'PENDING' } as never);
  confirm.mockResolvedValue({ id: 11, status: 'CONFIRMED' } as never);
});

afterEach(() => jest.useRealTimers());

it('quotes the prescription and suggests this person’s last doctor', async () => {
  const renderer = await render();
  const text = textOf(renderer);
  expect(text).toContain('“Tái khám sau 5 ngày”');
  expect(text).toContain('Tính từ hôm nay vì chưa đọc được ngày trên đơn.');
  expect(text).toContain('Sáng còn 6 chỗ · Chiều đã hết chỗ');
  expect(text).toContain(AN);
  expect(text).toContain('Khám tại cơ sở · Chủ nhật 03/01/2027');
  // Only the time is left to choose; the rest waits behind one button.
  for (const label of [BINH, 'Tư vấn trực tuyến', 'Lời nhắn cho bác sĩ']) {
    expect(find(renderer, label)).toBeUndefined();
  }
  expect(capacity).toHaveBeenCalledWith('t', 2, '2027-01-03');
  expect(find(renderer, '09:00').props.disabled).toBe(false);
  expect(find(renderer, '14:00, hết chỗ').props.disabled).toBe(true);
});

it('leaves the doctor open when this person has no usable booking', async () => {
  jest
    .mocked(getPatientBookings)
    .mockResolvedValue(
      page([{ id: 5, doctorId: 99, healthProfileId: 7, status: 'COMPLETED' }]),
    );
  const renderer = await render();
  expect(find(renderer, AN).props.accessibilityState.selected).toBe(false);
  expect(find(renderer, SEND).props.disabled).toBe(true);
  expect(capacity).not.toHaveBeenCalled();
});

it('asks for the day when the prescription gives none', async () => {
  const renderer = await render({
    followUp: { source: 'Tái khám nếu sốt cao' },
  });
  expect(textOf(renderer)).toContain('Đơn không ghi rõ ngày');
  expect(textOf(renderer)).toContain('chưa chọn ngày');
  expect(
    renderer.root.findAllByProps({ label: 'Ngày khám' }).length,
  ).toBeGreaterThan(0);
  expect(find(renderer, SEND).props.disabled).toBe(true);
  expect(capacity).not.toHaveBeenCalled();
});

it('sends a clinic request once and never calls it a booked visit', async () => {
  const renderer = await render();
  await press(renderer, '09:00');
  await ReactTestRenderer.act(async () => {
    const { onPress } = find(renderer, SEND).props;
    onPress();
    onPress();
  });
  expect(create).toHaveBeenCalledTimes(1);
  expect(create).toHaveBeenCalledWith(
    't',
    7,
    {
      type: 'FOLLOW_UP_BOOKING',
      followUp: { prescriptionDate: '2026-12-29', suggestedDate: '2027-01-03' },
    },
    3,
  );
  expect(confirm).toHaveBeenCalledTimes(1);
  expect(confirm).toHaveBeenCalledWith(
    't',
    11,
    {
      booking: {
        doctorId: 2,
        requestType: 'OFFLINE_CLINIC',
        preferredAt: '2027-01-03T02:00:00.000Z',
        preferredTimeNote: 'Chủ nhật 3/1 · 09:00',
        message: undefined,
        shareMedicines: false,
      },
    },
    3,
  );
  const text = textOf(renderer);
  expect(text).toContain(SENT);
  expect(text).toContain('Khám cho Bé Na · 09:00, 03/01/2027 · Khám tại cơ sở');
  expect(text.toLowerCase()).not.toContain('đã đặt lịch');
});

it('sends only words for an online consultation', async () => {
  const renderer = await render();
  await press(renderer, '09:00');
  await press(renderer, CHANGE);
  await press(renderer, 'Tư vấn trực tuyến');
  expect(find(renderer, '09:00')).toBeUndefined();
  await type(renderer, 'Thời gian mong muốn', 'Buổi tối sau 19 giờ');
  await type(renderer, 'Lời nhắn cho bác sĩ', 'Bé còn ho');
  await press(renderer, 'Thu gọn các lựa chọn tái khám');
  expect(textOf(renderer)).toContain('Lời nhắn: “Bé còn ho”');
  await press(renderer, SHARE);
  await press(renderer, SEND);
  expect(confirm.mock.calls[0][2].booking).toEqual({
    doctorId: 2,
    requestType: 'ONLINE_CHAT',
    preferredAt: undefined,
    preferredTimeNote: 'Buổi tối sau 19 giờ',
    message: 'Bé còn ho',
    shareMedicines: true,
  });
});

it('skips without creating anything', async () => {
  const onSkip = jest.fn();
  const renderer = await render({ onSkip });
  await press(renderer, 'Để sau');
  expect(onSkip).toHaveBeenCalled();
  expect(create).not.toHaveBeenCalled();
});

it('keeps the same draft when the slot was taken', async () => {
  const renderer = await render();
  await press(renderer, '09:00');
  confirm.mockRejectedValueOnce(
    new ApiError('Bác sĩ đã có lịch vào giờ này.', 409, '/'),
  );
  jest
    .mocked(getActionDraft)
    .mockResolvedValue({ id: 11, status: 'PENDING' } as never);
  await press(renderer, SEND);
  expect(textOf(renderer)).toContain('Bác sĩ đã có lịch vào giờ này.');
  expect(capacity).toHaveBeenCalledTimes(2);
  await press(renderer, '10:30');
  await press(renderer, SEND);
  expect(create).toHaveBeenCalledTimes(1);
  expect(confirm.mock.calls[1][1]).toBe(11);
  expect(textOf(renderer)).toContain('10:30, 03/01/2027');
});

it('locks the choices after a lost answer until it knows', async () => {
  const renderer = await render();
  await press(renderer, '09:00');
  confirm.mockRejectedValueOnce(new TypeError('Network request failed'));
  await press(renderer, SEND);
  expect(textOf(renderer)).toContain('Chưa nhận được trả lời');
  expect(find(renderer, '10:30').props.disabled).toBe(true);
  expect(find(renderer, CHANGE).props.disabled).toBe(true);
  await press(renderer, SEND);
  expect(confirm.mock.calls[1]).toEqual(confirm.mock.calls[0]);
  expect(textOf(renderer)).toContain(SENT);
});

it('makes a new draft after the old one expired', async () => {
  const renderer = await render();
  await press(renderer, '09:00');
  confirm.mockRejectedValueOnce(new ApiError('Hết hạn.', 409, '/'));
  jest
    .mocked(getActionDraft)
    .mockResolvedValue({ id: 11, status: 'EXPIRED' } as never);
  await press(renderer, SEND);
  create.mockResolvedValue({ id: 12, status: 'PENDING' } as never);
  await press(renderer, SEND);
  expect(confirm.mock.calls[1][1]).toBe(12);
});

it('offers a retry when the doctors cannot be loaded', async () => {
  jest.mocked(getDoctors).mockRejectedValueOnce(new Error('x'));
  const renderer = await render();
  expect(textOf(renderer)).toContain('Chưa tải được danh sách bác sĩ.');
  await press(renderer, 'Tải lại danh sách bác sĩ');
  expect(textOf(renderer)).toContain(AN);
});

it('keeps the chosen doctor and the same request when the token is renewed', async () => {
  const renderer = await render();
  await press(renderer, CHANGE);
  await press(renderer, BINH);
  await press(renderer, '09:00');
  confirm.mockRejectedValueOnce(new TypeError('Network request failed'));
  await press(renderer, SEND);
  await ReactTestRenderer.act(async () => {
    renderer.update(
      React.cloneElement(
        <FollowUpCard
          {...(renderer.root.findByType(FollowUpCard).props as Props)}
        />,
        { accessToken: 'renewed' },
      ),
    );
  });
  expect(getDoctors).toHaveBeenCalledTimes(1);
  await press(renderer, SEND);
  expect(confirm.mock.calls[1][2]).toEqual(confirm.mock.calls[0][2]);
  expect(confirm.mock.calls[1][2].booking?.doctorId).toBe(1);
  expect(textOf(renderer)).toContain(BINH);
});

it('goes back to one line once a missing doctor is chosen', async () => {
  jest.mocked(getPatientBookings).mockResolvedValue(page([]));
  const renderer = await render();
  expect(textOf(renderer)).toContain('Chưa chọn bác sĩ');
  await press(renderer, BINH);
  expect(find(renderer, AN)).toBeUndefined();
  expect(textOf(renderer)).toContain(BINH);
  await press(renderer, '09:00');
  await press(renderer, SEND);
  expect(confirm.mock.calls[0][2].booking?.doctorId).toBe(1);
});
