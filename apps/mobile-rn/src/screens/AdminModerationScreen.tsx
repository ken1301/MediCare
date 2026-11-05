import React, { useCallback, useEffect, useState } from 'react';
import {
  ActivityIndicator,
  Alert,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import {
  deleteReportedContent,
  dismissAdminReport,
  getAdminReports,
  type AdminReport,
} from '../api/adminModeration';
import { ApiError } from '../api/http';
import { Glyph } from '../ui/Glyph';
import { domainColors } from '../theme/tokens';
import {
  radius,
  spacing,
  typography,
  type MediCareColors,
} from '../theme/tokens';

export function AdminModerationScreen({
  colors,
  accessToken,
  onBack,
}: {
  colors: MediCareColors;
  accessToken: string;
  onBack: () => void;
}) {
  const [reports, setReports] = useState<AdminReport[]>([]);
  const [isLoading, setLoading] = useState(true);
  const [busyReportId, setBusyReportId] = useState<number | null>(null);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const page = await getAdminReports(accessToken);
      setReports(page.content);
    } catch (requestError) {
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể tải danh sách báo cáo.',
      );
    } finally {
      setLoading(false);
    }
  }, [accessToken]);

  useEffect(() => {
    load();
  }, [load]);

  async function dismiss(report: AdminReport) {
    setBusyReportId(report.id);
    setError(null);
    try {
      await dismissAdminReport(accessToken, report.id);
      setReports(current => current.filter(item => item.id !== report.id));
    } catch (requestError) {
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể bỏ qua báo cáo.',
      );
    } finally {
      setBusyReportId(null);
    }
  }

  async function removeContent(report: AdminReport) {
    setBusyReportId(report.id);
    setError(null);
    try {
      await deleteReportedContent(accessToken, report);
      setReports(current => current.filter(item => item.id !== report.id));
    } catch (requestError) {
      setError(
        requestError instanceof ApiError
          ? requestError.message
          : 'Không thể gỡ nội dung vi phạm.',
      );
    } finally {
      setBusyReportId(null);
    }
  }

  return (
    <ScrollView
      contentContainerStyle={styles.content}
      style={{ backgroundColor: colors.background }}
    >
      <View style={styles.headerRow}>
        <Pressable
          accessibilityLabel="Quay lại khu vực quản trị"
          accessibilityRole="button"
          onPress={onBack}
          style={({ pressed }) => [
            styles.backButton,
            pressed && styles.pressed,
          ]}
        >
          <Text style={[styles.backText, { color: colors.text }]}>‹</Text>
        </Pressable>
        <Text style={[styles.title, { color: colors.text }]}>Báo cáo</Text>
      </View>
      <Text style={[styles.subtitle, { color: colors.textSecondary }]}>
        Kiểm duyệt nội dung được cộng đồng báo cáo.
      </Text>
      {error && reports.length > 0 ? (
        <Text style={[styles.feedback, { color: colors.error }]}>{error}</Text>
      ) : null}
      {isLoading ? (
        <ActivityIndicator color={colors.primary} style={styles.loader} />
      ) : reports.length === 0 ? (
        <View style={[styles.empty, { backgroundColor: colors.surface }]}>
          <View
            style={[
              styles.emptyIcon,
              {
                backgroundColor: error
                  ? domainColors.danger.surface
                  : colors.primarySoft,
              },
            ]}
          >
            <Glyph
              name={error ? 'flag' : 'check'}
              color={error ? colors.error : colors.primary}
              size={24}
            />
          </View>
          <Text style={[styles.emptyTitle, { color: colors.text }]}>
            {error ? 'Chưa tải được báo cáo' : 'Không có báo cáo chờ xử lý'}
          </Text>
          <Text style={[styles.emptyText, { color: colors.textSecondary }]}>
            {error
              ? 'Kiểm tra kết nối rồi thử lại.'
              : 'Danh sách sẽ cập nhật khi có báo cáo mới.'}
          </Text>
          <Pressable
            accessibilityRole="button"
            accessibilityLabel="Tải lại báo cáo"
            onPress={load}
            style={({ pressed }) => [
              styles.secondaryButton,
              { borderColor: colors.primary },
              pressed && styles.pressed,
            ]}
          >
            <Text
              style={[styles.secondaryButtonText, { color: colors.primary }]}
            >
              Tải lại
            </Text>
          </Pressable>
        </View>
      ) : (
        reports.map(report => (
          <ReportCard
            key={report.id}
            colors={colors}
            report={report}
            isBusy={busyReportId === report.id}
            onDismiss={() => dismiss(report)}
            onDelete={() => removeContent(report)}
          />
        ))
      )}
    </ScrollView>
  );
}

function ReportCard({
  colors,
  report,
  isBusy,
  onDismiss,
  onDelete,
}: {
  colors: MediCareColors;
  report: AdminReport;
  isBusy: boolean;
  onDismiss: () => void;
  onDelete: () => void;
}) {
  const kind = report.contentType.toUpperCase();
  const kindLabel =
    kind === 'POST'
      ? 'Bài viết'
      : kind === 'COMMENT'
      ? 'Bình luận'
      : kind === 'MESSAGE'
      ? 'Tin nhắn'
      : 'Nội dung';
  const badge =
    kind === 'COMMENT'
      ? domainColors.community
      : kind === 'MESSAGE'
      ? domainColors.warning
      : domainColors.brand;
  return (
    <View style={[styles.card, { backgroundColor: colors.surface }]}>
      <View style={styles.cardHeader}>
        <View
          style={[
            styles.reportIcon,
            { backgroundColor: domainColors.danger.surface },
          ]}
        >
          <Glyph name="flag" color={colors.error} size={22} />
        </View>
        <View style={styles.reporterCopy}>
          <Text
            numberOfLines={1}
            style={[styles.reporterName, { color: colors.text }]}
          >
            {report.reporterName || 'Người dùng MediCare'}
          </Text>
          <Text
            numberOfLines={1}
            style={[styles.reportId, { color: colors.textMuted }]}
          >
            Báo cáo #{report.id}
          </Text>
        </View>
        <View style={[styles.typeBadge, { backgroundColor: badge.surface }]}>
          <Text style={[styles.type, { color: badge.primary }]}>
            {kindLabel}
          </Text>
        </View>
      </View>
      <Text style={[styles.eyebrow, { color: colors.textMuted }]}>
        LÝ DO BÁO CÁO
      </Text>
      <Text style={[styles.reason, { color: colors.error }]}>
        {report.reason || 'Không có lý do'}
      </Text>
      <View style={[styles.previewBox, { backgroundColor: colors.surfaceLow }]}>
        <Text style={[styles.eyebrow, { color: colors.textMuted }]}>
          NỘI DUNG {kindLabel.toLocaleUpperCase('vi-VN')}
        </Text>
        <Text
          numberOfLines={4}
          style={[styles.preview, { color: colors.text }]}
        >
          {report.previewText || 'Không có nội dung xem trước.'}
        </Text>
      </View>
      <Text style={[styles.meta, { color: colors.textSecondary }]}>
        Tác giả: {report.contentAuthorName || 'Không rõ'}
      </Text>
      <View style={styles.actions}>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel={`Bỏ qua báo cáo ${report.id}`}
          disabled={isBusy}
          onPress={onDismiss}
          style={({ pressed }) => [
            styles.secondaryButton,
            { borderColor: colors.outline },
            isBusy && styles.disabled,
            pressed && styles.pressed,
          ]}
        >
          <Text
            style={[
              styles.secondaryButtonText,
              { color: colors.textSecondary },
            ]}
          >
            Bỏ qua
          </Text>
        </Pressable>
        <Pressable
          accessibilityRole="button"
          accessibilityLabel={`Gỡ nội dung bị báo cáo ${report.id}`}
          disabled={isBusy}
          onPress={() =>
            Alert.alert(
              `Gỡ ${kindLabel.toLocaleLowerCase('vi-VN')}`,
              `Nội dung của ${
                report.contentAuthorName || 'người dùng'
              } sẽ bị gỡ. Bạn muốn tiếp tục?`,
              [
                { text: 'Hủy', style: 'cancel' },
                {
                  text: 'Gỡ nội dung',
                  style: 'destructive',
                  onPress: onDelete,
                },
              ],
            )
          }
          style={({ pressed }) => [
            styles.dangerButton,
            { backgroundColor: colors.error },
            isBusy && styles.disabled,
            pressed && styles.pressed,
          ]}
        >
          {isBusy ? (
            <ActivityIndicator color={colors.onPrimary} />
          ) : (
            <Text
              style={[styles.dangerButtonText, { color: colors.onPrimary }]}
            >
              Gỡ nội dung
            </Text>
          )}
        </Pressable>
      </View>
    </View>
  );
}

const styles = StyleSheet.create({
  content: { padding: spacing.lg, paddingBottom: spacing.xxl, gap: spacing.sm },
  headerRow: { flexDirection: 'row', alignItems: 'center', gap: spacing.sm },
  backButton: { width: 48, height: 48, justifyContent: 'center' },
  backText: { fontSize: 36, lineHeight: 40 },
  title: typography.title,
  subtitle: typography.bodySmall,
  feedback: typography.bodySmall,
  loader: { marginVertical: spacing.xl },
  empty: { borderRadius: radius.lg, padding: spacing.lg, gap: spacing.xs },
  emptyIcon: {
    width: 48,
    height: 48,
    borderRadius: radius.sm,
    alignItems: 'center',
    justifyContent: 'center',
  },
  emptyTitle: typography.title,
  emptyText: typography.body,
  card: { borderRadius: radius.lg, padding: spacing.md, gap: spacing.sm },
  cardHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  reportIcon: {
    width: 42,
    height: 42,
    borderRadius: radius.pill,
    alignItems: 'center',
    justifyContent: 'center',
  },
  reporterCopy: { flex: 1 },
  reporterName: typography.label,
  typeBadge: {
    borderRadius: radius.pill,
    paddingHorizontal: spacing.sm,
    paddingVertical: spacing.xxs,
  },
  type: typography.label,
  reportId: typography.bodySmall,
  eyebrow: typography.overline,
  previewBox: {
    borderRadius: radius.sm,
    padding: spacing.sm,
    gap: spacing.xxs,
  },
  preview: typography.body,
  meta: typography.bodySmall,
  reason: typography.label,
  actions: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    justifyContent: 'flex-start',
    gap: spacing.sm,
    marginTop: spacing.sm,
  },
  secondaryButton: {
    minHeight: 48,
    borderWidth: 1,
    borderRadius: radius.pill,
    justifyContent: 'center',
    alignSelf: 'flex-start',
    paddingHorizontal: spacing.lg,
  },
  secondaryButtonText: typography.label,
  dangerButton: {
    minHeight: 48,
    minWidth: 110,
    borderRadius: radius.pill,
    justifyContent: 'center',
    alignItems: 'center',
    paddingHorizontal: spacing.lg,
  },
  dangerButtonText: typography.label,
  pressed: { opacity: 0.78 },
  disabled: { opacity: 0.55 },
});
