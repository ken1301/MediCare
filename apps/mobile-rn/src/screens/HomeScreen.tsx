import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  ActivityIndicator,
  Image,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import {
  getDashboardOverview,
  type DashboardOverview,
  type DashboardTask,
} from '../api/dashboard';
import { getDoctorBookings, type Booking } from '../api/booking';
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
  onOpenAiChat?: () => void;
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
  onOpenAiChat,
}: HomeScreenProps) {
  const [dashboard, setDashboard] = useState<DashboardOverview | null>(null);
  const [familyName, setFamilyName] = useState('Gia đình');
  const [isLoading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [day, setDay] = useState<'today' | 'tomorrow'>('today');
  const [showAll, setShowAll] = useState(false);
  const requestGeneration = useRef(0);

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
            Hôm nay
          </Text>
        </View>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel={
            unreadCount > 0 ? `Thông báo, ${unreadCount} chưa đọc` : 'Thông báo'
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
              <Text style={[styles.unreadText, { color: colors.onPrimary }]}>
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
        <Pressable
          accessibilityRole="button"
          accessibilityLabel={
            profileId
              ? `Đặt khám cho ${activeProfileName}`
              : 'Đặt khám với bác sĩ'
          }
          onPress={onOpenBooking}
          style={({ pressed }) => [
            styles.bookingHero,
            { backgroundColor: colors.primary },
            pressed && styles.pressed,
          ]}
        >
          <View style={styles.bookingHeroIcon}>
            <Glyph name="calendar" color={colors.onPrimary} size={24} />
          </View>
          <View style={styles.flex}>
            <Text
              style={[styles.bookingHeroTitle, { color: colors.onPrimary }]}
            >
              {profileId
                ? `Đặt khám cho ${activeProfileName}`
                : 'Đặt khám với bác sĩ'}
            </Text>
            <Text style={[styles.bookingHeroMeta, { color: colors.onPrimary }]}>
              Tư vấn trực tuyến hoặc khám tại cơ sở
            </Text>
          </View>
          <Glyph name="arrowRight" color={colors.onPrimary} size={20} />
        </Pressable>
        {onOpenBookingHistory ? (
          <Pressable
            accessibilityRole="button"
            onPress={onOpenBookingHistory}
            style={styles.bookingHistory}
          >
            <Text style={[styles.retryText, { color: colors.primary }]}>
              Xem yêu cầu đã gửi
            </Text>
          </Pressable>
        ) : null}
      </View>

      <View style={styles.todaySection}>
        <Text
          accessibilityRole="header"
          style={[styles.sectionTitle, { color: colors.text }]}
        >
          Lịch chăm sóc
        </Text>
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
            <View accessibilityRole="tablist" style={styles.agendaDays}>
              {(['today', 'tomorrow'] as const).map(option => {
                const selected = option === day;
                const label = option === 'today' ? 'Hôm nay' : 'Ngày mai';
                const count =
                  option === 'today' ? todayTasks.length : tomorrowTasks.length;
                return (
                  <Pressable
                    key={option}
                    accessibilityRole="tab"
                    accessibilityLabel={`${label}, ${count} mục`}
                    accessibilityState={{ selected }}
                    onPress={() => {
                      if (selected) return;
                      setDay(option);
                      setShowAll(false);
                    }}
                    style={({ pressed }) => [
                      styles.agendaDay,
                      {
                        backgroundColor: selected
                          ? colors.primary
                          : colors.surface,
                        borderColor: selected ? colors.primary : colors.outline,
                      },
                      pressed && styles.pressed,
                    ]}
                  >
                    <Text
                      style={[
                        styles.agendaDayText,
                        { color: selected ? colors.onPrimary : colors.text },
                      ]}
                    >
                      {`${label} · ${count}`}
                    </Text>
                  </Pressable>
                );
              })}
            </View>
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
                style={[styles.agendaList, { backgroundColor: colors.surface }]}
              >
                {visibleTasks.map((task, index) => (
                  <TaskCard
                    key={`${day}-${task.type}-${task.referenceId ?? index}`}
                    colors={colors}
                    task={task}
                    onPress={taskAction(task)}
                    showDivider={index < visibleTasks.length - 1}
                  />
                ))}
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
                    <Text style={[styles.retryText, { color: colors.primary }]}>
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

      <Text
        accessibilityRole="header"
        style={[styles.sectionTitle, { color: colors.text }]}
      >
        Lối tắt sức khỏe
      </Text>
      <View style={styles.tileGrid}>
        <ShortcutTile
          colors={colors}
          domain="medication"
          icon="medicine"
          label="Lịch thuốc"
          onPress={onOpenMedicine}
        />
        <ShortcutTile
          colors={colors}
          domain="appointment"
          icon="calendar"
          label="Lịch hẹn"
          onPress={onOpenAppointment}
        />
        <ShortcutTile
          colors={colors}
          domain="vaccination"
          icon="vaccine"
          label="Tiêm chủng"
          onPress={onOpenVaccination}
        />
        {canSeeAiChatEntry(role) && onOpenAiChat ? (
          <ShortcutTile
            colors={colors}
            domain="ai"
            icon="messages"
            label="Hỏi đáp"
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
          { backgroundColor: colors.surface, borderColor: colors.surfaceMuted },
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
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={label}
      disabled={!onPress}
      onPress={onPress}
      style={({ pressed }) => [
        styles.tile,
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
  const details = [time, category, task.memberName].filter(Boolean).join(' · ');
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
    minHeight: 48,
    alignSelf: 'flex-start',
    justifyContent: 'center',
    paddingHorizontal: spacing.xs,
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
