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

beforeEach(() => {
  jest.mocked(getMyFamilies).mockResolvedValue([]);
  jest.mocked(getDashboardOverview).mockResolvedValue({
    todayTasks: [],
    tomorrowTasks: [],
    unreadNotifications: 0,
  });
  jest.mocked(getPatientBookings).mockResolvedValue({
    content: [],
    page: 0,
    size: 30,
    totalElements: 0,
    totalPages: 0,
    last: true,
  });
});

async function renderHome(canBook: boolean | undefined) {
  const onOpenFamily = jest.fn();
  const onOpenBooking = jest.fn();
  let renderer!: ReactTestRenderer.ReactTestRenderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(
      <HomeScreen
        accessToken="synthetic"
        colors={getColors('light')}
        displayName="Chị Lan"
        profileId={3}
        profileName="RN Demo Family"
        role="USER"
        canBook={canBook}
        onOpenFamily={onOpenFamily}
        onOpenNotifications={jest.fn()}
        onOpenMedicine={jest.fn()}
        onOpenAppointment={jest.fn()}
        onOpenVaccination={jest.fn()}
        onOpenBooking={onOpenBooking}
        onOpenBookingHistory={jest.fn()}
      />,
    );
  });
  return { renderer, onOpenFamily, onOpenBooking };
}

function pressables(
  renderer: ReactTestRenderer.ReactTestRenderer,
  match: (label: string) => boolean,
) {
  return renderer.root.findAll(
    node =>
      typeof node.type !== 'string' &&
      typeof node.props.onPress === 'function' &&
      typeof node.props.accessibilityLabel === 'string' &&
      match(node.props.accessibilityLabel),
  );
}

it('offers to pick someone else instead of booking for a view-only profile', async () => {
  const { renderer, onOpenFamily, onOpenBooking } = await renderHome(false);

  expect(
    renderer.root.findAllByProps({ children: 'Hồ sơ chỉ xem' }),
  ).not.toHaveLength(0);
  expect(
    pressables(renderer, label => label.startsWith('Đặt khám cho')),
  ).toHaveLength(0);

  const [card] = pressables(
    renderer,
    label =>
      label === 'Hồ sơ RN Demo Family chỉ xem. Chọn người khác để đặt khám',
  );
  expect(card).toBeDefined();
  await ReactTestRenderer.act(async () => {
    card.props.onPress();
  });
  expect(onOpenFamily).toHaveBeenCalledTimes(1);
  expect(onOpenBooking).not.toHaveBeenCalled();
});

it('keeps the booking card for a profile the user can edit', async () => {
  const { renderer } = await renderHome(undefined);

  expect(
    renderer.root.findAllByProps({ children: 'Hồ sơ chỉ xem' }),
  ).toHaveLength(0);
  expect(
    pressables(renderer, label => label.startsWith('Đặt khám cho')),
  ).not.toHaveLength(0);
});

it('lays the shortcuts out two per row when the text is large', async () => {
  const dimensions = jest
    .spyOn(require('react-native'), 'useWindowDimensions')
    .mockReturnValue({ width: 412, height: 915, scale: 2.6, fontScale: 2 });
  try {
    const { renderer } = await renderHome(true);
    const tile = pressables(renderer, label => label === 'Thuốc')[0];
    const style = tile.props.style({ pressed: false });
    expect(style).toContainEqual({ flexBasis: '45%' });
  } finally {
    dimensions.mockRestore();
  }
});
