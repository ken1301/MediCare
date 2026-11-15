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
import { IconTile } from '../ui/IconTile';
import { radius, spacing, typography, uiColors } from '../theme/tokens';
import { canSeeAiChatEntry } from '../navigation/guards';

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
  onOpenAiChat,
}: HomeScreenProps) {
  const { width, fontScale } = useWindowDimensions();
  const compactLayout = width < 390 || fontScale >= 1.3;
  const [dashboard, setDashboard] = useState<DashboardOverview | null>(null);
  const [familyName, setFamilyName] = useState('Gia đình');
  const [familyMemberCount, setFamilyMemberCount] = useState<number | null>(
    null,
  );
  const [isLoading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const requestGeneration = useRef(0);

  const load = useCallback(async () => {
    const generation = ++requestGeneration.current;
    setLoading(true);
    setError(null);
    setDashboard(null);
    setFamilyName('Đang tải phạm vi');
    setFamilyMemberCount(null);
    let familyResolved = false;
    try {
      const families = await getMyFamilies(accessToken);
      const currentFamily = activeFamilyId
        ? families.find(family => family.id === activeFamilyId)
        : undefined;
      if (generation !== requestGeneration.current) return;
      setFamilyName(
        currentFamily?.name ??
          (families.length ? 'Hồ sơ cá nhân' : 'Chưa có gia đình'),
      );
      setFamilyMemberCount(currentFamily?.memberCount ?? null);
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
  const medicationCount = todayTasks.filter(
    task => task.type === 'MEDICATION',
  ).length;
  const appointmentCount = todayTasks.filter(
    task => task.type === 'APPOINTMENT',
  ).length;
  const vaccinationCount = todayTasks.filter(
    task => task.type === 'VACCINATION',
  ).length;
  const hasTasks = todayTasks.length > 0;
  const taskSummary = [
    medicationCount ? `${medicationCount} lịch thuốc` : null,
    appointmentCount ? `${appointmentCount} lịch hẹn` : null,
    vaccinationCount ? `${vaccinationCount} mũi tiêm` : null,
  ]
    .filter(Boolean)
    .join(' · ');
  const statusTitle = isLoading
    ? 'Đang cập nhật lịch hôm nay'
    : error
    ? 'Chưa tải được lịch hôm nay'
    : hasTasks
    ? `${todayTasks.length} việc cần làm`
    : 'Chưa có lịch chăm sóc hôm nay';
  const statusDetail = isLoading
    ? 'Vui lòng đợi trong giây lát.'
    : error
    ? error
    : hasTasks
    ? taskSummary || 'Xem các mục cần theo dõi bên dưới.'
    : 'Theo lịch chăm sóc hiện có.';
  const unreadCount = dashboard?.unreadNotifications ?? 0;
  const activeProfileName = profileId
    ? profileName || displayName
    : 'Chưa có hồ sơ sức khỏe';

  return (
    <ScrollView
      accessibilityLabel="Trang chủ"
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
          accessibilityLabel={
            unreadCount > 0 ? `Thông báo, ${unreadCount} chưa đọc` : 'Thông báo'
          }
          onPress={onOpenNotifications}
          style={({ pressed }) => [
            styles.iconButton,
            pressed && styles.pressed,
          ]}
        >
          <Glyph name="bell" color={colors.textSecondary} size={26} />
          {unreadCount > 0 ? (
            <View
              style={[styles.unreadBadge, { backgroundColor: colors.primary }]}
            >
              <Text style={[styles.unreadText, { color: colors.onPrimary }]}>
                {unreadCount > 99 ? '99+' : unreadCount}
              </Text>
            </View>
          ) : null}
        </Pressable>
      </View>

      <View style={styles.intro}>
        <Text style={[styles.greeting, { color: colors.text }]}>Hôm nay</Text>
        <Text
          style={[styles.greetingSubtitle, { color: colors.textSecondary }]}
        >
          Lịch và hồ sơ sức khỏe của cả nhà.
        </Text>
      </View>

      <Pressable
        accessibilityRole="button"
        accessibilityLabel={
          activeFamilyId ? `Xem gia đình ${familyName}` : 'Chọn gia đình'
        }
        accessibilityHint={`Đang chăm sóc ${activeProfileName}`}
        onPress={onOpenFamily}
        style={({ pressed }) => [
          styles.familyContext,
          {
            backgroundColor: colors.surface,
            borderColor: colors.surfaceMuted,
            borderLeftColor: colors.primary,
          },
          pressed && styles.pressed,
        ]}
      >
        <View style={styles.familyHeader}>
          <IconTile domain="brand" icon="family" size="sm" />
          <View style={styles.familyText}>
            <Text style={[styles.contextEyebrow, { color: colors.textMuted }]}>
              {activeFamilyId
                ? compactLayout
                  ? 'GIA ĐÌNH'
                  : 'GIA ĐÌNH ĐANG XEM'
                : 'PHẠM VI ĐANG XEM'}
            </Text>
            <Text
              numberOfLines={compactLayout ? undefined : 1}
              style={[styles.familyName, { color: colors.text }]}
            >
              {familyName}
            </Text>
            {compactLayout && familyMemberCount !== null ? (
              <Text style={[styles.memberCountText, { color: colors.primary }]}>
                {familyMemberCount} thành viên
              </Text>
            ) : null}
            {!activeFamilyId && familyName === 'Hồ sơ cá nhân' ? (
              <Text style={[styles.memberCountText, { color: colors.primary }]}>
                Chọn gia đình
              </Text>
            ) : null}
          </View>
          {!compactLayout && familyMemberCount !== null ? (
            <View
              style={[
                styles.memberCount,
                { backgroundColor: colors.primarySoft },
              ]}
            >
              <Text style={[styles.memberCountText, { color: colors.primary }]}>
                {familyMemberCount} thành viên
              </Text>
            </View>
          ) : null}
          <Glyph name="arrowRight" color={colors.primary} size={18} />
        </View>
        <View
          style={[
            styles.contextDivider,
            { backgroundColor: colors.surfaceMuted },
          ]}
        />
        <View style={styles.careRecipient}>
          <View
            style={[
              styles.profileAvatar,
              { backgroundColor: colors.primarySoft },
            ]}
          >
            <Text style={[styles.profileInitials, { color: colors.primary }]}>
              {profileId ? initialsOf(activeProfileName) : '?'}
            </Text>
          </View>
          <View style={styles.profileText}>
            <Text style={[styles.profileLabel, { color: colors.textMuted }]}>
              {compactLayout ? 'CHĂM SÓC' : 'ĐANG CHĂM SÓC'}
            </Text>
            <Text
              numberOfLines={2}
              style={[styles.profileName, { color: colors.text }]}
            >
              {activeProfileName}
            </Text>
          </View>
        </View>
      </Pressable>

      <Text style={[styles.sectionTitle, { color: colors.text }]}>
        Lối tắt sức khỏe
      </Text>
      <View style={[styles.cardRow, compactLayout && styles.cardRowCompact]}>
        <QuickCard
          compact={compactLayout}
          colors={colors}
          domain="medication"
          icon="medicine"
          label="Lịch thuốc"
          onPress={onOpenMedicine}
        />
        <QuickCard
          compact={compactLayout}
          colors={colors}
          domain="appointment"
          icon="calendar"
          label="Lịch hẹn"
          onPress={onOpenAppointment}
        />
        <QuickCard
          compact={compactLayout}
          colors={colors}
          domain="vaccination"
          icon="vaccine"
          label="Tiêm chủng"
          onPress={onOpenVaccination}
        />
      </View>

      {canSeeAiChatEntry(role) ? (
        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Trợ lý sức khỏe, xem câu hỏi thường gặp"
          accessibilityHint="Mở thông tin hỏi đáp. Câu hỏi chỉ được gửi khi tính năng được bật và có quyền phù hợp."
          onPress={() => onOpenAiChat?.()}
          style={({ pressed }) => [
            styles.aiChatEntry,
            {
              backgroundColor: colors.surface,
              borderColor: colors.surfaceMuted,
            },
            pressed && styles.pressed,
          ]}
        >
          <View
            style={[
              styles.aiChatIcon,
              { backgroundColor: domainColors.ai.surface },
            ]}
          >
            <Glyph
              name="heartOutline"
              color={domainColors.ai.primary}
              size={22}
            />
          </View>
          <View style={styles.aiChatCopy}>
            <Text style={[styles.aiChatTitle, { color: colors.text }]}>
              Trợ lý sức khỏe
            </Text>
            <Text
              style={[styles.aiChatSubtitle, { color: colors.textSecondary }]}
            >
              Câu hỏi thường gặp · AI chỉ dùng khi được bật
            </Text>
          </View>
          <Glyph name="arrowRight" color={colors.primary} size={20} />
        </Pressable>
      ) : null}

      {!isLoading && !error && !hasTasks ? (
        <Pressable
          accessibilityLabel="Hôm nay chưa có lịch, mở lịch hẹn"
          accessibilityRole="button"
          onPress={onOpenAppointment}
          style={({ pressed }) => [
            styles.emptySchedule,
            {
              backgroundColor: colors.surface,
              borderColor: domainColors.appointment.surface,
              borderLeftColor: domainColors.appointment.primary,
            },
            pressed && styles.pressed,
          ]}
        >
          <Glyph
            name="calendar"
            color={domainColors.appointment.primary}
            size={24}
          />
          <View style={styles.emptyScheduleText}>
            <Text style={[styles.emptyScheduleTitle, { color: colors.text }]}>
              Hôm nay chưa có lịch
            </Text>
            <Text
              style={[styles.statusDetail, { color: colors.textSecondary }]}
            >
              Tạo lịch hẹn để bắt đầu theo dõi.
            </Text>
          </View>
          <Glyph
            name="arrowRight"
            color={domainColors.appointment.primary}
            size={20}
          />
        </Pressable>
      ) : (
        <View style={[styles.statusCard, { backgroundColor: colors.primary }]}>
          <Text
            style={[
              styles.statusEyebrow,
              styles.heroMuted,
              { color: colors.onPrimary },
            ]}
          >
            CHĂM SÓC HÔM NAY
          </Text>
          <Text style={[styles.statusTitle, { color: colors.onPrimary }]}>
            {statusTitle}
          </Text>
          <Text
            style={[
              styles.statusDetail,
              styles.heroMuted,
              { color: colors.onPrimary },
            ]}
          >
            {statusDetail}
          </Text>
          {isLoading ? (
            <ActivityIndicator
              color={colors.onPrimary}
              style={styles.heroLoader}
            />
          ) : error ? (
            <Pressable
              accessibilityLabel="Thử tải lại lịch hôm nay"
              accessibilityRole="button"
              onPress={load}
              style={({ pressed }) => [
                styles.heroRetry,
                { borderColor: colors.onPrimary },
                pressed && styles.pressed,
              ]}
            >
              <Text style={[styles.retryText, { color: colors.onPrimary }]}>
                Thử lại
              </Text>
            </Pressable>
          ) : (
            <View style={styles.heroMetrics}>
              {familyMemberCount !== null ? (
                <HeroMetric
                  colors={colors}
                  label="Thành viên"
                  value={String(familyMemberCount)}
                />
              ) : null}
              <HeroMetric
                colors={colors}
                label="Lịch hôm nay"
                value={String(todayTasks.length)}
              />
            </View>
          )}
        </View>
      )}

      {hasTasks && !error && !isLoading ? (
        <View style={styles.todaySection}>
          <Text style={[styles.sectionTitle, { color: colors.text }]}>
            Lịch chăm sóc
          </Text>
          {todayTasks.slice(0, 3).map((task, index, visibleTasks) => (
            <TaskCard
              key={`${task.type}-${task.referenceId ?? task.title}`}
              colors={colors}
              task={task}
              showDivider={index < visibleTasks.length - 1}
            />
          ))}
          {todayTasks.length > 3 ? (
            <Text style={[styles.moreTasks, { color: colors.textSecondary }]}>
              Còn {todayTasks.length - 3} việc khác. Xem theo từng mục bên dưới.
            </Text>
          ) : null}
        </View>
      ) : null}

      {tomorrowTasks.length > 0 ? (
        <View style={styles.upcomingSection}>
          <Text style={[styles.sectionTitle, { color: colors.text }]}>
            Ngày mai
          </Text>
          {tomorrowTasks.slice(0, 2).map((task, index, visibleTasks) => (
            <TaskCard
              key={`tomorrow-${task.type}-${task.referenceId ?? task.title}`}
              colors={colors}
              task={task}
              showDivider={index < visibleTasks.length - 1}
            />
          ))}
          {tomorrowTasks.length > 2 ? (
            <Text style={[styles.moreTasks, { color: colors.textSecondary }]}>
              Còn {tomorrowTasks.length - 2} việc khác trong lịch ngày mai.
            </Text>
          ) : null}
        </View>
      ) : null}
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

function HeroMetric({
  colors,
  label,
  value,
}: {
  colors: MediCareColors;
  label: string;
  value: string;
}) {
  return (
    <View style={styles.heroMetric}>
      <Text style={[styles.heroMetricValue, { color: colors.onPrimary }]}>
        {value}
      </Text>
      <Text
        style={[
          styles.heroMetricLabel,
          styles.heroMuted,
          { color: colors.onPrimary },
        ]}
      >
        {label}
      </Text>
    </View>
  );
}

function initialsOf(name: string) {
  const words = name.trim().split(/\s+/).filter(Boolean);
  if (words.length === 0) return '?';
  if (words.length === 1)
    return words[0].slice(0, 2).toLocaleUpperCase('vi-VN');
  return `${words[0][0]}${words[words.length - 1][0]}`.toLocaleUpperCase(
    'vi-VN',
  );
}

function QuickCard({
  compact,
  colors,
  domain,
  icon,
  label,
  onPress,
}: {
  compact: boolean;
  colors: MediCareColors;
  domain: CareDomain;
  icon: Parameters<typeof Glyph>[0]['name'];
  label: string;
  onPress?: () => void;
}) {
  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={label}
      onPress={onPress}
      style={({ pressed }) => [
        styles.quickCard,
        compact && styles.quickCardCompact,
        { backgroundColor: colors.surface, borderColor: colors.surfaceMuted },
        pressed && styles.pressed,
      ]}
    >
      <View
        style={[
          styles.quickIcon,
          { backgroundColor: domainColors[domain].surface },
        ]}
      >
        <Glyph name={icon} color={domainColors[domain].primary} size={22} />
      </View>
      <Text
        style={[
          styles.quickLabel,
          compact && styles.quickLabelCompact,
          { color: colors.text },
        ]}
      >
        {label}
      </Text>
      {compact ? (
        <Glyph
          name="arrowRight"
          color={domainColors[domain].primary}
          size={18}
        />
      ) : null}
    </Pressable>
  );
}

function TaskCard({
  colors,
  task,
  showDivider,
}: {
  colors: MediCareColors;
  task: DashboardTask;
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
  return (
    <View
      style={[
        styles.taskCard,
        showDivider && {
          borderBottomColor: colors.surfaceMuted,
          borderBottomWidth: StyleSheet.hairlineWidth,
        },
      ]}
    >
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
        {task.memberName ? (
          <Text style={[styles.taskText, { color: colors.textSecondary }]}>
            {task.memberName}
          </Text>
        ) : null}
      </View>
      {task.time && task.type !== 'VACCINATION' ? (
        <Text
          style={[styles.taskTime, { color: domainColors[domain].primary }]}
        >
          {formatTime(task.time)}
        </Text>
      ) : null}
    </View>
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
    minHeight: 40,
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
  upcomingSection: { gap: spacing.xs },
  cardRow: {
    flexDirection: 'row',
    gap: spacing.sm,
  },
  cardRowCompact: { flexDirection: 'column' },
  aiChatEntry: {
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
  aiChatCopy: { flex: 1, gap: spacing.xxs },
  aiChatTitle: { ...typography.label },
  aiChatSubtitle: { ...typography.bodySmall, fontSize: 13, lineHeight: 19 },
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
  emptySchedule: {
    minHeight: 64,
    borderRadius: radius.sm,
    borderWidth: StyleSheet.hairlineWidth,
    borderLeftWidth: 4,
    paddingHorizontal: spacing.sm,
    paddingVertical: spacing.xs,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  emptyScheduleText: { flex: 1, gap: spacing.xxs },
  emptyScheduleTitle: typography.label,
  statusEyebrow: { ...typography.label, letterSpacing: 0.5 },
  heroMuted: { opacity: 0.82 },
  statusTitle: {
    fontSize: 20,
    lineHeight: 28,
    fontWeight: '700',
  },
  statusDetail: typography.bodySmall,
  heroMetrics: { flexDirection: 'row', gap: spacing.sm, marginTop: spacing.sm },
  heroMetric: {
    flex: 1,
    minHeight: 64,
    borderRadius: radius.sm,
    borderWidth: 1,
    borderColor: uiColors.heroOverlayBorder,
    backgroundColor: uiColors.heroOverlay,
    padding: spacing.sm,
    justifyContent: 'center',
  },
  heroMetricValue: { ...typography.title, fontSize: 20, lineHeight: 27 },
  heroMetricLabel: { ...typography.overline, letterSpacing: 0 },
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
  taskTime: { ...typography.label, fontVariant: ['tabular-nums'] },
  taskText: {
    ...typography.bodySmall,
    flex: 1,
  },
  taskBody: { flex: 1 },
  taskTitle: { ...typography.label, fontSize: 16, lineHeight: 23 },
  retryText: typography.label,
  moreTasks: typography.bodySmall,
  pressed: {
    opacity: 0.78,
  },
});
