import React, { useCallback, useEffect, useRef, useState } from 'react';
import {
  ActivityIndicator,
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
import type { CareDomain, MediCareColors } from '../theme/tokens';
import { Glyph } from '../ui/Glyph';
import { IconTile } from '../ui/IconTile';
import { radius, spacing, typography } from '../theme/tokens';

export function HomeScreen({
  colors,
  accessToken,
  profileId,
  activeFamilyId,
  displayName,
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
  onOpenFamily: () => void;
  onOpenNotifications: () => void;
  onOpenMedicine: () => void;
  onOpenAppointment: () => void;
  onOpenVaccination: () => void;
}) {
  const [dashboard, setDashboard] = useState<DashboardOverview | null>(null);
  const [familyName, setFamilyName] = useState('Gia đình');
  const [isLoading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const requestGeneration = useRef(0);

  const load = useCallback(async () => {
    const generation = ++requestGeneration.current;
    setLoading(true);
    setError(null);
    setDashboard(null);
    setFamilyName('Đang tải gia đình');
    try {
      const families = await getMyFamilies(accessToken);
      const currentFamily =
        families.find(family => family.id === activeFamilyId) ?? families[0];
      const overview = await getDashboardOverview(
        accessToken,
        profileId,
        currentFamily?.id,
      );
      if (generation !== requestGeneration.current) return;
      setDashboard(overview);
      setFamilyName(currentFamily?.name ?? 'Chưa có gia đình');
    } catch (requestError) {
      if (generation !== requestGeneration.current) return;
      setFamilyName('Chưa xác định gia đình');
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
  const medicationCount = todayTasks.filter(
    task => task.type === 'MEDICATION',
  ).length;
  const hasTasks = todayTasks.length > 0;
  const statusTitle = isLoading
    ? 'Đang cập nhật lịch hôm nay'
    : error
    ? 'Chưa tải được lịch chăm sóc'
    : hasTasks
    ? `${todayTasks.length} việc cần làm`
    : 'Chưa có việc cần làm';
  const statusDetail = isLoading
    ? 'Vui lòng đợi trong giây lát.'
    : error
    ? 'Thử tải lại để xem công việc cần theo dõi.'
    : hasTasks
    ? `${medicationCount} lịch thuốc trong danh sách hôm nay.`
    : 'Theo lịch chăm sóc đang có trong ứng dụng.';
  const unreadCount = dashboard?.unreadNotifications ?? 0;

  return (
    <ScrollView
      accessibilityLabel="Trang chủ"
      contentContainerStyle={styles.content}
      showsVerticalScrollIndicator={false}
      style={{ backgroundColor: colors.background }}
    >
      <View style={styles.header}>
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
            <Text
              style={[styles.familyName, { color: colors.primary }]}
              numberOfLines={1}
            >
              {familyName}
            </Text>
          </View>
          <Glyph name="arrowRight" color={colors.primary} size={18} />
        </Pressable>
        <View style={styles.headerActions}>
          <Pressable
            accessibilityRole="button"
            accessibilityLabel={
              unreadCount > 0
                ? `Thông báo, ${unreadCount} chưa đọc`
                : 'Thông báo'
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
                style={[
                  styles.unreadBadge,
                  { backgroundColor: colors.primary },
                ]}
              >
                <Text style={[styles.unreadText, { color: colors.onPrimary }]}>
                  {unreadCount > 99 ? '99+' : unreadCount}
                </Text>
              </View>
            ) : null}
          </Pressable>
        </View>
      </View>

      <Text style={[styles.greeting, { color: colors.text }]}>
        Xin chào, {displayName}
      </Text>
      <View
        style={[
          styles.profileContext,
          { backgroundColor: colors.surface, borderColor: colors.outline },
        ]}
      >
        <IconTile domain="brand" icon="profile" size="sm" />
        <View style={styles.profileText}>
          <Text style={[styles.contextEyebrow, { color: colors.textMuted }]}>
            Hồ sơ đang xem
          </Text>
          <Text
            style={[styles.profileName, { color: colors.text }]}
            numberOfLines={2}
          >
            {profileId ? displayName : 'Chưa có hồ sơ sức khỏe'}
          </Text>
        </View>
      </View>

      <View
        style={[styles.statusCard, { backgroundColor: colors.primarySoft }]}
      >
        <View>
          <Text style={[styles.statusEyebrow, { color: colors.primaryStrong }]}>
            Chăm sóc hôm nay
          </Text>
          <Text style={[styles.statusTitle, { color: colors.text }]}>
            {statusTitle}
          </Text>
          <Text style={[styles.statusDetail, { color: colors.textSecondary }]}>
            {statusDetail}
          </Text>
        </View>
      </View>

      {error || isLoading || hasTasks ? (
        <View style={styles.todaySection}>
          <Text style={[styles.sectionTitle, { color: colors.text }]}>
            Việc hôm nay
          </Text>
          {error ? (
            <View
              style={[styles.taskCard, { backgroundColor: colors.surface }]}
            >
              <Text style={[styles.taskText, { color: colors.error }]}>
                {error}
              </Text>
              <Pressable
                accessibilityLabel="Thử tải lại công việc hôm nay"
                accessibilityRole="button"
                onPress={load}
                style={styles.retryButton}
              >
                <Text style={[styles.retryText, { color: colors.primary }]}>
                  Thử lại
                </Text>
              </Pressable>
            </View>
          ) : isLoading ? (
            <ActivityIndicator color={colors.primary} style={styles.loader} />
          ) : (
            todayTasks
              .slice(0, 3)
              .map(task => (
                <TaskCard
                  key={`${task.type}-${task.referenceId ?? task.title}`}
                  colors={colors}
                  task={task}
                />
              ))
          )}
          {todayTasks.length > 3 ? (
            <Text style={[styles.moreTasks, { color: colors.textSecondary }]}>
              Còn {todayTasks.length - 3} việc khác. Xem theo từng mục bên dưới.
            </Text>
          ) : null}
        </View>
      ) : null}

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
    </ScrollView>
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
      style={({ pressed }) => [
        styles.quickCard,
        { backgroundColor: colors.surface },
        pressed && styles.pressed,
      ]}
    >
      <IconTile domain={domain} icon={icon} />
      <Text style={[styles.quickLabel, { color: colors.text }]}>{label}</Text>
    </Pressable>
  );
}

function TaskCard({
  colors,
  task,
}: {
  colors: MediCareColors;
  task: DashboardTask;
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
    <View style={[styles.taskCard, { backgroundColor: colors.surface }]}>
      <IconTile domain={domain} icon={icon} />
      <View style={styles.taskBody}>
        <Text style={[styles.taskTitle, { color: colors.text }]}>
          {task.title}
        </Text>
        <Text style={[styles.taskText, { color: colors.textSecondary }]}>
          {task.memberName || 'Gia đình'}
          {task.time ? ` · ${formatTime(task.time)}` : ''}
        </Text>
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
  familyButton: {
    minHeight: 48,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.xs,
    flexShrink: 1,
  },
  familyText: { flexShrink: 1 },
  familyName: { ...typography.label, fontSize: 16, lineHeight: 21 },
  contextEyebrow: { ...typography.overline, letterSpacing: 0 },
  headerActions: { flexDirection: 'row', alignItems: 'center', gap: 4 },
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
    ...typography.title,
    fontSize: 23,
    lineHeight: 31,
  },
  profileContext: {
    minHeight: 68,
    borderWidth: 1,
    borderRadius: radius.md,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
    padding: spacing.sm,
  },
  profileText: { flex: 1 },
  profileName: { ...typography.label, fontSize: 16, lineHeight: 22 },
  sectionTitle: { ...typography.section, marginTop: spacing.xs },
  todaySection: { gap: spacing.sm },
  cardRow: {
    flexDirection: 'row',
    gap: spacing.sm,
  },
  quickCard: {
    flex: 1,
    minHeight: 104,
    borderRadius: radius.md,
    padding: spacing.xs,
    alignItems: 'center',
    justifyContent: 'center',
    gap: spacing.xs,
  },
  quickLabel: {
    ...typography.label,
    textAlign: 'center',
  },
  statusCard: {
    minHeight: 124,
    borderRadius: radius.card,
    padding: spacing.md,
    justifyContent: 'center',
  },
  statusEyebrow: {
    ...typography.label,
  },
  statusTitle: {
    fontSize: 20,
    lineHeight: 27,
    fontWeight: '700',
    marginTop: spacing.xs,
  },
  statusDetail: { ...typography.bodySmall, marginTop: spacing.xs },
  taskCard: {
    minHeight: 82,
    borderRadius: radius.md,
    flexDirection: 'row',
    alignItems: 'center',
    padding: spacing.md,
    gap: spacing.md,
  },
  taskText: {
    ...typography.bodySmall,
    flex: 1,
  },
  taskBody: { flex: 1 },
  taskTitle: { ...typography.label, fontSize: 16, lineHeight: 23 },
  retryText: typography.label,
  retryButton: { minHeight: 48, justifyContent: 'center' },
  loader: { marginVertical: spacing.lg },
  moreTasks: typography.bodySmall,
  pressed: {
    opacity: 0.78,
  },
});
