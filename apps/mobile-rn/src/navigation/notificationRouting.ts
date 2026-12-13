import type { UserRole } from '../api/auth';
import type { NotificationItem } from '../api/notifications';

export type NotificationRoutingDecision =
  | {
      destination:
        | 'home'
        | 'family'
        | 'family-manage'
        | 'profile'
        | 'medications'
        | 'medical-profile'
        | 'doctor-verification';
    }
  | { destination: 'booking'; bookingId?: number }
  | {
      destination: 'care';
      screen: 'medications' | 'growth' | 'appointments';
      recordId?: number;
    }
  | { destination: 'consultation'; bookingId: number }
  | { destination: 'group-chat'; groupId: number }
  | { destination: 'group-post'; groupId: number }
  | { destination: 'article'; articleId: number }
  | { destination: 'consume'; refreshUser: boolean }
  | { destination: 'unhandled' };

/** Mirrors the legacy notification routing contract without React state. */
export function resolveNotificationRouting(
  notification: NotificationItem,
  role: UserRole | null | undefined,
): NotificationRoutingDecision {
  const referenceType = notification.referenceType?.trim().toUpperCase();
  const notificationType = notification.type.trim().toUpperCase();
  const referenceId = notification.referenceId;

  switch (referenceType) {
    case 'BOOKING_REQUEST':
      // A new consultation message points at its booking: open that room.
      if (
        (role === 'DOCTOR' || role === 'USER') &&
        notificationType === 'CHAT' &&
        validId(referenceId)
      ) {
        return { destination: 'consultation', bookingId: referenceId };
      }
      if ((role === 'DOCTOR' || role === 'USER') && validId(referenceId)) {
        return { destination: 'booking', bookingId: referenceId };
      }
      return role === 'DOCTOR' || role === 'USER'
        ? { destination: 'booking' }
        : { destination: 'unhandled' };
    case 'BOOKING_WORKSPACE':
      return role === 'DOCTOR'
        ? { destination: 'booking' }
        : { destination: 'unhandled' };
    case 'BOOKING_HISTORY':
      return role === 'DOCTOR' || role === 'USER'
        ? { destination: 'booking' }
        : { destination: 'unhandled' };
    case 'CONSULTATION_ROOM':
      return role === 'DOCTOR' || role === 'USER'
        ? validId(referenceId)
          ? { destination: 'consultation', bookingId: referenceId }
          : { destination: 'consume', refreshUser: false }
        : { destination: 'unhandled' };
    case 'DOCTOR_VERIFICATION':
      return role === 'USER'
        ? { destination: 'doctor-verification' }
        : { destination: 'unhandled' };
    case 'ADMIN_USER_ROLE':
    case 'ADMIN_USER_STATUS':
      return role === 'ADMIN'
        ? { destination: 'consume', refreshUser: true }
        : { destination: 'unhandled' };
    case 'GROUP_CHAT':
      return canAccessMain(role) && validId(referenceId)
        ? { destination: 'group-chat', groupId: referenceId }
        : canAccessMain(role)
        ? { destination: 'consume', refreshUser: false }
        : { destination: 'unhandled' };
    case 'GROUP_POST':
      return canAccessMain(role) && validId(referenceId)
        ? { destination: 'group-post', groupId: referenceId }
        : canAccessMain(role)
        ? { destination: 'consume', refreshUser: false }
        : { destination: 'unhandled' };
    case 'ARTICLE':
      // Comments, replies and removals of a Cẩm nang article.
      return canAccessMain(role) && validId(referenceId)
        ? { destination: 'article', articleId: referenceId }
        : canAccessMain(role)
        ? { destination: 'consume', refreshUser: false }
        : { destination: 'unhandled' };
    case 'FAMILY':
    case 'FAMILY_INVITATION':
      // Invitations and membership changes are handled in "Gia đình của tôi".
      return canAccessMain(role)
        ? { destination: 'family-manage' }
        : { destination: 'unhandled' };
    case 'FAMILY_CHAT':
      return canAccessMain(role)
        ? { destination: 'family' }
        : { destination: 'unhandled' };
    case 'MEDICATION_LOG':
    case 'GROWTH_RECORD':
      if (!canAccessMain(role)) return { destination: 'unhandled' };
      if (!validId(referenceId))
        return { destination: 'consume', refreshUser: false };
      return {
        destination: 'care',
        screen: referenceType === 'MEDICATION_LOG' ? 'medications' : 'growth',
        recordId: referenceId,
      };
    case 'APPOINTMENT':
      return canAccessMain(role)
        ? { destination: 'care', screen: 'appointments' }
        : { destination: 'unhandled' };
    case 'HEALTH_PROFILE':
    case 'MEDICAL_PROFILE':
    case 'PROFILE':
      return canAccessMain(role)
        ? { destination: 'medical-profile' }
        : { destination: 'unhandled' };
  }

  switch (notificationType) {
    case 'FAMILY':
      return canAccessMain(role)
        ? { destination: 'family' }
        : { destination: 'unhandled' };
    case 'MEDICATION':
      return canAccessMain(role)
        ? { destination: 'medications' }
        : { destination: 'unhandled' };
    case 'APPOINTMENT':
      return role === 'DOCTOR'
        ? { destination: 'booking' }
        : role === 'USER'
        ? { destination: 'home' }
        : { destination: 'unhandled' };
    case 'GROWTH':
      return canAccessMain(role)
        ? { destination: 'profile' }
        : { destination: 'unhandled' };
    case 'CHAT':
      return role === 'DOCTOR'
        ? { destination: 'booking' }
        : role === 'USER'
        ? { destination: 'family' }
        : { destination: 'unhandled' };
    default:
      return { destination: 'consume', refreshUser: false };
  }
}

function canAccessMain(role: UserRole | null | undefined): boolean {
  return role === 'USER' || role === 'DOCTOR';
}

function validId(value: number | undefined): value is number {
  return typeof value === 'number' && Number.isInteger(value) && value > 0;
}
