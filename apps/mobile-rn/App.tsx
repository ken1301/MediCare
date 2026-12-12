/**
 * Sample React Native App
 * https://github.com/facebook/react-native
 *
 * @format
 */

import { BackHandler, StatusBar, StyleSheet, View } from 'react-native';
import { SafeAreaProvider, SafeAreaView } from 'react-native-safe-area-context';
import React, { useCallback, useEffect, useRef, useState } from 'react';
import { AuthSession } from './src/api/auth';
import type { Booking } from './src/api/booking';
import { getFamilyDetail, getMyFamilies } from './src/api/family';
import { getHealthProfileById } from './src/api/healthProfile';
import { configureAuthRecovery } from './src/api/http';
import {
  hasCompletedOnboarding,
  loadCareContext,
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
import type { NotificationItem } from './src/api/notifications';
import { getColors } from './src/theme/tokens';
import { resolveNotificationRouting } from './src/navigation/notificationRouting';
import {
  AI_CHAT_FEATURE_ENABLED,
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
  const [isCareSwitcherOpen, setCareSwitcherOpen] = useState(false);
  const [familyManageAction, setFamilyManageAction] = useState<
    'create' | 'join' | null
  >(null);
  const [medicalReturn, setMedicalReturn] = useState<
    'medical-profile' | 'personal-medical-profile' | null
  >(null);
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

  function closeMedicalSection() {
    setActiveOverlay(medicalReturn);
    setMedicalReturn(null);
  }

  function applyCareSelection(selection: SelectedCareProfile) {
    careContextGeneration.current += 1;
    setActiveOverlay(current => (current === 'ai-chat' ? null : current));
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
      setActiveOverlay(current => (current === 'ai-chat' ? null : current));
    }
  }, [
    activeFamilyId,
    careProfile.profileId,
    session?.user.id,
    session?.user.role,
  ]);

  /** A tapped reminder opens that person's medicines, once the server confirms access. */
  async function openMedicationReminder({
    profileId,
    familyId,
  }: OpenedReminder) {
    const current = sessionRef.current;
    const userId = current?.user.id;
    if (!current || !userId || current.user.role === 'ADMIN') return;
    const generation = ++careContextGeneration.current;
    try {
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
        if (!selection || profile.id !== profileId) return;
        if (generation !== careContextGeneration.current) return;
        applyCareSelection({
          ...selection,
          fullName: profile.fullName || selection.fullName,
        });
      } else if (profileId === current.profileId) {
        if (generation !== careContextGeneration.current) return;
        setSelectedCareProfile(null);
      } else {
        return;
      }
      setMedicalReturn(null);
      setActiveOverlay('medications');
    } catch {
      // No access any more (left the family, profile removed): stay where we are.
    }
  }

  useMedicationReminders(session, isSessionLoading, reminder => {
    openMedicationReminder(reminder);
  });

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
        if (rootRoute === 'main' && medicalReturn && activeOverlay !== 'ocr') {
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
    articleBooking,
    consultationReturnOverlay,
    returnFromArticleBooking,
    medicalReturn,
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
                  key={`ai-chat-${session.user.id}-${activeFamilyId}-${careProfile.profileId}`}
                  accessToken={session.accessToken}
                  colors={colors}
                  familyId={activeFamilyId}
                  familyName={activeCareFamilyName}
                  profileId={careProfile.profileId}
                  profileName={careProfile.fullName}
                  canEditProfile={careProfile.canEdit}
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
            ) : activeOverlay === 'notifications' ? (
              <NotificationScreen
                accessToken={session.accessToken}
                colors={colors}
                onBack={() => setActiveOverlay(null)}
                onOpenReference={item =>
                  openNotificationReference(item, session.user.role, {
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
                    ? () => setActiveOverlay('ocr')
                    : undefined
                }
                profileId={medicalCare.profileId}
                familyId={medicalFamilyId}
                familyName={medicalFamilyName}
                profileName={medicalCare.fullName}
                canEdit={medicalCare.canEdit}
              />
            ) : OCR_FEATURE_ENABLED && activeOverlay === 'ocr' ? (
              <OcrScreen
                key={`ocr-${session.user.id}-${medicalFamilyId}-${medicalCare.profileId}`}
                accessToken={session.accessToken}
                colors={colors}
                aiAvailable={AI_CHAT_FEATURE_ENABLED}
                onBack={() => setActiveOverlay('medications')}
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
              />
            ) : activeOverlay === 'appointments' ? (
              <AppointmentScreen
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
                key={`${activeOverlay}-${session.user.id}-${activeFamilyId}-${
                  careProfile.profileId
                }-${careProfile.canEdit}-${articleBooking?.doctorId ?? 0}-${
                  articleBooking?.profileDoctorId ?? 0
                }`}
                accessToken={session.accessToken}
                colors={colors}
                onBack={
                  articleBooking
                    ? returnFromArticleBooking
                    : () => setActiveOverlay(null)
                }
                initialDoctorId={articleBooking?.doctorId}
                initialNote={articleBooking?.note}
                initialDoctorProfileId={articleBooking?.profileDoctorId}
                onOpenArticle={articleId => {
                  setArticleBooking(null);
                  setPendingArticleId(articleId);
                  setActiveOverlay(null);
                  setActiveTab('community');
                }}
                profileId={careProfile.profileId}
                profileName={careProfile.fullName}
                familyName={activeCareFamilyName}
                familyId={activeFamilyId}
                canEdit={careProfile.canEdit}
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
                    canBook={careProfile.canEdit}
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
                        setActiveOverlay('ai-chat');
                      }
                    }}
                    onOpenFamily={() => setCareSwitcherOpen(true)}
                    onOpenNotifications={() =>
                      setActiveOverlay('notifications')
                    }
                    onOpenMedicine={() => setActiveOverlay('medications')}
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
      actions.onSetOverlay('booking');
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
