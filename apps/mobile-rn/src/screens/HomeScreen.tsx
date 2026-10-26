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
import { getMyFamilies } from '../api/family';
import { ApiError } from '../api/http';
import {
  domainColors,
  type CareDomain,
  type MediCareColors,
} from '../theme/tokens';
import { Glyph } from '../ui/Glyph';
import { radius, spacing, typography, uiColors } from '../theme/tokens';

export function HomeScreen({
  colors,
  accessToken,
  profileId,
  activeFamilyId,
  displayName,
  profileName,
  onOpenFamily,
  onOpenNotifications,
  onOpenMedicine,
  onOpenAppointment,
  onOpenVaccination,
}: {
  colors: MediCareColors;
  accessToken: string;
  profileId?: number | null;
  activeFamilyId?: number | null;
  displayName: string;
  profileName?: string;
  onOpenFamily: () => void;
  onOpenNotifications: () => void;
  onOpenMedicine: () => void;
  onOpenAppointment: () => void;
  onOpenVaccination: () => void;
}) {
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
    setFamilyName('Đang tải gia đình');
    setFamilyMemberCount(null);
    let familyResolved = false;
    try {
      const families = await getMyFamilies(accessToken);
      const currentFamily =
        families.find(family => family.id === activeFamilyId) ?? families[0];
      if (generation !== requestGeneration.current) return;
      setFamilyName(currentFamily?.name ?? 'Chưa có gia đình');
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
        setFamilyName('Chưa xác định gia đình');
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

      <Pressable
        accessibilityRole="button"
        accessibilityLabel={`Xem gia đình ${familyName}`}
        onPress={onOpenFamily}
        style={({ pressed }) => [
          styles.familyButton,
          pressed && styles.pressed,
        ]}
      >
        <Glyph name="family" color={colors.primary} size={24} />
        <View style={styles.familyText}>
          <Text style={[styles.contextEyebrow, { color: colors.textMuted }]}>
            Gia đình đang xem
          </Text>
          <Text style={[styles.familyName, { color: colors.primary }]}>
            {familyName}
          </Text>
        </View>
        <Glyph name="arrowRight" color={colors.primary} size={18} />
      </Pressable>

      <Text style={[styles.greeting, { color: colors.text }]}>
        Xin chào, {displayName}!
      </Text>
      <Text style={[styles.greetingSubtitle, { color: colors.textSecondary }]}>
        Hy vọng gia đình mình có một ngày khỏe mạnh.
      </Text>
      <View
        accessibilityLabel={`Đang chăm sóc: ${activeProfileName}`}
        style={[styles.profileContext, { backgroundColor: colors.surface }]}
      >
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
            Đang chăm sóc
          </Text>
          <Text style={[styles.profileName, { color: colors.text }]}>
            {activeProfileName}
          </Text>
        </View>
      </View>

      <Text style={[styles.sectionTitle, { color: colors.text }]}>
        Theo dõi sức khỏe
      </Text>
      <View style={styles.cardRow}>
        <QuickCard
          colors={colors}
          domain="medication"
          icon="medicine"
          label="Lịch thuốc"
          onPress={onOpenMedicine}
        />
        <QuickCard
          colors={colors}
          domain="appointment"
          icon="calendar"
          label="Lịch hẹn"
          onPress={onOpenAppointment}
        />
        <QuickCard
          colors={colors}
          domain="vaccination"
          icon="vaccine"
          label="Tiêm chủng"
          onPress={onOpenVaccination}
        />
      </View>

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
  colors,
  domain,
  icon,
  label,
  onPress,
}: {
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
      style={({ pressed }) => [styles.quickCard, pressed && styles.pressed]}
    >
      <Glyph name={icon} color={domainColors[domain].primary} size={22} />
      <Text style={[styles.quickLabel, { color: colors.text }]}>{label}</Text>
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
      <Glyph name={icon} color={domainColors[domain].primary} size={20} />
      <View style={styles.taskBody}>
        <Text style={[styles.taskTitle, { color: colors.text }]}>
          {task.title}
        </Text>
        {task.memberName || (task.time && task.type !== 'VACCINATION') ? (
          <Text style={[styles.taskText, { color: colors.textSecondary }]}>
            {task.memberName}
            {task.memberName && task.time && task.type !== 'VACCINATION'
              ? ' · '
              : ''}
            {task.time && task.type !== 'VACCINATION'
              ? formatTime(task.time)
              : ''}
          </Text>
        ) : null}
      </View>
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
    gap: spacing.md,
  },
  header: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  brandLockup: { minHeight: 48, flexDirection: 'row', alignItems: 'center' },
  brandMark: { width: 30, height: 30, marginRight: spacing.xs },
  brandName: { ...typography.title, fontSize: 20, lineHeight: 27 },
  familyButton: {
    minHeight: 64,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
    flexShrink: 1,
  },
  familyText: { flexShrink: 1 },
  familyName: { ...typography.title, fontSize: 22, lineHeight: 29 },
  contextEyebrow: { ...typography.overline, letterSpacing: 0 },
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
  greetingSubtitle: { ...typography.bodySmall, marginTop: -spacing.xs },
  profileContext: {
    minHeight: 72,
    borderRadius: radius.md,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
    padding: spacing.sm,
  },
  profileAvatar: {
    width: 48,
    height: 48,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
  },
  profileInitials: { ...typography.label, fontSize: 16, lineHeight: 22 },
  profileText: { flex: 1 },
  profileLabel: { ...typography.bodySmall, lineHeight: 19 },
  profileName: { ...typography.title, fontSize: 18, lineHeight: 25 },
  sectionTitle: { ...typography.section, marginTop: spacing.xs },
  todaySection: { gap: spacing.xs },
  upcomingSection: { gap: spacing.xs },
  cardRow: {
    flexDirection: 'row',
    gap: spacing.xs,
  },
  quickCard: {
    flex: 1,
    minHeight: 56,
    paddingVertical: spacing.xs,
    paddingHorizontal: spacing.xxs,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: spacing.xxs,
  },
  quickLabel: {
    ...typography.label,
    flexShrink: 1,
  },
  statusCard: {
    borderRadius: radius.card,
    padding: spacing.lg,
    justifyContent: 'center',
    gap: spacing.xs,
  },
  statusEyebrow: { ...typography.label, letterSpacing: 0.5 },
  heroMuted: { opacity: 0.82 },
  statusTitle: {
    fontSize: 22,
    lineHeight: 30,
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
