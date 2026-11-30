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
import { Circle, Line, Path, Svg } from 'react-native-svg';
import type { AuthSession } from '../api/auth';
import {
  getAdminDashboardStats,
  type AdminDashboardStats,
} from '../api/adminDashboard';
import { getAdminReports } from '../api/adminModeration';
import { getAdminGroupRequests } from '../api/adminGroups';
import { getPendingDoctorVerifications } from '../api/doctorVerification';
import { logoutStoredSession } from '../auth/sessionManager';
import {
  domainColors,
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';
import { Glyph } from '../ui/Glyph';
import { AdminHeader } from '../ui/AdminHeader';

type IconName = 'family' | 'shield' | 'flag' | 'chart' | 'community';

function pendingCountLabel(count: number | null) {
  if (count === null) return '—';
  return count > 999 ? '999+' : count.toLocaleString('vi-VN');
}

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
  const compact = width < 350 || fontScale >= 1.3;
  const [isLoggingOut, setLoggingOut] = useState(false);
  const [pendingVerifications, setPendingVerifications] = useState<
    number | null
  >(null);
  const [pendingReports, setPendingReports] = useState<number | null>(null);
  const [pendingGroups, setPendingGroups] = useState<number | null>(null);
  const [dashboardStats, setDashboardStats] =
    useState<AdminDashboardStats | null>(null);
  const [isLoading, setLoading] = useState(true);
  const [loadError, setLoadError] = useState(false);
  const [lastUpdatedAt, setLastUpdatedAt] = useState<Date | null>(null);

  const loadDashboard = useCallback(async () => {
    setLoading(true);
    const [verificationResult, reportsResult, statsResult, groupsResult] =
      await Promise.allSettled([
        getPendingDoctorVerifications(session.accessToken, 0, 1),
        getAdminReports(session.accessToken, 'PENDING', 0, 1),
        getAdminDashboardStats(session.accessToken),
        getAdminGroupRequests(session.accessToken, 0, 'PENDING', 1),
      ]);
    const stats = statsResult.status === 'fulfilled' ? statsResult.value : null;
    setDashboardStats(stats);
    setPendingVerifications(
      verificationResult.status === 'fulfilled'
        ? verificationResult.value.totalElements
        : stats?.pendingEkycCount ?? null,
    );
    setPendingReports(
      reportsResult.status === 'fulfilled'
        ? reportsResult.value.totalElements
        : stats?.moderationQueueCount ?? null,
    );
    setPendingGroups(
      groupsResult.status === 'fulfilled'
        ? groupsResult.value.totalElements
        : null,
    );
    setLoadError(
      verificationResult.status === 'rejected' ||
        reportsResult.status === 'rejected' ||
        statsResult.status === 'rejected' ||
        groupsResult.status === 'rejected',
    );
    if (
      verificationResult.status === 'fulfilled' ||
      reportsResult.status === 'fulfilled' ||
      statsResult.status === 'fulfilled' ||
      groupsResult.status === 'fulfilled'
    ) {
      setLastUpdatedAt(new Date());
    }
    setLoading(false);
  }, [session.accessToken]);

  useEffect(() => {
    loadDashboard();
  }, [loadDashboard]);

  async function handleLogout() {
    setLoggingOut(true);
    try {
      await logoutStoredSession();
    } catch {
      // Credentials are cleared by logoutStoredSession even when the API fails.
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
        <View style={styles.headerBleed}>
          <AdminHeader
            colors={colors}
            onOpenGroups={onOpenGroups}
            onLogout={handleLogout}
            isLoggingOut={isLoggingOut}
          />
        </View>

        <View style={styles.intro}>
          <View style={styles.introCopy}>
            <Text style={[styles.title, { color: colors.text }]}>
              Tổng quan
            </Text>
            <Text style={[styles.subtitle, { color: colors.textSecondary }]}>
              {session.user.fullName || session.user.email}
            </Text>
          </View>
          <Pressable
            accessibilityLabel="Làm mới tổng quan quản trị"
            accessibilityRole="button"
            accessibilityState={{ disabled: isLoading }}
            disabled={isLoading}
            onPress={loadDashboard}
            style={[styles.refresh, { borderColor: colors.outline }]}
          >
            {isLoading ? (
              <ActivityIndicator color={colors.primary} size="small" />
            ) : (
              <Text style={[styles.refreshGlyph, { color: colors.primary }]}>
                ↻
              </Text>
            )}
          </Pressable>
        </View>

        {loadError ? (
          <View
            style={[
              styles.errorStrip,
              { backgroundColor: domainColors.danger.surface },
            ]}
          >
            <Text
              accessibilityRole="alert"
              style={[styles.errorText, { color: colors.error }]}
            >
              {compact
                ? 'Không tải được số liệu. Hãy thử làm mới.'
                : 'Một số số liệu chưa tải được. Chạm làm mới để thử lại.'}
            </Text>
          </View>
        ) : null}

        <View style={styles.metrics}>
          <MetricCard
            colors={colors}
            label="Người dùng"
            value={dashboardStats?.totalUsers ?? null}
            icon="family"
            accent={colors.primary}
            tint={colors.primarySoft}
            onPress={onOpenUsers}
          />
          <MetricCard
            colors={colors}
            label="Bác sĩ"
            value={dashboardStats?.totalDoctors ?? null}
            icon="shield"
            accent={domainColors.communication.primary}
            tint={domainColors.communication.surface}
            onPress={onOpenEkyc}
          />
        </View>

        <View style={styles.workHeader}>
          <Text style={[styles.sectionTitle, { color: colors.text }]}>
            Cần xử lý
          </Text>
          <Text style={[styles.updatedAt, { color: colors.textMuted }]}>
            {lastUpdatedAt
              ? lastUpdatedAt.toLocaleTimeString('vi-VN', {
                  hour: '2-digit',
                  minute: '2-digit',
                })
              : 'Chưa cập nhật'}
          </Text>
        </View>
        <WorkRow
          colors={colors}
          compact={compact}
          label="Duyệt hồ sơ bác sĩ"
          detail="Kiểm tra giấy tờ và phạm vi hành nghề"
          count={pendingVerifications}
          icon="shield"
          accent={domainColors.warning.primary}
          tint={domainColors.warning.surface}
          onPress={onOpenEkyc}
        />
        <WorkRow
          colors={colors}
          compact={compact}
          label="Kiểm duyệt báo cáo"
          detail="Xem nội dung cộng đồng bị báo cáo"
          count={pendingReports}
          icon="flag"
          accent={colors.error}
          tint={domainColors.danger.surface}
          onPress={onOpenModeration}
        />
        <WorkRow
          colors={colors}
          compact={compact}
          label="Duyệt yêu cầu tạo nhóm"
          detail="Xem đề xuất và xử lý yêu cầu"
          count={pendingGroups}
          icon="community"
          accent={domainColors.community.primary}
          tint={domainColors.community.surface}
          onPress={onOpenGroups}
        />

        <View style={[styles.trendCard, { backgroundColor: colors.surface }]}>
          <View style={styles.sectionHeading}>
            <View style={styles.sectionHeadingCopy}>
              <Text style={[styles.sectionTitle, { color: colors.text }]}>
                Theo dõi người dùng
              </Text>
              <Text
                style={[styles.sectionHint, { color: colors.textSecondary }]}
              >
                Tổng tài khoản trong 7 ngày
              </Text>
            </View>
            <Glyph name="chart" color={colors.primary} size={24} />
          </View>
          <TrendChart colors={colors} values={dashboardStats?.trend ?? []} />
        </View>
      </View>
    </ScrollView>
  );
}

function MetricCard({
  colors,
  label,
  value,
  icon,
  accent,
  tint,
  onPress,
}: {
  colors: MediCareColors;
  label: string;
  value: number | null;
  icon: IconName;
  accent: string;
  tint: string;
  onPress: () => void;
}) {
  return (
    <Pressable
      accessibilityLabel={`${label}: ${
        value === null ? 'chưa tải' : value
      }. Mở chi tiết`}
      accessibilityRole="button"
      onPress={onPress}
      style={[styles.metricCard, { backgroundColor: colors.surface }]}
    >
      <View style={[styles.metricIcon, { backgroundColor: tint }]}>
        <Glyph name={icon} color={accent} size={21} />
      </View>
      <Text style={[styles.metricValue, { color: accent }]}>
        {value === null ? '—' : value.toLocaleString('vi-VN')}
      </Text>
      <Text style={[styles.metricLabel, { color: colors.textSecondary }]}>
        {label}
      </Text>
    </Pressable>
  );
}

function WorkRow({
  colors,
  compact,
  label,
  detail,
  count,
  icon,
  accent,
  tint,
  onPress,
}: {
  colors: MediCareColors;
  compact: boolean;
  label: string;
  detail: string;
  count: number | null;
  icon: IconName;
  accent: string;
  tint: string;
  onPress: () => void;
}) {
  return (
    <Pressable
      accessibilityLabel={`${label}. ${
        count === null
          ? 'Chưa tải số lượng'
          : `${count.toLocaleString('vi-VN')} đang chờ`
      }`}
      accessibilityRole="button"
      onPress={onPress}
      style={[
        styles.workRow,
        compact && styles.workRowCompact,
        { backgroundColor: colors.surface },
      ]}
    >
      <View style={[styles.rowMain, !compact && styles.rowMainWide]}>
        <View style={[styles.rowIcon, { backgroundColor: tint }]}>
          <Glyph name={icon} color={accent} size={22} />
        </View>
        <View style={styles.rowCopy}>
          <Text style={[styles.rowTitle, { color: colors.text }]}>{label}</Text>
          <Text style={[styles.rowDetail, { color: colors.textSecondary }]}>
            {detail}
          </Text>
        </View>
      </View>
      <View style={compact ? styles.countSummaryCompact : styles.countColumn}>
        <View style={[styles.countBadge, { backgroundColor: tint }]}>
          <Text style={[styles.countText, { color: accent }]}>
            {pendingCountLabel(count)}
          </Text>
        </View>
        <Text style={[styles.countCaption, { color: colors.textMuted }]}>
          {count === null ? 'chưa tải' : 'đang chờ'}
        </Text>
        <Glyph name="arrowRight" color={colors.primary} size={16} />
      </View>
    </Pressable>
  );
}

function TrendChart({
  colors,
  values,
}: {
  colors: MediCareColors;
  values: number[];
}) {
  if (values.length === 0) {
    return (
      <View style={styles.trendEmpty}>
        <Text style={[styles.trendEmptyText, { color: colors.textSecondary }]}>
          Chưa có dữ liệu xu hướng
        </Text>
      </View>
    );
  }
  const minimum = Math.min(...values);
  const maximum = Math.max(...values);
  const spread = Math.max(1, maximum - minimum);
  const points = values.map((value, index) => ({
    x: 12 + (index * 276) / Math.max(1, values.length - 1),
    y: 94 - ((value - minimum) / spread) * 68,
  }));
  const line = points
    .map((point, index) => `${index ? 'L' : 'M'}${point.x} ${point.y}`)
    .join(' ');
  const area = `${line} L${points[points.length - 1].x} 100 L${
    points[0].x
  } 100 Z`;
  const delta = values[values.length - 1] - values[0];
  const firstDay = new Date();
  firstDay.setDate(firstDay.getDate() - (values.length - 1));
  const dateLabel = (offset: number) => {
    const date = new Date(firstDay);
    date.setDate(date.getDate() + offset);
    return date.toLocaleDateString('vi-VN', {
      day: '2-digit',
      month: '2-digit',
    });
  };
  return (
    <View
      accessible
      accessibilityLabel={`Xu hướng tổng người dùng: ${values.join(
        ', ',
      )}. Thay đổi ${delta} tài khoản.`}
    >
      <View style={styles.trendSummary}>
        <Text style={[styles.trendTotal, { color: colors.text }]}>
          {values[values.length - 1].toLocaleString('vi-VN')}
        </Text>
        <Text
          style={[
            styles.trendDelta,
            { color: delta >= 0 ? colors.success : colors.error },
          ]}
        >
          {delta > 0 ? '+' : ''}
          {delta.toLocaleString('vi-VN')} trong 7 ngày
        </Text>
      </View>
      <Svg height={116} viewBox="0 0 300 116" width="100%">
        {[26, 60, 94].map(y => (
          <Line
            key={y}
            x1="12"
            x2="288"
            y1={y}
            y2={y}
            stroke={colors.surfaceMuted}
            strokeWidth="1"
          />
        ))}
        <Path d={area} fill={colors.primarySoft} />
        <Path
          d={line}
          fill="none"
          stroke={colors.primary}
          strokeLinecap="round"
          strokeLinejoin="round"
          strokeWidth="3"
        />
        {points.map((point, index) => (
          <Circle
            key={index}
            cx={point.x}
            cy={point.y}
            fill={colors.primary}
            r="3.5"
            stroke={colors.surface}
            strokeWidth="1.5"
          />
        ))}
      </Svg>
      <View style={styles.trendDates}>
        <Text style={[styles.dateText, { color: colors.textMuted }]}>
          {dateLabel(0)}
        </Text>
        <Text style={[styles.dateText, { color: colors.textMuted }]}>
          {dateLabel(Math.floor((values.length - 1) / 2))}
        </Text>
        <Text style={[styles.dateText, { color: colors.textMuted }]}>
          {dateLabel(values.length - 1)}
        </Text>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  container: { flexGrow: 1, paddingBottom: spacing.xl },
  content: {
    width: '100%',
    maxWidth: 520,
    alignSelf: 'center',
    paddingHorizontal: spacing.md,
  },
  headerBleed: { marginHorizontal: -spacing.md },
  intro: {
    marginTop: spacing.lg,
    marginBottom: spacing.md,
    flexDirection: 'row',
    flexWrap: 'wrap',
    alignItems: 'center',
    gap: spacing.sm,
  },
  introCopy: { flex: 1 },
  title: typography.headline,
  subtitle: typography.bodySmall,
  refresh: {
    width: 48,
    height: 48,
    borderRadius: radius.pill,
    borderWidth: 1,
    alignItems: 'center',
    justifyContent: 'center',
  },
  refreshGlyph: { fontSize: 25, lineHeight: 30 },
  errorStrip: {
    padding: spacing.sm,
    borderRadius: radius.sm,
    marginBottom: spacing.sm,
  },
  errorText: typography.bodySmall,
  metrics: { flexDirection: 'row', flexWrap: 'wrap', gap: spacing.sm },
  metricCard: {
    width: '47%',
    flexGrow: 1,
    borderRadius: radius.md,
    padding: spacing.md,
    minHeight: 132,
    gap: spacing.xxs,
  },
  metricIcon: {
    width: 34,
    height: 34,
    borderRadius: radius.sm,
    alignItems: 'center',
    justifyContent: 'center',
  },
  metricValue: {
    ...typography.headline,
    fontSize: 27,
    lineHeight: 34,
    fontVariant: ['tabular-nums'],
  },
  metricLabel: typography.bodySmall,
  trendCard: {
    borderRadius: radius.md,
    padding: spacing.md,
    marginTop: spacing.md,
  },
  sectionHeading: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  sectionHeadingCopy: { flex: 1 },
  sectionTitle: typography.section,
  sectionHint: typography.bodySmall,
  trendSummary: {
    flexDirection: 'row',
    alignItems: 'baseline',
    justifyContent: 'space-between',
    gap: spacing.xs,
    marginTop: spacing.sm,
  },
  trendTotal: typography.title,
  trendDelta: typography.bodySmall,
  trendDates: { flexDirection: 'row', justifyContent: 'space-between' },
  dateText: typography.overline,
  trendEmpty: { height: 128, justifyContent: 'center', alignItems: 'center' },
  trendEmptyText: typography.bodySmall,
  workHeader: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    justifyContent: 'space-between',
    alignItems: 'center',
    marginTop: spacing.lg,
    marginBottom: spacing.xs,
  },
  updatedAt: typography.bodySmall,
  workRow: {
    minHeight: 78,
    borderRadius: radius.md,
    padding: spacing.sm,
    marginTop: spacing.xs,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  workRowCompact: {
    alignItems: 'stretch',
    flexDirection: 'column',
    padding: spacing.md,
  },
  rowMain: { flexDirection: 'row', alignItems: 'flex-start', gap: spacing.sm },
  rowMainWide: { flex: 1, minWidth: 0 },
  rowIcon: {
    width: 44,
    height: 44,
    borderRadius: radius.sm,
    alignItems: 'center',
    justifyContent: 'center',
  },
  rowCopy: { flex: 1, minWidth: 0, gap: spacing.xxs },
  rowTitle: typography.label,
  rowDetail: typography.bodySmall,
  countColumn: { alignItems: 'center', gap: spacing.xxs },
  countSummaryCompact: {
    flexDirection: 'row',
    alignItems: 'center',
    alignSelf: 'flex-start',
    gap: spacing.xs,
    marginLeft: 44 + spacing.sm,
  },
  countBadge: {
    minWidth: 34,
    minHeight: 28,
    borderRadius: radius.pill,
    paddingHorizontal: spacing.xs,
    alignItems: 'center',
    justifyContent: 'center',
  },
  countText: typography.label,
  countCaption: typography.overline,
});
