import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import { getPatientBookings } from '../src/api/booking';
import { getDashboardOverview } from '../src/api/dashboard';
import { getMyFamilies } from '../src/api/family';
import { ApiError } from '../src/api/http';
import { checkInMedication } from '../src/api/medication';
import { HomeScreen } from '../src/screens/HomeScreen';
import { getColors } from '../src/theme/tokens';

jest.mock('../src/api/dashboard', () => ({ getDashboardOverview: jest.fn() }));
jest.mock('../src/api/booking', () => ({
  getDoctorBookings: jest.fn(),
  getPatientBookings: jest.fn(),
}));
jest.mock('../src/api/family', () => ({ getMyFamilies: jest.fn() }));
jest.mock('../src/api/medication', () => ({ checkInMedication: jest.fn() }));

const checkIn = checkInMedication as jest.Mock;
const NOW = new Date(2026, 11, 30, 9, 0);

function dose(id: number, title: string, hour: number, day = 30) {
  return {
    type: 'MEDICATION',
    title,
    time: new Date(2026, 11, day, hour).toISOString(),
    memberName: 'Bé Na',
    referenceId: id,
    profileId: 12,
    subtitle: '1 gói',
  };
}

let view: ReactTestRenderer.ReactTestRenderer;
let handlers: { onOpenMedicine: jest.Mock; onScanPrescription: jest.Mock };

async function renderHome(
  props: Partial<React.ComponentProps<typeof HomeScreen>> = {},
) {
  handlers = { onOpenMedicine: jest.fn(), onScanPrescription: jest.fn() };
  await ReactTestRenderer.act(async () => {
    view = ReactTestRenderer.create(
      <HomeScreen
        accessToken="synthetic"
        activeFamilyId={4}
        colors={getColors('light')}
        displayName="Chị Lan"
        profileId={12}
        profileName="Bé Na"
        role="USER"
        onOpenFamily={jest.fn()}
        onOpenNotifications={jest.fn()}
        onOpenAppointment={jest.fn()}
        onOpenVaccination={jest.fn()}
        onOpenBooking={jest.fn()}
        {...handlers}
        {...props}
      />,
    );
  });
}

const boxes = () =>
  view.root.findAll(
    node =>
      typeof node.type !== 'string' &&
      node.props.accessibilityRole === 'checkbox' &&
      typeof node.props.onPress === 'function',
  );
const box = (name: string) =>
  boxes().find(node => node.props.accessibilityLabel.includes(name))!;
const button = (label: string) =>
  view.root.findAll(
    node =>
      typeof node.type !== 'string' &&
      node.props.accessibilityLabel === label &&
      typeof node.props.onPress === 'function',
  )[0];
const texts = () => JSON.stringify(view.toJSON());

async function press(node: ReactTestRenderer.ReactTestInstance) {
  await ReactTestRenderer.act(async () => {
    node.props.onPress();
  });
}

beforeEach(() => {
  jest.useFakeTimers({ now: NOW, doNotFake: ['setImmediate', 'nextTick'] });
  checkIn.mockReset().mockResolvedValue(undefined);
  jest
    .mocked(getMyFamilies)
    .mockResolvedValue([{ id: 4, name: 'Gia đình A' }] as never);
  jest.mocked(getPatientBookings).mockResolvedValue({ content: [] } as never);
  jest.mocked(getDashboardOverview).mockResolvedValue({
    unreadNotifications: 0,
    todayTasks: [dose(24, 'Amoxicillin', 8), dose(25, 'Siro ho', 20)],
    tomorrowTasks: [dose(26, 'Kẽm', 8, 31)],
  });
});

afterEach(async () => {
  await ReactTestRenderer.act(async () => view.unmount());
  jest.useRealTimers();
});

it('marks a dose taken in one tap and keeps it in the list', async () => {
  await renderHome();
  expect(texts()).toContain('Còn 2 liều');
  expect(box('Amoxicillin').props.accessibilityState.checked).toBe(false);

  await press(box('Amoxicillin'));

  expect(checkIn).toHaveBeenCalledWith('synthetic', 24, 'TAKEN', 4);
  expect(box('Amoxicillin').props.accessibilityState.checked).toBe(true);
  expect(texts()).toContain('Đã uống');
  expect(texts()).toContain('Còn 1 liều');
  expect(handlers.onOpenMedicine).not.toHaveBeenCalled();
});

it('takes the mark back from the undo bar', async () => {
  await renderHome();
  await press(box('Amoxicillin'));
  await press(button('Hoàn tác'));

  expect(checkIn).toHaveBeenLastCalledWith('synthetic', 24, 'PENDING', 4);
  expect(box('Amoxicillin').props.accessibilityState.checked).toBe(false);
  expect(button('Hoàn tác')).toBeUndefined();
});

it('takes the mark back by tapping the ticked box after the bar is gone', async () => {
  await renderHome();
  await press(box('Amoxicillin'));
  await ReactTestRenderer.act(async () => {
    jest.advanceTimersByTime(10000);
  });
  expect(button('Hoàn tác')).toBeUndefined();

  await press(box('Amoxicillin'));
  expect(checkIn).toHaveBeenLastCalledWith('synthetic', 24, 'PENDING', 4);
  expect(box('Amoxicillin').props.accessibilityState.checked).toBe(false);
});

it('unticks the dose and says so when it could not be saved', async () => {
  checkIn.mockRejectedValueOnce(new ApiError('Mất kết nối.', 0, '/x'));
  await renderHome();
  await press(box('Amoxicillin'));

  expect(box('Amoxicillin').props.accessibilityState.checked).toBe(false);
  expect(texts()).toContain('Mất kết nối.');
  expect(button('Hoàn tác')).toBeUndefined();
});

it('does not claim a dose was not saved when no answer came back', async () => {
  checkIn.mockRejectedValueOnce(new Error('Aborted'));
  await renderHome();
  await press(box('Amoxicillin'));

  expect(texts()).toContain(
    'Chưa rõ đã ghi được Amoxicillin chưa. Kiểm tra mạng rồi đánh dấu lại.',
  );
  // Marking it again is safe: the server keeps one record per dose.
  await press(box('Amoxicillin'));
  expect(checkIn).toHaveBeenCalledTimes(2);
  expect(box('Amoxicillin').props.accessibilityState.checked).toBe(true);
});

it('sends one request for a double tap', async () => {
  let finish!: () => void;
  checkIn.mockReturnValueOnce(
    new Promise<void>(resolve => {
      finish = resolve;
    }),
  );
  await renderHome();
  await press(box('Amoxicillin'));
  await press(box('Amoxicillin'));
  expect(checkIn).toHaveBeenCalledTimes(1);
  await ReactTestRenderer.act(async () => finish());
  expect(box('Amoxicillin').props.accessibilityState.checked).toBe(true);
});

it('shows how much to take and which dose is late', async () => {
  await renderHome();
  expect(box('Amoxicillin').props.accessibilityLabel).toContain('Trễ giờ');
  expect(box('Amoxicillin').props.accessibilityLabel).toContain('1 gói');
  expect(box('Siro ho').props.accessibilityLabel).not.toContain('Trễ giờ');
});

it('does not offer to tick tomorrow', async () => {
  await renderHome();
  await press(button('Ngày mai, 1 mục'));
  expect(texts()).toContain('Kẽm');
  expect(boxes()).toHaveLength(0);
});

it.each([
  ['a view-only profile', { canEdit: false }],
  ['the whole family', { profileId: null }],
])('offers neither ticking nor scanning for %s', async (_name, props) => {
  await renderHome(props);
  expect(texts()).toContain('Amoxicillin');
  expect(boxes()).toHaveLength(0);
  expect(button('Quét đơn thuốc')).toBeUndefined();
});

it('opens the scanner from Home, and hides it when scanning is off', async () => {
  await renderHome();
  await press(button('Quét đơn thuốc'));
  expect(handlers.onScanPrescription).toHaveBeenCalledTimes(1);

  await ReactTestRenderer.act(async () => view.unmount());
  await renderHome({ onScanPrescription: undefined });
  expect(button('Quét đơn thuốc')).toBeUndefined();
});

describe('reminder of doses nobody has recorded', () => {
  const REMINDER = /^Có \d+ liều chưa ghi nhận hôm nay/;
  const reminder = () =>
    view.root.findAll(
      node =>
        typeof node.type !== 'string' &&
        REMINDER.test(node.props.accessibilityLabel ?? '') &&
        typeof node.props.onPress === 'function',
    )[0];
  const at = (hour: number, minute = 0) =>
    jest.setSystemTime(new Date(2026, 11, 30, hour, minute));

  it('appears once a dose is two hours late and opens the schedule', async () => {
    at(9, 59);
    await renderHome();
    expect(reminder()).toBeUndefined();
    await ReactTestRenderer.act(async () => view.unmount());

    at(10);
    await renderHome();
    expect(texts()).toContain('Có 1 liều chưa ghi nhận hôm nay');
    await press(reminder());
    expect(handlers.onOpenMedicine).toHaveBeenCalledTimes(1);
  });

  it('counts only late doses and goes away once they are ticked', async () => {
    at(22);
    await renderHome();
    expect(texts()).toContain('Có 2 liều chưa ghi nhận hôm nay');
    await press(box('Siro ho'));
    expect(texts()).toContain('Có 1 liều chưa ghi nhận hôm nay');
    await press(box('Amoxicillin'));
    expect(reminder()).toBeUndefined();
  });

  it.each([
    ['a view-only profile', { canEdit: false }],
    ['the whole family', { profileId: null }],
  ])('stays away for %s', async (_name, props) => {
    at(22);
    await renderHome(props);
    expect(reminder()).toBeUndefined();
  });
});
