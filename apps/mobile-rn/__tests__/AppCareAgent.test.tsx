import React from 'react';
import { BackHandler } from 'react-native';
import ReactTestRenderer from 'react-test-renderer';
import App from '../App';
import { cancelActionDraft } from '../src/api/actionDrafts';
import type { AuthSession } from '../src/api/auth';
import { ApiError } from '../src/api/http';
import { prescriptionStore } from '../src/auth/session';
import { BookingScreen } from '../src/screens/BookingScreen';
import { AiChatScreen } from '../src/screens/AiChatScreen';
import { CareAgentScreen } from '../src/screens/CareAgentScreen';
import { HomeScreen } from '../src/screens/HomeScreen';
import { MedicalProfileScreen } from '../src/screens/MedicalProfileScreen';
import { MedicationScreen } from '../src/screens/MedicationScreen';
import { OcrScreen } from '../src/screens/OcrScreen';
import { ProfileScreen } from '../src/screens/ProfileScreen';
import { BottomTabBar } from '../src/components/BottomTabBar';
import { CareSwitcherSheet } from '../src/components/CareSwitcherSheet';

let mockSession: AuthSession;
let mockAgentFlag = true;
let mockCareContext: unknown = null;

jest.mock('../src/config/runtime', () => ({
  ...jest.requireActual('../src/config/runtime'),
  AI_CHAT_FEATURE_ENABLED: true,
  OCR_FEATURE_ENABLED: true,
  get CARE_AGENT_FEATURE_ENABLED() {
    return mockAgentFlag;
  },
}));
jest.mock('../src/auth/session', () => ({
  hasCompletedOnboarding: jest.fn(async () => true),
  loadCareContext: jest.fn(async () => null),
  saveCareContext: jest.fn(async () => undefined),
  prescriptionStore: jest.fn(),
}));
jest.mock('../src/auth/sessionManager', () => ({
  refreshStoredSession: jest.fn(async () => mockSession),
  restoreStoredSession: jest.fn(async () => mockSession),
}));
jest.mock('../src/navigation/restoreCareContext', () => ({
  restoreCareContext: jest.fn(async () => mockCareContext),
}));
jest.mock('../src/api/actionDrafts', () => ({ cancelActionDraft: jest.fn() }));
jest.mock('react-native-safe-area-context', () => ({
  SafeAreaProvider: ({ children }: { children: React.ReactNode }) => children,
  SafeAreaView: ({ children }: { children: React.ReactNode }) => children,
}));
jest.mock('../src/screens/HomeScreen', () => ({ HomeScreen: () => null }));
jest.mock('../src/screens/AiChatScreen', () => ({ AiChatScreen: () => null }));
jest.mock('../src/screens/CareAgentScreen', () => ({
  CareAgentScreen: () => null,
}));
jest.mock('../src/screens/OcrScreen', () => ({ OcrScreen: () => null }));
jest.mock('../src/screens/MedicationScreen', () => ({
  MedicationScreen: () => null,
}));
jest.mock('../src/screens/BookingScreen', () => ({
  BookingScreen: () => null,
}));
jest.mock('../src/screens/ProfileScreen', () => ({
  ProfileScreen: () => null,
}));
jest.mock('../src/screens/MedicalProfileScreen', () => ({
  MedicalProfileScreen: () => null,
}));
jest.mock('../src/components/CareSwitcherSheet', () => ({
  CareSwitcherSheet: () => null,
}));

const act = ReactTestRenderer.act;
const cancel = jest.mocked(cancelActionDraft);
const save = jest.fn();
const load = jest.fn();
let root: ReactTestRenderer.ReactTestRenderer;
let hardwareBack: () => boolean;

const session = (role: 'USER' | 'DOCTOR' = 'USER'): AuthSession => ({
  accessToken: 't',
  refreshToken: 'r',
  user: { id: 1, email: 'user@rn-local.example.test', role },
  profileId: 10,
  isProfileComplete: true,
});
const props = (type: React.ElementType) => root.root.findByType(type).props;
const shows = (type: React.ElementType) =>
  root.root.findAllByType(type).length > 0;
const run = (work: () => unknown) =>
  act(async () => {
    await work();
  });
const render = () =>
  run(async () => {
    root = ReactTestRenderer.create(<App />);
    await new Promise<void>(resolve => setTimeout(() => resolve(), 0));
  });
async function openPersonalScan() {
  await run(() => props(BottomTabBar).onSelect('profile'));
  await run(() => props(ProfileScreen).onOpenMedicalProfile());
  await run(() => props(MedicalProfileScreen).onOpenMedication());
  await run(() => props(MedicationScreen).onOpenOcr());
}
async function openFromScan() {
  await render();
  await run(() => props(HomeScreen).onScanPrescription());
  await run(() => props(OcrScreen).onAskAgent(40));
}

beforeEach(() => {
  jest.clearAllMocks();
  mockSession = session();
  mockAgentFlag = true;
  mockCareContext = null;
  save.mockResolvedValue(undefined);
  load.mockResolvedValue(undefined);
  jest.mocked(prescriptionStore).mockReturnValue({ load, save });
  cancel.mockResolvedValue({} as never);
  jest.spyOn(BackHandler, 'addEventListener').mockImplementation(((
    _: string,
    listener: () => boolean,
  ) => {
    hardwareBack = listener;
    return { remove: jest.fn() };
  }) as never);
});
afterEach(() => run(() => root.unmount()));

it('home opens the agent for a profile the user may edit', async () => {
  await render();
  await run(() => props(HomeScreen).onOpenAiChat());
  expect(props(CareAgentScreen)).toMatchObject({
    profileId: 10,
    prescriptionDraftId: undefined,
    onEditPrescription: undefined,
  });
  await run(() => props(CareAgentScreen).onOpenGeneral());
  expect(shows(AiChatScreen)).toBe(true);
});

it('a view-only profile opens the general chat', async () => {
  await render();
  await run(() =>
    props(CareSwitcherSheet).onSelect({
      sessionUserId: 1,
      familyId: 3,
      profileId: 12,
      fullName: 'Ông Ba',
      canEdit: false,
    }),
  );
  await run(() => props(HomeScreen).onOpenAiChat());
  expect(shows(CareAgentScreen)).toBe(false);
  expect(shows(AiChatScreen)).toBe(true);
});

it('the flag off keeps the present assistant', async () => {
  mockAgentFlag = false;
  await render();
  await run(() => props(HomeScreen).onOpenAiChat());
  expect(shows(AiChatScreen)).toBe(true);
  await run(() => props(AiChatScreen).onBack());
  await run(() => props(HomeScreen).onScanPrescription());
  expect(props(OcrScreen).onAskAgent).toBeUndefined();
});

it('a doctor never opens the agent', async () => {
  mockSession = session('DOCTOR');
  await render();
  expect(shows(HomeScreen)).toBe(false);
  await openPersonalScan();
  expect(props(OcrScreen).onAskAgent).toBeUndefined();
});

it('asks about the user’s own scan, not the care recipient', async () => {
  await render();
  await run(() =>
    props(CareSwitcherSheet).onSelect({
      sessionUserId: 1,
      familyId: 3,
      profileId: 11,
      fullName: 'Bé Na',
      canEdit: true,
    }),
  );
  await openPersonalScan();
  await run(() => props(OcrScreen).onAskAgent(40));
  expect(props(CareAgentScreen)).toMatchObject({
    profileId: 10,
    familyId: null,
  });
  await run(() => hardwareBack());
  expect(props(OcrScreen).profileId).toBe(10);
});

it('switching the care recipient closes the agent', async () => {
  await render();
  await run(() => props(HomeScreen).onOpenAiChat());
  await run(() =>
    props(CareSwitcherSheet).onSelect({
      sessionUserId: 1,
      familyId: 3,
      profileId: 11,
      fullName: 'Bé Na',
      canEdit: true,
    }),
  );
  expect(shows(CareAgentScreen)).toBe(false);
});

it('goes back to the scan the question was about', async () => {
  await openFromScan();
  expect(props(CareAgentScreen).prescriptionDraftId).toBe(40);
  await run(() => hardwareBack());
  expect(shows(OcrScreen)).toBe(true);
  await run(() => props(OcrScreen).onAskAgent(40));
  await run(() => props(CareAgentScreen).onBack());
  expect(shows(OcrScreen)).toBe(true);
});

it('a prescription saved in the chat is not offered again by the scan', async () => {
  await openFromScan();
  await run(() => props(CareAgentScreen).onMedicationSaved());
  expect(prescriptionStore).toHaveBeenCalledWith(1, 10, null);
  expect(save).toHaveBeenCalledWith(null);
  // A new conversation must not attach the used prescription again.
  expect(props(CareAgentScreen).prescriptionDraftId).toBeUndefined();
  await run(() => hardwareBack());
  expect(shows(MedicationScreen)).toBe(true);
});

it('saving medicines leaves the scan alone when the agent opened from home', async () => {
  await render();
  await run(() => props(HomeScreen).onOpenAiChat());
  await run(() => props(CareAgentScreen).onMedicationSaved());
  expect(save).not.toHaveBeenCalled();
  expect(cancel).not.toHaveBeenCalled();
});

it('the stored scan follows the draft from the chat', async () => {
  // So the scan finds out by itself when a save got no answer.
  load.mockResolvedValue(JSON.stringify({ batchId: 'b', draftId: 40 }));
  await openFromScan();
  await run(() => props(CareAgentScreen).onPrescriptionDraft(41));
  expect(save.mock.calls).toEqual([
    [JSON.stringify({ batchId: 'b', draftId: 41 })],
  ]);
  // After consent is given again, the new conversation attaches this one.
  expect(props(CareAgentScreen).prescriptionDraftId).toBe(41);
});

it('forgets a prescription the server no longer has, not the stored scan', async () => {
  await openFromScan();
  await run(() => props(CareAgentScreen).onPrescriptionDraft(undefined));
  expect(props(CareAgentScreen).prescriptionDraftId).toBeUndefined();
  expect(save).not.toHaveBeenCalled();
  await run(() => hardwareBack());
  expect(shows(OcrScreen)).toBe(true);
});

describe('leaving the agent of the user’s own scan', () => {
  const beNa = {
    sessionUserId: 1,
    familyId: 3,
    profileId: 11,
    fullName: 'Bé Na',
    canEdit: true,
  };
  beforeEach(async () => {
    await render();
    await run(() => props(CareSwitcherSheet).onSelect(beNa));
    await openPersonalScan();
    await run(() => props(OcrScreen).onAskAgent(40));
  });
  const homeOpensMedicinesOfBeNa = async () => {
    await run(() => props(BottomTabBar).onSelect('home'));
    await run(() => props(HomeScreen).onOpenMedicine());
    expect(props(MedicationScreen)).toMatchObject({
      profileId: 11,
      familyId: 3,
    });
  };

  it('books for the same person, then Home is the care recipient again', async () => {
    await run(() => props(CareAgentScreen).onOpenBooking());
    expect(props(BookingScreen)).toMatchObject({
      profileId: 10,
      familyId: null,
    });
    await run(() => props(BookingScreen).onBack());
    await homeOpensMedicinesOfBeNa();
  });

  it('chooses another person in the booking', async () => {
    await run(() => props(CareAgentScreen).onOpenBooking());
    await run(() => props(CareSwitcherSheet).onSelect(beNa));
    expect(props(BookingScreen).profileId).toBe(11);
  });

  it('asks generally for the same person, then Home is the care recipient again', async () => {
    await run(() => props(CareAgentScreen).onOpenGeneral());
    expect(props(AiChatScreen).profileId).toBe(10);
    await run(() => props(AiChatScreen).onBack());
    await homeOpensMedicinesOfBeNa();
  });
});

it('edits in the scan after closing the draft from the chat', async () => {
  await openFromScan();
  cancel.mockRejectedValueOnce(new Error('network'));
  await run(() => props(CareAgentScreen).onEditPrescription(41));
  expect(cancel).toHaveBeenCalledWith('t', 41, null);
  expect(save).not.toHaveBeenCalled();
  expect(shows(OcrScreen)).toBe(true);
});

it('does not offer medicines again that were saved without an answer', async () => {
  await openFromScan();
  cancel.mockRejectedValueOnce(new ApiError('Đã lưu.', 409, '/'));
  await run(() => props(CareAgentScreen).onEditPrescription(41));
  expect(save).toHaveBeenCalledWith(null);
  expect(shows(MedicationScreen)).toBe(true);
});
