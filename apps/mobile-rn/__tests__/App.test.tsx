/**
 * @format
 */

import React from 'react';
import ReactTestRenderer from 'react-test-renderer';
import App from '../App';
import type { AuthSession } from '../src/api/auth';

let mockStoredSession: AuthSession | null = null;
let mockHasCompletedOnboarding = false;

jest.mock('../src/auth/session', () => ({
  hasCompletedOnboarding: jest.fn(async () => mockHasCompletedOnboarding),
  loadCareContext: jest.fn(async () => null),
  saveCareContext: jest.fn(async () => undefined),
}));

jest.mock('../src/auth/sessionManager', () => ({
  refreshStoredSession: jest.fn(async () => mockStoredSession),
  restoreStoredSession: jest.fn(async () => mockStoredSession),
}));

jest.mock('../src/api/http', () => ({
  configureAuthRecovery: jest.fn(),
}));

jest.mock('react-native-safe-area-context', () => ({
  SafeAreaProvider: ({ children }: { children: React.ReactNode }) => children,
  SafeAreaView: ({ children }: { children: React.ReactNode }) => children,
}));

jest.mock('../src/screens/OnboardingScreen', () => ({
  OnboardingScreen: () => {
    const ReactRuntime = require('react');
    const { Text: NativeText } = require('react-native');
    return ReactRuntime.createElement(NativeText, null, 'RN onboarding root');
  },
}));
jest.mock('../src/screens/LoginScreen', () => ({
  LoginScreen: () => {
    const ReactRuntime = require('react');
    const { Text: NativeText } = require('react-native');
    return ReactRuntime.createElement(NativeText, null, 'RN login root');
  },
}));
jest.mock('../src/screens/AdminLandingScreen', () => ({
  AdminLandingScreen: () => {
    const ReactRuntime = require('react');
    const { Text: NativeText } = require('react-native');
    return ReactRuntime.createElement(NativeText, null, 'RN admin root');
  },
}));
jest.mock('../src/screens/CommunityArticlesScreen', () => ({
  CommunityArticlesScreen: ({ role }: { role: string }) => {
    const ReactRuntime = require('react');
    const { Text: NativeText } = require('react-native');
    return ReactRuntime.createElement(NativeText, null, `RN articles ${role}`);
  },
}));
jest.mock('../src/screens/AdminModerationScreen', () => ({
  AdminModerationScreen: () => {
    const ReactRuntime = require('react');
    const { Text: NativeText } = require('react-native');
    return ReactRuntime.createElement(NativeText, null, 'RN admin moderation');
  },
}));
jest.mock('../src/screens/ProfileSetupScreen', () => ({
  ProfileSetupScreen: () => {
    const ReactRuntime = require('react');
    const { Text: NativeText } = require('react-native');
    return ReactRuntime.createElement(
      NativeText,
      null,
      'RN profile setup root',
    );
  },
}));
jest.mock('../src/screens/HomeScreen', () => ({
  HomeScreen: () => {
    const ReactRuntime = require('react');
    const { Text: NativeText } = require('react-native');
    return ReactRuntime.createElement(NativeText, null, 'RN main root');
  },
}));

const userSession: AuthSession = {
  accessToken: 'access-token',
  refreshToken: 'refresh-token',
  user: { id: 1, email: 'user@rn-local.example.test', role: 'USER' },
  profileId: 10,
  isProfileComplete: true,
};

async function renderSettledApp() {
  let renderer: ReactTestRenderer.ReactTestRenderer;
  await ReactTestRenderer.act(async () => {
    renderer = ReactTestRenderer.create(<App />);
    await new Promise<void>(resolve => {
      setTimeout(() => resolve(), 0);
    });
    await Promise.resolve();
  });
  return renderer!;
}

function hasRootText(
  renderer: ReactTestRenderer.ReactTestRenderer,
  expected: string,
) {
  const { Text: NativeText } = require('react-native');
  return renderer.root
    .findAllByType(NativeText)
    .some(node => node.props.children === expected);
}

describe('App root routing', () => {
  afterEach(() => {
    mockStoredSession = null;
    mockHasCompletedOnboarding = false;
    jest.clearAllMocks();
  });

  it('renders onboarding for a new anonymous session', async () => {
    const renderer = await renderSettledApp();
    expect(hasRootText(renderer, 'RN onboarding root')).toBe(true);
  });

  it('renders login for an onboarded anonymous session', async () => {
    mockHasCompletedOnboarding = true;
    const renderer = await renderSettledApp();
    expect(hasRootText(renderer, 'RN login root')).toBe(true);
  });

  it('routes an incomplete USER session to profile setup', async () => {
    mockHasCompletedOnboarding = true;
    mockStoredSession = { ...userSession, isProfileComplete: false };
    const renderer = await renderSettledApp();
    expect(hasRootText(renderer, 'RN profile setup root')).toBe(true);
  });

  it('routes ADMIN away from the patient main shell', async () => {
    mockHasCompletedOnboarding = true;
    mockStoredSession = {
      ...userSession,
      user: { ...userSession.user, role: 'ADMIN' },
    };
    const renderer = await renderSettledApp();
    expect(hasRootText(renderer, 'RN admin root')).toBe(true);
    expect(hasRootText(renderer, 'RN main root')).toBe(false);
  });

  it('groups reports, groups and articles under one admin Cộng đồng tab', async () => {
    mockHasCompletedOnboarding = true;
    mockStoredSession = {
      ...userSession,
      user: { ...userSession.user, role: 'ADMIN' },
    };
    const renderer = await renderSettledApp();
    const findTab = (label: string) =>
      renderer.root.find(
        node =>
          node.props.accessibilityLabel === label &&
          node.props.accessibilityRole === 'tab' &&
          typeof node.props.onPress === 'function',
      );
    const press = async (label: string) => {
      await ReactTestRenderer.act(async () => {
        findTab(label).props.onPress();
      });
    };
    const adminTabLabels = renderer.root
      .findAll(
        node =>
          node.props.accessibilityRole === 'tab' &&
          typeof node.props.onPress === 'function' &&
          String(node.props.accessibilityLabel).startsWith('Quản trị: '),
      )
      .map(node => node.props.accessibilityLabel);
    expect(adminTabLabels).toEqual([
      'Quản trị: Tổng quan',
      'Quản trị: Người dùng',
      'Quản trị: Bác sĩ',
      'Quản trị: Cộng đồng',
    ]);

    await press('Quản trị: Cộng đồng');
    expect(hasRootText(renderer, 'RN admin moderation')).toBe(true);
    expect(findTab('Cộng đồng: Báo cáo').props.accessibilityState).toEqual({
      selected: true,
    });

    await press('Cộng đồng: Cẩm nang');
    expect(hasRootText(renderer, 'RN articles ADMIN')).toBe(true);

    // Tapping the active bottom tab again keeps the chosen section.
    await press('Quản trị: Cộng đồng');
    expect(hasRootText(renderer, 'RN articles ADMIN')).toBe(true);

    await press('Quản trị: Tổng quan');
    expect(hasRootText(renderer, 'RN admin root')).toBe(true);
    expect(() => findTab('Cộng đồng: Báo cáo')).toThrow();
  });

  it('routes a complete USER session to the main shell', async () => {
    mockHasCompletedOnboarding = true;
    mockStoredSession = userSession;
    const renderer = await renderSettledApp();
    expect(hasRootText(renderer, 'RN main root')).toBe(true);
  });
});
