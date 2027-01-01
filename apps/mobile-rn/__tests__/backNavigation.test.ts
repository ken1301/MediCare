import { resolveBackAction } from '../src/navigation/backNavigation';

describe('Android back navigation parity', () => {
  it('returns to booking from a consultation room', () => {
    expect(
      resolveBackAction({
        rootRoute: 'main',
        activeTab: 'messages',
        activeOverlay: 'consultation',
        selectedBookingId: 17,
        consultationReturnOverlay: 'booking',
      }),
    ).toEqual({ type: 'open-overlay', overlay: 'booking' });
  });

  it('returns to the messages tab when consultation started there', () => {
    expect(
      resolveBackAction({
        rootRoute: 'main',
        activeTab: 'messages',
        activeOverlay: 'consultation',
        selectedBookingId: 17,
        consultationReturnOverlay: null,
      }),
    ).toEqual({ type: 'close-overlay' });
  });

  it('returns to notification center when consultation started there', () => {
    expect(
      resolveBackAction({
        rootRoute: 'main',
        activeTab: 'home',
        activeOverlay: 'consultation',
        selectedBookingId: 17,
        consultationReturnOverlay: 'notifications',
      }),
    ).toEqual({ type: 'open-overlay', overlay: 'notifications' });
  });

  it('returns to medication from the OCR overlay', () => {
    expect(
      resolveBackAction({
        rootRoute: 'main',
        activeTab: 'home',
        activeOverlay: 'ocr',
      }),
    ).toEqual({ type: 'open-overlay', overlay: 'medications' });
  });

  it('leaves the agent for the screen it was opened from', () => {
    const agent = {
      rootRoute: 'main',
      activeTab: 'home',
      activeOverlay: 'care-agent',
    } as const;
    expect(resolveBackAction({ ...agent, agentReturnOverlay: 'ocr' })).toEqual({
      type: 'open-overlay',
      overlay: 'ocr',
    });
    expect(resolveBackAction(agent)).toEqual({ type: 'close-overlay' });
  });

  it('closes an overlay before changing the selected tab', () => {
    expect(
      resolveBackAction({
        rootRoute: 'main',
        activeTab: 'profile',
        activeOverlay: 'doctor-verification',
      }),
    ).toEqual({ type: 'close-overlay' });
    expect(
      resolveBackAction({
        rootRoute: 'main',
        activeTab: 'profile',
        activeOverlay: null,
      }),
    ).toEqual({ type: 'select-tab', tab: 'home' });
  });

  it('lets Android handle back outside the authenticated main shell', () => {
    expect(
      resolveBackAction({
        rootRoute: 'login',
        activeTab: 'home',
        activeOverlay: null,
      }),
    ).toEqual({ type: 'exit' });
  });
});

it('returns from a scan to Home when that is where it was opened', () => {
  const scan = {
    rootRoute: 'main',
    activeTab: 'home',
    activeOverlay: 'ocr',
  } as const;
  expect(resolveBackAction({ ...scan, scanOpenedFromHome: true })).toEqual({
    type: 'close-overlay',
  });
  expect(resolveBackAction(scan)).toEqual({
    type: 'open-overlay',
    overlay: 'medications',
  });
});
