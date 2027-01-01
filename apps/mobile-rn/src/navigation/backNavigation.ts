import type { MainTab } from '../components/BottomTabBar';
import type { RootRoute } from './guards';

export type OverlayRoute =
  | 'ai-chat'
  | 'care-agent'
  | 'notifications'
  | 'medications'
  | 'medicine-cabinet'
  | 'ocr'
  | 'vaccinations'
  | 'appointments'
  | 'booking'
  | 'new-booking'
  | 'consultation'
  | 'growth'
  | 'medical-profile'
  | 'personal-medical-profile'
  | 'family-chat'
  | 'doctor-verification'
  | 'family-manage'
  | 'medication-reminders'
  | null;

export type BackAction =
  | { type: 'open-overlay'; overlay: OverlayRoute }
  | { type: 'close-overlay' }
  | { type: 'select-tab'; tab: MainTab }
  | { type: 'exit' };

export type ConsultationReturnOverlay = Exclude<OverlayRoute, 'consultation'>;

export function resolveBackAction({
  rootRoute,
  activeTab,
  activeOverlay,
  selectedBookingId,
  consultationReturnOverlay,
  scanOpenedFromHome,
  agentReturnOverlay,
}: {
  rootRoute: RootRoute;
  activeTab: MainTab;
  activeOverlay: OverlayRoute;
  selectedBookingId?: number | null;
  consultationReturnOverlay?: ConsultationReturnOverlay;
  scanOpenedFromHome?: boolean;
  /** Set when the agent was opened from a prescription scan. */
  agentReturnOverlay?: 'ocr' | 'medications';
}): BackAction {
  if (rootRoute !== 'main') {
    return { type: 'exit' };
  }

  if (activeOverlay === 'consultation' && selectedBookingId) {
    return consultationReturnOverlay
      ? { type: 'open-overlay', overlay: consultationReturnOverlay }
      : { type: 'close-overlay' };
  }
  if (activeOverlay === 'ocr' && !scanOpenedFromHome) {
    return { type: 'open-overlay', overlay: 'medications' };
  }
  if (activeOverlay === 'care-agent' && agentReturnOverlay) {
    return { type: 'open-overlay', overlay: agentReturnOverlay };
  }
  if (activeOverlay) {
    return { type: 'close-overlay' };
  }
  if (activeTab !== 'home') {
    return { type: 'select-tab', tab: 'home' };
  }
  return { type: 'exit' };
}
