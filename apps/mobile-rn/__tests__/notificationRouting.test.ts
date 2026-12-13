import { resolveNotificationRouting } from '../src/navigation/notificationRouting';

function notification(
  overrides: Partial<Parameters<typeof resolveNotificationRouting>[0]> = {},
) {
  return {
    id: 10,
    title: 'Thông báo',
    message: 'Nội dung',
    type: 'SYSTEM',
    isRead: false,
    createdAt: '2026-09-23T00:00:00Z',
    ...overrides,
  };
}

describe('resolveNotificationRouting', () => {
  it('routes role-scoped booking notifications safely', () => {
    expect(
      resolveNotificationRouting(
        notification({ referenceType: 'BOOKING_REQUEST' }),
        'DOCTOR',
      ),
    ).toEqual({ destination: 'booking' });
    expect(
      resolveNotificationRouting(
        notification({ referenceType: 'BOOKING_WORKSPACE' }),
        'USER',
      ),
    ).toEqual({ destination: 'unhandled' });
  });

  it('preserves valid group targets and consumes malformed references', () => {
    expect(
      resolveNotificationRouting(
        notification({ referenceType: 'GROUP_CHAT', referenceId: 4 }),
        'USER',
      ),
    ).toEqual({ destination: 'group-chat', groupId: 4 });
    expect(
      resolveNotificationRouting(
        notification({ referenceType: 'GROUP_POST', referenceId: 4 }),
        'USER',
      ),
    ).toEqual({ destination: 'group-post', groupId: 4 });
    expect(
      resolveNotificationRouting(
        notification({ referenceType: 'GROUP_CHAT', referenceId: 0 }),
        'USER',
      ),
    ).toEqual({ destination: 'consume', refreshUser: false });
  });

  it('supports consultation, family and fallback notification routes', () => {
    expect(
      resolveNotificationRouting(
        notification({ referenceType: 'CONSULTATION_ROOM', referenceId: 7 }),
        'USER',
      ),
    ).toEqual({ destination: 'consultation', bookingId: 7 });
    expect(
      resolveNotificationRouting(notification({ type: 'CHAT' }), 'USER'),
    ).toEqual({ destination: 'family' });
    expect(
      resolveNotificationRouting(
        notification({ referenceType: 'HEALTH_PROFILE' }),
        'USER',
      ),
    ).toEqual({ destination: 'medical-profile' });
    expect(
      resolveNotificationRouting(
        notification({ referenceType: 'ADMIN_USER_STATUS' }),
        'ADMIN',
      ),
    ).toEqual({ destination: 'consume', refreshUser: true });
  });

  it('opens verification only for user accounts', () => {
    expect(
      resolveNotificationRouting(
        notification({ referenceType: 'DOCTOR_VERIFICATION' }),
        'USER',
      ),
    ).toEqual({ destination: 'doctor-verification' });
    expect(
      resolveNotificationRouting(
        notification({ referenceType: 'DOCTOR_VERIFICATION' }),
        'DOCTOR',
      ),
    ).toEqual({ destination: 'unhandled' });
  });

  it('opens the consultation room for a new consultation message', () => {
    expect(
      resolveNotificationRouting(
        notification({
          type: 'CHAT',
          referenceType: 'BOOKING_REQUEST',
          referenceId: 31,
        }),
        'USER',
      ),
    ).toEqual({ destination: 'consultation', bookingId: 31 });
    expect(
      resolveNotificationRouting(
        notification({ type: 'APPOINTMENT', referenceType: 'BOOKING_REQUEST' }),
        'USER',
      ),
    ).toEqual({ destination: 'booking' });
  });

  it('opens family management for invitations and the family tab for chat', () => {
    expect(
      resolveNotificationRouting(
        notification({ referenceType: 'FAMILY_INVITATION' }),
        'USER',
      ),
    ).toEqual({ destination: 'family-manage' });
    expect(
      resolveNotificationRouting(
        notification({ referenceType: 'FAMILY_CHAT' }),
        'USER',
      ),
    ).toEqual({ destination: 'family' });
  });

  it('does not route main-shell resources to admin or unknown roles', () => {
    expect(
      resolveNotificationRouting(
        notification({ referenceType: 'FAMILY' }),
        'ADMIN',
      ),
    ).toEqual({ destination: 'unhandled' });
    expect(
      resolveNotificationRouting(
        notification({ referenceType: 'GROUP_CHAT', referenceId: 4 }),
        undefined,
      ),
    ).toEqual({ destination: 'unhandled' });
    expect(
      resolveNotificationRouting(
        notification({ referenceType: 'ADMIN_USER_STATUS' }),
        'USER',
      ),
    ).toEqual({ destination: 'unhandled' });
  });
});

it.each([
  ['MEDICATION_LOG', 'medications'],
  ['APPOINTMENT', 'appointments'],
  ['GROWTH_RECORD', 'growth'],
])('resolves the owner before opening %s', (referenceType, screen) => {
  const item = notification({ referenceType, referenceId: 11 });
  expect(resolveNotificationRouting(item, 'USER')).toEqual({
    destination: 'care',
    screen,
    ...(referenceType === 'APPOINTMENT' ? {} : { recordId: 11 }),
  });
  expect(resolveNotificationRouting(item, 'ADMIN')).toEqual({
    destination: 'unhandled',
  });
});

it.each(['MEDICATION_LOG', 'GROWTH_RECORD'])(
  'does not open a generic screen when %s has no valid record ID',
  referenceType => {
    for (const referenceId of [undefined, 0, -1, 1.5]) {
      expect(
        resolveNotificationRouting(
          notification({ referenceType, referenceId }),
          'USER',
        ),
      ).toEqual({ destination: 'consume', refreshUser: false });
    }
  },
);

it.each(['USER', 'DOCTOR'] as const)(
  'opens the referenced appointment for %s',
  role => {
    expect(
      resolveNotificationRouting(
        notification({
          type: 'APPOINTMENT',
          referenceType: 'BOOKING_REQUEST',
          referenceId: 42,
        }),
        role,
      ),
    ).toEqual({ destination: 'booking', bookingId: 42 });
  },
);
