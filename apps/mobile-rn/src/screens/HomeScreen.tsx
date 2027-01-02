import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  ActivityIndicator,
  Image,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  useWindowDimensions,
  View,
} from 'react-native';
import {
  getDashboardOverview,
  type DashboardOverview,
  type DashboardTask,
} from '../api/dashboard';
import {
  getDoctorBookings,
  getPatientBookings,
  type Booking,
} from '../api/booking';
import { getMyFamilies } from '../api/family';
import { ApiError } from '../api/http';
import type { AuthSession } from '../api/auth';
import {
  domainColors,
  type CareDomain,
  type MediCareColors,
} from '../theme/tokens';
import { Glyph } from '../ui/Glyph';
import { radius, spacing, typography } from '../theme/tokens';
import { canSeeAiChatEntry } from '../navigation/guards';
import { CareSwitcherButton } from '../components/CareSwitcherButton';
import { DoseNoticeBar, DoseRow } from '../components/DoseRow';
import { AVATAR_TEXT_MAX_SCALE } from '../ui/a11y';
import { formatDisplayDate } from './localCalendarDate';
import { isDoseLate, isDoseMissed } from './medicationDose';
import { useDoseCheckIn } from './useDoseCheckIn';

type HomeScreenProps = {
  colors: MediCareColors;
  accessToken: string;
  profileId?: number | null;
  activeFamilyId?: number | null;
  displayName: string;
  profileName?: string;
  role: AuthSession['user']['role'];
  onOpenFamily: () => void;
  onOpenNotifications: () => void;
  onOpenMedicine: () => void;
  onOpenAppointment: () => void;
  onOpenVaccination: () => void;
  onOpenBooking: () => void;
  onOpenBookingHistory?: () => void;
  onOpenMedicalProfile?: () => void;
  onOpenGrowth?: () => void;
  onOpenAiChat?: () => void;
  /** Left out while prescription scanning is switched off. */
  onScanPrescription?: () => void;
  /** False for a "Chỉ xem" profile: the server refuses changes and bookings. */
  canEdit?: boolean;
};

export function HomeScreen(props: HomeScreenProps) {
  if (props.role === 'DOCTOR') {
    return <DoctorHomeScreen {...props} />;
  }
  return <PatientHomeScreen {...props} />;
}

function PatientHomeScreen({
  colors,
  accessToken,
  profileId,
  activeFamilyId,
  displayName,
  profileName,
  role,
  onOpenFamily,
  onOpenNotifications,
  onOpenMedicine,
  onOpenAppointment,
  onOpenVaccination,
  onOpenBooking,
  onOpenBookingHistory,
  onOpenMedicalProfile,
  onOpenGrowth,
  onOpenAiChat,
  onScanPrescription,
  canEdit = true,
}: HomeScreenProps) {
  const [latestBooking, setLatestBooking] = useState<Booking | null>(null);
  const [dashboard, setDashboard] = useState<DashboardOverview | null>(null);
  const [familyName, setFamilyName] = useState('Gia đình');
  const [isLoading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [day, setDay] = useState<'today' | 'tomorrow'>('today');
  const [showAll, setShowAll] = useState(false);
  const requestGeneration = useRef(0);
  const doses = useDoseCheckIn({
    accessToken,
    profileId,
    familyId: activeFamilyId,
  });
  const { fontScale } = useWindowDimensions();

  const load = useCallback(async () => {
    const generation = ++requestGeneration.current;
    setLoading(true);
    setError(null);
    setDashboard(null);
    setFamilyName('Đang tải phạm vi');
    let familyResolved = false;
    try {
      const families = await getMyFamilies(accessToken);
      const currentFamily = activeFamilyId
        ? families.find(family => family.id === activeFamilyId)
        : undefined;
      if (generation !== requestGeneration.current) return;
      if (activeFamilyId && !currentFamily) {
        setFamilyName('Gia đình không còn khả dụng');
        setError('Hãy chọn lại gia đình để xem lịch chăm sóc.');
        return;
      }
      setFamilyName(
        currentFamily?.name ??
          (families.length ? 'Hồ sơ cá nhân' : 'Chưa có gia đình'),
      );
      familyResolved = true;
      const overview = await getDashboardOverview(
        accessToken,
        profileId,
        currentFamily?.id,
      );
      if (generation !== requestGeneration.current) return;
      setDashboard(overview);
    } catch (requestError) {
      if (generation !== requestGeneration.current) return;
      if (!familyResolved) {
        setFamilyName('Chưa xác định phạm vi');
      }
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể tải tổng quan sức khỏe.',
      );
    } finally {
      if (generation === requestGeneration.current) setLoading(false);
    }
  }, [accessToken, activeFamilyId, profileId]);

  useEffect(() => {
    load();
    return () => {
      requestGeneration.current += 1;
    };
  }, [load]);

  useEffect(() => {
    let active = true;
    setLatestBooking(null);
    (async () => {
      try {
        const page = await getPatientBookings(accessToken);
        if (!active) return;
        const forProfile = profileId
          ? page.content.filter(item => item.healthProfileId === profileId)
          : page.content;
        setLatestBooking(newestBooking(forProfile));
      } catch {
        // The card is a shortcut; the full list stays one tap away.
      }
    })();
    return () => {
      active = false;
    };
  }, [accessToken, profileId]);

  const todayTasks = dashboard?.todayTasks ?? [];
  const tomorrowTasks = dashboard?.tomorrowTasks ?? [];
  const tasks = day === 'today' ? todayTasks : tomorrowTasks;
  const visibleTasks = showAll ? tasks : tasks.slice(0, 4);
  const unreadCount = dashboard?.unreadNotifications ?? 0;
  const activeProfileName = profileId
    ? profileName || displayName
    : activeFamilyId
    ? 'Tất cả thành viên'
    : 'Chưa có hồ sơ sức khỏe';

  // Only today's doses of the chosen person can be ticked here.
  const canRecord = (task: DashboardTask) =>
    canEdit &&
    task.type === 'MEDICATION' &&
    task.referenceId != null &&
    Boolean(profileId) &&
    task.profileId === profileId;
  const isTickable = (task: DashboardTask) =>
    day === 'today' && canRecord(task);
  const isTaken = (task: DashboardTask) =>
    task.referenceId != null && doses.marks[task.referenceId] === 'TAKEN';
  const todayDoses = todayTasks.filter(task => task.type === 'MEDICATION');
  const dosesLeft = todayDoses.filter(task => !isTaken(task)).length;
  const missedDoses = todayDoses.filter(
    task => canRecord(task) && !isTaken(task) && isDoseMissed(task.time),
  ).length;
  const canScan = Boolean(onScanPrescription && canEdit && profileId);

  function taskAction(task: DashboardTask) {
    if (!profileId || task.profileId !== profileId) return undefined;
    switch (task.type) {
      case 'MEDICATION':
        return onOpenMedicine;
      case 'APPOINTMENT':
        return onOpenAppointment;
      case 'VACCINATION':
        return onOpenVaccination;
      default:
        return undefined;
    }
  }

  return (
    <View style={[styles.flex, { backgroundColor: colors.background }]}>
      <ScrollView
        accessibilityLabel="Trang chủ"
        contentContainerStyle={styles.content}
        showsVerticalScrollIndicator={false}
        style={{ backgroundColor: colors.background }}
      >
        <View style={styles.patientHeader}>
          <View style={styles.flex}>
            <Text
              style={[styles.greetingEyebrow, { color: colors.textSecondary }]}
            >
              {greetingFor(displayName)}
            </Text>
            <Text
              accessibilityRole="header"
              style={[styles.greeting, { color: colors.text }]}
            >
              {profileId && activeProfileName
                ? `Hôm nay của ${activeProfileName}`
                : 'Hôm nay'}
            </Text>
          </View>
          <Pressable
            accessibilityRole="button"
            accessibilityLabel={
              unreadCount > 0
                ? `Thông báo, ${unreadCount} chưa đọc`
                : 'Thông báo'
            }
            onPress={onOpenNotifications}
            style={({ pressed }) => [
              styles.bellButton,
              { backgroundColor: colors.surface, borderColor: colors.border },
              pressed && styles.pressed,
            ]}
          >
            <Glyph name="bell" color={colors.text} size={22} />
            {unreadCount > 0 ? (
              <View
                style={[styles.unreadBadge, { backgroundColor: colors.error }]}
              >
                <Text
                  maxFontSizeMultiplier={AVATAR_TEXT_MAX_SCALE}
                  style={[styles.unreadText, { color: colors.onPrimary }]}
                >
                  {unreadCount > 99 ? '99+' : unreadCount}
                </Text>
              </View>
            ) : null}
          </Pressable>
        </View>

        <CareSwitcherButton
          colors={colors}
          profileName={activeProfileName}
          familyName={activeFamilyId ? familyName : undefined}
          onPress={onOpenFamily}
        />

        <View style={styles.bookingActions}>
          {canEdit ? (
            <View
              style={[
                styles.mainActions,
                fontScale >= 1.3 && styles.mainActionsStacked,
              ]}
            >
              {canScan ? (
                <MainAction
                  colors={colors}
                  icon="scan"
                  label="Quét đơn thuốc"
                  onPress={onScanPrescription!}
                />
              ) : null}
              <MainAction
                colors={colors}
                icon="calendar"
                label="Đặt khám"
                accessibilityLabel={
                  profileId
                    ? `Đặt khám cho ${activeProfileName}`
                    : 'Đặt khám với bác sĩ'
                }
                outlined={canScan}
                onPress={onOpenBooking}
              />
            </View>
          ) : (
            <Pressable
              accessibilityRole="button"
              accessibilityLabel={`Hồ sơ ${activeProfileName} chỉ xem. Chọn người khác để đặt khám`}
              onPress={onOpenFamily}
              style={({ pressed }) => [
                styles.bookingHero,
                {
                  backgroundColor: colors.surface,
                  borderColor: colors.border,
                  borderWidth: 1,
                },
                pressed && styles.pressed,
              ]}
            >
              <View
                style={[
                  styles.bookingHeroIcon,
                  { backgroundColor: colors.surfaceMuted },
                ]}
              >
                <Glyph name="calendar" color={colors.textSecondary} size={24} />
              </View>
              <View style={styles.flex}>
                <Text style={[styles.bookingHeroTitle, { color: colors.text }]}>
                  Hồ sơ chỉ xem
                </Text>
                <Text
                  style={[
                    styles.bookingHeroMeta,
                    { color: colors.textSecondary },
                  ]}
                >
                  Chọn người khác để đặt khám
                </Text>
              </View>
              <Glyph name="arrowRight" color={colors.textSecondary} size={20} />
            </Pressable>
          )}
        </View>

        {missedDoses && !isLoading && !error ? (
          <Pressable
            accessibilityRole="button"
            accessibilityLabel={`Có ${missedDoses} liều chưa ghi nhận hôm nay. Xem lịch thuốc`}
            onPress={onOpenMedicine}
            style={({ pressed }) => [
              styles.missedCard,
              { backgroundColor: colors.warningSoft },
              pressed && styles.pressed,
            ]}
          >
            <Glyph name="warning" color={colors.warning} size={20} />
            <Text style={[styles.missedText, { color: colors.warning }]}>
              {`Có ${missedDoses} liều chưa ghi nhận hôm nay`}
            </Text>
            <Glyph name="arrowRight" color={colors.warning} size={18} />
          </Pressable>
        ) : null}

        <View style={styles.todaySection}>
          <View style={styles.sectionHeader}>
            <View style={styles.agendaTitle}>
              <Text
                accessibilityRole="header"
                style={[styles.sectionTitle, { color: colors.text }]}
              >
                {day === 'today' ? 'Việc hôm nay' : 'Việc ngày mai'}
              </Text>
              {day === 'today' && todayDoses.length && !isLoading && !error ? (
                <Text
                  accessibilityLiveRegion="polite"
                  style={[styles.dosesLeft, { color: colors.textSecondary }]}
                >
                  {dosesLeft ? `Còn ${dosesLeft} liều` : 'Đã ghi đủ liều'}
                </Text>
              ) : null}
            </View>
            {!isLoading && !error ? (
              <View accessibilityRole="tablist" style={styles.agendaDays}>
                {(['today', 'tomorrow'] as const).map(option => {
                  const selected = option === day;
                  if (selected) return null;
                  const label = option === 'today' ? 'Hôm nay' : 'Ngày mai';
                  const count =
                    option === 'today'
                      ? todayTasks.length
                      : tomorrowTasks.length;
                  return (
                    <Pressable
                      key={option}
                      accessibilityRole="tab"
                      accessibilityLabel={`${label}, ${count} mục`}
                      accessibilityState={{ selected }}
                      onPress={() => {
                        setDay(option);
                        setShowAll(false);
                      }}
                      style={({ pressed }) => [
                        styles.sectionLink,
                        pressed && styles.pressed,
                      ]}
                    >
                      <Text
                        style={[styles.retryText, { color: colors.primary }]}
                      >
                        {`${label} · ${count}`}
                      </Text>
                    </Pressable>
                  );
                })}
              </View>
            ) : null}
          </View>
          {isLoading ? (
            <ActivityIndicator
              accessibilityLabel="Đang cập nhật lịch chăm sóc"
              color={colors.primary}
              style={styles.heroLoader}
            />
          ) : error ? (
            <View
              style={[styles.statusCard, { backgroundColor: colors.surface }]}
            >
              <Text
                accessibilityRole="alert"
                style={[styles.statusDetail, { color: colors.error }]}
              >
                {error}
              </Text>
              <Pressable
                accessibilityLabel="Thử tải lại lịch hôm nay"
                accessibilityRole="button"
                onPress={load}
                style={({ pressed }) => [
                  styles.heroRetry,
                  { borderColor: colors.primary },
                  pressed && styles.pressed,
                ]}
              >
                <Text style={[styles.retryText, { color: colors.primary }]}>
                  Thử lại
                </Text>
              </Pressable>
            </View>
          ) : (
            <>
              {tasks.length === 0 ? (
                <Text
                  accessibilityLiveRegion="polite"
                  style={[
                    styles.emptyAgenda,
                    {
                      color: colors.textSecondary,
                      backgroundColor: colors.surface,
                    },
                  ]}
                >
                  {day === 'today'
                    ? 'Hôm nay chưa có lịch'
                    : 'Ngày mai chưa có lịch'}
                </Text>
              ) : (
                <View
                  style={[
                    styles.agendaList,
                    { backgroundColor: colors.surface },
                  ]}
                >
                  {visibleTasks.map((task, index) =>
                    isTickable(task) ? (
                      <DoseRow
                        key={`${day}-${task.type}-${task.referenceId}`}
                        colors={colors}
                        name={task.title}
                        details={[
                          task.time ? formatTime(task.time) : undefined,
                          task.subtitle || 'Lịch thuốc',
                        ]}
                        state={
                          isTaken(task)
                            ? 'taken'
                            : isDoseLate(task.time)
                            ? 'late'
                            : 'pending'
                        }
                        showDivider={index < visibleTasks.length - 1}
                        onToggle={() =>
                          doses.mark(
                            [{ id: task.referenceId!, name: task.title }],
                            isTaken(task) ? 'PENDING' : 'TAKEN',
                          )
                        }
                        onOpen={onOpenMedicine}
                      />
                    ) : (
                      <TaskCard
                        key={`${day}-${task.type}-${task.referenceId ?? index}`}
                        colors={colors}
                        task={task}
                        onPress={taskAction(task)}
                        showDivider={index < visibleTasks.length - 1}
                      />
                    ),
                  )}
                  {tasks.length > 4 ? (
                    <Pressable
                      accessibilityRole="button"
                      accessibilityLabel={
                        showAll
                          ? 'Thu gọn danh sách'
                          : `Xem thêm ${tasks.length - 4} mục`
                      }
                      accessibilityState={{ expanded: showAll }}
                      onPress={() => setShowAll(current => !current)}
                      style={({ pressed }) => [
                        styles.agendaExpand,
                        pressed && styles.pressed,
                      ]}
                    >
                      <Text
                        style={[styles.retryText, { color: colors.primary }]}
                      >
                        {showAll
                          ? 'Thu gọn danh sách'
                          : `Xem thêm ${tasks.length - 4} mục`}
                      </Text>
                    </Pressable>
                  ) : null}
                </View>
              )}
            </>
          )}
        </View>

        {latestBooking || onOpenBookingHistory ? (
          <View style={styles.todaySection}>
            {latestBooking ? (
              <Text
                accessibilityRole="header"
                style={[styles.sectionTitle, { color: colors.text }]}
              >
                Yêu cầu khám gần nhất
              </Text>
            ) : null}
            <View
              style={[
                styles.requestCard,
                latestBooking
                  ? {
                      backgroundColor: colors.surface,
                      borderColor: colors.border,
                    }
                  : styles.requestCardBare,
              ]}
            >
              {latestBooking ? (
                <>
                  <View style={styles.requestHead}>
                    <Text
                      style={[styles.requestTitle, { color: colors.text }]}
                      numberOfLines={2}
                    >
                      {[
                        latestBooking.doctorFullName || 'Bác sĩ MediCare',
                        latestBooking.doctorSpecialty,
                      ]
                        .filter(Boolean)
                        .join(' · ')}
                    </Text>
                    <Text
                      style={[
                        styles.requestStatus,
                        requestStatusStyle(latestBooking.status, colors),
                      ]}
                    >
                      {requestStatusLabel(latestBooking)}
                    </Text>
                  </View>
                  <Text
                    style={[styles.taskText, { color: colors.textSecondary }]}
                  >
                    {requestMeta(latestBooking)}
                  </Text>
                </>
              ) : null}
              {onOpenBookingHistory ? (
                <Pressable
                  accessibilityLabel={
                    latestBooking
                      ? 'Xem tất cả yêu cầu đã gửi'
                      : 'Xem yêu cầu đã gửi'
                  }
                  accessibilityRole="button"
                  onPress={onOpenBookingHistory}
                  style={({ pressed }) => [
                    styles.bookingHistory,
                    pressed && styles.pressed,
                  ]}
                >
                  <Text style={[styles.retryText, { color: colors.primary }]}>
                    {latestBooking
                      ? 'Xem tất cả yêu cầu đã gửi'
                      : 'Xem yêu cầu đã gửi'}
                  </Text>
                </Pressable>
              ) : null}
            </View>
          </View>
        ) : null}

        <View
          accessibilityLabel="Lối tắt sức khỏe"
          style={[styles.tileGrid, styles.shortcutGrid]}
        >
          <ShortcutTile
            colors={colors}
            domain="medication"
            icon="medicine"
            label="Thuốc"
            onPress={onOpenMedicine}
          />
          <ShortcutTile
            colors={colors}
            domain="vaccination"
            icon="vaccine"
            label="Tiêm chủng"
            onPress={onOpenVaccination}
          />
          <ShortcutTile
            colors={colors}
            domain="growth"
            icon="growth"
            label="Tăng trưởng"
            onPress={onOpenGrowth ?? onOpenMedicalProfile}
          />
          {canSeeAiChatEntry(role) && onOpenAiChat ? (
            <ShortcutTile
              colors={colors}
              domain="brand"
              icon="messages"
              label="Hỏi AI"
              onPress={onOpenAiChat}
            />
          ) : (
            <ShortcutTile
              colors={colors}
              domain="brand"
              icon="heartOutline"
              label="Hồ sơ"
              onPress={onOpenMedicalProfile}
            />
          )}
        </View>
      </ScrollView>
      <DoseNoticeBar
        colors={colors}
        notice={doses.notice}
        onUndo={doses.undo}
        onClose={doses.dismissNotice}
      />
    </View>
  );
}

function DoctorHomeScreen({
  colors,
  accessToken,
  displayName,
  onOpenNotifications,
  onOpenBooking,
}: HomeScreenProps) {
  const [bookings, setBookings] = useState<Booking[]>([]);
  const [isLoading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const firstPage = await getDoctorBookings(accessToken);
      const allBookings = [...firstPage.content];
      for (let page = 1; page < (firstPage.totalPages ?? 1); page += 1) {
        const nextPage = await getDoctorBookings(accessToken, page);
        allBookings.push(...nextPage.content);
      }
      setBookings(allBookings);
    } catch (requestError) {
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể tải hàng đợi tư vấn.',
      );
    } finally {
      setLoading(false);
    }
  }, [accessToken]);

  useEffect(() => {
    load();
  }, [load]);

  const pendingCount = bookings.filter(
    booking => booking.status.toUpperCase() === 'PENDING',
  ).length;
  const activeCount = bookings.filter(booking =>
    ['APPROVED', 'ACTIVE'].includes(booking.status.toUpperCase()),
  ).length;
  const needsAction = !isLoading && !error && pendingCount > 0;
  const statusBackground = needsAction
    ? domainColors.appointment.surface
    : colors.surface;
  const statusForeground = needsAction
    ? domainColors.appointment.primary
    : colors.text;

  return (
    <ScrollView
      accessibilityLabel="Trang chủ bác sĩ"
      contentContainerStyle={styles.content}
      showsVerticalScrollIndicator={false}
      style={{ backgroundColor: colors.background }}
    >
      <View style={styles.header}>
        <View style={styles.brandLockup}>
          <Image
            accessible={false}
            source={require('../assets/medicare_logo_house.png')}
            style={styles.brandMark}
          />
          <Text style={[styles.brandName, { color: colors.primary }]}>
            MediCare
          </Text>
        </View>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Thông báo"
          onPress={onOpenNotifications}
          style={({ pressed }) => [
            styles.iconButton,
            pressed && styles.pressed,
          ]}
        >
          <Glyph name="bell" color={colors.textSecondary} size={26} />
        </Pressable>
      </View>

      <Text style={[styles.greeting, { color: colors.text }]}>
        Xin chào, {displayName}!
      </Text>
      <Text style={[styles.greetingSubtitle, { color: colors.textSecondary }]}>
        Theo dõi yêu cầu khám và phiên tư vấn của bạn.
      </Text>

      <View
        style={[
          styles.statusCard,
          styles.doctorStatusCard,
          {
            backgroundColor: statusBackground,
            borderColor: needsAction
              ? domainColors.appointment.primary
              : colors.outline,
          },
        ]}
      >
        <Text style={[styles.statusTitle, { color: statusForeground }]}>
          {isLoading
            ? 'Đang tải lịch tư vấn'
            : error
            ? 'Chưa tải được hàng đợi'
            : pendingCount > 0
            ? `${pendingCount} yêu cầu đang chờ`
            : 'Không có yêu cầu đang chờ'}
        </Text>
        <Text style={[styles.statusDetail, { color: colors.textSecondary }]}>
          {error ||
            (isLoading
              ? 'Đang cập nhật hàng đợi.'
              : activeCount > 0
              ? `${activeCount} phiên đang tư vấn`
              : 'Xem lịch tư vấn trong hàng đợi.')}
        </Text>
        {isLoading ? (
          <ActivityIndicator
            color={statusForeground}
            style={styles.heroLoader}
          />
        ) : error ? (
          <Pressable
            accessibilityLabel="Thử tải lại hàng đợi tư vấn"
            accessibilityRole="button"
            onPress={load}
            style={({ pressed }) => [
              styles.heroRetry,
              { borderColor: statusForeground },
              pressed && styles.pressed,
            ]}
          >
            <Text style={[styles.retryText, { color: statusForeground }]}>
              Thử lại
            </Text>
          </Pressable>
        ) : null}
      </View>

      <Pressable
        accessibilityLabel="Mở hàng đợi booking"
        accessibilityRole="button"
        onPress={onOpenBooking}
        style={({ pressed }) => [
          styles.doctorBookingButton,
          { backgroundColor: colors.surface, borderColor: colors.border },
          pressed && styles.pressed,
        ]}
      >
        <View
          style={[
            styles.doctorBookingIcon,
            { backgroundColor: domainColors.appointment.surface },
          ]}
        >
          <Glyph
            name="calendar"
            color={domainColors.appointment.primary}
            size={24}
          />
        </View>
        <View style={styles.doctorBookingText}>
          <Text style={[styles.doctorBookingTitle, { color: colors.text }]}>
            Hàng đợi đặt lịch
          </Text>
          <Text
            style={[
              styles.doctorBookingDetail,
              { color: colors.textSecondary },
            ]}
          >
            Xem yêu cầu mới và lịch tư vấn
          </Text>
        </View>
        <Glyph
          name="arrowRight"
          color={domainColors.appointment.primary}
          size={20}
        />
      </Pressable>
    </ScrollView>
  );
}

function newestBooking(bookings: Booking[]) {
  return (
    [...bookings].sort(
      (left, right) =>
        new Date(right.createdAt ?? 0).getTime() -
        new Date(left.createdAt ?? 0).getTime(),
    )[0] ?? null
  );
}

function requestStatusLabel(booking: Booking) {
  switch (booking.status) {
    case 'PENDING':
      return 'Chờ phản hồi';
    case 'APPROVED':
      return booking.scheduledAt ? 'Đã có lịch' : 'Đã chấp nhận';
    case 'ACTIVE':
      return 'Đang tư vấn';
    case 'REJECTED':
      return 'Đã từ chối';
    case 'CANCELLED':
      return 'Đã hủy';
    case 'COMPLETED':
      return 'Đã hoàn tất';
    default:
      return 'Đã cập nhật';
  }
}

function requestStatusStyle(status: string, colors: MediCareColors) {
  const palette =
    status === 'REJECTED' || status === 'CANCELLED'
      ? domainColors.danger
      : status === 'COMPLETED' || status === 'ACTIVE'
      ? domainColors.growth
      : status === 'PENDING'
      ? domainColors.appointment
      : { primary: colors.primary, surface: colors.primarySoft };
  return { color: palette.primary, backgroundColor: palette.surface };
}

function requestMeta(booking: Booking) {
  const kind =
    booking.requestType === 'ONLINE_CHAT'
      ? 'Tư vấn trực tuyến'
      : 'Khám tại cơ sở';
  const when = booking.scheduledAt
    ? `hẹn ${formatDayTime(booking.scheduledAt)}`
    : booking.createdAt
    ? `gửi lúc ${formatDayTime(booking.createdAt)}`
    : '';
  return [kind, when].filter(Boolean).join(' · ');
}

function formatDayTime(value: string) {
  const date = new Date(value);
  if (Number.isNaN(date.getTime())) return value;
  const time = date.toLocaleTimeString('vi-VN', {
    hour: '2-digit',
    minute: '2-digit',
  });
  const today = new Date();
  const yesterday = new Date();
  yesterday.setDate(today.getDate() - 1);
  const sameDay = (left: Date, right: Date) =>
    left.toDateString() === right.toDateString();
  if (sameDay(date, today)) return `${time} hôm nay`;
  if (sameDay(date, yesterday)) return `${time} hôm qua`;
  return `${time} ${formatDisplayDate(date)}`;
}

function greetingFor(displayName: string) {
  const hour = new Date().getHours();
  const period =
    hour < 11
      ? 'buổi sáng'
      : hour < 14
      ? 'buổi trưa'
      : hour < 18
      ? 'buổi chiều'
      : 'buổi tối';
  const words = displayName.trim().split(/\s+/).filter(Boolean);
  const name = displayName.includes('@') ? '' : words[words.length - 1] ?? '';
  return name ? `Chào ${period}, ${name}` : `Chào ${period}`;
}

function ShortcutTile({
  colors,
  domain,
  icon,
  label,
  onPress,
}: {
  colors: MediCareColors;
  domain: keyof typeof domainColors;
  icon: Parameters<typeof Glyph>[0]['name'];
  label: string;
  onPress?: () => void;
}) {
  const palette = domainColors[domain];
  // Large text: two tiles per row so labels such as "Tăng trưởng" stay whole.
  const { fontScale } = useWindowDimensions();
  const twoPerRow = fontScale >= 1.3;
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={label}
      disabled={!onPress}
      onPress={onPress}
      style={({ pressed }) => [
        styles.tile,
        twoPerRow && styles.tileTwoPerRow,
        { backgroundColor: colors.surface, borderColor: colors.border },
        pressed && styles.pressed,
      ]}
    >
      <View style={[styles.tileIcon, { backgroundColor: palette.surface }]}>
        <Glyph name={icon} color={palette.primary} size={26} />
      </View>
      <Text
        numberOfLines={2}
        style={[styles.tileLabel, { color: colors.text }]}
      >
        {label}
      </Text>
    </Pressable>
  );
}

function MainAction({
  colors,
  icon,
  label,
  accessibilityLabel = label,
  outlined = false,
  onPress,
}: {
  colors: MediCareColors;
  icon: Parameters<typeof Glyph>[0]['name'];
  label: string;
  accessibilityLabel?: string;
  outlined?: boolean;
  onPress: () => void;
}) {
  const color = outlined ? colors.primary : colors.onPrimary;
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={accessibilityLabel}
      onPress={onPress}
      style={({ pressed }) => [
        styles.mainAction,
        outlined
          ? { backgroundColor: colors.surface, borderColor: colors.outline }
          : { backgroundColor: colors.primary, borderColor: colors.primary },
        pressed && styles.pressed,
      ]}
    >
      <Glyph name={icon} color={color} size={22} />
      <Text style={[styles.mainActionText, { color }]}>{label}</Text>
    </Pressable>
  );
}

function TaskCard({
  colors,
  task,
  onPress,
  showDivider,
}: {
  colors: MediCareColors;
  task: DashboardTask;
  onPress?: () => void;
  showDivider: boolean;
}) {
  const icon =
    task.type === 'MEDICATION'
      ? 'medicine'
      : task.type === 'VACCINATION'
      ? 'vaccine'
      : 'calendar';
  const domain: CareDomain =
    task.type === 'MEDICATION'
      ? 'medication'
      : task.type === 'VACCINATION'
      ? 'vaccination'
      : 'appointment';
  const time =
    task.time && task.type !== 'VACCINATION'
      ? formatTime(task.time)
      : undefined;
  const category =
    task.type === 'MEDICATION'
      ? 'Lịch thuốc'
      : task.type === 'VACCINATION'
      ? 'Tiêm chủng'
      : task.type === 'APPOINTMENT'
      ? 'Lịch hẹn'
      : undefined;
  const dose = task.type === 'MEDICATION' ? task.subtitle : undefined;
  const details = [time, dose || category, task.memberName]
    .filter(Boolean)
    .join(' · ');
  const style = [
    styles.taskCard,
    showDivider && {
      borderBottomColor: colors.surfaceMuted,
      borderBottomWidth: StyleSheet.hairlineWidth,
    },
  ];
  const content = (
    <>
      <View
        style={[
          styles.taskIcon,
          { backgroundColor: domainColors[domain].surface },
        ]}
      >
        <Glyph name={icon} color={domainColors[domain].primary} size={20} />
      </View>
      <View style={styles.taskBody}>
        <Text style={[styles.taskTitle, { color: colors.text }]}>
          {task.title}
        </Text>
        {details ? (
          <Text style={[styles.taskText, { color: colors.textSecondary }]}>
            {details}
          </Text>
        ) : null}
      </View>
      {onPress ? (
        <Glyph name="arrowRight" color={colors.primary} size={18} />
      ) : null}
    </>
  );
  return onPress ? (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={[task.title, details].filter(Boolean).join('. ')}
      accessibilityHint={`Mở màn ${category?.toLocaleLowerCase('vi-VN')}`}
      onPress={onPress}
      style={({ pressed }) => [...style, pressed && styles.pressed]}
    >
      {content}
    </Pressable>
  ) : (
    <View style={style}>{content}</View>
  );
}

function formatTime(value: string) {
  const date = new Date(value);
  return Number.isNaN(date.getTime())
    ? value
    : date.toLocaleTimeString('vi-VN', {
        hour: '2-digit',
        minute: '2-digit',
      });
}

const styles = StyleSheet.create({
  sectionHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: spacing.sm,
  },
  sectionLink: { minHeight: 44, justifyContent: 'center' },
  requestCard: {
    borderWidth: 1,
    borderRadius: radius.card,
    padding: spacing.md,
    gap: spacing.xxs,
  },
  requestCardBare: { borderWidth: 0, padding: 0 },
  requestHead: {
    flexDirection: 'row',
    alignItems: 'flex-start',
    gap: spacing.sm,
  },
  requestTitle: { ...typography.label, flex: 1, minWidth: 0 },
  requestStatus: {
    ...typography.overline,
    overflow: 'hidden',
    borderRadius: radius.pill,
    paddingHorizontal: spacing.sm,
    paddingVertical: 2,
  },
  shortcutGrid: { marginTop: spacing.xs },
  patientHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  flex: { flex: 1 },
  greetingEyebrow: { ...typography.bodySmall, fontSize: 13, lineHeight: 18 },
  bellButton: {
    width: 48,
    height: 48,
    borderRadius: radius.md,
    borderWidth: 1,
    alignItems: 'center',
    justifyContent: 'center',
  },
  mainActions: { flexDirection: 'row', gap: spacing.xs },
  mainActionsStacked: { flexDirection: 'column' },
  mainAction: {
    flexGrow: 1,
    minHeight: 56,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: spacing.xs,
    borderWidth: 1,
    borderRadius: radius.md,
    paddingHorizontal: spacing.sm,
    paddingVertical: spacing.sm,
  },
  mainActionText: { ...typography.label, flexShrink: 1, fontSize: 15 },
  // Wraps, so the count goes under the title when the text is large.
  agendaTitle: {
    flex: 1,
    flexDirection: 'row',
    flexWrap: 'wrap',
    alignItems: 'baseline',
    columnGap: spacing.sm,
  },
  dosesLeft: typography.bodySmall,
  missedCard: {
    minHeight: 48,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
    borderRadius: radius.md,
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.sm,
  },
  missedText: { ...typography.label, flex: 1 },
  bookingHero: {
    minHeight: 84,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.md,
    padding: spacing.md,
    borderRadius: radius.lg,
  },
  bookingHeroIcon: {
    width: 48,
    height: 48,
    borderRadius: radius.md,
    backgroundColor: 'rgba(255,255,255,0.16)',
    alignItems: 'center',
    justifyContent: 'center',
  },
  bookingHeroTitle: { ...typography.section, fontSize: 17 },
  bookingHeroMeta: { ...typography.bodySmall, fontSize: 13, opacity: 0.88 },
  tileGrid: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.xs },
  tile: {
    flexGrow: 1,
    flexBasis: '22%',
    minWidth: 76,
    minHeight: 96,
    borderRadius: radius.card,
    borderWidth: 1,
    alignItems: 'center',
    justifyContent: 'center',
    gap: spacing.xs,
    paddingHorizontal: spacing.xxs,
    paddingVertical: spacing.sm,
  },
  tileTwoPerRow: { flexBasis: '45%' },
  tileIcon: {
    width: 52,
    height: 52,
    borderRadius: radius.md,
    alignItems: 'center',
    justifyContent: 'center',
  },
  tileLabel: { ...typography.label, fontSize: 13, textAlign: 'center' },
  content: {
    paddingHorizontal: spacing.md,
    paddingTop: spacing.xs,
    paddingBottom: spacing.xxl,
    gap: spacing.sm,
  },
  header: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  brandLockup: { minHeight: 48, flexDirection: 'row', alignItems: 'center' },
  brandMark: { width: 30, height: 30, marginRight: spacing.xs },
  brandName: { ...typography.title, fontSize: 20, lineHeight: 27 },
  intro: { gap: spacing.xxs },
  familyContext: {
    borderRadius: radius.sm,
    borderWidth: StyleSheet.hairlineWidth,
    borderLeftWidth: 4,
    paddingHorizontal: spacing.sm,
    paddingVertical: spacing.xs,
    gap: spacing.xs,
  },
  familyHeader: {
    minHeight: 48,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  familyText: { flex: 1, minWidth: 0 },
  familyName: { ...typography.title, fontSize: 18, lineHeight: 25 },
  contextEyebrow: { ...typography.overline, letterSpacing: 0.35 },
  memberCount: {
    borderRadius: radius.pill,
    paddingHorizontal: spacing.sm,
    paddingVertical: spacing.xxs,
  },
  memberCountText: { ...typography.overline, letterSpacing: 0 },
  contextDivider: {
    height: StyleSheet.hairlineWidth,
    marginVertical: spacing.xxs,
  },
  careRecipient: {
    minHeight: 48,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  iconButton: {
    width: 48,
    height: 48,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
  },
  unreadBadge: {
    position: 'absolute',
    top: 1,
    right: 0,
    minWidth: 22,
    height: 18,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: spacing.xxs,
  },
  unreadText: { fontSize: 10, lineHeight: 14, fontWeight: '700' },
  greeting: {
    ...typography.headline,
    fontSize: 26,
    lineHeight: 34,
  },
  greetingSubtitle: typography.bodySmall,
  profileAvatar: {
    width: 48,
    height: 48,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
  },
  profileInitials: { ...typography.label, fontSize: 16, lineHeight: 22 },
  profileText: { flex: 1 },
  profileLabel: { ...typography.overline, letterSpacing: 0.25 },
  profileName: { ...typography.label, fontSize: 16, lineHeight: 23 },
  sectionTitle: { ...typography.section, marginTop: spacing.xs },
  todaySection: { gap: spacing.xs },
  agendaDays: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.xs },
  agendaDay: {
    flexGrow: 1,
    flexBasis: 112,
    minHeight: 48,
    alignItems: 'center',
    justifyContent: 'center',
    borderWidth: 1,
    borderRadius: radius.sm,
    paddingHorizontal: spacing.sm,
    paddingVertical: spacing.xs,
  },
  agendaDayText: { ...typography.label, textAlign: 'center' },
  agendaList: { borderRadius: radius.md, paddingHorizontal: spacing.sm },
  emptyAgenda: {
    ...typography.bodySmall,
    borderRadius: radius.md,
    padding: spacing.md,
  },
  agendaExpand: {
    minHeight: 48,
    justifyContent: 'center',
    alignItems: 'flex-start',
    paddingVertical: spacing.xs,
  },
  cardRow: {
    flexDirection: 'row',
    gap: spacing.sm,
  },
  cardRowCompact: { flexDirection: 'column' },
  bookingActions: { gap: spacing.xxs },
  bookingHistory: {
    minHeight: 44,
    alignSelf: 'flex-start',
    justifyContent: 'center',
  },
  shortcutRow: {
    minHeight: 68,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
    marginTop: spacing.sm,
    borderWidth: StyleSheet.hairlineWidth,
    borderRadius: radius.md,
    paddingHorizontal: spacing.sm,
    paddingVertical: spacing.xs,
  },
  aiChatIcon: {
    width: 44,
    height: 44,
    alignItems: 'center',
    justifyContent: 'center',
    borderRadius: radius.pill,
  },
  shortcutCopy: { flex: 1, gap: spacing.xxs },
  shortcutTitle: { ...typography.label },
  shortcutSubtitle: { ...typography.bodySmall, fontSize: 13, lineHeight: 19 },
  quickCard: {
    flex: 1,
    minHeight: 92,
    borderRadius: radius.sm,
    borderWidth: StyleSheet.hairlineWidth,
    paddingVertical: spacing.xs,
    paddingHorizontal: spacing.xxs,
    flexDirection: 'column',
    alignItems: 'center',
    justifyContent: 'center',
    gap: spacing.xxs,
  },
  quickIcon: {
    width: 38,
    height: 38,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
  },
  quickCardCompact: {
    flex: 0,
    minHeight: 56,
    flexDirection: 'row',
    justifyContent: 'flex-start',
    paddingHorizontal: spacing.md,
  },
  quickLabel: {
    ...typography.bodySmall,
    fontSize: 13,
    lineHeight: 18,
    fontWeight: '600',
    flexShrink: 1,
    textAlign: 'center',
  },
  quickLabelCompact: { flex: 1, textAlign: 'left' },
  statusCard: {
    borderRadius: radius.card,
    padding: spacing.md,
    justifyContent: 'center',
    gap: spacing.xs,
  },
  doctorStatusCard: {
    paddingVertical: spacing.sm,
    borderWidth: StyleSheet.hairlineWidth,
    borderLeftWidth: 4,
  },
  statusTitle: {
    fontSize: 20,
    lineHeight: 28,
    fontWeight: '700',
  },
  statusDetail: typography.bodySmall,
  heroLoader: { marginTop: spacing.xs, alignSelf: 'flex-start' },
  doctorBookingButton: {
    minHeight: 76,
    borderWidth: StyleSheet.hairlineWidth,
    borderRadius: radius.sm,
    paddingHorizontal: spacing.md,
    paddingVertical: spacing.sm,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  doctorBookingIcon: {
    width: 48,
    height: 48,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
  },
  doctorBookingText: { flex: 1, gap: spacing.xxs },
  doctorBookingTitle: typography.label,
  doctorBookingDetail: typography.bodySmall,
  heroRetry: {
    minHeight: 48,
    borderRadius: radius.pill,
    borderWidth: 1,
    paddingHorizontal: spacing.lg,
    alignItems: 'center',
    justifyContent: 'center',
    alignSelf: 'flex-start',
    marginTop: spacing.xs,
  },
  taskCard: {
    minHeight: 56,
    flexDirection: 'row',
    alignItems: 'center',
    paddingVertical: spacing.xs,
    gap: spacing.sm,
  },
  taskIcon: {
    width: 36,
    height: 36,
    borderRadius: radius.sm,
    alignItems: 'center',
    justifyContent: 'center',
  },
  taskText: { ...typography.bodySmall, fontVariant: ['tabular-nums'] },
  taskBody: { flex: 1, minWidth: 0 },
  taskTitle: { ...typography.label, fontSize: 16, lineHeight: 23 },
  retryText: typography.label,
  pressed: {
    opacity: 0.78,
  },
});
