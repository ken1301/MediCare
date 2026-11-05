import React, { useCallback, useEffect, useState } from 'react';
import {
  ActivityIndicator,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  useWindowDimensions,
  View,
} from 'react-native';
import type { AuthSession } from '../api/auth';
import {
  getAdminDashboardStats,
  type AdminDashboardStats,
} from '../api/adminDashboard';
import { getAdminReports } from '../api/adminModeration';
import { getPendingDoctorVerifications } from '../api/doctorVerification';
import { logoutStoredSession } from '../auth/sessionManager';
import { Glyph } from '../ui/Glyph';
import {
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';

export function AdminLandingScreen({
  colors,
  session,
  onLoggedOut,
  onOpenModeration,
  onOpenEkyc,
  onOpenGroups,
  onOpenUsers,
}: {
  colors: MediCareColors;
  session: AuthSession;
  onLoggedOut: () => void;
  onOpenModeration: () => void;
  onOpenEkyc: () => void;
  onOpenGroups: () => void;
  onOpenUsers: () => void;
}) {
  const { width, fontScale } = useWindowDimensions();
  const compact = width < 350 || fontScale >= 1.8;
  const [isLoggingOut, setLoggingOut] = useState(false);
  const [pendingVerifications, setPendingVerifications] = useState<
    number | null
  >(null);
  const [pendingReports, setPendingReports] = useState<number | null>(null);
  const [dashboardStats, setDashboardStats] =
    useState<AdminDashboardStats | null>(null);
  const [statsError, setStatsError] = useState(false);
  const [isLoadingQueues, setLoadingQueues] = useState(true);
  const [queueError, setQueueError] = useState(false);
  const [lastUpdatedAt, setLastUpdatedAt] = useState<Date | null>(null);

  const loadQueues = useCallback(async () => {
    setLoadingQueues(true);
    const [verificationResult, reportsResult, statsResult] =
      await Promise.allSettled([
        getPendingDoctorVerifications(session.accessToken, 0, 1),
        getAdminReports(session.accessToken, 'PENDING', 0, 1),
        getAdminDashboardStats(session.accessToken),
      ]);

    setPendingVerifications(
      verificationResult.status === 'fulfilled'
        ? verificationResult.value.totalElements
        : null,
    );
    setPendingReports(
      reportsResult.status === 'fulfilled'
        ? reportsResult.value.totalElements
        : null,
    );
    setDashboardStats(
      statsResult.status === 'fulfilled' ? statsResult.value : null,
    );
    setStatsError(statsResult.status === 'rejected');

    const hasError =
      verificationResult.status === 'rejected' ||
      reportsResult.status === 'rejected';
    setQueueError(hasError);
    if (!hasError) setLastUpdatedAt(new Date());
    setLoadingQueues(false);
  }, [session.accessToken]);

  useEffect(() => {
    loadQueues();
  }, [loadQueues]);

  async function handleLogout() {
    setLoggingOut(true);
    try {
      await logoutStoredSession();
    } catch {
      // logoutStoredSession always clears local credentials in its finally block.
    } finally {
      setLoggingOut(false);
      onLoggedOut();
    }
  }

  return (
    <ScrollView
      contentContainerStyle={styles.container}
      style={{ backgroundColor: colors.background }}
    >
      <View style={styles.content}>
        <Text style={[styles.title, { color: colors.text }]}>
          {compact ? 'Quản trị' : 'Khu vực quản trị'}
        </Text>
        {!compact ? (
          <Text style={[styles.description, { color: colors.textSecondary }]}>
            Xin chào {session.user.fullName || session.user.email}.
          </Text>
        ) : null}

        {dashboardStats ? (
          <View style={styles.statsSection}>
            <Text style={[styles.sectionTitle, { color: colors.text }]}>
              Tổng quan
            </Text>
            <View style={styles.statsRow}>
              <View
                style={[
                  styles.statCard,
                  {
                    backgroundColor: colors.surface,
                    borderColor: colors.surfaceMuted,
                  },
                ]}
              >
                <Text
                  style={[styles.statValue, { color: colors.primaryStrong }]}
                >
                  {dashboardStats.totalUsers.toLocaleString('vi-VN')}
                </Text>
                <Text
                  style={[styles.statLabel, { color: colors.textSecondary }]}
                >
                  Người dùng
                </Text>
              </View>
              <View
                style={[
                  styles.statCard,
                  {
                    backgroundColor: colors.surface,
                    borderColor: colors.surfaceMuted,
                  },
                ]}
              >
                <Text
                  style={[styles.statValue, { color: colors.primaryStrong }]}
                >
                  {dashboardStats.totalDoctors.toLocaleString('vi-VN')}
                </Text>
                <Text
                  style={[styles.statLabel, { color: colors.textSecondary }]}
                >
                  Bác sĩ
                </Text>
              </View>
            </View>
            {dashboardStats.trend?.length ? (
              <View
                style={[
                  styles.trendCard,
                  {
                    backgroundColor: colors.surface,
                    borderColor: colors.surfaceMuted,
                  },
                ]}
              >
                <Text style={[styles.trendTitle, { color: colors.text }]}>
                  Người dùng mới gần đây
                </Text>
                <View style={styles.trendRow}>
                  {dashboardStats.trend.map((value, index) => {
                    const maximum = Math.max(1, ...dashboardStats.trend);
                    return (
                      <View
                        key={index}
                        accessibilityLabel={`Ngày ${
                          index + 1
                        }: ${value} người dùng mới`}
                        style={[
                          styles.trendBar,
                          {
                            height: 12 + Math.round((value / maximum) * 68),
                            backgroundColor: colors.primary,
                          },
                        ]}
                      />
                    );
                  })}
                </View>
              </View>
            ) : null}
          </View>
        ) : null}
        {statsError ? (
          <Text
            accessibilityRole="alert"
            style={[styles.queueError, { color: colors.error }]}
          >
            Không thể tải tổng quan. Hãy thử làm mới.
          </Text>
        ) : null}

        <View style={styles.queueSection}>
          <View style={styles.queueHeading}>
            <Text style={[styles.sectionTitle, { color: colors.text }]}>
              {compact ? 'Cần xử lý' : 'Hàng chờ cần xử lý'}
            </Text>
            <Pressable
              accessibilityRole="button"
              accessibilityLabel="Làm mới hàng chờ"
              accessibilityState={{ disabled: isLoadingQueues }}
              disabled={isLoadingQueues}
              onPress={loadQueues}
              style={({ pressed }) => [
                styles.refreshButton,
                compact && styles.refreshButtonCompact,
                pressed && styles.pressed,
                isLoadingQueues && styles.disabled,
              ]}
            >
              {isLoadingQueues ? (
                <ActivityIndicator color={colors.primary} size="small" />
              ) : (
                <Text style={[styles.refreshText, { color: colors.primary }]}>
                  {compact ? '↻' : 'Làm mới'}
                </Text>
              )}
            </Pressable>
          </View>
          <Text style={[styles.updatedAt, { color: colors.textSecondary }]}>
            {lastUpdatedAt
              ? `${
                  compact ? 'Cập nhật' : 'Cập nhật gần nhất'
                } · ${lastUpdatedAt.toLocaleTimeString('vi-VN', {
                  hour: '2-digit',
                  minute: '2-digit',
                })}`
              : isLoadingQueues
              ? 'Đang tải hàng chờ…'
              : 'Chưa có lần cập nhật thành công'}
          </Text>
          {queueError ? (
            <Text
              accessibilityRole="alert"
              style={[styles.queueError, { color: colors.error }]}
            >
              Không thể tải đầy đủ hàng chờ. Hãy thử làm mới.
            </Text>
          ) : null}
          <QueueAction
            colors={colors}
            title={compact ? 'Hồ sơ bác sĩ' : 'Duyệt hồ sơ bác sĩ'}
            description="Hồ sơ đang chờ duyệt"
            compact={compact}
            count={pendingVerifications}
            unitLabel="hồ sơ"
            isLoading={isLoadingQueues}
            onPress={onOpenEkyc}
          />
          <QueueAction
            colors={colors}
            title={compact ? 'Báo cáo' : 'Kiểm duyệt báo cáo'}
            description="Báo cáo đang chờ xem xét"
            compact={compact}
            count={pendingReports}
            unitLabel="báo cáo"
            isLoading={isLoadingQueues}
            onPress={onOpenModeration}
          />
          <Pressable
            accessibilityRole="button"
            accessibilityLabel="Mở quản lý hội nhóm"
            onPress={onOpenGroups}
            style={({ pressed }) => [
              styles.queueCard,
              styles.queueLinkCard,
              {
                backgroundColor: colors.surface,
                borderColor: colors.surfaceMuted,
              },
              pressed && styles.pressed,
            ]}
          >
            <View style={styles.queueLinkCopy}>
              <Text style={[styles.queueTitle, { color: colors.text }]}>
                Quản lý hội nhóm
              </Text>
              <Text
                style={[
                  styles.queueDescription,
                  { color: colors.textSecondary },
                ]}
              >
                Duyệt yêu cầu và điều hành nhóm
              </Text>
            </View>
            <Glyph name="arrowRight" color={colors.primary} size={20} />
          </Pressable>
          <Pressable
            accessibilityRole="button"
            accessibilityLabel="Mở quản lý người dùng"
            onPress={onOpenUsers}
            style={({ pressed }) => [
              styles.queueCard,
              styles.queueLinkCard,
              {
                backgroundColor: colors.surface,
                borderColor: colors.surfaceMuted,
              },
              pressed && styles.pressed,
            ]}
          >
            <View style={styles.queueLinkCopy}>
              <Text style={[styles.queueTitle, { color: colors.text }]}>
                Quản lý người dùng
              </Text>
              <Text
                style={[
                  styles.queueDescription,
                  { color: colors.textSecondary },
                ]}
              >
                Tìm kiếm, phân quyền và xem lịch sử thay đổi
              </Text>
            </View>
            <Glyph name="arrowRight" color={colors.primary} size={20} />
          </Pressable>
        </View>

        <Pressable
          accessibilityRole="button"
          accessibilityLabel="Đăng xuất"
          disabled={isLoggingOut}
          onPress={handleLogout}
          style={({ pressed }) => [
            styles.logoutButton,
            { borderColor: colors.error },
            pressed && styles.pressed,
            isLoggingOut && styles.disabled,
          ]}
        >
          {isLoggingOut ? (
            <ActivityIndicator color={colors.error} />
          ) : (
            <Glyph name="logout" color={colors.error} size={22} />
          )}
          <Text style={[styles.logoutText, { color: colors.error }]}>
            {isLoggingOut ? 'Đang đăng xuất…' : 'Đăng xuất'}
          </Text>
        </Pressable>
      </View>
    </ScrollView>
  );
}

function QueueAction({
  colors,
  title,
  description,
  compact,
  count,
  unitLabel,
  isLoading,
  onPress,
}: {
  colors: MediCareColors;
  title: string;
  description: string;
  compact: boolean;
  count: number | null;
  unitLabel: string;
  isLoading: boolean;
  onPress: () => void;
}) {
  const countText =
    count === null
      ? isLoading
        ? 'Đang tải số lượng'
        : 'Không tải được số lượng'
      : `${count} ${unitLabel} đang chờ`;
  const displayedCount =
    count === null ? (isLoading ? '…' : '—') : count.toLocaleString('vi-VN');

  return (
    <Pressable
      accessibilityRole="button"
      accessibilityLabel={`${title}. ${countText}. Mở hàng chờ.`}
      onPress={onPress}
      style={({ pressed }) => [
        styles.queueCard,
        compact && styles.queueCardCompact,
        {
          backgroundColor: colors.surface,
          borderColor: colors.surfaceMuted,
        },
        pressed && styles.pressed,
      ]}
    >
      <Text style={[styles.queueTitle, { color: colors.text }]}>{title}</Text>
      {!compact ? (
        <Text
          style={[styles.queueDescription, { color: colors.textSecondary }]}
        >
          {description}
        </Text>
      ) : null}
      <View style={styles.queueCountRow}>
        <Text style={[styles.queueCount, { color: colors.primary }]}>
          {displayedCount}
        </Text>
        <Text style={[styles.queueCountLabel, { color: colors.textSecondary }]}>
          {unitLabel} đang chờ
        </Text>
        <Glyph name="arrowRight" color={colors.primary} size={20} />
      </View>
    </Pressable>
  );
}

const styles = StyleSheet.create({
  container: {
    flexGrow: 1,
    padding: spacing.xl,
    paddingTop: spacing.lg,
  },
  content: { maxWidth: 480, width: '100%', alignSelf: 'center' },
  title: {
    ...typography.title,
    fontSize: 22,
    lineHeight: 30,
  },
  description: {
    ...typography.body,
    marginTop: spacing.xxs,
  },
  statsSection: { gap: spacing.sm, marginTop: spacing.lg },
  statsRow: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.sm },
  statCard: {
    flexGrow: 1,
    minWidth: 120,
    borderWidth: 1,
    borderRadius: radius.md,
    padding: spacing.md,
  },
  statValue: { ...typography.title, fontSize: 26, lineHeight: 34 },
  statLabel: typography.bodySmall,
  trendCard: {
    borderWidth: 1,
    borderRadius: radius.md,
    padding: spacing.md,
    gap: spacing.sm,
  },
  trendTitle: typography.label,
  trendRow: {
    height: 80,
    flexDirection: 'row',
    alignItems: 'flex-end',
    gap: spacing.xs,
  },
  trendBar: {
    flex: 1,
    minWidth: 8,
    borderTopLeftRadius: radius.sm,
    borderTopRightRadius: radius.sm,
  },
  sectionTitle: {
    ...typography.section,
    flex: 1,
  },
  queueSection: { marginTop: spacing.xl },
  queueHeading: {
    flexDirection: 'row',
    alignItems: 'center',
    flexWrap: 'wrap',
    gap: spacing.xs,
  },
  refreshButton: {
    minHeight: 48,
    minWidth: 72,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: spacing.sm,
  },
  refreshButtonCompact: { minWidth: 48, paddingHorizontal: 0 },
  refreshText: typography.label,
  updatedAt: { ...typography.bodySmall, marginBottom: spacing.sm },
  queueError: { ...typography.bodySmall, marginBottom: spacing.sm },
  queueCard: {
    minHeight: 104,
    borderRadius: radius.md,
    borderWidth: StyleSheet.hairlineWidth,
    padding: spacing.md,
    marginBottom: spacing.sm,
  },
  queueCardCompact: { minHeight: 88, padding: spacing.sm },
  queueLinkCard: {
    minHeight: 92,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  queueLinkCopy: { flex: 1 },
  queueTitle: typography.title,
  queueDescription: { ...typography.bodySmall, marginTop: spacing.xxs },
  queueCountRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.xs,
    marginTop: spacing.xs,
  },
  queueCount: { ...typography.title, fontSize: 20, lineHeight: 26 },
  queueCountLabel: { ...typography.bodySmall, flex: 1 },
  disabled: { opacity: 0.6 },
  logoutButton: {
    minHeight: 52,
    borderRadius: radius.pill,
    borderWidth: 1,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: spacing.sm,
    marginTop: spacing.lg,
    paddingHorizontal: spacing.xl,
    paddingVertical: spacing.xs,
  },
  logoutText: { ...typography.label, fontSize: 16, lineHeight: 23 },
  pressed: { opacity: 0.78 },
});
