/**
 * Sample React Native App
 * https://github.com/facebook/react-native
 *
 * @format
 */

import { Alert, BackHandler, StatusBar, StyleSheet, View } from 'react-native';
import { SafeAreaProvider, SafeAreaView } from 'react-native-safe-area-context';
import React, { useCallback, useEffect, useRef, useState } from 'react';
import { AuthSession } from './src/api/auth';
import type { Booking } from './src/api/booking';
import { cancelActionDraft } from './src/api/actionDrafts';
import { getFamilyDetail, getMyFamilies } from './src/api/family';
import { getHealthProfileById } from './src/api/healthProfile';
import { ApiError, configureAuthRecovery } from './src/api/http';
import {
  hasCompletedOnboarding,
  loadCareContext,
  prescriptionStore,
  saveCareContext,
} from './src/auth/session';
import {
  logoutStoredSession,
  persistCompletedProfile,
  refreshStoredSession,
  restoreStoredSession,
} from './src/auth/sessionManager';
import { BottomTabBar, MainTab } from './src/components/BottomTabBar';
import { CareSwitcherSheet } from './src/components/CareSwitcherSheet';
import { ScreenHeader } from './src/components/ScreenHeader';
import { HomeScreen } from './src/screens/HomeScreen';
import { LoginScreen } from './src/screens/LoginScreen';
import { OnboardingScreen } from './src/screens/OnboardingScreen';
import { RegisterScreen } from './src/screens/RegisterScreen';
import { ForgotPasswordScreen } from './src/screens/ForgotPasswordScreen';
import { AdminLandingScreen } from './src/screens/AdminLandingScreen';
import { ProfileScreen } from './src/screens/ProfileScreen';
import { ProfileSetupScreen } from './src/screens/ProfileSetupScreen';
import { FamilyScreen } from './src/screens/FamilyScreen';
import { MedicationScreen } from './src/screens/MedicationScreen';
import { MedicationReminderSettingsScreen } from './src/screens/MedicationReminderSettingsScreen';
import { useMedicationReminders } from './src/notifications/useMedicationReminders';
import {
  remindersSupported,
  type OpenedReminder,
} from './src/native/medicationReminders';
import { MedicineCabinetScreen } from './src/screens/MedicineCabinetScreen';
import { OcrScreen } from './src/screens/OcrScreen';
import { AdminModerationScreen } from './src/screens/AdminModerationScreen';
import { AdminEkycScreen } from './src/screens/AdminEkycScreen';
import { AdminGroupsScreen } from './src/screens/AdminGroupsScreen';
import { CommunityArticlesScreen } from './src/screens/CommunityArticlesScreen';
import { AdminUsersScreen } from './src/screens/AdminUsersScreen';
import { AdminTabBar } from './src/ui/AdminTabBar';
import {
  AdminCommunityTabs,
  isAdminCommunitySection,
} from './src/ui/AdminCommunityTabs';
import { AdminHeader } from './src/ui/AdminHeader';
import { NotificationScreen } from './src/screens/NotificationScreen';
import { MedicalProfileScreen } from './src/screens/MedicalProfileScreen';
import { VaccinationScreen } from './src/screens/VaccinationScreen';
import { GrowthScreen } from './src/screens/GrowthScreen';
import { AppointmentScreen } from './src/screens/AppointmentScreen';
import { BookingScreen } from './src/screens/BookingScreen';
import { ConsultationScreen } from './src/screens/ConsultationScreen';
import { CommunityScreen } from './src/screens/CommunityScreen';
import { GroupChatScreen } from './src/screens/GroupChatScreen';
import { MessagesScreen } from './src/screens/MessagesScreen';
import { FamilyChatScreen } from './src/screens/FamilyChatScreen';
import { DoctorVerificationScreen } from './src/screens/DoctorVerificationScreen';
import { SplashScreen } from './src/screens/SplashScreen';
import { AiChatScreen } from './src/screens/AiChatScreen';
import { CareAgentScreen } from './src/screens/CareAgentScreen';
import { forgetGeneralChat } from './src/screens/aiChatTranscriptCache';
import {
  getNotificationCareTarget,
  type NotificationItem,
} from './src/api/notifications';
import { getColors } from './src/theme/tokens';
import { resolveNotificationRouting } from './src/navigation/notificationRouting';
import {
  AI_CHAT_FEATURE_ENABLED,
  CARE_AGENT_FEATURE_ENABLED,
  OCR_FEATURE_ENABLED,
} from './src/config/runtime';
import { resolveRootRoute } from './src/navigation/guards';
import {
  resolveCareProfile,
  selectionFromFamilyMember,
  type SelectedCareProfile,
} from './src/navigation/careProfile';
import { restoreCareContext } from './src/navigation/restoreCareContext';
import {
  resolveBackAction,
  type ConsultationReturnOverlay,
  type OverlayRoute,
} from './src/navigation/backNavigation';

const adminOverlayTitles = {
  moderation: 'Cộng đồng',
  ekyc: 'Duyệt hồ sơ bác sĩ',
  groups: 'Cộng đồng',
  users: 'Người dùng',
  articles: 'Cộng đồng',
} as const;

/** The agent belongs to one care recipient, like the general chat. */
function withoutAssistant(overlay: OverlayRoute): OverlayRoute {
  return overlay === 'ai-chat' || overlay === 'care-agent' ? null : overlay;
}

function App() {
  // The redesign currently uses one tested light palette; dark mode needs its own UAT.
  const colors = getColors('light');
  const [session, setSession] = useState<AuthSession | null>(null);
  const [isSessionLoading, setSessionLoading] = useState(true);
  const [sessionNotice, setSessionNotice] = useState<string | null>(null);
  const [hasOnboarded, setHasOnboarded] = useState(false);
  const [authRoute, setAuthRoute] = useState<'login' | 'register' | 'forgot'>(
    'login',
  );
  const [adminOverlay, setAdminOverlay] = useState<
    'moderation' | 'ekyc' | 'groups' | 'users' | 'articles' | null
  >(null);
  const [isAdminLoggingOut, setAdminLoggingOut] = useState(false);
  const [activeTab, setActiveTab] = useState<MainTab>('home');
  const [activeFamilyId, setActiveFamilyId] = useState<number | null>(null);
  const [activeFamilyLabel, setActiveFamilyLabel] = useState<{
    id: number;
    name: string;
  } | null>(null);
  const [selectedCareProfile, setSelectedCareProfile] =
    useState<SelectedCareProfile | null>(null);
  const careContextGeneration = useRef(0);
  const careContextWrite = useRef<Promise<void>>(Promise.resolve());
  const sessionRef = useRef(session);
  sessionRef.current = session;
  const [selectedBookingId, setSelectedBookingId] = useState<number | null>(
    null,
  );
  const [selectedBookingContext, setSelectedBookingContext] =
    useState<Booking | null>(null);
  const [consultationReturnOverlay, setConsultationReturnOverlay] =
    useState<ConsultationReturnOverlay>(null);
  const [selectedFamilyChat, setSelectedFamilyChat] = useState<{
    id: number;
    name: string;
  } | null>(null);
  const [linkedBookingId, setLinkedBookingId] = useState<number>();
  const bookingOrigin = useRef<'appointments' | 'notifications'>(
    'appointments',
  );
  const [notificationGroupId, setNotificationGroupId] = useState<number>();
  // Cẩm nang → booking/doctor profile, and the article to come back to.
  const [articleBooking, setArticleBooking] = useState<{
    doctorId?: number;
    note?: string;
    profileDoctorId?: number;
    articleId?: number;
  } | null>(null);
  const [pendingArticleId, setPendingArticleId] = useState<number | null>(null);
  const [activeOverlay, setActiveOverlay] = useState<OverlayRoute>(null);
  const [scanOpenedFromHome, setScanOpenedFromHome] = useState(false);
  /** Set when the agent was opened from a prescription scan. */
  const [agentScan, setAgentScan] = useState<{
    /** The draft of that scan; gone once its medicines were saved. */
    draftId?: number;
    returnTo: 'ocr' | 'medications';
  } | null>(null);
  const [isCareSwitcherOpen, setCareSwitcherOpen] = useState(false);
  const [familyManageAction, setFamilyManageAction] = useState<
    'create' | 'join' | null
  >(null);
  const [medicalReturn, setMedicalReturn] = useState<
    'medical-profile' | 'personal-medical-profile' | 'notifications' | null
  >(null);
  const [notificationCareTarget, setNotificationCareTarget] = useState<{
    screen: 'medications' | 'growth';
    recordId: number;
  } | null>(null);
  useEffect(() => {
    if (activeOverlay !== 'booking' && activeOverlay !== 'consultation')
      setLinkedBookingId(undefined);
  }, [activeOverlay, session?.user.id]);
  useEffect(() => {
    if (activeOverlay !== 'notifications') return;
    // Ignore late care-target responses after Back or another destination.
    return () => {
      careContextGeneration.current += 1;
    };
  }, [activeOverlay]);
  // Back on a tab, nothing may still belong to the section that was left.
  useEffect(() => {
    if (activeOverlay === null) setMedicalReturn(null);
  }, [activeOverlay]);
  const rootRoute = resolveRootRoute(session, hasOnboarded);
  const careProfile = session
    ? resolveCareProfile(session, activeFamilyId, selectedCareProfile)
    : { profileId: null, fullName: '', canEdit: false };
  const activeCareFamilyName =
    careProfile.familyName ??
    (activeFamilyId
      ? activeFamilyLabel?.id === activeFamilyId
        ? activeFamilyLabel.name
        : 'Đang tải gia đình'
      : undefined);
  const personalMedicalScope =
    activeOverlay === 'personal-medical-profile' ||
    medicalReturn === 'personal-medical-profile';
  const medicalCare =
    session && personalMedicalScope
      ? resolveCareProfile(session, null, null)
      : careProfile;
  const medicalFamilyId = personalMedicalScope ? null : activeFamilyId;
  const medicalFamilyName = personalMedicalScope
    ? undefined
    : activeCareFamilyName;

  const agentCare = agentScan ? medicalCare : careProfile;
  const agentFamilyId = agentScan ? medicalFamilyId : activeFamilyId;
  const canUseAgent = (care: typeof careProfile) =>
    AI_CHAT_FEATURE_ENABLED &&
    CARE_AGENT_FEATURE_ENABLED &&
    session?.user.role === 'USER' &&
    care.canEdit &&
    Boolean(care.profileId);

  const clearPendingArticle = useCallback(() => setPendingArticleId(null), []);

  /** Leaves a booking or doctor profile opened from Cẩm nang, back to the article. */
  const returnFromArticleBooking = useCallback(() => {
    const articleId = articleBooking?.articleId;
    setArticleBooking(null);
    setActiveOverlay(null);
    if (articleId) {
      setPendingArticleId(articleId);
      setActiveTab('community');
    }
  }, [articleBooking]);

  const returnFromLinkedBooking = useCallback(() => {
    setLinkedBookingId(undefined);
    setActiveOverlay(bookingOrigin.current);
  }, []);

  /**
   * The agent prepared the scanned medicines again. The stored scan follows
   * that draft, so it learns from the server when they were saved, even if the
   * answer never arrived.
   */
  function followAgentDraft(draftId: number | undefined) {
    const userId = session?.user.id;
    if (!userId || !agentScan || !agentCare.profileId) return;
    setAgentScan({ ...agentScan, draftId });
    if (!draftId) return;
    const store = prescriptionStore(userId, agentCare.profileId, agentFamilyId);
    store
      .load()
      .then(value => {
        if (!value) return;
        return store.save(JSON.stringify({ ...JSON.parse(value), draftId }));
      })
      .catch(() => {});
  }

  /** The scan must not offer medicines again that the agent chat saved. */
  function finishAgentScan() {
    const userId = session?.user.id;
    if (!userId || !agentScan?.draftId || !agentCare.profileId) return;
    prescriptionStore(userId, agentCare.profileId, agentFamilyId)
      .save(null)
      .catch(() => {});
    setAgentScan({ returnTo: 'medications' });
  }

  async function editAgentPrescription(chatDraftId: number) {
    if (!session) return;
    try {
      await cancelActionDraft(session.accessToken, chatDraftId, agentFamilyId);
    } catch (cause) {
      // Saved after all, only the answer was lost: nothing is left to edit.
      if (cause instanceof ApiError && cause.status === 409) {
        finishAgentScan();
        setActiveOverlay('medications');
        return;
      }
    }
    setActiveOverlay('ocr');
  }

  function closeMedicalSection() {
    setNotificationCareTarget(null);
    setActiveOverlay(medicalReturn);
    setMedicalReturn(null);
  }

  function applyCareSelection(selection: SelectedCareProfile) {
    careContextGeneration.current += 1;
    setActiveOverlay(withoutAssistant);
    setActiveFamilyId(selection.familyId);
    setSelectedCareProfile(selection);
    persistCareContext(selection.familyId, selection.profileId);
  }
  const previousAiChatContext = useRef({
    userId: session?.user.id ?? null,
    role: session?.user.role ?? null,
    familyId: activeFamilyId,
    profileId: careProfile.profileId,
  });

  useEffect(() => {
    const nextContext = {
      userId: session?.user.id ?? null,
      role: session?.user.role ?? null,
      familyId: activeFamilyId,
      profileId: careProfile.profileId,
    };
    const previous = previousAiChatContext.current;
    const changed =
      previous.userId !== nextContext.userId ||
      previous.role !== nextContext.role ||
      previous.familyId !== nextContext.familyId ||
      previous.profileId !== nextContext.profileId;
    previousAiChatContext.current = nextContext;
    if (changed) {
      setActiveOverlay(withoutAssistant);
    }
  }, [
    activeFamilyId,
    careProfile.profileId,
    session?.user.id,
    session?.user.role,
  ]);

  /** A tapped reminder opens that person's medicines, once the server confirms access. */
  async function openMedicationReminder(
    source: OpenedReminder | NotificationItem,
    screen: 'medications' | 'appointments' | 'growth' = 'medications',
    recordId?: number,
  ) {
    const current = sessionRef.current;
    const userId = current?.user.id;
    if (!current || !userId || current.user.role === 'ADMIN') return;
    setNotificationCareTarget(null);
    const generation = ++careContextGeneration.current;
    const fromNotification = !('profileId' in source);
    const expectedReferenceType =
      screen === 'medications'
        ? 'MEDICATION_LOG'
        : screen === 'growth'
        ? 'GROWTH_RECORD'
        : null;
    if (
      fromNotification &&
      expectedReferenceType &&
      (typeof recordId !== 'number' ||
        !Number.isInteger(recordId) ||
        recordId <= 0 ||
        source.referenceId !== recordId ||
        source.referenceType?.trim().toUpperCase() !== expectedReferenceType)
    ) {
      Alert.alert(
        'Thông báo không còn chính xác',
        'Không thể xác định bản ghi được thông báo nhắc tới. Hãy làm mới danh sách thông báo.',
      );
      return;
    }
    const careRecordTarget: {
      screen: 'medications' | 'growth';
      recordId: number;
    } | null =
      fromNotification && expectedReferenceType && typeof recordId === 'number'
        ? {
            screen: screen === 'medications' ? 'medications' : 'growth',
            recordId,
          }
        : null;
    let staleRecordTarget = false;
    try {
      let target:
        | OpenedReminder
        | Awaited<ReturnType<typeof getNotificationCareTarget>>;
      if ('profileId' in source) {
        target = source;
      } else {
        const notificationTarget = await getNotificationCareTarget(
          current.accessToken,
          source.id,
        );
        if (
          notificationTarget.referenceType.trim().toUpperCase() !==
            source.referenceType?.trim().toUpperCase() ||
          notificationTarget.referenceId !== source.referenceId
        ) {
          staleRecordTarget = true;
          throw new Error('stale');
        }
        target = notificationTarget;
      }
      const { familyId, profileId } = target;
      if (familyId) {
        const [profile, family] = await Promise.all([
          getHealthProfileById(current.accessToken, profileId, familyId),
          getFamilyDetail(current.accessToken, familyId),
        ]);
        const member = family.members.find(
          item => item.profileId === profileId,
        );
        const selection = member
          ? selectionFromFamilyMember(member, familyId, userId, family.name)
          : null;
        if (!selection || profile.id !== profileId || family.id !== familyId)
          throw new Error('unavailable');
        if (
          generation !== careContextGeneration.current ||
          sessionRef.current?.user.id !== userId
        )
          return;
        applyCareSelection({
          ...selection,
          fullName: profile.fullName || selection.fullName,
        });
      } else if (profileId === current.profileId) {
        if (
          generation !== careContextGeneration.current ||
          sessionRef.current?.user.id !== userId
        )
          return;
        setActiveFamilyId(null);
        setSelectedCareProfile(null);
        persistCareContext(null, null);
      } else {
        throw new Error('unavailable');
      }
      setNotificationCareTarget(careRecordTarget);
      setMedicalReturn(fromNotification ? 'notifications' : null);
      setActiveOverlay(screen);
    } catch (requestError) {
      if (
        generation === careContextGeneration.current &&
        sessionRef.current?.user.id === userId
      ) {
        Alert.alert(
          staleRecordTarget ||
            (requestError instanceof ApiError &&
              [403, 404, 410].includes(requestError.status))
            ? 'Bản ghi không còn khả dụng'
            : 'Không mở được thông báo',
          staleRecordTarget ||
            (requestError instanceof ApiError &&
              [403, 404, 410].includes(requestError.status))
            ? 'Bản ghi có thể đã bị xóa hoặc quyền xem đã thay đổi. Hãy làm mới danh sách thông báo.'
            : 'Kiểm tra kết nối hoặc quyền xem hồ sơ rồi thử lại.',
        );
      }
    }
  }

  useMedicationReminders(session, isSessionLoading, reminder => {
    openMedicationReminder(reminder);
  });

  useEffect(() => {
    // The kept AI chat belongs to the signed-in user only.
    if (!session) forgetGeneralChat();
  }, [session]);

  function finishAdminLogout() {
    setSession(null);
    setActiveFamilyId(null);
    setSelectedCareProfile(null);
    setActiveOverlay(null);
    setMedicalReturn(null);
    setAdminOverlay(null);
    setAuthRoute('login');
  }

  async function handleAdminLogout() {
    setAdminLoggingOut(true);
    try {
      await logoutStoredSession();
    } catch {
      // Local credentials are cleared even if the remote logout fails.
    } finally {
      setAdminLoggingOut(false);
      finishAdminLogout();
    }
  }

  function persistCareContext(
    familyId: number | null,
    profileId: number | null,
  ) {
    const sessionUserId = session?.user.id;
    if (!sessionUserId) return;
    careContextWrite.current = careContextWrite.current
      .catch(() => {})
      .then(() => saveCareContext(sessionUserId, { familyId, profileId }))
      .catch(() => {});
  }

  useEffect(() => {
    const subscription = BackHandler.addEventListener(
      'hardwareBackPress',
      () => {
        if (rootRoute === 'admin' && adminOverlay) {
          setAdminOverlay(null);
          return true;
        }
        if (
          rootRoute === 'main' &&
          activeTab === 'messages' &&
          !activeOverlay &&
          notificationGroupId
        ) {
          setNotificationGroupId(undefined);
          return true;
        }
        if (
          rootRoute === 'main' &&
          articleBooking &&
          (activeOverlay === 'booking' || activeOverlay === 'new-booking')
        ) {
          returnFromArticleBooking();
          return true;
        }
        if (
          rootRoute === 'main' &&
          linkedBookingId &&
          activeOverlay === 'booking'
        ) {
          returnFromLinkedBooking();
          return true;
        }
        if (
          rootRoute === 'main' &&
          medicalReturn &&
          activeOverlay !== 'ocr' &&
          activeOverlay !== 'care-agent'
        ) {
          setActiveOverlay(medicalReturn);
          setMedicalReturn(null);
          return true;
        }
        const action = resolveBackAction({
          rootRoute,
          activeTab,
          activeOverlay,
          selectedBookingId,
          consultationReturnOverlay,
          scanOpenedFromHome,
          agentReturnOverlay: agentScan?.returnTo,
        });
        if (action.type === 'exit') {
          return false;
        }
        if (action.type === 'open-overlay') {
          setActiveOverlay(action.overlay);
        } else if (action.type === 'close-overlay') {
          setActiveOverlay(null);
        } else {
          setActiveTab(action.tab);
        }
        return true;
      },
    );
    return () => subscription.remove();
  }, [
    activeOverlay,
    activeTab,
    adminOverlay,
    agentScan,
    articleBooking,
    consultationReturnOverlay,
    returnFromArticleBooking,
    linkedBookingId,
    returnFromLinkedBooking,
    medicalReturn,
    scanOpenedFromHome,
    notificationGroupId,
    rootRoute,
    selectedBookingId,
  ]);

  useEffect(() => {
    let mounted = true;
    configureAuthRecovery(async () => {
      const next = await refreshStoredSession();
      if (!mounted) {
        return next?.accessToken ?? null;
      }
      if (next) {
        setSession(next);
      } else {
        setSession(null);
        setActiveFamilyId(null);
        setSelectedCareProfile(null);
        setActiveOverlay(null);
        setMedicalReturn(null);
        setAuthRoute('login');
        setSessionNotice('Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.');
      }
      return next?.accessToken ?? null;
    });
    Promise.all([
      restoreStoredSession(() => {
        if (mounted) {
          setSessionNotice(
            'Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.',
          );
        }
      }),
      hasCompletedOnboarding(),
    ])
      .then(([storedSession, onboarded]) => {
        if (mounted) {
          setSession(storedSession);
          setHasOnboarded(onboarded);
        }
      })
      .finally(() => {
        if (mounted) {
          setSessionLoading(false);
        }
      });
    return () => {
      mounted = false;
      configureAuthRecovery(null);
    };
  }, []);

  useEffect(() => {
    const sessionUserId = session?.user.id;
    if (!sessionUserId) return;

    let active = true;
    const generation = ++careContextGeneration.current;
    loadCareContext(sessionUserId)
      .then(async stored => {
        if (!stored || !active || generation !== careContextGeneration.current)
          return;
        const currentSession = sessionRef.current;
        if (!currentSession || currentSession.user.id !== sessionUserId) {
          return;
        }
        const restored = await restoreCareContext(currentSession, stored);
        if (!active || generation !== careContextGeneration.current) return;
        setActiveFamilyId(restored.familyId);
        setSelectedCareProfile(restored.selectedCareProfile);
      })
      .catch(() => {
        // A backend outage must not block sign-in; keep the safe self profile.
      });

    return () => {
      active = false;
      careContextGeneration.current += 1;
    };
  }, [session?.user.id]);

  useEffect(() => {
    const accessToken = session?.accessToken;
    if (!accessToken || !activeFamilyId) {
      setActiveFamilyLabel(null);
      return;
    }
    let active = true;
    getMyFamilies(accessToken)
      .then(families => {
        if (!active) return;
        const family = families.find(item => item.id === activeFamilyId);
        setActiveFamilyLabel(
          family ? { id: family.id, name: family.name } : null,
        );
      })
      .catch(() => {
        if (active) setActiveFamilyLabel(null);
      });
    return () => {
      active = false;
    };
  }, [session?.accessToken, activeFamilyId]);

  return (
    <SafeAreaProvider>
      <StatusBar barStyle="dark-content" />
      <SafeAreaView
        edges={['top', 'left', 'right', 'bottom']}
        style={[styles.container, { backgroundColor: colors.background }]}
      >
        {isSessionLoading ? (
          <SplashScreen colors={colors} />
        ) : rootRoute === 'admin' && session ? (
          <View style={styles.content}>
            {adminOverlay ? (
              <AdminHeader
                colors={colors}
                title={adminOverlayTitles[adminOverlay]}
                onOpenGroups={() => setAdminOverlay('groups')}
                onLogout={handleAdminLogout}
                isLoggingOut={isAdminLoggingOut}
              />
            ) : null}
            {isAdminCommunitySection(adminOverlay) ? (
              <AdminCommunityTabs
                colors={colors}
                selected={adminOverlay}
                onSelect={setAdminOverlay}
              />
            ) : null}
            <View style={styles.content}>
              {adminOverlay === 'moderation' ? (
                <AdminModerationScreen
                  accessToken={session.accessToken}
                  colors={colors}
                  onBack={() => setAdminOverlay(null)}
                />
              ) : adminOverlay === 'ekyc' ? (
                <AdminEkycScreen
                  accessToken={session.accessToken}
                  colors={colors}
                  onBack={() => setAdminOverlay(null)}
                />
              ) : adminOverlay === 'groups' ? (
                <AdminGroupsScreen
                  accessToken={session.accessToken}
                  colors={colors}
                  currentUserId={session.user.id}
                  onBack={() => setAdminOverlay(null)}
                />
              ) : adminOverlay === 'articles' ? (
                <CommunityArticlesScreen
                  accessToken={session.accessToken}
                  colors={colors}
                  role="ADMIN"
                  onExploreGroups={() => setAdminOverlay('groups')}
                />
              ) : adminOverlay === 'users' ? (
                <AdminUsersScreen
                  accessToken={session.accessToken}
                  colors={colors}
                  currentAdminId={session.user.id ?? null}
                  onBack={() => setAdminOverlay(null)}
                />
              ) : (
                <AdminLandingScreen
                  colors={colors}
                  session={session}
                  onLoggedOut={finishAdminLogout}
                  onOpenModeration={() => setAdminOverlay('moderation')}
                  onOpenEkyc={() => setAdminOverlay('ekyc')}
                  onOpenGroups={() => setAdminOverlay('groups')}
                  onOpenUsers={() => setAdminOverlay('users')}
                />
              )}
            </View>
            <AdminTabBar
              colors={colors}
              selected={
                isAdminCommunitySection(adminOverlay)
                  ? 'community'
                  : adminOverlay ?? 'dashboard'
              }
              onSelect={tab => {
                if (tab === 'community') {
                  // Reports need action first; stay put if already in the tab.
                  setAdminOverlay(current =>
                    isAdminCommunitySection(current) ? current : 'moderation',
                  );
                } else {
                  setAdminOverlay(tab === 'dashboard' ? null : tab);
                }
              }}
            />
          </View>
        ) : rootRoute === 'profile-setup' && session ? (
          <ProfileSetupScreen
            colors={colors}
            session={session}
            onCompleted={async (profileId, details) => {
              const updated = await persistCompletedProfile(
                session.user,
                profileId,
                details,
              );
              setSession(current =>
                current?.user.email === updated.user.email &&
                current.user.id === updated.user.id
                  ? updated
                  : current,
              );
            }}
          />
        ) : rootRoute === 'main' && session ? (
          <>
            {activeOverlay === 'ai-chat' ? (
              session.user.role === 'USER' ? (
                <AiChatScreen
                  key={`ai-chat-${session.user.id}-${medicalFamilyId}-${medicalCare.profileId}`}
                  historyKey={`${session.user.id}-${medicalFamilyId}-${medicalCare.profileId}`}
                  accessToken={session.accessToken}
                  colors={colors}
                  familyId={medicalFamilyId}
                  familyName={medicalFamilyName}
                  profileId={medicalCare.profileId}
                  profileName={medicalCare.fullName}
                  canEditProfile={medicalCare.canEdit}
                  role={session.user.role}
                  clientFeatureEnabled={AI_CHAT_FEATURE_ENABLED}
                  onBack={() => setActiveOverlay(null)}
                  onOpenBooking={() =>
                    setActiveOverlay(
                      session.user.role === 'DOCTOR'
                        ? 'booking'
                        : 'new-booking',
                    )
                  }
                />
              ) : null
            ) : activeOverlay === 'care-agent' &&
              canUseAgent(agentCare) &&
              agentCare.profileId ? (
              <CareAgentScreen
                key={`care-agent-${session.user.id}-${agentFamilyId}-${agentCare.profileId}`}
                accessToken={session.accessToken}
                colors={colors}
                profileId={agentCare.profileId}
                familyId={agentFamilyId}
                profileName={agentCare.fullName}
                prescriptionDraftId={agentScan?.draftId}
                onPrescriptionDraft={followAgentDraft}
                onBack={() => setActiveOverlay(agentScan?.returnTo ?? null)}
                onOpenGeneral={() => setActiveOverlay('ai-chat')}
                onOpenBooking={() => setActiveOverlay('new-booking')}
                onOpenSchedule={() => setActiveOverlay('medications')}
                onEditPrescription={
                  agentScan?.draftId ? editAgentPrescription : undefined
                }
                onMedicationSaved={finishAgentScan}
              />
            ) : activeOverlay === 'notifications' ? (
              <NotificationScreen
                accessToken={session.accessToken}
                colors={colors}
                onBack={() => setActiveOverlay(null)}
                onOpenReference={item =>
                  openNotificationReference(item, session.user.role, {
                    onBooking: id => {
                      bookingOrigin.current = 'notifications';
                      setLinkedBookingId(id);
                      setActiveOverlay('booking');
                    },
                    onCare: (screen, recordId) =>
                      openMedicationReminder(item, screen, recordId),
                    onSetTab: tab => {
                      setActiveOverlay(null);
                      setActiveTab(tab);
                    },
                    onSetOverlay: overlay => setActiveOverlay(overlay),
                    onSetGroupId: groupId => setNotificationGroupId(groupId),
                    onSetArticleId: articleId => {
                      setPendingArticleId(articleId);
                      setActiveOverlay(null);
                      setActiveTab('community');
                    },
                    onSetConsultationBookingId: bookingId => {
                      setSelectedBookingId(bookingId);
                      setSelectedBookingContext(null);
                      setConsultationReturnOverlay('notifications');
                      setActiveOverlay('consultation');
                    },
                  })
                }
              />
            ) : activeOverlay === 'medicine-cabinet' ? (
              <MedicineCabinetScreen
                key={`cabinet-${session.user.id}-${activeFamilyId}`}
                accessToken={session.accessToken}
                colors={colors}
                familyId={activeFamilyId}
                onBack={() => setActiveOverlay(null)}
                onOpenSchedule={() => setActiveOverlay('medications')}
              />
            ) : activeOverlay === 'medications' ? (
              <MedicationScreen
                key={`medications-${session.user.id}-${medicalFamilyId}-${medicalCare.profileId}`}
                accessToken={session.accessToken}
                colors={colors}
                onBack={closeMedicalSection}
                onOpenOcr={
                  OCR_FEATURE_ENABLED
                    ? () => {
                        setScanOpenedFromHome(false);
                        setActiveOverlay('ocr');
                      }
                    : undefined
                }
                profileId={medicalCare.profileId}
                familyId={medicalFamilyId}
                familyName={medicalFamilyName}
                profileName={medicalCare.fullName}
                canEdit={medicalCare.canEdit}
                notificationLogId={
                  notificationCareTarget?.screen === 'medications'
                    ? notificationCareTarget.recordId
                    : undefined
                }
              />
            ) : OCR_FEATURE_ENABLED && activeOverlay === 'ocr' ? (
              <OcrScreen
                userId={session.user.id}
                key={`ocr-${session.user.id}-${medicalFamilyId}-${medicalCare.profileId}`}
                accessToken={session.accessToken}
                colors={colors}
                aiAvailable={AI_CHAT_FEATURE_ENABLED}
                careAgentEnabled={CARE_AGENT_FEATURE_ENABLED}
                onAskAgent={
                  canUseAgent(medicalCare)
                    ? draftId => {
                        setAgentScan({ draftId, returnTo: 'ocr' });
                        setActiveOverlay('care-agent');
                      }
                    : undefined
                }
                onBack={() =>
                  setActiveOverlay(scanOpenedFromHome ? null : 'medications')
                }
                onDone={() => setActiveOverlay('medications')}
                profileId={medicalCare.profileId}
                familyId={medicalFamilyId}
                profileName={medicalCare.fullName}
              />
            ) : activeOverlay === 'vaccinations' ? (
              <VaccinationScreen
                key={`vaccinations-${session.user.id}-${medicalFamilyId}-${medicalCare.profileId}`}
                accessToken={session.accessToken}
                colors={colors}
                onBack={closeMedicalSection}
                profileId={medicalCare.profileId}
                familyId={medicalFamilyId}
                familyName={medicalFamilyName}
                profileName={medicalCare.fullName}
                canEdit={medicalCare.canEdit}
              />
            ) : activeOverlay === 'growth' ? (
              <GrowthScreen
                key={`growth-${session.user.id}-${medicalFamilyId}-${medicalCare.profileId}`}
                accessToken={session.accessToken}
                colors={colors}
                onBack={closeMedicalSection}
                profileId={medicalCare.profileId}
                familyId={medicalFamilyId}
                familyName={medicalFamilyName}
                profileName={medicalCare.fullName}
                canEdit={medicalCare.canEdit}
                notificationRecordId={
                  notificationCareTarget?.screen === 'growth'
                    ? notificationCareTarget.recordId
                    : undefined
                }
              />
            ) : activeOverlay === 'appointments' ? (
              <AppointmentScreen
                onOpenBooking={id => {
                  bookingOrigin.current = 'appointments';
                  setLinkedBookingId(id);
                  setActiveOverlay('booking');
                }}
                key={`appointments-${session.user.id}-${medicalFamilyId}-${medicalCare.profileId}`}
                accessToken={session.accessToken}
                colors={colors}
                onBack={closeMedicalSection}
                profileId={medicalCare.profileId}
                familyId={medicalFamilyId}
                familyName={medicalFamilyName}
                profileName={medicalCare.fullName}
                canEdit={medicalCare.canEdit}
              />
            ) : activeOverlay === 'booking' ||
              activeOverlay === 'new-booking' ? (
              <BookingScreen
                key={`${activeOverlay}-${session.user.id}-${medicalFamilyId}-${
                  medicalCare.profileId
                }-${medicalCare.canEdit}-${articleBooking?.doctorId ?? 0}-${
                  articleBooking?.profileDoctorId ?? 0
                }`}
                accessToken={session.accessToken}
                colors={colors}
                onBack={
                  linkedBookingId
                    ? returnFromLinkedBooking
                    : articleBooking
                    ? returnFromArticleBooking
                    : () => setActiveOverlay(null)
                }
                focusBookingId={linkedBookingId}
                initialDoctorId={articleBooking?.doctorId}
                initialNote={articleBooking?.note}
                initialDoctorProfileId={articleBooking?.profileDoctorId}
                onOpenArticle={articleId => {
                  setArticleBooking(null);
                  setPendingArticleId(articleId);
                  setActiveOverlay(null);
                  setActiveTab('community');
                }}
                profileId={medicalCare.profileId}
                profileName={medicalCare.fullName}
                familyName={medicalFamilyName}
                familyId={medicalFamilyId}
                canEdit={medicalCare.canEdit}
                role={session.user.role}
                startWithRequest={activeOverlay === 'new-booking'}
                contactName={
                  session.user.fullName?.trim() || session.user.email
                }
                onChangePerson={() => setCareSwitcherOpen(true)}
                onOpenConsultation={booking => {
                  setSelectedBookingId(booking.id);
                  setSelectedBookingContext(booking);
                  setConsultationReturnOverlay('booking');
                  setActiveOverlay('consultation');
                }}
              />
            ) : activeOverlay === 'consultation' && selectedBookingId ? (
              <ConsultationScreen
                accessToken={session.accessToken}
                booking={
                  selectedBookingContext?.id === selectedBookingId
                    ? selectedBookingContext
                    : undefined
                }
                bookingId={selectedBookingId}
                colors={colors}
                currentUserId={session.user.id}
                role={session.user.role}
                onBack={() => setActiveOverlay(consultationReturnOverlay)}
              />
            ) : activeOverlay === 'medical-profile' ||
              activeOverlay === 'personal-medical-profile' ? (
              <MedicalProfileScreen
                key={`${activeOverlay}-${session.user.id}-${medicalFamilyId}-${medicalCare.profileId}`}
                accessToken={session.accessToken}
                colors={colors}
                profileId={medicalCare.profileId}
                familyId={medicalFamilyId}
                familyName={medicalFamilyName}
                profileName={medicalCare.fullName}
                canEdit={medicalCare.canEdit}
                onBack={() => setActiveOverlay(null)}
                onOpenGrowth={() => {
                  setMedicalReturn(activeOverlay);
                  setActiveOverlay('growth');
                }}
                onOpenMedication={() => {
                  setMedicalReturn(activeOverlay);
                  setActiveOverlay('medications');
                }}
                onOpenAppointments={() => {
                  setMedicalReturn(activeOverlay);
                  setActiveOverlay('appointments');
                }}
                onOpenVaccinations={() => {
                  setMedicalReturn(activeOverlay);
                  setActiveOverlay('vaccinations');
                }}
              />
            ) : activeOverlay === 'family-chat' && selectedFamilyChat ? (
              <FamilyChatScreen
                key={selectedFamilyChat.id}
                accessToken={session.accessToken}
                colors={colors}
                currentUserId={session.user.id}
                familyId={selectedFamilyChat.id}
                familyName={selectedFamilyChat.name}
                onBack={() => setActiveOverlay(null)}
              />
            ) : activeOverlay === 'family-manage' ? (
              <View style={styles.content}>
                <ScreenHeader
                  colors={colors}
                  title="Gia đình của tôi"
                  subtitle="Thành viên, lời mời và quyền"
                  onBack={() => {
                    setFamilyManageAction(null);
                    setActiveOverlay(null);
                  }}
                />
                <FamilyScreen
                  accessToken={session.accessToken}
                  initialAction={familyManageAction}
                  activeFamilyId={activeFamilyId}
                  selectedCareProfileId={careProfile.profileId}
                  sessionUserId={session.user.id}
                  colors={colors}
                  onSelectFamilyId={familyId => {
                    careContextGeneration.current += 1;
                    setActiveFamilyId(familyId);
                    setSelectedCareProfile(null);
                    persistCareContext(familyId, null);
                  }}
                  onSelectCareProfile={applyCareSelection}
                  onOpenMedicine={() => setActiveOverlay('medicine-cabinet')}
                  onOpenChat={family => {
                    setSelectedFamilyChat(family);
                    setActiveOverlay('family-chat');
                  }}
                />
              </View>
            ) : activeOverlay === 'medication-reminders' ? (
              <MedicationReminderSettingsScreen
                session={session}
                colors={colors}
                onBack={() => setActiveOverlay(null)}
              />
            ) : activeOverlay === 'doctor-verification' ? (
              <DoctorVerificationScreen
                accessToken={session.accessToken}
                colors={colors}
                onBack={() => setActiveOverlay(null)}
              />
            ) : (
              <View style={styles.content}>
                {session.user.role === 'DOCTOR' &&
                (activeTab === 'home' || activeTab === 'schedule') ? (
                  <BookingScreen
                    key={`doctor-${activeTab}-${session.user.id}`}
                    accessToken={session.accessToken}
                    colors={colors}
                    canEdit={false}
                    role={session.user.role}
                    doctorView={activeTab === 'home' ? 'queue' : 'schedule'}
                    doctorName={
                      session.user.fullName?.trim() || session.user.email
                    }
                    onOpenNotifications={() =>
                      setActiveOverlay('notifications')
                    }
                    onOpenConsultation={booking => {
                      setSelectedBookingId(booking.id);
                      setSelectedBookingContext(booking);
                      setConsultationReturnOverlay(null);
                      setActiveOverlay('consultation');
                    }}
                  />
                ) : activeTab === 'home' ? (
                  <HomeScreen
                    key={`home-${session.user.id}-${activeFamilyId}-${careProfile.profileId}`}
                    accessToken={session.accessToken}
                    colors={colors}
                    displayName={
                      session.user.fullName?.trim() || session.user.email
                    }
                    profileName={careProfile.fullName}
                    profileId={careProfile.profileId}
                    activeFamilyId={activeFamilyId}
                    canEdit={careProfile.canEdit}
                    role={session.user.role}
                    onOpenBooking={() =>
                      setActiveOverlay(
                        session.user.role === 'DOCTOR'
                          ? 'booking'
                          : 'new-booking',
                      )
                    }
                    onOpenBookingHistory={() => setActiveOverlay('booking')}
                    onOpenMedicalProfile={() =>
                      setActiveOverlay('medical-profile')
                    }
                    onOpenAiChat={() => {
                      if (session.user.role === 'USER') {
                        setAgentScan(null);
                        setActiveOverlay(
                          canUseAgent(careProfile) ? 'care-agent' : 'ai-chat',
                        );
                      }
                    }}
                    onOpenFamily={() => setCareSwitcherOpen(true)}
                    onOpenNotifications={() =>
                      setActiveOverlay('notifications')
                    }
                    onOpenMedicine={() => setActiveOverlay('medications')}
                    onScanPrescription={
                      OCR_FEATURE_ENABLED
                        ? () => {
                            setMedicalReturn(null);
                            setScanOpenedFromHome(true);
                            setActiveOverlay('ocr');
                          }
                        : undefined
                    }
                    onOpenAppointment={() => setActiveOverlay('appointments')}
                    onOpenVaccination={() => setActiveOverlay('vaccinations')}
                    onOpenGrowth={() => {
                      setMedicalReturn(null);
                      setActiveOverlay('growth');
                    }}
                  />
                ) : activeTab === 'family' ? (
                  <MedicalProfileScreen
                    key={`health-tab-${session.user.id}-${activeFamilyId}-${careProfile.profileId}`}
                    accessToken={session.accessToken}
                    colors={colors}
                    profileId={careProfile.profileId}
                    familyId={activeFamilyId}
                    familyName={activeCareFamilyName}
                    profileName={careProfile.fullName}
                    canEdit={careProfile.canEdit}
                    onSwitchProfile={() => setCareSwitcherOpen(true)}
                    onOpenGrowth={() => {
                      setMedicalReturn(null);
                      setActiveOverlay('growth');
                    }}
                    onOpenMedication={() => {
                      setMedicalReturn(null);
                      setActiveOverlay('medications');
                    }}
                    onOpenAppointments={() => {
                      setMedicalReturn(null);
                      setActiveOverlay('appointments');
                    }}
                    onOpenVaccinations={() => {
                      setMedicalReturn(null);
                      setActiveOverlay('vaccinations');
                    }}
                  />
                ) : activeTab === 'profile' ? (
                  <ProfileScreen
                    colors={colors}
                    session={session}
                    onUserUpdated={user =>
                      setSession(current =>
                        current ? { ...current, user } : current,
                      )
                    }
                    onOpenMedicalProfile={() =>
                      setActiveOverlay('personal-medical-profile')
                    }
                    onOpenBooking={() => setActiveOverlay('booking')}
                    onOpenDoctorVerification={() =>
                      setActiveOverlay('doctor-verification')
                    }
                    onOpenMedicationReminders={
                      remindersSupported()
                        ? () => setActiveOverlay('medication-reminders')
                        : undefined
                    }
                    onOpenFamily={() => {
                      setFamilyManageAction(null);
                      setActiveOverlay('family-manage');
                    }}
                    onLoggedOut={() => {
                      setSession(null);
                      setActiveFamilyId(null);
                      setSelectedCareProfile(null);
                      setActiveOverlay(null);
                      setMedicalReturn(null);
                      setActiveTab('home');
                      setAuthRoute('login');
                    }}
                  />
                ) : activeTab === 'messages' ? (
                  notificationGroupId ? (
                    <GroupChatScreen
                      accessToken={session.accessToken}
                      colors={colors}
                      currentUserId={session.user.id}
                      initialGroupId={notificationGroupId}
                      onBack={() => setNotificationGroupId(undefined)}
                    />
                  ) : (
                    <MessagesScreen
                      accessToken={session.accessToken}
                      colors={colors}
                      role={session.user.role}
                      onOpenBooking={() => setActiveOverlay('new-booking')}
                      onOpenConsultation={booking => {
                        setSelectedBookingId(booking.id);
                        setSelectedBookingContext(
                          'patientId' in booking ? booking : null,
                        );
                        setConsultationReturnOverlay(null);
                        setActiveOverlay('consultation');
                      }}
                    />
                  )
                ) : (
                  <CommunityScreen
                    accessToken={session.accessToken}
                    colors={colors}
                    initialGroupId={notificationGroupId}
                    currentUserId={session.user.id}
                    role={session.user.role}
                    initialArticleId={pendingArticleId}
                    onInitialArticleHandled={clearPendingArticle}
                    booking={{
                      profileName: careProfile.fullName,
                      canEdit: careProfile.canEdit,
                    }}
                    onBookDoctor={(doctorId, note, articleId) => {
                      setArticleBooking({ doctorId, note, articleId });
                      setActiveOverlay('new-booking');
                    }}
                    onOpenDoctorProfile={(doctorId, articleId) => {
                      setArticleBooking({
                        profileDoctorId: doctorId,
                        articleId,
                      });
                      setActiveOverlay('booking');
                    }}
                  />
                )}
              </View>
            )}
            {activeOverlay === null ? (
              <BottomTabBar
                activeTab={activeTab}
                colors={colors}
                role={session.user.role}
                onSelect={tab => {
                  setNotificationGroupId(undefined);
                  setActiveTab(tab);
                }}
              />
            ) : null}
            <CareSwitcherSheet
              visible={isCareSwitcherOpen}
              accessToken={session.accessToken}
              colors={colors}
              sessionUserId={session.user.id}
              activeFamilyId={activeFamilyId}
              selectedProfileId={careProfile.profileId}
              onSelect={selection => {
                applyCareSelection(selection);
                // A person chosen here replaces the one of a personal section.
                setMedicalReturn(null);
                setCareSwitcherOpen(false);
              }}
              onClose={() => setCareSwitcherOpen(false)}
              onManageFamilies={action => {
                setCareSwitcherOpen(false);
                setFamilyManageAction(action ?? null);
                setActiveOverlay('family-manage');
              }}
            />
          </>
        ) : rootRoute === 'login' ? (
          authRoute === 'register' ? (
            <RegisterScreen
              colors={colors}
              onBack={() => setAuthRoute('login')}
              onAuthenticated={authenticatedSession => {
                setAuthRoute('login');
                setSessionNotice(null);
                setActiveFamilyId(null);
                setSelectedCareProfile(null);
                setActiveOverlay(null);
                setMedicalReturn(null);
                setSession(authenticatedSession);
              }}
            />
          ) : authRoute === 'forgot' ? (
            <ForgotPasswordScreen
              colors={colors}
              onBack={() => setAuthRoute('login')}
            />
          ) : (
            <LoginScreen
              colors={colors}
              sessionNotice={sessionNotice}
              onAuthenticated={authenticatedSession => {
                setSessionNotice(null);
                setActiveFamilyId(null);
                setSelectedCareProfile(null);
                setActiveOverlay(null);
                setSession(authenticatedSession);
              }}
              onOpenForgotPassword={() => setAuthRoute('forgot')}
              onOpenRegister={() => setAuthRoute('register')}
            />
          )
        ) : (
          <OnboardingScreen
            colors={colors}
            onComplete={() => {
              setHasOnboarded(true);
              setAuthRoute('login');
            }}
          />
        )}
      </SafeAreaView>
    </SafeAreaProvider>
  );
}

function openNotificationReference(
  item: NotificationItem,
  role: AuthSession['user']['role'],
  actions: {
    onBooking: (id: number) => void;
    onCare: (
      screen: 'medications' | 'appointments' | 'growth',
      recordId?: number,
    ) => void;
    onSetTab: (tab: MainTab) => void;
    onSetOverlay: (
      overlay:
        | 'notifications'
        | 'medications'
        | 'vaccinations'
        | 'appointments'
        | 'booking'
        | 'consultation'
        | 'growth'
        | 'medical-profile'
        | 'doctor-verification'
        | 'family-manage',
    ) => void;
    onSetGroupId: (groupId: number | undefined) => void;
    onSetArticleId: (articleId: number) => void;
    onSetConsultationBookingId: (bookingId: number) => void;
  },
) {
  const decision = resolveNotificationRouting(item, role);
  actions.onSetGroupId(
    decision.destination === 'group-chat' ||
      decision.destination === 'group-post'
      ? decision.groupId
      : undefined,
  );
  switch (decision.destination) {
    case 'care':
      actions.onCare(decision.screen, decision.recordId);
      return;
    case 'home':
      actions.onSetTab('home');
      return;
    case 'family':
      actions.onSetTab('family');
      return;
    case 'family-manage':
      actions.onSetOverlay('family-manage');
      return;
    case 'profile':
      actions.onSetTab('profile');
      return;
    case 'medications':
      actions.onSetOverlay('medications');
      return;
    case 'medical-profile':
      actions.onSetOverlay('medical-profile');
      return;
    case 'doctor-verification':
      actions.onSetOverlay('doctor-verification');
      return;
    case 'booking':
      if (decision.bookingId) actions.onBooking(decision.bookingId);
      else actions.onSetOverlay('booking');
      return;
    case 'consultation':
      actions.onSetConsultationBookingId(decision.bookingId);
      return;
    case 'group-chat':
      actions.onSetTab('messages');
      return;
    case 'group-post':
      actions.onSetTab('community');
      return;
    case 'article':
      actions.onSetArticleId(decision.articleId);
      return;
    case 'consume':
    case 'unhandled':
      return;
  }
}

const styles = StyleSheet.create({
  container: {
    flex: 1,
  },
  content: {
    flex: 1,
  },
});

export default App;
