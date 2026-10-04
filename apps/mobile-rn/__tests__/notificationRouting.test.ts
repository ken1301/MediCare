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
